package com.buddyapps.aod;

import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.service.dreams.DreamService;
import android.text.format.DateFormat;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** iOS StandBy-inspired system screensaver with red night-mode hysteresis and next alarm. */
public class AodDreamService extends DreamService implements SensorEventListener {

    private static final float NIGHT_ENTER_LUX = 3.0f;
    private static final float NIGHT_EXIT_LUX = 10.0f;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SensorManager sensorManager;
    private Sensor lightSensor;
    private LinearLayout content;
    private TextView dateView, clockView, metaView;
    private boolean isNightRed = false;
    private long lastShiftSlot = -1L;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (AodService.isSleepTime(AodDreamService.this)) { finish(); return; }
            updateContent();
            shiftContent();
            handler.postDelayed(this, Math.max(1000L, 60000L - (System.currentTimeMillis() % 60000L)));
        }
    };

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(false);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        content.setPadding(dp(28), dp(24), dp(28), dp(24));

        dateView = new TextView(this);
        dateView.setTextSize(22);
        dateView.setGravity(Gravity.CENTER);
        dateView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        dateView.setLetterSpacing(0.02f);
        content.addView(dateView, matchWrap());

        clockView = new TextView(this);
        clockView.setTextSize(116);
        clockView.setGravity(Gravity.CENTER);
        clockView.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        clockView.setFontFeatureSettings("tnum");
        clockView.setLetterSpacing(-0.04f);
        clockView.setIncludeFontPadding(false);
        content.addView(clockView, matchWrap());

        metaView = new TextView(this);
        metaView.setTextSize(18);
        metaView.setGravity(Gravity.CENTER);
        metaView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        metaView.setFontFeatureSettings("tnum");
        metaView.setLetterSpacing(0.03f);
        metaView.setPadding(0, dp(12), 0, 0);
        content.addView(metaView, matchWrap());

        root.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        root.setOnApplyWindowInsetsListener(new android.view.View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(android.view.View v, WindowInsets insets) {
                int top = insets.getSystemWindowInsetTop();
                int bottom = insets.getSystemWindowInsetBottom();
                int left = insets.getSystemWindowInsetLeft();
                int right = insets.getSystemWindowInsetRight();
                if (Build.VERSION.SDK_INT >= 28) {
                    DisplayCutout cutout = insets.getDisplayCutout();
                    if (cutout != null) {
                        top = Math.max(top, cutout.getSafeInsetTop());
                        bottom = Math.max(bottom, cutout.getSafeInsetBottom());
                        left = Math.max(left, cutout.getSafeInsetLeft());
                        right = Math.max(right, cutout.getSafeInsetRight());
                    }
                }
                content.setPadding(dp(28) + left, dp(24) + top,
                        dp(28) + right, dp(24) + bottom);
                return insets;
            }
        });
        root.requestApplyInsets();

        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT);
        applyPalette();
        updateContent();
    }

    @Override public void onDreamingStarted() {
        super.onDreamingStarted();
        if (sensorManager != null && lightSensor != null && AodService.isNightModeEnabled(this))
            sensorManager.registerListener(this, lightSensor, SensorManager.SENSOR_DELAY_NORMAL);
        applyPalette();
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override public void onDreamingStopped() {
        handler.removeCallbacks(tick);
        if (sensorManager != null) sensorManager.unregisterListener(this);
        super.onDreamingStopped();
    }

    @Override public void onDetachedFromWindow() {
        handler.removeCallbacks(tick);
        if (sensorManager != null) sensorManager.unregisterListener(this);
        super.onDetachedFromWindow();
    }

    @Override public void onSensorChanged(SensorEvent event) {
        if (event == null || event.sensor.getType() != Sensor.TYPE_LIGHT) return;
        if (!AodService.isNightModeEnabled(this)) {
            if (isNightRed) {
                isNightRed = false;
                applyPalette();
            }
            return;
        }
        float lux = event.values[0];
        if (!isNightRed && lux < NIGHT_ENTER_LUX) { isNightRed = true; applyPalette(); }
        else if (isNightRed && lux > NIGHT_EXIT_LUX) { isNightRed = false; applyPalette(); }
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private void applyPalette() {
        int f = Math.max(0, Math.min(3, AodService.getClockFont(this)));
        int sz = Math.max(0, Math.min(2, AodService.getClockSizePreset(this)));
        Typeface tf = (f == 0 && sz >= 1) ? Typeface.create("sans-serif-condensed", Typeface.BOLD)
                : f == 1 ? Typeface.create("sans-serif-medium", Typeface.NORMAL)
                : f == 2 ? Typeface.create("sans-serif-light", Typeface.NORMAL)
                : f == 3 ? Typeface.create("serif", Typeface.BOLD)
                : Typeface.create("sans-serif", Typeface.BOLD);
        clockView.setTypeface(tf);
        clockView.setTextSize(sz == 0 ? 96 : (sz == 1 ? 112 : 126));

        int c = Math.max(0, Math.min(3, AodService.getClockColor(this)));
        int baseCol = c == 1 ? 0xFFAAD8FF : c == 2 ? 0xFFFFD678 : c == 3 ? 0xFFFF7B72 : 0xFFF2F2F7;
        int d = Math.max(0, Math.min(2, AodService.getDimLevel(this)));
        boolean nightRed = isNightRed && AodService.isNightModeEnabled(this);
        float dimAlpha = nightRed ? 0.90f : (d == 0 ? 0.58f : d == 2 ? 1.0f : 0.85f);

        clockView.setTextColor(nightRed ? 0xFFD9261C : baseCol);
        dateView.setTextColor(nightRed ? 0xB3D9261C : ((baseCol & 0x00FFFFFF) | 0xBF000000));
        metaView.setTextColor(nightRed ? 0x99D9261C : ((baseCol & 0x00FFFFFF) | 0xA6000000));

        content.setAlpha(dimAlpha);
        metaView.setVisibility(AodService.isShowWidgets(this) ? android.view.View.VISIBLE : android.view.View.GONE);
    }

    private void updateContent() {
        Date now = Calendar.getInstance().getTime();
        boolean hour24 = DateFormat.is24HourFormat(this);
        clockView.setText(new SimpleDateFormat(hour24 ? "HH:mm" : "h:mm", Locale.getDefault()).format(now));
        dateView.setText(new SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(now).toUpperCase(Locale.getDefault()));
        StringBuilder meta = new StringBuilder();
        Intent bs = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (bs != null) {
            int level = bs.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = bs.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (level >= 0 && scale > 0) meta.append(Math.round(level * 100f / scale)).append("%");
        }
        AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        if (am != null && am.getNextAlarmClock() != null) {
            if (meta.length() > 0) meta.append("   •   ");
            meta.append("⏰ ").append(new SimpleDateFormat(hour24 ? "HH:mm" : "h:mm a", Locale.getDefault())
                    .format(new Date(am.getNextAlarmClock().getTriggerTime())));
        }
        metaView.setText(meta.toString());
    }

    private void shiftContent() {
        if (!AodService.isBurnInProtectionEnabled(this)) return;
        long slot = System.currentTimeMillis() / 60000L;
        if (slot == lastShiftSlot) return;
        lastShiftSlot = slot;
        int step = (int) (slot % 9L);
        content.animate().translationX((step % 3 - 1) * dp(2)).translationY((step / 3 - 1) * dp(2)).setDuration(800).start();
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(float value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }
}
