package io.github.domanell.arcvolume;

import java.util.Random;

/**
 * Replays index changes through {@link ScaledTracker} and {@link VolumePredictor}. The flags are
 * 4097 for a key press handled by the TV, 256 for a report and -1 when the TV adds none.
 */
public final class ScaledTrackerTest {
    private static final int PRESS = 4097;
    private static final int REPORT = 256;

    private static void expect(String what, int expected, int actual) {
        if (expected != actual) {
            throw new AssertionError(what + ": expected " + expected + ", got " + actual);
        }
    }

    public static void main(String[] args) {
        /* Recorded on a TCL TV with a soundbar that moves by 2 of 100. */
        replay("max 50, quick down", 50, 38, new int[][] {
            {37, PRESS, 18}, {36, REPORT, 18}, {35, PRESS, 17}, {34, REPORT, 17},
        });
        /* The report of the first press equals the TV's own index, so no event follows it. */
        replay("max 74, silent report", 74, 67, new int[][] {
            {66, PRESS, 49}, {65, PRESS, 48}, {64, REPORT, 48},
        });
        /* Presses ahead of the receiver count one level each, and its report corrects them. */
        replay("max 30, no report yet", 30, 50, new int[][] {
            {49, PRESS, 14}, {48, PRESS, 13}, {47, PRESS, 12}, {46, REPORT, 14},
        });
        /* Without flags the number must not go back up while the volume goes down. */
        replay("max 30, no flags", 30, 50, new int[][] {{49, -1, 14}, {48, -1, 14}, {46, -1, 14}});

        for (int max = 10; max <= 100; max++) {
            for (int step = 1; step <= 3; step++) {
                presses(max, step, PRESS, REPORT, true);
                presses(max, step, -1, -1, true);
            }
            presses(max, 1, PRESS, REPORT, false);
        }
        offEqualsPredictor();
        System.out.println("ScaledTrackerTest passed");
    }

    private static ScaledTracker tracker(int max, int index) {
        ReceiverScale scale = new ReceiverScale(0, 100, max);
        return new ScaledTracker(scale, predictor(scale, index), index);
    }

    private static VolumePredictor predictor(ReceiverScale scale, int index) {
        return new VolumePredictor(scale.level(index), VolumePredictor.UNKNOWN, false, true,
                scale.min(), scale.max());
    }

    /** Rows are {index, flags, expected number}. */
    private static void replay(String name, int max, int start, int[][] events) {
        ScaledTracker tracker = tracker(max, start);
        for (int[] event : events) {
            expect(name + ", index " + event[0], event[2], tracker.onIndex(event[0], event[1]));
        }
    }

    /**
     * Presses up and then down the whole range, each reported before the next one. Once the step
     * is known the first number shown must be the final one, with or without pauses. A report
     * that leaves the index as it is sends no event.
     */
    private static void presses(int max, int step, int pressFlags, int reportFlags,
            boolean pauses) {
        String name = "max " + max + ", step " + step + ", flags " + pressFlags
                + (pauses ? "" : ", quick");
        ReceiverScale scale = new ReceiverScale(0, 100, max);
        VolumePredictor predictor = predictor(scale, 0);
        ScaledTracker tracker = new ScaledTracker(scale, predictor, 0);
        int count = max / step;
        int level = 0;
        int index = 0;
        for (int press = 0; press < 2 * count; press++) {
            int direction = press < count ? 1 : -1;
            level += direction * step;
            boolean known = step == 1 || predictor.determined();
            int shown = tracker.onIndex(index + direction, pressFlags);
            if (known) {
                expect(name + ", press to " + level, level, shown);
            }
            int reported = level * 100 / max;
            if (reported != index + direction) {
                expect(name + ", report of " + level, level, tracker.onIndex(reported, reportFlags));
            }
            index = reported;
            if (pauses) {
                tracker.settle(index, true);
            }
        }
        if (pauses) {
            expect(name + ", learned step", step, predictor.step());
        }
    }

    /** With the scale off the tracker must behave as the predictor alone. */
    private static void offEqualsPredictor() {
        Random random = new Random(1);
        ReceiverScale off = new ReceiverScale(0, 100, ReceiverScale.OFF);
        for (int run = 0; run < 2000; run++) {
            int index = random.nextInt(101);
            VolumePredictor alone = predictor(off, index);
            VolumePredictor behind = predictor(off, index);
            ScaledTracker tracker = new ScaledTracker(off, behind, index);
            for (int i = 0; i < 40; i++) {
                if (random.nextInt(3) == 0) {
                    boolean learn = random.nextInt(5) != 0;
                    expect("off, settle", alone.settle(index, learn) ? 1 : 0,
                            tracker.settle(index, learn) ? 1 : 0);
                } else {
                    index = Math.max(0, Math.min(100, index + random.nextInt(7) - 3));
                    int flags = new int[] {PRESS, REPORT, -1}[random.nextInt(3)];
                    expect("off, shown", alone.onIndex(index), tracker.onIndex(index, flags));
                    expect("off, key", alone.wasKeyPress() ? 1 : 0, tracker.wasKeyPress() ? 1 : 0);
                }
                expect("off, step", alone.step(), behind.step());
            }
        }
    }
}
