package io.github.domanell.arcvolume;

/** Checks {@link ReceiverScale} against recorded values and round trips. */
public final class ReceiverScaleTest {
    private static void expect(String what, int expected, int actual) {
        if (expected != actual) {
            throw new AssertionError(what + ": expected " + expected + ", got " + actual);
        }
    }

    public static void main(String[] args) {
        /* Sony STR-DH790, receiver display and TV index as read by its owner. */
        ReceiverScale sony = new ReceiverScale(0, 100, 74);
        int[][] seen = {{50, 67}, {38, 51}, {20, 26}, {74, 100}, {0, 0}};
        for (int[] pair : seen) {
            expect("index " + pair[1], pair[0], sony.level(pair[1]));
        }

        for (int max = 10; max <= 100; max++) {
            ReceiverScale scale = new ReceiverScale(0, 100, max);
            for (int level = 0; level <= max; level++) {
                expect("round trip, max " + max, level, scale.level(level * 100 / max));
            }
        }

        ReceiverScale off = new ReceiverScale(0, 100, ReceiverScale.OFF);
        for (int index = 0; index <= 100; index++) {
            expect("off", index, off.level(index));
        }
        expect("off, max", 100, off.max());
        System.out.println("ReceiverScaleTest passed");
    }
}
