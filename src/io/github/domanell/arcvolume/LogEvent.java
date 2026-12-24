package io.github.domanell.arcvolume;

import java.util.Locale;

/** One line of the {@link DebugLog}. */
final class LogEvent {
    static final int NO_GAP = -1;

    final int number;
    /** Milliseconds since the previous event; {@link #NO_GAP} for the first one. */
    final int gapMs;
    final String text;

    LogEvent(int number, int gapMs, String text) {
        this.number = number;
        this.gapMs = gapMs;
        this.text = text;
    }

    /** The line as the Events page prints it; website/log/decode.js prints the same. */
    @Override
    public String toString() {
        return String.format(Locale.US, "#%-3d %-8s %s", number,
                gapMs == NO_GAP ? "start" : "+" + gapMs + "ms", text);
    }
}
