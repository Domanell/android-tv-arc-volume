package io.github.domanell.arcvolume;

import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.TreeSet;

/**
 * In-memory list of the most recent volume events, read by {@link DebugActivity}. The service
 * and the screens run in one process. The debug screen turns recording on and clears the list.
 * Main thread only.
 */
final class DebugLog {
    private static final int CAPACITY = 300;

    private static final ArrayDeque<LogEvent> events = new ArrayDeque<>();
    private static long lastAt = -1;
    private static int count;
    private static boolean recording;

    private DebugLog() {
    }

    static boolean recording() {
        return recording;
    }

    static void setRecording(boolean on) {
        recording = on;
    }

    /** Adds an event with its number and the time since the previous one. */
    static void add(String text) {
        long now = SystemClock.uptimeMillis();
        int gap = lastAt < 0 ? LogEvent.NO_GAP : (int) Math.min(now - lastAt, 999999);
        lastAt = now;
        count++;
        if (events.size() == CAPACITY) {
            events.removeFirst();
        }
        events.addLast(new LogEvent(count, gap, text));
    }

    static void clear() {
        events.clear();
        lastAt = -1;
        count = 0;
    }

    /** All kept events, oldest first. */
    static List<LogEvent> events() {
        return new ArrayList<>(events);
    }

    /** The newest {@code max} events as lines, newest first. */
    static String text(int max) {
        StringBuilder out = new StringBuilder();
        Iterator<LogEvent> newestFirst = events.descendingIterator();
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
