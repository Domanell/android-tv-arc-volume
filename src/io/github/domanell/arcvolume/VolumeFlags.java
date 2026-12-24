package io.github.domanell.arcvolume;

/**
 * Bits of the flags in the TV's volume broadcast. Stock Android puts no flags in this broadcast;
 * TCL firmware adds them as {@code android.media.EXTRA_VOLUME_FLAGS} with the values of the
 * hidden AudioManager flags.
 */
final class VolumeFlags {
    /** Passed as flags when the broadcast carries none. */
    static final int NONE = -1;
    /** AudioManager.FLAG_FROM_KEY: a remote key press handled by the TV. */
    static final int FROM_KEY = 1 << 12;
    /** AudioManager.FLAG_HDMI_SYSTEM_AUDIO_VOLUME: a volume report from the HDMI audio device. */
    static final int HDMI_REPORT = 1 << 8;
    /**
     * A repeat of a held remote key. Not an AudioManager flag: the meaning is read from TCL logs,
     * where every repeat has it and no single press does.
     */
    static final int HELD_KEY = 1 << 14;

    private VolumeFlags() {
    }

    static boolean fromKey(int flags) {
        return flags != NONE && (flags & FROM_KEY) != 0;
    }

    static boolean hdmiReport(int flags) {
        return flags != NONE && (flags & HDMI_REPORT) != 0;
    }

    static boolean heldKey(int flags) {
        return flags != NONE && (flags & HELD_KEY) != 0;
    }
}
