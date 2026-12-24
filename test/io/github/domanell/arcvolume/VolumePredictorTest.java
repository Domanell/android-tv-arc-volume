package io.github.domanell.arcvolume;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Checks how {@link VolumePredictor} learns the step and which level it shows. */
public final class VolumePredictorTest {
    private static final int MIN = 0;
    private static final int MAX = 100;

    private final VolumePredictor predictor;
    private int level;

    private VolumePredictorTest(int level, int step, boolean learning) {
        this.level = level;
        predictor = new VolumePredictor(level, step, step != VolumePredictor.UNKNOWN, learning,
                MIN, MAX);
    }

    /** One burst: the index takes these values, then stops changing. */
    private boolean burst(boolean learn, int... indexes) {
        for (int index : indexes) {
            predictor.onIndex(index);
            level = index;
        }
        return predictor.settle(level, learn);
    }

    /** One isolated press: the TV moves by one, the soundbar's report completes the step. */
    private boolean press(int step) {
        int direction = Integer.signum(step);
        return Math.abs(step) == 1 ? burst(true, level + step)
                : burst(true, level + direction, level + step);
    }

    private void expectStep(String when, int step, boolean determined) {
        expect(when + ", step", step, predictor.step());
        expect(when + ", determined", determined, predictor.determined());
    }

    private static void expect(String what, Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError(what + ": expected " + expected + ", got " + actual);
        }
    }

    public static void main(String[] args) {
        List<String> failures = new ArrayList<>();
        run(failures, "larger step", VolumePredictorTest::learnsLargerStep);
        run(failures, "step of 1", VolumePredictorTest::learnsStepOfOne);
        run(failures, "replaced step", VolumePredictorTest::replacesDeterminedStep);
        run(failures, "step set by hand", VolumePredictorTest::keepsManualStep);
        run(failures, "burst that is not evidence", VolumePredictorTest::ignoresExcludedBurst);
        run(failures, "different steps", VolumePredictorTest::restartsOnAnotherStep);
        run(failures, "not one isolated press", VolumePredictorTest::ignoresOtherBursts);
        run(failures, "changed settings", VolumePredictorTest::configureDropsEvidence);
        run(failures, "unknown step", VolumePredictorTest::unknownStep);
        run(failures, "shown level", VolumePredictorTest::showsNextLevel);
        run(failures, "ends of the range", VolumePredictorTest::rangeEnds);
        run(failures, "shown level with a step of 1", VolumePredictorTest::showsIndexAsIs);
        if (!failures.isEmpty()) {
            throw new AssertionError(failures.size() + " failed:\n" + String.join("\n", failures));
        }
        System.out.println("VolumePredictorTest passed");
    }

    private static void run(List<String> failures, String name, Runnable test) {
        try {
            test.run();
        } catch (AssertionError e) {
            failures.add(name + ": " + e.getMessage());
        }
    }

    private static void learnsLargerStep() {
        for (int step : new int[] {2, 3, -2, -5}) {
            VolumePredictorTest tv = new VolumePredictorTest(50, VolumePredictor.UNKNOWN, true);
            expect("first press by " + step + " learns", false, tv.press(step));
            tv.expectStep("one press by " + step, 1, false);
            expect("second press by " + step + " learns", true, tv.press(step));
            tv.expectStep("two presses by " + step, Math.abs(step), true);
            expect("a known step is learned again", false, tv.press(step));
        }
    }

    /** Two quick presses with a step of 1 look like a step of 2, so 1 needs more presses. */
    private static void learnsStepOfOne() {
        VolumePredictorTest tv = new VolumePredictorTest(50, VolumePredictor.UNKNOWN, true);
        expect("first press learns", false, tv.press(1));
        expect("second press learns", false, tv.press(1));
        tv.expectStep("two presses", 1, false);
        expect("third press learns", true, tv.press(1));
        tv.expectStep("three presses", 1, true);
        expect("a known step is learned again", false, tv.press(1));
    }

    private static void replacesDeterminedStep() {
        for (int next : new int[] {1, 3}) {
            VolumePredictorTest tv = new VolumePredictorTest(50, 2, true);
            for (int i = 1; i <= 3; i++) {
                expect("press " + i + " by " + next + " learns", false, tv.press(next));
                tv.expectStep("press " + i + " by " + next, 2, true);
            }
            expect("press 4 by " + next + " learns", true, tv.press(next));
            tv.expectStep("press 4 by " + next, next, true);
        }
    }

    private static void keepsManualStep() {
        VolumePredictorTest tv = new VolumePredictorTest(50, 2, false);
        for (int i = 1; i <= 8; i++) {
            expect("press " + i + " learns", false, tv.press(3));
            tv.expectStep("press " + i, 2, true);
        }
        tv.predictor.configure(2, true, true);
        for (int i = 1; i <= 3; i++) {
            expect("press " + i + " after learning is on again", false, tv.press(3));
        }
    }

    private static void ignoresExcludedBurst() {
        VolumePredictorTest tv = new VolumePredictorTest(50, VolumePredictor.UNKNOWN, true);
        for (int i = 0; i < 5; i++) {
            expect("excluded burst learns", false, tv.burst(false, tv.level + 1, tv.level + 2));
        }
        expect("first press learns", false, tv.press(2));
        tv.burst(false, tv.level + 1, tv.level + 2);
        expect("press after an excluded burst learns", false, tv.press(2));
        expect("second press in a row learns", true, tv.press(2));
    }

    private static void restartsOnAnotherStep() {
        VolumePredictorTest tv = new VolumePredictorTest(50, VolumePredictor.UNKNOWN, true);
        for (int step : new int[] {2, 3, 2, 3, 1, 1, 2}) {
            expect("press by " + step + " learns", false, tv.press(step));
        }
        tv.expectStep("presses that disagree", 1, false);
        expect("second press by 2 in a row learns", true, tv.press(2));
        tv.expectStep("two presses that agree", 2, true);
    }

    /** Each of these bursts from 50 is no evidence and breaks the run of agreeing presses. */
    private static void ignoresOtherBursts() {
        int[][] bursts = {
            {},                 // no change
            {52},               // only a report, or the soundbar's own remote
            {52, 54},           // two reports
            {51, 52, 54},       // two quick presses
            {51, 50},           // up and down
            {51, 48},           // up, then a report below the start
        };
        for (int[] burst : bursts) {
            String name = Arrays.toString(burst);
            VolumePredictorTest tv = new VolumePredictorTest(48, VolumePredictor.UNKNOWN, true);
            expect("press before " + name + " learns", false, tv.press(2));
            expect(name + " learns", false, tv.burst(true, burst));
            expect(name + " again learns", false, repeat(tv, burst));
            expect("press after " + name + " learns", false, tv.press(2));
            tv.expectStep("after " + name, 1, false);
            expect("second press after " + name + " learns", true, tv.press(2));
        }
    }

    private static boolean repeat(VolumePredictorTest tv, int[] burst) {
        int shift = tv.level - 50;
        boolean learned = false;
        for (int i = 0; i < 4; i++) {
            int[] shifted = new int[burst.length];
            for (int j = 0; j < burst.length; j++) {
                shifted[j] = burst[j] + shift;
            }
            learned |= tv.burst(true, shifted);
            shift = tv.level - 50;
        }
        return learned;
    }

    private static void configureDropsEvidence() {
        VolumePredictorTest tv = new VolumePredictorTest(50, VolumePredictor.UNKNOWN, true);
        tv.press(2);
        tv.predictor.configure(VolumePredictor.UNKNOWN, false, true);
        expect("first press after the change learns", false, tv.press(2));
        expect("second press after the change learns", true, tv.press(2));
        tv.predictor.configure(4, true, false);
        tv.expectStep("step set by hand", 4, true);
        expect("learning", false, tv.predictor.learning());
    }

    private static void unknownStep() {
        VolumePredictor predictor =
                new VolumePredictor(50, VolumePredictor.UNKNOWN, true, true, MIN, MAX);
        expect("step", VolumePredictor.DEFAULT_STEP, predictor.step());
        expect("determined", false, predictor.determined());
    }

    private static void showsNextLevel() {
        for (int direction : new int[] {1, -1}) {
            VolumePredictor predictor = new VolumePredictor(50, 3, true, true, MIN, MAX);
            /* {change of the index, change of the shown level, looks like a key press} */
            int[][] rows = {
                {1, 3, 1}, {3, 3, 0},           // one press and its report
                {4, 6, 1}, {5, 6, 1}, {6, 6, 0}, // a report counted in two parts
                {7, 9, 1}, {10, 12, 1},         // the next press comes before the report
            };
            for (int[] row : rows) {
                int index = 50 + direction * row[0];
                expect("level at " + index, 50 + direction * row[1], predictor.onIndex(index));
                expect("key press at " + index, row[2] == 1, predictor.wasKeyPress());
            }
        }
    }

    private static void rangeEnds() {
        VolumePredictor up = new VolumePredictor(99, 3, true, true, MIN, MAX);
        expect("level above the maximum", MAX, up.onIndex(100));
        VolumePredictor down = new VolumePredictor(11, 3, true, true, 10, MAX);
        expect("level below the minimum", 10, down.onIndex(10));
    }

    private static void showsIndexAsIs() {
        VolumePredictor predictor =
                new VolumePredictor(50, VolumePredictor.UNKNOWN, false, true, MIN, MAX);
        for (int index : new int[] {51, 53, 52, 60}) {
            expect("level", index, predictor.onIndex(index));
            expect("key press", true, predictor.wasKeyPress());
        }
    }
}
