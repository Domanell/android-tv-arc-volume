package io.github.domanell.arcvolume;

/**
 * Feeds the index changes to {@link VolumePredictor} as numbers of the {@link ReceiverScale}.
 *
 * <p>The TV moves its index by one on a key press, which can be less than one receiver level, so
 * the converted number may stay the same or lag behind quick presses. A change that is a press
 * therefore moves the number by at least one level from the last one. The receiver's report is
 * converted without that minimum. The predictor treats both alike, as it does without the scale.
 *
 * <p>Without flags a press and a report look alike; only the first change after a pause then
 * counts as a press. While the scale is off, every index goes to the predictor unchanged.
 */
final class ScaledTracker {
    private final ReceiverScale scale;
    private final VolumePredictor predictor;
    private int lastIndex;
    /** The last number passed to the predictor, which may show the one a step ahead. */
    private int level;
    private int shown;
    private boolean settled = true;
    private boolean keyPress;

    /** The predictor must start at the number of the same {@code index}. */
    ScaledTracker(ReceiverScale scale, VolumePredictor predictor, int index) {
        this.scale = scale;
        this.predictor = predictor;
        lastIndex = index;
        level = scale.level(index);
        shown = level;
    }

    /** Whether the last {@link #onIndex} change looked like a remote key press. */
    boolean wasKeyPress() {
        return keyPress;
    }

    /** Handles one index change and returns the number to show. */
    int onIndex(int index, int flags) {
        int next = scale.on() ? nextLevel(index, flags) : index;
        lastIndex = index;
        settled = false;
        if (scale.on() && next == level) {
            // The predictor counts changes, and a report of the same number is not one.
            keyPress = HalfStepTracker.isKeyPress(flags);
            return shown;
        }
        level = next;
        shown = predictor.onIndex(next);
        keyPress = predictor.wasKeyPress();
        return shown;
    }

    /** Called once the index has stopped changing; see {@link VolumePredictor#settle}. */
    boolean settle(int index, boolean learn) {
        lastIndex = index;
        level = scale.level(index);
        shown = level;
        settled = true;
        return predictor.settle(level, learn);
    }

    private int nextLevel(int index, int flags) {
        int next = scale.level(index);
        int direction = Integer.signum(index - lastIndex);
        boolean unmarked = flags == VolumeFlags.NONE;
        boolean press = unmarked ? settled
                : VolumeFlags.fromKey(flags) && !VolumeFlags.hdmiReport(flags);
        if (press || unmarked) {
            int nearest = press ? level + direction : level;
            if (direction > 0) {
                next = Math.max(next, nearest);
            } else if (direction < 0) {
                next = Math.min(next, nearest);
            }
        }
        return Math.max(scale.min(), Math.min(scale.max(), next));
    }
}
