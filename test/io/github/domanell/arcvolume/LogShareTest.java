package io.github.domanell.arcvolume;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.zip.Inflater;

/** Packs logs with {@link LogShare}, unpacks them here and compares the text. */
public final class LogShareTest {
    private static final String STATE = "App 1.7.0\nTCL Smart TV Pro, Android 14 (SDK 34)\n\n"
            + "Outputs\n  HDMI_EARC \"Café\"\n";

    /** Lines of real logs, and lines with numbers that must stay as they are. */
    private static final String[] LINES = {
        "VOL 100>99 shown=99 key=Y mute=N FLAGS=4097",
        "VOL 98>95 shown=95 key=Y mute=N FLAGS=20481",
        "VOL 83>97 shown=97 key=Y mute=N FLAGS=256",
        "VOL 52>53 shown=52.5 key=Y mute=N ARC_VOLUME_ACTION=1 FLAGS=4097",
        "VOL 20>21 now=22 shown=22 key=Y mute=N FLAGS=4097",
        "VOL 20>-1 now=22 shown=22 key=Y mute=N",
        "SETTLED now=70 step=1 learn=Y", "SETTLED now=53 shown=52.5 half-step",
        "LEARNED step=2", "MUTE now=0 mute=Y STREAM_MUTED=true",
        "VOL -1>07 shown=? key=N", "VOL 1000>0.25 shown=1.50 key=N", "VOL 5.5>05.5 A=[1, 2]",
        "BADGE add failed: java.lang.IllegalStateException: $1 \\ ~ é",
    };

    private int offset;
    private byte[] data;

    private LogShareTest() {
    }

    public static void main(String[] args) {
        Random random = new Random(1);
        expect("empty log", 0, check(new ArrayList<>()));
        for (int run = 0; run < 300; run++) {
            check(log(random, random.nextInt(301), LINES));
        }
        expect("short log", 60, check(log(random, 60, Arrays.copyOf(LINES, 6))));
        int count = check(log(random, 300, Arrays.copyOf(LINES, 6)));
        if (count < 100) {
            throw new AssertionError("only " + count + " events fit");
        }
        oversized(random);
        System.out.println("LogShareTest passed, " + count + " random events fit");
    }

    private static List<LogEvent> log(Random random, int count, String[] lines) {
        List<LogEvent> events = new ArrayList<>();
        int first = 1 + random.nextInt(500);
        for (int i = 0; i < count; i++) {
            events.add(new LogEvent(first + i, i == 0 ? LogEvent.NO_GAP : random.nextInt(1000000),
                    lines[random.nextInt(lines.length)]));
        }
        return events;
    }

    /** Text that does not compress is cut, so that a code can always be made. */
    private static void oversized(Random random) {
        StringBuilder noise = new StringBuilder();
        for (int i = 0; i < 5000; i++) {
            noise.append((char) (0x4E00 + random.nextInt(5000)));
        }
        List<LogEvent> events = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            events.add(new LogEvent(i + 1, i, noise.substring(i * 100, i * 100 + 300)));
        }
        QrCode.encode(LogShare.PAGE, LogShare.of(noise.toString(), events).digits);
        LogShare log = LogShare.of(STATE, events);
        QrCode.encode(LogShare.PAGE, log.digits);
        expect("huge events", log.eventCount, new LogShareTest().lines(log.digits, STATE).size());
    }

    /** Returns the number of events in the code; they must be the newest ones. */
    private static int check(List<LogEvent> events) {
        LogShare log = LogShare.of(STATE, events);
        QrCode.encode(LogShare.PAGE, log.digits);
        List<String> lines = new LogShareTest().lines(log.digits, STATE);
        expect("events", log.eventCount, lines.size());
        int skipped = events.size() - lines.size();
        for (int i = 0; i < lines.size(); i++) {
            expect("event", events.get(skipped + i).toString(), lines.get(i));
        }
        return lines.size();
    }

    private List<String> lines(String digits, String state) {
        data = unpack(digits);
        expect("format", 1, number());
        expect("state", state.trim(), text().trim());
        int count = number();
        int first = number();
        String[] patterns = text().split("\n");
        int[] indexes = new int[count];
        int[] gaps = new int[count];
        for (int i = 0; i < count; i++) {
            indexes[i] = number();
        }
        for (int i = 0; i < count; i++) {
            gaps[i] = number();
        }
        List<String> lines = new ArrayList<>();
        int halves = 0;
        for (int i = 0; i < count; i++) {
            StringBuilder line = new StringBuilder();
            for (char c : patterns[indexes[i]].toCharArray()) {
                if (c == '\u0001') {
                    int change = number();
                    halves += change >>> 1 ^ -(change & 1);
                    line.append(halves / 2).append(halves % 2 == 0 ? "" : ".5");
                } else {
                    line.append(c);
                }
            }
            lines.add(new LogEvent(first + i, gaps[i] - 1, line.toString()).toString());
        }
        expect("end of data", data.length, offset);
        return lines;
    }

    private int number() {
        int value = 0;
        for (int shift = 0; ; shift += 7) {
            int b = data[offset++];
            value |= (b & 0x7F) << shift;
            if (b >= 0) {
                return value;
            }
        }
    }

    private String text() {
        int length = number();
        offset += length;
        return new String(data, offset - length, length, StandardCharsets.UTF_8);
    }

    private static byte[] unpack(String digits) {
        StringBuilder bits = new StringBuilder();
        for (int i = 0; i < digits.length(); i += 4) {
            int group = Integer.parseInt(digits.substring(i, i + 4));
            bits.append(Integer.toBinaryString(1 << 13 | group).substring(1));
        }
        byte[] packed = new byte[bits.lastIndexOf("1") / 8];
        for (int i = 0; i < packed.length; i++) {
            packed[i] = (byte) Integer.parseInt(bits.substring(i * 8, i * 8 + 8), 2);
        }
        try {
            Inflater inflater = new Inflater();
            inflater.setInput(packed);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            while (!inflater.finished()) {
                int length = inflater.inflate(buffer);
                if (length == 0 && !inflater.finished()) {
                    throw new AssertionError("data is cut");
                }
                out.write(buffer, 0, length);
            }
            return out.toByteArray();
        } catch (java.util.zip.DataFormatException e) {
            throw new AssertionError(e);
        }
    }

    private static void expect(String what, Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError(what + ": expected " + expected + ", got " + actual);
        }
    }
}
