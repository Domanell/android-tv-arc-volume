package io.github.domanell.arcvolume;

/**
 * Replays recorded event sequences through {@link HalfStepTracker}. Each row is
 * {previous index, index, flags, expected level in half-units}; 4097 is a key press handled by
 * the TV, 256 a soundbar report, -1 no flags.
 */
public final class HalfStepReplayTest {
    private static int failures;

    public static void main(String[] args) {
        /* Issue 6, series 1: TV remote, five presses, TV index starts at 52. */
        replay("issue 6 series 1", 52, new int[][] {
            {52, 53, 4097, 105}, {53, 54, 4097, 106}, {54, 55, 4097, 107}, {55, 54, 256, 107},
            {54, 55, 4097, 108}, {55, 56, 4097, 109}, {56, 55, 256, 109},
        });
        /* Issue 6, series 2: receiver remote, only reports arrive and each one is taken as is. */
        replay("issue 6 series 2", 55, new int[][] {{55, 56, 256, 112}, {56, 57, 256, 114}});
        /* Recorded on the TCL TV: a rapid up, down, up, then a soundbar report that is not a
           half step of the estimate. */
        replay("TCL up-down-up", 22, new int[][] {
            {22, 23, 4097, 45}, {23, 22, 4097, 44}, {22, 23, 4097, 45}, {23, 24, 256, 48},
        });
        /* Without flags the index is shown as it is. */
        replay("no flags", 57, new int[][] {{57, 58, -1, 116}, {58, 57, 4097, 115}});
        check("settle adopts a missed index", settled(22, 25) == 50);
        check("clamped to the minimum", new HalfStepTracker(0, 0, 100).onIndex(1, 0, 4097) == 0);
        check("clamped to the maximum", new HalfStepTracker(100, 0, 100).onIndex(99, 100, 4097) == 200);
        check("key press flag", HalfStepTracker.isKeyPress(4097) && !HalfStepTracker.isKeyPress(256)
                && HalfStepTracker.isKeyPress(HalfStepTracker.NO_FLAGS));

        /* A receiver that never reports: half a level per press, a report replaces the estimate. */
        HalfStepTracker silent = new HalfStepTracker(50, 0, 100);
        int index = 50;
        int shown = 100;
        for (int i = 1; i <= 40; i++) {
            shown = silent.onIndex(index, index + 1, 4097);
            index++;
            check("silent press " + i + " moves by half a level", shown == 100 + i);
        }
        shown = silent.onIndex(index, index - 1, 256);
        check("a report replaces the estimate", shown == 2 * (index - 1));

        if (failures > 0) {
            System.out.println(failures + " FAILED");
            System.exit(1);
        }
        System.out.println("all passed");
    }

    private static int settled(int start, int next) {
        return new HalfStepTracker(start, 0, 100).settle(next);
    }

    private static void replay(String name, int start, int[][] rows) {
        HalfStepTracker tracker = new HalfStepTracker(start, 0, 100);
        for (int i = 0; i < rows.length; i++) {
            int shown = tracker.onIndex(rows[i][0], rows[i][1], rows[i][2]);
            check(name + " event " + (i + 1) + " shows " + shown / 2.0 + ", expected "
                    + rows[i][3] / 2.0, shown == rows[i][3]);
        }
    }

    private static void check(String what, boolean ok) {
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + what);
        }
    }
}
