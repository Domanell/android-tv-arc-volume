package io.github.domanell.arcvolume;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns a version name or release tag into the version code that build.sh gives that version. */
final class VersionCode {
    private static final Pattern VERSION =
            Pattern.compile("v?(\\d{1,2})\\.(\\d{1,2})\\.(\\d{1,2})(?:-beta\\.([1-9]))?");

    private VersionCode() {
    }

    /**
     * {@code v1.2.3} gives 10203; {@code 1.2.0-beta.1} gives 10191, just below 1.2.0.
     *
     * @throws IllegalArgumentException if the text is not a version of this app
     */
    static int of(String version) {
        Matcher match = VERSION.matcher(version);
        if (!match.matches()) {
            throw new IllegalArgumentException("Not a version: " + version);
        }
        int code = Integer.parseInt(match.group(1)) * 10000
                + Integer.parseInt(match.group(2)) * 100
                + Integer.parseInt(match.group(3));
        return match.group(4) == null ? code : code - 10 + Integer.parseInt(match.group(4));
    }
}
