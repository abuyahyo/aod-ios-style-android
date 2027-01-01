package com.buddyapps.aod;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.KeyguardManager;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Display;
import android.view.GestureDetector;
import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.view.DisplayCutout;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.OrientationEventListener;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * iOS-inspired Always-On Display Activity (v2 visual & ergonomics polish):
 * 1. Portrait: sleek translucent iOS 16–18 lock screen — large tabular clock,
 *    compact inline widget row (Alarm pill, circular Battery ring, mini Month/Day chip),
 *    bottom-anchored Now Playing & grouped notifications, refined Flashlight/Camera buttons,
 *    and subtle bottom Home Indicator bar.
 * 2. StandBy: landscape charging mode with 3 clock styles (Stacked Duo / Analog Minimal / Wide Digital)
 *    + calendar & status widgets, with hysteresis-protected red night mode.
 */
public class AodActivity extends Activity implements SensorEventListener {

    static final String EXTRA_PREVIEW = "preview";

    public static volatile boolean showing = false;
    public static volatile long lastDismiss = 0L;

    private static final float DIM = 0.06f;
    private static final float BRIGHT = 0.85f;
    private static final float NIGHT_ENTER_LUX = 3.0f;
    private static final float NIGHT_EXIT_LUX = 10.0f;
    private static final long WAKE_TRANSITION_MS = 380L;
    private static final int REQUEST_CAMERA = 41;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock screenWakeLock;
    private ClickFrameLayout root;
    private ValueAnimator brightnessAnimator;

    // Portrait UI
    private LinearLayout portraitContent;
    private LinearLayout portraitWidgetsRow;
    private LinearLayout portraitShortcutsRow;
    private LinearLayout standByDotsRow;
    private View[] standByDots = new View[3];
    private LinearLayout chargingPill;
    private TextView chargingPillText;
    private ClickLinearLayout toastPill;
    private TextView toastPillBadge;
    private TextView toastPillTitle;
    private TextView toastPillBody;
    private final Runnable hideToastPill = new Runnable() {
        @Override
        public void run() {
            if (toastPill != null) {
                toastPill.animate().alpha(0f).scaleX(0.82f).scaleY(0.82f)
                        .translationY(-dp(16))
                        .setDuration(240L)
                        .setInterpolator(IOS_EASE)
                        .withEndAction(new Runnable() {
                            @Override
                            public void run() {
                                if (toastPill != null) toastPill.setVisibility(View.GONE);
                            }
                        }).start();
            }
        }
    };
    private boolean notifStackExpanded = false;
    private boolean animateNotifExpand = false;
    private boolean unlocking = false;
    private long lastNotifTimeMs = 0L;
    private final Runnable hideChargingPill = new Runnable() {
        @Override public void run() {
            if (chargingPill != null) {
                chargingPill.animate().alpha(0f).scaleX(0.75f).scaleY(0.75f)
                        .translationY(-dp(18)).setDuration(360L)
                        .withEndAction(new Runnable() {
                            @Override public void run() {
                                if (chargingPill != null) chargingPill.setVisibility(View.GONE);
                            }
                        }).start();
            }
        }
    };
    private View wallpaperScrim;
    private TextView portraitClock;
    private TextView portraitDate;
    private TextView portraitAlarmValue;
    private TextView portraitCalMonthShort;
    private TextView portraitCalDay;
    private BatteryRingView portraitBatteryRing;
    private LinearLayout mediaBox;
    private LinearLayout notifBox;

    // StandBy UI
    private LinearLayout standByContent;
    private LinearLayout clockWidgetBox;
    private LinearLayout stackedClockBox;
    private AnalogClockView analogClock;
    private LinearLayout wideClockBox;
    private TextView standByHour;
    private TextView standByMin;
    private TextView standByClockWide;
    private TextView standByClockWideDate;
    private TextView standByClockWideSec;

    // StandBy right widgets
    private LinearLayout calCard;
    private TextView calMonth;
    private TextView calDay;
    private TextView calDayOfWeek;
    private MiniMonthView miniMonthView;

    private LinearLayout statusCard;
    private LinearLayout standByAltCard;
    private boolean standByRightAlt = false;
    private TextView statusHeader;
    private TextView statusBattery;
    private TextView statusAlarm;
    private TextView statusNotifs;
    private BatteryRingView standByBatteryRing;
    private Glyph standByAlarmGlyph;

    // State
    private boolean isStandBy = false;
    private boolean isCharging = false;
    private boolean isLandscape = false;
    private boolean requestedLandscape = false;
    private boolean isNightMode = false;
    private boolean ambientDark = false;
    private boolean previewMode = false;
    private boolean forceStandByPreview = false;
    private int standByClockStyle = 0; // 0 = Stacked, 1 = Analog, 2 = Wide
    private int standByLayoutBucket = -1;
    private boolean standByCompact = false;

    private boolean brightened = false;
    private boolean onScreen = false;
    private boolean covered = false;
    private boolean faceDown = false;
    private int faceDownSamples = 0;
    private int tiltUpSamples = 0;
    private int tiltFlatSamples = 0;
    private boolean raisedBright = false;
    private long lastBurnInShiftSlot = -1L;
    private int batteryPct = -1;
    private boolean batteryIsCharging = false;

    private GradientDrawable flashlightBg;
    private Glyph flashlightGlyph;
    private boolean torchOn;
    private boolean cameraPermissionPending;
    private String torchId;
    private CameraManager cameraManager;

    private final Runnable dimAgain = new Runnable() {
        @Override
        public void run() {
            brightened = false;
            if (!isFinishing() && !covered && !faceDown) {
                animateBrightness(getAodBrightness(), 900L);
                applyWallpaperMood(false);
            }
        }
    };

    private final CameraManager.TorchCallback torchCallback = new CameraManager.TorchCallback() {
        @Override
        public void onTorchModeChanged(String cameraId, boolean enabled) {
            if (torchId != null && torchId.equals(cameraId)) {
                torchOn = enabled;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        refreshFlashlight();
                    }
                });
            }
        }
    };

    private SensorManager sensorManager;
    private Sensor proximity;
    private Sensor lightSensor;
    private Sensor accelerometer;
    private int pickupMotionSamples;
    private long lastPickupWake;
    private boolean pickupWakePending;
    private OrientationEventListener orientationListener;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent == null ? null : intent.getAction();
            if (action == null) return;
            if (Intent.ACTION_USER_PRESENT.equals(action)) {
                dismiss();
            } else if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                if (onScreen) dismiss();
            } else if (Intent.ACTION_BATTERY_CHANGED.equals(action)) {
                updateBatteryFromIntent(intent);
                evaluateMode();
            } else if (Intent.ACTION_POWER_CONNECTED.equals(action)) {
                isCharging = true;
                boolean wasCharging = batteryIsCharging;
                batteryIsCharging = true;
                if (!wasCharging) showChargingDynamicPill();
                evaluateMode();
            } else if (Intent.ACTION_POWER_DISCONNECTED.equals(action)) {
                isCharging = false;
                batteryIsCharging = false;
                evaluateMode();
            }
        }
    };

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!onScreen) return;
            if (AodService.isSleepTime(AodActivity.this)) {
                Diag.log(AodActivity.this, "расписание сна — AOD погашен");
                dismiss();
                return;
            }
            updateClocksAndWidgets();
            burnInShift();
            handler.postDelayed(this, nextTickDelay());
        }
    };

    private long nextTickDelay() {
        boolean lowBat = batteryPct >= 0 && batteryPct <= 25 && !batteryIsCharging;
        if (!lowBat && !isNightMode && isStandBy
                && wideClockBox != null && wideClockBox.getVisibility() == View.VISIBLE) {
            return 1000L;
        }
        long untilNextMinute = 60000L - (System.currentTimeMillis() % 60000L);
        return Math.max(1000L, untilNextMinute);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        try {
            createAod(savedInstanceState);
        } catch (RuntimeException e) {
            Diag.log(this, "AOD create error: " + e);
            throw e;
        }
    }

    private void createAod(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        previewMode = getIntent().getBooleanExtra(EXTRA_PREVIEW, false);
        Diag.log(this, "AOD activity created; preview=" + previewMode);
        acquireScreenWakeLock();
        forceStandByPreview = getIntent().getBooleanExtra("preview_standby", false);
        standByClockStyle = AodService.getStandByStyle(this);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER
                | WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        setRequestedOrientation(forceStandByPreview
                ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        getWindow().setFormat(android.graphics.PixelFormat.TRANSLUCENT);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        preferLowestSupportedRefreshRate();
        setBrightness(DIM);

        checkInitialBattery();
        buildUi();
        applyStandByClockStyle();
        initOrientationListener();
        Diag.log(this, "AOD create complete");
    }

    private void checkInitialBattery() {
        try {
            Intent batteryStatus = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (batteryStatus != null) updateBatteryFromIntent(batteryStatus);
        } catch (Exception ignored) {
        }
    }

    private void updateBatteryFromIntent(Intent intent) {
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        if (level >= 0 && scale > 0) batteryPct = Math.round(level * 100f / scale);
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        batteryIsCharging = (status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL);
        isCharging = batteryIsCharging;
        updateBatteryDisplays();
    }

    private void initOrientationListener() {
        orientationListener = new OrientationEventListener(this, SensorManager.SENSOR_DELAY_NORMAL) {
            @Override
            public void onOrientationChanged(int orientation) {
                if (orientation == ORIENTATION_UNKNOWN) return;
                boolean landscape = (orientation >= 60 && orientation <= 120)
                        || (orientation >= 240 && orientation <= 300);
                if (landscape != isLandscape) {
                    isLandscape = landscape;
                    evaluateMode();
                }
            }
        };
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        boolean landscape = (newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE);
        if (landscape != isLandscape) isLandscape = landscape;
        evaluateMode();
        hideSystemBars();
        updateStandByLayout();
        if (root != null) root.requestApplyInsets();
    }

    private void evaluateMode() {
        boolean standByAllowed = AodService.isStandByEnabled(this);
        boolean shouldBeStandBy = forceStandByPreview || (standByAllowed && isCharging && isLandscape);
        int orientation = getResources().getConfiguration().orientation;
        boolean wrongOrientation = shouldBeStandBy
                ? orientation != Configuration.ORIENTATION_LANDSCAPE
                : orientation == Configuration.ORIENTATION_LANDSCAPE;
        if (shouldBeStandBy != requestedLandscape || wrongOrientation) {
            requestedLandscape = shouldBeStandBy;
            setRequestedOrientation(shouldBeStandBy
                    ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        }
        if (shouldBeStandBy != isStandBy) {
            isStandBy = shouldBeStandBy;
            applyModeSwitch();
        }
    }

    private void applyModeSwitch() {
        final View incoming = isStandBy ? standByContent : portraitContent;
        final View outgoing = isStandBy ? portraitContent : standByContent;
        if (isStandBy) {
            if (wallpaperScrim != null) wallpaperScrim.setVisibility(View.GONE);
            root.setBackgroundColor(Color.BLACK);
            portraitContent.setVisibility(View.VISIBLE);
            standByContent.setVisibility(View.VISIBLE);
            applyNightColors(isNightMode);
        } else {
            boolean showWall = AodService.isShowWallpaper(this);
            if (wallpaperScrim != null) wallpaperScrim.setVisibility(showWall ? View.VISIBLE : View.GONE);
            root.setBackgroundColor(showWall ? Color.TRANSPARENT : Color.BLACK);
            portraitContent.setVisibility(View.VISIBLE);
            standByContent.setVisibility(View.VISIBLE);
        }
        updateClocksAndWidgets();
        if (covered || faceDown) {
            incoming.setAlpha(0f);
            outgoing.setAlpha(0f);
        } else {
            incoming.animate().cancel();
            incoming.setAlpha(0f);
            incoming.setTranslationX(isStandBy ? dp(8) : -dp(8));
            incoming.setScaleX(0.99f);
            incoming.setScaleY(0.99f);
            incoming.animate().alpha(1f).translationX(0f).scaleX(1f).scaleY(1f)
                    .setInterpolator(IOS_EASE)
                    .setDuration(WAKE_TRANSITION_MS).start();
            outgoing.animate().cancel();
            outgoing.animate().alpha(0f).setInterpolator(IOS_EASE)
                    .setDuration(WAKE_TRANSITION_MS).withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            outgoing.setVisibility(View.GONE);
                            outgoing.setAlpha(1f);
                        }
                    }).start();
        }
    }

    private void hideSystemBars() {
        View decor = getWindow().getDecorView();
        if (decor == null) return;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = decor.getWindowInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            }
        }
        decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemBars();
            if (root != null) root.requestApplyInsets();
        }
    }

    private float lastPreferredHz = -1f;

    private void setBrightness(float value) {
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = value;
        // Adaptive OLED refresh rate: cap deep static AOD to 30Hz, keep full 120Hz when awake/animating
        float targetHz = (brightened || unlocking || value >= 0.25f) ? 0f : 30f;
        if (targetHz != lastPreferredHz) {
            lastPreferredHz = targetHz;
            lp.preferredRefreshRate = targetHz;
        }
        getWindow().setAttributes(lp);
    }

    private void preferLowestSupportedRefreshRate() {
        try {
            Display display = getWindowManager().getDefaultDisplay();
            Display.Mode[] modes = display.getSupportedModes();
            float lowest = Float.MAX_VALUE;
            for (Display.Mode mode : modes) lowest = Math.min(lowest, mode.getRefreshRate());
            if (lowest < Float.MAX_VALUE) {
                WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.preferredRefreshRate = lowest;
                getWindow().setAttributes(lp);
            }
        } catch (Exception ignored) {
        }
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    private void applySafeInsets(WindowInsets insets) {
        if (insets == null) return;
        updateStandByLayout();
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

        if (portraitContent != null) {
            int topPad = Math.max(dp(44), top + dp(14));
            if (AodService.isAutoAdaptEnabled(this) && !isLandscape) {
                float ratio = AodService.getDetectedClockTopRatio(this);
                if (ratio >= 0.04f && ratio <= 0.45f) {
                    int screenH = getResources().getDisplayMetrics().heightPixels;
                    int calibratedTop = (int) (screenH * ratio) - dp(42);
                    topPad = Math.max(top + dp(10), calibratedTop);
                }
            }
            portraitContent.setPadding(
                    Math.max(dp(22), left + dp(16)), topPad,
                    Math.max(dp(22), right + dp(16)),
                    Math.max(dp(14), bottom + dp(8)));
        }
        if (standByContent != null) {
            int baseX = standByCompact ? dp(16) : dp(28);
            int baseY = standByCompact ? dp(12) : dp(20);
            standByContent.setPadding(
                    Math.max(baseX, left + dp(20)),
                    Math.max(baseY, top + dp(12)),
                    Math.max(baseX, right + dp(20)),
                    Math.max(baseY, bottom + dp(12)));
        }

        int pillTop = Math.max(dp(24), top + dp(10));
        updatePillMargins(chargingPill, pillTop, left, right);
        updatePillMargins(toastPill, pillTop, left, right);
    }

    private void updatePillMargins(View pill, int top, int left, int right) {
        if (pill == null || !(pill.getLayoutParams() instanceof FrameLayout.LayoutParams)) return;
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) pill.getLayoutParams();
        int defaultMargin = pill == toastPill ? dp(24) : 0;
        int newLeft = defaultMargin + left;
        int newRight = defaultMargin + right;
        if (params.topMargin != top || params.leftMargin != newLeft || params.rightMargin != newRight) {
            params.topMargin = top;
            params.leftMargin = newLeft;
            params.rightMargin = newRight;
            pill.setLayoutParams(params);
        }
    }

    private void updateStandByLayout() {
        if (standByContent == null) return;
        boolean landscape = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        float density = getResources().getDisplayMetrics().density;
        int widthDp = (int) (getResources().getDisplayMetrics().widthPixels / density);
        int heightDp = (int) (getResources().getDisplayMetrics().heightPixels / density);
        int bucket = landscape && (widthDp < 700 || heightDp < 400) ? 1 : 0;
        if (bucket == standByLayoutBucket) return;
        standByLayoutBucket = bucket;
        standByCompact = bucket == 1;

        if (standByHour != null) standByHour.setTextSize(TypedValue.COMPLEX_UNIT_SP, standByCompact ? 72 : 92);
        if (standByMin != null) standByMin.setTextSize(TypedValue.COMPLEX_UNIT_SP, standByCompact ? 72 : 92);
        if (standByClockWide != null) standByClockWide.setTextSize(TypedValue.COMPLEX_UNIT_SP, standByCompact ? 72 : 90);
        if (standByClockWideSec != null) standByClockWideSec.setTextSize(TypedValue.COMPLEX_UNIT_SP, standByCompact ? 16 : 18);
        if (analogClock != null && analogClock.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) analogClock.getLayoutParams();
            int size = standByCompact ? dp(190) : dp(260);
            if (params.width != size || params.height != size) {
                params.width = size;
                params.height = size;
                analogClock.setLayoutParams(params);
            }
        }
        if (miniMonthView != null && miniMonthView.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) miniMonthView.getLayoutParams();
            int width = standByCompact ? dp(108) : dp(146);
            int height = standByCompact ? dp(88) : dp(120);
            if (params.width != width || params.height != height) {
                params.width = width;
                params.height = height;
                miniMonthView.setLayoutParams(params);
            }
        }
        if (calCard != null) {
            int horizontal = standByCompact ? dp(14) : dp(24);
            int vertical = standByCompact ? dp(10) : dp(14);
            calCard.setPadding(horizontal, vertical, standByCompact ? dp(12) : dp(20), vertical);
        }
        if (statusCard != null) {
            int padding = standByCompact ? dp(14) : dp(24);
            int vertical = standByCompact ? dp(10) : dp(14);
            statusCard.setPadding(padding, vertical, padding, vertical);
        }
        if (standByAltCard != null) {
            int padding = standByCompact ? dp(14) : dp(22);
            int vertical = standByCompact ? dp(10) : dp(14);
            standByAltCard.setPadding(padding, vertical, padding, vertical);
        }
    }

    private void addWallpaper(FrameLayout parent) {
        wallpaperScrim = new View(this);
        // Pure neutral OLED black scrim (no muddy wallpaper tinting)
        GradientDrawable scrimDrawable = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x96000000, 0xB4000000, 0xDA000000});
        wallpaperScrim.setBackground(scrimDrawable);
        wallpaperScrim.setAlpha(1f);
        parent.addView(wallpaperScrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private float getAodScrimAlpha() {
        int lvl = AodService.getDimLevel(this);
        if (lvl == 0) return 1.0f;      // Очень темно
        if (lvl == 2) return 0.72f;     // Светлее
        return 0.90f;                   // Баланс
    }

    private float getAodBrightness() {
        int lvl = AodService.getDimLevel(this);
        if (lvl == 0) return 0.03f;
        if (lvl == 2) return 0.11f;
        return DIM;
    }

    private static final PathInterpolator IOS_EASE = new PathInterpolator(0.22f, 1f, 0.36f, 1f);

    private void applyWallpaperMood(boolean bright) {
        long dur = bright ? WAKE_TRANSITION_MS : 900L;
        if (wallpaperScrim != null) {
            wallpaperScrim.animate().cancel();
            wallpaperScrim.animate().alpha(bright ? 0.22f : getAodScrimAlpha())
                    .setInterpolator(IOS_EASE)
                    .setDuration(dur).start();
        }
        // Smooth iOS 16–18 Lock Screen <-> AOD layer dimming (zero pixel jump)
        if (!isStandBy) {
            if (portraitClock != null) {
                portraitClock.animate().cancel();
                portraitClock.animate()
                        .alpha(bright ? 1f : 0.74f)
                        .setInterpolator(IOS_EASE)
                        .setDuration(dur).start();
            }
            if (portraitDate != null) {
                portraitDate.animate().cancel();
                portraitDate.animate().alpha(bright ? 1f : 0.72f)
                        .setInterpolator(IOS_EASE)
                        .setDuration(dur).start();
            }
            if (portraitWidgetsRow != null && portraitWidgetsRow.getVisibility() == View.VISIBLE) {
                portraitWidgetsRow.animate().cancel();
                portraitWidgetsRow.animate().alpha(bright ? 1f : 0.58f)
                        .setInterpolator(IOS_EASE)
                        .setDuration(dur).start();
            }
            if (portraitShortcutsRow != null) {
                portraitShortcutsRow.animate().cancel();
                portraitShortcutsRow.animate().alpha(bright ? 1f : 0.36f)
                        .setInterpolator(IOS_EASE)
                        .setDuration(dur).start();
            }
        }
    }

    private void updateStandByDots() {
        for (int i = 0; i < 3; i++) {
            if (standByDots[i] == null) continue;
            GradientDrawable dg = new GradientDrawable();
            dg.setShape(GradientDrawable.OVAL);
            int active = isNightMode && AodService.isNightModeEnabled(this) ? 0xFFFF3B30 : 0xE6FFFFFF;
            int inactive = isNightMode && AodService.isNightModeEnabled(this) ? 0x4DFF3B30 : 0x44FFFFFF;
            dg.setColor(i == standByClockStyle ? active : inactive);
            standByDots[i].setBackground(dg);
            standByDots[i].animate().scaleX(i == standByClockStyle ? 1.25f : 1f)
                    .scaleY(i == standByClockStyle ? 1.25f : 1f).setDuration(180).start();
        }
    }

    private void showChargingDynamicPill() {
        if (chargingPill == null || chargingPillText == null) return;
        handler.removeCallbacks(hideChargingPill);
        handler.removeCallbacks(hideToastPill);
        if (toastPill != null) toastPill.setVisibility(View.GONE);
        // Two-beat iOS charging haptic ritual
        chargingPill.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (chargingPill != null && !isFinishing()) {
                    chargingPill.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                }
            }
        }, 110L);

        chargingPillText.setText("Зарядка · " + batteryPct + "%");
        chargingPill.setVisibility(View.VISIBLE);
        chargingPill.setAlpha(0f);
        chargingPill.setScaleX(0.75f);
        chargingPill.setScaleY(0.75f);
        chargingPill.setTranslationY(-dp(18));
        chargingPill.animate().alpha(1f).scaleX(1.04f).scaleY(1.04f).translationY(0f)
                .setInterpolator(IOS_EASE)
                .setDuration(320L)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (chargingPill != null) {
                            chargingPill.animate().scaleX(1f).scaleY(1f)
                                    .setDuration(180L).setInterpolator(IOS_EASE).start();
                        }
                    }
                }).start();
        handler.postDelayed(hideChargingPill, 3200L);
    }

    private void showNotificationToastPill(NotifService.Item item) {
        if (toastPill == null || item == null) return;
        handler.removeCallbacks(hideToastPill);
        String label = !TextUtils.isEmpty(item.app) ? item.app : "Уведомление";
        String initial = label.length() > 0 ? label.substring(0, 1).toUpperCase(Locale.getDefault()) : "•";
        boolean showContent = AodService.isNotificationContentVisible(this) && !item.isPrivate;
        String title = showContent && !TextUtils.isEmpty(item.title) ? item.title : label;
        String body = showContent && !TextUtils.isEmpty(item.text) ? item.text
                : (item.isPrivate ? "Скрытое содержимое" : "Новое уведомление");

        toastPillBadge.setText(initial);
        toastPillTitle.setText(title);
        toastPillBody.setText(body);
        boolean nightToast = isStandBy && isNightMode && AodService.isNightModeEnabled(this);
        GradientDrawable tBg = new GradientDrawable();
        tBg.setColor(nightToast ? 0xE8160000 : 0xE81C1C1E);
        tBg.setCornerRadius(dp(24));
        tBg.setStroke(dp(1), nightToast ? 0x44FF3B30 : 0x26FFFFFF);
        toastPill.setBackground(tBg);
        GradientDrawable bBg = new GradientDrawable();
        bBg.setShape(GradientDrawable.OVAL);
        bBg.setColor(nightToast ? 0xFFFF3B30 : 0xFF0A84FF);
        toastPillBadge.setBackground(bBg);
        toastPillBadge.setTextColor(nightToast ? 0xFF1A0000 : 0xFFFFFFFF);
        toastPillTitle.setTextColor(nightToast ? 0xFFFF3B30 : 0xFFF2F2F7);
        toastPillBody.setTextColor(nightToast ? 0xB3FF3B30 : 0xB3EBEBF5);
        toastPill.setVisibility(View.VISIBLE);
        toastPill.setAlpha(0f);
        toastPill.setScaleX(0.84f);
        toastPill.setScaleY(0.84f);
        toastPill.setTranslationX(0f);
        toastPill.setTranslationY(-dp(18));
        toastPill.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        toastPill.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                .setInterpolator(IOS_EASE)
                .setDuration(320L).withLayer().start();
        handler.postDelayed(hideToastPill, 3500L);
    }

    private void applyWallpaperBlur() {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                boolean blurOn = !isStandBy && AodService.isShowWallpaper(this) && AodService.isBlurEnabled(this);
                getWindow().setBackgroundBlurRadius(blurOn ? dp(22) : 0);
            } catch (Exception ignored) {
            }
        }
    }

    private void applyMagicOsClockStyle() {
        Typeface clockTf = Typeface.create("sans-serif", Typeface.NORMAL);
        if (portraitClock != null) {
            portraitClock.setTypeface(clockTf);
            portraitClock.setTextColor(0xFFF2F2F7);
            portraitClock.setScaleX(1f);
            portraitClock.setScaleY(1f);
            portraitClock.setLetterSpacing(0f);
            float heightRatio = AodService.getDetectedClockHeightRatio(this);
            if (heightRatio >= 0.06f && heightRatio <= 0.35f) {
                float textHeight = getResources().getDisplayMetrics().heightPixels * heightRatio;
                portraitClock.setTextSize(TypedValue.COMPLEX_UNIT_PX, textHeight);
            } else {
                portraitClock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 78);
            }
        }
        if (portraitDate != null) portraitDate.setTextColor(0xD9FFFFFF);
        if (standByHour != null) standByHour.setTypeface(clockTf);
        if (standByMin != null) standByMin.setTypeface(clockTf);
        if (standByClockWide != null) standByClockWide.setTypeface(clockTf);
        if (portraitWidgetsRow != null) portraitWidgetsRow.setVisibility(View.GONE);
        applyWallpaperBlur();
    }

    private void buildUi() {
        root = new ClickFrameLayout(this);
        root.setBackgroundColor(Color.TRANSPARENT);
        addWallpaper(root);

        buildPortraitUi();
        buildStandByUi();
        updateStandByLayout();

        setContentView(root);
        hideSystemBars();
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                applySafeInsets(insets);
                return insets;
            }
        });
        root.requestApplyInsets();
        root.setAlpha(0f);
        root.post(new Runnable() {
            @Override
            public void run() {
                root.animate().alpha(1f).setDuration(380L).start();
            }
        });

        final GestureDetector gestures = new GestureDetector(this,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDown(MotionEvent e) { return true; }

                    @Override
                    public boolean onSingleTapUp(MotionEvent e) {
                        brighten();
                        return true;
                    }

                    @Override
                    public boolean onDoubleTap(MotionEvent e) {
                        if (brightened) {
                            brightened = false;
                            raisedBright = false;
                            handler.removeCallbacks(dimAgain);
                            root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                            animateBrightness(getAodBrightness(), 280L);
                            applyWallpaperMood(false);
                        } else {
                            dismiss();
                        }
                        return true;
                    }

                    @Override
                    public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                        if (e1 == null || e2 == null) return false;
                        float dx = e2.getX() - e1.getX();
                        float dy = e2.getY() - e1.getY();
                        if (isStandBy && Math.abs(dx) > dp(55) && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                            int dir = dx < 0 ? 1 : 2; // swipe left -> next, swipe right -> prev
                            root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                            standByClockStyle = (standByClockStyle + dir) % 3;
                            AodService.setStandByStyle(AodActivity.this, standByClockStyle);
                            applyStandByClockStyle();
                            updateClocksAndWidgets();
                            handler.removeCallbacks(tick);
                            handler.postDelayed(tick, nextTickDelay());
                            brighten();
                            return true;
                        }
                        if (dy < -dp(55)) {
                            unlockSeamlessly();
                            return true;
                        }
                        if (dy > dp(60)) {
                            dismiss();
                            return true;
                        }
                        return false;
                    }
                });

        // Dynamic Island / Halo charging pill
        chargingPill = new LinearLayout(this);
        chargingPill.setOrientation(LinearLayout.HORIZONTAL);
        chargingPill.setGravity(Gravity.CENTER);
        chargingPill.setPadding(dp(18), dp(9), dp(18), dp(9));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor(0xE60B0B0D);
        pillBg.setCornerRadius(dp(24));
        pillBg.setStroke(dp(1.5f), 0xFF30D158);
        chargingPill.setBackground(pillBg);
        chargingPill.setVisibility(View.GONE);
        View chargeDot = new View(this);
        GradientDrawable cdBg = new GradientDrawable();
        cdBg.setShape(GradientDrawable.OVAL);
        cdBg.setColor(0xFF30D158);
        chargeDot.setBackground(cdBg);
        LinearLayout.LayoutParams cdLp = new LinearLayout.LayoutParams(dp(8), dp(8));
        cdLp.rightMargin = dp(9);
        chargingPill.addView(chargeDot, cdLp);

        chargingPillText = new TextView(this);
        chargingPillText.setTextColor(0xFFF2F2F7);
        chargingPillText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        chargingPillText.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        chargingPillText.setFontFeatureSettings("tnum");
        chargingPill.addView(chargingPillText);
        FrameLayout.LayoutParams cpLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        cpLp.topMargin = dp(24);
        root.addView(chargingPill, cpLp);

        toastPill = new ClickLinearLayout(this);
        toastPill.setContentDescription("Уведомление");
        toastPill.setOrientation(LinearLayout.HORIZONTAL);
        toastPill.setGravity(Gravity.CENTER_VERTICAL);
        toastPill.setPadding(dp(12), dp(8), dp(16), dp(8));
        GradientDrawable toastBg = new GradientDrawable();
        toastBg.setColor(0xE81C1C1E);
        toastBg.setCornerRadius(dp(24));
        toastBg.setStroke(dp(1), 0x26FFFFFF);
        toastPill.setBackground(toastBg);
        toastPill.setVisibility(View.GONE);

        toastPillBadge = new TextView(this);
        toastPillBadge.setTextColor(0xFFFFFFFF);
        toastPillBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        toastPillBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        toastPillBadge.setGravity(Gravity.CENTER);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setShape(GradientDrawable.OVAL);
        badgeBg.setColor(0xFF0A84FF);
        toastPillBadge.setBackground(badgeBg);
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(dp(26), dp(26));
        tbLp.rightMargin = dp(10);
        toastPill.addView(toastPillBadge, tbLp);

        LinearLayout toastTextCol = new LinearLayout(this);
        toastTextCol.setOrientation(LinearLayout.VERTICAL);
        toastPillTitle = new TextView(this);
        toastPillTitle.setTextColor(0xFFF2F2F7);
        toastPillTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        toastPillTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        toastPillTitle.setMaxLines(1);
        toastPillTitle.setEllipsize(TextUtils.TruncateAt.END);
        toastTextCol.addView(toastPillTitle);

        toastPillBody = new TextView(this);
        toastPillBody.setTextColor(0xB3EBEBF5);
        toastPillBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        toastPillBody.setMaxLines(1);
        toastPillBody.setEllipsize(TextUtils.TruncateAt.END);
        toastTextCol.addView(toastPillBody);

        toastPill.addView(toastTextCol, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        toastPill.setOnTouchListener(new View.OnTouchListener() {
            float downX = 0f;
            float downY = 0f;
            boolean swiped = false;
            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                int act = ev.getActionMasked();
                if (act == MotionEvent.ACTION_DOWN) {
                    downX = ev.getX();
                    downY = ev.getY();
                    swiped = false;
                    return true;
                } else if (act == MotionEvent.ACTION_MOVE) {
                    float dx = ev.getX() - downX;
                    float dy = ev.getY() - downY;
                    if (dy < -dp(14) || Math.abs(dx) > dp(28)) {
                        swiped = true;
                        handler.removeCallbacks(hideToastPill);
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        v.animate().alpha(0f)
                                .translationY(dy < -dp(14) ? -dp(36) : 0f)
                                .translationX(Math.abs(dx) > dp(28) ? (dx > 0 ? dp(140) : -dp(140)) : 0f)
                                .setDuration(180L).setInterpolator(IOS_EASE).withLayer()
                                .withEndAction(new Runnable() {
                                    @Override public void run() {
                                        if (toastPill != null) {
                                            toastPill.setVisibility(View.GONE);
                                            toastPill.setTranslationX(0f);
                                            toastPill.setTranslationY(0f);
                                        }
                                    }
                                }).start();
                        return true;
                    }
                } else if (act == MotionEvent.ACTION_UP && !swiped) {
                    v.performClick();
                    handler.removeCallbacks(hideToastPill);
                    hideToastPill.run();
                    brighten();
                    return true;
                }
                return true;
            }
        });
        FrameLayout.LayoutParams tpLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        tpLp.topMargin = dp(24);
        tpLp.leftMargin = dp(24);
        tpLp.rightMargin = dp(24);
        root.addView(toastPill, tpLp);

        root.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                boolean handled = gestures.onTouchEvent(event);
                if (event.getActionMasked() == MotionEvent.ACTION_UP) v.performClick();
                return handled;
            }
        });
    }

    /** Sleek iOS 16–18 Portrait Lock Screen / AOD layout. */
    private void buildPortraitUi() {
        portraitContent = new LinearLayout(this);
        portraitContent.setOrientation(LinearLayout.VERTICAL);
        portraitContent.setGravity(Gravity.CENTER_HORIZONTAL);
        portraitContent.setPadding(dp(22), dp(52), dp(22), dp(14));

        // Top lock icon (compact, closer to top cutout area)
        LockIcon lock = new LockIcon(this);
        portraitContent.addView(lock, new LinearLayout.LayoutParams(dp(13), dp(18)));

        // Date (clean, soft shadow for wallpaper legibility)
        portraitDate = new TextView(this);
        portraitDate.setTextColor(0xE0FFFFFF);
        portraitDate.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        portraitDate.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        portraitDate.setLetterSpacing(0.01f);
        portraitDate.setGravity(Gravity.CENTER);
        portraitDate.setShadowLayer(6f, 0f, 1f, 0x66000000);
        LinearLayout.LayoutParams dateLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dateLp.topMargin = dp(20);
        portraitContent.addView(portraitDate, dateLp);

        // Dominant iOS Lock Screen clock
        portraitClock = new TextView(this);
        portraitClock.setTextColor(0xF5FFFFFF);
        portraitClock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 118);
        portraitClock.setScaleX(1f);
        portraitClock.setScaleY(1f);
        portraitClock.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        portraitClock.setFontFeatureSettings("tnum");
        portraitClock.setLetterSpacing(-0.04f);
        portraitClock.setIncludeFontPadding(false);
        portraitClock.setGravity(Gravity.CENTER);
        portraitClock.setShadowLayer(12f, 0f, 2f, 0x55000000);
        LinearLayout.LayoutParams clockLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clockLp.topMargin = dp(8);
        portraitContent.addView(portraitClock, clockLp);

        // Sleek inline iOS Lock Screen widget strip (no heavy chunky gray boxes)
        LinearLayout widgetsRow = new LinearLayout(this);
        portraitWidgetsRow = widgetsRow;
        widgetsRow.setOrientation(LinearLayout.HORIZONTAL);
        widgetsRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams widgetsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        widgetsLp.topMargin = dp(20);

        // 1) Alarm compact pill
        widgetsRow.addView(buildAlarmPill(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(54)));
        widgetsRow.addView(new Space(this), new LinearLayout.LayoutParams(dp(12), dp(1)));
        // 2) Circular Battery Ring (iOS signature Lock Screen widget)
        widgetsRow.addView(buildBatteryRingWidget(), new LinearLayout.LayoutParams(dp(54), dp(54)));
        widgetsRow.addView(new Space(this), new LinearLayout.LayoutParams(dp(12), dp(1)));
        // 3) Mini Month/Day chip (no redundant weekday!)
        widgetsRow.addView(buildMiniDateChip(), new LinearLayout.LayoutParams(dp(54), dp(54)));

        portraitContent.addView(widgetsRow, widgetsLp);

        // Push Now Playing & Notifications comfortably into the lower thumb zone (iOS 16+)
        portraitContent.addView(new Space(this), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        mediaBox = new LinearLayout(this);
        mediaBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mediaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mediaLp.bottomMargin = dp(8);
        portraitContent.addView(mediaBox, mediaLp);

        notifBox = new LinearLayout(this);
        notifBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams notifLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        notifLp.bottomMargin = dp(18);
        portraitContent.addView(notifBox, notifLp);

        // Bottom ergonomic shortcuts (higher off screen edge, subtle press scale)
        LinearLayout shortcuts = new LinearLayout(this);
        portraitShortcutsRow = shortcuts;
        shortcuts.setOrientation(LinearLayout.HORIZONTAL);
        shortcuts.setGravity(Gravity.CENTER_VERTICAL);
        shortcuts.addView(circleButton(true));
        shortcuts.addView(new Space(this), new LinearLayout.LayoutParams(0, 0, 1f));
        shortcuts.addView(circleButton(false));
        LinearLayout.LayoutParams shortLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        shortLp.leftMargin = dp(24);
        shortLp.rightMargin = dp(24);
        shortLp.bottomMargin = dp(18);
        portraitContent.addView(shortcuts, shortLp);
        applyMagicOsClockStyle();

        // Subtle iOS Home Indicator bar
        View homeBar = new View(this);
        homeBar.setBackground(glassBackground(0x55FFFFFF, 3, false));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(dp(134), dp(4));
        barLp.gravity = Gravity.CENTER_HORIZONTAL;
        homeBar.setVisibility(View.GONE);
        portraitContent.addView(homeBar, barLp);

        root.addView(portraitContent, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private GradientDrawable glassBackground(int color, int radiusDp, boolean withStroke) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radiusDp));
        if (withStroke) bg.setStroke(dp(1), 0x1EFFFFFF);
        return bg;
    }

    private LinearLayout buildAlarmPill() {
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(14), dp(0), dp(16), dp(0));
        pill.setBackground(glassBackground(0x1CFFFFFF, 30, true));

        Glyph bell = new Glyph(this, Glyph.BELL);
        bell.setColor(0xD9FFFFFF);
        pill.addView(bell, new LinearLayout.LayoutParams(dp(15), dp(15)));

        portraitAlarmValue = new TextView(this);
        portraitAlarmValue.setText("—");
        portraitAlarmValue.setTextColor(0xE6FFFFFF);
        portraitAlarmValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        portraitAlarmValue.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        portraitAlarmValue.setFontFeatureSettings("tnum");
        portraitAlarmValue.setSingleLine(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(7);
        pill.addView(portraitAlarmValue, lp);

        LinearLayout.LayoutParams wrapLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(54));
        pill.setLayoutParams(wrapLp);
        return pill;
    }

    private View buildBatteryRingWidget() {
        portraitBatteryRing = new BatteryRingView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(54), dp(54));
        portraitBatteryRing.setLayoutParams(lp);
        return portraitBatteryRing;
    }

    private LinearLayout buildMiniDateChip() {
        LinearLayout chip = new LinearLayout(this);
        chip.setOrientation(LinearLayout.VERTICAL);
        chip.setGravity(Gravity.CENTER);
        chip.setBackground(glassBackground(0x1CFFFFFF, 27, true));

        portraitCalMonthShort = new TextView(this);
        portraitCalMonthShort.setTextColor(0xFFFF453A);
        portraitCalMonthShort.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        portraitCalMonthShort.setLetterSpacing(0.06f);
        portraitCalMonthShort.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        portraitCalMonthShort.setIncludeFontPadding(false);
        portraitCalMonthShort.setGravity(Gravity.CENTER);
        chip.addView(portraitCalMonthShort, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        portraitCalDay = new TextView(this);
        portraitCalDay.setText("—");
        portraitCalDay.setTextColor(0xEBFFFFFF);
        portraitCalDay.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        portraitCalDay.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        portraitCalDay.setFontFeatureSettings("tnum");
        portraitCalDay.setIncludeFontPadding(false);
        portraitCalDay.setGravity(Gravity.CENTER);
        chip.addView(portraitCalDay, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        chip.setLayoutParams(new LinearLayout.LayoutParams(dp(54), dp(54)));
        return chip;
    }

    private FrameLayout circleButton(final boolean flash) {
        final ClickFrameLayout wrap = new ClickFrameLayout(this);
        final GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0x22FFFFFF);
        bg.setStroke(dp(1), 0x1AFFFFFF);
        wrap.setBackground(bg);
        wrap.setContentDescription(flash ? "Фонарик" : "Камера");

        Glyph glyph = new Glyph(this, flash ? Glyph.FLASH : Glyph.CAMERA);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(dp(24), dp(24));
        glp.gravity = Gravity.CENTER;
        wrap.addView(glyph, glp);

        final boolean[] triggered = new boolean[] { false };
        final boolean[] cancelled = new boolean[] { false };
        final Runnable holdAction = new Runnable() {
            @Override
            public void run() {
                triggered[0] = true;
                wrap.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                wrap.animate().cancel();
                wrap.animate().scaleX(1.06f).scaleY(1.06f).setDuration(110L)
                        .setInterpolator(IOS_EASE)
                        .withEndAction(new Runnable() {
                            @Override
                            public void run() {
                                wrap.animate().scaleX(1f).scaleY(1f).setDuration(150L)
                                        .setInterpolator(IOS_EASE).start();
                            }
                        }).start();
                brighten();
                if (flash) onFlashlight();
                else openCamera();
            }
        };

        wrap.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                holdAction.run();
            }
        });
        wrap.setOnTouchListener(new View.OnTouchListener() {
            float downX;
            float downY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                int act = event.getActionMasked();
                if (act == MotionEvent.ACTION_DOWN) {
                    downX = event.getX();
                    downY = event.getY();
                    triggered[0] = false;
                    cancelled[0] = false;
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    v.animate().cancel();
                    v.animate().scaleX(0.90f).scaleY(0.90f).setDuration(120L)
                            .setInterpolator(IOS_EASE).start();
                    if (!flash || !torchOn) bg.setStroke(dp(2), 0x55FFFFFF);
                    handler.removeCallbacks(holdAction);
                    handler.postDelayed(holdAction, 280L);
                    return true;
                } else if (act == MotionEvent.ACTION_MOVE) {
                    float dx = event.getX() - downX;
                    float dy = event.getY() - downY;
                    if (Math.abs(dx) > dp(12) || Math.abs(dy) > dp(12)) {
                        cancelled[0] = true;
                        handler.removeCallbacks(holdAction);
                        v.animate().cancel();
                        v.animate().scaleX(1f).scaleY(1f).setDuration(120L)
                                .setInterpolator(IOS_EASE).start();
                    }
                    return true;
                } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                    handler.removeCallbacks(holdAction);
                    if (!flash || !torchOn) bg.setStroke(dp(1), 0x1AFFFFFF);
                    if (act == MotionEvent.ACTION_UP && !triggered[0] && !cancelled[0]) {
                        v.performClick();
                    } else {
                        cancelled[0] = true;
                        v.animate().cancel();
                        v.animate().scaleX(1f).scaleY(1f).setDuration(160L)
                                .setInterpolator(IOS_EASE).start();
                    }
                    return true;
                }
                return true;
            }
        });

        wrap.setLayoutParams(new LinearLayout.LayoutParams(dp(54), dp(54)));
        if (flash) {
            flashlightBg = bg;
            flashlightGlyph = glyph;
        }
        return wrap;
    }

    private void buildStandByUi() {
        standByContent = new LinearLayout(this);
        standByContent.setOrientation(LinearLayout.HORIZONTAL);
        standByContent.setGravity(Gravity.CENTER);
        standByContent.setPadding(dp(28), dp(20), dp(28), dp(20));
        standByContent.setWeightSum(2f);
        standByContent.setVisibility(View.GONE);

        clockWidgetBox = new LinearLayout(this);
        clockWidgetBox.setOrientation(LinearLayout.VERTICAL);
        clockWidgetBox.setGravity(Gravity.CENTER);
        clockWidgetBox.setPadding(dp(12), dp(12), dp(12), dp(12));

        stackedClockBox = new LinearLayout(this);
        stackedClockBox.setOrientation(LinearLayout.VERTICAL);
        stackedClockBox.setGravity(Gravity.CENTER);

        standByHour = new TextView(this);
        standByHour.setTextColor(0xF2FFFFFF);
        standByHour.setTextSize(TypedValue.COMPLEX_UNIT_SP, 92);
        standByHour.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        standByHour.setFontFeatureSettings("tnum");
        standByHour.setLetterSpacing(-0.04f);
        standByHour.setIncludeFontPadding(false);
        standByHour.setGravity(Gravity.CENTER);
        stackedClockBox.addView(standByHour);

        standByMin = new TextView(this);
        standByMin.setTextColor(0xF2FFFFFF);
        standByMin.setTextSize(TypedValue.COMPLEX_UNIT_SP, 92);
        standByMin.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        standByMin.setFontFeatureSettings("tnum");
        standByMin.setLetterSpacing(-0.04f);
        standByMin.setIncludeFontPadding(false);
        standByMin.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams minLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        minLp.topMargin = -dp(14);
        stackedClockBox.addView(standByMin, minLp);
        clockWidgetBox.addView(stackedClockBox);

        analogClock = new AnalogClockView(this);
        analogClock.setVisibility(View.GONE);
        clockWidgetBox.addView(analogClock, new LinearLayout.LayoutParams(dp(260), dp(260)));

        wideClockBox = new LinearLayout(this);
        wideClockBox.setOrientation(LinearLayout.VERTICAL);
        wideClockBox.setGravity(Gravity.CENTER);
        wideClockBox.setVisibility(View.GONE);

        standByClockWideDate = new TextView(this);
        standByClockWideDate.setTextColor(0xB3FFFFFF);
        standByClockWideDate.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        standByClockWideDate.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        standByClockWideDate.setLetterSpacing(0.08f);
        standByClockWideDate.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams wideDateLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wideDateLp.bottomMargin = dp(6);
        wideClockBox.addView(standByClockWideDate, wideDateLp);

        standByClockWide = new TextView(this);
        standByClockWide.setTextColor(0xF2FFFFFF);
        standByClockWide.setTextSize(TypedValue.COMPLEX_UNIT_SP, 90);
        standByClockWide.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        standByClockWide.setFontFeatureSettings("tnum");
        standByClockWide.setLetterSpacing(-0.04f);
        standByClockWide.setIncludeFontPadding(false);
        standByClockWide.setGravity(Gravity.CENTER);
        wideClockBox.addView(standByClockWide);

        standByClockWideSec = new TextView(this);
        standByClockWideSec.setTextColor(0x8CFFFFFF);
        standByClockWideSec.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        standByClockWideSec.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        standByClockWideSec.setFontFeatureSettings("tnum");
        standByClockWideSec.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams wideSecLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wideSecLp.topMargin = dp(4);
        wideClockBox.addView(standByClockWideSec, wideSecLp);
        clockWidgetBox.addView(wideClockBox);

        standByDotsRow = new LinearLayout(this);
        standByDotsRow.setOrientation(LinearLayout.HORIZONTAL);
        standByDotsRow.setGravity(Gravity.CENTER);
        for (int i = 0; i < 3; i++) {
            View dot = new View(this);
            GradientDrawable dg = new GradientDrawable();
            dg.setShape(GradientDrawable.OVAL);
            dg.setColor(i == standByClockStyle ? 0xE6FFFFFF : 0x44FFFFFF);
            dot.setBackground(dg);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(6), dp(6));
            if (i > 0) dlp.leftMargin = dp(7);
            standByDotsRow.addView(dot, dlp);
            standByDots[i] = dot;
        }
        LinearLayout.LayoutParams drLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        drLp.topMargin = dp(18);
        clockWidgetBox.addView(standByDotsRow, drLp);

        clockWidgetBox.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                standByClockStyle = (standByClockStyle + 1) % 3;
                AodService.setStandByStyle(AodActivity.this, standByClockStyle);
                applyStandByClockStyle();
                updateClocksAndWidgets();
                handler.removeCallbacks(tick);
                handler.postDelayed(tick, nextTickDelay());
                brighten();
            }
        });

        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        leftLp.rightMargin = dp(14);
        standByContent.addView(clockWidgetBox, leftLp);

        LinearLayout rightColumn = new LinearLayout(this);
        rightColumn.setOrientation(LinearLayout.VERTICAL);
        rightColumn.setGravity(Gravity.CENTER);

        calCard = new LinearLayout(this);
        calCard.setOrientation(LinearLayout.HORIZONTAL);
        calCard.setGravity(Gravity.CENTER_VERTICAL);
        calCard.setPadding(dp(24), dp(14), dp(20), dp(14));
        calCard.setBackground(glassBackground(0x1CFFFFFF, 26, true));

        LinearLayout calTextCol = new LinearLayout(this);
        calTextCol.setOrientation(LinearLayout.VERTICAL);
        calTextCol.setGravity(Gravity.CENTER_VERTICAL);

        calMonth = new TextView(this);
        calMonth.setTextColor(0xFFFF453A);
        calMonth.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        calMonth.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        calMonth.setLetterSpacing(0.08f);
        calTextCol.addView(calMonth);

        calDay = new TextView(this);
        calDay.setTextColor(0xF2FFFFFF);
        calDay.setTextSize(TypedValue.COMPLEX_UNIT_SP, 64);
        calDay.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        calDay.setFontFeatureSettings("tnum");
        calDay.setIncludeFontPadding(false);
        LinearLayout.LayoutParams dayLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dayLp.topMargin = -dp(4);
        calTextCol.addView(calDay, dayLp);

        calDayOfWeek = new TextView(this);
        calDayOfWeek.setTextColor(0xB3FFFFFF);
        calDayOfWeek.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        calTextCol.addView(calDayOfWeek);

        calCard.addView(calTextCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        miniMonthView = new MiniMonthView(this);
        LinearLayout.LayoutParams mmLp = new LinearLayout.LayoutParams(dp(146), dp(120));
        mmLp.leftMargin = dp(8);
        calCard.addView(miniMonthView, mmLp);

        LinearLayout.LayoutParams calLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        calLp.bottomMargin = dp(12);
        rightColumn.addView(calCard, calLp);

        statusCard = new LinearLayout(this);
        statusCard.setOrientation(LinearLayout.HORIZONTAL);
        statusCard.setGravity(Gravity.CENTER_VERTICAL);
        statusCard.setPadding(dp(24), dp(14), dp(24), dp(14));
        statusCard.setBackground(glassBackground(0x1CFFFFFF, 26, true));

        LinearLayout statusTextCol = new LinearLayout(this);
        statusTextCol.setOrientation(LinearLayout.VERTICAL);
        statusTextCol.setGravity(Gravity.CENTER_VERTICAL);

        statusHeader = new TextView(this);
        statusHeader.setText("СТАТУС УСТРОЙСТВА");
        statusHeader.setTextColor(0x8CFFFFFF);
        statusHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        statusHeader.setLetterSpacing(0.08f);
        statusTextCol.addView(statusHeader);

        statusBattery = new TextView(this);
        statusBattery.setText("Батарея");
        statusBattery.setTextColor(0xF2FFFFFF);
        statusBattery.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        statusBattery.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        statusBattery.setFontFeatureSettings("tnum");
        LinearLayout.LayoutParams batLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        batLp.topMargin = dp(4);
        statusTextCol.addView(statusBattery, batLp);

        LinearLayout alarmRow = new LinearLayout(this);
        alarmRow.setOrientation(LinearLayout.HORIZONTAL);
        alarmRow.setGravity(Gravity.CENTER_VERTICAL);
        standByAlarmGlyph = new Glyph(this, Glyph.BELL);
        standByAlarmGlyph.setColor(0xB3FFFFFF);
        alarmRow.addView(standByAlarmGlyph, new LinearLayout.LayoutParams(dp(14), dp(14)));

        statusAlarm = new TextView(this);
        statusAlarm.setText("—");
        statusAlarm.setTextColor(0xB3FFFFFF);
        statusAlarm.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        statusAlarm.setFontFeatureSettings("tnum");
        LinearLayout.LayoutParams almTxtLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        almTxtLp.leftMargin = dp(6);
        alarmRow.addView(statusAlarm, almTxtLp);

        LinearLayout.LayoutParams almRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        almRowLp.topMargin = dp(6);
        statusTextCol.addView(alarmRow, almRowLp);

        statusNotifs = new TextView(this);
        statusNotifs.setTextColor(0x8CFFFFFF);
        statusNotifs.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        statusNotifs.setVisibility(View.GONE);
        LinearLayout.LayoutParams snLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        snLp.topMargin = dp(4);
        statusTextCol.addView(statusNotifs, snLp);

        statusCard.addView(statusTextCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        standByBatteryRing = new BatteryRingView(this);
        standByBatteryRing.setTextSizeSp(18f);
        standByBatteryRing.setStrokeWidthDp(6.0f);
        statusCard.addView(standByBatteryRing, new LinearLayout.LayoutParams(dp(78), dp(78)));

        rightColumn.addView(statusCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        standByAltCard = new LinearLayout(this);
        standByAltCard.setOrientation(LinearLayout.VERTICAL);
        standByAltCard.setGravity(Gravity.CENTER_VERTICAL);
        standByAltCard.setPadding(dp(22), dp(14), dp(22), dp(14));
        standByAltCard.setBackground(glassBackground(0x1CFFFFFF, 26, true));
        standByAltCard.setVisibility(View.GONE);
        rightColumn.addView(standByAltCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        statusCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                toggleStandByRightCard();
                brighten();
            }
        });
        standByAltCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                toggleStandByRightCard();
                brighten();
            }
        });

        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        rightLp.leftMargin = dp(14);
        standByContent.addView(rightColumn, rightLp);

        root.addView(standByContent, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void applyStandByClockStyle() {
        if (stackedClockBox != null) stackedClockBox.setVisibility(standByClockStyle == 0 ? View.VISIBLE : View.GONE);
        if (analogClock != null) analogClock.setVisibility(standByClockStyle == 1 ? View.VISIBLE : View.GONE);
        if (wideClockBox != null) wideClockBox.setVisibility(standByClockStyle == 2 ? View.VISIBLE : View.GONE);
        updateStandByDots();
    }

    private void toggleStandByRightCard() {
        if (statusCard == null || standByAltCard == null) return;
        standByRightAlt = !standByRightAlt;
        if (standByRightAlt) renderStandByAltCard();
        final View inView = standByRightAlt ? standByAltCard : statusCard;
        final View outView = standByRightAlt ? statusCard : standByAltCard;
        inView.setVisibility(View.VISIBLE);
        inView.setAlpha(0f);
        inView.setScaleX(0.96f);
        inView.setScaleY(0.96f);
        inView.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(240L).setInterpolator(IOS_EASE).start();
        outView.animate().alpha(0f).scaleX(0.96f).scaleY(0.96f)
                .setDuration(180L).setInterpolator(IOS_EASE)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        outView.setVisibility(View.GONE);
                        outView.setAlpha(1f);
                        outView.setScaleX(1f);
                        outView.setScaleY(1f);
                    }
                }).start();
    }

    private void renderStandByAltCard() {
        if (standByAltCard == null) return;
        standByAltCard.removeAllViews();
        boolean night = isNightMode && AodService.isNightModeEnabled(this);
        int mainColor = night ? 0xFFFF3B30 : 0xF2FFFFFF;
        int subColor = night ? 0xCCFF3B30 : 0xB3FFFFFF;
        int dimColor = night ? 0x99FF3B30 : 0x8CFFFFFF;

        NotifService.MediaInfo m = AodService.isShowMediaCard(this) ? NotifService.media : null;
        if (m != null) {
            TextView hdr = new TextView(this);
            hdr.setText("СЕЙЧАС ИГРАЕТ · СТАТУС ↻");
            hdr.setTextColor(dimColor);
            hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            hdr.setLetterSpacing(0.08f);
            standByAltCard.addView(hdr);

            TextView title = new TextView(this);
            title.setText(m.title);
            title.setTextColor(mainColor);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            title.setMaxLines(1);
            title.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tLp.topMargin = dp(4);
            standByAltCard.addView(title, tLp);

            if (!TextUtils.isEmpty(m.artist)) {
                TextView artist = new TextView(this);
                artist.setText(m.artist);
                artist.setTextColor(subColor);
                artist.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                artist.setMaxLines(1);
                artist.setEllipsize(TextUtils.TruncateAt.END);
                standByAltCard.addView(artist);
            }

            LinearLayout controls = new LinearLayout(this);
            controls.setOrientation(LinearLayout.HORIZONTAL);
            controls.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cLp.topMargin = dp(8);
            controls.addView(mediaGlyphButton(MediaGlyphView.PREV, new Runnable() {
                @Override public void run() { NotifService.skipPrev(); handler.postDelayed(new Runnable() { @Override public void run() { renderStandByAltCard(); } }, 250); }
            }));
            controls.addView(mediaGlyphButton(m.playing ? MediaGlyphView.PAUSE : MediaGlyphView.PLAY, new Runnable() {
                @Override public void run() { NotifService.togglePlayPause(); handler.postDelayed(new Runnable() { @Override public void run() { renderStandByAltCard(); } }, 250); }
            }));
            controls.addView(mediaGlyphButton(MediaGlyphView.NEXT, new Runnable() {
                @Override public void run() { NotifService.skipNext(); handler.postDelayed(new Runnable() { @Override public void run() { renderStandByAltCard(); } }, 250); }
            }));
            standByAltCard.addView(controls, cLp);
            return;
        }

        List<NotifService.Item> list = AodService.isShowNotifications(this) ? NotifService.items : null;
        if (list != null && !list.isEmpty()) {
            NotifService.Item item = list.get(0);
            boolean showContent = AodService.isNotificationContentVisible(this) && !item.isPrivate;
            TextView hdr = new TextView(this);
            hdr.setText((TextUtils.isEmpty(item.app) ? "УВЕДОМЛЕНИЕ" : item.app.toUpperCase(Locale.getDefault())) + " · СТАТУС ↻");
            hdr.setTextColor(dimColor);
            hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            hdr.setLetterSpacing(0.08f);
            standByAltCard.addView(hdr);

            TextView title = new TextView(this);
            title.setText(showContent && !TextUtils.isEmpty(item.title) ? item.title : (TextUtils.isEmpty(item.app) ? "Новое уведомление" : item.app));
            title.setTextColor(mainColor);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            title.setMaxLines(1);
            title.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tLp.topMargin = dp(4);
            standByAltCard.addView(title, tLp);

            TextView body = new TextView(this);
            body.setText(showContent && !TextUtils.isEmpty(item.text) ? item.text : (item.isPrivate ? "Скрытое содержимое" : "Нажмите, чтобы вернуться"));
            body.setTextColor(subColor);
            body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            body.setMaxLines(2);
            body.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bLp.topMargin = dp(2);
            standByAltCard.addView(body, bLp);
            return;
        }

        TextView hdr = new TextView(this);
        hdr.setText("МЕДИА И УВЕДОМЛЕНИЯ · СТАТУС ↻");
        hdr.setTextColor(dimColor);
        hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        hdr.setLetterSpacing(0.08f);
        standByAltCard.addView(hdr);

        TextView empty = new TextView(this);
        empty.setText("Нет активных событий");
        empty.setTextColor(subColor);
        empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        eLp.topMargin = dp(6);
        standByAltCard.addView(empty, eLp);
    }

    private void applyNightColors(boolean night) {
        if (!AodService.isNightModeEnabled(this)) night = false;
        int mainColor = night ? 0xFFFF3B30 : 0xF2FFFFFF;
        int subColor = night ? 0xCCFF3B30 : 0xB3FFFFFF;
        int dimColor = night ? 0x99FF3B30 : 0x8CFFFFFF;
        int cardColor = night ? 0x20FF3B30 : 0x1CFFFFFF;

        if (standByHour != null) standByHour.setTextColor(mainColor);
        if (standByMin != null) standByMin.setTextColor(mainColor);
        if (standByClockWide != null) standByClockWide.setTextColor(mainColor);
        if (standByClockWideDate != null) standByClockWideDate.setTextColor(subColor);
        if (standByClockWideSec != null) standByClockWideSec.setTextColor(dimColor);
        if (analogClock != null) analogClock.setNightMode(night);

        if (calMonth != null) calMonth.setTextColor(night ? 0xFFFF3B30 : 0xFFFF453A);
        if (calDay != null) calDay.setTextColor(mainColor);
        if (calDayOfWeek != null) calDayOfWeek.setTextColor(subColor);
        if (miniMonthView != null) miniMonthView.setNightMode(night);

        if (statusHeader != null) statusHeader.setTextColor(dimColor);
        if (statusBattery != null) statusBattery.setTextColor(mainColor);
        if (statusAlarm != null) statusAlarm.setTextColor(subColor);
        if (statusNotifs != null) statusNotifs.setTextColor(dimColor);
        if (standByAlarmGlyph != null) standByAlarmGlyph.setColor(subColor);
        if (standByBatteryRing != null) standByBatteryRing.setNightMode(night);

        if (calCard != null) {
            GradientDrawable d = new GradientDrawable();
            d.setColor(cardColor);
            d.setCornerRadius(dp(26));
            d.setStroke(dp(1), night ? 0x33FF3B30 : 0x1EFFFFFF);
            calCard.setBackground(d);
        }
        if (statusCard != null) {
            GradientDrawable d = new GradientDrawable();
            d.setColor(cardColor);
            d.setCornerRadius(dp(26));
            d.setStroke(dp(1), night ? 0x33FF3B30 : 0x1EFFFFFF);
            statusCard.setBackground(d);
        }
        if (standByAltCard != null) {
            GradientDrawable d = new GradientDrawable();
            d.setColor(cardColor);
            d.setCornerRadius(dp(26));
            d.setStroke(dp(1), night ? 0x33FF3B30 : 0x1EFFFFFF);
            standByAltCard.setBackground(d);
            if (standByRightAlt) renderStandByAltCard();
        }
        // True Red-Shift StandBy: monochrome deep-red hardware filter converts all icons & art
        if (standByContent != null) {
            if (night) {
                ColorMatrix redShift = new ColorMatrix(new float[] {
                        0.85f, 0.15f, 0.0f, 0f, 0f,
                        0f,    0f,    0f,    0f, 0f,
                        0f,    0f,    0f,    0f, 0f,
                        0f,    0f,    0f,    1f, 0f
                });
                Paint redPaint = new Paint();
                redPaint.setColorFilter(new ColorMatrixColorFilter(redShift));
                standByContent.setLayerType(View.LAYER_TYPE_HARDWARE, redPaint);
            } else {
                standByContent.setLayerType(View.LAYER_TYPE_NONE, null);
            }
        }
    }

    private void renderMediaCard() {
        if (mediaBox == null) return;
        mediaBox.removeAllViews();
        if (!AodService.isShowMediaCard(this) || NotifService.media == null) {
            mediaBox.setVisibility(View.GONE);
            return;
        }
        final NotifService.MediaInfo m = NotifService.media;
        mediaBox.setVisibility(View.VISIBLE);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(12), dp(10), dp(10), dp(10));
        card.setBackground(glassBackground(0x28FFFFFF, 22, true));

        ImageView art = new ImageView(this);
        int size = dp(42);
        if (m.art != null) art.setImageBitmap(m.art);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.setClipToOutline(true);
        art.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(10));
            }
        });
        if (m.art == null) art.setBackground(glassBackground(0x44FFFFFF, 10, false));
        LinearLayout.LayoutParams artLp = new LinearLayout.LayoutParams(size, size);
        artLp.rightMargin = dp(10);
        card.addView(art, artLp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText(m.title);
        title.setTextColor(0xF2FFFFFF);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(title);

        if (!TextUtils.isEmpty(m.artist)) {
            TextView artist = new TextView(this);
            artist.setText(m.artist);
            artist.setTextColor(0xB3FFFFFF);
            artist.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            artist.setMaxLines(1);
            artist.setEllipsize(TextUtils.TruncateAt.END);
            textCol.addView(artist);
        }

        if (m.durationMs > 0) {
            long pos = m.positionMs;
            if (m.playing && m.positionTimeElapsed > 0) {
                pos += Math.max(0L, SystemClock.elapsedRealtime() - m.positionTimeElapsed);
            }
            float frac = Math.max(0f, Math.min(1f, (float) pos / (float) m.durationMs));

            FrameLayout track = new FrameLayout(this);
            track.setBackground(glassBackground(0x33FFFFFF, 2, false));
            View fill = new View(this);
            fill.setBackground(glassBackground(0xEBFFFFFF, 2, false));
            FrameLayout.LayoutParams trackLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(3));
            LinearLayout.LayoutParams wrapTrackLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(2));
            wrapTrackLp.topMargin = dp(7);
            textCol.addView(track, wrapTrackLp);
            final FrameLayout tRef = track;
            final View fRef = fill;
            final float fracFinal = frac;
            track.addView(fill, new FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT));
            track.post(new Runnable() {
                @Override
                public void run() {
                    int w = tRef.getWidth();
                    if (w > 0) {
                        ViewGroup.LayoutParams flp = fRef.getLayoutParams();
                        flp.width = Math.max(dp(4), (int) (w * fracFinal));
                        fRef.setLayoutParams(flp);
                    }
                }
            });
        }
        card.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        card.addView(mediaGlyphButton(MediaGlyphView.PREV, new Runnable() { @Override public void run() { NotifService.skipPrev(); } }));
        card.addView(mediaGlyphButton(m.playing ? MediaGlyphView.PAUSE : MediaGlyphView.PLAY, new Runnable() { @Override public void run() { NotifService.togglePlayPause(); } }));
        card.addView(mediaGlyphButton(MediaGlyphView.NEXT, new Runnable() { @Override public void run() { NotifService.skipNext(); } }));

        mediaBox.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private View mediaGlyphButton(int kind, final Runnable action) {
        FrameLayout wrap = new FrameLayout(this);
        MediaGlyphView glyph = new MediaGlyphView(this, kind);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER);
        wrap.addView(glyph, glp);
        wrap.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                brighten();
                action.run();
                handler.postDelayed(new Runnable() {
                    @Override public void run() { renderMediaCard(); }
                }, 250);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(34), dp(36));
        wrap.setLayoutParams(lp);
        return wrap;
    }

    private void renderNotifications() {
        renderMediaCard();
        if (standByRightAlt) renderStandByAltCard();
        if (notifBox == null) return;
        notifBox.removeAllViews();

        if (!AodService.isShowNotifications(this)) {
            notifBox.setVisibility(View.GONE);
            if (statusNotifs != null) statusNotifs.setVisibility(View.GONE);
            return;
        }

        List<NotifService.Item> list = NotifService.items;
        if (list == null || list.isEmpty()) {
            notifBox.setVisibility(View.GONE);
            if (statusNotifs != null) statusNotifs.setVisibility(View.GONE);
            return;
        }

        int total = NotifService.totalCount > 0 ? NotifService.totalCount : list.size();
        if (statusNotifs != null) {
            statusNotifs.setVisibility(View.VISIBLE);
            statusNotifs.setText("Уведомлений: " + total);
        }

        long newestTime = list.get(0).time;
        if (lastNotifTimeMs > 0L && newestTime > lastNotifTimeMs && onScreen && !covered && !faceDown) {
            showNotificationToastPill(list.get(0));
            pulseOnNotification();
        }
        lastNotifTimeMs = Math.max(lastNotifTimeMs, newestTime);

        notifBox.setVisibility(View.VISIBLE);
        int maxShown = notifStackExpanded ? Math.min(4, list.size()) : 1;
        boolean doAnimate = animateNotifExpand;
        animateNotifExpand = false;
        for (int i = 0; i < maxShown; i++) {
            View card = notificationCard(list.get(i));
            notifBox.addView(card, notificationCardLp());
            if (doAnimate && i > 0) {
                card.setAlpha(0f);
                card.setTranslationY(-dp(12));
                card.setScaleX(0.96f);
                card.setScaleY(0.96f);
                card.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setStartDelay(i * 35L)
                        .setDuration(260L)
                        .setInterpolator(IOS_EASE)
                        .start();
            }
        }
        if (!notifStackExpanded && list.size() > 1) {
            View stackRim = new View(this);
            stackRim.setBackground(glassBackground(0x14FFFFFF, 14, true));
            LinearLayout.LayoutParams rimLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(10));
            rimLp.leftMargin = dp(14);
            rimLp.rightMargin = dp(14);
            rimLp.topMargin = -dp(5);
            stackRim.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    notifStackExpanded = true;
                    animateNotifExpand = true;
                    renderNotifications();
                    brighten();
                }
            });
            notifBox.addView(stackRim, rimLp);

            TextView more = new TextView(this);
            more.setText("Ещё " + (total - 1));
            more.setTextColor(0xA6FFFFFF);
            more.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            more.setGravity(Gravity.CENTER);
            more.setPadding(0, dp(5), 0, dp(2));
            more.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    notifStackExpanded = true;
                    animateNotifExpand = true;
                    renderNotifications();
                    brighten();
                }
            });
            notifBox.addView(more, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else if (notifStackExpanded && list.size() > 1) {
            TextView collapse = new TextView(this);
            collapse.setText("Свернуть");
            collapse.setTextColor(0xA6FFFFFF);
            collapse.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            collapse.setGravity(Gravity.CENTER);
            collapse.setPadding(0, dp(5), 0, dp(2));
            collapse.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    notifStackExpanded = false;
                    animateNotifExpand = false;
                    renderNotifications();
                    brighten();
                }
            });
            notifBox.addView(collapse, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private LinearLayout.LayoutParams notificationCardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        return lp;
    }

    private LinearLayout notificationCard(final NotifService.Item item) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(14), dp(10));
        row.setBackground(glassBackground(0x22FFFFFF, 22, true));

        int size = dp(36);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(size, size);
        iconLp.rightMargin = dp(12);
        if (item.icon != null) {
            ImageView icon = new ImageView(this);
            icon.setImageDrawable(item.icon);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            icon.setClipToOutline(true);
            icon.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(10));
                }
            });
            row.addView(icon, iconLp);
        } else {
            TextView mono = new TextView(this);
            String appLabel = TextUtils.isEmpty(item.app) ? "•" : item.app.substring(0, 1).toUpperCase(Locale.getDefault());
            mono.setText(appLabel);
            mono.setTextColor(0xF2FFFFFF);
            mono.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            mono.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            mono.setGravity(Gravity.CENTER);
            mono.setBackground(glassBackground(0x2EFFFFFF, 10, true));
            row.addView(mono, iconLp);
        }

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        String title = item.title == null ? "" : item.title;
        String body = item.text == null ? "" : item.text;
        String app = item.app == null ? "" : item.app;
        boolean showContent = AodService.isNotificationContentVisible(this) && !item.isPrivate;

        TextView titleView = new TextView(this);
        titleView.setText(!showContent || title.isEmpty() ? app : title);
        titleView.setTextColor(0xF2FFFFFF);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        titleView.setMaxLines(1);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(titleView);

        String sub = showContent
                ? (title.isEmpty() ? body : (body.isEmpty() ? app : body))
                : (item.isPrivate && AodService.isNotificationContentVisible(this) ? "Скрытое содержимое" : "");
        if (!sub.isEmpty()) {
            TextView bodyView = new TextView(this);
            bodyView.setText(sub);
            bodyView.setTextColor(0xB3FFFFFF);
            bodyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            bodyView.setMaxLines(1);
            bodyView.setEllipsize(TextUtils.TruncateAt.END);
            textCol.addView(bodyView);
        }
        row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (item.count > 1) {
            TextView badge = new TextView(this);
            badge.setText("+" + (item.count - 1));
            badge.setTextColor(0xF2FFFFFF);
            badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            badge.setPadding(dp(8), dp(3), dp(8), dp(3));
            badge.setBackground(glassBackground(0x30FFFFFF, 10, false));
            row.addView(badge);
        }

        if (item.contentIntent != null) {
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    openNotificationIntent(item.contentIntent);
                }
            });
        }
        return row;
    }

    private void burnInShift() {
        if (!AodService.isBurnInProtectionEnabled(this)) return;
        View target = isStandBy ? standByContent : portraitContent;
        if (target == null) return;
        long slot = System.currentTimeMillis() / 60000L;
        if (slot == lastBurnInShiftSlot) return;
        lastBurnInShiftSlot = slot;
        int position = (int) (slot % 9L);
        target.animate()
                .translationX((position % 3 - 1) * dp(2))
                .translationY((position / 3 - 1) * dp(2))
                .setDuration(800)
                .start();
    }

    private void pulseOnNotification() {
        if (covered || faceDown) return;
        boolean entering = !brightened;
        brightened = true;
        animateBrightness(BRIGHT, WAKE_TRANSITION_MS);
        applyWallpaperMood(true);
        if (entering) animateWakeTransition();
        handler.removeCallbacks(dimAgain);
        handler.postDelayed(dimAgain, 3500L);
    }

    private void brighten() {
        if (covered || faceDown) return;
        boolean enteringBrightMode = !brightened;
        brightened = true;
        animateBrightness(BRIGHT, WAKE_TRANSITION_MS);
        applyWallpaperMood(true);
        if (enteringBrightMode) animateWakeTransition();
        handler.removeCallbacks(dimAgain);
        handler.postDelayed(dimAgain, 7000);
    }

    private void animateWakeTransition() {
        if (!isStandBy) return;
        else if (standByClockStyle == 1) animateClockView(analogClock);
        else if (standByClockStyle == 2) { animateClockView(standByClockWide); animateClockView(standByClockWideSec); }
        else { animateClockView(standByHour); animateClockView(standByMin); }
    }

    private void animateClockView(View clock) {
        if (clock == null || clock.getVisibility() != View.VISIBLE) return;
        float restY = clock.getTranslationY();
        float targetScaleY = 1f;
        clock.animate().cancel();
        clock.setAlpha(0.84f);
        clock.setScaleX(0.975f);
        clock.setScaleY(targetScaleY * 0.975f);
        clock.setTranslationY(restY + dp(5));
        clock.animate().alpha(1f).translationY(restY).scaleX(1f).scaleY(targetScaleY)
                .setInterpolator(IOS_EASE)
                .setDuration(WAKE_TRANSITION_MS).start();
    }

    private void animateBrightness(float target, long duration) {
        if (brightnessAnimator != null) {
            brightnessAnimator.cancel();
            brightnessAnimator = null;
        }
        float start = getWindow().getAttributes().screenBrightness;
        if (start < 0f) start = DIM;
        if (Math.abs(start - target) < 0.002f) {
            setBrightness(target);
            return;
        }
        brightnessAnimator = ValueAnimator.ofFloat(start, target);
        brightnessAnimator.setDuration(duration);
        brightnessAnimator.setInterpolator(IOS_EASE);
        brightnessAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                setBrightness((Float) a.getAnimatedValue());
            }
        });
        brightnessAnimator.start();
    }

    private void updateClocksAndWidgets() {
        Locale locale = Locale.getDefault();
        Date now = Calendar.getInstance().getTime();
        boolean hour24 = DateFormat.is24HourFormat(this);

        if (portraitClock != null) portraitClock.setText(new SimpleDateFormat(hour24 ? "HH:mm" : "h:mm", locale).format(now));
        if (portraitDate != null) {
            String d = new SimpleDateFormat("EEE, d MMM", locale).format(now);
            if (d.length() > 1) d = Character.toUpperCase(d.charAt(0)) + d.substring(1);
            portraitDate.setText(d);
        }
        if (portraitCalMonthShort != null) {
            String m = new SimpleDateFormat("MMM", locale).format(now).replace(".", "").toUpperCase(locale);
            portraitCalMonthShort.setText(m.length() > 3 ? m.substring(0, 3) : m);
        }
        if (portraitCalDay != null) portraitCalDay.setText(new SimpleDateFormat("d", locale).format(now));

        if (standByHour != null) standByHour.setText(new SimpleDateFormat(hour24 ? "HH" : "h", locale).format(now));
        if (standByMin != null) standByMin.setText(new SimpleDateFormat("mm", locale).format(now));
        if (analogClock != null) analogClock.updateTime();
        if (standByClockWide != null) standByClockWide.setText(new SimpleDateFormat(hour24 ? "HH:mm" : "h:mm", locale).format(now));
        if (standByClockWideDate != null) standByClockWideDate.setText(new SimpleDateFormat("EEEE, d MMMM", locale).format(now).toUpperCase(locale));
        if (standByClockWideSec != null) standByClockWideSec.setText(new SimpleDateFormat(":ss", locale).format(now));

        if (calMonth != null) calMonth.setText(new SimpleDateFormat("LLLL", locale).format(now).toUpperCase(locale));
        if (calDay != null) calDay.setText(new SimpleDateFormat("d", locale).format(now));
        if (calDayOfWeek != null) {
            String dow = new SimpleDateFormat("EEEE", locale).format(now);
            if (dow.length() > 1) dow = Character.toUpperCase(dow.charAt(0)) + dow.substring(1);
            calDayOfWeek.setText(dow);
        }
        if (miniMonthView != null) miniMonthView.refresh();

        updateAlarmDisplays();
        updateBatteryDisplays();
    }

    private void updateBatteryDisplays() {
        if (portraitBatteryRing != null) portraitBatteryRing.setBattery(batteryPct, batteryIsCharging);
        if (standByBatteryRing != null) standByBatteryRing.setBattery(batteryPct, batteryIsCharging);
        if (statusBattery != null) statusBattery.setText(batteryIsCharging ? "Зарядка" : "Батарея");
    }

    private void updateAlarmDisplays() {
        String alarmText = "—";
        try {
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            AlarmManager.AlarmClockInfo info = am == null ? null : am.getNextAlarmClock();
            if (info != null) {
                boolean hour24 = DateFormat.is24HourFormat(this);
                alarmText = new SimpleDateFormat(hour24 ? "HH:mm" : "h:mm", Locale.getDefault())
                        .format(new Date(info.getTriggerTime()));
            }
        } catch (Exception ignored) {
        }
        if (portraitAlarmValue != null) portraitAlarmValue.setText(alarmText);
        if (statusAlarm != null) statusAlarm.setText(alarmText);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        int type = event.sensor.getType();
        if (type == Sensor.TYPE_PROXIMITY) {
            if (!AodService.isPocketModeEnabled(this)) return;
            float max = Math.max(1f, event.sensor.getMaximumRange());
            boolean near = event.values[0] < max;
            if (near != covered) {
                covered = near;
                applyCover();
            }
        } else if (type == Sensor.TYPE_ACCELEROMETER) {
            float magnitude = (float) Math.sqrt(event.values[0] * event.values[0]
                    + event.values[1] * event.values[1] + event.values[2] * event.values[2]);
            if (AodService.isFaceDownOffEnabled(this)) {
                boolean faceDownNow = event.values[2] < -7.5f
                        && Math.abs(magnitude - SensorManager.GRAVITY_EARTH) < 2.2f;
                if (faceDownNow) {
                    faceDownSamples++;
                    if (faceDownSamples >= 3 && !faceDown) { faceDown = true; applyCover(); }
                } else {
                    faceDownSamples = 0;
                    if (faceDown) { faceDown = false; applyCover(); }
                }
            }
            if (AodService.isMotionToWakeEnabled(this) && !covered && !faceDown && magnitude > 0.1f) {
                float cosAngle = Math.max(-1f, Math.min(1f, event.values[2] / magnitude));
                float tiltDeg = (float) Math.toDegrees(Math.acos(cosAngle));
                boolean stableGravity = Math.abs(magnitude - SensorManager.GRAVITY_EARTH) < 2.0f;

                if (stableGravity && tiltDeg > 28f && tiltDeg < 115f) {
                    tiltUpSamples++;
                    tiltFlatSamples = 0;
                    if (tiltUpSamples >= 2 && !raisedBright && !brightened) {
                        raisedBright = true;
                        brightened = true;
                        animateBrightness(BRIGHT, 500L);
                        applyWallpaperMood(true);
                        handler.removeCallbacks(dimAgain);
                        handler.postDelayed(dimAgain, 7000L);
                    }
                } else if (stableGravity && tiltDeg < 16f) {
                    tiltFlatSamples++;
                    tiltUpSamples = 0;
                    if (tiltFlatSamples >= 4 && raisedBright) {
                        raisedBright = false;
                        brightened = false;
                        handler.removeCallbacks(dimAgain);
                        animateBrightness(getAodBrightness(), 650L);
                        applyWallpaperMood(false);
                    }
                }

                if (Math.abs(magnitude - SensorManager.GRAVITY_EARTH) > 1.2f) pickupMotionSamples++;
                else pickupMotionSamples = 0;
                long now = System.currentTimeMillis();
                if (pickupMotionSamples >= 2 && now - lastPickupWake > 10000L) {
                    pickupMotionSamples = 0;
                    lastPickupWake = now;
                    if (covered || faceDown) pickupWakePending = true;
                    else wakeOnPickup();
                }
            }
        } else if (type == Sensor.TYPE_LIGHT) {
            float lux = event.values[0];
            boolean nightEnabled = AodService.isNightModeEnabled(this);
            if (!nightEnabled && isNightMode) {
                isNightMode = false;
                if (isStandBy) { applyNightColors(false); updateStandByDots(); }
            }

            boolean dark = ambientDark ? lux < NIGHT_EXIT_LUX : lux < NIGHT_ENTER_LUX;
            if (dark != ambientDark) {
                ambientDark = dark;
                if (!brightened && AodService.isAdaptiveDimEnabled(this)) {
                    animateBrightness(dark ? 0.025f : getAodBrightness(), 800L);
                }
            }

            if (!nightEnabled) return;
            if (!isNightMode && lux < NIGHT_ENTER_LUX) {
                isNightMode = true;
                if (isStandBy) { applyNightColors(true); updateStandByDots(); }
            } else if (isNightMode && lux > NIGHT_EXIT_LUX) {
                isNightMode = false;
                if (isStandBy) { applyNightColors(false); updateStandByDots(); }
            }
        }
    }

    private void wakeOnPickup() {
        if (!onScreen || isFinishing()) return;
        brighten();
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private void applyCover() {
        if (covered || faceDown) {
            brightened = false;
            raisedBright = false;
            if (torchOn) setTorch(false);
            handler.removeCallbacks(dimAgain);
            handler.removeCallbacks(tick);
            if (portraitContent != null) {
                portraitContent.animate().cancel();
                portraitContent.animate().alpha(0f).setDuration(200L).setInterpolator(IOS_EASE).withLayer().start();
            }
            if (standByContent != null) {
                standByContent.animate().cancel();
                standByContent.animate().alpha(0f).setDuration(200L).setInterpolator(IOS_EASE).withLayer().start();
            }
            if (root != null) root.setBackgroundColor(Color.BLACK);
            setBrightness(0f);
        } else {
            boolean showWall = !isStandBy && AodService.isShowWallpaper(this);
            if (root != null) root.setBackgroundColor(showWall ? Color.TRANSPARENT : Color.BLACK);
            if (portraitContent != null) {
                portraitContent.animate().cancel();
                portraitContent.animate().alpha(1f).setDuration(280L).setInterpolator(IOS_EASE).withLayer().start();
            }
            if (standByContent != null) {
                standByContent.animate().cancel();
                standByContent.animate().alpha(1f).setDuration(280L).setInterpolator(IOS_EASE).withLayer().start();
            }
            setBrightness(getAodBrightness());
            updateClocksAndWidgets();
            handler.removeCallbacks(tick);
            handler.postDelayed(tick, nextTickDelay());
            if (pickupWakePending) {
                pickupWakePending = false;
                wakeOnPickup();
            }
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (covered || faceDown) {
            return true;
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    protected void onResume() {
        try {
            resumeAod();
        } catch (RuntimeException e) {
            Diag.log(this, "AOD resume error: " + e);
            throw e;
        }
    }

    private void resumeAod() {
        super.onResume();
        Diag.log(this, "AOD resume");
        if (AodService.isCallInProgress(this)) {
            Diag.log(this, "audio call mode active");
        }
        onScreen = true;
        showing = true;

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction(Intent.ACTION_POWER_CONNECTED);
        filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
        registerAodReceiver(filter);

        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            if (AodService.isPocketModeEnabled(this)) {
                proximity = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY);
                if (proximity != null) sensorManager.registerListener(this, proximity, SensorManager.SENSOR_DELAY_NORMAL);
            }
            if (AodService.isNightModeEnabled(this) || AodService.isAdaptiveDimEnabled(this)) {
                lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT);
                if (lightSensor != null) sensorManager.registerListener(this, lightSensor, SensorManager.SENSOR_DELAY_NORMAL);
            }
            if (AodService.isFaceDownOffEnabled(this) || AodService.isMotionToWakeEnabled(this)) {
                accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
                if (accelerometer != null) sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_NORMAL);
            }
        }

        if (orientationListener != null && orientationListener.canDetectOrientation()) orientationListener.enable();

        findTorch();
        if (cameraManager != null) {
            try { cameraManager.registerTorchCallback(torchCallback, handler); } catch (Exception ignored) {}
        }

        evaluateMode();
        applyMagicOsClockStyle();
        if (root != null) root.requestApplyInsets();
        updateClocksAndWidgets();
        renderNotifications();

        NotifService.onChange = new Runnable() {
            @Override
            public void run() {
                handler.post(new Runnable() {
                    @Override public void run() { renderNotifications(); }
                });
            }
        };

        handler.removeCallbacks(tick);
        handler.postDelayed(tick, nextTickDelay());
        hideSystemBars();
        Diag.log(this, "AOD resumed");
    }

    private void registerAodReceiver(IntentFilter filter) {
        try {
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            else registerReceiver(receiver, filter);
        } catch (Exception e) {
            Diag.log(this, "receiver export failed: " + e.getClass().getSimpleName());
            try {
                registerReceiver(receiver, filter);
            } catch (Exception fallback) {
                Diag.log(this, "receiver fallback failed: " + fallback.getClass().getSimpleName());
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        Diag.log(this, "AOD paused; preview=" + previewMode + " finishing=" + isFinishing());
        releaseScreenWakeLock();
        onScreen = false;
        showing = false;
        covered = false;
        faceDown = false;
        faceDownSamples = 0;
        tiltUpSamples = 0;
        tiltFlatSamples = 0;
        raisedBright = false;
        pickupWakePending = false;
        pickupMotionSamples = 0;
        handler.removeCallbacks(tick);
        if (brightnessAnimator != null) {
            brightnessAnimator.cancel();
            brightnessAnimator = null;
        }
        handler.removeCallbacks(dimAgain);
        handler.removeCallbacks(hideChargingPill);
        handler.removeCallbacks(hideToastPill);
        unlocking = false;
        NotifService.onChange = null;
        if (orientationListener != null) orientationListener.disable();
        if (sensorManager != null) sensorManager.unregisterListener(this);
        if (cameraManager != null) {
            try { cameraManager.unregisterTorchCallback(torchCallback); } catch (Exception ignored) {}
        }
        try { unregisterReceiver(receiver); } catch (Exception ignored) {}
    }

    @Override
    protected void onDestroy() {
        releaseScreenWakeLock();
        if (!previewMode) lastDismiss = System.currentTimeMillis();
        showing = false;
        super.onDestroy();
    }

    private void acquireScreenWakeLock() {
        try {
            PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
            if (powerManager == null) return;
            screenWakeLock = powerManager.newWakeLock(
                    PowerManager.FULL_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP
                            | PowerManager.ON_AFTER_RELEASE,
                    "aod:screen_wake");
            screenWakeLock.setReferenceCounted(false);
            screenWakeLock.acquire(5000L);
            Diag.log(this, "screen wake lock acquired");
        } catch (Exception e) {
            Diag.log(this, "wake lock failed: " + e.getClass().getSimpleName());
        }
    }

    private void releaseScreenWakeLock() {
        if (screenWakeLock == null) return;
        try {
            if (screenWakeLock.isHeld()) screenWakeLock.release();
        } catch (Exception ignored) {
        }
        screenWakeLock = null;
    }

    private void findTorch() {
        try {
            if (cameraManager == null) cameraManager = (CameraManager) getSystemService(CAMERA_SERVICE);
            if (cameraManager == null || torchId != null) return;
            for (String id : cameraManager.getCameraIdList()) {
                CameraCharacteristics ch = cameraManager.getCameraCharacteristics(id);
                Boolean flash = ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer facing = ch.get(CameraCharacteristics.LENS_FACING);
                if (Boolean.TRUE.equals(flash)
                        && (facing == null || facing == CameraCharacteristics.LENS_FACING_BACK)) {
                    torchId = id;
                    return;
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void onFlashlight() {
        findTorch();
        if (cameraManager == null || torchId == null) {
            Toast.makeText(this, "Фонарик недоступен", Toast.LENGTH_SHORT).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            cameraPermissionPending = true;
            requestPermissions(new String[]{android.Manifest.permission.CAMERA}, REQUEST_CAMERA);
            return;
        }
        cameraPermissionPending = false;
        setTorch(!torchOn);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_CAMERA) return;
        boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (cameraPermissionPending && granted) {
            setTorch(true);
        } else if (cameraPermissionPending) {
            Toast.makeText(this, "Для фонарика требуется разрешение камеры", Toast.LENGTH_SHORT).show();
        }
        cameraPermissionPending = false;
    }

    private void setTorch(boolean on) {
        if (cameraManager == null || torchId == null) return;
        try {
            cameraManager.setTorchMode(torchId, on);
        } catch (SecurityException se) {
            Toast.makeText(this, "Для фонарика требуется разрешение камеры", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось включить фонарик", Toast.LENGTH_SHORT).show();
        }
    }

    private void refreshFlashlight() {
        if (flashlightBg != null) flashlightBg.setColor(torchOn ? 0xFFF2F2F7 : 0x22FFFFFF);
        if (flashlightGlyph != null) flashlightGlyph.setColor(torchOn ? 0xFF1C1C1E : 0xFFFFFFFF);
    }

    private void openCamera() {
        try {
            Intent still = new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
            if (still.resolveActivity(getPackageManager()) == null) {
                still = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                if (still.resolveActivity(getPackageManager()) == null) {
                    Toast.makeText(this, "Камера не открылась", Toast.LENGTH_SHORT).show();
                    return;
                }
            }
            startActivity(still);
            dismiss();
        } catch (Exception e) {
            Toast.makeText(this, "Камера не открылась", Toast.LENGTH_SHORT).show();
        }
    }

    private void openNotificationIntent(final PendingIntent pi) {
        if (pi == null) return;
        try {
            KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
            if (km != null && km.isKeyguardLocked()) {
                km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                    @Override
                    public void onDismissSucceeded() {
                        try { pi.send(); } catch (PendingIntent.CanceledException ignored) {}
                        dismiss();
                    }
                    @Override
                    public void onDismissCancelled() {
                        restoreAfterCancel();
                    }
                    @Override
                    public void onDismissError() {
                        restoreAfterCancel();
                    }
                });
                return;
            }
        } catch (Exception ignored) {}
        try { pi.send(); } catch (PendingIntent.CanceledException ignored) {}
        dismiss();
    }

    private void restoreAfterCancel() {
        unlocking = false;
        if (root != null) {
            root.animate().cancel();
            root.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                    .setInterpolator(IOS_EASE).setDuration(220L).start();
        }
    }

    private void unlockSeamlessly() {
        if (unlocking || isFinishing()) return;
        unlocking = true;
        if (root != null) {
            root.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            root.animate().cancel();
            root.animate().alpha(0f).scaleX(1.045f).scaleY(1.045f).translationY(-dp(26))
                    .setInterpolator(IOS_EASE).setDuration(160L).withLayer().start();
        }
        try {
            KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
            if (km != null && km.isKeyguardLocked()) {
                km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                    @Override
                    public void onDismissSucceeded() {
                        dismiss();
                    }
                    @Override
                    public void onDismissCancelled() {
                        restoreAfterCancel();
                    }
                    @Override
                    public void onDismissError() {
                        restoreAfterCancel();
                    }
                });
                return;
            }
        } catch (Exception ignored) {
        }
        handler.postDelayed(new Runnable() {
            @Override public void run() { dismiss(); }
        }, 150L);
    }

    private void dismiss() {
        Diag.log(this, "AOD dismissed; preview=" + previewMode);
        if (!previewMode) lastDismiss = System.currentTimeMillis();
        if (!previewMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) finishAndRemoveTask();
        else finish();
        overridePendingTransition(0, 0);
    }

    @Override
    public void onBackPressed() { dismiss(); }

    private static final class ClickFrameLayout extends FrameLayout {
        ClickFrameLayout(Context context) {
            super(context);
        }

        @Override
        public boolean performClick() {
            return super.performClick();
        }
    }

    private static final class ClickLinearLayout extends LinearLayout {
        ClickLinearLayout(Context context) {
            super(context);
        }

        @Override
        public boolean performClick() {
            return super.performClick();
        }
    }

    /** Signature iOS circular Lock Screen battery ring widget. */
    static class BatteryRingView extends View {
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint progress = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF ovalBounds = new RectF();
        private int pct = -1;
        private boolean charging = false;
        private boolean night = false;

        BatteryRingView(Context context) {
            super(context);
            float d = getResources().getDisplayMetrics().density;
            track.setStyle(Paint.Style.STROKE);
            track.setStrokeWidth(4.2f * d);
            track.setColor(0x28FFFFFF);

            progress.setStyle(Paint.Style.STROKE);
            progress.setStrokeCap(Paint.Cap.ROUND);
            progress.setStrokeWidth(4.2f * d);
            progress.setColor(0xE6FFFFFF);

            text.setColor(0xF2FFFFFF);
            text.setTextAlign(Paint.Align.CENTER);
            text.setTextSize(13f * d);
            text.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        }

        void setTextSizeSp(float sp) {
            text.setTextSize(sp * getResources().getDisplayMetrics().density);
            invalidate();
        }

        void setStrokeWidthDp(float dpVal) {
            float px = dpVal * getResources().getDisplayMetrics().density;
            track.setStrokeWidth(px);
            progress.setStrokeWidth(px);
            invalidate();
        }

        void setNightMode(boolean night) {
            this.night = night;
            track.setColor(night ? 0x2AFF3B30 : 0x28FFFFFF);
            text.setColor(night ? 0xFFFF3B30 : 0xF2FFFFFF);
            invalidate();
        }

        void setBattery(int level, boolean charging) {
            this.pct = level;
            this.charging = charging;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float pad = track.getStrokeWidth() * 0.75f;
            ovalBounds.set(pad, pad, w - pad, h - pad);

            canvas.drawArc(ovalBounds, 0, 360, false, track);
            if (pct >= 0) {
                int color = night
                        ? 0xFFFF3B30
                        : (charging ? 0xFF30D158 : (pct <= 20 ? 0xFFFFD60A : 0xEBFFFFFF));
                progress.setColor(color);
                float sweep = 360f * Math.max(0f, Math.min(100, pct)) / 100f;
                canvas.drawArc(ovalBounds, -90, sweep, false, progress);
            }
            String label = pct >= 0 ? String.valueOf(pct) : "—";
            Paint.FontMetrics fm = text.getFontMetrics();
            float ty = h / 2f - (fm.ascent + fm.descent) / 2f;
            canvas.drawText(label, w / 2f, ty, text);
        }
    }

    /** Minimalist iOS StandBy analog clock drawn purely with Canvas. */
    static class AnalogClockView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean night = false;
        private int hour = 0, minute = 0;

        AnalogClockView(Context context) { super(context); updateTime(); }
        void setNightMode(boolean night) { this.night = night; invalidate(); }
        void updateTime() {
            Calendar c = Calendar.getInstance();
            hour = c.get(Calendar.HOUR);
            minute = c.get(Calendar.MINUTE);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float r = Math.min(cx, cy) * 0.92f;
            int mainColor = night ? 0xFFFF3B30 : 0xF5FFFFFF;
            int tickDim = night ? 0x55FF3B30 : 0x4DFFFFFF;
            int accent = night ? 0xFFFF3B30 : 0xFFFF9F0A;

            // Tick marks around dial
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < 12; i++) {
                double angle = Math.toRadians(i * 30 - 90);
                boolean major = (i % 3 == 0);
                float inner = r * (major ? 0.84f : 0.87f);
                float outer = r * 0.95f;
                paint.setColor(major ? mainColor : tickDim);
                paint.setStrokeWidth(major ? r * 0.040f : r * 0.022f);
                canvas.drawLine(cx + (float) Math.cos(angle) * inner, cy + (float) Math.sin(angle) * inner,
                        cx + (float) Math.cos(angle) * outer, cy + (float) Math.sin(angle) * outer, paint);
            }

            // Crisp iOS StandBy 12 / 3 / 6 / 9 numerals
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(mainColor);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(r * 0.19f);
            paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            Paint.FontMetrics fm = paint.getFontMetrics();
            float numOffset = -(fm.ascent + fm.descent) / 2f;
            float numR = r * 0.67f;
            String[] labels = {"12", "3", "6", "9"};
            for (int i = 0; i < 4; i++) {
                double angle = Math.toRadians(i * 90 - 90);
                float nx = cx + (float) Math.cos(angle) * numR;
                float ny = cy + (float) Math.sin(angle) * numR + numOffset;
                canvas.drawText(labels[i], nx, ny, paint);
            }

            // Distinct shorter thicker hour hand
            paint.setStyle(Paint.Style.STROKE);
            double hAngle = Math.toRadians(((hour + minute / 60.0) * 30.0) - 90.0);
            paint.setColor(mainColor);
            paint.setStrokeWidth(r * 0.072f);
            canvas.drawLine(cx, cy, cx + (float) Math.cos(hAngle) * (r * 0.44f),
                    cy + (float) Math.sin(hAngle) * (r * 0.44f), paint);

            // Subtle dark halo behind minute hand for legibility when overlapping hour hand
            double mAngle = Math.toRadians((minute * 6.0) - 90.0);
            paint.setColor(0xFF000000);
            paint.setStrokeWidth(r * 0.068f);
            canvas.drawLine(cx, cy, cx + (float) Math.cos(mAngle) * (r * 0.72f),
                    cy + (float) Math.sin(mAngle) * (r * 0.72f), paint);

            paint.setColor(mainColor);
            paint.setStrokeWidth(r * 0.040f);
            canvas.drawLine(cx, cy, cx + (float) Math.cos(mAngle) * (r * 0.72f),
                    cy + (float) Math.sin(mAngle) * (r * 0.72f), paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(accent);
            canvas.drawCircle(cx, cy, r * 0.055f, paint);
            paint.setStyle(Paint.Style.STROKE);
        }
    }

    static class LockIcon extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bodyBounds = new RectF();
        private final RectF shackleBounds = new RectF();

        LockIcon(Context context) {
            super(context);
            paint.setColor(0xB8FFFFFF);
            paint.setStrokeWidth(getResources().getDisplayMetrics().density * 1.5f);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float bodyTop = h * 0.44f;
            float r = w * 0.24f;
            paint.setStyle(Paint.Style.FILL);
            bodyBounds.set(0, bodyTop, w, h);
            canvas.drawRoundRect(bodyBounds, r, r, paint);
            paint.setStyle(Paint.Style.STROKE);
            shackleBounds.set(w * 0.2f, h * 0.06f, w * 0.8f, bodyTop + h * 0.14f);
            canvas.drawArc(shackleBounds, 180, 180, false, paint);
            canvas.drawLine(w * 0.2f, (shackleBounds.top + shackleBounds.bottom) / 2f, w * 0.2f, bodyTop, paint);
            canvas.drawLine(w * 0.8f, (shackleBounds.top + shackleBounds.bottom) / 2f, w * 0.8f, bodyTop, paint);
        }
    }

    static class Glyph extends View {
        static final int FLASH = 1, CAMERA = 2, BELL = 3;

        private final int kind;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bounds = new RectF();

        Glyph(Context context, int kind) {
            super(context);
            this.kind = kind;
            paint.setColor(0xFFFFFFFF);
        }

        void setColor(int color) { paint.setColor(color); invalidate(); }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (kind == FLASH) drawFlash(canvas, w, h);
            else if (kind == CAMERA) drawCamera(canvas, w, h);
            else if (kind == BELL) drawBell(canvas, w, h);
        }

        /** Sleek vertical iPhone-style flashlight icon. */
        private void drawFlash(Canvas canvas, float w, float h) {
            paint.setStyle(Paint.Style.FILL);
            // Lens top cap
            bounds.set(w * 0.28f, h * 0.06f, w * 0.72f, h * 0.20f);
            canvas.drawRoundRect(bounds, w * 0.06f, w * 0.06f, paint);
            // Tapered reflector neck
            bounds.set(w * 0.30f, h * 0.24f, w * 0.70f, h * 0.34f);
            canvas.drawRoundRect(bounds, w * 0.05f, w * 0.05f, paint);
            // Handle body
            bounds.set(w * 0.34f, h * 0.36f, w * 0.66f, h * 0.94f);
            canvas.drawRoundRect(bounds, w * 0.12f, w * 0.12f, paint);
            // Small dark switch indicator on handle
            int saved = paint.getColor();
            paint.setColor(saved == 0xFF1C1C1E ? 0xFFF2F2F7 : 0xFF1C1C1E);
            bounds.set(w * 0.44f, h * 0.48f, w * 0.56f, h * 0.66f);
            canvas.drawRoundRect(bounds, w * 0.06f, w * 0.06f, paint);
            paint.setColor(saved);
        }

        private void drawCamera(Canvas canvas, float w, float h) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1.6f, w * 0.08f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            bounds.set(w * 0.08f, h * 0.24f, w * 0.92f, h * 0.84f);
            canvas.drawRoundRect(bounds, w * 0.16f, w * 0.16f, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(w * 0.50f, h * 0.54f, w * 0.14f, paint);
            bounds.set(w * 0.30f, h * 0.12f, w * 0.70f, h * 0.26f);
            canvas.drawRoundRect(bounds, w * 0.06f, w * 0.06f, paint);
        }

        private void drawBell(Canvas canvas, float w, float h) {
            paint.setStyle(Paint.Style.FILL);
            bounds.set(w * 0.18f, h * 0.08f, w * 0.82f, h * 0.78f);
            canvas.drawArc(bounds, 180, 180, true, paint);
            canvas.drawRect(w * 0.18f, h * 0.40f, w * 0.82f, h * 0.64f, paint);
            bounds.set(w * 0.12f, h * 0.60f, w * 0.88f, h * 0.74f);
            canvas.drawRoundRect(bounds, h * 0.06f, h * 0.06f, paint);
            canvas.drawCircle(w * 0.5f, h * 0.86f, w * 0.09f, paint);
        }
    }

    private static final class MiniMonthView extends View {
        private static final String[] DAYS = {"П", "В", "С", "Ч", "П", "С", "В"};
        private final Paint headerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint todayBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint todayTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int today = 1;
        private int daysInMonth = 30;
        private int firstDayOffset = 0; // 0 = Monday .. 6 = Sunday
        private boolean nightMode = false;

        MiniMonthView(Context context) {
            super(context);
            headerPaint.setTextAlign(Paint.Align.CENTER);
            headerPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            dayPaint.setTextAlign(Paint.Align.CENTER);
            dayPaint.setFontFeatureSettings("tnum");
            todayTextPaint.setTextAlign(Paint.Align.CENTER);
            todayTextPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            todayTextPaint.setFontFeatureSettings("tnum");
            refresh();
        }

        void setNightMode(boolean night) {
            this.nightMode = night;
            invalidate();
        }

        void refresh() {
            Calendar cal = Calendar.getInstance();
            today = cal.get(Calendar.DAY_OF_MONTH);
            daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
            cal.set(Calendar.DAY_OF_MONTH, 1);
            int dow = cal.get(Calendar.DAY_OF_WEEK); // Sun=1, Mon=2 .. Sat=7
            firstDayOffset = (dow + 5) % 7;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            float colW = w / 7f;
            float rowH = h / 7f;

            headerPaint.setTextSize(rowH * 0.56f);
            dayPaint.setTextSize(rowH * 0.60f);
            todayTextPaint.setTextSize(rowH * 0.60f);

            int hdrColor = nightMode ? 0x99FF3B30 : 0x7AFFFFFF;
            int wkndColor = nightMode ? 0x80FF3B30 : 0x5EFFFFFF;
            int numColor = nightMode ? 0xCCFF3B30 : 0xCCFFFFFF;
            int todayBg = nightMode ? 0xFFFF3B30 : 0xFFFF453A;
            int todayTxt = nightMode ? 0xFF1A0000 : 0xFFFFFFFF;

            headerPaint.setColor(hdrColor);
            float hdrY = rowH * 0.5f - (headerPaint.descent() + headerPaint.ascent()) / 2f;
            for (int c = 0; c < 7; c++) {
                headerPaint.setColor(c >= 5 ? wkndColor : hdrColor);
                canvas.drawText(DAYS[c], colW * c + colW / 2f, hdrY, headerPaint);
            }

            todayBgPaint.setColor(todayBg);
            todayTextPaint.setColor(todayTxt);
            float circleR = Math.min(colW, rowH) * 0.44f;

            for (int d = 1; d <= daysInMonth; d++) {
                int idx = firstDayOffset + (d - 1);
                int r = (idx / 7) + 1;
                int c = idx % 7;
                if (r >= 7) break;

                float cx = colW * c + colW / 2f;
                float cy = rowH * r + rowH / 2f;
                float ty = cy - (dayPaint.descent() + dayPaint.ascent()) / 2f;

                if (d == today) {
                    canvas.drawCircle(cx, cy, circleR, todayBgPaint);
                    canvas.drawText(String.valueOf(d), cx, ty, todayTextPaint);
                } else {
                    dayPaint.setColor(c >= 5 ? wkndColor : numColor);
                    canvas.drawText(String.valueOf(d), cx, ty, dayPaint);
                }
            }
        }
    }

    private static final class MediaGlyphView extends View {
        static final int PLAY = 0;
        static final int PAUSE = 1;
        static final int PREV = 2;
        static final int NEXT = 3;
        private final int kind;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        MediaGlyphView(Context context, int kind) {
            super(context);
            this.kind = kind;
            p.setColor(0xF2FFFFFF);
            p.setStyle(Paint.Style.FILL);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            path.reset();
            if (kind == PLAY) {
                path.moveTo(w * 0.26f, h * 0.16f);
                path.lineTo(w * 0.84f, h * 0.50f);
                path.lineTo(w * 0.26f, h * 0.84f);
                path.close();
                canvas.drawPath(path, p);
            } else if (kind == PAUSE) {
                float bw = w * 0.22f;
                canvas.drawRoundRect(w * 0.22f, h * 0.18f, w * 0.22f + bw, h * 0.82f, bw * 0.35f, bw * 0.35f, p);
                canvas.drawRoundRect(w * 0.56f, h * 0.18f, w * 0.56f + bw, h * 0.82f, bw * 0.35f, bw * 0.35f, p);
            } else if (kind == PREV) {
                float bar = w * 0.12f;
                canvas.drawRoundRect(w * 0.14f, h * 0.22f, w * 0.14f + bar, h * 0.78f, bar * 0.4f, bar * 0.4f, p);
                path.moveTo(w * 0.82f, h * 0.20f);
                path.lineTo(w * 0.30f, h * 0.50f);
                path.lineTo(w * 0.82f, h * 0.80f);
                path.close();
                canvas.drawPath(path, p);
            } else {
                float bar = w * 0.12f;
                path.moveTo(w * 0.18f, h * 0.20f);
                path.lineTo(w * 0.70f, h * 0.50f);
                path.lineTo(w * 0.18f, h * 0.80f);
                path.close();
                canvas.drawPath(path, p);
                canvas.drawRoundRect(w * 0.74f, h * 0.22f, w * 0.74f + bar, h * 0.78f, bar * 0.4f, bar * 0.4f, p);
            }
        }
    }
}
