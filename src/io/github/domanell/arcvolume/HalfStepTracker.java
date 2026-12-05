package io.github.domanell.arcvolume;

/**
 * Estimates the level of a receiver that moves in half steps, from the whole-number stream index
 * the TV passes on. Levels are counted in half-units, so 105 is level 52.5.
 *
 * <p>A remote press first moves the TV's own index by a whole level (a local change). The
 * receiver moves by half a level and reports a whole number back only when its own whole-number
 * level changes, so some presses are never reported. Each local press therefore moves the
 * estimate by half a level. A report keeps the estimate when it is compatible with it (the
 * reported level is within half a level of it, so it may be the same half step rounded) and
 * replaces it otherwise, for example after a press on the receiver's own remote.
 *
 * <p>The estimate has no bound of its own: with no reports it moves half a level per press,
 * which stays closer to a silent receiver than the index, which moves a whole level per press.
 */
final class HalfStepTracker {
    private final int min;
    private final int max;
    private int shown;
    private int lastIndex;
    private boolean pendingLocal;

    HalfStepTracker(int index, int min, int max) {
        this.min = 2 * min;
        this.max = 2 * max;
        this.shown = 2 * index;
        this.lastIndex = index;
    }

    /** The estimate in half-units. */
    int shown() {
        return shown;
    }

    /** Whether the flags mark a remote key press handled by the TV; true too when there are none. */
    static boolean isKeyPress(int flags) {
        return flags == VolumeFlags.NONE || VolumeFlags.fromKey(flags);
    }

    /**
     * Handles one index change and returns the estimate in half-units. Without flags the change
     * cannot be told apart, so the index is shown as it is.
     */
    int onIndex(int previous, int index, int flags) {
        boolean local = VolumeFlags.fromKey(flags) && !VolumeFlags.hdmiReport(flags)
                && Math.abs(index - previous) == 1;
        if (local) {
            shown = Math.max(min, Math.min(max, shown + Integer.signum(index - previous)));
            pendingLocal = true;
        } else {
            boolean compatibleReport = VolumeFlags.hdmiReport(flags) && pendingLocal
                    && Math.abs(shown - 2 * index) <= 1;
            if (!compatibleReport) {
                shown = 2 * index;
            }
            pendingLocal = false;
        }
        lastIndex = index;
        return shown;
    }

    /**
     * Called once the index has stopped changing. An index that differs from the last one seen
     * was missed as an event, so it replaces the estimate. Returns the estimate in half-units.
     */
    int settle(int index) {
        if (index != lastIndex) {
            shown = 2 * index;
            lastIndex = index;
        }
        pendingLocal = false;
        return shown;
    }
}
