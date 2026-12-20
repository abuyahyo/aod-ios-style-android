package com.buddyapps.aod;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.TimePicker;

import java.util.Locale;

public class MainActivity extends Activity {

    private Button toggle;
    private Button standbyToggle;
    private Button wallpaperToggle;
    private Button mediaCardToggle;
    private Button notifToggle;
    private Button notifContentToggle;
    private Button nightModeToggle;
    private Button faceDownToggle;
    private Button pocketToggle;
    private Button motionWakeToggle;
    private Button burnInToggle;
    private Button sleepScheduleToggle;
    private Button sleepScheduleTimes;

    private Button overlayPerm;
    private Button batteryPerm;
    private Button notifPerm;
    private TextView status;
    private TextView diag;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        buildUi();
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0B0B0D);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(24), dp(44), dp(24), dp(40));
        scroll.addView(column);

        TextView title = new TextView(this);
        title.setText("AOD & StandBy");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 36);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(-0.02f);
        column.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Экран блокировки и режим ожидания как на iOS");
        subtitle.setTextColor(0xFF8E8E93);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.bottomMargin = dp(20);
        column.addView(subtitle, subLp);

        status = new TextView(this);
        status.setTextColor(0xFF8E8E93);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.bottomMargin = dp(14);
        column.addView(status, statusLp);

        toggle = button("Включить AOD", 0xFF0A84FF, 0xFFFFFFFF);
        toggle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onToggle(); }
        });
        add(column, toggle, 8);

        Button preview = button("Показать экран AOD (Портрет)", 0xFF1C1C1E, 0xFFFFFFFF);
        preview.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, AodActivity.class)); }
        });
        add(column, preview, 8);

        Button standbyPreview = button("Показать режим StandBy (Ожидание)", 0xFF1C1C1E, 0xFF0A84FF);
        standbyPreview.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent intent = new Intent(MainActivity.this, AodActivity.class);
                intent.putExtra("preview_standby", true);
                startActivity(intent);
            }
        });
        add(column, standbyPreview, 8);

        Button dreamSettings = button("Настроить системную заставку StandBy", 0xFF1C1C1E, 0xFF0A84FF);
        dreamSettings.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openDreamSettings(); }
        });
        add(column, dreamSettings, 8);

        TextView settingsTitle = new TextView(this);
        settingsTitle.setText("НАСТРОЙКИ РЕЖИМОВ");
        settingsTitle.setTextColor(0xFF8E8E93);
        settingsTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        settingsTitle.setLetterSpacing(0.08f);
        settingsTitle.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.topMargin = dp(22);
        stLp.bottomMargin = dp(6);
        column.addView(settingsTitle, stLp);

        standbyToggle = addToggle(column, new Runnable() {
            @Override public void run() { AodService.setStandByEnabled(MainActivity.this, !AodService.isStandByEnabled(MainActivity.this)); }
        });
        wallpaperToggle = addToggle(column, new Runnable() {
            @Override public void run() { AodService.setShowWallpaper(MainActivity.this, !AodService.isShowWallpaper(MainActivity.this)); }
        });
        mediaCardToggle = addToggle(column, new Runnable() {
            @Override public void run() { AodService.setShowMediaCard(MainActivity.this, !AodService.isShowMediaCard(MainActivity.this)); }
        });
        notifToggle = addToggle(column, new Runnable() {
            @Override public void run() { AodService.setShowNotifications(MainActivity.this, !AodService.isShowNotifications(MainActivity.this)); }
        });
        notifContentToggle = addToggle(column, new Runnable() {
            @Override public void run() { AodService.setNotificationContentVisible(MainActivity.this, !AodService.isNotificationContentVisible(MainActivity.this)); }
        });
        nightModeToggle = addToggle(column, new Runnable() {
            @Override public void run() { AodService.setNightModeEnabled(MainActivity.this, !AodService.isNightModeEnabled(MainActivity.this)); }
        });
        faceDownToggle = addToggle(column, new Runnable() {
            @Override public void run() { AodService.setFaceDownOffEnabled(MainActivity.this, !AodService.isFaceDownOffEnabled(MainActivity.this)); }
        });
        pocketToggle = addToggle(column, new Runnable() {
            @Override public void run() { AodService.setPocketModeEnabled(MainActivity.this, !AodService.isPocketModeEnabled(MainActivity.this)); }
        });
        motionWakeToggle = addToggle(column, new Runnable() {
            @Override public void run() { AodService.setMotionToWakeEnabled(MainActivity.this, !AodService.isMotionToWakeEnabled(MainActivity.this)); }
        });
        burnInToggle = addToggle(column, new Runnable() {
            @Override public void run() { AodService.setBurnInProtectionEnabled(MainActivity.this, !AodService.isBurnInProtectionEnabled(MainActivity.this)); }
        });
        sleepScheduleToggle = addToggle(column, new Runnable() {
            @Override public void run() { AodService.setSleepScheduleEnabled(MainActivity.this, !AodService.isSleepScheduleEnabled(MainActivity.this)); }
        });

        sleepScheduleTimes = button("Время сна: 22:00–07:00", 0xFF1C1C1E, 0xFFFFFFFF);
        sleepScheduleTimes.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { chooseSleepStart(); }
        });
        add(column, sleepScheduleTimes, 8);

        overlayPerm = button("Разрешить показ поверх окон", 0xFF1C1C1E, 0xFFFF453A);
        overlayPerm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openOverlaySettings(); }
        });
        add(column, overlayPerm, 14);

        batteryPerm = button("Не выключать в фоне", 0xFF1C1C1E, 0xFFFF9F0A);
        batteryPerm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openBatterySettings(); }
        });
        add(column, batteryPerm, 8);

        notifPerm = button("Разрешить доступ к уведомлениям", 0xFF1C1C1E, 0xFF0A84FF);
        notifPerm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openNotificationSettings(); }
        });
        add(column, notifPerm, 8);

        diag = new TextView(this);
        diag.setTextColor(0xFF6E6E73);
        diag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        diag.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams diagLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        diagLp.topMargin = dp(22);
        column.addView(diag, diagLp);

        setContentView(scroll);
    }

    private Button addToggle(LinearLayout column, final Runnable toggleAction) {
        Button b = button("", 0xFF1C1C1E, 0xFFFFFFFF);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleAction.run();
                refresh();
            }
        });
        add(column, b, 8);
        return b;
    }

    private void chooseSleepStart() {
        final int start = AodService.getSleepStartMinute(this);
        new TimePickerDialog(this, new TimePickerDialog.OnTimeSetListener() {
            @Override
            public void onTimeSet(TimePicker view, int hour, int minute) {
                final int startMinute = hour * 60 + minute;
                int end = AodService.getSleepEndMinute(MainActivity.this);
                new TimePickerDialog(MainActivity.this, new TimePickerDialog.OnTimeSetListener() {
                    @Override
                    public void onTimeSet(TimePicker endView, int endHour, int endMinute) {
                        AodService.setSleepSchedule(MainActivity.this, startMinute, endHour * 60 + endMinute);
                        refresh();
                    }
                }, end / 60, end % 60, DateFormat.is24HourFormat(MainActivity.this)).show();
            }
        }, start / 60, start % 60, DateFormat.is24HourFormat(this)).show();
    }

    private String formatMinute(int value) {
        return String.format(Locale.getDefault(), "%02d:%02d", value / 60, value % 60);
    }

    private void add(LinearLayout parent, View view, float topMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topMargin);
        parent.addView(view, lp);
    }

    private void setColor(Button b, int color) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(16));
        b.setBackground(bg);
    }

    private Button button(String text, int color, int textColor) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTextColor(textColor);
        b.setGravity(Gravity.CENTER);
        setColor(b, color);
        b.setPadding(dp(16), dp(13), dp(16), dp(13));
        b.setStateListAnimator(null);
        b.setElevation(0);
        return b;
    }

    private void onToggle() {
        if (AodService.isEnabled(this)) {
            AodService.start(this, false);
        } else {
            if (!Settings.canDrawOverlays(this)) { openOverlaySettings(); return; }
            AodService.start(this, true);
        }
        refresh();
    }

    private void openOverlaySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
        }
    }

    private void openBatterySettings() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
            try {
                startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName())));
                return;
            } catch (Exception ignored) {
            }
        }
        try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); } catch (Exception ignored) {}
    }

    private void openNotificationListenerList() {
        try {
            startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
        } catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) {}
        }
    }

    private void openNotificationSettings() {
        if (Build.VERSION.SDK_INT >= 33) {
            new AlertDialog.Builder(this)
                    .setTitle("Доступ к уведомлениям")
                    .setMessage("На Android 13+ после установки APK доступ может быть ограничен: "
                            + "в сведениях о приложении нажмите ⋮ → «Разрешить ограниченные настройки», "
                            + "затем откройте список уведомлений и включите AOD.")
                    .setNeutralButton("Сведения о приложении", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:" + getPackageName())));
                        }
                    })
                    .setPositiveButton("Открыть доступ", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            openNotificationListenerList();
                        }
                    })
                    .setNegativeButton("Отмена", null)
                    .show();
            return;
        }
        openNotificationListenerList();
    }

    private void openDreamSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS));
        } catch (Exception e) {
            new AlertDialog.Builder(this)
                    .setTitle("Системная заставка недоступна")
                    .setMessage("Проверьте вручную: Настройки → Экран → Заставка.")
                    .setPositiveButton("ОК", null)
                    .show();
        }
    }

    private void styleToggle(Button b, String label, boolean on) {
        b.setText(label + ": " + (on ? "ВКЛ" : "ВЫКЛ"));
        b.setTextColor(on ? 0xFF30D158 : 0xFF8E8E93);
    }

    private void refresh() {
        boolean overlay = Settings.canDrawOverlays(this);
        boolean enabled = AodService.isEnabled(this);
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        boolean batteryOk = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());

        toggle.setText(enabled && overlay ? "Выключить AOD" : "Включить AOD");
        setColor(toggle, enabled && overlay ? 0xFF2C2C2E : 0xFF0A84FF);

        styleToggle(standbyToggle, "StandBy при зарядке", AodService.isStandByEnabled(this));
        styleToggle(wallpaperToggle, "Обои на AOD", AodService.isShowWallpaper(this));
        styleToggle(mediaCardToggle, "Плеер (Now Playing)", AodService.isShowMediaCard(this));
        styleToggle(notifToggle, "Уведомления на экране", AodService.isShowNotifications(this));

        boolean showContent = AodService.isNotificationContentVisible(this);
        notifContentToggle.setText(showContent ? "Текст уведомлений: ПОКАЗЫВАТЬ" : "Текст уведомлений: СКРЫТЬ");
        notifContentToggle.setTextColor(showContent ? 0xFFFF9F0A : 0xFF30D158);

        boolean night = AodService.isNightModeEnabled(this);
        nightModeToggle.setText("Красный ночной режим StandBy: " + (night ? "ВКЛ" : "ВЫКЛ"));
        nightModeToggle.setTextColor(night ? 0xFFFF453A : 0xFF8E8E93);

        styleToggle(faceDownToggle, "Гасить экраном вниз", AodService.isFaceDownOffEnabled(this));
        styleToggle(pocketToggle, "Режим в кармане", AodService.isPocketModeEnabled(this));
        styleToggle(motionWakeToggle, "Пробуждение при поднятии", AodService.isMotionToWakeEnabled(this));
        styleToggle(burnInToggle, "Защита от выгорания OLED", AodService.isBurnInProtectionEnabled(this));
        styleToggle(sleepScheduleToggle, "Расписание сна", AodService.isSleepScheduleEnabled(this));

        sleepScheduleTimes.setText("Время сна: "
                + formatMinute(AodService.getSleepStartMinute(this)) + "–"
                + formatMinute(AodService.getSleepEndMinute(this)));

        overlayPerm.setVisibility(overlay ? View.GONE : View.VISIBLE);
        batteryPerm.setVisibility(batteryOk ? View.GONE : View.VISIBLE);
        notifPerm.setVisibility(NotifService.hasAccess(this) ? View.GONE : View.VISIBLE);

        status.setText((enabled ? "AOD включён" : "AOD выключен")
                + (overlay ? " · разрешение есть" : " · нужно разрешение")
                + (AodService.running ? " · служба работает" : " · служба не работает")
                + (AodService.getLastError(this).isEmpty() ? "" : "\nОшибка: " + AodService.getLastError(this)));

        if (diag != null) diag.setText("Журнал:\n" + Diag.tail(this, 6));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (AodService.isEnabled(this) && Settings.canDrawOverlays(this) && !AodService.running) {
            AodService.start(this, true);
            getWindow().getDecorView().postDelayed(new Runnable() {
                @Override public void run() { if (!isFinishing()) refresh(); }
            }, 800L);
        }
        refresh();
    }
}
