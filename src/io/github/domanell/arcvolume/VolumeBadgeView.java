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
 * panel by default: same width, near-square corners, translucent black, no border. Width,
 * height, number size, color and background are adjustable.
 */
final class VolumeBadgeView extends View {
    static final int WIDTH_DP = 44;
    static final int HEIGHT_DP = 32;

    /** Colors offered for the number and the bar fill, saved as ARGB values. */
    static final int[] COLORS = {
            0xFFFFFFFF, 0xFFFDD663, 0xFFFCAD70, 0xFFF28B82, 0xFFFF8BCB,
            0xFFC58AF9, 0xFF8AB4F8, 0xFF78D9EC, 0xFF81C995, 0xFF00FF00};
    static final String[] COLOR_NAMES = {
            "White", "Yellow", "Orange", "Red", "Pink", "Purple", "Blue", "Cyan", "Green",
            "Retro green"};

    private static final int MUTED_ICON = 0xFFFF6B6B;
    private static final float ICON_UNITS = 24f;
    static final float CORNER_DP = 1;
    /**
     * Alpha of the overlay windows and of the preview samples: the highest alpha at which an
     * untouchable overlay still lets touches through to the window below.
     */
    static final float OVERLAY_ALPHA = AppSettings.MAX_BACKGROUND / 100f;
    /** The muted icon takes this share of the box height, and at most 60% of its width. */
    private static final float ICON_SHARE = 20f / HEIGHT_DP;

    private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path speaker = new Path();
    private final RectF box = new RectF();

    private int widthDp = WIDTH_DP;
    private int heightDp = HEIGHT_DP;
    private String label = "";
    private boolean muted;

    VolumeBadgeView(Context context) {
        super(context);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFontFeatureSettings("tnum");
        setAppearance(COLORS[0], AppSettings.DEFAULT_BACKGROUND, AppSettings.DEFAULT_TEXT_SP);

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

    void setState(int volume, boolean muted) {
        setState(String.valueOf(volume), muted);
    }

    void setState(String label, boolean muted) {
        this.label = label;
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
     * Sets the color of the number, the background opacity as seen on screen and the number
     * size in sp.
     */
    void setAppearance(int color, int backgroundPercent, int textSp) {
        textPaint.setColor(color);
        backgroundPaint.setColor(backgroundColor(backgroundPercent));
        textPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, textSp,
                getResources().getDisplayMetrics()));
        invalidate();
    }

    /** Applies the saved size and appearance of the number box. */
    void applySaved() {
        Context context = getContext();
        setSize(AppSettings.widthDp(context), AppSettings.heightDp(context));
        setAppearance(AppSettings.color(context), AppSettings.background(context),
                AppSettings.textSp(context));
    }

    /**
     * Black at the given opacity as seen on screen. The element is drawn at
     * {@link #OVERLAY_ALPHA}, so the color is drawn at percent / 80 of full alpha.
     */
    static int backgroundColor(int percent) {
        int alpha = Math.round(255f * percent / AppSettings.MAX_BACKGROUND);
        return Color.argb(Math.min(255, alpha), 0, 0, 0);
    }

    static int px(int dp, float density) {
        return Math.round(dp * density);
    }

    /**
     * Screen frame of an element of {@code widthDp} x {@code heightDp}, anchored by its top-right
     * corner: {@code rightDp} from the right screen edge and {@code topDp} below the vertical
     * screen center. The frame is moved back inside the screen if any part of it would be
     * outside.
     */
    static Rect frame(int screenWidth, int screenHeight, float density,
            int rightDp, int topDp, int widthDp, int heightDp) {
        int width = px(widthDp, density);
        int height = px(heightDp, density);
        int left = clamp(screenWidth - Math.round(rightDp * density) - width, 0, screenWidth - width);
        int top = clamp(screenHeight / 2 + Math.round(topDp * density), 0, screenHeight - height);
        return new Rect(left, top, left + width, top + height);
    }

    static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float density = getResources().getDisplayMetrics().density;
        setMeasuredDimension(px(widthDp, density), px(heightDp, density));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cornerRadius = dp(CORNER_DP);
        box.set(0, 0, getWidth(), getHeight());
        canvas.drawRoundRect(box, cornerRadius, cornerRadius, backgroundPaint);

        if (muted) {
            drawMutedIcon(canvas);
            return;
        }
        Paint.FontMetrics metrics = textPaint.getFontMetrics();
        float baseline = getHeight() / 2f - (metrics.ascent + metrics.descent) / 2;
        canvas.drawText(label, getWidth() / 2f, baseline, textPaint);
    }

    /** Draws a crossed-out speaker from a 24x24 unit box, centered in the box. */
    private void drawMutedIcon(Canvas canvas) {
        float iconSize = Math.min(getHeight() * ICON_SHARE, getWidth() * 0.6f);
        canvas.save();
        canvas.translate((getWidth() - iconSize) / 2, (getHeight() - iconSize) / 2);
        canvas.scale(iconSize / ICON_UNITS, iconSize / ICON_UNITS);
        canvas.drawPath(speaker, iconFill);
        canvas.drawLine(16, 9, 22, 15, iconStroke);
        canvas.drawLine(22, 9, 16, 15, iconStroke);
        canvas.restore();
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
