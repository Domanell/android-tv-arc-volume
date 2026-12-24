package io.github.domanell.arcvolume;

/** Checks that version names map to the version codes of build.sh and keep the release order. */
public final class VersionCodeTest {
    public static void main(String[] args) {
        same(10203, "1.2.3");
        same(10203, "v1.2.3");
        same(10191, "v1.2.0-beta.1");
        same(199999, "19.99.99");

        String[] order = {"1.5.0", "1.6.0", "1.6.1", "1.7.0-beta.1", "1.7.0-beta.2", "1.7.0",
                "1.10.0", "2.0.0-beta.1", "2.0.0"};
        for (int i = 1; i < order.length; i++) {
            if (VersionCode.of(order[i - 1]) >= VersionCode.of(order[i])) {
                throw new AssertionError(order[i - 1] + " is not below " + order[i]);
            }
        }

        for (String bad : new String[] {"", "v", "1.2", "1.2.3.4", "1.2.300", "1.2.0-rc.1",
                "1.2.0-beta.0", "1.2.0-beta.10", "release-1.2.3"}) {
            try {
                VersionCode.of(bad);
            } catch (IllegalArgumentException expected) {
                continue;
            }
            throw new AssertionError("Accepted: " + bad);
        }
        System.out.println("VersionCodeTest passed");
    }

    private static void same(int expected, String version) {
        int actual = VersionCode.of(version);
        if (actual != expected) {
            throw new AssertionError(version + ": " + actual + ", expected " + expected);
        }
    }
}
