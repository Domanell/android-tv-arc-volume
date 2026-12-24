package io.github.domanell.arcvolume;

import android.content.Context;
import android.content.IntentSender;
import android.content.pm.PackageInstaller;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;

/**
 * Reads the latest release from GitHub and hands its APK to the system installer. This is the
 * only code that uses the network. Every method blocks, so call it from a worker thread.
 *
 * <p>The APK is not checked here: the system refuses an update that has another package name,
 * an older version or a different signing key.
 */
final class Updater {
    /** GitHub leaves drafts and pre-releases out of "latest". */
    private static final String LATEST =
            "https://api.github.com/repos/Domanell/android-tv-arc-volume/releases/latest";
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 20_000;

    /** A published release with an APK. */
    static final class Release {
        /** Version name without the leading "v" of the tag. */
        final String version;
        final int versionCode;
        private final String apkUrl;
        private final long apkSize;

        private Release(String version, String apkUrl, long apkSize) {
            this.version = version;
            this.versionCode = VersionCode.of(version);
            this.apkUrl = apkUrl;
            this.apkSize = apkSize;
        }
    }

    private Updater() {
    }

    /** @throws IOException if GitHub cannot be reached or its answer has no usable release */
    static Release latest() throws IOException {
        ByteArrayOutputStream answer = new ByteArrayOutputStream();
        download(LATEST, answer);
        try {
            JSONObject release = new JSONObject(
                    new String(answer.toByteArray(), StandardCharsets.UTF_8));
            String version = release.getString("tag_name").replaceFirst("^v", "");
            JSONArray assets = release.getJSONArray("assets");
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.getJSONObject(i);
                if (asset.getString("name").endsWith(".apk")) {
                    return new Release(version, asset.getString("browser_download_url"),
                            asset.getLong("size"));
                }
            }
        } catch (JSONException | IllegalArgumentException e) {
            throw new IOException("Unexpected answer from GitHub", e);
        }
        throw new IOException("The latest release has no APK");
    }

    /**
     * Downloads the APK into an installer session and commits it. The installer then reports to
     * {@code status}, first of all that the user has to confirm the update.
     *
     * @param cancelled checked after the download; when true, nothing is installed
     */
    static void install(Context context, Release release, IntentSender status,
            BooleanSupplier cancelled) throws IOException {
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        // An update that was never confirmed leaves its session and the APK in it behind.
        for (PackageInstaller.SessionInfo old : installer.getMySessions()) {
            abandon(installer, old.getSessionId());
        }

        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(context.getPackageName());
        params.setSize(release.apkSize);
        int id = installer.createSession(params);
        boolean committed = false;
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (OutputStream apk = session.openWrite("base.apk", 0, release.apkSize)) {
                long size = download(release.apkUrl, apk);
                if (size != release.apkSize) {
                    throw new IOException("Got " + size + " of " + release.apkSize + " bytes");
                }
                session.fsync(apk);
            }
            if (!cancelled.getAsBoolean()) {
                session.commit(status);
                committed = true;
            }
        } finally {
            if (!committed) {
                abandon(installer, id);
            }
        }
    }

    private static void abandon(PackageInstaller installer, int sessionId) {
        try {
            installer.abandonSession(sessionId);
        } catch (SecurityException e) {
            // The system has already closed this session.
        }
    }

    /** Copies the file at {@code address} to {@code out} and returns its size. */
    private static long download(String address, OutputStream out) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        try {
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            // The default user agent names the TV model and its firmware build.
            connection.setRequestProperty("User-Agent", "ARC-Volume");
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + code);
            }
            long total = 0;
            byte[] buffer = new byte[16 * 1024];
            try (InputStream in = connection.getInputStream()) {
                for (int count; (count = in.read(buffer)) != -1; total += count) {
                    out.write(buffer, 0, count);
                }
            }
            return total;
        } finally {
            connection.disconnect();
        }
    }
}
