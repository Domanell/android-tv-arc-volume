package io.github.domanell.arcvolume;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;

/**
 * Volume level (or a crossed-out speaker when muted) in a box styled like the TCL volume
 * panel it sits under: same width, near-square corners, translucent black, no border.
 * Optionally a vertical level bar of the same width sits above the box. The whole badge
 * scales with one percentage.
 */
final class VolumeBadgeView extends View {
    static final int WIDTH_DP = 44;
    static final int HEIGHT_DP = 32;
    /* The bar panel has the size of the TCL panel (44x200 dp) and sits 3 dp above the number box. */
    static final int BAR_HEIGHT_DP = 200;
    static final int BAR_GAP_DP = 3;

    /*
     * The TCL panel is black at about 60% opacity. The system caps this overlay window
     * at alpha 0.8, so 0xBF (75%) here ends up at the same 60% on screen.
     */
    private static final int BACKGROUND = 0xBF000000;
    private static final int MUTED_ICON = 0xFFFF6B6B;
    private static final float ICON_UNITS = 24f;
    private static final float TEXT_SP = 16;
    private static final float CORNER_DP = 1;
    private static final float ICON_DP = 20;
    private static final int BAR_TRACK = 0x40FFFFFF;
    private static final float BAR_TRACK_DP = 6;
    /** Distance from the bar's top and bottom edge to the ends of its track. */
    private static final float BAR_INSET_DP = 12;

    private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path speaker = new Path();
    private final Path trackPath = new Path();
    private final RectF box = new RectF();
    private final RectF track = new RectF();

    private int scale = AppSettings.DEFAULT_SCALE;
    private String label = "";
    private boolean muted;
    private boolean bar;
    private float fill;

    VolumeBadgeView(Context context) {
        super(context);
        backgroundPaint.setColor(BACKGROUND);
        textPaint.setColor(Color.WHITE);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFontFeatureSettings("tnum");
        applyTextSize();

        trackPaint.setColor(BAR_TRACK);
        fillPaint.setColor(Color.WHITE);

        iconFill.setColor(MUTED_ICON);
        iconStroke.setColor(MUTED_ICON);
        iconStroke.setStyle(Paint.Style.STROKE);
        iconStroke.setStrokeWidth(2f);
        iconStroke.setStrokeCap(Paint.Cap.ROUND);

        speaker.moveTo(3, 9);
        speaker.lineTo(7, 9);
        speaker.lineTo(12, 4);
        speaker.lineTo(12, 20);
        speaker.lineTo(7, 15);
        speaker.lineTo(3, 15);
        speaker.close();
    }

    /** {@code fill} is the share of the bar to fill, 0 to 1; a muted badge shows an empty bar. */
    void setState(int volume, boolean muted, float fill) {
        setState(String.valueOf(volume), muted, fill);
    }

    void setState(String label, boolean muted, float fill) {
        this.label = label;
        this.muted = muted;
        this.fill = fill;
        invalidate();
    }

    /** Shows or hides the level bar above the number box, which makes the badge taller. */
    void setBar(boolean bar) {
        if (bar == this.bar) {
            return;
        }
        this.bar = bar;
        requestLayout();
        invalidate();
    }

    /** Scales the box, number and icon together; {@code percent} 100 is the TCL size. */
    void setScale(int percent) {
        if (percent == scale) {
            return;
        }
        scale = percent;
        applyTextSize();
        requestLayout();
        invalidate();
    }

    /** Badge size in pixels for a size in dp at the given scale. */
    static int sizePx(int sizeDp, int scalePercent, float density) {
        return Math.round(sizeDp * density * scalePercent / 100f);
    }

    /** Height above the number box taken by the level bar and its gap, in dp before scaling. */
    static int barOffsetDp(boolean bar) {
        return bar ? BAR_HEIGHT_DP + BAR_GAP_DP : 0;
    }

    /** Badge height in dp, with or without the level bar. */
    static int heightDp(boolean bar) {
        return HEIGHT_DP + barOffsetDp(bar);
    }

    /**
     * Screen frame of the whole badge, bar included, for a number box anchored by its top-right
     * corner (see {@link AppSettings#KEY_RIGHT_DP} and {@link AppSettings#KEY_TOP_DP}). The bar
     * extends upward from the box, so the box stays where it is whether the bar is shown or not.
     * The frame is moved back inside the screen if any part of it would be outside.
     */
    static Rect frame(int screenWidth, int screenHeight, float density,
            int rightDp, int topDp, int scalePercent, boolean bar) {
        int width = sizePx(WIDTH_DP, scalePercent, density);
        int offset = sizePx(barOffsetDp(bar), scalePercent, density);
        int height = sizePx(HEIGHT_DP, scalePercent, density) + offset;
        int left = clamp(screenWidth - Math.round(rightDp * density) - width, 0, screenWidth - width);
        int top = clamp(screenHeight / 2 + Math.round(topDp * density) - offset,
                0, screenHeight - height);
        return new Rect(left, top, left + width, top + height);
    }

    static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float density = getResources().getDisplayMetrics().density;
        setMeasuredDimension(sizePx(WIDTH_DP, scale, density),
                sizePx(heightDp(bar), scale, density));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cornerRadius = dp(CORNER_DP);
        int boxHeight = sizePx(HEIGHT_DP, scale, getResources().getDisplayMetrics().density);
        float boxTop = getHeight() - boxHeight;
        if (bar) {
            drawBar(canvas, boxTop - dp(BAR_GAP_DP), cornerRadius);
        }
        box.set(0, boxTop, getWidth(), getHeight());
        canvas.drawRoundRect(box, cornerRadius, cornerRadius, backgroundPaint);

        if (muted) {
            drawMutedIcon(canvas, boxTop, boxHeight);
            return;
        }
        Paint.FontMetrics metrics = textPaint.getFontMetrics();
        float baseline = boxTop + boxHeight / 2f - (metrics.ascent + metrics.descent) / 2;
        canvas.drawText(label, getWidth() / 2f, baseline, textPaint);
    }

    /** Draws the bar panel from the top down to {@code bottom}: a thin track filled from below. */
    private void drawBar(Canvas canvas, float bottom, float cornerRadius) {
        box.set(0, 0, getWidth(), bottom);
        canvas.drawRoundRect(box, cornerRadius, cornerRadius, backgroundPaint);

        float trackWidth = dp(BAR_TRACK_DP);
        float inset = dp(BAR_INSET_DP);
        float left = (getWidth() - trackWidth) / 2;
        track.set(left, inset, left + trackWidth, bottom - inset);
        trackPath.reset();
        trackPath.addRoundRect(track, trackWidth / 2, trackWidth / 2, Path.Direction.CW);
        canvas.drawPath(trackPath, trackPaint);
        if (muted || fill <= 0) {
            return;
        }
        canvas.save();
        canvas.clipPath(trackPath);
        canvas.drawRect(track.left, track.bottom - Math.min(fill, 1f) * track.height(),
                track.right, track.bottom, fillPaint);
        canvas.restore();
    }

    /** Draws a crossed-out speaker from a 24x24 unit box, centered in the number box. */
    private void drawMutedIcon(Canvas canvas, float boxTop, int boxHeight) {
        float iconSize = dp(ICON_DP);
        canvas.save();
        canvas.translate((getWidth() - iconSize) / 2, boxTop + (boxHeight - iconSize) / 2);
        canvas.scale(iconSize / ICON_UNITS, iconSize / ICON_UNITS);
        canvas.drawPath(speaker, iconFill);
        canvas.drawLine(16, 9, 22, 15, iconStroke);
        canvas.drawLine(22, 9, 16, 15, iconStroke);
        canvas.restore();
    }

    private void applyTextSize() {
        textPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,
                TEXT_SP * scale / 100f, getResources().getDisplayMetrics()));
    }

    /** Scaled dp. */
    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density * scale / 100f;
    }
}
