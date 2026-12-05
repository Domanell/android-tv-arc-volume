package io.github.domanell.arcvolume;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * Volume bar: a panel, by default of the TCL volume panel's size (44x200 dp), with a fill that
 * grows from below, or from the left when the bar is horizontal. It has its own position,
 * size, direction, style, color and background, apart from the number box.
 */
final class VolumeBarView extends View {
    static final int WIDTH_DP = 44;
    static final int HEIGHT_DP = 200;
    /** Default gap between the bar and the number box below it. */
    static final int GAP_DP = 3;

    /** Saved in {@link AppSettings#KEY_BAR_STYLE}; the corners are a separate setting. */
    static final String[] STYLE_NAMES = {"Solid", "Segmented", "Outline", "No track"};
    static final int STYLE_SEGMENTED = 1;
    /** A track drawn as an outline in the fill color, filled inside. */
    private static final int STYLE_OUTLINE = 2;
    /** A fill with no track behind it. */
    private static final int STYLE_NO_TRACK = 3;

    /* The gradient fill runs from green at the empty end through yellow to red at the full end. */
    private static final int[] GRADIENT = {0xFF81C995, 0xFFFDD663, 0xFFF28B82};
    private static final int TRACK_COLOR = 0x40FFFFFF;
    private static final float OUTLINE_DP = 1.5f;
    private static final float SEGMENT_GAP_DP = 2;
    /** The track is never thinner than this. */
    private static final float MIN_THICKNESS_DP = 2;

    private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path trackPath = new Path();
    private final RectF box = new RectF();
    private final RectF track = new RectF();
    private final RectF segment = new RectF();
    private final RectF gradientTrack = new RectF();
    private Shader gradient;
    private boolean gradientHorizontal;

    private int widthDp = WIDTH_DP;
    private int heightDp = HEIGHT_DP;
    private boolean horizontal;
    private int style;
    private boolean rounded = true;
    private int segments = AppSettings.DEFAULT_BAR_SEGMENTS;
    private int fillPercent = AppSettings.DEFAULT_BAR_FILL;
    private int color = VolumeBadgeView.COLORS[0];
    private boolean muted;
    private float fill;

    VolumeBarView(Context context) {
        super(context);
        trackPaint.setColor(TRACK_COLOR);
        outlinePaint.setStyle(Paint.Style.STROKE);
        setAppearance(false, 0, AppSettings.DEFAULT_BAR_FILL, color,
                AppSettings.DEFAULT_BACKGROUND);
    }

    /** {@code fill} is the share of the bar to fill, 0 to 1; a muted bar is empty. */
    void setState(float fill, boolean muted) {
        this.fill = fill;
        this.muted = muted;
        invalidate();
    }

    void setSize(int widthDp, int heightDp) {
        if (widthDp == this.widthDp && heightDp == this.heightDp) {
            return;
        }
        this.widthDp = widthDp;
        this.heightDp = heightDp;
        requestLayout();
        invalidate();
    }

    /**
     * Sets the direction, the style, the fill thickness in percent of the short side, the fill
     * color ({@link AppSettings#GRADIENT} for green to red) and the background opacity as seen
     * on screen.
     */
    void setAppearance(boolean horizontal, int style, int fillPercent, int color,
            int backgroundPercent) {
        this.horizontal = horizontal;
        this.style = style;
        this.fillPercent = fillPercent;
        this.color = color;
        backgroundPaint.setColor(VolumeBadgeView.backgroundColor(backgroundPercent));
        invalidate();
    }

    /** Rounded or square ends of the track, the fill and the blocks. */
    void setRounded(boolean rounded) {
        this.rounded = rounded;
        invalidate();
    }

    /** Number of blocks in the Segmented style. */
    void setSegments(int segments) {
        this.segments = segments;
        invalidate();
    }

    /** Applies the saved size and appearance of the bar. */
    void applySaved() {
        Context context = getContext();
        setSize(AppSettings.barWidthDp(context), AppSettings.barHeightDp(context));
        setSegments(AppSettings.barSegments(context));
        setRounded(AppSettings.barRounded(context));
        setAppearance(AppSettings.barHorizontal(context), AppSettings.barStyle(context),
                AppSettings.barFill(context),
                AppSettings.barColor(context), AppSettings.barBackground(context));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float density = getResources().getDisplayMetrics().density;
        setMeasuredDimension(VolumeBadgeView.px(widthDp, density),
                VolumeBadgeView.px(heightDp, density));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cornerRadius = dp(VolumeBadgeView.CORNER_DP);
        box.set(0, 0, getWidth(), getHeight());
        canvas.drawRoundRect(box, cornerRadius, cornerRadius, backgroundPaint);

        /*
         * The track keeps the same margin to every edge of the panel, except that a panel
         * shorter along the bar than across it gets a smaller margin at the ends.
         */
        float shortSide = horizontal ? getHeight() : getWidth();
        float length = horizontal ? getWidth() : getHeight();
        float thickness = Math.max(dp(MIN_THICKNESS_DP), shortSide * fillPercent / 100f);
        float inset = Math.max(0, (shortSide - thickness) / 2);
        float endInset = Math.min(inset, Math.max(0, (length - thickness) / 2));
        if (horizontal) {
            float top = (getHeight() - thickness) / 2;
            track.set(endInset, top, getWidth() - endInset, top + thickness);
        } else {
            float left = (getWidth() - thickness) / 2;
            track.set(left, endInset, left + thickness, getHeight() - endInset);
        }
        Shader shader = color == AppSettings.GRADIENT ? gradient() : null;
        fillPaint.setShader(shader);
        outlinePaint.setShader(shader);
        if (shader == null) {
            fillPaint.setColor(color);
            outlinePaint.setColor(color);
        }
        float level = muted ? 0 : Math.max(0f, Math.min(fill, 1f));
        if (style == STYLE_SEGMENTED) {
            drawSegments(canvas, level);
            return;
        }
        float radius = rounded ? thickness / 2 : 0;
        trackPath.reset();
        trackPath.addRoundRect(track, radius, radius, Path.Direction.CW);
        if (style == STYLE_OUTLINE) {
            outlinePaint.setStrokeWidth(dp(OUTLINE_DP));
            canvas.drawPath(trackPath, outlinePaint);
        } else if (style != STYLE_NO_TRACK) {
            canvas.drawPath(trackPath, trackPaint);
        }
        if (level <= 0) {
            return;
        }
        canvas.save();
        canvas.clipPath(trackPath);
        if (horizontal) {
            canvas.drawRect(track.left, track.top, track.left + level * track.width(),
                    track.bottom, fillPaint);
        } else {
            canvas.drawRect(track.left, track.bottom - level * track.height(),
                    track.right, track.bottom, fillPaint);
        }
        canvas.restore();
    }

    /** The gradient along the current track, made again only when the track moves. */
    private Shader gradient() {
        if (gradient == null || !gradientTrack.equals(track) || gradientHorizontal != horizontal) {
            gradient = horizontal
                    ? new LinearGradient(track.left, 0, track.right, 0, GRADIENT, null,
                            Shader.TileMode.CLAMP)
                    : new LinearGradient(0, track.bottom, 0, track.top, GRADIENT, null,
                            Shader.TileMode.CLAMP);
            gradientTrack.set(track);
            gradientHorizontal = horizontal;
        }
        return gradient;
    }

    /**
     * Draws the track as separate blocks from the empty end; a block is lit once reached. The
     * gaps take at most half of the track, so every block stays inside it.
     */
    private void drawSegments(Canvas canvas, float level) {
        float length = horizontal ? track.width() : track.height();
        float gap = Math.min(dp(SEGMENT_GAP_DP), length / (2f * segments));
        float size = (length - gap * (segments - 1)) / segments;
        int lit = level <= 0 ? 0 : Math.max(1, Math.round(level * segments));
        for (int i = 0; i < segments; i++) {
            float start = i * (size + gap);
            if (horizontal) {
                segment.set(track.left + start, track.top, track.left + start + size,
                        track.bottom);
            } else {
                segment.set(track.left, track.bottom - start - size, track.right,
                        track.bottom - start);
            }
            float radius = rounded ? Math.min(segment.width(), segment.height()) / 2 : 0;
            canvas.drawRoundRect(segment, radius, radius, i < lit ? fillPaint : trackPaint);
        }
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
