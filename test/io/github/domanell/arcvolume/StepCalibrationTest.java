package io.github.domanell.arcvolume;

import java.util.ArrayList;
import java.util.List;

/** Checks which presses the guided step measurement accepts. */
public final class StepCalibrationTest {
    private static final int MAX = 100;
    private static final int UNKNOWN = VolumePredictor.UNKNOWN;

    private final StepCalibration calibration;
    private int level;

    private StepCalibrationTest(int level) {
        this.level = level;
        calibration = new StepCalibration(level, MAX, MAX);
    }

    /** Presses that settle together; {@code keys} is 0 when the TV hides the keys from the app. */
    private void presses(int keys, int volumeChanges, int delta) {
        for (int i = 0; i < keys; i++) {
            calibration.onKeyPress();
        }
        for (int i = 0; i < volumeChanges; i++) {
            calibration.onVolumeChange();
        }
        level += delta;
        calibration.onSettled(level);
    }

    /** One press: the TV's own change, then the soundbar's report. */
    private void press(int delta) {
        presses(1, 2, delta);
    }

    private void expectResult(String when, int result, int matches, int presses) {
        expect(when + ", result", result, calibration.result());
        expect(when + ", matches", matches, calibration.matches());
        expect(when + ", presses", presses, calibration.presses());
    }

    private static void expect(String what, Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError(what + ": expected " + expected + ", got " + actual);
        }
    }

    public static void main(String[] args) {
        List<String> failures = new ArrayList<>();
        run(failures, "presses that agree", StepCalibrationTest::agreeingPresses);
        run(failures, "presses that disagree", StepCalibrationTest::disagreeingPresses);
        run(failures, "quick presses", StepCalibrationTest::quickPresses);
        run(failures, "held key", StepCalibrationTest::heldKey);
        run(failures, "too many changes", StepCalibrationTest::tooManyChanges);
        run(failures, "failure", StepCalibrationTest::failure);
        run(failures, "last press decides", StepCalibrationTest::lastPressDecides);
        run(failures, "maximum volume", StepCalibrationTest::maximumVolume);
        run(failures, "press without a change", StepCalibrationTest::pressWithoutChange);
        run(failures, "step above the limit", StepCalibrationTest::stepAboveLimit);
        if (!failures.isEmpty()) {
            throw new AssertionError(failures.size() + " failed:\n" + String.join("\n", failures));
        }
        System.out.println("StepCalibrationTest passed");
    }

    private static void run(List<String> failures, String name, Runnable test) {
        try {
            test.run();
        } catch (AssertionError e) {
            failures.add(name + ": " + e.getMessage());
        }
    }

    private static void agreeingPresses() {
        for (int keys = 0; keys <= 1; keys++) {
            for (int step : new int[] {1, 2, 5, -3}) {
                StepCalibrationTest tv = new StepCalibrationTest(50);
                tv.expectResult("start", UNKNOWN, 0, 0);
                tv.presses(keys, 2, step);
                tv.expectResult("one press", UNKNOWN, 1, 1);
                expect("step of the press", Math.abs(step), tv.calibration.lastStep());
                tv.presses(keys, 2, step);
                tv.expectResult("two presses", UNKNOWN, 2, 2);
                tv.presses(keys, 2, step);
                tv.expectResult("three presses", Math.abs(step), 3, 3);
                expect("failed", false, tv.calibration.failed());
            }
        }
    }

    private static void disagreeingPresses() {
        StepCalibrationTest tv = new StepCalibrationTest(50);
        tv.press(2);
        tv.press(2);
        tv.press(3);
        tv.expectResult("another step", UNKNOWN, 1, 3);
        tv.press(3);
        tv.press(3);
        tv.expectResult("three in a row", 3, 3, 5);
    }

    private static void quickPresses() {
        StepCalibrationTest tv = new StepCalibrationTest(50);
        tv.presses(2, 4, 6);
        tv.expectResult("two presses by 3", UNKNOWN, 1, 1);
        expect("step of each press", 3, tv.calibration.lastStep());
        tv.presses(2, 4, 5);
        tv.expectResult("a change that does not divide", UNKNOWN, 0, 2);
        expect("step of the presses", UNKNOWN, tv.calibration.lastStep());
        tv.press(3);
        tv.expectResult("the next press", UNKNOWN, 1, 3);
    }

    private static void heldKey() {
        StepCalibrationTest tv = new StepCalibrationTest(50);
        tv.press(2);
        tv.calibration.onKeyRepeat();
        tv.press(2);
        tv.expectResult("held key", UNKNOWN, 0, 2);
        tv.press(2);
        tv.expectResult("press after the hold", UNKNOWN, 1, 3);
    }

    /** One press changes the volume at most twice, so more changes hide other presses. */
    private static void tooManyChanges() {
        StepCalibrationTest tv = new StepCalibrationTest(20);
        tv.presses(0, 3, 4);
        tv.expectResult("three changes without keys", UNKNOWN, 0, 1);
        tv.presses(1, 3, 4);
        tv.expectResult("three changes for one key", UNKNOWN, 0, 2);
        tv.presses(2, 5, 4);
        tv.expectResult("five changes for two keys", UNKNOWN, 0, 3);
        tv.presses(1, 1, 4);
        tv.expectResult("one change", UNKNOWN, 1, 4);
    }

    private static void failure() {
        StepCalibrationTest tv = new StepCalibrationTest(20);
        for (int i = 1; i <= StepCalibration.MAX_PRESSES; i++) {
            expect("failed before press " + i, false, tv.calibration.failed());
            tv.press(i % 2 == 0 ? 2 : 3);
        }
        expect("failed", true, tv.calibration.failed());
        tv.press(2);
        tv.press(2);
        tv.expectResult("presses after the failure", UNKNOWN, 1, StepCalibration.MAX_PRESSES);
    }

    private static void lastPressDecides() {
        StepCalibrationTest tv = new StepCalibrationTest(20);
        for (int step : new int[] {2, 3, 2, 4, 4, 4}) {
            tv.press(step);
        }
        tv.expectResult("agreement on the last press", 4, 3, StepCalibration.MAX_PRESSES);
        expect("failed", false, tv.calibration.failed());
    }

    /** A press that reaches the maximum may be cut short, so it is not measured. */
    private static void maximumVolume() {
        expect("start at the maximum", true, new StepCalibrationTest(MAX).calibration.atLimit());
        StepCalibrationTest tv = new StepCalibrationTest(MAX - 5);
        expect("start below the maximum", false, tv.calibration.atLimit());
        tv.press(3);
        tv.press(2);
        tv.expectResult("press up to the maximum", UNKNOWN, 1, 1);
        expect("at the maximum", true, tv.calibration.atLimit());
        tv.presses(0, 0, 0);
        expect("hidden key at the maximum", true, tv.calibration.atLimit());
        tv.press(-10);
        expect("below the maximum again", false, tv.calibration.atLimit());
        tv.expectResult("press down", UNKNOWN, 1, 2);
        expect("step down", 10, tv.calibration.lastStep());
    }

    private static void pressWithoutChange() {
        StepCalibrationTest tv = new StepCalibrationTest(50);
        tv.press(2);
        tv.presses(1, 0, 0);
        expect("key without a change", true, tv.calibration.atLimit());
        tv.expectResult("key without a change", UNKNOWN, 1, 1);
        tv.presses(0, 1, 0);
        expect("change back without a key", false, tv.calibration.atLimit());
        tv.presses(0, 2, 2);
        tv.expectResult("the next press", UNKNOWN, 2, 2);
    }

    private static void stepAboveLimit() {
        StepCalibration calibration = new StepCalibration(50, MAX, 10);
        calibration.onSettled(60);
        expect("the largest step", 10, calibration.lastStep());
        calibration.onSettled(71);
        expect("a larger change", UNKNOWN, calibration.lastStep());
        expect("presses", 2, calibration.presses());
    }
}
