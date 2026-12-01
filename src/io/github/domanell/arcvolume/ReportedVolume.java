package io.github.domanell.arcvolume;

/** Keeps the last level from an Android event marked as an HDMI system-audio update. */
final class ReportedVolume {
    static final int UNKNOWN = -1;

    private int last = UNKNOWN;

    int onEvent(int flags, int value) {
        if (flags >= 0
                && (flags & HalfStepTracker.FLAG_HDMI_REPORT) != 0 && value >= 0) {
            last = value;
        }
        return last;
    }

    int value() {
        return last;
    }
}
