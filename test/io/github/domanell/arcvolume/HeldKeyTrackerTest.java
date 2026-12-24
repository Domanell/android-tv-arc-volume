package io.github.domanell.arcvolume;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Replays volume events through {@link HeldKeyTracker}. The flags are 4097 for a single key press,
 * 20481 for the repeats of a held key, 256 for a report and -1 when the TV adds none.
 */
public final class HeldKeyTrackerTest {
    private static final int PRESS = 4097;
    private static final int HELD = 20481;
    private static final int REPORT = 256;
    private static final int NONE = -1;

    /**
     * Volume Up held on a TCL TV with a soundbar that moves by 2: {index, flags, number}. The TV
     * adds 3 about every 150 ms, the soundbar reports about every 500 ms.
     */
    private static final int[][] RECORDED_HOLD = {
        {5, PRESS, 6}, {6, REPORT, 6},
        {9, HELD, 8}, {12, HELD, 8}, {15, HELD, 8}, {8, REPORT, 8},
        {11, HELD, 10}, {14, HELD, 10}, {17, HELD, 10}, {10, REPORT, 10},
        {13, HELD, 12}, {16, HELD, 12}, {19, HELD, 12}, {22, HELD, 12}, {12, REPORT, 12},
        {15, HELD, 14}, {18, HELD, 14}, {21, HELD, 14}, {14, REPORT, 14},
        {17, HELD, 16}, {20, HELD, 16}, {18, REPORT, 18},
    };

    private int index;
    private final VolumePredictor predictor;
    private final HeldKeyTracker tracker;

    private HeldKeyTrackerTest(int index, int step, int receiverMax) {
        this.index = index;
        ReceiverScale scale = new ReceiverScale(0, 100, receiverMax);
        predictor = new VolumePredictor(scale.level(index), step, step != VolumePredictor.UNKNOWN,
                true, scale.min(), scale.max());
        tracker = new HeldKeyTracker(scale, predictor,
                new ScaledTracker(scale, predictor, index), index);
    }

    private int event(int next, int flags) {
        int previous = index;
        index = next;
        return tracker.onEvent(previous, next, next, flags);
    }

    private static void expect(String what, int expected, int actual) {
        if (expected != actual) {
            throw new AssertionError(what + ": expected " + expected + ", got " + actual);
        }
    }

    private static void expect(String what, boolean expected, boolean actual) {
        if (expected != actual) {
            throw new AssertionError(what + ": expected " + expected + ", got " + actual);
        }
    }

    public static void main(String[] args) {
        List<String> failures = new ArrayList<>();
        run(failures, "recorded hold up", () -> recordedHold(false));
        run(failures, "recorded hold down", () -> recordedHold(true));
        run(failures, "hold with receiver scale", HeldKeyTrackerTest::receiverScale);
        run(failures, "volume already moved on", HeldKeyTrackerTest::volumeMovedOn);
        run(failures, "hold ends before the report", HeldKeyTrackerTest::lateReport);
        run(failures, "press right after a hold", HeldKeyTrackerTest::pressAfterHold);
        run(failures, "report against the hold", HeldKeyTrackerTest::reportAgainstHold);
        run(failures, "hold is not step evidence", HeldKeyTrackerTest::notStepEvidence);
        run(failures, "TV speakers", HeldKeyTrackerTest::tvSpeakers);
        run(failures, "TV speakers after a soundbar", HeldKeyTrackerTest::speakersAfterSoundbar);
        run(failures, "unanswered press before a hold", HeldKeyTrackerTest::unansweredPress);
        run(failures, "silent report before a hold", HeldKeyTrackerTest::silentReport);
        run(failures, "speakers at another volume", HeldKeyTrackerTest::otherDeviceVolume);
        run(failures, "slow report", HeldKeyTrackerTest::slowReport);
        run(failures, "hold goes on after a settle", HeldKeyTrackerTest::holdAfterSettle);
        run(failures, "learning after a hold", HeldKeyTrackerTest::learnsAfterHold);
        run(failures, "ends of the range", HeldKeyTrackerTest::rangeEnds);
        run(failures, "report of less than a step", HeldKeyTrackerTest::smallReport);
        run(failures, "hold after quick presses", HeldKeyTrackerTest::holdAfterQuickPresses);
        run(failures, "no held key", HeldKeyTrackerTest::withoutHeldKey);
        if (!failures.isEmpty()) {
            throw new AssertionError(failures.size() + " failed:\n" + String.join("\n", failures));
        }
        System.out.println("HeldKeyTrackerTest passed");
    }

    private static void run(List<String> failures, String name, Runnable test) {
        try {
            test.run();
        } catch (AssertionError e) {
            failures.add(name + ": " + e.getMessage());
        }
    }

    private static void recordedHold(boolean down) {
        HeldKeyTrackerTest tv = new HeldKeyTrackerTest(down ? 96 : 4, 2, ReceiverScale.OFF);
        for (int i = 0; i < RECORDED_HOLD.length; i++) {
            int[] row = RECORDED_HOLD[i];
            int next = down ? 100 - row[0] : row[0];
            int number = down ? 100 - row[2] : row[2];
            expect("event " + i + ", index " + next, number, tv.event(next, row[1]));
            expect("event " + i + " is a key press", row[1] != REPORT, tv.tracker.wasKeyPress());
        }
    }

    /** A receiver with levels up to 50 on the TV's 0-100: one level is 2 of the TV. */
    private static void receiverScale() {
        HeldKeyTrackerTest tv = new HeldKeyTrackerTest(20, 1, 50);
        expect("press", 11, tv.event(21, PRESS));
        expect("report", 11, tv.event(22, REPORT));
        expect("repeat 1", 12, tv.event(25, HELD));
        expect("repeat 2", 12, tv.event(28, HELD));
        expect("next report", 12, tv.event(24, REPORT));
        expect("repeat 3", 13, tv.event(27, HELD));
    }

    /** The current volume can be ahead of the event being handled; the event's values count. */
    private static void volumeMovedOn() {
        HeldKeyTrackerTest tv = startedHold();
        expect("repeat", 14, tv.tracker.onEvent(12, 15, 18, HELD));
        expect("report", 14, tv.tracker.onEvent(18, 14, 17, REPORT));
        expect("repeat after it", 16, tv.tracker.onEvent(14, 17, 16, HELD));
    }

    /** At 10, one press reported as 12, no repeats yet. */
    private static HeldKeyTrackerTest startedHold() {
        HeldKeyTrackerTest tv = new HeldKeyTrackerTest(10, 2, ReceiverScale.OFF);
        tv.event(11, PRESS);
        expect("report of the first press", 12, tv.event(12, REPORT));
        expect("nothing to wait for", false, tv.tracker.awaitingReport());
        return tv;
    }

    private static void lateReport() {
        HeldKeyTrackerTest tv = startedHold();
        tv.event(15, HELD);
        tv.event(18, HELD);
        expect("the TV is ahead", true, tv.tracker.awaitingReport());
        expect("late report", 14, tv.event(14, REPORT));
        expect("report arrived", false, tv.tracker.awaitingReport());

        tv.event(17, HELD);
        tv.tracker.settle(17, true);
        expect("settled without a report", false, tv.tracker.awaitingReport());
        expect("press from the settled level", 19, tv.event(18, PRESS));
    }

    private static void pressAfterHold() {
        HeldKeyTrackerTest tv = startedHold();
        tv.event(15, HELD);
        tv.event(18, HELD);
        expect("up again, no report yet", 14, tv.event(19, PRESS));
        expect("report", 16, tv.event(16, REPORT));
        expect("press after the report", 18, tv.event(17, PRESS));
        expect("its report", 18, tv.event(18, REPORT));
    }

    private static void reportAgainstHold() {
        HeldKeyTrackerTest tv = new HeldKeyTrackerTest(30, 2, ReceiverScale.OFF);
        tv.event(29, PRESS);
        tv.event(28, REPORT);
        tv.event(29, PRESS);
        expect("late report of going down", 26, tv.event(26, REPORT));
        expect("repeat up", 28, tv.event(29, HELD));
        expect("one more late report", 24, tv.event(24, REPORT));
        expect("up from there", 26, tv.event(27, HELD));
    }

    /** A short hold with nothing to answer it, 1 and then 3, looks like one press of step 4. */
    private static void notStepEvidence() {
        HeldKeyTrackerTest tv = new HeldKeyTrackerTest(10, VolumePredictor.UNKNOWN,
                ReceiverScale.OFF);
        for (int level = 10; level < 90; level += 4) {
            tv.event(level + 1, PRESS);
            tv.event(level + 4, HELD);
            expect("learned", false, tv.tracker.settle(level + 4, true));
        }
        expect("step", 1, tv.predictor.step());
    }

    /** Nothing answers the TV, so its own value is the volume. */
    private static void tvSpeakers() {
        HeldKeyTrackerTest tv = new HeldKeyTrackerTest(10, 1, ReceiverScale.OFF);
        expect("press", 11, tv.event(11, PRESS));
        for (int level = 14; level <= 98; level += 3) {
            expect("repeat to " + level, level, tv.event(level, HELD));
            expect("nothing to wait for", false, tv.tracker.awaitingReport());
        }
    }

    /** Silent since the switch to the speakers: the number may lag at first, never for long. */
    private static void speakersAfterSoundbar() {
        HeldKeyTrackerTest tv = startedHold();
        tv.tracker.settle(12, true);
        for (int i = 1; i <= 20; i++) {
            int shown = tv.event(12 + 2 * i, HELD);
            expect("repeat " + i, i <= 10 ? 14 : 12 + 2 * i, shown);
            expect("waits at repeat " + i, i <= 10, tv.tracker.awaitingReport());
        }
        tv.event(32, HELD);
        tv.tracker.settle(32, true);
        expect("next hold, one step ahead of the TV", 34, tv.event(33, HELD));
    }

    /**
     * Recorded on a TCL TV after its soundbar was switched off: the soundbar moves by 2, so its
     * report could not have been silent, and the hold must follow the TV from the third repeat.
     */
    private static void unansweredPress() {
        HeldKeyTrackerTest tv = startedHold();
        tv.tracker.settle(12, true);
        tv.event(13, PRESS);
        int shown = 0;
        for (int level = 16; level <= 46; level += 3) {
            shown = tv.event(level, HELD);
            if (level <= 19) {
                expect("may still be answered at " + level, 14, shown);
            } else {
                expect("one step from " + level, true, Math.abs(shown - level) < 2);
            }
        }
        expect("first report of a soundbar again", 20, tv.event(20, REPORT));
        expect("next repeat", 22, tv.event(23, HELD));
    }

    /** With a step of 1 the report equals the TV's index after a press, so no event follows. */
    private static void silentReport() {
        HeldKeyTrackerTest tv = new HeldKeyTrackerTest(10, 1, ReceiverScale.OFF);
        tv.event(11, REPORT);
        tv.tracker.settle(11, true);
        expect("press", 12, tv.event(12, PRESS));
        expect("repeat 1", 12, tv.event(15, HELD));
        expect("repeat 2", 12, tv.event(18, HELD));
        expect("repeat 3", 12, tv.event(21, HELD));
        expect("report", 13, tv.event(13, REPORT));
        expect("repeat 4", 14, tv.event(16, HELD));
    }

    /** The TV keeps a volume for each output and sends no event when the output changes. */
    private static void otherDeviceVolume() {
        HeldKeyTrackerTest tv = new HeldKeyTrackerTest(65, 1, ReceiverScale.OFF);
        tv.event(66, REPORT);
        tv.tracker.settle(66, true);
        tv.index = 8;
        expect("press", 9, tv.event(9, PRESS));
        expect("repeat", 9, tv.event(12, HELD));
    }

    /** The report of the first press comes after the first two repeats, more than 400 ms later. */
    private static void slowReport() {
        HeldKeyTrackerTest tv = new HeldKeyTrackerTest(18, 2, ReceiverScale.OFF);
        tv.event(20, REPORT);
        tv.tracker.settle(20, true);
        expect("press", 22, tv.event(21, PRESS));
        expect("repeat 1", 22, tv.event(24, HELD));
        expect("repeat 2", 22, tv.event(27, HELD));
        expect("report", 22, tv.event(22, REPORT));
        expect("repeat 3", 24, tv.event(25, HELD));
    }

    private static void holdAfterSettle() {
        HeldKeyTrackerTest tv = startedHold();
        tv.event(15, HELD);
        tv.event(18, HELD);
        tv.tracker.settle(18, true);
        expect("down from the settled level", 16, tv.event(15, HELD));
        tv.event(14, REPORT);
        tv.tracker.settle(14, true);
        expect("a later report is no part of the hold", 12, tv.event(13, REPORT));
    }

    private static void learnsAfterHold() {
        HeldKeyTrackerTest tv = new HeldKeyTrackerTest(10, VolumePredictor.UNKNOWN,
                ReceiverScale.OFF);
        tv.event(13, HELD);
        expect("hold learned", false, tv.tracker.settle(13, true));
        boolean learned = false;
        for (int level = 13; level < 19; level += 2) {
            tv.event(level + 1, PRESS);
            tv.event(level + 2, REPORT);
            learned |= tv.tracker.settle(level + 2, true);
        }
        expect("learned", true, learned);
        expect("step", 2, tv.predictor.step());
    }

    private static void rangeEnds() {
        HeldKeyTrackerTest up = new HeldKeyTrackerTest(97, 2, ReceiverScale.OFF);
        up.event(99, REPORT);
        expect("up", 100, up.event(100, HELD));
        HeldKeyTrackerTest down = new HeldKeyTrackerTest(3, 2, ReceiverScale.OFF);
        down.event(1, REPORT);
        expect("down", 0, down.event(0, HELD));
    }

    private static void smallReport() {
        HeldKeyTrackerTest tv = startedHold();
        expect("repeat", 14, tv.event(15, HELD));
        expect("report behind the number", 14, tv.event(13, REPORT));
        expect("press counts from the report", 15, tv.event(14, PRESS));
    }

    /** On a receiver scale each quick press moves the number by a level, ahead of the index. */
    private static void holdAfterQuickPresses() {
        HeldKeyTrackerTest tv = new HeldKeyTrackerTest(53, 1, 30);
        tv.event(50, REPORT);
        tv.tracker.settle(50, true);
        tv.event(49, PRESS);
        tv.event(48, PRESS);
        expect("third press", 12, tv.event(47, PRESS));
        expect("repeat", 12, tv.event(44, HELD));
    }

    /** Events of other TVs and all other events of this one must give the same numbers. */
    private static void withoutHeldKey() {
        Random random = new Random(1);
        for (int run = 0; run < 4000; run++) {
            int start = random.nextInt(101);
            int step = random.nextInt(4);
            int max = random.nextBoolean() ? ReceiverScale.OFF : 10 + random.nextInt(91);
            boolean flags = random.nextBoolean();
            HeldKeyTrackerTest tv = new HeldKeyTrackerTest(start, step, max);
            ReceiverScale scale = new ReceiverScale(0, 100, max);
            VolumePredictor predictor = new VolumePredictor(scale.level(start), step, step != 0,
                    true, scale.min(), scale.max());
            ScaledTracker alone = new ScaledTracker(scale, predictor, start);
            for (int i = 0; i < 60; i++) {
                if (random.nextInt(4) == 0) {
                    boolean learn = random.nextInt(5) != 0;
                    expect("waits", false, tv.tracker.awaitingReport());
                    expect("learned", alone.settle(tv.index, learn),
                            tv.tracker.settle(tv.index, learn));
                } else {
                    int next = Math.max(0, Math.min(100, tv.index + random.nextInt(9) - 4));
                    int flag = !flags ? NONE : random.nextBoolean() ? PRESS : REPORT;
                    expect("number", alone.onIndex(next, flag), tv.event(next, flag));
                    expect("key press", alone.wasKeyPress(), tv.tracker.wasKeyPress());
                }
                expect("step", predictor.step(), tv.predictor.step());
            }
        }
    }
}
