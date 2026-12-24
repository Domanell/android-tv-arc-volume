package io.github.domanell.arcvolume;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.Deflater;

/**
 * Packs the debug log into a link that fits one QR code: the device state and as many of the newest
 * events as there is room for. The data follows the {@code #} of the link, a part that browsers do
 * not send to the server, and the page unpacks it on the phone (website/log/decode.js reads this
 * format).
 *
 * <p>The data is a zlib stream written as decimal digits, 4 for every 13 bits, after a closing 1
 * bit and zeros up to a whole group. Unpacked, it is a list of unsigned LEB128 numbers and UTF-8
 * texts with their length in front:
 * <pre>
 * format, text of the state,
 * number of events, number of the first event, text of the patterns separated by line feeds,
 * for each event, oldest first: index of its pattern,
 * for each event: 0 for "start", otherwise the gap in ms plus 1,
 * for each volume in the patterns: difference from the previous one in half steps, zigzag
 * </pre>
 * The website reads the app version from the first line of the state ("App 1.2.3") and the TV from
 * the second one. Links stay in reports, so the website has to keep reading every released format.
 *
 * <p>A pattern is the text of an event with {@link #VOLUME_MARK} in place of its volumes. The columns
 * and differences make a log 2 to 4 times smaller than its text compressed as it is.
 */
final class LogShare {
    static final String PAGE = "https://domanell.github.io/android-tv-arc-volume/log/#";

    private static final int FORMAT = 1;
    private static final char VOLUME_MARK = '\u0001';
    private static final Pattern VOLUME =
            Pattern.compile("(?<=VOL |>|now=|shown=)(0|[1-9]\\d{0,2})(\\.5)?(?![\\d.])");
    private static final Pattern CONTROL = Pattern.compile("\\p{Cntrl}");
    /** Keeps an event with unexpected extras small enough for one code. */
    private static final int MAX_EVENT_CHARS = 200;

    /** The digits that follow {@link #PAGE} in the link. */
    final String digits;
    /** How many of the newest events they hold. */
    final int eventCount;

    private LogShare(String digits, int eventCount) {
        this.digits = digits;
        this.eventCount = eventCount;
    }

    /** {@code events} are oldest first. */
    static LogShare of(String state, List<LogEvent> events) {
        int maxDigits = QrCode.maxDigits(PAGE.length());
        int total = events.size();
        String best = pack(state, events.subList(total, total));
        while (best.length() > maxDigits) {
            state = state.substring(0, state.length() * 3 / 4);
            best = pack(state, events.subList(total, total));
        }
        int fits = 0;
        int tooMany = total + 1;
        while (tooMany - fits > 1) {
            int count = (fits + tooMany) / 2;
            String digits = pack(state, events.subList(total - count, total));
            if (digits.length() <= maxDigits) {
                fits = count;
                best = digits;
            } else {
                tooMany = count;
            }
        }
        return new LogShare(best, fits);
    }

    private static String pack(String state, List<LogEvent> events) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeNumber(out, FORMAT);
        writeText(out, state);
        writeNumber(out, events.size());
        writeNumber(out, events.isEmpty() ? 0 : events.get(0).number);

        List<String> patterns = new ArrayList<>();
        ByteArrayOutputStream indexes = new ByteArrayOutputStream();
        ByteArrayOutputStream gaps = new ByteArrayOutputStream();
        ByteArrayOutputStream volumes = new ByteArrayOutputStream();
        int previous = 0;
        for (LogEvent event : events) {
            String line = CONTROL.matcher(event.text).replaceAll("?");
            if (line.length() > MAX_EVENT_CHARS) {
                line = line.substring(0, MAX_EVENT_CHARS);
            }
            Matcher volume = VOLUME.matcher(line);
            StringBuffer pattern = new StringBuffer();
            while (volume.find()) {
                int halves = 2 * Integer.parseInt(volume.group(1)) + (volume.group(2) == null ? 0 : 1);
                int change = halves - previous;
                previous = halves;
                writeNumber(volumes, change << 1 ^ change >> 31);
                volume.appendReplacement(pattern, String.valueOf(VOLUME_MARK));
            }
            volume.appendTail(pattern);
            int index = patterns.indexOf(pattern.toString());
            if (index < 0) {
                index = patterns.size();
                patterns.add(pattern.toString());
            }
            writeNumber(indexes, index);
            writeNumber(gaps, event.gapMs == LogEvent.NO_GAP ? 0 : event.gapMs + 1);
        }
        writeText(out, String.join("\n", patterns));
        for (ByteArrayOutputStream column : new ByteArrayOutputStream[] {indexes, gaps, volumes}) {
            out.write(column.toByteArray(), 0, column.size());
        }
        return toDigits(compress(out.toByteArray()));
    }

    private static void writeNumber(ByteArrayOutputStream out, int value) {
        while (value > 0x7F) {
            out.write(value & 0x7F | 0x80);
            value >>>= 7;
        }
        out.write(value);
    }

    private static void writeText(ByteArrayOutputStream out, String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        writeNumber(out, bytes.length);
        out.write(bytes, 0, bytes.length);
    }

    private static byte[] compress(byte[] data) {
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION);
        deflater.setInput(data);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        while (!deflater.finished()) {
            out.write(buffer, 0, deflater.deflate(buffer));
        }
        deflater.end();
        return out.toByteArray();
    }

    private static String toDigits(byte[] data) {
        StringBuilder out = new StringBuilder();
        int bits = data.length * 8 + 1;
        for (int from = 0; from < bits; from += 13) {
            int group = 0;
            for (int i = from; i < from + 13; i++) {
                int bit;
                if (i < bits - 1) {
                    bit = data[i >> 3] >> (7 - (i & 7)) & 1;
                } else {
                    bit = i == bits - 1 ? 1 : 0;
                }
                group = group << 1 | bit;
            }
            String text = String.valueOf(group);
            out.append("0000", 0, 4 - text.length()).append(text);
        }
        return out.toString();
    }
}
