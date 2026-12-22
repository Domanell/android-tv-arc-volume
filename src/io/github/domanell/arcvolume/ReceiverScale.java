package io.github.domanell.arcvolume;

/**
 * Converts the TV's stream index to the number a receiver shows on its own display.
 *
 * <p>Some receivers report their level to the TV as a share of the TV's range: one that goes up
 * to 74 reports 67 of 100 for its level 50. The share is rounded down on the way, so the
 * conversion back rounds up. That returns every receiver level exactly as long as the TV's range
 * is not the smaller one.
 *
 * <p>While it is off, the number is the index itself.
 */
final class ReceiverScale {
    static final int OFF = 0;

    private final int streamMin;
    private final int streamMax;
    private final int receiverMax;

    /** {@code receiverMax} is the highest number the receiver shows, or {@link #OFF}. */
    ReceiverScale(int streamMin, int streamMax, int receiverMax) {
        this.streamMin = streamMin;
        this.streamMax = streamMax;
        this.receiverMax = streamMax > streamMin ? receiverMax : OFF;
    }

    boolean on() {
        return receiverMax != OFF;
    }

    /** The lowest number that can be shown. */
    int min() {
        return on() ? 0 : streamMin;
    }

    /** The highest number that can be shown. */
    int max() {
        return on() ? receiverMax : streamMax;
    }

    /** The number to show for an index the receiver has reported. */
    int level(int index) {
        if (!on()) {
            return index;
        }
        int range = streamMax - streamMin;
        int share = Math.max(0, Math.min(range, index - streamMin));
        return (share * receiverMax + range - 1) / range;
    }
}
