package io.github.domanell.arcvolume;

/** Exercises the last received level, including events that must not replace it. */
public final class ReportedVolumeTest {
    private static void expect(int expected, int actual) {
        if (expected != actual) {
            throw new AssertionError("expected " + expected + ", got " + actual);
        }
    }

    public static void main(String[] args) {
        ReportedVolume volume = new ReportedVolume();
        expect(ReportedVolume.UNKNOWN, volume.onEvent(4097, 53));
        expect(54, volume.onEvent(256, 54));
        expect(54, volume.onEvent(4097, 55));
        expect(54, volume.onEvent(4097, 54));
        expect(56, volume.onEvent(256, 56));
        expect(56, volume.onEvent(-1, 57));
        expect(56, volume.onEvent(256, -1));
        expect(55, volume.onEvent(256, 55));
        System.out.println("ReportedVolumeTest passed");
    }
}
