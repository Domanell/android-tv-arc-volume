package io.github.domanell.arcvolume;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Bundle;
import android.widget.LinearLayout;

/**
 * Volume tracking mode, step and receiver scale settings. Changes are saved at once, and the
 * screen follows a step the service detects while it is open.
 */
public class VolumeTrackingActivity extends Activity {
    private static final int REQUEST_CALIBRATION = 1;

    /* SharedPreferences keeps listeners weakly, so the field holds it. */
    private final SharedPreferences.OnSharedPreferenceChangeListener stepListener =
            (prefs, key) -> update();

    /** A held key changes the receiver maximum faster after this many repeats. */
    private static final int FAST_AFTER_REPEATS = 5;
    private static final int FAST_STEP = 5;

    private AudioManager audio;
    private Ui.Row modeRow;
    private Ui.Row stepRow;
    private Ui.Row calibrateRow;
    private Ui.Row scaleRow;
    private Ui.Row receiverMaxRow;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        audio = getSystemService(AudioManager.class);

        LinearLayout column = Ui.screen(this);
        Ui.add(column, Ui.title(this, "Volume tracking"), 0);
        Ui.add(column, Ui.bodyMuted(this, "In automatic and manual modes, the step is how many "
                + "volume levels the soundbar moves per remote press. ARC Volume uses it to "
                + "show the new number right away, before the soundbar confirms it."), Ui.GAP);
        modeRow = Ui.stepperRow(this, "Tracking mode", this::changeMode);
        Ui.add(column, modeRow.view, Ui.SECTION);
        stepRow = Ui.stepperRow(this, "Step per press", this::changeStep);
        Ui.add(column, stepRow.view, Ui.GAP);
        calibrateRow = Ui.row(this, "Measure step now", v -> startActivityForResult(
                new Intent(this, CalibrationActivity.class), REQUEST_CALIBRATION));
        calibrateRow.setSummary("Instead of waiting: press Volume up "
                + StepCalibration.MATCHES_NEEDED + " times with short pauses.");
        Ui.add(column, calibrateRow.view, Ui.GAP);
        scaleRow = Ui.switchRow(this, "Receiver scale", v -> toggleScale());
        Ui.add(column, scaleRow.view, Ui.SECTION);
        receiverMaxRow = Ui.stepperRow(this, "Receiver maximum", this::changeReceiverMax);
        Ui.add(column, receiverMaxRow.view, Ui.GAP);

        update();
        modeRow.view.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppSettings.prefs(this).registerOnSharedPreferenceChangeListener(stepListener);
        update();
    }

    @Override
    protected void onPause() {
        AppSettings.prefs(this).unregisterOnSharedPreferenceChangeListener(stepListener);
        super.onPause();
    }

    /** A measured step replaces the current one and keeps the mode. */
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_CALIBRATION || resultCode != RESULT_OK || data == null) {
            return;
        }
        int step = data.getIntExtra(CalibrationActivity.EXTRA_STEP, VolumePredictor.UNKNOWN);
        if (step != VolumePredictor.UNKNOWN) {
            AppSettings.prefs(this).edit().putInt(AppSettings.KEY_STEP, step).apply();
        }
    }

    /** Selects one mode while retaining the manual step for the next time it is chosen. */
    private void changeMode(int direction) {
        int mode = AppSettings.reportedVolumeMode(this) ? 2 : AppSettings.stepManual(this) ? 1 : 0;
        int next = Math.max(0, Math.min(2, mode + direction));
        if (next == mode) {
            return;
        }
        SharedPreferences.Editor editor = AppSettings.prefs(this).edit();
        if (next == 2) {
            editor.putBoolean(AppSettings.KEY_REPORTED_VOLUME_MODE, true);
        } else {
            editor.putBoolean(AppSettings.KEY_STEP_MANUAL, next == 1)
                    .putBoolean(AppSettings.KEY_REPORTED_VOLUME_MODE, false);
        }
        editor.apply();
    }

    /**
     * The stepper runs 0.5, 1, 2, 3, ...; 0.5 is a step of 1 with the half-step flag set, so
     * it exists only in the manual mode.
     */
    private void changeStep(int direction) {
        int maxStep = maxStep();
        SharedPreferences.Editor editor = AppSettings.prefs(this).edit();
        if (AppSettings.halfStep(this)) {
            if (direction > 0) {
                editor.putBoolean(AppSettings.KEY_STEP_HALF, false);
            }
        } else if (direction < 0 && currentStep() == 1) {
            editor.putBoolean(AppSettings.KEY_STEP_HALF, true);
        } else {
            editor.putInt(AppSettings.KEY_STEP,
                    VolumeBadgeView.clamp(currentStep() + direction, 1, maxStep));
        }
        editor.apply();
    }

    private int maxStep() {
        ReceiverScale scale = AppSettings.receiverScale(this, audio);
        return scale.max() - scale.min();
    }

    private void toggleScale() {
        saveScale(!AppSettings.receiverScaleOn(this), AppSettings.receiverMax(this));
    }

    private void changeReceiverMax(int direction, int repeats) {
        int amount = repeats >= FAST_AFTER_REPEATS ? FAST_STEP : 1;
        int max = AppSettings.receiverMax(this);
        int next = VolumeBadgeView.clamp(max + direction * amount,
                AppSettings.MIN_RECEIVER_MAX, AppSettings.MAX_RECEIVER_MAX);
        if (next != max) {
            saveScale(true, next);
        }
    }

    /**
     * A learned step counts levels of the scale it was learned on, so it is learned again. A
     * manual step is kept, but not above the scale's maximum.
     */
    private void saveScale(boolean on, int max) {
        SharedPreferences.Editor editor = AppSettings.prefs(this).edit()
                .putBoolean(AppSettings.KEY_RECEIVER_SCALE, on)
                .putInt(AppSettings.KEY_RECEIVER_MAX, max);
        if (!AppSettings.stepManual(this)) {
            editor.remove(AppSettings.KEY_STEP);
        } else if (on && currentStep() > max) {
            editor.putInt(AppSettings.KEY_STEP, max);
        }
        editor.apply();
    }

    private int currentStep() {
        int step = AppSettings.step(this);
        return step == VolumePredictor.UNKNOWN ? VolumePredictor.DEFAULT_STEP : step;
    }

    private void update() {
        boolean manual = AppSettings.stepManual(this);
        boolean half = AppSettings.halfStep(this);
        boolean determined = AppSettings.step(this) != VolumePredictor.UNKNOWN;
        int step = currentStep();
        int maxStep = maxStep();
        boolean reported = AppSettings.reportedVolumeMode(this);
        int mode = reported ? 2 : manual ? 1 : 0;
        String[] names = {"Automatic step", "Manual step", "Reported volume"};
        modeRow.setValue(Ui.stepperValue(names[mode], mode > 0, mode < 2));
        modeRow.setSummary(reported
                ? "Shows the last volume reported by the audio device, without using a step "
                        + "to predict the next value, so updates may be delayed. Needs a TV that "
                        + "marks HDMI audio updates (supported on TCL); otherwise no number is "
                        + "shown."
                : manual ? "Immediately updates the displayed value using the step you choose."
                : "Automatically detects the volume step after a few presses and immediately "
                        + "updates the displayed value using that step.");
        stepRow.setEnabled(!reported && manual);
        calibrateRow.setEnabled(!reported && !half);
        if (half) {
            stepRow.setValue(Ui.stepperValue("0.5", false, true));
            stepRow.setSummary("Experimental, for receivers that move 0.5 per press. Needs a TV "
                    + "that marks remote presses (supported on TCL); otherwise the number stays "
                    + "whole.");
        } else if (manual) {
            stepRow.setValue(Ui.stepperValue(String.valueOf(step), true, step < maxStep));
            stepRow.setSummary("Left/Right to change. Below 1 is the experimental half step.");
        } else {
            stepRow.setValue(String.valueOf(step));
            stepRow.setSummary(determined ? "Determined"
                    : "Not found yet, using " + VolumePredictor.DEFAULT_STEP);
        }

        boolean halfActive = AppSettings.halfStepActive(this);
        boolean scaleActive = AppSettings.receiverScaleActive(this);
        int receiverMax = AppSettings.receiverMax(this);
        scaleRow.setEnabled(!halfActive);
        scaleRow.toggle.setChecked(scaleActive);
        scaleRow.setSummary(halfActive ? "Not available with the 0.5 step."
                : "Shows the number on your receiver's own scale, for example 0 to 74. Not needed "
                        + "if the numbers match without it.");
        Ui.show(receiverMaxRow.view, scaleActive);
        receiverMaxRow.setValue(Ui.stepperValue(String.valueOf(receiverMax),
                receiverMax > AppSettings.MIN_RECEIVER_MAX,
                receiverMax < AppSettings.MAX_RECEIVER_MAX));
        receiverMaxRow.setSummary("Left/Right to change. Set it to the highest number the "
                + "receiver can show, for example 74.");
    }
}
