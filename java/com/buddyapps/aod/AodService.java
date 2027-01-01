package com.buddyapps.aod;

import android.app.ActivityOptions;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.content.SharedPreferences;
import android.graphics.drawable.Icon;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Display;

import java.util.Calendar;

/** Waits for the screen to turn off, then brings up the dim iOS-style clock / StandBy mode. */
public class AodService extends Service {

    static final String ACTION_START = "com.buddyapps.aod.START";
    static final String ACTION_STOP = "com.buddyapps.aod.STOP";
    private static final int NOTIF_ID = 101;
    private static final String CHANNEL = "aod_status";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private BroadcastReceiver screenReceiver;
    private Runnable pendingLaunch;
    static volatile boolean running = false;

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("aod", Context.MODE_PRIVATE);
    }

    static boolean isEnabled(Context context) { return prefs(context).getBoolean("enabled", false); }
    static void setEnabled(Context context, boolean v) { prefs(context).edit().putBoolean("enabled", v).apply(); }
    static boolean isStandByEnabled(Context context) { return prefs(context).getBoolean("standby_enabled", true); }
    static void setStandByEnabled(Context context, boolean v) { prefs(context).edit().putBoolean("standby_enabled", v).apply(); }
    static boolean isShowWallpaper(Context context) { return prefs(context).getBoolean("show_wallpaper", true); }
    static void setShowWallpaper(Context context, boolean v) { prefs(context).edit().putBoolean("show_wallpaper", v).apply(); }
    static boolean isShowNotifications(Context context) { return prefs(context).getBoolean("show_notifs", true); }
    static void setShowNotifications(Context context, boolean v) { prefs(context).edit().putBoolean("show_notifs", v).apply(); }
    static boolean isNotificationContentVisible(Context context) { return prefs(context).getBoolean("show_notif_content", false); }
    static void setNotificationContentVisible(Context context, boolean v) { prefs(context).edit().putBoolean("show_notif_content", v).apply(); }
    static boolean isShowMediaCard(Context context) { return prefs(context).getBoolean("show_media_card", true); }
    static void setShowMediaCard(Context context, boolean v) { prefs(context).edit().putBoolean("show_media_card", v).apply(); }
    static boolean isNightModeEnabled(Context context) { return prefs(context).getBoolean("standby_night_mode", true); }
    static void setNightModeEnabled(Context context, boolean v) { prefs(context).edit().putBoolean("standby_night_mode", v).apply(); }
    static boolean isFaceDownOffEnabled(Context context) { return prefs(context).getBoolean("face_down_off", true); }
    static void setFaceDownOffEnabled(Context context, boolean v) { prefs(context).edit().putBoolean("face_down_off", v).apply(); }
    static boolean isPocketModeEnabled(Context context) { return prefs(context).getBoolean("pocket_mode", true); }
    static void setPocketModeEnabled(Context context, boolean v) { prefs(context).edit().putBoolean("pocket_mode", v).apply(); }
    static boolean isMotionToWakeEnabled(Context context) { return prefs(context).getBoolean("motion_to_wake", true); }
    static void setMotionToWakeEnabled(Context context, boolean v) { prefs(context).edit().putBoolean("motion_to_wake", v).apply(); }
    static boolean isBurnInProtectionEnabled(Context context) { return prefs(context).getBoolean("burn_in_protection", true); }
    static void setBurnInProtectionEnabled(Context context, boolean v) { prefs(context).edit().putBoolean("burn_in_protection", v).apply(); }
    static int getStandByStyle(Context context) { return prefs(context).getInt("standby_style", 0); }
    static void setStandByStyle(Context context, int style) { prefs(context).edit().putInt("standby_style", style).apply(); }
    static int getClockFont(Context context) { return prefs(context).getInt("clock_font", 0); }
    static void setClockFont(Context context, int v) { prefs(context).edit().putInt("clock_font", v).apply(); }
    static int getClockColor(Context context) { return prefs(context).getInt("clock_color", 0); }
    static void setClockColor(Context context, int v) { prefs(context).edit().putInt("clock_color", v).apply(); }
    static boolean isShowWidgets(Context context) { return prefs(context).getBoolean("show_widgets", true); }
    static void setShowWidgets(Context context, boolean v) { prefs(context).edit().putBoolean("show_widgets", v).apply(); }
    static int getDimLevel(Context context) { return prefs(context).getInt("aod_dim_level", 1); }
    static void setDimLevel(Context context, int v) { prefs(context).edit().putInt("aod_dim_level", v).apply(); }
    static int getLowBatteryThreshold(Context context) { return prefs(context).getInt("low_battery_cutoff", 15); }
    static void setLowBatteryThreshold(Context context, int pct) { prefs(context).edit().putInt("low_battery_cutoff", pct).apply(); }
    static boolean isBlurEnabled(Context context) { return prefs(context).getBoolean("wallpaper_blur", true); }
    static void setBlurEnabled(Context context, boolean v) { prefs(context).edit().putBoolean("wallpaper_blur", v).apply(); }
    static boolean isAdaptiveDimEnabled(Context context) { return prefs(context).getBoolean("adaptive_dim", true); }
    static void setAdaptiveDimEnabled(Context context, boolean v) { prefs(context).edit().putBoolean("adaptive_dim", v).apply(); }
    static boolean isAutoAdaptEnabled(Context context) { return prefs(context).getBoolean("auto_adapt_system", true); }
    static void setAutoAdaptEnabled(Context context, boolean v) { prefs(context).edit().putBoolean("auto_adapt_system", v).apply(); }
    static float getDetectedClockTopRatio(Context context) { return prefs(context).getFloat("detected_clock_top_ratio", -1f); }
    static void setDetectedClockTopRatio(Context context, float r) { prefs(context).edit().putFloat("detected_clock_top_ratio", r).apply(); }
    static float getDetectedClockHeightRatio(Context context) { return prefs(context).getFloat("detected_clock_height_ratio", -1f); }
    static void setDetectedClockHeightRatio(Context context, float r) { prefs(context).edit().putFloat("detected_clock_height_ratio", r).apply(); }
    static int getClockSizePreset(Context context) { return prefs(context).getInt("clock_size_preset", 2); }
    static void setClockSizePreset(Context context, int p) { prefs(context).edit().putInt("clock_size_preset", p).apply(); }

    static boolean isBatteryTooLow(Context context) {
        int cutoff = getLowBatteryThreshold(context);
        if (cutoff <= 0) return false;
        try {
            Intent bs = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bs == null) return false;
            int status = bs.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            boolean charging = (status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL);
            if (charging) return false;
            int level = bs.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = bs.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            if (level < 0 || scale <= 0) return false;
            return ((level * 100) / scale) <= cutoff;
        } catch (Exception ignored) { return false; }
    }
    static String getLastError(Context context) { return prefs(context).getString("last_error", ""); }
    private void setLastError(String message) {
        prefs(this).edit().putString("last_error", message == null ? "" : message).apply();
    }
    static boolean isSleepScheduleEnabled(Context context) { return prefs(context).getBoolean("sleep_schedule_enabled", false); }
    static void setSleepScheduleEnabled(Context context, boolean v) { prefs(context).edit().putBoolean("sleep_schedule_enabled", v).apply(); }
    static int getSleepStartMinute(Context context) { return prefs(context).getInt("sleep_start_minute", 22 * 60); }
    static int getSleepEndMinute(Context context) { return prefs(context).getInt("sleep_end_minute", 7 * 60); }
    static void setSleepSchedule(Context context, int startMinute, int endMinute) {
        prefs(context).edit().putInt("sleep_start_minute", startMinute).putInt("sleep_end_minute", endMinute).apply();
    }

    static boolean isSleepTime(Context context) {
        if (!isSleepScheduleEnabled(context)) return false;
        Calendar now = Calendar.getInstance();
        int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        int start = getSleepStartMinute(context);
        int end = getSleepEndMinute(context);
        if (start == end) return true;
        return start < end ? minute >= start && minute < end : minute >= start || minute < end;
    }

    static void start(Context context, boolean enable) {
        Intent intent = new Intent(context, AodService.class);
        intent.setAction(enable ? ACTION_START : ACTION_STOP);
        if (enable) {
            setEnabled(context, true);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent);
            else context.startService(intent);
        } else {
            setEnabled(context, false);
            context.startService(intent);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        Diag.log(this, "служба запущена");
        createChannel();
        screenReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent == null ? null : intent.getAction();
                if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                    Diag.log(context, "screen off received");
                    onScreenOff();
                } else if (Intent.ACTION_SCREEN_ON.equals(action)) {
                    cancelPendingLaunch();
                } else if (Intent.ACTION_POWER_CONNECTED.equals(action)) {
                    try {
                        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
                        if (pm != null && !pm.isInteractive() && isEnabled(context)) onScreenOff();
                    } catch (Exception ignored) {}
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_POWER_CONNECTED);
        registerScreenReceiver(filter);
        Diag.log(this, "service receiver ready");
    }

    private void registerScreenReceiver(IntentFilter filter) {
        try {
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenReceiver, filter, Context.RECEIVER_EXPORTED);
            else registerReceiver(screenReceiver, filter);
        } catch (Exception e) {
            Diag.log(this, "service receiver export failed: " + e.getClass().getSimpleName());
            try {
                registerReceiver(screenReceiver, filter);
            } catch (Exception fallback) {
                Diag.log(this, "service receiver fallback failed: " + fallback.getClass().getSimpleName());
                setLastError(fallback.getClass().getSimpleName());
            }
        }
    }

    private void cancelPendingLaunch() {
        if (pendingLaunch != null) {
            handler.removeCallbacks(pendingLaunch);
            pendingLaunch = null;
        }
    }

    private void onScreenOff() {
        if (!isEnabled(this)) return;
        if (!Settings.canDrawOverlays(this)) {
            cancelPendingLaunch();
            setLastError("Разрешите показ поверх других окон");
            return;
        }
        if (isSleepTime(this)) return;
        if (isBatteryTooLow(this)) return;
        if (isCallInProgress(this)) return;
        if (System.currentTimeMillis() - AodActivity.lastDismiss < 2500) return;
        cancelPendingLaunch();
        pendingLaunch = new Runnable() {
            @Override
            public void run() {
                pendingLaunch = null;
                PowerManager check = (PowerManager) getSystemService(Context.POWER_SERVICE);
                if (check != null && check.isInteractive()) return;
                if (isCallInProgress(AodService.this)) return;
                launchAod(0);
            }
        };
        handler.postDelayed(pendingLaunch, 150);
    }

    private void launchAod(final int attempt) {
        if (!isEnabled(this) || isCallInProgress(this)) return;
        if (AodActivity.showing) {
            if (attempt < 2) {
                handler.postDelayed(new Runnable() {
                    @Override public void run() { launchAod(attempt + 1); }
                }, 500L);
            }
            return;
        }
        if (System.currentTimeMillis() - AodActivity.lastDismiss < 2500) return;
        if (isSleepTime(this) || isBatteryTooLow(this)) return;
        if (!Settings.canDrawOverlays(this)) {
            setLastError("Разрешите показ поверх других окон");
            return;
        }
        Intent intent = new Intent(this, AodActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION
                | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
        try {
            PendingIntent launch = PendingIntent.getActivity(this, 700, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            ActivityOptions options = ActivityOptions.makeBasic();
            options.setLaunchDisplayId(Display.DEFAULT_DISPLAY);
            if (Build.VERSION.SDK_INT >= 34) {
                options.setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
            }
            Diag.log(this, "AOD launch requested; attempt=" + attempt);
            launch.send(options.toBundle());
        } catch (Exception e) {
            Diag.log(this, "ошибка открытия: " + e);
            setLastError(e.getClass().getSimpleName());
        }
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (AodActivity.showing) return;
                PowerManager check = (PowerManager) getSystemService(Context.POWER_SERVICE);
                if (check != null && check.isInteractive()) return;
                if (attempt < 2) launchAod(attempt + 1);
            }
        }, 1200);
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel channel = new NotificationChannel(CHANNEL, "AOD", NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        channel.setSound(null, null);
        nm.createNotificationChannel(channel);
    }

    private Notification buildNotification() {
        PendingIntent openPi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, AodService.class);
        stop.setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        builder.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("AOD включён")
                .setContentText("Часы и StandBy появятся, когда экран погаснет")
                .setContentIntent(openPi)
                .setOngoing(true)
                .setPriority(Notification.PRIORITY_LOW)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, android.R.drawable.ic_lock_idle_alarm),
                        "Выключить", stopPi).build());
        return builder.build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            setEnabled(this, false);
            stopSelf();
            return START_NOT_STICKY;
        }
        setEnabled(this, true);
        try {
            startForeground(NOTIF_ID, buildNotification());
            running = true;
            setLastError("");
        } catch (Exception e) {
            running = false;
            setLastError(e.getClass().getSimpleName() + (e.getMessage() == null ? "" : " — " + e.getMessage()));
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        cancelPendingLaunch();
        if (screenReceiver != null) {
            try { unregisterReceiver(screenReceiver); } catch (Exception ignored) {}
        }
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    /** True during carrier or VoIP calls (zero extra permissions). */
    public static boolean isCallInProgress(Context c) {
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return false;
            int mode = am.getMode();
            return mode == AudioManager.MODE_RINGTONE
                    || mode == AudioManager.MODE_IN_CALL
                    || mode == AudioManager.MODE_IN_COMMUNICATION;
        } catch (Exception ignored) {
            return false;
        }
    }
}
