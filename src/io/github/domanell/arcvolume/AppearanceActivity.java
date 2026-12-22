package io.github.domanell.arcvolume;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Rect;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/**
 * How the number box and the volume bar look. They are two separate elements, each with its
 * own position, size, color and background; the hide delay is shared. Previews of both sit at
 * their real overlay coordinates, follow every setting and show the current volume level, which
 * they update once a volume change has settled. Like TV settings, every change is saved at once
 * and Back just leaves the screen.
 *
 * <p>The panel is one vertical list, so Up/Down is the only focus movement. Left/Right change
 * stepper rows. OK on a Position row enters movement mode for that element: the panel hides,
 * the arrows move the element, OK saves the new position and Back puts the element back where
 * the move started. The panel sits on the side of the screen away from the elements.
 */
public class AppearanceActivity extends Activity {
    /** The preview waits this long after the last volume event, like the service's settle. */
    private static final long LEVEL_SETTLE_MS = 400;
    /** A held key moves a stepper value faster after this many repeats. */
    private static final int FAST_AFTER_REPEATS = 5;
    private static final int FAST_STEP = 5;
    private static final int SIZE_STEP_DP = 2;
    private static final int BAR_HEIGHT_STEP_DP = 4;
    private static final String GRADIENT_NAME = "Green to red";

    private FrameLayout root;
    private VolumeBadgeView badge;
    private VolumeBarView barView;
    private ScrollView panelScroll;
    private TextView moveHint;
    private Ui.Row positionRow;
    private Ui.Row widthRow;
    private Ui.Row heightRow;
    private Ui.Row textRow;
    private Ui.Row colorRow;
    private Ui.Row backgroundRow;
    private Ui.Row barRow;
    private Ui.Row barPositionRow;
    private Ui.Row barWidthRow;
    private Ui.Row barHeightRow;
    private Ui.Row barDirectionRow;
    private Ui.Row barStyleRow;
    private Ui.Row barSegmentsRow;
    private Ui.Row barCornersRow;
    private Ui.Row barFillRow;
    private Ui.Row barColorRow;
    private Ui.Row barBackgroundRow;
    private Ui.Row autoMaxRow;
    private Ui.Row maxRow;
    private Ui.Row hideRow;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable levelRunnable = this::update;
    private final LevelReceiver levelReceiver = new LevelReceiver(this);
    private AudioManager audio;
    private ReceiverScale scale;
    private int minLevel;
    private int maxLevel;
    private int rightDp;
    private int topDp;
    private boolean barOn;
    private int barRightDp;
    private int barTopDp;
    /** Movement mode is on; {@link #movingBar} says which element moves. */
    private boolean moving;
    private boolean movingBar;
    private int moveStartRightDp;
    private int moveStartTopDp;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        audio = getSystemService(AudioManager.class);
        scale = AppSettings.receiverScale(this, audio);
        minLevel = scale.min();
        maxLevel = scale.max();
        loadPlacement();
        barOn = AppSettings.bar(this);

        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BACKGROUND);
        setContentView(root);

        badge = new VolumeBadgeView(this);
        badge.setAlpha(VolumeBadgeView.OVERLAY_ALPHA);
        root.addView(badge, topLeft());
        barView = new VolumeBarView(this);
        barView.setAlpha(VolumeBadgeView.OVERLAY_ALPHA);
        root.addView(barView, topLeft());

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 24);
        panel.setPadding(pad, pad, pad, pad);
        Ui.add(panel, Ui.title(this, "Appearance"), 0);

        Ui.add(panel, Ui.heading(this, "Number"), Ui.SECTION);
        positionRow = Ui.row(this, "Position", v -> startMoving(false));
        Ui.add(panel, positionRow.view, Ui.GAP);
        widthRow = Ui.stepperRow(this, "Width", (direction, repeats) -> putInt(
                AppSettings.KEY_WIDTH_DP, AppSettings.widthDp(this)
                        + direction * amount(repeats, SIZE_STEP_DP),
                AppSettings.MIN_WIDTH_DP, AppSettings.MAX_WIDTH_DP));
        Ui.add(panel, widthRow.view, Ui.GAP);
        heightRow = Ui.stepperRow(this, "Height", (direction, repeats) -> putInt(
                AppSettings.KEY_HEIGHT_DP, AppSettings.heightDp(this)
                        + direction * amount(repeats, SIZE_STEP_DP),
                AppSettings.MIN_HEIGHT_DP, AppSettings.MAX_HEIGHT_DP));
        Ui.add(panel, heightRow.view, Ui.GAP);
        textRow = Ui.stepperRow(this, "Number size", (direction, repeats) -> putInt(
                AppSettings.KEY_TEXT_SP, AppSettings.textSp(this) + direction * amount(repeats, 1),
                AppSettings.MIN_TEXT_SP, AppSettings.MAX_TEXT_SP));
        Ui.add(panel, textRow.view, Ui.GAP);
        colorRow = Ui.stepperRow(this, "Color", this::changeColor);
        Ui.add(panel, colorRow.view, Ui.GAP);
        backgroundRow = Ui.stepperRow(this, "Background", this::changeBackground);
        Ui.add(panel, backgroundRow.view, Ui.GAP);

        Ui.add(panel, Ui.heading(this, "Volume bar"), Ui.BLOCK);
        barRow = Ui.switchRow(this, "Show volume bar", v -> toggleBar());
        Ui.add(panel, barRow.view, Ui.GAP);
        barPositionRow = Ui.row(this, "Position", v -> startMoving(true));
        Ui.add(panel, barPositionRow.view, Ui.GAP);
        barWidthRow = Ui.stepperRow(this, "Width", (direction, repeats) -> putInt(
                AppSettings.KEY_BAR_WIDTH_DP, AppSettings.barWidthDp(this)
                        + direction * amount(repeats, SIZE_STEP_DP),
                AppSettings.MIN_BAR_SIDE_DP, AppSettings.MAX_BAR_SIDE_DP));
        Ui.add(panel, barWidthRow.view, Ui.GAP);
        barHeightRow = Ui.stepperRow(this, "Height", (direction, repeats) -> putInt(
                AppSettings.KEY_BAR_HEIGHT_DP, AppSettings.barHeightDp(this)
                        + direction * amount(repeats, BAR_HEIGHT_STEP_DP),
                AppSettings.MIN_BAR_SIDE_DP, AppSettings.MAX_BAR_SIDE_DP));
        Ui.add(panel, barHeightRow.view, Ui.GAP);
        barDirectionRow = Ui.stepperRow(this, "Direction", this::changeDirection);
        Ui.add(panel, barDirectionRow.view, Ui.GAP);
        barStyleRow = Ui.stepperRow(this, "Style", direction -> putInt(AppSettings.KEY_BAR_STYLE,
                AppSettings.barStyle(this) + direction, 0, VolumeBarView.STYLE_NAMES.length - 1));
        Ui.add(panel, barStyleRow.view, Ui.GAP);
        barSegmentsRow = Ui.stepperRow(this, "Segments", (direction, repeats) -> putInt(
                AppSettings.KEY_BAR_SEGMENTS,
                AppSettings.barSegments(this) + direction * amount(repeats, 1),
                AppSettings.MIN_BAR_SEGMENTS, AppSettings.MAX_BAR_SEGMENTS));
        Ui.add(panel, barSegmentsRow.view, Ui.GAP);
        barCornersRow = Ui.stepperRow(this, "Corners", direction -> {
            AppSettings.prefs(this).edit()
                    .putBoolean(AppSettings.KEY_BAR_ROUNDED, direction < 0).apply();
            update();
        });
        Ui.add(panel, barCornersRow.view, Ui.GAP);
        barFillRow = Ui.stepperRow(this, "Fill thickness", direction -> putInt(
                AppSettings.KEY_BAR_FILL,
                AppSettings.barFill(this) + direction * AppSettings.BAR_FILL_STEP,
                AppSettings.MIN_BAR_FILL, AppSettings.MAX_BAR_FILL));
        Ui.add(panel, barFillRow.view, Ui.GAP);
        barColorRow = Ui.stepperRow(this, "Color", this::changeBarColor);
        Ui.add(panel, barColorRow.view, Ui.GAP);
        barBackgroundRow = Ui.stepperRow(this, "Background", this::changeBarBackground);
        Ui.add(panel, barBackgroundRow.view, Ui.GAP);
        autoMaxRow = Ui.switchRow(this, "Automatic maximum", v -> toggleAutoMax());
        Ui.add(panel, autoMaxRow.view, Ui.GAP);
        maxRow = Ui.stepperRow(this, "Maximum level", this::changeMax);
        Ui.add(panel, maxRow.view, Ui.GAP);

        Ui.add(panel, Ui.heading(this, "Number and bar"), Ui.BLOCK);
        hideRow = Ui.stepperRow(this, "Hide after", this::changeHide);
        Ui.add(panel, hideRow.view, Ui.GAP);
        Ui.Row resetRow = Ui.row(this, "Reset to default", v -> reset());
        resetRow.setSummary("Puts the number under the TCL volume panel and the bar just above "
                + "it, in their default sizes, styles, colors and backgrounds, and restores the "
                + "hide delay. Whether the bar is shown and its maximum stay as they are.");
        Ui.add(panel, resetRow.view, Ui.GAP);

        Ui.add(panel, Ui.bodyMuted(this, "Press Volume to compare with the TV's own volume panel."), Ui.SECTION);

        panelScroll = new ScrollView(this);
        panelScroll.setBackgroundColor(Ui.PANEL);
        panelScroll.addView(panel);
        root.addView(panelScroll, new FrameLayout.LayoutParams(
                Ui.dp(this, 440), ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.LEFT | Gravity.CENTER_VERTICAL));

        moveHint = Ui.body(this, "Arrows: Move     OK: Done     Back: Cancel movement");
        moveHint.setBackgroundColor(Ui.PANEL);
        moveHint.setPadding(pad, Ui.dp(this, 12), pad, Ui.dp(this, 12));
        root.addView(moveHint, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM));
        Ui.show(moveHint, false);

        positionRow.view.requestFocus();
        root.post(this::update);
    }

    /*
     * Static nested class instead of an anonymous one: d8 8.2.2 (build-tools 34.0.0) crashes on
     * the MethodParameters attribute that javac 21 emits for an inner class's implicit outer
     * parameter.
     */
    private static final class LevelReceiver extends BroadcastReceiver {
        private final AppearanceActivity activity;

        LevelReceiver(AppearanceActivity activity) {
            this.activity = activity;
        }

        @Override
        public void onReceive(Context context, Intent intent) {
            activity.handler.removeCallbacks(activity.levelRunnable);
            activity.handler.postDelayed(activity.levelRunnable, LEVEL_SETTLE_MS);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        VolumeService.setOverlayPaused(true);
        IntentFilter filter = new IntentFilter("android.media.VOLUME_CHANGED_ACTION");
        filter.addAction("android.media.STREAM_MUTE_CHANGED_ACTION");
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(levelReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(levelReceiver, filter);
        }
        update();
    }

    @Override
    protected void onPause() {
        unregisterReceiver(levelReceiver);
        handler.removeCallbacks(levelRunnable);
        VolumeService.setOverlayPaused(false);
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            update();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (!moving) {
            return super.dispatchKeyEvent(event);
        }
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (down) move(moveDistance(event), 0);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down) move(-moveDistance(event), 0);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (down) move(0, -moveDistance(event));
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (down) move(0, moveDistance(event));
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (!down) {
                    /* Saved first: the update after stopping reads an unsaved bar's place. */
                    if (movingBar) {
                        saveBarPlacement();
                    } else {
                        saveNumberPlacement();
                    }
                    stopMoving();
                }
                return true;
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_ESCAPE:
                if (!down) {
                    if (movingBar) {
                        barRightDp = moveStartRightDp;
                        barTopDp = moveStartTopDp;
                    } else {
                        rightDp = moveStartRightDp;
                        topDp = moveStartTopDp;
                    }
                    stopMoving();
                }
                return true;
            default:
                // Volume and other keys keep working, so the TV panel can be shown for comparison.
                return super.dispatchKeyEvent(event);
        }
    }

    /** Distance in dp for one arrow event; holding the key speeds up. */
    private static int moveDistance(KeyEvent event) {
        int repeats = event.getRepeatCount();
        if (repeats < 3) return 1;
        if (repeats < 10) return 2;
        if (repeats < 20) return 4;
        return 8;
    }

    /** A duration in ms as seconds with one decimal: "3.0 s". */
    static String seconds(int ms) {
        return String.format(Locale.US, "%.1f s", ms / 1000f);
    }

    private static FrameLayout.LayoutParams topLeft() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT);
    }

    private void loadPlacement() {
        rightDp = AppSettings.rightDp(this);
        topDp = AppSettings.topDp(this);
        barRightDp = AppSettings.barRightDp(this);
        barTopDp = AppSettings.barTopDp(this);
    }

    /** A held key moves a stepper value by a larger amount. */
    private static int amount(int repeats, int step) {
        return repeats >= FAST_AFTER_REPEATS ? step * 4 : step;
    }

    /**
     * Colors offered for the number, or for the bar, which also has the gradient as its last
     * choice.
     */
    private static int[] colorChoices(boolean bar) {
        int[] colors = VolumeBadgeView.COLORS;
        if (!bar) {
            return colors;
        }
        int[] choices = new int[colors.length + 1];
        System.arraycopy(colors, 0, choices, 0, colors.length);
        choices[colors.length] = AppSettings.GRADIENT;
        return choices;
    }

    private static int indexOf(int[] values, int value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == value) {
                return i;
            }
        }
        return 0;
    }

    private void changeColor(int direction) {
        int[] choices = colorChoices(false);
        int index = indexOf(choices, AppSettings.color(this)) + direction;
        AppSettings.prefs(this).edit().putInt(AppSettings.KEY_COLOR,
                choices[VolumeBadgeView.clamp(index, 0, choices.length - 1)]).apply();
        update();
    }

    /** Turning the bar swaps its width and height, so a long bar stays long. */
    private void changeDirection(int direction) {
        boolean horizontal = direction > 0;
        if (horizontal == AppSettings.barHorizontal(this)) {
            return;
        }
        int width = AppSettings.barWidthDp(this);
        int height = AppSettings.barHeightDp(this);
        AppSettings.prefs(this).edit()
                .putBoolean(AppSettings.KEY_BAR_HORIZONTAL, horizontal)
                .putInt(AppSettings.KEY_BAR_WIDTH_DP, height)
                .putInt(AppSettings.KEY_BAR_HEIGHT_DP, width)
                .apply();
        update();
    }

    private void changeBarColor(int direction) {
        int[] choices = colorChoices(true);
        int index = indexOf(choices, AppSettings.barColor(this)) + direction;
        AppSettings.prefs(this).edit().putInt(AppSettings.KEY_BAR_COLOR,
                choices[VolumeBadgeView.clamp(index, 0, choices.length - 1)]).apply();
        update();
    }

    private void changeBackground(int direction) {
        putInt(AppSettings.KEY_BACKGROUND, nextBackground(AppSettings.background(this), direction));
    }

    private void changeBarBackground(int direction) {
        putInt(AppSettings.KEY_BAR_BACKGROUND,
                nextBackground(AppSettings.barBackground(this), direction));
    }

    private static int nextBackground(int percent, int direction) {
        return VolumeBadgeView.clamp(percent + direction * AppSettings.BACKGROUND_STEP,
                0, AppSettings.MAX_BACKGROUND);
    }

    private void changeHide(int direction) {
        putInt(AppSettings.KEY_HIDE_MS, VolumeBadgeView.clamp(
                AppSettings.hideMs(this) + direction * AppSettings.HIDE_STEP_MS,
                AppSettings.MIN_HIDE_MS, AppSettings.MAX_HIDE_MS));
    }

    private void toggleBar() {
        barOn = !barOn;
        AppSettings.prefs(this).edit().putBoolean(AppSettings.KEY_BAR, barOn).apply();
        update();
    }

    /** Switching to manual fixes the current maximum, so the bar stays as it is until changed. */
    private void toggleAutoMax() {
        boolean manual = AppSettings.barMax(this) == AppSettings.BAR_MAX_AUTO;
        putInt(AppSettings.KEY_BAR_MAX, manual ? maxLevel : AppSettings.BAR_MAX_AUTO);
    }

    /** A held key moves the maximum faster, since the range can be 100 levels wide. */
    private void changeMax(int direction, int repeats) {
        int amount = repeats >= FAST_AFTER_REPEATS ? FAST_STEP : 1;
        putInt(AppSettings.KEY_BAR_MAX,
                VolumeBadgeView.clamp(currentMax() + direction * amount, minLevel + 1, maxLevel));
    }

    private int currentMax() {
        int max = AppSettings.barMax(this);
        return scale.on() || max == AppSettings.BAR_MAX_AUTO ? maxLevel
                : VolumeBadgeView.clamp(max, minLevel + 1, maxLevel);
    }

    private void putInt(String key, int value) {
        AppSettings.prefs(this).edit().putInt(key, value).apply();
        update();
    }

    private void putInt(String key, int value, int min, int max) {
        putInt(key, VolumeBadgeView.clamp(value, min, max));
    }

    private void startMoving(boolean bar) {
        moving = true;
        movingBar = bar;
        moveStartRightDp = bar ? barRightDp : rightDp;
        moveStartTopDp = bar ? barTopDp : topDp;
        Ui.show(panelScroll, false);
        Ui.show(moveHint, true);
        update();
    }

    private void stopMoving() {
        boolean bar = movingBar;
        moving = false;
        Ui.show(moveHint, false);
        Ui.show(panelScroll, true);
        update();
        (bar ? barPositionRow : positionRow).view.requestFocus();
    }

    /** Moves the element; {@code dRight} is toward the left edge, {@code dTop} is down. */
    private void move(int dRight, int dTop) {
        if (movingBar) {
            barRightDp += dRight;
            barTopDp += dTop;
        } else {
            rightDp += dRight;
            topDp += dTop;
        }
        update();
    }

    /**
     * Restores the place and look of both elements and the hide delay; whether the bar is shown
     * and its maximum are kept.
     */
    private void reset() {
        AppSettings.prefs(this).edit()
                .remove(AppSettings.KEY_RIGHT_DP)
                .remove(AppSettings.KEY_TOP_DP)
                .remove(AppSettings.KEY_SCALE)
                .remove(AppSettings.KEY_WIDTH_DP)
                .remove(AppSettings.KEY_HEIGHT_DP)
                .remove(AppSettings.KEY_TEXT_SP)
                .remove(AppSettings.KEY_COLOR)
                .remove(AppSettings.KEY_BACKGROUND)
                .remove(AppSettings.KEY_BAR_RIGHT_DP)
                .remove(AppSettings.KEY_BAR_TOP_DP)
                .remove(AppSettings.KEY_BAR_WIDTH_DP)
                .remove(AppSettings.KEY_BAR_HEIGHT_DP)
                .remove(AppSettings.KEY_BAR_HORIZONTAL)
                .remove(AppSettings.KEY_BAR_STYLE)
                .remove(AppSettings.KEY_BAR_SEGMENTS)
                .remove(AppSettings.KEY_BAR_ROUNDED)
                .remove(AppSettings.KEY_BAR_FILL)
                .remove(AppSettings.KEY_BAR_COLOR)
                .remove(AppSettings.KEY_BAR_BACKGROUND)
                .remove(AppSettings.KEY_HIDE_MS)
                .apply();
        loadPlacement();
        update();
    }

    /**
     * Saves the number's place. While the bar has no place of its own it follows the number,
     * so its current place is saved first and the bar stays where it is.
     */
    private void saveNumberPlacement() {
        if (!AppSettings.barPlaced(this)) {
            saveBarPlacement();
        }
        AppSettings.prefs(this).edit()
                .putInt(AppSettings.KEY_RIGHT_DP, rightDp)
                .putInt(AppSettings.KEY_TOP_DP, topDp)
                .apply();
    }

    private void saveBarPlacement() {
        AppSettings.prefs(this).edit()
                .putInt(AppSettings.KEY_BAR_RIGHT_DP, barRightDp)
                .putInt(AppSettings.KEY_BAR_TOP_DP, barTopDp)
                .apply();
    }

    /** Keeps both elements fully on screen, redraws the samples there and updates the panel. */
    private void update() {
        Rect screen = getWindowManager().getMaximumWindowMetrics().getBounds();
        float density = getResources().getDisplayMetrics().density;
        int[] origin = new int[2];
        root.getLocationOnScreen(origin);

        int width = AppSettings.widthDp(this);
        int height = AppSettings.heightDp(this);
        rightDp = clampRight(rightDp, width, screen, density);
        topDp = clampTop(topDp, height, screen, density);
        Rect frame = VolumeBadgeView.frame(screen.width(), screen.height(), density,
                rightDp, topDp, width, height);
        place(badge, frame, origin);
        badge.applySaved();
        int level = scale.level(audio.getStreamVolume(AudioManager.STREAM_MUSIC));
        boolean muted = audio.isStreamMute(AudioManager.STREAM_MUSIC);
        badge.setState(level, muted);

        int barWidth = AppSettings.barWidthDp(this);
        int barHeight = AppSettings.barHeightDp(this);
        if (!AppSettings.barPlaced(this) && !(moving && movingBar)) {
            /* Without a place of its own the bar sits where the service puts it, which depends
               on its current height. */
            barRightDp = AppSettings.barRightDp(this);
            barTopDp = AppSettings.barTopDp(this);
        }
        barRightDp = clampRight(barRightDp, barWidth, screen, density);
        barTopDp = clampTop(barTopDp, barHeight, screen, density);
        Rect barFrame = VolumeBadgeView.frame(screen.width(), screen.height(), density,
                barRightDp, barTopDp, barWidth, barHeight);
        place(barView, barFrame, origin);
        barView.applySaved();
        int max = currentMax();
        barView.setState(Math.max(0f, Math.min(1f,
                (level - minLevel) / (float) (max - minLevel))), muted);
        Ui.show(barView, barOn);

        float centerX = barOn ? (frame.centerX() + barFrame.centerX()) / 2f : frame.centerX();
        int margin = Ui.dp(this, 48);
        FrameLayout.LayoutParams panelParams =
                (FrameLayout.LayoutParams) panelScroll.getLayoutParams();
        panelParams.gravity = (centerX < screen.width() / 2f ? Gravity.RIGHT : Gravity.LEFT)
                | Gravity.CENTER_VERTICAL;
        panelParams.leftMargin = margin;
        panelParams.rightMargin = margin;
        panelScroll.setLayoutParams(panelParams);

        Rect moved = movingBar ? barFrame : frame;
        boolean low = moved.centerY() > screen.height() * 2 / 3;
        FrameLayout.LayoutParams hintParams = (FrameLayout.LayoutParams) moveHint.getLayoutParams();
        hintParams.gravity = Gravity.CENTER_HORIZONTAL | (low ? Gravity.TOP : Gravity.BOTTOM);
        hintParams.topMargin = Ui.dp(this, 36);
        hintParams.bottomMargin = Ui.dp(this, 36);
        moveHint.setLayoutParams(hintParams);

        updateRows();
    }

    private static int clampRight(int right, int widthDp, Rect screen, float density) {
        int width = VolumeBadgeView.px(widthDp, density);
        return VolumeBadgeView.clamp(right, 0, (int) ((screen.width() - width) / density));
    }

    private static int clampTop(int top, int heightDp, Rect screen, float density) {
        int height = VolumeBadgeView.px(heightDp, density);
        return VolumeBadgeView.clamp(top, -(int) (screen.height() / 2 / density),
                (int) ((screen.height() / 2 - height) / density));
    }

    private static void place(View view, Rect frame, int[] origin) {
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) view.getLayoutParams();
        params.leftMargin = frame.left - origin[0];
        params.topMargin = frame.top - origin[1];
        view.setLayoutParams(params);
    }

    private void updateRows() {
        boolean defaultPosition = rightDp == AppSettings.DEFAULT_RIGHT_DP
                && topDp == AppSettings.DEFAULT_TOP_DP;
        positionRow.setSummary((defaultPosition ? "Default" : "Custom") + ". Press OK to move.");
        widthRow.setValue(rangeValue(AppSettings.widthDp(this),
                AppSettings.MIN_WIDTH_DP, AppSettings.MAX_WIDTH_DP));
        heightRow.setValue(rangeValue(AppSettings.heightDp(this),
                AppSettings.MIN_HEIGHT_DP, AppSettings.MAX_HEIGHT_DP));
        textRow.setValue(rangeValue(AppSettings.textSp(this),
                AppSettings.MIN_TEXT_SP, AppSettings.MAX_TEXT_SP));
        colorRow.setValue(colorValue(AppSettings.color(this), false));
        updateBackground(backgroundRow, AppSettings.background(this));

        barRow.toggle.setChecked(barOn);
        barRow.setSummary(barOn ? "A bar that fills with the volume level."
                : "Off: only the number is shown.");
        barPositionRow.setEnabled(barOn);
        barPositionRow.setSummary("Press OK to move.");
        barWidthRow.setEnabled(barOn);
        barWidthRow.setValue(rangeValue(AppSettings.barWidthDp(this),
                AppSettings.MIN_BAR_SIDE_DP, AppSettings.MAX_BAR_SIDE_DP));
        barHeightRow.setEnabled(barOn);
        barHeightRow.setValue(rangeValue(AppSettings.barHeightDp(this),
                AppSettings.MIN_BAR_SIDE_DP, AppSettings.MAX_BAR_SIDE_DP));
        boolean horizontal = AppSettings.barHorizontal(this);
        barDirectionRow.setEnabled(barOn);
        barDirectionRow.setValue(Ui.stepperValue(horizontal ? "Horizontal" : "Vertical",
                horizontal, !horizontal));
        int style = AppSettings.barStyle(this);
        barStyleRow.setEnabled(barOn);
        barStyleRow.setValue(Ui.stepperValue(VolumeBarView.STYLE_NAMES[style],
                style > 0, style < VolumeBarView.STYLE_NAMES.length - 1));
        Ui.show(barSegmentsRow.view, style == VolumeBarView.STYLE_SEGMENTED);
        barSegmentsRow.setEnabled(barOn);
        barSegmentsRow.setValue(rangeValue(AppSettings.barSegments(this),
                AppSettings.MIN_BAR_SEGMENTS, AppSettings.MAX_BAR_SEGMENTS));
        boolean rounded = AppSettings.barRounded(this);
        barCornersRow.setEnabled(barOn);
        barCornersRow.setValue(Ui.stepperValue(rounded ? "Rounded" : "Square",
                !rounded, rounded));
        int fill = AppSettings.barFill(this);
        barFillRow.setEnabled(barOn);
        barFillRow.setValue(Ui.stepperValue(fill + "%",
                fill > AppSettings.MIN_BAR_FILL, fill < AppSettings.MAX_BAR_FILL));
        barFillRow.setSummary("Share of the bar's short side.");
        barColorRow.setEnabled(barOn);
        barColorRow.setValue(colorValue(AppSettings.barColor(this), true));
        barBackgroundRow.setEnabled(barOn);
        updateBackground(barBackgroundRow, AppSettings.barBackground(this));

        boolean auto = AppSettings.barMax(this) == AppSettings.BAR_MAX_AUTO;
        int max = currentMax();
        autoMaxRow.setEnabled(barOn);
        autoMaxRow.toggle.setChecked(auto);
        Ui.show(autoMaxRow.view, !scale.on());
        autoMaxRow.setSummary(auto ? "On: the bar is full at " + maxLevel + ", the highest level "
                + "the TV reports. If your soundbar tops out lower, the bar never fills."
                : "Off: the bar is full at the level below.");
        maxRow.setEnabled(barOn && !auto && !scale.on());
        if (scale.on()) {
            maxRow.setValue(String.valueOf(max));
            maxRow.setSummary("Set by Receiver scale in Volume tracking.");
        } else if (auto) {
            maxRow.setValue(String.valueOf(max));
            maxRow.setSummary("");
        } else {
            maxRow.setValue(Ui.stepperValue(String.valueOf(max),
                    max > minLevel + 1, max < maxLevel));
            maxRow.setSummary("Left/Right to change. Set it to the highest number "
                    + "the soundbar shows.");
        }

        int hide = AppSettings.hideMs(this);
        hideRow.setValue(Ui.stepperValue(seconds(hide),
                hide > AppSettings.MIN_HIDE_MS, hide < AppSettings.MAX_HIDE_MS));
        hideRow.setSummary("Time after the last remote press. The TCL volume panel hides after "
                + seconds(AppSettings.DEFAULT_HIDE_MS) + ".");
    }

    private static String rangeValue(int value, int min, int max) {
        return Ui.stepperValue(String.valueOf(value), value > min, value < max);
    }

    private static String colorValue(int color, boolean bar) {
        int[] choices = colorChoices(bar);
        int index = indexOf(choices, color);
        String name = color == AppSettings.GRADIENT && bar ? GRADIENT_NAME
                : VolumeBadgeView.COLOR_NAMES[index];
        return Ui.stepperValue(name, index > 0, index < choices.length - 1);
    }

    private static void updateBackground(Ui.Row row, int percent) {
        row.setValue(Ui.stepperValue(percent + "%", percent > 0,
                percent < AppSettings.MAX_BACKGROUND));
        row.setSummary(percent == AppSettings.MAX_BACKGROUND
                ? "The most Android allows for an overlay." : "");
    }
}
