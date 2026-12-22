package io.github.domanell.arcvolume;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.provider.Settings;

/**
 * Saved app settings: position, size and appearance of the number box and of the volume bar,
 * the hide delay, the soundbar step and its mode, and what the app has seen of auto-start.
 * Shared by the service and the app screens, which run in one process, so the service picks up
 * changes through a preference listener.
 */
final class AppSettings {
    static final String PREFS = "arc_volume";

    static final String KEY_STEP = "soundbar_step";
    /** True when the user fixed the step; observations then never replace it. */
    static final String KEY_STEP_MANUAL = "step_manual";

    /**
     * True when the soundbar moves in half steps. Only used together with a manual step: the
     * number then moves by 0.5 per remote press (see HalfStepTracker).
     */
    static final String KEY_STEP_HALF = "step_half";
    /** Retain the beta preference key so an update preserves the selected mode. */
    static final String KEY_REPORTED_VOLUME_MODE = "reported_only";

    /** True when the number is converted to the receiver's own scale (see ReceiverScale). */
    static final String KEY_RECEIVER_SCALE = "receiver_scale";
    /** The highest number the receiver shows on its display. */
    static final String KEY_RECEIVER_MAX = "receiver_max";

    /** Number box right edge, in dp from the right screen edge. */
    static final String KEY_RIGHT_DP = "badge_right_dp";
    /** Number box top edge, in dp below the vertical screen center (negative is above). */
    static final String KEY_TOP_DP = "badge_top_dp";
    /**
     * One scale in percent for the number box and the bar. No screen sets it; while a size of
     * its own is not saved, an element's default size is its 100% size at this scale.
     */
    static final String KEY_SCALE = "badge_scale_percent";
    static final String KEY_WIDTH_DP = "badge_width_dp";
    static final String KEY_HEIGHT_DP = "badge_height_dp";
    static final String KEY_TEXT_SP = "badge_text_sp";
    /** ARGB color of the number, one of {@link VolumeBadgeView#COLORS}. */
    static final String KEY_COLOR = "badge_color_argb";
    /** Opacity of the number box background as seen on screen, in percent. */
    static final String KEY_BACKGROUND = "badge_background_percent";

    /** True when the vertical volume bar is shown along with the number. */
    static final String KEY_BAR = "volume_bar";
    /** Shown number at which the bar is full, or {@link #BAR_MAX_AUTO} for the highest one. */
    static final String KEY_BAR_MAX = "volume_bar_max";
    /** Bar right edge, in dp from the right screen edge. */
    static final String KEY_BAR_RIGHT_DP = "volume_bar_right_dp";
    /** Bar top edge, in dp below the vertical screen center (negative is above). */
    static final String KEY_BAR_TOP_DP = "volume_bar_top_dp";
    static final String KEY_BAR_WIDTH_DP = "volume_bar_width_dp";
    static final String KEY_BAR_HEIGHT_DP = "volume_bar_height_dp";
    /** True when the bar lies horizontally and fills from the left. */
    static final String KEY_BAR_HORIZONTAL = "volume_bar_horizontal";
    /** Number of blocks in the Segmented bar style. */
    static final String KEY_BAR_SEGMENTS = "volume_bar_segments";
    /** Index into {@link VolumeBarView#STYLE_NAMES}. */
    static final String KEY_BAR_STYLE = "volume_bar_fill_style";
    /** True when the bar's track, fill and blocks have rounded ends. */
    static final String KEY_BAR_ROUNDED = "volume_bar_rounded";
    /** Thickness of the bar's fill, in percent of the bar's short side. */
    static final String KEY_BAR_FILL = "volume_bar_fill_percent";
    /** ARGB color of the bar fill, one of {@link VolumeBadgeView#COLORS}, or {@link #GRADIENT}. */
    static final String KEY_BAR_COLOR = "volume_bar_color_argb";
    /** Opacity of the bar background as seen on screen, in percent. */
    static final String KEY_BAR_BACKGROUND = "volume_bar_background_percent";

    /** How long the number and the bar stay after the last remote press, in ms. */
    static final String KEY_HIDE_MS = "hide_after_ms";

    /** Boot count of the last boot whose BOOT_COMPLETED reached the app. */
    static final String KEY_BOOT_BROADCAST = "started_at_boot";
    /**
     * Boot count of the last boot whose BOOT_COMPLETED started the service. TCL refuses the
     * foreground start at boot even when auto-start is allowed, so a background start counts.
     */
    static final String KEY_BOOT_VERIFIED = "verified_at_boot";

    /* The TCL panel is 44x200 dp, vertically centered, 41 dp from the right edge; 3 dp below it. */
    static final int DEFAULT_RIGHT_DP = 41;
    static final int DEFAULT_TOP_DP = 100 + 3;
    private static final int DEFAULT_SCALE = 100;
    private static final int MIN_SCALE = 75;
    private static final int MAX_SCALE = 150;
    static final int BAR_MAX_AUTO = 0;
    static final int DEFAULT_RECEIVER_MAX = 100;
    static final int MIN_RECEIVER_MAX = 10;
    static final int MAX_RECEIVER_MAX = 100;

    static final int MIN_WIDTH_DP = 28;
    static final int MAX_WIDTH_DP = 160;
    static final int MIN_HEIGHT_DP = 20;
    static final int MAX_HEIGHT_DP = 100;
    static final int DEFAULT_TEXT_SP = 16;
    static final int MIN_TEXT_SP = 10;
    static final int MAX_TEXT_SP = 48;
    /* A bar can lie either way, so its width and height share one range. */
    static final int MIN_BAR_SIDE_DP = 12;
    static final int MAX_BAR_SIDE_DP = 400;
    static final int DEFAULT_BAR_SEGMENTS = 16;
    static final int MIN_BAR_SEGMENTS = 4;
    static final int MAX_BAR_SEGMENTS = 40;
    static final int DEFAULT_BAR_FILL = 20;
    static final int MIN_BAR_FILL = 4;
    static final int MAX_BAR_FILL = 60;
    static final int BAR_FILL_STEP = 2;
    /** Bar color value for a fill that runs from green through yellow to red. */
    static final int GRADIENT = 0;

    /* The TCL panel is black at 60% on screen; the overlay window cannot show more than 80%. */
    static final int DEFAULT_BACKGROUND = 60;
    static final int MAX_BACKGROUND = 80;
    static final int BACKGROUND_STEP = 10;
    /* The TCL panel hides 3000 ms after the last key press. */
    static final int DEFAULT_HIDE_MS = 3000;
    static final int MIN_HIDE_MS = 1000;
    static final int MAX_HIDE_MS = 10000;
    static final int HIDE_STEP_MS = 500;

    private AppSettings() {
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /**
     * The saved step, or {@link VolumePredictor#UNKNOWN} while none is determined; the
     * predictor then uses {@link VolumePredictor#DEFAULT_STEP}.
     */
    static int step(Context context) {
        return prefs(context).getInt(KEY_STEP, VolumePredictor.UNKNOWN);
    }

    static boolean stepManual(Context context) {
        return prefs(context).getBoolean(KEY_STEP_MANUAL, false);
    }

    /** Whether the half-step mode is in effect: it needs the manual step mode. */
    static boolean halfStep(Context context) {
        return stepManual(context) && prefs(context).getBoolean(KEY_STEP_HALF, false);
    }

    static boolean reportedVolumeMode(Context context) {
        return prefs(context).getBoolean(KEY_REPORTED_VOLUME_MODE, false);
    }

    /** Whether the half-step mode estimates the number; the receiver scale is then off. */
    static boolean halfStepActive(Context context) {
        return halfStep(context) && !reportedVolumeMode(context);
    }

    static boolean receiverScaleOn(Context context) {
        return prefs(context).getBoolean(KEY_RECEIVER_SCALE, false);
    }

    /** Whether the receiver scale is in effect: the half-step mode does not use it. */
    static boolean receiverScaleActive(Context context) {
        return receiverScaleOn(context) && !halfStepActive(context);
    }

    static int receiverMax(Context context) {
        return clamp(prefs(context).getInt(KEY_RECEIVER_MAX, DEFAULT_RECEIVER_MAX),
                MIN_RECEIVER_MAX, MAX_RECEIVER_MAX);
    }

    /** The scale in effect for the numbers on screen. */
    static ReceiverScale receiverScale(Context context, AudioManager audio) {
        return new ReceiverScale(audio.getStreamMinVolume(AudioManager.STREAM_MUSIC),
                audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
                receiverScaleActive(context) ? receiverMax(context) : ReceiverScale.OFF);
    }

    static int rightDp(Context context) {
        return prefs(context).getInt(KEY_RIGHT_DP, DEFAULT_RIGHT_DP);
    }

    static int topDp(Context context) {
        return prefs(context).getInt(KEY_TOP_DP, DEFAULT_TOP_DP);
    }

    static int widthDp(Context context) {
        return clamp(prefs(context).getInt(KEY_WIDTH_DP,
                scaled(context, VolumeBadgeView.WIDTH_DP)), MIN_WIDTH_DP, MAX_WIDTH_DP);
    }

    static int heightDp(Context context) {
        return clamp(prefs(context).getInt(KEY_HEIGHT_DP,
                scaled(context, VolumeBadgeView.HEIGHT_DP)), MIN_HEIGHT_DP, MAX_HEIGHT_DP);
    }

    static int textSp(Context context) {
        return clamp(prefs(context).getInt(KEY_TEXT_SP, scaled(context, DEFAULT_TEXT_SP)),
                MIN_TEXT_SP, MAX_TEXT_SP);
    }

    static int color(Context context) {
        return knownColor(prefs(context).getInt(KEY_COLOR, VolumeBadgeView.COLORS[0]), false);
    }

    static int background(Context context) {
        return clamp(prefs(context).getInt(KEY_BACKGROUND, DEFAULT_BACKGROUND), 0, MAX_BACKGROUND);
    }

    static boolean bar(Context context) {
        return prefs(context).getBoolean(KEY_BAR, false);
    }

    static int barMax(Context context) {
        return prefs(context).getInt(KEY_BAR_MAX, BAR_MAX_AUTO);
    }

    static int barRightDp(Context context) {
        return prefs(context).getInt(KEY_BAR_RIGHT_DP, rightDp(context));
    }

    /** Until the bar has a position of its own, it sits just above the number box. */
    static int barTopDp(Context context) {
        return prefs(context).getInt(KEY_BAR_TOP_DP,
                topDp(context) - barHeightDp(context) - VolumeBarView.GAP_DP);
    }

    /** True once the bar has a position of its own, apart from the number box. */
    static boolean barPlaced(Context context) {
        return prefs(context).contains(KEY_BAR_TOP_DP);
    }

    static int barWidthDp(Context context) {
        return clamp(prefs(context).getInt(KEY_BAR_WIDTH_DP,
                scaled(context, VolumeBarView.WIDTH_DP)),
                MIN_BAR_SIDE_DP, MAX_BAR_SIDE_DP);
    }

    static int barHeightDp(Context context) {
        return clamp(prefs(context).getInt(KEY_BAR_HEIGHT_DP,
                scaled(context, VolumeBarView.HEIGHT_DP)), MIN_BAR_SIDE_DP, MAX_BAR_SIDE_DP);
    }

    static boolean barHorizontal(Context context) {
        return prefs(context).getBoolean(KEY_BAR_HORIZONTAL, false);
    }

    static int barStyle(Context context) {
        return clamp(prefs(context).getInt(KEY_BAR_STYLE, 0),
                0, VolumeBarView.STYLE_NAMES.length - 1);
    }

    static boolean barRounded(Context context) {
        return prefs(context).getBoolean(KEY_BAR_ROUNDED, true);
    }

    static int barSegments(Context context) {
        return clamp(prefs(context).getInt(KEY_BAR_SEGMENTS, DEFAULT_BAR_SEGMENTS),
                MIN_BAR_SEGMENTS, MAX_BAR_SEGMENTS);
    }

    static int barFill(Context context) {
        return clamp(prefs(context).getInt(KEY_BAR_FILL, DEFAULT_BAR_FILL),
                MIN_BAR_FILL, MAX_BAR_FILL);
    }

    /** The bar fill color, or {@link #GRADIENT}. */
    static int barColor(Context context) {
        return knownColor(prefs(context).getInt(KEY_BAR_COLOR, VolumeBadgeView.COLORS[0]), true);
    }

    static int barBackground(Context context) {
        return clamp(prefs(context).getInt(KEY_BAR_BACKGROUND, DEFAULT_BACKGROUND),
                0, MAX_BACKGROUND);
    }

    static int hideMs(Context context) {
        return clamp(prefs(context).getInt(KEY_HIDE_MS, DEFAULT_HIDE_MS), MIN_HIDE_MS, MAX_HIDE_MS);
    }

    static boolean defaultPosition(Context context) {
        return rightDp(context) == DEFAULT_RIGHT_DP && topDp(context) == DEFAULT_TOP_DP;
    }

    /** A size in dp at the saved scale. */
    private static int scaled(Context context, int sizeDp) {
        int scale = clamp(prefs(context).getInt(KEY_SCALE, DEFAULT_SCALE), MIN_SCALE, MAX_SCALE);
        return Math.round(sizeDp * scale / 100f);
    }

    /** A saved color if it is one the screens offer, otherwise the first one (white). */
    private static int knownColor(int color, boolean gradientAllowed) {
        if (gradientAllowed && color == GRADIENT) {
            return color;
        }
        for (int known : VolumeBadgeView.COLORS) {
            if (known == color) {
                return color;
            }
        }
        return VolumeBadgeView.COLORS[0];
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    static int bootCount(Context context) {
        return Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
    }

    static boolean bootBroadcastThisBoot(Context context) {
        return prefs(context).getInt(KEY_BOOT_BROADCAST, -1) == bootCount(context);
    }

    /**
     * True when BOOT_COMPLETED of the current boot started the service, in the foreground or
     * not. A broadcast alone, or a start by the restart job, does not count.
     */
    static boolean autoStartVerified(Context context) {
        return prefs(context).getInt(KEY_BOOT_VERIFIED, -1) == bootCount(context);
    }
}
