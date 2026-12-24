package io.github.domanell.arcvolume;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

/**
 * The "Check for updates" button. It shows the progress in its label, offers a newer release in
 * a dialog and then opens the system's confirmation. Nothing is checked without a press. The
 * owning screen forwards {@link #onResume}, {@link #onPause} and {@link #onDestroy}.
 */
final class UpdateButton {
    private static final String TAG = "ArcVolume";
    private static final String EXTRA_ATTEMPT = "attempt";
    private static final String LABEL = "Check for updates";

    /** The button that was on the screen last, or null; it gets the installer's reports. */
    private static UpdateButton current;

    final TextView view;

    private final Activity activity;
    private final Handler handler = new Handler(Looper.getMainLooper());

    /** A check or a download is running; presses are ignored. */
    private boolean busy;
    /** The update that goes on once the user returns from allowing app installs, or null. */
    private Updater.Release waitingForPermission;
    /** The system's confirmation that opens once the user returns to this screen, or null. */
    private Intent waitingConfirmation;
    private boolean resumed;
    /** Tells the reports about the current install from those about an abandoned one. */
    private int attempt;
    private volatile boolean closed;

    UpdateButton(Activity activity) {
        this.activity = activity;
        view = Ui.button(activity, LABEL, v -> check());
    }

    void onResume() {
        current = this;
        resumed = true;
        Intent confirmation = waitingConfirmation;
        waitingConfirmation = null;
        if (confirmation != null) {
            confirm(confirmation);
        }
        Updater.Release release = waitingForPermission;
        waitingForPermission = null;
        if (release != null && canInstall()) {
            download(release);
        }
    }

    void onPause() {
        resumed = false;
    }

    void onDestroy() {
        closed = true;
        if (current == this) {
            current = null;
        }
    }

    private void check() {
        if (busy) {
            return;
        }
        start("Checking…");
        new Thread(() -> {
            try {
                Updater.Release latest = Updater.latest();
                finish(() -> onChecked(latest));
            } catch (IOException e) {
                Log.w(TAG, "Update check failed", e);
                finish(() -> toast("Could not check for updates. " + (isOffline(e)
                        ? "Check the TV's internet connection." : "Try again later.")));
            }
        }, "update-check").start();
    }

    private void onChecked(Updater.Release latest) {
        PackageInfo installed;
        try {
            installed = activity.getPackageManager()
                    .getPackageInfo(activity.getPackageName(), 0);
        } catch (PackageManager.NameNotFoundException e) {
            Log.w(TAG, "Own package not found", e);
            return;
        }
        if (latest.versionCode > installed.getLongVersionCode()) {
            offer(latest, installed.versionName);
        } else {
            toast("You have the latest version, " + installed.versionName);
        }
    }

    private void offer(Updater.Release release, String installedVersion) {
        String message = "Version " + installedVersion + " is installed. Your settings are kept. "
                + "ARC Volume closes when the update is installed; open it again from the list of "
                + "apps.";
        if (!canInstall()) {
            message += "\n\nThe TV has to allow ARC Volume to install its updates. On the next "
                    + "screen find ARC Volume, press OK to turn it on, then press Back.";
        }
        new AlertDialog.Builder(activity)
                .setTitle("Update to " + release.version)
                .setMessage(message)
                .setPositiveButton("Update", (dialog, which) -> {
                    if (canInstall()) {
                        download(release);
                    } else if (SystemScreens.openInstallSettings(activity)) {
                        waitingForPermission = release;
                    } else {
                        explain("This TV has no direct link to the setting. In the TV settings, "
                                + "allow ARC Volume to install unknown apps, then check for "
                                + "updates again.");
                    }
                })
                .setNegativeButton("Later", null)
                .show();
    }

    private boolean canInstall() {
        return activity.getPackageManager().canRequestPackageInstalls();
    }

    private void download(Updater.Release release) {
        start("Downloading…");
        attempt = (int) SystemClock.elapsedRealtime();
        IntentSender status = statusSender(attempt);
        new Thread(() -> {
            try {
                Updater.install(activity, release, status, () -> closed);
                finish(() -> { });
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "Update download failed", e);
                finish(() -> toast("Could not download the update. " + (isOffline(e)
                        ? "Check the TV's internet connection."
                        : "Check that the TV has free space, or try again later.")));
            }
        }, "update-download").start();
    }

    private static boolean isOffline(Exception e) {
        return e instanceof UnknownHostException || e instanceof SocketException
                || e instanceof SocketTimeoutException;
    }

    /** The installer adds the status to this intent, so it has to be mutable. */
    private IntentSender statusSender(int attempt) {
        Intent intent = new Intent(activity, StatusReceiver.class)
                .putExtra(EXTRA_ATTEMPT, attempt);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        return PendingIntent.getBroadcast(activity, attempt, intent, flags).getIntentSender();
    }

    private void onInstallStatus(Intent report) {
        if (report.getIntExtra(EXTRA_ATTEMPT, 0) != attempt) {
            return;
        }
        int status = report.getIntExtra(PackageInstaller.EXTRA_STATUS,
                PackageInstaller.STATUS_FAILURE);
        String message = report.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        Log.i(TAG, "Update install status " + status + " " + message);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirmation = report.getParcelableExtra(Intent.EXTRA_INTENT);
            if (resumed) {
                confirm(confirmation);
            } else {
                waitingConfirmation = confirmation;
            }
        } else if (status != PackageInstaller.STATUS_SUCCESS && !isCancelled(status, message)) {
            explain("The TV did not install the update"
                    + (message == null ? "." : ": " + message));
        }
    }

    /** An update that the package verifier blocked has the same status as one the user cancelled. */
    private static boolean isCancelled(int status, String message) {
        return status == PackageInstaller.STATUS_FAILURE_ABORTED
                && (message == null || !message.contains("VERIFICATION"));
    }

    private void confirm(Intent confirmation) {
        try {
            activity.startActivity(confirmation);
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w(TAG, "No install confirmation", e);
            explain("This TV cannot confirm the update. Install the new APK over the old one "
                    + "instead.");
        }
    }

    private void start(String label) {
        busy = true;
        view.setText(label);
    }

    /** Runs {@code result} on the main thread when a worker is done, unless the screen is gone. */
    private void finish(Runnable result) {
        handler.post(() -> {
            if (!closed) {
                busy = false;
                view.setText(LABEL);
                result.run();
            }
        });
    }

    private void toast(String text) {
        Toast.makeText(activity, text, Toast.LENGTH_LONG).show();
    }

    private void explain(String text) {
        new AlertDialog.Builder(activity).setMessage(text).setPositiveButton("OK", null).show();
    }

    /**
     * Receives the installer's reports. The manifest declares it as not exported, because a
     * report carries an intent that this app starts, so no other app may send one.
     */
    public static final class StatusReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (current != null) {
                current.onInstallStatus(intent);
            }
        }
    }
}
