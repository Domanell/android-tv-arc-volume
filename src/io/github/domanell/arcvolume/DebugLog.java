package io.github.domanell.arcvolume;

import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Iterator;
import java.util.Locale;
import java.util.TreeSet;

/**
 * In-memory list of the most recent volume events, read by {@link DebugActivity}. The service
 * and the screens run in one process. Lines are kept only while the debug screen is open.
 * Main thread only.
 */
final class DebugLog {
    private static final int CAPACITY = 300;

    private static final ArrayDeque<String> lines = new ArrayDeque<>();
    private static long lastAt = -1;
    private static int count;
    private static boolean recording;

    private DebugLog() {
    }

    static boolean recording() {
        return recording;
    }

    /** Recording runs while the debug screen is open; stopping it clears the list. */
    static void setRecording(boolean on) {
        recording = on;
        if (!on) {
            clear();
        }
    }

    /** Adds a line prefixed with its number and the time since the previous line. */
    static void add(String text) {
        long now = SystemClock.uptimeMillis();
        String gap = lastAt < 0 ? "start" : "+" + Math.min(now - lastAt, 999999) + "ms";
        lastAt = now;
        count++;
        if (lines.size() == CAPACITY) {
            lines.removeFirst();
        }
        lines.addLast(String.format(Locale.US, "#%-3d %-8s %s", count, gap, text));
    }

    static void clear() {
        lines.clear();
        lastAt = -1;
        count = 0;
    }

    /** The newest {@code max} lines, newest first. */
    static String text(int max) {
        StringBuilder out = new StringBuilder();
        Iterator<String> newestFirst = lines.descendingIterator();
        for (int i = 0; i < max && newestFirst.hasNext(); i++) {
            out.append(newestFirst.next()).append('\n');
        }
        return out.toString();
    }

    /**
     * The extras of a broadcast as {@code name=value}, sorted by name, with the "EXTRA_" prefix
     * and the stream words dropped to keep the line short. Keys in {@code skip} are left out.
     */
    static String extras(Intent intent, String... skip) {
        Bundle extras = intent.getExtras();
        if (extras == null) {
            return "";
        }
        TreeSet<String> keys = new TreeSet<>(extras.keySet());
        StringBuilder out = new StringBuilder();
        outer:
        for (String key : keys) {
            for (String name : skip) {
                if (key.equals(name)) {
                    continue outer;
                }
            }
            String shortKey = key.substring(key.lastIndexOf('.') + 1)
                    .replace("EXTRA_", "").replace("VOLUME_STREAM_", "").replace("STREAM_VOLUME_", "")
                    .replace("VOLUME_FLAGS", "FLAGS");
            Object value = extras.get(key);
            out.append(' ').append(shortKey).append('=')
                    .append(value instanceof int[] ? Arrays.toString((int[]) value) : value);
        }
        return out.toString();
    }
}
