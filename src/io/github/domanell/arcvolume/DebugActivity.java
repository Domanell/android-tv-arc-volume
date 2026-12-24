package io.github.domanell.arcvolume;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Diagnostics for troubleshooting, in three pages switched with Left/Right: the live event list,
 * the app and device state, and the HDMI-CEC messages from the system log, which works only on
 * TCL TVs and needs the READ_LOGS permission granted over ADB. The events and the state can be
 * shared as a QR code ({@link ShareLogActivity}). Events are recorded and the system is read only
 * while this screen is open (see {@link DebugLog}).
 */
public class DebugActivity extends Activity {
    private static final long REFRESH_MS = 300;
    private static final long CEC_REFRESH_MS = 1000;
    private static final int MAX_LINES = 40;

    private static final String[] PAGES = {"Events", "State", "CEC (TCL)"};
    private static final int PAGE_EVENTS = 0;
    private static final int PAGE_STATE = 1;

    /* Settings.Global keys that tell whether HDMI-CEC, system audio and eARC are on. */
    private static final String[] GLOBAL_KEYS = {
        "hdmi_control_enabled", "hdmi_control_volume_control_enabled",
        "hdmi_system_audio_control_enabled", "earc_enabled", "hdmi_earc_control_enabled",
        "volume_control_enabled",
    };

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refreshRunnable = this::refresh;

    private AudioManager audio;
    private Ui.Row pageRow;
    private TextView body;
    private int page;
    private String cecText = "";
    private long cecReadAt;
    private boolean cecReading;
    private boolean sharing;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        audio = getSystemService(AudioManager.class);
        if (savedInstanceState == null) {
            DebugLog.clear();
        }

        LinearLayout column = Ui.screen(this);
        column.setPadding(Ui.dp(this, 48), column.getPaddingTop(), Ui.dp(this, 48),
                column.getPaddingBottom());
        LinearLayout columns = new LinearLayout(this);
        column.addView(columns, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        columns.addView(left, new LinearLayout.LayoutParams(Ui.dp(this, 320),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rightParams =
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        rightParams.leftMargin = Ui.dp(this, 24);
        columns.addView(right, rightParams);

        Ui.add(left, Ui.title(this, "Debug log"), 0);
        Ui.add(left, Ui.bodyMuted(this, "Repeat the problem with the volume buttons, then select "
                + "Share log. Nothing is recorded or read while this screen is closed."), Ui.GAP);
        pageRow = Ui.stepperRow(this, "Page", this::changePage);
        Ui.add(left, pageRow.view, Ui.SECTION);
        Ui.Row shareRow = Ui.row(this, "Share log", v -> share());
        shareRow.setSummary("Events and State as a QR code");
        Ui.add(left, shareRow.view, Ui.GAP);
        Ui.Row clearRow = Ui.row(this, "Clear events", v -> {
            DebugLog.clear();
            refresh();
        });
        Ui.add(left, clearRow.view, Ui.GAP);

        body = Ui.add(right, Ui.monospace(this), 0);
        body.setLineSpacing(0, 1.0f);

        pageRow.view.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        sharing = false;
        DebugLog.setRecording(true);
        refresh();
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refreshRunnable);
        DebugLog.setRecording(false);
        super.onPause();
    }

    private void share() {
        if (sharing) {
            return;
        }
        sharing = true;
        LogShare log = LogShare.of(statePage(), DebugLog.events());
        startActivity(new Intent(this, ShareLogActivity.class)
                .putExtra(ShareLogActivity.EXTRA_DIGITS, log.digits)
                .putExtra(ShareLogActivity.EXTRA_EVENT_COUNT, log.eventCount)
                .putExtra(ShareLogActivity.EXTRA_DEVICE, deviceLines()));
    }

    private void changePage(int direction) {
        int next = Math.max(0, Math.min(PAGES.length - 1, page + direction));
        if (next == page) {
            return;
        }
        page = next;
        cecText = "";
        cecReadAt = 0;
        refresh();
    }

    private void refresh() {
        pageRow.setValue(Ui.stepperValue(PAGES[page], page > 0, page < PAGES.length - 1));
        String text;
        if (page == PAGE_EVENTS) {
            text = streamLine() + "\n\n" + DebugLog.text(MAX_LINES - 2);
        } else if (page == PAGE_STATE) {
            text = statePage();
        } else {
            text = cecPage();
        }
        body.setText(text);
        handler.removeCallbacks(refreshRunnable);
        handler.postDelayed(refreshRunnable, REFRESH_MS);
    }

    private String streamLine() {
        int step = AppSettings.step(this);
        String mode;
        if (AppSettings.reportedVolumeMode(this)) {
            mode = "mode reported volume";
        } else {
            String value = AppSettings.halfStep(this) ? "0.5"
                    : String.valueOf(step == VolumePredictor.UNKNOWN
                            ? VolumePredictor.DEFAULT_STEP : step);
            mode = "step " + value + (AppSettings.stepManual(this) ? " manual" : " automatic")
                    + (step == VolumePredictor.UNKNOWN && !AppSettings.halfStep(this)
                            ? " (not found yet)" : "");
        }
        ReceiverScale scale = AppSettings.receiverScale(this, audio);
        if (scale.on()) {
            mode += ", receiver scale " + scale.min() + ".." + scale.max();
        }
        return "index " + audio.getStreamVolume(AudioManager.STREAM_MUSIC) + " ("
                + audio.getStreamMinVolume(AudioManager.STREAM_MUSIC) + ".."
                + audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) + "), muted "
                + audio.isStreamMute(AudioManager.STREAM_MUSIC) + ", " + mode;
    }

    /** The first two lines of the State page; see the format in {@link LogShare}. */
    private String deviceLines() {
        return "App " + versionName() + '\n' + Build.MANUFACTURER + ' ' + Build.MODEL
                + ", Android " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT
                + "), build " + Build.ID;
    }

    private String statePage() {
        int service = VolumeService.state(this);
        StringBuilder out = new StringBuilder();
        out.append(deviceLines()).append("\n\n");

        out.append("Service ")
                .append(service == VolumeService.FOREGROUND ? "foreground"
                        : service == VolumeService.BACKGROUND ? "background" : "stopped")
                .append("; last start: ").append(VolumeService.startSummary()).append('\n');
        out.append("Overlay permission ").append(Settings.canDrawOverlays(this)).append('\n');
        out.append("Boot count ").append(AppSettings.bootCount(this))
                .append(", boot broadcast this boot ").append(AppSettings.bootBroadcastThisBoot(this))
                .append(", auto-start verified ").append(AppSettings.autoStartVerified(this))
                .append("\n\n");

        out.append(streamLine()).append('\n');
        out.append("Volume fixed ").append(audio.isVolumeFixed()).append('\n');
        out.append("Outputs\n");
        for (AudioDeviceInfo device : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            out.append("  ").append(deviceType(device.getType()));
            if (device.getProductName().length() > 0) {
                out.append(" \"").append(device.getProductName()).append('"');
            }
            out.append('\n');
        }
        out.append('\n');
        for (String key : GLOBAL_KEYS) {
            out.append(key).append('=')
                    .append(Settings.Global.getString(getContentResolver(), key)).append('\n');
        }
        return out.toString();
    }

    /**
     * The CEC page: the CEC messages from the system log (see {@link CecLog}), read on a worker
     * thread about once a second, or the ADB command that grants the permission it needs.
     */
    private String cecPage() {
        if (!CecLog.granted(this)) {
            return "This page shows the HDMI-CEC messages from the system log. It works only on "
                    + "TCL TVs.\n\nReading the log needs a permission that only ADB can grant:"
                    + "\n\n  " + CecLog.GRANT_COMMAND + "\n\nThen reopen this screen.";
        }
        long now = System.currentTimeMillis();
        if (!cecReading && now - cecReadAt >= CEC_REFRESH_MS) {
            cecReading = true;
            cecReadAt = now;
            new Thread(() -> {
                String summary = CecLog.summarize(CecLog.read(), MAX_LINES - 4);
                handler.post(() -> {
                    cecText = summary;
                    cecReading = false;
                });
            }).start();
        }
        return cecText.isEmpty() ? "Reading..." : cecText;
    }

    private static String deviceType(int type) {
        switch (type) {
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER: return "BUILTIN_SPEAKER";
            case AudioDeviceInfo.TYPE_HDMI: return "HDMI";
            case AudioDeviceInfo.TYPE_HDMI_ARC: return "HDMI_ARC";
            case AudioDeviceInfo.TYPE_HDMI_EARC: return "HDMI_EARC";
            case AudioDeviceInfo.TYPE_LINE_ANALOG: return "LINE_ANALOG";
            case AudioDeviceInfo.TYPE_LINE_DIGITAL: return "LINE_DIGITAL";
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: return "BLUETOOTH_A2DP";
            case AudioDeviceInfo.TYPE_USB_DEVICE: return "USB_DEVICE";
            case AudioDeviceInfo.TYPE_USB_HEADSET: return "USB_HEADSET";
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES: return "WIRED_HEADPHONES";
            case AudioDeviceInfo.TYPE_WIRED_HEADSET: return "WIRED_HEADSET";
            case AudioDeviceInfo.TYPE_IP: return "IP";
            default: return "type " + type;
        }
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }
}
