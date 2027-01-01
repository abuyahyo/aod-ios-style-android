package com.buddyapps.aod;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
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
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import android.content.IntentFilter;
import android.os.BatteryManager;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    private View heroStatusDot;
    private TextView heroTitle;
    private TextView heroSubtitle;
    private IosSwitch heroSwitch;

    private TextView permHeader;
    private LinearLayout permCard;
    private View overlayPermRow;
    private View overlayPermDiv;
    private View batteryPermRow;
    private View batteryPermDiv;
    private View notifPermRow;

    private IosSwitch standbySwitch;
    private IosSwitch wallpaperSwitch;
    private IosSwitch mediaCardSwitch;
    private IosSwitch notifSwitch;
    private IosSwitch notifContentSwitch;
    private IosSwitch nightModeSwitch;

    private IosSwitch faceDownSwitch;
    private IosSwitch pocketSwitch;
    private IosSwitch motionWakeSwitch;
    private IosSwitch burnInSwitch;

    private IosSwitch sleepScheduleSwitch;
    private TextView sleepTimeValue;
    private View sleepTimeRow;
    private View sleepTimeDiv;
    private TextView clockFontValue;
    private TextView clockColorValue;
    private TextView dimLevelValue;
    private IosSwitch showWidgetsSwitch;
    private static final String[] FONT_LABELS = {"Жирный", "Средний", "Тонкий", "Классик"};
    private static final String[] SIZE_LABELS = {"Обычный", "Высокий", "Максимальный"};
    private TextView clockSizeValue;
    private static final String[] COLOR_LABELS = {"Белый", "Ледяной", "Золотой", "Коралл"};
    private static final String[] DIM_LABELS = {"Очень темно", "Баланс", "Светлее"};
    private static final int[] LOW_BAT_VALUES = {0, 10, 15, 20};
    private static final String[] LOW_BAT_LABELS = {"Выкл", "10%", "15%", "20%"};
    private TextView previewClock;
    private TextView previewDate;
    private View previewWidgets;
    private TextView previewBatChip;
    private TextView previewCalChip;
    private TextView[] presetChips = new TextView[3];
    private TextView lowBatteryValue;
    private IosSwitch blurSwitch;
    private IosSwitch adaptiveDimSwitch;
    private IosSwitch autoAdaptSwitch;

    private TextView diag;
    private TextView a11yValue;
    private TextView securePermValue;
    private TextView calibrationValue;
    private TextView sysAodValue;
    private boolean diagExpanded = false;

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

    private GradientDrawable rounded(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private GradientDrawable circle(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF000000);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFitsSystemWindows(true);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(16), dp(40), dp(16), dp(36));
        scroll.addView(column);

        // Large iOS-style header
        TextView title = new TextView(this);
        title.setText("AOD & StandBy");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 32);
        title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        title.setLetterSpacing(-0.025f);
        title.setPadding(dp(4), 0, dp(4), 0);
        column.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Экран блокировки и StandBy в стиле MagicOS");
        subtitle.setTextColor(0xFF8E8E93);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        subtitle.setPadding(dp(4), dp(2), dp(4), dp(18));
        column.addView(subtitle);

        // Master Hero Card
        LinearLayout heroCard = new LinearLayout(this);
        heroCard.setOrientation(LinearLayout.HORIZONTAL);
        heroCard.setGravity(Gravity.CENTER_VERTICAL);
        heroCard.setBackground(rounded(0xFF1C1C1E, 20));
        heroCard.setPadding(dp(16), dp(15), dp(16), dp(15));
        attachPressFeedback(heroCard);
        heroCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onToggle();
            }
        });

        heroStatusDot = new View(this);
        heroStatusDot.setBackground(circle(0xFF636366));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(10), dp(10));
        dotLp.rightMargin = dp(12);
        heroCard.addView(heroStatusDot, dotLp);

        LinearLayout heroText = new LinearLayout(this);
        heroText.setOrientation(LinearLayout.VERTICAL);

        heroTitle = new TextView(this);
        heroTitle.setText("AOD выключен");
        heroTitle.setTextColor(0xFFFFFFFF);
        heroTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        heroTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        heroText.addView(heroTitle);

        heroSubtitle = new TextView(this);
        heroSubtitle.setText("Нажмите, чтобы включить");
        heroSubtitle.setTextColor(0xFF8E8E93);
        heroSubtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        heroText.addView(heroSubtitle);

        heroCard.addView(heroText, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        heroSwitch = new IosSwitch(this);
        heroSwitch.setActiveColor(0xFF34C759);
        heroSwitch.setClickable(false);
        heroCard.addView(heroSwitch, new LinearLayout.LayoutParams(dp(50), dp(30)));

        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        heroLp.bottomMargin = dp(6);
        column.addView(heroCard, heroLp);

        // Permissions section (shown only when needed)
        permHeader = sectionHeader(column, "ТРЕБУЮТСЯ РАЗРЕШЕНИЯ");
        permCard = createCard(column);

        overlayPermRow = buildActionRow(permCard, "Поверх окон", "Для показа экрана AOD",
                0xFFFF453A, new View.OnClickListener() {
                    @Override public void onClick(View v) { openOverlaySettings(); }
                });
        overlayPermDiv = addDivider(permCard);

        batteryPermRow = buildActionRow(permCard, "Работа в фоне", "Отключить оптимизацию батареи",
                0xFFFF9F0A, new View.OnClickListener() {
                    @Override public void onClick(View v) { openBatterySettings(); }
                });
        batteryPermDiv = addDivider(permCard);

        notifPermRow = buildActionRow(permCard, "Доступ к уведомлениям", "Для карточек и плеера",
                0xFF0A84FF, new View.OnClickListener() {
                    @Override public void onClick(View v) { openNotificationSettings(); }
                });

        // Sleek compact side-by-side preview bar (saves vertical space)
        LinearLayout previewBar = new LinearLayout(this);
        previewBar.setOrientation(LinearLayout.HORIZONTAL);
        TextView pvPortrait = makeActionPill("Предпросмотр AOD", 0xFF1C1C1E, 0xFFFFFFFF);
        pvPortrait.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                Intent intent = new Intent(MainActivity.this, AodActivity.class);
                intent.putExtra(AodActivity.EXTRA_PREVIEW, true);
                startActivity(intent);
            }
        });
        TextView pvStandBy = makeActionPill("Режим StandBy", 0xFF1C1C1E, 0xFF0A84FF);
        pvStandBy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                Intent intent = new Intent(MainActivity.this, AodActivity.class);
                intent.putExtra(AodActivity.EXTRA_PREVIEW, true);
                intent.putExtra("preview_standby", true);
                startActivity(intent);
            }
        });
        previewBar.addView(pvPortrait, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Space pvGap = new Space(this);
        previewBar.addView(pvGap, new LinearLayout.LayoutParams(dp(8), 1));
        previewBar.addView(pvStandBy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pbLp.topMargin = dp(4);
        column.addView(previewBar, pbLp);

        // Lock Screen customizer section
        sectionHeader(column, "ЭКРАН БЛОКИРОВКИ").setVisibility(View.GONE);

        // Live Mini-Preview Card
        LinearLayout miniPreview = new LinearLayout(this);
        miniPreview.setOrientation(LinearLayout.VERTICAL);
        miniPreview.setGravity(Gravity.CENTER);
        miniPreview.setBackground(rounded(0xFF0D0D10, 20));
        miniPreview.setPadding(dp(16), dp(18), dp(16), dp(18));

        previewDate = new TextView(this);
        previewDate.setText("Воскресенье, 20 декабря");
        previewDate.setTextColor(0xB3FFFFFF);
        previewDate.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        previewDate.setGravity(Gravity.CENTER);
        miniPreview.addView(previewDate);

        previewClock = new TextView(this);
        previewClock.setText("13:05");
        previewClock.setTextColor(0xFFF2F2F7);
        previewClock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 52);
        previewClock.setFontFeatureSettings("tnum");
        previewClock.setIncludeFontPadding(false);
        previewClock.setGravity(Gravity.CENTER);
        miniPreview.addView(previewClock);

        LinearLayout pw = new LinearLayout(this);
        pw.setOrientation(LinearLayout.HORIZONTAL);
        pw.setGravity(Gravity.CENTER);
        String[] chips = {"07:30", "84%", "ДЕК 20"};
        for (int i = 0; i < chips.length; i++) {
            TextView ch = new TextView(this);
            ch.setText(chips[i]);
            ch.setTextColor(0xCCFFFFFF);
            ch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            ch.setBackground(rounded(0x22FFFFFF, 12));
            ch.setPadding(dp(8), dp(3), dp(8), dp(3));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) clp.leftMargin = dp(6);
            if (i == 1) previewBatChip = ch;
            if (i == 2) previewCalChip = ch;
            pw.addView(ch, clp);
        }
        previewWidgets = pw;
        LinearLayout.LayoutParams pwLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pwLp.topMargin = dp(8);
        miniPreview.addView(pw, pwLp);

        LinearLayout.LayoutParams mpLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mpLp.bottomMargin = dp(8);
        column.addView(miniPreview, mpLp);
        miniPreview.setVisibility(View.GONE);

        // Focus / Profile quick preset strip
        LinearLayout presetRow = new LinearLayout(this);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        presetChips[0] = makePresetChip("Обычный", 0);
        presetChips[1] = makePresetChip("Работа", 1);
        presetChips[2] = makePresetChip("Сон", 2);
        presetRow.addView(presetChips[0], new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Space sp1 = new Space(this); presetRow.addView(sp1, new LinearLayout.LayoutParams(dp(6), 1));
        presetRow.addView(presetChips[1], new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Space sp2 = new Space(this); presetRow.addView(sp2, new LinearLayout.LayoutParams(dp(6), 1));
        presetRow.addView(presetChips[2], new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prLp.bottomMargin = dp(10);
        column.addView(presetRow, prLp);
        presetRow.setVisibility(View.GONE);

        LinearLayout lockCard = createCard(column);

        clockFontValue = addValueRow(lockCard, "Шрифт часов", FONT_LABELS[0],
                new View.OnClickListener() {
                    @Override public void onClick(View v) { chooseClockFont(); }
                });
        addDivider(lockCard);
        clockSizeValue = addValueRow(lockCard, "Размер часов", SIZE_LABELS[2],
                new View.OnClickListener() {
                    @Override public void onClick(View v) { chooseClockSize(); }
                });
        addDivider(lockCard);
        clockColorValue = addValueRow(lockCard, "Цвет часов", COLOR_LABELS[0],
                new View.OnClickListener() {
                    @Override public void onClick(View v) { chooseClockColor(); }
                });
        addDivider(lockCard);
        dimLevelValue = addValueRow(lockCard, "Яркость в AOD", DIM_LABELS[1],
                new View.OnClickListener() {
                    @Override public void onClick(View v) { chooseDimLevel(); }
                });
        addDivider(lockCard);
        showWidgetsSwitch = addSwitchRow(lockCard, "Виджеты под часами",
                "Будильник, батарея и календарь", 0xFF34C759,
                new Runnable() {
                    @Override public void run() {
                        AodService.setShowWidgets(MainActivity.this,
                                !AodService.isShowWidgets(MainActivity.this));
                    }
                });
        lockCard.setVisibility(View.GONE);

        // Display & Appearance section
        sectionHeader(column, "ЭКРАН И ВНЕШНИЙ ВИД");
        LinearLayout displayCard = createCard(column);

        standbySwitch = addSwitchRow(displayCard, "StandBy при зарядке", null, 0xFF34C759,
                new Runnable() {
                    @Override public void run() {
                        AodService.setStandByEnabled(MainActivity.this,
                                !AodService.isStandByEnabled(MainActivity.this));
                    }
                });
        addDivider(displayCard);
        wallpaperSwitch = addSwitchRow(displayCard, "Обои на AOD", null, 0xFF34C759,
                new Runnable() {
                    @Override public void run() {
                        AodService.setShowWallpaper(MainActivity.this,
                                !AodService.isShowWallpaper(MainActivity.this));
                    }
                });
        addDivider(displayCard);
        mediaCardSwitch = addSwitchRow(displayCard, "Плеер (Now Playing)", null, 0xFF34C759,
                new Runnable() {
                    @Override public void run() {
                        AodService.setShowMediaCard(MainActivity.this,
                                !AodService.isShowMediaCard(MainActivity.this));
                    }
                });
        addDivider(displayCard);
        notifSwitch = addSwitchRow(displayCard, "Уведомления на экране", null, 0xFF34C759,
                new Runnable() {
                    @Override public void run() {
                        AodService.setShowNotifications(MainActivity.this,
                                !AodService.isShowNotifications(MainActivity.this));
                    }
                });
        addDivider(displayCard);
        notifContentSwitch = addSwitchRow(displayCard, "Текст уведомлений",
                "Если выключено — только значок", 0xFF34C759,
                new Runnable() {
                    @Override public void run() {
                        AodService.setNotificationContentVisible(MainActivity.this,
                                !AodService.isNotificationContentVisible(MainActivity.this));
                    }
                });
        addDivider(displayCard);
        nightModeSwitch = addSwitchRow(displayCard, "Красный ночной режим",
                "В темноте StandBy переходит в красный", 0xFF34C759,
                new Runnable() {
                    @Override public void run() {
                        AodService.setNightModeEnabled(MainActivity.this,
                                !AodService.isNightModeEnabled(MainActivity.this));
                    }
                });
        addDivider(displayCard);
        blurSwitch = addSwitchRow(displayCard, "Размытие обоев (Blur)",
                "Эффект матового стекла на Android 12+", 0xFF34C759,
                new Runnable() {
                    @Override public void run() {
                        AodService.setBlurEnabled(MainActivity.this,
                                !AodService.isBlurEnabled(MainActivity.this));
                    }
                });
        addDivider(displayCard);
        adaptiveDimSwitch = addSwitchRow(displayCard, "Адаптивная яркость AOD",
                "Автоматически тусклее в темноте", 0xFF34C759,
                new Runnable() {
                    @Override public void run() {
                        AodService.setAdaptiveDimEnabled(MainActivity.this,
                                !AodService.isAdaptiveDimEnabled(MainActivity.this));
                    }
                });
        addDivider(displayCard);
        autoAdaptSwitch = addSwitchRow(displayCard, "Авто-адаптация под систему",
                "Учёт выреза экрана и цветов обоев", 0xFF34C759,
                new Runnable() {
                    @Override public void run() {
                        AodService.setAutoAdaptEnabled(MainActivity.this,
                                !AodService.isAutoAdaptEnabled(MainActivity.this));
                    }
                });

        // Sensors, Protection & Schedule section (uses existing fields & pickers)
        sectionHeader(column, "ДАТЧИКИ И РАСПИСАНИЕ");
        LinearLayout smartCard = createCard(column);

        pocketSwitch = addSwitchRow(smartCard, "Режим в кармане",
                "Гасить экран, если датчик приближения закрыт", 0xFF34C759,
                new Runnable() {
                    @Override public void run() {
                        AodService.setPocketModeEnabled(MainActivity.this,
                                !AodService.isPocketModeEnabled(MainActivity.this));
                    }
                });
        addDivider(smartCard);
        faceDownSwitch = addSwitchRow(smartCard, "Экраном вниз",
                "Выключать AOD, когда телефон лежит вниз экраном", 0xFF34C759,
                new Runnable() {
                    @Override public void run() {
                        AodService.setFaceDownOffEnabled(MainActivity.this,
                                !AodService.isFaceDownOffEnabled(MainActivity.this));
                    }
                });
        addDivider(smartCard);
        motionWakeSwitch = addSwitchRow(smartCard, "Пробуждение поднятием",
                "Плавно подсвечивать часы при наклоне телефона", 0xFF34C759,
                new Runnable() {
                    @Override public void run() {
                        AodService.setMotionToWakeEnabled(MainActivity.this,
                                !AodService.isMotionToWakeEnabled(MainActivity.this));
                    }
                });
        addDivider(smartCard);
        burnInSwitch = addSwitchRow(smartCard, "Защита от выгорания OLED",
                "Незаметный сдвиг часов каждую минуту", 0xFF34C759,
                new Runnable() {
                    @Override public void run() {
                        AodService.setBurnInProtectionEnabled(MainActivity.this,
                                !AodService.isBurnInProtectionEnabled(MainActivity.this));
                    }
                });
        addDivider(smartCard);
        lowBatteryValue = addValueRow(smartCard, "Отключать при заряде", "15%",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { chooseLowBattery(); }
                });
        addDivider(smartCard);
        sleepScheduleSwitch = addSwitchRow(smartCard, "Расписание сна",
                "Не включать AOD в выбранные часы", 0xFF34C759,
                new Runnable() {
                    @Override public void run() {
                        AodService.setSleepScheduleEnabled(MainActivity.this,
                                !AodService.isSleepScheduleEnabled(MainActivity.this));
                    }
                });
        sleepTimeDiv = addDivider(smartCard);
        sleepTimeValue = addValueRow(smartCard, "Время сна", "22:00 – 07:00",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { chooseSleepStart(); }
                });
        sleepTimeRow = (View) sleepTimeValue.getParent();

        // Single clean System card (no unused ADB clutter)
        sectionHeader(column, "СИСТЕМА");
        final LinearLayout diagCard = createCard(column);

        a11yValue = addValueRow(diagCard, "Accessibility Service", "Выкл",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { openAccessibilitySettings(); }
                });
        addDivider(diagCard);
        addValueRow(diagCard, "Системная заставка", "Настроить",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { openDreamSettings(); }
                });
        addDivider(diagCard);
        calibrationValue = addValueRow(diagCard, "Калибровка часов", "Авто",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        AodService.setDetectedClockTopRatio(MainActivity.this, -1f);
                        refresh();
                    }
                });
        addDivider(diagCard);
        final TextView diagToggleVal = addValueRow(diagCard, "Диагностика", "Скрыта",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        diagExpanded = !diagExpanded;
                        if (diag != null) diag.setVisibility(diagExpanded ? View.VISIBLE : View.GONE);
                        refresh();
                    }
                });
        diagToggleVal.setTag("diag_val");
        diag = new TextView(this);
        diag.setTextColor(0xFF8E8E93);
        diag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        diag.setTypeface(Typeface.MONOSPACE);
        diag.setPadding(dp(16), dp(4), dp(16), dp(14));
        diag.setVisibility(View.GONE);
        diagCard.addView(diag);

        setContentView(scroll);
    }

    private TextView sectionHeader(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(0xFF8E8E93);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setLetterSpacing(0.05f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(20);
        lp.bottomMargin = dp(6);
        lp.leftMargin = dp(12);
        parent.addView(tv, lp);
        return tv;
    }

    private LinearLayout createCard(LinearLayout parent) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(0xFF1C1C1E, 18));
        parent.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return card;
    }

    private View addDivider(LinearLayout card) {
        View line = new View(this);
        line.setBackgroundColor(0xFF2C2C2E);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.6f)));
        lp.leftMargin = dp(16);
        card.addView(line, lp);
        return line;
    }

    private TextView makeActionPill(String text, int bgColor, int textColor) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(textColor);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(rounded(bgColor, 16));
        tv.setPadding(dp(12), dp(13), dp(12), dp(13));
        tv.setMinHeight(dp(48));
        attachPressFeedback(tv);
        return tv;
    }

    private void attachPressFeedback(final View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            private boolean pressed;

            @Override
            public boolean onTouch(View view, MotionEvent event) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    pressed = true;
                    view.setAlpha(0.70f);
                    return true;
                }
                if (action == MotionEvent.ACTION_UP) {
                    if (pressed) {
                        pressed = false;
                        view.animate().alpha(1f).setDuration(120).start();
                        view.performClick();
                    }
                    return true;
                }
                if (action == MotionEvent.ACTION_CANCEL) {
                    pressed = false;
                    view.animate().alpha(1f).setDuration(120).start();
                }
                return true;
            }
        });
    }

    private View buildActionRow(LinearLayout card, String title, String subtitle,
                                int accentColor, View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(13), dp(16), dp(13));
        attachPressFeedback(row);
        row.setOnClickListener(listener);

        View dot = new View(this);
        dot.setBackground(circle(accentColor));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(8), dp(8));
        dotLp.rightMargin = dp(12);
        row.addView(dot, dotLp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(0xFFFFFFFF);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        textCol.addView(tv);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = new TextView(this);
            sub.setText(subtitle);
            sub.setTextColor(0xFF8E8E93);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            textCol.addView(sub);
        }

        row.addView(textCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView chevron = new TextView(this);
        chevron.setText("›");
        chevron.setTextColor(0xFF636366);
        chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        chevron.setIncludeFontPadding(false);
        row.addView(chevron);

        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private IosSwitch addSwitchRow(LinearLayout card, String title, String subtitle,
                                   int activeColor, final Runnable toggleAction) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        attachPressFeedback(row);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(0xFFFFFFFF);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        textCol.addView(tv);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = new TextView(this);
            sub.setText(subtitle);
            sub.setTextColor(0xFF8E8E93);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            textCol.addView(sub);
        }

        LinearLayout.LayoutParams txtLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        txtLp.rightMargin = dp(12);
        row.addView(textCol, txtLp);

        final IosSwitch sw = new IosSwitch(this);
        sw.setActiveColor(activeColor);
        sw.setClickable(false);
        row.addView(sw, new LinearLayout.LayoutParams(dp(48), dp(28)));

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                toggleAction.run();
                refresh();
            }
        });

        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return sw;
    }

    private TextView addValueRow(LinearLayout card, String title, String value,
                                 View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(13), dp(16), dp(13));
        attachPressFeedback(row);
        row.setOnClickListener(listener);

        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(0xFFFFFFFF);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        row.addView(tv, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView val = new TextView(this);
        val.setText(value);
        val.setTextColor(0xFF0A84FF);
        val.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        val.setFontFeatureSettings("tnum");
        row.addView(val);

        Space sp = new Space(this);
        row.addView(sp, new LinearLayout.LayoutParams(dp(8), 1));

        TextView chevron = new TextView(this);
        chevron.setText("›");
        chevron.setTextColor(0xFF636366);
        chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        chevron.setIncludeFontPadding(false);
        row.addView(chevron);

        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return val;
    }

    private void chooseClockFont() {
        int current = Math.max(0, Math.min(FONT_LABELS.length - 1, AodService.getClockFont(this)));
        new AlertDialog.Builder(this)
                .setTitle("Шрифт часов")
                .setSingleChoiceItems(FONT_LABELS, current, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        AodService.setClockFont(MainActivity.this, which);
                        dialog.dismiss();
                        refresh();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void chooseClockSize() {
        int current = Math.max(0, Math.min(SIZE_LABELS.length - 1, AodService.getClockSizePreset(this)));
        new AlertDialog.Builder(this)
                .setTitle("Размер часов")
                .setSingleChoiceItems(SIZE_LABELS, current, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        AodService.setClockSizePreset(MainActivity.this, which);
                        dialog.dismiss();
                        refresh();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void chooseClockColor() {
        int current = Math.max(0, Math.min(COLOR_LABELS.length - 1, AodService.getClockColor(this)));
        new AlertDialog.Builder(this)
                .setTitle("Цвет часов")
                .setSingleChoiceItems(COLOR_LABELS, current, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        AodService.setClockColor(MainActivity.this, which);
                        dialog.dismiss();
                        refresh();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void chooseDimLevel() {
        int current = Math.max(0, Math.min(DIM_LABELS.length - 1, AodService.getDimLevel(this)));
        new AlertDialog.Builder(this)
                .setTitle("Яркость в AOD")
                .setSingleChoiceItems(DIM_LABELS, current, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        AodService.setDimLevel(MainActivity.this, which);
                        dialog.dismiss();
                        refresh();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private TextView makePresetChip(String label, final int preset) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(0xE6FFFFFF);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(rounded(0xFF1C1C1E, 14));
        tv.setPadding(dp(10), dp(9), dp(10), dp(9));
        tv.setMinHeight(dp(44));
        attachPressFeedback(tv);
        tv.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (preset == 0) { // Обычный
                    AodService.setClockFont(MainActivity.this, 0);
                    AodService.setClockColor(MainActivity.this, 0);
                    AodService.setDimLevel(MainActivity.this, 1);
                    AodService.setShowWidgets(MainActivity.this, true);
                } else if (preset == 1) { // Работа
                    AodService.setClockFont(MainActivity.this, 1);
                    AodService.setClockColor(MainActivity.this, 1);
                    AodService.setDimLevel(MainActivity.this, 2);
                    AodService.setShowWidgets(MainActivity.this, true);
                } else { // Сон
                    AodService.setClockFont(MainActivity.this, 2);
                    AodService.setClockColor(MainActivity.this, 3);
                    AodService.setDimLevel(MainActivity.this, 0);
                    AodService.setShowWidgets(MainActivity.this, false);
                }
                refresh();
            }
        });
        return tv;
    }

    private void chooseLowBattery() {
        int curVal = AodService.getLowBatteryThreshold(this);
        int curIdx = 2;
        for (int i = 0; i < LOW_BAT_VALUES.length; i++) {
            if (LOW_BAT_VALUES[i] == curVal) { curIdx = i; break; }
        }
        new AlertDialog.Builder(this)
                .setTitle("Отключать при низком заряде")
                .setSingleChoiceItems(LOW_BAT_LABELS, curIdx, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        AodService.setLowBatteryThreshold(MainActivity.this, LOW_BAT_VALUES[which]);
                        dialog.dismiss();
                        refresh();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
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

    private void onToggle() {
        if (AodService.isEnabled(this)) {
            AodService.start(this, false);
        } else {
            if (!Settings.canDrawOverlays(this)) {
                openOverlaySettings();
                return;
            }
            AodService.start(this, true);
        }
        refresh();
    }

    private void openOverlaySettings() {
        new AlertDialog.Builder(this)
                .setTitle("Поверх окон")
                .setMessage("1. Нажмите «Открыть»\n"
                        + "2. Найдите «AOD» в списке\n"
                        + "3. Включите переключатель и вернитесь назад")
                .setPositiveButton("Открыть", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        try {
                            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception e) {
                            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
                        }
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void openBatterySettings() {
        new AlertDialog.Builder(this)
                .setTitle("Работа в фоне")
                .setMessage("1. Нажмите «Открыть»\n"
                        + "2. Выберите «Не ограничивать» / «Разрешить»\n"
                        + "3. MagicOS: Настройки → Поиск → App launch → AOD.\n"
                        + "   Отключите Manage automatically и включите Auto-launch,\n"
                        + "   Secondary launch и Run in background.\n"
                        + "4. Закрепите AOD в недавних приложениях.")
                .setPositiveButton("Открыть", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                        if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                            try {
                                startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                        Uri.parse("package:" + getPackageName())));
                                return;
                            } catch (Exception ignored) {}
                        }
                        try {
                            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                        } catch (Exception ignored) {}
                    }
                })
                .setNeutralButton("Сведения о приложении", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        try {
                            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception ignored) {}
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void openNotificationListenerList() {
        try {
            startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception ignored) {
            }
        }
    }

    private void openNotificationSettings() {
        if (Build.VERSION.SDK_INT >= 33) {
            new AlertDialog.Builder(this)
                    .setTitle("Доступ к уведомлениям")
                    .setMessage("1. Если пункт закрыт (Android 13+): нажмите «Сведения о приложении» → ⋮ → «Разрешить ограниченные настройки»\n"
                            + "2. Нажмите «Открыть доступ»\n"
                            + "3. Включите переключатель для AOD")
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

    private void openAccessibilitySettings() {
        boolean active = AodAccessibilityService.isConnected()
                || AodAccessibilityService.isEnabledInSettings(this);
        String msg = active
                ? "Accessibility Service уже активна и автоматически калибрует положение часов."
                : "1. Нажмите «Открыть»\n"
                        + "2. Перейдите в «Установленные сервисы» → AOD\n"
                        + "3. Включите сервис (если закрыто: «Сведения о приложении» → ⋮ → «Разрешить ограниченные настройки»)";
        new AlertDialog.Builder(this)
                .setTitle("Accessibility Service")
                .setMessage(msg)
                .setPositiveButton("Открыть", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        try {
                            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                        } catch (Exception e) {
                            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) {}
                        }
                    }
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void copyToClipboard(String label, String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            Toast.makeText(this, "Команда скопирована", Toast.LENGTH_SHORT).show();
        }
    }

    private void showSecurePermDialog() {
        boolean granted = SystemBridge.hasWriteSecureSettings(this);
        if (granted) {
            new AlertDialog.Builder(this)
                    .setTitle("ADB / Shizuku активен")
                    .setMessage("Разрешение WRITE_SECURE_SETTINGS уже выдано. Вы можете автоматически выключать системный AOD прямо из приложения (сохраняется после перезагрузки).")
                    .setPositiveButton("Отключить системный AOD", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface dialog, int which) {
                            SystemBridge.setSystemAodEnabled(MainActivity.this, false);
                            refresh();
                        }
                    })
                    .setNegativeButton("ОК", null)
                    .show();
            return;
        }

        final boolean hasShizuku = SystemBridge.isShizukuInstalled(this);
        String msg = hasShizuku
                ? "1. Нажмите «Открыть Shizuku» (команда скопируется сама)\n"
                        + "2. Вставьте команду в терминал Shizuku и запустите\n"
                        + "3. Вернитесь сюда — статус станет зелёным\n\n"
                        + SystemBridge.SHIZUKU_CMD
                : "1. В Termux сначала установите ADB (если ещё нет):\n"
                        + "   pkg install -y android-tools\n\n"
                        + "2. Нажмите «Для разработчиков» → включите «Отладка по Wi-Fi» → зайдите внутрь:\n"
                        + "   • Нажмите «Сопряжение с кодом» → в Termux: adb pair IP:ПОРТ\n"
                        + "   • Подключитесь: adb connect IP:ПОРТ\n\n"
                        + "3. Выполните (скопируется кнопкой ниже):\n"
                        + "   " + SystemBridge.GRANT_CMD + "\n\n"
                        + "4. Вернитесь сюда — статус станет зелёным (сохраняется даже после перезагрузки).";

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("Быстрая настройка ADB / Shizuku")
                .setMessage(msg);

        if (hasShizuku) {
            b.setPositiveButton("Открыть Shizuku", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface dialog, int which) {
                    copyToClipboard("shizuku", SystemBridge.SHIZUKU_CMD);
                    SystemBridge.launchShizuku(MainActivity.this);
                }
            });
        } else {
            b.setPositiveButton("Для разработчиков", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface dialog, int which) {
                    copyToClipboard("adb", SystemBridge.GRANT_CMD);
                    SystemBridge.openDeveloperOptions(MainActivity.this);
                }
            });
        }

        b.setNeutralButton("Копировать ADB", new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface dialog, int which) {
                copyToClipboard("adb", SystemBridge.GRANT_CMD);
            }
        });
        b.setNegativeButton("Закрыть", null);
        b.show();
    }

    private void toggleSystemAod() {
        if (!SystemBridge.hasWriteSecureSettings(this)) {
            showSecurePermDialog();
            return;
        }
        int cur = SystemBridge.getSystemAodState(this);
        boolean next = (cur == 0);
        SystemBridge.setSystemAodEnabled(this, next);
        refresh();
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

    private void refresh() {
        boolean overlay = Settings.canDrawOverlays(this);
        boolean enabled = AodService.isEnabled(this);
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        boolean batteryOk = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        boolean notifOk = NotifService.hasAccess(this);

        boolean active = enabled && overlay;
        heroSwitch.setChecked(active, true);
        if (active && !batteryOk) {
            heroStatusDot.setBackground(circle(0xFFFF9F0A));
            heroTitle.setText("Фон ограничен");
            heroSubtitle.setText("Разрешите работу без оптимизации батареи");
        } else if (active && AodService.running) {
            heroStatusDot.setBackground(circle(0xFF30D158));
            heroTitle.setText("AOD включён");
            heroSubtitle.setText("Служба работает в фоне");
        } else if (active) {
            heroStatusDot.setBackground(circle(0xFFFF9F0A));
            heroTitle.setText("AOD запускается");
            heroSubtitle.setText("Ожидание службы...");
        } else if (enabled) {
            heroStatusDot.setBackground(circle(0xFFFF453A));
            heroTitle.setText("Нужно разрешение");
            heroSubtitle.setText("Разрешите показ поверх окон");
        } else {
            heroStatusDot.setBackground(circle(0xFF636366));
            heroTitle.setText("AOD выключен");
            heroSubtitle.setText(overlay ? "Нажмите, чтобы включить" : "Нужно разрешение поверх окон");
        }

        String err = AodService.getLastError(this);
        if (!err.isEmpty()) {
            heroSubtitle.setText("Ошибка: " + err);
        }

        // Permissions card visibility & clean dividers
        boolean needAnyPerm = !overlay || !batteryOk || !notifOk;
        permHeader.setVisibility(needAnyPerm ? View.VISIBLE : View.GONE);
        permCard.setVisibility(needAnyPerm ? View.VISIBLE : View.GONE);

        overlayPermRow.setVisibility(overlay ? View.GONE : View.VISIBLE);
        batteryPermRow.setVisibility(batteryOk ? View.GONE : View.VISIBLE);
        notifPermRow.setVisibility(notifOk ? View.GONE : View.VISIBLE);

        overlayPermDiv.setVisibility(!overlay && (!batteryOk || !notifOk) ? View.VISIBLE : View.GONE);
        batteryPermDiv.setVisibility(!batteryOk && !notifOk ? View.VISIBLE : View.GONE);

        // Lock Screen customizer
        if (clockFontValue != null) {
            int f = Math.max(0, Math.min(FONT_LABELS.length - 1, AodService.getClockFont(this)));
            clockFontValue.setText(FONT_LABELS[f]);
        }
        if (clockSizeValue != null) {
            int s = Math.max(0, Math.min(SIZE_LABELS.length - 1, AodService.getClockSizePreset(this)));
            clockSizeValue.setText(SIZE_LABELS[s]);
        }
        if (clockColorValue != null) {
            int c = Math.max(0, Math.min(COLOR_LABELS.length - 1, AodService.getClockColor(this)));
            clockColorValue.setText(COLOR_LABELS[c]);
        }
        if (dimLevelValue != null) {
            int d = Math.max(0, Math.min(DIM_LABELS.length - 1, AodService.getDimLevel(this)));
            dimLevelValue.setText(DIM_LABELS[d]);
        }
        if (showWidgetsSwitch != null) {
            showWidgetsSwitch.setChecked(AodService.isShowWidgets(this), true);
        }

        // Update Live Mini-Preview (real time, date, battery, font, size, color, dim)
        if (previewClock != null) {
            Locale loc = Locale.getDefault();
            Date now = Calendar.getInstance().getTime();
            boolean h24 = DateFormat.is24HourFormat(this);
            previewClock.setText(new SimpleDateFormat(h24 ? "HH:mm" : "h:mm", loc).format(now));
            if (previewDate != null) {
                String ds = new SimpleDateFormat("EEEE, d MMMM", loc).format(now);
                if (ds.length() > 1) ds = Character.toUpperCase(ds.charAt(0)) + ds.substring(1);
                previewDate.setText(ds);
            }
            if (previewCalChip != null) {
                String m = new SimpleDateFormat("MMM", loc).format(now).replace(".", "").toUpperCase(loc);
                if (m.length() > 3) m = m.substring(0, 3);
                previewCalChip.setText(m + " " + new SimpleDateFormat("d", loc).format(now));
            }
            if (previewBatChip != null) {
                try {
                    Intent bs = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                    if (bs != null) {
                        int lvl = bs.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                        int sc = bs.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                        if (lvl >= 0 && sc > 0) previewBatChip.setText(Math.round(lvl * 100f / sc) + "%");
                    }
                } catch (Exception ignored) {}
            }
            int f = Math.max(0, Math.min(3, AodService.getClockFont(this)));
            int sz = Math.max(0, Math.min(2, AodService.getClockSizePreset(this)));
            Typeface tf = (f == 0 && sz >= 1) ? Typeface.create("sans-serif-condensed", Typeface.BOLD)
                    : f == 1 ? Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    : f == 2 ? Typeface.create("sans-serif-light", Typeface.NORMAL)
                    : f == 3 ? Typeface.create("serif", Typeface.BOLD)
                    : Typeface.create("sans-serif", Typeface.BOLD);
            int c = Math.max(0, Math.min(3, AodService.getClockColor(this)));
            int col = c == 1 ? 0xFFAAD8FF : c == 2 ? 0xFFFFD678 : c == 3 ? 0xFFFF7B72 : 0xFFF2F2F7;
            int d = Math.max(0, Math.min(2, AodService.getDimLevel(this)));
            previewClock.setTypeface(tf);
            previewClock.setTextSize(TypedValue.COMPLEX_UNIT_SP, sz == 0 ? 46 : (sz == 1 ? 54 : 62));
            previewClock.setTextColor(col);
            previewClock.setAlpha(d == 0 ? 0.58f : d == 2 ? 1.0f : 0.80f);
            if (previewDate != null) previewDate.setTextColor((col & 0x00FFFFFF) | 0xB3000000);

            boolean wOn = AodService.isShowWidgets(this);
            int activePreset = -1;
            if (f == 0 && c == 0 && d == 1 && wOn) activePreset = 0;
            else if (f == 1 && c == 1 && d == 2 && wOn) activePreset = 1;
            else if (f == 2 && c == 3 && d == 0 && !wOn) activePreset = 2;
            for (int i = 0; i < 3; i++) {
                if (presetChips[i] == null) continue;
                boolean isAct = (i == activePreset);
                GradientDrawable pBg = rounded(isAct ? 0x330A84FF : 0xFF1C1C1E, 14);
                if (isAct) pBg.setStroke(dp(1), 0xFF0A84FF);
                presetChips[i].setBackground(pBg);
                presetChips[i].setTextColor(isAct ? 0xFFFFFFFF : 0xCCFFFFFF);
            }
        }
        if (previewWidgets != null) {
            previewWidgets.setVisibility(AodService.isShowWidgets(this) ? View.VISIBLE : View.GONE);
        }
        if (blurSwitch != null) blurSwitch.setChecked(AodService.isBlurEnabled(this), true);
        if (adaptiveDimSwitch != null) adaptiveDimSwitch.setChecked(AodService.isAdaptiveDimEnabled(this), true);
        if (autoAdaptSwitch != null) autoAdaptSwitch.setChecked(AodService.isAutoAdaptEnabled(this), true);


        // Switches
        standbySwitch.setChecked(AodService.isStandByEnabled(this), true);
        wallpaperSwitch.setChecked(AodService.isShowWallpaper(this), true);
        mediaCardSwitch.setChecked(AodService.isShowMediaCard(this), true);
        notifSwitch.setChecked(AodService.isShowNotifications(this), true);
        notifContentSwitch.setChecked(AodService.isNotificationContentVisible(this), true);
        nightModeSwitch.setChecked(AodService.isNightModeEnabled(this), true);
        if (pocketSwitch != null) pocketSwitch.setChecked(AodService.isPocketModeEnabled(this), true);
        if (faceDownSwitch != null) faceDownSwitch.setChecked(AodService.isFaceDownOffEnabled(this), true);
        if (motionWakeSwitch != null) motionWakeSwitch.setChecked(AodService.isMotionToWakeEnabled(this), true);
        if (burnInSwitch != null) burnInSwitch.setChecked(AodService.isBurnInProtectionEnabled(this), true);
        if (lowBatteryValue != null) {
            int lb = AodService.getLowBatteryThreshold(this);
            lowBatteryValue.setText(lb <= 0 ? "Выкл" : lb + "%");
        }
        boolean sleepOn = AodService.isSleepScheduleEnabled(this);
        if (sleepScheduleSwitch != null) sleepScheduleSwitch.setChecked(sleepOn, true);
        if (sleepTimeRow != null) sleepTimeRow.setVisibility(sleepOn ? View.VISIBLE : View.GONE);
        if (sleepTimeDiv != null) sleepTimeDiv.setVisibility(sleepOn ? View.VISIBLE : View.GONE);
        if (sleepTimeValue != null) {
            sleepTimeValue.setText(formatMinute(AodService.getSleepStartMinute(this)) + " – " + formatMinute(AodService.getSleepEndMinute(this)));
        }



        View dv = findViewById(android.R.id.content);
        if (dv != null) {
            TextView tv = dv.findViewWithTag("diag_val");
            if (tv != null) tv.setText(diagExpanded ? "Открыта" : "Скрыта");
        }
        if (a11yValue != null) {
            boolean a11yOn = AodAccessibilityService.isConnected()
                    || AodAccessibilityService.isEnabledInSettings(this);
            a11yValue.setText(a11yOn ? "Активна" : "Выкл");
            a11yValue.setTextColor(a11yOn ? 0xFF30D158 : 0xFF8E8E93);
        }
        if (securePermValue != null) {
            boolean secOk = SystemBridge.hasWriteSecureSettings(this);
            securePermValue.setText(secOk ? "Выдано" : "Выдать");
            securePermValue.setTextColor(secOk ? 0xFF30D158 : 0xFF0A84FF);
        }
        if (sysAodValue != null) {
            if (!SystemBridge.hasWriteSecureSettings(this)) {
                sysAodValue.setText("Нужен ADB");
                sysAodValue.setTextColor(0xFF8E8E93);
            } else {
                int st = SystemBridge.getSystemAodState(this);
                sysAodValue.setText(st == 0 ? "Выключен" : st == 1 ? "Включён" : "—");
                sysAodValue.setTextColor(st == 0 ? 0xFF30D158 : 0xFFFF9F0A);
            }
        }
        if (calibrationValue != null) {
            float ratio = AodService.getDetectedClockTopRatio(this);
            calibrationValue.setText(ratio >= 0.04f ? Math.round(ratio * 100) + "% · сброс" : "Авто");
        }
        if (diag != null) {
            String t = Diag.tail(this, 6);
            diag.setText(t == null || t.trim().isEmpty() ? "нет событий" : t);
        }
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

    private static final class IosSwitch extends View {
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF trackRect = new RectF();
        private float progress = 0f;
        private boolean checked = false;
        private int activeColor = 0xFF34C759;
        private ValueAnimator anim;

        IosSwitch(Context context) {
            super(context);
            thumbPaint.setColor(0xFFFFFFFF);
            thumbPaint.setShadowLayer(4f, 0f, 1.5f, 0x44000000);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
        }

        void setActiveColor(int color) {
            this.activeColor = color;
            invalidate();
        }

        void setChecked(boolean value, boolean animate) {
            if (this.checked == value) return;
            this.checked = value;
            float target = value ? 1f : 0f;
            if (anim != null) anim.cancel();
            if (!animate || getWidth() == 0) {
                progress = target;
                invalidate();
                return;
            }
            anim = ValueAnimator.ofFloat(progress, target);
            anim.setDuration(220);
            anim.setInterpolator(new PathInterpolator(0.22f, 1f, 0.36f, 1f));
            anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    progress = (Float) animation.getAnimatedValue();
                    invalidate();
                }
            });
            anim.start();
        }

        private int blendColor(int from, int to, float t) {
            int a = (int) (((from >>> 24) & 0xFF) + ((((to >>> 24) & 0xFF) - ((from >>> 24) & 0xFF)) * t));
            int r = (int) (((from >>> 16) & 0xFF) + ((((to >>> 16) & 0xFF) - ((from >>> 16) & 0xFF)) * t));
            int g = (int) (((from >>> 8) & 0xFF) + ((((to >>> 8) & 0xFF) - ((from >>> 8) & 0xFF)) * t));
            int b = (int) ((from & 0xFF) + (((to & 0xFF) - (from & 0xFF)) * t));
            return (a << 24) | (r << 16) | (g << 8) | b;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            float radius = h / 2f;
            trackRect.set(0, 0, w, h);
            trackPaint.setColor(blendColor(0xFF39393D, activeColor, progress));
            canvas.drawRoundRect(trackRect, radius, radius, trackPaint);

            float pad = h * 0.08f;
            float thumbR = (h - pad * 2f) / 2f;
            float cx = pad + thumbR + (w - (pad + thumbR) * 2f) * progress;
            float cy = h / 2f;
            canvas.drawCircle(cx, cy, thumbR, thumbPaint);
        }
    }
}
