package io.github.domanell.arcvolume;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.StateSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.function.IntConsumer;

/**
 * Views for the app screens, built in code in the style of Android TV settings: a vertical
 * list of rows with a title and a summary, a light fill on the focused row, and changes that
 * apply at once. Up/Down is the only focus movement inside a list.
 *
 * <p>Every piece of text on a screen has one of these roles, and a role fixes its style and
 * color. Screens never pick a size or a color themselves. The styles are the sizes and
 * tracking of the Material 3 TV type scale (androidx.tv.material3 TypographyTokens), which is
 * made for a 960x540 dp screen like the one this app runs on.
 * <ul>
 * <li>{@link #title} (headline large): the screen name, once per screen.</li>
 * <li>{@link #heading} (title large): a titled block inside a screen, and a status line such
 * as the calibration progress.</li>
 * <li>Row title and row value (18 sp, between title medium and title large): the name of a
 * setting and its current value, inside a {@link Row}. They are the largest text after the
 * screen name so the list reads from the couch.</li>
 * <li>{@link #body} (body large): text the user has to read to understand or act on the
 * current state: instructions, status explanations, warnings, key hints.</li>
 * <li>{@link #bodyMuted} (body medium, muted color): supporting text that can be skipped: a
 * screen's intro, footnotes, captions, and a row summary.</li>
 * <li>{@link #link} (body large): a focusable text that opens a page.</li>
 * <li>{@link #button} (label large): an action on a screen that is not a list of rows.</li>
 * <li>{@link #statusChip} (label large): a short colored state label.</li>
 * <li>{@link #monospace}: dense log output, outside the scale.</li>
 * </ul>
 */
final class Ui {
    /*
     * Vertical spacing in dp, on a 4 dp grid: between related items, where a new group of items
     * starts, and between the major blocks of a screen.
     */
    static final int GAP = 8;
    static final int SECTION = 16;
    static final int BLOCK = 24;

    static final int STATUS_OK = 0xFF81C995;
    static final int STATUS_WARN = 0xFFFDD663;
    static final int STATUS_ERROR = 0xFFF28B82;
    /** Alpha of the chip fill, about 20%. */
    private static final int CHIP_TINT = 0x33000000;

    static final int BACKGROUND = 0xFF121418;
    static final int PANEL = 0xF2202329;
    private static final int TEXT = 0xFFECEDEF;
    private static final int TEXT_MUTED = 0xFFA4A9B1;
    private static final int TEXT_DISABLED = 0xFF5F646B;
    private static final int FILL_IDLE = 0x1FFFFFFF;
    private static final int FILL_DISABLED = 0x0AFFFFFF;
    private static final int FILL_FOCUSED = 0xFFECEDEF;
    private static final int TEXT_ON_FOCUS = 0xFF121418;
    private static final int SUMMARY_ON_FOCUS = 0xFF3C4043;
    private static final int LINK = 0xFF8AB4F8;
    private static final int LINK_FOCUSED = 0xFFFFFFFF;
    private static final int TRACK_ON = 0xFF8AB4F8;
    private static final int TRACK_ON_FOCUSED = 0xFF1A73E8;
    private static final int TRACK_OFF = 0xFF5F646B;
    private static final int TRACK_OFF_FOCUSED = 0xFF9AA0A6;

    /** Line height as a multiple of the font's own, the same for every text. */
    private static final float LINE_SPACING = 1.15f;

    /** Tracking is in sp as in the type scale tokens; {@code text()} converts it to em. */
    private static final class Style {
        final float size;
        final float tracking;
        final boolean medium;

        Style(float size, float tracking, boolean medium) {
            this.size = size;
            this.tracking = tracking;
            this.medium = medium;
        }
    }

    private static final Style HEADLINE_LARGE = new Style(32, 0f, false);
    private static final Style TITLE_LARGE = new Style(22, 0f, false);
    private static final Style ROW_TITLE = new Style(18, 0.2f, true);
    private static final Style ROW_VALUE = new Style(18, 0.2f, false);
    private static final Style BODY_LARGE = new Style(16, 0.5f, false);
    private static final Style BODY_MEDIUM = new Style(14, 0.2f, false);
    private static final Style LABEL_LARGE = new Style(14, 0.1f, true);
    private static final int MONOSPACE_SP = 11;

    private static final int[] FOCUSED = {android.R.attr.state_focused};
    private static final int[] DISABLED = {-android.R.attr.state_enabled};
    private static final int[] FOCUSED_CHECKED =
            {android.R.attr.state_focused, android.R.attr.state_checked};
    private static final int[] CHECKED = {android.R.attr.state_checked};

    /**
     * A full-width focusable row: title, optional summary under it, and an optional value or
     * switch on the right.
     */
    static final class Row {
        final LinearLayout view;
        final TextView title;
        final TextView summary;
        final TextView value;
        Switch toggle;

        Row(LinearLayout view, TextView title, TextView summary, TextView value) {
            this.view = view;
            this.title = title;
            this.summary = summary;
            this.value = value;
        }

        /** Sets the summary; an empty one is hidden. */
        void setSummary(CharSequence text) {
            summary.setText(text);
            show(summary, text.length() > 0);
        }

        void setValue(CharSequence text) {
            value.setText(text);
            show(value, text.length() > 0);
        }

        /** A disabled row is dimmed and skipped by focus. */
        void setEnabled(boolean enabled) {
            view.setEnabled(enabled);
            view.setFocusable(enabled);
        }
    }

    private Ui() {
    }

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    /** Sets a scrolling content column, padded to the TV safe area, and returns the column. */
    static LinearLayout screen(Activity activity) {
        ScrollView scroll = new ScrollView(activity);
        scroll.setBackgroundColor(BACKGROUND);
        scroll.setFillViewport(true);
        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(activity, 120), dp(activity, 27), dp(activity, 120), dp(activity, 27));
        scroll.addView(column, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        activity.setContentView(scroll);
        return column;
    }

    static TextView title(Context context, String text) {
        return text(context, text, HEADLINE_LARGE, TEXT);
    }

    static TextView heading(Context context, String text) {
        return text(context, text, TITLE_LARGE, TEXT);
    }

    /** Text the user has to read to understand or act on the current state. */
    static TextView body(Context context, String text) {
        return text(context, text, BODY_LARGE, TEXT);
    }

    /** Supporting text that can be skipped. */
    static TextView bodyMuted(Context context, String text) {
        return text(context, text, BODY_MEDIUM, TEXT_MUTED);
    }

    /** Dense log output, smaller than any other text so a page fits on the screen. */
    static TextView monospace(Context context) {
        TextView view = new TextView(context);
        view.setTextColor(TEXT);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, MONOSPACE_SP);
        view.setTypeface(Typeface.MONOSPACE);
        return view;
    }

    /** A focusable text link; focus turns it white and medium weight. */
    static TextView link(Context context, String label, View.OnClickListener onClick) {
        TextView view = text(context, label, BODY_LARGE, LINK);
        view.setId(View.generateViewId());
        view.setPaintFlags(view.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        view.setPadding(0, dp(context, 4), 0, dp(context, 4));
        view.setTextColor(new ColorStateList(
                new int[][] {FOCUSED, StateSet.WILD_CARD},
                new int[] {LINK_FOCUSED, LINK}));
        view.setFocusable(true);
        Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        view.setOnFocusChangeListener((v, focused) ->
                view.setTypeface(focused ? medium : Typeface.DEFAULT));
        view.setOnClickListener(onClick);
        return view;
    }

    /**
     * A pill button like those of the system dialogs on Android TV. It keeps the width of
     * {@code label}, so a shorter label does not resize it.
     */
    static TextView button(Context context, String label, View.OnClickListener onClick) {
        TextView view = text(context, label, LABEL_LARGE, TEXT);
        view.setTextColor(textColors(TEXT_ON_FOCUS, TEXT));
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(dp(context, 40));
        view.setPadding(dp(context, 20), 0, dp(context, 20), 0);
        view.setBackground(fill(context, 20));
        view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        view.setMinWidth(view.getMeasuredWidth());
        view.setFocusable(true);
        view.setOnClickListener(onClick);
        return view;
    }

    /**
     * A column on a lighter panel that sets one block of a screen apart from the rest. The sides
     * have {@link #BLOCK} padding; top and bottom have less, as text lines add space there.
     */
    static LinearLayout card(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        int side = dp(context, BLOCK);
        int top = dp(context, SECTION);
        card.setPadding(side, top, side, top);
        card.setBackground(shape(context, PANEL, 12));
        return card;
    }

    /** A small rounded label; its text color is the status color and its fill a tint of it. */
    static TextView statusChip(Context context) {
        TextView view = text(context, "", LABEL_LARGE, STATUS_OK);
        view.setPadding(dp(context, 12), dp(context, 4), dp(context, 12), dp(context, 4));
        return view;
    }

    static void setStatusChip(TextView chip, String label, int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor((color & 0x00FFFFFF) | CHIP_TINT);
        shape.setCornerRadius(dp(chip.getContext(), 14));
        chip.setBackground(shape);
        chip.setTextColor(color);
        chip.setText(label);
    }

    private static TextView text(Context context, String text, Style style, int color) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextColor(color);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, style.size);
        view.setLineSpacing(0, LINE_SPACING);
        view.setLetterSpacing(style.tracking / style.size);
        if (style.medium) {
            view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }
        return view;
    }

    /** A row that runs {@code onClick} on OK; with a null listener OK does nothing. */
    static Row row(Context context, String title, View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, 56));
        row.setPadding(dp(context, 20), dp(context, 10), dp(context, 20), dp(context, 10));
        row.setBackground(fill(context, 8));
        row.setOnClickListener(onClick);
        row.setFocusable(true);
        row.setClickable(onClick != null);

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setDuplicateParentStateEnabled(true);
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TextView name = text(context, title, ROW_TITLE, TEXT);
        name.setTextColor(textColors(TEXT_ON_FOCUS, TEXT));
        name.setDuplicateParentStateEnabled(true);
        texts.addView(name);

        TextView summary = bodyMuted(context, "");
        summary.setTextColor(textColors(SUMMARY_ON_FOCUS, TEXT_MUTED));
        summary.setDuplicateParentStateEnabled(true);
        texts.addView(summary);
        show(summary, false);

        TextView value = text(context, "", ROW_VALUE, TEXT);
        value.setTextColor(textColors(TEXT_ON_FOCUS, TEXT));
        value.setDuplicateParentStateEnabled(true);
        value.setGravity(Gravity.END);
        value.setSingleLine(true);
        LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        valueParams.leftMargin = dp(context, 16);
        row.addView(value, valueParams);
        show(value, false);
        return new Row(row, name, summary, value);
    }

    /**
     * Row with a switch on the right; OK on the row runs {@code onClick}, which sets the switch.
     * The switch only mirrors the row's focus, so its colors stay readable on the focus fill.
     */
    static Row switchRow(Context context, String title, View.OnClickListener onClick) {
        Row row = row(context, title, onClick);
        Switch toggle = new Switch(context);
        toggle.setFocusable(false);
        toggle.setClickable(false);
        toggle.setDuplicateParentStateEnabled(true);
        toggle.setThumbTintList(new ColorStateList(
                new int[][] {FOCUSED, CHECKED, StateSet.WILD_CARD},
                new int[] {TEXT_ON_FOCUS, TEXT, TEXT_MUTED}));
        toggle.setThumbTintMode(PorterDuff.Mode.SRC_IN);
        toggle.setTrackTintList(new ColorStateList(
                new int[][] {FOCUSED_CHECKED, FOCUSED, CHECKED, StateSet.WILD_CARD},
                new int[] {TRACK_ON_FOCUSED, TRACK_OFF_FOCUSED, TRACK_ON, TRACK_OFF}));
        // SRC replaces the theme's translucent track color with an opaque one.
        toggle.setTrackTintMode(PorterDuff.Mode.SRC);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.leftMargin = dp(context, 16);
        row.view.addView(toggle, params);
        row.toggle = toggle;
        return row;
    }

    /**
     * Row whose value changes with Left/Right, like a TV settings slider; {@code onStep} gets
     * -1 or +1. Left/Right never move focus out of the row.
     */
    static Row stepperRow(Context context, String title, IntConsumer onStep) {
        return stepperRow(context, title, (direction, repeats) -> onStep.accept(direction));
    }

    /** Receives a stepper press: -1 or +1, and how many key repeats came before it. */
    interface StepListener {
        /** {@code repeats} is 0 for the first press and grows while the key is held. */
        void onStep(int direction, int repeats);
    }

    static Row stepperRow(Context context, String title, StepListener onStep) {
        Row row = row(context, title, null);
        row.view.setOnKeyListener((v, keyCode, event) -> {
            if (keyCode != KeyEvent.KEYCODE_DPAD_LEFT && keyCode != KeyEvent.KEYCODE_DPAD_RIGHT) {
                return false;
            }
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                onStep.onStep(keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1,
                        event.getRepeatCount());
            }
            return true;
        });
        return row;
    }

    /** Stepper value with arrows that show which directions are still possible. */
    static String stepperValue(String value, boolean canDecrease, boolean canIncrease) {
        return (canDecrease ? "‹   " : "    ") + value + (canIncrease ? "   ›" : "    ");
    }

    /** Adds a full-width child with a top margin. */
    static <T extends View> T add(LinearLayout parent, T child, int topMarginDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(parent.getContext(), topMarginDp);
        parent.addView(child, params);
        return child;
    }

    static void show(View view, boolean visible) {
        view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private static ColorStateList textColors(int focused, int idle) {
        return new ColorStateList(
                new int[][] {DISABLED, FOCUSED, StateSet.WILD_CARD},
                new int[] {TEXT_DISABLED, focused, idle});
    }

    private static Drawable fill(Context context, int radiusDp) {
        StateListDrawable states = new StateListDrawable();
        states.addState(DISABLED, shape(context, FILL_DISABLED, radiusDp));
        states.addState(FOCUSED, shape(context, FILL_FOCUSED, radiusDp));
        states.addState(StateSet.WILD_CARD, shape(context, FILL_IDLE, radiusDp));
        return states;
    }

    private static Drawable shape(Context context, int color, int radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(context, radiusDp));
        return shape;
    }
}
