package io.github.domanell.arcvolume;

import android.app.Activity;
import android.media.AudioManager;
import android.os.Bundle;
import android.widget.LinearLayout;

/**
 * Volume bar settings: whether the badge shows a level bar above the number, and the level at
 * which the bar is full. Like TV settings, every change is saved at once and Back just leaves
 * the screen.
 */
public class BarActivity extends Activity {
    private static final int FAST_AFTER_REPEATS = 5;
    private static final int FAST_STEP = 5;

    private int minLevel;
    private int maxLevel;
    private Ui.Row barRow;
    private Ui.Row autoRow;
    private Ui.Row maxRow;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AudioManager audio = getSystemService(AudioManager.class);
        minLevel = audio.getStreamMinVolume(AudioManager.STREAM_MUSIC);
        maxLevel = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);

        LinearLayout column = Ui.screen(this);
        Ui.add(column, Ui.title(this, "Volume bar"), 0);
        Ui.add(column, Ui.bodyMuted(this, "A vertical bar above the number that fills with the "
                + "volume level. It follows the number when you move it in Position and size."),
                Ui.GAP);

        barRow = Ui.switchRow(this, "Show volume bar", v -> toggleBar());
        Ui.add(column, barRow.view, Ui.SECTION);
        autoRow = Ui.switchRow(this, "Automatic maximum", v -> toggleAuto());
        Ui.add(column, autoRow.view, Ui.GAP);
        maxRow = Ui.stepperRow(this, "Maximum level", this::changeMax);
        Ui.add(column, maxRow.view, Ui.GAP);

        update();
        barRow.view.requestFocus();
    }

    private void toggleBar() {
        AppSettings.prefs(this).edit()
                .putBoolean(AppSettings.KEY_BAR, !AppSettings.bar(this)).apply();
        update();
    }

    /** Switching to manual fixes the current maximum, so the bar stays as it is until changed. */
    private void toggleAuto() {
        boolean manual = AppSettings.barMax(this) == AppSettings.BAR_MAX_AUTO;
        AppSettings.prefs(this).edit()
                .putInt(AppSettings.KEY_BAR_MAX, manual ? maxLevel : AppSettings.BAR_MAX_AUTO)
                .apply();
        update();
    }

    /** A held key moves the maximum faster, since the range can be 100 levels wide. */
    private void changeMax(int direction, int repeats) {
        int amount = repeats >= FAST_AFTER_REPEATS ? FAST_STEP : 1;
        int max = VolumeBadgeView.clamp(currentMax() + direction * amount, minLevel + 1, maxLevel);
        AppSettings.prefs(this).edit().putInt(AppSettings.KEY_BAR_MAX, max).apply();
        update();
    }

    private int currentMax() {
        int max = AppSettings.barMax(this);
        return max == AppSettings.BAR_MAX_AUTO ? maxLevel
                : VolumeBadgeView.clamp(max, minLevel + 1, maxLevel);
    }

    private void update() {
        boolean bar = AppSettings.bar(this);
        boolean auto = AppSettings.barMax(this) == AppSettings.BAR_MAX_AUTO;
        int max = currentMax();
        barRow.toggle.setChecked(bar);
        barRow.setSummary(bar ? "On" : "Off: only the number is shown.");

        autoRow.setEnabled(bar);
        autoRow.toggle.setChecked(auto);
        autoRow.setSummary(auto ? "On: the bar is full at " + maxLevel + ", the highest level "
                + "the TV reports. If your soundbar tops out lower, the bar never fills."
                : "Off: the bar is full at the level below.");

        maxRow.setEnabled(bar && !auto);
        if (auto) {
            maxRow.setValue(String.valueOf(max));
            maxRow.setSummary("");
        } else {
            maxRow.setValue(Ui.stepperValue(String.valueOf(max),
                    max > minLevel + 1, max < maxLevel));
            maxRow.setSummary("Left/Right to change. Set it to the highest number "
                    + "the soundbar shows.");
        }
    }
}
