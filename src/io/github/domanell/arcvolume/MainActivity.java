package io.github.domanell.arcvolume;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Main screen: service and permission status, and the list of settings screens. Showing it
 * starts the service if it is not running. Back closes the screen; the service keeps running.
 */
public class MainActivity extends Activity {
    /* The system shows the service as foreground shortly after the start request. */
    private static final long STATUS_DELAY_MS = 700;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refreshRunnable = () -> {
        starting = false;
        refresh();
    };

    private TextView statusChip;
    private TextView statusDetail;
    private Ui.Row allowRow;
    private Ui.Row positionRow;
    private Ui.Row barRow;
    private Ui.Row trackingRow;
    private Ui.Row permissionsRow;
    /** The overlay permission was offered once since this screen was created. */
    private boolean overlayAsked;
    /**
     * True from when this screen starts the service until the delayed refresh. The service
     * reports itself as background until its foreground start completes, so while this is true
     * that state shows as Starting, without the explanation that would shift the list.
     */
    private boolean starting;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        RestartJobService.schedule(this);

        LinearLayout column = Ui.screen(this);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(Ui.title(this, "ARC Volume"));
        header.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 1));
        statusChip = Ui.statusChip(this);
        header.addView(statusChip);
        Ui.add(column, header, 0);

        statusDetail = Ui.add(column, Ui.body(this, ""), Ui.SECTION);

        allowRow = Ui.row(this, "Allow display over other apps",
                v -> SystemScreens.openOverlaySettings(this));
        allowRow.setSummary("In the list of apps, find ARC Volume and turn it on, then press Back");
        Ui.add(column, allowRow.view, Ui.SECTION);

        positionRow = Ui.row(this, "Position and size",
                v -> startActivity(new Intent(this, PositionActivity.class)));
        Ui.add(column, positionRow.view, Ui.SECTION);
        trackingRow = Ui.row(this, "Volume tracking",
                v -> startActivity(new Intent(this, VolumeTrackingActivity.class)));
        Ui.add(column, trackingRow.view, Ui.GAP);
        barRow = Ui.row(this, "Volume bar",
                v -> startActivity(new Intent(this, BarActivity.class)));
        Ui.add(column, barRow.view, Ui.GAP);
        permissionsRow = Ui.row(this, "Permissions and auto-start",
                v -> startActivity(new Intent(this, PermissionsActivity.class)));
        Ui.add(column, permissionsRow.view, Ui.GAP);
        Ui.Row debugRow = Ui.row(this, "Debug log",
                v -> startActivity(new Intent(this, DebugActivity.class)));
        debugRow.setSummary("Volume events seen by the app, for troubleshooting");
        Ui.add(column, debugRow.view, Ui.GAP);
        Ui.Row aboutRow = Ui.row(this, "About",
                v -> startActivity(new Intent(this, AboutActivity.class)));
        aboutRow.setSummary("Version " + versionName());
        Ui.add(column, aboutRow.view, Ui.GAP);

        (Settings.canDrawOverlays(this) ? positionRow : allowRow).view.requestFocus();
    }

    /**
     * Runs on start and on return from another screen: starts the service if the system has
     * stopped it, offers the overlay permission the first time it is missing, then updates text
     * in place so focus stays put.
     */
    @Override
    protected void onResume() {
        super.onResume();
        if (VolumeService.state(this) == VolumeService.STOPPED) {
            VolumeService.start(this, "launcher");
            starting = true;
        }
        if (!overlayAsked && !Settings.canDrawOverlays(this)) {
            overlayAsked = true;
            offerOverlayPermission();
        }
        refresh();
        refreshSoon();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(refreshRunnable);
        super.onDestroy();
    }

    private void refresh() {
        boolean overlay = Settings.canDrawOverlays(this);
        int state = VolumeService.state(this);
        /*
         * The chip in the header carries the status. An explanation shows only when something
         * needs attention, which keeps all rows on one screen when everything is in order.
         */
        String detail = null;
        if (overlay && starting && state != VolumeService.FOREGROUND) {
            Ui.setStatusChip(statusChip, "Starting", Ui.STATUS_WARN);
        } else if (!overlay) {
            Ui.setStatusChip(statusChip, "Not allowed", Ui.STATUS_ERROR);
            detail = "Display over other apps is not allowed. ARC Volume needs this permission "
                    + "to show the volume.";
        } else if (state == VolumeService.STOPPED) {
            Ui.setStatusChip(statusChip, "Starting", Ui.STATUS_WARN);
            detail = "If this stays, close ARC Volume and open it again.";
        } else if (state == VolumeService.BACKGROUND) {
            Ui.setStatusChip(statusChip, "Background", Ui.STATUS_WARN);
            detail = "The TV runs it as a background service and may stop it when memory is "
                    + "low. If the volume number disappears, open ARC Volume.";
        } else {
            Ui.setStatusChip(statusChip, "Running", Ui.STATUS_OK);
        }
        Ui.show(statusDetail, detail != null);
        if (detail != null) {
            statusDetail.setText(detail);
        }
        if (showRow(allowRow, !overlay)) {
            positionRow.view.requestFocus();
        }

        positionRow.setSummary((AppSettings.defaultPosition(this)
                ? "Default position" : "Custom position") + ", " + AppSettings.scale(this) + "%");
        barRow.setSummary(!AppSettings.bar(this) ? "Off"
                : AppSettings.barMax(this) == AppSettings.BAR_MAX_AUTO
                        ? "On, automatic maximum" : "On, full at " + AppSettings.barMax(this));
        int step = AppSettings.step(this);
        String stepSummary;
        if (AppSettings.reportedVolumeMode(this)) {
            stepSummary = "Reported volume";
        } else {
            String value = AppSettings.halfStep(this) ? "0.5"
                    : step == VolumePredictor.UNKNOWN ? VolumePredictor.DEFAULT_STEP + " (default)"
                    : String.valueOf(step);
            stepSummary = (AppSettings.stepManual(this) ? "Manual" : "Automatic") + ", " + value;
        }
        trackingRow.setSummary(stepSummary);
        permissionsRow.setSummary(!overlay ? "Display over other apps is not allowed"
                : AppSettings.autoStartVerified(this)
                        ? "Auto-start verified after TV boot" : "Auto-start not verified yet");
    }

    /** Shows or hides a row; returns true if it was hidden while it had focus. */
    private static boolean showRow(Ui.Row row, boolean visible) {
        boolean hadFocus = !visible && row.view.hasFocus();
        Ui.show(row.view, visible);
        return hadFocus;
    }

    private void refreshSoon() {
        handler.removeCallbacks(refreshRunnable);
        handler.postDelayed(refreshRunnable, STATUS_DELAY_MS);
    }

    private void offerOverlayPermission() {
        new AlertDialog.Builder(this)
                .setTitle("Allow display over other apps")
                .setMessage("ARC Volume needs this permission to show the volume level on top of "
                        + "what you watch.\n\nThe next screen lists apps that may display over "
                        + "other apps. Find ARC Volume in the list, press OK to turn it on, then press "
                        + "Back to return here.")
                .setPositiveButton("Allow", (dialog, which) -> SystemScreens.openOverlaySettings(this))
                .setNegativeButton("Not now", null)
                .show();
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }
}
