package io.github.domanell.arcvolume;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the HDMI-CEC messages the TV's system writes to the log. Only TCL builds do this: their
 * {@code TclHdmiControlService} logs every CEC command it sends and receives, which stock Android
 * does not. Reading the system log needs READ_LOGS, which only ADB can grant:
 * {@link #GRANT_COMMAND}.
 */
final class CecLog {
    static final String GRANT_COMMAND =
            "adb shell pm grant io.github.domanell.arcvolume android.permission.READ_LOGS";

    private static final String TAG = "TclHdmiControlService";
    private static final Pattern LINE = Pattern.compile(
            "\\d\\d-\\d\\d (\\d\\d:\\d\\d:\\d\\d\\.\\d+)\\s+\\w/" + TAG + "\\(\\s*\\d+\\):\\s+(.*)");
    private static final Pattern COMMAND = Pattern.compile("CECDEBUG (handle|send)CecCommand:(.*)");
    private static final Pattern SET_VOLUME =
            Pattern.compile("setStreamDeviceVolume, volume:(\\d+) ,flag:(\\d+)");

    private CecLog() {
    }

    static boolean granted(Context context) {
        return context.checkSelfPermission(Manifest.permission.READ_LOGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** The newest log lines of the service, or a text starting with "error:". Blocks. */
    static String read() {
        StringBuilder out = new StringBuilder();
        try {
            Process process = new ProcessBuilder("logcat", "-d", "-b", "system", "-t", "600",
                    "-v", "time", TAG + ":D", "*:S").redirectErrorStream(true).start();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    out.append(line).append('\n');
                }
            }
            process.waitFor();
        } catch (IOException | InterruptedException e) {
            return "error: " + e;
        }
        return out.toString();
    }

    /**
     * The CEC traffic that matters for volume, newest first: commands the TV received (R) and
     * sent (S) without the power-status polling, and the index the TV set from a report.
     */
    static String summarize(String log, int maxLines) {
        if (log.startsWith("error:")) {
            return log;
        }
        List<String> events = new ArrayList<>();
        for (String raw : log.split("\n")) {
            Matcher line = LINE.matcher(raw.trim());
            if (!line.matches()) {
                continue;
            }
            String time = line.group(1);
            String text = line.group(2);
            Matcher command = COMMAND.matcher(text);
            Matcher setVolume = SET_VOLUME.matcher(text);
            if (command.matches()) {
                if (!command.group(2).contains("Power Status")) {
                    events.add(time + " " + ("handle".equals(command.group(1)) ? "R " : "S ")
                            + withAudioStatus(command.group(2)));
                }
            } else if (setVolume.matches()) {
                events.add(time + "   TV sets index " + setVolume.group(1)
                        + " flags " + setVolume.group(2));
            }
        }
        if (events.isEmpty()) {
            return "No HDMI-CEC lines found in the system log. This page works only on TCL "
                    + "TVs, and only after some volume key presses.";
        }
        StringBuilder out = new StringBuilder("R received by the TV, S sent by the TV\n\n");
        for (int i = events.size() - 1, shown = 0; i >= 0 && shown < maxLines; i--, shown++) {
            out.append(events.get(i)).append('\n');
        }
        return out.toString();
    }

    /**
     * Appends the decoded level to a {@code <Report Audio Status>} message: its last byte holds
     * the volume in bits 0-6 and the mute flag in bit 7.
     */
    private static String withAudioStatus(String message) {
        if (!message.startsWith("<Report Audio Status>")) {
            return message;
        }
        try {
            int status = Integer.parseInt(message.substring(message.lastIndexOf(':') + 1).trim(), 16);
            return message + " = " + (status & 0x7F) + ((status & 0x80) != 0 ? " muted" : "");
        } catch (NumberFormatException e) {
            return message;
        }
    }
}
