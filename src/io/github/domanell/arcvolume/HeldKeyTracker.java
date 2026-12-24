package io.github.domanell.arcvolume;

/**
 * Keeps the number steady while a volume key is held on a TV that marks held keys (see
 * {@link VolumeFlags#HELD_KEY}). Without held keys every event goes to {@link ScaledTracker}
 * unchanged.
 *
 * <p>While the key is held, the TV moves its own index several times faster than the soundbar
 * follows, and every soundbar report pulls the index back. The TV's moves therefore only tell the
 * direction: the number is one step ahead of the last report and does not turn back until a
 * report itself goes the other way.
 *
 * <p>This needs a soundbar that reports. Until the first report the TV's index is the volume and is
 * followed as it is, and again once the reports stop because the TV plays through its own speakers.
 * They have stopped after {@link #MAX_UNANSWERED} held moves without a report, or after
 * {@link #MAX_AFTER_PRESS} if the press that starts the hold was not answered either. The press
 * proves nothing with a step of 1: a report that equals the TV's index sends no event.
 */
final class HeldKeyTracker {
    /**
     * Held moves without a report after which none is expected. The TV makes one about every
     * 150 ms and a soundbar reports about every 500 ms.
     */
    private static final int MAX_UNANSWERED = 10;
    /**
     * The same after an unanswered press. The repeats start about 400 ms after the press, and a
     * soundbar usually answers in 200-300 ms, so two more moves leave time for a slow one.
     */
    private static final int MAX_AFTER_PRESS = 2;

    private final ReceiverScale scale;
    private final VolumePredictor predictor;
    private final ScaledTracker tracker;
    private int shown;
    /** The level a hold counts from: the last report, or the TV's own level before a press. */
    private int reported;
    private boolean reporting;
    private int unanswered;
    /** The last single press should have been followed by a report event, and was not yet. */
    private boolean pressUnanswered;
    /**
     * From a held move until the volume settles, the reports stop, or a key is pressed again after
     * a report.
     */
    private boolean holding;
    private int direction;
    /** The TV's index contains held moves that no report has corrected yet. */
    private boolean tvAhead;
    /** The moves since the last settle include held ones, so they say nothing about the step. */
    private boolean heldBurst;
    private boolean keyPress;

    /** All arguments must describe the same current {@code index}. */
    HeldKeyTracker(ReceiverScale scale, VolumePredictor predictor, ScaledTracker tracker,
            int index) {
        this.scale = scale;
        this.predictor = predictor;
        this.tracker = tracker;
        shown = scale.level(index);
        reported = shown;
    }

    /**
     * Handles one index change and returns the number to show. {@code previous} and {@code value}
     * are the event's own values; {@code index} is what {@link ScaledTracker} should follow, which
     * may be the current volume instead.
     */
    int onEvent(int previous, int value, int index, int flags) {
        if (VolumeFlags.hdmiReport(flags)) {
            shown = onReport(value, index, flags);
            return shown;
        }
        boolean held = VolumeFlags.heldKey(flags);
        if (held) {
            heldBurst = true;
            unanswered++;
            if (unanswered > (pressUnanswered ? MAX_AFTER_PRESS : MAX_UNANSWERED)) {
                reporting = false;
                tvAhead = false;
            }
        }
        if (reporting && (held || tvAhead)) {
            shown = onMoveAhead(Integer.signum(value - previous));
        } else {
            holding = false;
            pressUnanswered = !held && predictor.step() > 1;
            if (!held) {
                // The TV may have switched to an output with another volume, which sends no event.
                reported = scale.level(previous);
            }
            shown = follow(index, flags);
        }
        return shown;
    }

    /** Whether the last {@link #onEvent} change looked like a remote key press. */
    boolean wasKeyPress() {
        return keyPress;
    }

    /** The TV's index is ahead of the soundbar, whose report should still correct it. */
    boolean awaitingReport() {
        return tvAhead;
    }

    /** Whether a key was held since the last settle, so the changes are no step evidence. */
    boolean heldBurst() {
        return heldBurst;
    }

    /** Called once the index has stopped changing; see {@link VolumePredictor#settle}. */
    boolean settle(int index, boolean learn) {
        boolean usable = learn && !heldBurst;
        shown = scale.level(index);
        reported = shown;
        holding = false;
        tvAhead = false;
        heldBurst = false;
        return tracker.settle(index, usable);
    }

    private int onReport(int value, int index, int flags) {
        int before = reported;
        reported = scale.level(value);
        reporting = true;
        unanswered = 0;
        pressUnanswered = false;
        tvAhead = false;
        if (!holding) {
            return follow(index, flags);
        }
        keyPress = false;
        // Takes the reported level over as confirmed, for the next single press.
        tracker.settle(value, false);
        return Integer.signum(reported - before) == -direction ? reported : furthest(reported);
    }

    private int onMoveAhead(int moved) {
        holding = true;
        tvAhead = true;
        keyPress = true;
        if (moved == 0) {
            return shown;
        }
        direction = moved;
        int next = reported + direction * predictor.step();
        return furthest(Math.max(scale.min(), Math.min(scale.max(), next)));
    }

    /** The given number, or the one on screen if that is further in the held direction. */
    private int furthest(int number) {
        return direction > 0 ? Math.max(shown, number) : Math.min(shown, number);
    }

    private int follow(int index, int flags) {
        int number = tracker.onIndex(index, flags);
        keyPress = tracker.wasKeyPress();
        return number;
    }
}
