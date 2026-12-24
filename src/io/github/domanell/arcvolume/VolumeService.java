package io.github.domanell.arcvolume;

import android.app.ActivityManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/**
 * Shows the STREAM_MUSIC index (the soundbar's own volume level reported over CEC)
 * in a short-lived overlay badge whenever it changes, with a level bar if that is enabled.
 */
public class VolumeService extends Service {
    private static final String TAG = "ArcVolume";
    private static final String CHANNEL_ID = "arc_volume";
    private static final int NOTIFICATION_ID = 1;

    /*
     * The soundbar report lands about 200-300 ms after the local index change of a key press.
     * After SETTLE_MS without changes the actual index is shown and confirmed, which corrects
     * any wrong prediction (see VolumePredictor).
     */
    private static final long SETTLE_MS = 400;
    /*
     * After a held key the TV's index is ahead of a soundbar until its report, which can take
     * longer than SETTLE_MS. Without a report in this extra time the index is taken as it is.
     */
    private static final long LATE_REPORT_MS = 1000;

    /*
     * The badge hides the saved delay after the last key press (by default the 3000 ms of the
     * TCL panel); soundbar reports do not extend it. Without a recent key press (mute, soundbar
     * remote) the event itself already lags the key by about REPORT_LATENCY_MS.
     */
    private static final long REPORT_LATENCY_MS = 300;
    private static final long FADE_IN_MS = 100;
    private static final long FADE_OUT_MS = 150;

    /** Start intent extra naming who started the service, for the log. */
    static final String EXTRA_REASON = "io.github.domanell.arcvolume.REASON";

    static final int STOPPED = 0;
    /** Running, but the system did not accept the foreground start, so it may stop the service. */
    static final int BACKGROUND = 1;
    static final int FOREGROUND = 2;

    private static final String ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION";
    private static final String ACTION_MUTE_CHANGED = "android.media.STREAM_MUTE_CHANGED_ACTION";
    private static final String EXTRA_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE";
    private static final String EXTRA_PREV_VALUE = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE";
    private static final String EXTRA_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE";
    private static final String EXTRA_TYPE_ALIAS = "android.media.EXTRA_VOLUME_STREAM_TYPE_ALIAS";
    private static final String EXTRA_FLAGS = "android.media.EXTRA_VOLUME_FLAGS";

    /*
     * Pauses set by the app screens, which run in this process on the main thread: the appearance
     * screen shows its own sample badge, and the step measurement must not race the learner.
     */
    private static boolean overlayPaused;
    private static boolean learningPaused;
    /** The running instance, so a pause can take the badge down at once. */
    private static VolumeService running;
    /** Who started the service last and when (elapsed realtime), for the debug screen. */
    private static String lastStartReason = "-";
    private static long lastStartAt;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable settleRunnable = this::settle;
    private final Runnable hideRunnable = this::hideOverlay;
    private final VolumeReceiver volumeReceiver = new VolumeReceiver(this);
    /* SharedPreferences keeps listeners weakly, so the field holds it. */
    private final SharedPreferences.OnSharedPreferenceChangeListener settingsListener =
            (prefs, key) -> onSettingChanged(key);

    private AudioManager audio;
    private WindowManager windows;
    private VolumeBadgeView badge;
    private VolumeBarView bar;
    private WindowManager.LayoutParams badgeParams;
    private WindowManager.LayoutParams barParams;
    /** The number window is on screen; the overlay counts as shown while it is. */
    private boolean overlayAdded;
    private boolean barAdded;
    /** Converts the index to the number shown. */
    private ReceiverScale scale;
    private VolumePredictor predictor;
    /** Passes the index changes on to the predictor and keeps the number steady on a held key. */
    private HeldKeyTracker heldTracker;
    /** The settle was put off once to wait for a late report. */
    private boolean settleDeferred;
    /** Set while the half-step mode is on; it then replaces the predictor. */
    private HalfStepTracker halfTracker;
    private final ReportedVolume reported = new ReportedVolume();
    private long lastKeyPressAt = Long.MIN_VALUE / 2;
    private long hideAt;
    /** The current burst saw a learning pause, so it must not count as evidence. */
    private boolean burstPaused;
    /** What the badge shows, in half-units, so a settings change can redraw the bar. */
    private int shownHalves;
    private boolean shownMuted;

    /*
     * Static nested class instead of an anonymous one: d8 8.2.2 (build-tools 34.0.0) crashes on
     * the MethodParameters attribute that javac 21 emits for an inner class's implicit outer parameter.
     */
    private static final class VolumeReceiver extends BroadcastReceiver {
        private final VolumeService service;

        VolumeReceiver(VolumeService service) {
            this.service = service;
        }

        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent.getIntExtra(EXTRA_STREAM_TYPE, -1) != AudioManager.STREAM_MUSIC) {
                return;
            }
            service.onVolumeEvent(intent);
        }
    }

    /** Hides the badge at once and keeps it hidden until unpaused. Main thread only. */
    static void setOverlayPaused(boolean paused) {
        overlayPaused = paused;
        if (paused && running != null) {
            running.handler.removeCallbacks(running.hideRunnable);
            running.removeOverlay();
        }
    }

    /**
     * Stops step learning while the user measures the step. A burst that is still open when the
     * pause starts or ends is excluded too. Main thread only.
     */
    static void setLearningPaused(boolean paused) {
        learningPaused = paused;
        if (running != null) {
            running.burstPaused = true;
        }
    }

    /** Starts the service; returns false if the system refuses a start from the background. */
    static boolean start(Context context, String reason) {
        return start(context, new Intent(context, VolumeService.class).putExtra(EXTRA_REASON, reason));
    }

    private static boolean start(Context context, Intent intent) {
        try {
            context.startForegroundService(intent);
            return true;
        } catch (IllegalStateException e) {
            Log.w(TAG, "cannot start service (" + intent.getStringExtra(EXTRA_REASON) + ")", e);
            return false;
        }
    }

    /** One line: the reason of the last start and the time since it. */
    static String startSummary() {
        return lastStartAt == 0 ? "no start in this process" : lastStartReason + ", "
                + (SystemClock.elapsedRealtime() - lastStartAt) / 1000 + " s ago";
    }

    /** {@link #STOPPED}, {@link #BACKGROUND} or {@link #FOREGROUND}, as the system sees it. */
    @SuppressWarnings("deprecation")
    static int state(Context context) {
        ActivityManager activities = context.getSystemService(ActivityManager.class);
        // getRunningServices still returns the caller's own services.
        for (ActivityManager.RunningServiceInfo info : activities.getRunningServices(Integer.MAX_VALUE)) {
            if (info.service.getPackageName().equals(context.getPackageName())
                    && info.service.getClassName().equals(VolumeService.class.getName())) {
                return info.foreground ? FOREGROUND : BACKGROUND;
            }
        }
        return STOPPED;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = this;
        audio = getSystemService(AudioManager.class);
        windows = getSystemService(WindowManager.class);
        resetTracking();
        applyHalfMode();
        createOverlayView();
        AppSettings.prefs(this).registerOnSharedPreferenceChangeListener(settingsListener);
        RestartJobService.schedule(this);

        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_VOLUME_CHANGED);
        filter.addAction(ACTION_MUTE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(volumeReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(volumeReceiver, filter);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String reason = intent == null ? "restarted" : intent.getStringExtra(EXTRA_REASON);
        lastStartReason = String.valueOf(reason);
        lastStartAt = SystemClock.elapsedRealtime();
        try {
            startForeground(NOTIFICATION_ID, buildNotification(),
                    Build.VERSION.SDK_INT >= 34 ? ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                            : ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE);
        } catch (RuntimeException e) {
            Log.w(TAG, "foreground start refused (" + reason + "): " + e.getMessage());
        }
        boolean foreground = state(this) == FOREGROUND;
        if (Intent.ACTION_BOOT_COMPLETED.equals(reason)) {
            AppSettings.prefs(this).edit()
                    .putInt(AppSettings.KEY_BOOT_VERIFIED, AppSettings.bootCount(this))
                    .apply();
        }
        Log.i(TAG, "service started, volume=" + audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                + " step=" + predictor.step() + " learning=" + predictor.learning()
                + " receiverMax=" + (scale.on() ? scale.max() : "off")
                + " foreground=" + foreground + " reason=" + reason
                + " autoStartScreen=" + SystemScreens.autoStartScreen(this));
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = null;
        unregisterReceiver(volumeReceiver);
        AppSettings.prefs(this).unregisterOnSharedPreferenceChangeListener(settingsListener);
        handler.removeCallbacksAndMessages(null);
        removeOverlay();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void onVolumeEvent(Intent intent) {
        String action = intent.getAction();
        int volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        boolean muted = audio.isStreamMute(AudioManager.STREAM_MUSIC);
        long now = SystemClock.uptimeMillis();
        int levelHalves = 2 * scale.level(volume);
        boolean keyPress = false;
        if (ACTION_VOLUME_CHANGED.equals(action)) {
            int eventFlags = flagsOf(intent);
            int eventValue = intent.getIntExtra(EXTRA_VALUE, ReportedVolume.UNKNOWN);
            reported.onEvent(eventFlags, eventValue);
            if (AppSettings.reportedVolumeMode(this)) {
                levelHalves = reportedHalves();
                keyPress = VolumeFlags.fromKey(eventFlags);
            } else if (halfTracker != null) {
                levelHalves = halfTracker.onIndex(intent.getIntExtra(EXTRA_PREV_VALUE, volume),
                        volume, eventFlags);
                keyPress = HalfStepTracker.isKeyPress(eventFlags);
            } else {
                // The flags describe the event's own value; the volume may have moved on since.
                int index = scale.on() && eventValue >= 0 ? eventValue : volume;
                int value = eventValue >= 0 ? eventValue : volume;
                levelHalves = 2 * heldTracker.onEvent(intent.getIntExtra(EXTRA_PREV_VALUE, value),
                        value, index, eventFlags);
                keyPress = heldTracker.wasKeyPress();
            }
        } else if (AppSettings.reportedVolumeMode(this)) {
            levelHalves = reportedHalves();
        } else if (halfTracker != null) {
            levelHalves = halfTracker.shown();
        }
        long hideDelay = AppSettings.hideMs(this);
        if (keyPress) {
            lastKeyPressAt = now;
            hideAt = now + hideDelay;
        } else if (now - lastKeyPressAt >= hideDelay) {
            hideAt = now + hideDelay - REPORT_LATENCY_MS;
        }
        if (learningPaused) {
            burstPaused = true;
        }
        if (Log.isLoggable(TAG, Log.DEBUG)) {
            Log.d(TAG, action + ": stream=" + volume + " muted=" + muted + " shown="
                    + label(levelHalves) + " key=" + keyPress + " hideIn=" + (hideAt - now)
                    + " extras=" + intent.getExtras());
        }
        if (DebugLog.recording()) {
            String raw = DebugLog.extras(intent, EXTRA_STREAM_TYPE, EXTRA_PREV_VALUE, EXTRA_VALUE,
                    EXTRA_TYPE_ALIAS);
            // "a>b" is the broadcast's own change, -1 for a missing value; "now" is the volume at
            // this moment, which may have moved on since and is 0 while muted.
            DebugLog.add(ACTION_VOLUME_CHANGED.equals(action)
                    ? "VOL " + intent.getIntExtra(EXTRA_PREV_VALUE, -1) + ">"
                            + intent.getIntExtra(EXTRA_VALUE, -1) + " now=" + volume
                            + " shown=" + label(levelHalves) + " key=" + (keyPress ? "Y" : "N")
                            + " mute=" + (muted ? "Y" : "N") + raw
                    : "MUTE now=" + volume + " mute=" + (muted ? "Y" : "N") + raw);
        }
        if (AppSettings.reportedVolumeMode(this) && levelHalves < 0 && !muted) {
            return;
        }
        renderHalves(levelHalves, muted);
        showOverlay();
        settleDeferred = false;
        handler.removeCallbacks(settleRunnable);
        handler.postDelayed(settleRunnable, SETTLE_MS);
    }

    private void settle() {
        if (halfTracker == null && heldTracker.awaitingReport() && !settleDeferred) {
            settleDeferred = true;
            handler.postDelayed(settleRunnable, LATE_REPORT_MS);
            return;
        }
        int volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        boolean muted = audio.isStreamMute(AudioManager.STREAM_MUSIC);
        boolean learn = !learningPaused && !burstPaused && !heldTracker.heldBurst();
        burstPaused = false;
        if (AppSettings.reportedVolumeMode(this)) {
            return;
        }
        if (halfTracker != null) {
            int halves = halfTracker.settle(volume);
            if (DebugLog.recording()) {
                DebugLog.add("SETTLED now=" + volume + " shown=" + label(halves) + " half-step");
            }
            renderHalves(halves, muted);
            restoreOverlay();
            return;
        }
        int level = scale.level(volume);
        if (heldTracker.settle(volume, learn)) {
            AppSettings.prefs(this).edit()
                    .putInt(AppSettings.KEY_STEP, predictor.step()).apply();
            Log.i(TAG, "learned soundbar step " + predictor.step());
            if (DebugLog.recording()) {
                DebugLog.add("LEARNED step=" + predictor.step());
            }
        }
        if (Log.isLoggable(TAG, Log.DEBUG)) {
            Log.d(TAG, "settled: volume=" + volume + " muted=" + muted + " learn=" + learn);
        }
        if (DebugLog.recording()) {
            DebugLog.add("SETTLED now=" + volume + (scale.on() ? " shown=" + level : "")
                    + " step=" + predictor.step()
                    + " learn=" + (learn ? "Y" : "N"));
        }
        renderHalves(2 * level, muted);
        restoreOverlay();
    }

    /** The last reported level in half-units; negative while nothing was reported. */
    private int reportedHalves() {
        int value = reported.value();
        return value == ReportedVolume.UNKNOWN ? 2 * value : 2 * scale.level(value);
    }

    /** Takes the scale and the step from the settings and starts again at the current volume. */
    private void resetTracking() {
        scale = AppSettings.receiverScale(this, audio);
        int index = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        int step = AppSettings.step(this);
        predictor = new VolumePredictor(scale.level(index), step, step != VolumePredictor.UNKNOWN,
                !AppSettings.stepManual(this), scale.min(), scale.max());
        heldTracker = new HeldKeyTracker(scale, predictor,
                new ScaledTracker(scale, predictor, index), index);
    }

    /** Applies a changed receiver scale; the badge shows a number of the old one, so it goes. */
    private void applyScale() {
        ReceiverScale next = AppSettings.receiverScale(this, audio);
        if (next.on() != scale.on() || next.max() != scale.max()) {
            handler.removeCallbacks(settleRunnable);
            removeOverlay();
            resetTracking();
            Log.i(TAG, "receiver scale " + (scale.on() ? "0.." + scale.max() : "off"));
        }
    }

    /** The badge is down if the appearance screen paused it meanwhile; bring it back in time. */
    private void restoreOverlay() {
        if (!overlayAdded && hideAt > SystemClock.uptimeMillis()) {
            showOverlay();
        }
    }

    private void onSettingChanged(String key) {
        if (AppSettings.KEY_REPORTED_VOLUME_MODE.equals(key)) {
            handler.removeCallbacks(settleRunnable);
            removeOverlay();
            resetTracking();
            applyHalfMode();
        } else if (AppSettings.KEY_STEP.equals(key) || AppSettings.KEY_STEP_MANUAL.equals(key)) {
            int step = AppSettings.step(this);
            boolean determined = step != VolumePredictor.UNKNOWN;
            boolean learning = !AppSettings.stepManual(this);
            if ((determined && step != predictor.step()) || determined != predictor.determined()
                    || learning != predictor.learning()) {
                predictor.configure(step, determined, learning);
                Log.i(TAG, "step set to " + predictor.step() + " determined=" + determined
                        + " learning=" + learning);
            }
            applyHalfMode();
            applyScale();
        } else if (AppSettings.KEY_STEP_HALF.equals(key)) {
            applyHalfMode();
            applyScale();
        } else if (AppSettings.KEY_RECEIVER_SCALE.equals(key)
                || AppSettings.KEY_RECEIVER_MAX.equals(key)) {
            applyScale();
        } else if (AppSettings.KEY_BAR.equals(key)) {
            removeOverlay();
        } else if (AppSettings.KEY_BAR_MAX.equals(key)) {
            renderHalves(shownHalves, shownMuted);
        } else if (key != null && (key.startsWith("badge_") || key.startsWith("volume_bar_"))) {
            applyPlacement();
        }
    }

    /** Starts or stops the half-step mode to match the settings. */
    private void applyHalfMode() {
        boolean half = AppSettings.halfStepActive(this);
        if (half && halfTracker == null) {
            halfTracker = new HalfStepTracker(audio.getStreamVolume(AudioManager.STREAM_MUSIC),
                    audio.getStreamMinVolume(AudioManager.STREAM_MUSIC),
                    audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            Log.i(TAG, "half-step mode on");
        } else if (!half && halfTracker != null) {
            halfTracker = null;
            Log.i(TAG, "half-step mode off");
        }
    }

    /**
     * The flags of a volume broadcast, or {@link VolumeFlags#NONE} when the TV adds none.
     */
    private static int flagsOf(Intent intent) {
        return intent.getIntExtra(EXTRA_FLAGS, VolumeFlags.NONE);
    }

    /** A level in half-units as text: "52" or "52.5". */
    static String label(int halves) {
        return halves % 2 == 0 ? String.valueOf(halves / 2) : (halves / 2) + ".5";
    }

    private void renderHalves(int halves, boolean muted) {
        shownHalves = halves;
        shownMuted = muted;
        badge.setState(label(halves), muted);
        bar.setState(barFill(halves / 2f), muted);
    }

    /**
     * Share of the bar to fill for a shown number: from the lowest one up to the saved maximum,
     * or the highest one while that is automatic or the receiver scale sets it.
     */
    private float barFill(float volume) {
        int min = scale.min();
        int max = AppSettings.barMax(this);
        if (scale.on() || max == AppSettings.BAR_MAX_AUTO) {
            max = scale.max();
        }
        if (max <= min) {
            return 0;
        }
        return Math.max(0f, Math.min(1f, (volume - min) / (float) (max - min)));
    }

    private void createOverlayView() {
        badge = new VolumeBadgeView(this);
        bar = new VolumeBarView(this);
        badgeParams = overlayParams("ArcVolumeOverlay");
        barParams = overlayParams("ArcVolumeBar");
        applyPlacement();
    }

    private static WindowManager.LayoutParams overlayParams(String title) {
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.alpha = VolumeBadgeView.OVERLAY_ALPHA;
        params.setTitle(title);
        return params;
    }

    /**
     * Applies the saved place, size and look of the number box and the bar, each kept fully on
     * screen.
     */
    private void applyPlacement() {
        Rect screen = windows.getMaximumWindowMetrics().getBounds();
        float density = getResources().getDisplayMetrics().density;
        Rect frame = VolumeBadgeView.frame(screen.width(), screen.height(), density,
                AppSettings.rightDp(this), AppSettings.topDp(this),
                AppSettings.widthDp(this), AppSettings.heightDp(this));
        badge.applySaved();
        badgeParams.x = frame.left;
        badgeParams.y = frame.top;
        if (overlayAdded) {
            windows.updateViewLayout(badge, badgeParams);
        }

        Rect barFrame = VolumeBadgeView.frame(screen.width(), screen.height(), density,
                AppSettings.barRightDp(this), AppSettings.barTopDp(this),
                AppSettings.barWidthDp(this), AppSettings.barHeightDp(this));
        bar.applySaved();
        barParams.x = barFrame.left;
        barParams.y = barFrame.top;
        if (barAdded) {
            windows.updateViewLayout(bar, barParams);
        }
    }

    private void showOverlay() {
        if (overlayPaused) {
            return;
        }
        handler.removeCallbacks(hideRunnable);
        if (!overlayAdded) {
            if (!addWindow(badge, badgeParams)) {
                return;
            }
            overlayAdded = true;
            if (AppSettings.bar(this)) {
                barAdded = addWindow(bar, barParams);
            }
        }
        fadeIn(badge);
        if (barAdded) {
            fadeIn(bar);
        }
        handler.postAtTime(hideRunnable, hideAt);
    }

    private boolean addWindow(View view, WindowManager.LayoutParams params) {
        view.setAlpha(0f);
        try {
            windows.addView(view, params);
            return true;
        } catch (RuntimeException e) {
            Log.e(TAG, "cannot add overlay (SYSTEM_ALERT_WINDOW not allowed?)", e);
            if (DebugLog.recording()) {
                DebugLog.add("BADGE add failed: " + e);
            }
            return false;
        }
    }

    private static void fadeIn(View view) {
        view.animate().cancel();
        view.animate().alpha(1f).setDuration(FADE_IN_MS).start();
    }

    private void hideOverlay() {
        if (!overlayAdded) {
            return;
        }
        // A cancelled animation skips its end action, so a new show keeps the views attached.
        if (barAdded) {
            bar.animate().cancel();
            bar.animate().alpha(0f).setDuration(FADE_OUT_MS).start();
        }
        badge.animate().cancel();
        badge.animate().alpha(0f).setDuration(FADE_OUT_MS)
                .withEndAction(this::removeOverlay).start();
    }

    private void removeOverlay() {
        if (overlayAdded) {
            badge.animate().cancel();
            windows.removeView(badge);
            overlayAdded = false;
        }
        if (barAdded) {
            bar.animate().cancel();
            windows.removeView(bar);
            barAdded = false;
        }
    }

    private Notification buildNotification() {
        NotificationManager notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(
                CHANNEL_ID, "Volume overlay", NotificationManager.IMPORTANCE_MIN));
        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
                .setContentTitle("ARC Volume")
                .setOngoing(true)
                .build();
    }
}
