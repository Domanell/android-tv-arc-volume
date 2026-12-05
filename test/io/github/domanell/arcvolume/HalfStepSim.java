package io.github.domanell.arcvolume;

import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Random;

/**
 * Replays presses against a model of a TV and a 0.5-step receiver and compares the shown level
 * of {@link HalfStepTracker} and of the raw stream index with the receiver's real level.
 *
 * <p>Receiver model, fitted to the ten presses in issue 6: its display moves 0.5 per press, its
 * whole-number level is floor(display + 2.5), and it sends a report only when that whole number
 * changes. The TV moves its own index by 1 per remote press and adopts every report.
 */
public final class HalfStepSim {
    static final int RX_LATENCY = 250;
    static final int REPORT_DELAY = 30;
    static final int SETTLE_MS = 400;
    static final int OFFSET = 5;
    /** Flags recorded on the TCL TV: a key press handled by the TV, and a soundbar report. */
    static final int FLAGS_KEY = 4097;
    static final int FLAGS_REPORT = 256;
    static final int MAX_INDEX = 100;

    enum Kind { TV_PRESS, AVR_PRESS, RX_ACT, REPORT, OFFLINE, ONLINE, SETTLE_CHECK }

    static final class Ev implements Comparable<Ev> {
        final long t;
        final long seq;
        final Kind kind;
        final int arg;

        Ev(long t, long seq, Kind kind, int arg) {
            this.t = t;
            this.seq = seq;
            this.kind = kind;
            this.arg = arg;
        }

        @Override
        public int compareTo(Ev o) {
            return t != o.t ? Long.compare(t, o.t) : Long.compare(seq, o.seq);
        }
    }

    /** One scripted action: what happens at time t. */
    static final class Step {
        final long t;
        final Kind kind;
        final int arg;

        Step(long t, Kind kind, int arg) {
            this.t = t;
            this.kind = kind;
            this.arg = arg;
        }
    }

    static final class Result {
        double trackerMaxEvent;
        double trackerMaxSettle;
        double rawMaxEvent;
        double rawMaxSettle;
        double trackerFinal;
        double rawFinal;
        double finalTruth;
        double finalTracker;
        double finalRaw;
        int decreasesAfterLocalUp;
        int drops;
        final List<String> trace = new ArrayList<>();
    }

    final PriorityQueue<Ev> queue = new PriorityQueue<>();
    long seq;
    int a;
    int lastSentC;
    int tvIndex;
    boolean online = true;
    boolean reportOnReconnect;
    long lastEmit = -1;
    HalfStepTracker tracker;
    final Result result = new Result();
    int previousShown;
    int trackedIndex;
    boolean previousLocalUp;

    void schedule(long t, Kind kind, int arg) {
        queue.add(new Ev(t, seq++, kind, arg));
    }

    static int levelOf(int displayHalves) {
        return (displayHalves + OFFSET) >> 1;
    }

    static Result run(int startDisplayHalves, boolean reportOnReconnect, List<Step> script,
            boolean verbose) {
        HalfStepSim w = new HalfStepSim();
        w.a = startDisplayHalves;
        w.lastSentC = levelOf(w.a);
        w.tvIndex = w.lastSentC;
        w.reportOnReconnect = reportOnReconnect;
        w.tracker = new HalfStepTracker(w.tvIndex, 0, MAX_INDEX);
        w.trackedIndex = w.tvIndex;
        w.previousShown = w.tracker.shown();
        for (Step s : script) {
            w.schedule(s.t, s.kind, s.arg);
        }
        long end = 0;
        while (!w.queue.isEmpty()) {
            Ev e = w.queue.poll();
            end = e.t;
            w.process(e, verbose);
        }
        w.result.finalTruth = (w.a + OFFSET) / 2.0;
        w.result.finalTracker = w.tracker.shown() / 2.0;
        w.result.finalRaw = w.tvIndex;
        w.result.trackerFinal = Math.abs(w.result.finalTracker - w.result.finalTruth);
        w.result.rawFinal = Math.abs(w.result.finalRaw - w.result.finalTruth);
        return w.result;
    }

    void process(Ev e, boolean verbose) {
        switch (e.kind) {
            case TV_PRESS: {
                int next = Math.max(0, Math.min(MAX_INDEX, tvIndex + e.arg));
                if (next != tvIndex) {
                    tvIndex = next;
                    emit(e.t, true, e.arg > 0, verbose);
                }
                if (online) {
                    schedule(e.t + RX_LATENCY, Kind.RX_ACT, e.arg);
                }
                break;
            }
            case AVR_PRESS:
                if (online) {
                    schedule(e.t, Kind.RX_ACT, e.arg);
                }
                break;
            case RX_ACT: {
                if (!online) {
                    break;
                }
                a = Math.max(0, Math.min(2 * MAX_INDEX, a + e.arg));
                int c = levelOf(a);
                if (c != lastSentC) {
                    lastSentC = c;
                    schedule(e.t + REPORT_DELAY, Kind.REPORT, c);
                }
                break;
            }
            case REPORT:
                if (tvIndex != e.arg) {
                    tvIndex = e.arg;
                    emit(e.t, false, false, verbose);
                }
                break;
            case OFFLINE:
                online = false;
                break;
            case ONLINE:
                online = true;
                if (reportOnReconnect) {
                    lastSentC = levelOf(a);
                    schedule(e.t, Kind.REPORT, lastSentC);
                }
                break;
            case SETTLE_CHECK:
                if (lastEmit == e.arg) {
                    int shown = tracker.settle(tvIndex);
                    trackedIndex = tvIndex;
                    double truth = (a + OFFSET) / 2.0;
                    result.trackerMaxSettle = Math.max(result.trackerMaxSettle,
                            Math.abs(shown / 2.0 - truth));
                    result.rawMaxSettle = Math.max(result.rawMaxSettle, Math.abs(tvIndex - truth));
                    previousShown = shown;
                    if (verbose) {
                        result.trace.add(String.format(
                                "  t=%6d SETTLE index=%d shown=%.1f truth=%.1f", e.t, tvIndex,
                                shown / 2.0, truth));
                    }
                }
                break;
            default:
                break;
        }
    }

    void emit(long t, boolean local, boolean up, boolean verbose) {
        int shown = tracker.onIndex(trackedIndex, tvIndex, local ? FLAGS_KEY : FLAGS_REPORT);
        trackedIndex = tvIndex;
        double truth = (a + OFFSET) / 2.0;
        result.trackerMaxEvent = Math.max(result.trackerMaxEvent, Math.abs(shown / 2.0 - truth));
        result.rawMaxEvent = Math.max(result.rawMaxEvent, Math.abs(tvIndex - truth));
        if (previousLocalUp && !local) {
            /* reports may legitimately correct; only count a fall straight after a local press */
        }
        if (local && up && shown < previousShown) {
            result.decreasesAfterLocalUp++;
        }
        if (shown < previousShown) {
            result.drops++;
        }
        previousShown = shown;
        previousLocalUp = local && up;
        lastEmit = t;
        schedule(t + SETTLE_MS, Kind.SETTLE_CHECK, (int) t);
        if (verbose) {
            result.trace.add(String.format(
                    "  t=%6d %-6s index=%d shown=%.1f truth=%.1f", t, local ? "LOCAL" : "REPORT",
                    tvIndex, shown / 2.0, truth));
        }
    }

    static List<Step> presses(Kind kind, int dir, long start, long gap, int count) {
        List<Step> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            out.add(new Step(start + i * gap, kind, dir));
        }
        return out;
    }

    static void print(String name, int startDisplayHalves, boolean reportOnReconnect,
            List<Step> script, boolean verbose) {
        Result r = run(startDisplayHalves, reportOnReconnect, script, verbose);
        System.out.println("== " + name);
        for (String line : r.trace) {
            System.out.println(line);
        }
        System.out.printf(
                "  final: receiver=%.1f tracker=%.1f raw=%.1f | max error at events: tracker %.1f raw %.1f"
                        + " | at settle: tracker %.1f raw %.1f | falls after local up: %d%n",
                r.finalTruth, r.finalTracker, r.finalRaw, r.trackerMaxEvent, r.rawMaxEvent,
                r.trackerMaxSettle, r.rawMaxSettle, r.decreasesAfterLocalUp);
    }

    public static void main(String[] args) {
        boolean verbose = args.length > 0 && args[0].equals("-v");

        /* Issue 6 traces: the Denon at 50.0 (display half-units 100) and at 52.5 (105). */
        print("issue 6 series 1: 5 ups on the TV remote, 6 s apart", 100, false,
                presses(Kind.TV_PRESS, 1, 0, 6000, 5), true);
        print("issue 6 series 2: 5 ups on the receiver remote, 6 s apart", 105, false,
                presses(Kind.AVR_PRESS, 1, 0, 6000, 5), true);

        List<Step> s = new ArrayList<>();
        s.add(new Step(0, Kind.TV_PRESS, 1));
        s.add(new Step(100, Kind.TV_PRESS, -1));
        s.add(new Step(200, Kind.TV_PRESS, 1));
        print("rapid up-down-up on the TV remote, 100 ms apart", 100, false, s, verbose);

        s = presses(Kind.TV_PRESS, 1, 0, 150, 6);
        s.addAll(presses(Kind.TV_PRESS, -1, 6 * 150L, 150, 6));
        print("6 fast ups then 6 fast downs, 150 ms apart", 100, false, s, verbose);

        print("20 fast ups, 120 ms apart", 100, false, presses(Kind.TV_PRESS, 1, 0, 120, 20),
                verbose);
        print("5 downs on the TV remote, 6 s apart", 100, false,
                presses(Kind.TV_PRESS, -1, 0, 6000, 5), verbose);

        s = new ArrayList<>();
        s.add(new Step(0, Kind.TV_PRESS, 1));
        s.add(new Step(6000, Kind.AVR_PRESS, 1));
        s.add(new Step(12000, Kind.TV_PRESS, 1));
        s.add(new Step(18000, Kind.AVR_PRESS, -1));
        s.add(new Step(24000, Kind.TV_PRESS, -1));
        print("mixed: TV up, receiver up, TV up, receiver down, TV down", 100, false, s, verbose);

        for (boolean report : new boolean[] {false, true}) {
            s = new ArrayList<>();
            s.add(new Step(0, Kind.OFFLINE, 0));
            s.addAll(presses(Kind.TV_PRESS, 1, 1000, 6000, 4));
            s.add(new Step(30000, Kind.ONLINE, 0));
            s.addAll(presses(Kind.TV_PRESS, 1, 36000, 6000, 3));
            print("receiver off: 4 TV ups unheard, then it comes back "
                    + (report ? "and reports its level" : "silently") + ", 3 TV ups", 100, report,
                    s, true);
        }

        s = new ArrayList<>();
        s.add(new Step(0, Kind.OFFLINE, 0));
        s.addAll(presses(Kind.TV_PRESS, 1, 1000, 1500, 20));
        print("receiver off: 20 TV ups unheard", 100, false, s, false);

        fuzz();
    }

    /** Random presses from both remotes, with random gaps; compares error at settle points. */
    static void fuzz() {
        Random random = new Random(1);
        int runs = 5000;
        double trackerWorst = 0;
        double rawWorst = 0;
        double trackerSum = 0;
        double rawSum = 0;
        int trackerOver1 = 0;
        int rawOver1 = 0;
        int count = 0;
        int totalFalls = 0;
        List<Step> worstScript = null;
        int worstStart = 100;
        for (int i = 0; i < runs; i++) {
            List<Step> script = new ArrayList<>();
            long t = 0;
            for (int p = 0; p < 30; p++) {
                Kind who = random.nextInt(4) == 0 ? Kind.AVR_PRESS : Kind.TV_PRESS;
                int dir = random.nextInt(3) == 0 ? -1 : 1;
                script.add(new Step(t, who, dir));
                t += random.nextInt(5) == 0 ? 100 + random.nextInt(200) : 500 + random.nextInt(6000);
            }
            int start = 100 + random.nextInt(2);
            Result r = run(start, false, script, false);
            if (r.trackerMaxSettle > trackerWorst) {
                worstScript = script;
                worstStart = start;
            }
            trackerWorst = Math.max(trackerWorst, r.trackerMaxSettle);
            rawWorst = Math.max(rawWorst, r.rawMaxSettle);
            trackerSum += r.trackerMaxSettle;
            rawSum += r.rawMaxSettle;
            if (r.trackerMaxSettle > 1.0) {
                trackerOver1++;
            }
            if (r.rawMaxSettle > 1.0) {
                rawOver1++;
            }
            totalFalls += r.decreasesAfterLocalUp;
            count++;
        }
        System.out.printf("== fuzz: %d random runs of 30 presses (both remotes, up and down)%n", count);
        System.out.printf("  worst settled error: tracker %.1f, raw %.1f%n", trackerWorst, rawWorst);
        System.out.printf("  mean of per-run worst settled error: tracker %.2f, raw %.2f%n",
                trackerSum / count, rawSum / count);
        System.out.printf("  runs whose settled error exceeded 1.0: tracker %d, raw %d%n",
                trackerOver1, rawOver1);
        System.out.printf("  shown level fell right after a local up press: %d times%n", totalFalls);
        if (worstScript != null) {
            System.out.println("-- worst tracker run:");
            for (Step st : worstScript) {
                System.out.println("  press t=" + st.t + " " + st.kind + " " + st.arg);
            }
            print("worst tracker run", worstStart, false, worstScript, true);
        }
    }
}
