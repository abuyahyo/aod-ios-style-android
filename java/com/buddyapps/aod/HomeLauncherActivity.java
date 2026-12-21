package com.buddyapps.aod;

import android.app.Activity;
import android.app.ActivityOptions;
import android.animation.ValueAnimator;
import android.app.AlarmManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Shader;
import android.graphics.RenderEffect;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Integrated iOS-style Home Launcher (Phase 1).
 * - Protects AOD process from aggressive OEM background killing when set as default Home.
 * - Renders real system wallpaper, top iOS glass widgets, paginated 4-column squircle app grid,
 *   Spotlight search pill, frosted glass Dock, and smooth Unlock-to-Home entrance animation.
 * - 100% pure Java 8, zero dependencies, API 26-36.
 */
public class HomeLauncherActivity extends Activity {

    private static final PathInterpolator IOS_EASE = new PathInterpolator(0.22f, 1f, 0.36f, 1f);
    private static final String PREFS = "ios_launcher_prefs";
    private static final String KEY_DOCK = "pinned_dock_pkgs";
    private static final String KEY_ORDER = "custom_app_order";
    private static final int COLS = 4;
    private static final int FIRST_PAGE_ITEMS = 20; // 5 rows of 4 below widgets
    private static final int OTHER_PAGE_ITEMS = 20; // 5 rows of 4

    public static volatile long lastUnlockAt = 0L;

    private static class AppEntry {
        String label;
        String pkg;
        String cls;
        Drawable icon;
        boolean isSystem;
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<AppEntry> allApps = new ArrayList<AppEntry>();
    private final List<AppEntry> dockApps = new ArrayList<AppEntry>();
    private final List<AppEntry> gridApps = new ArrayList<AppEntry>();

    private FrameLayout root;
    private LinearLayout homeLayer;
    private HorizontalScrollView pager;
    private LinearLayout pagesContainer;
    private LinearLayout dotsRow;
    private LinearLayout dockRow;
    private FrameLayout spotlightOverlay;
    private EditText spotlightInput;
    private LinearLayout spotlightResults;

    private TextView wMonth;
    private TextView wDay;
    private TextView wWeekday;
    private TextView wBattery;
    private TextView wAlarm;

    private int currentPage = 0;
    private ValueAnimator pageAnimator;
    private int pageCount = 1;
    private int topInset = 0;
    private int bottomInset = 0;
    private int batteryPct = -1;
    private boolean batteryCharging = false;
    private boolean firstLaunch = true;
    private boolean editMode = false;
    private long lastDragFlipMs = 0L;
    private AppEntry selectedForSwap = null;
    private TextView doneEditPill;
    private long lastAppLaunchMs = 0L;
    private final LruCache<String, Drawable> iconCache = new LruCache<String, Drawable>(120);

    private final BroadcastReceiver pkgReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String act = intent == null ? null : intent.getAction();
            if (Intent.ACTION_BATTERY_CHANGED.equals(act)) {
                readBattery(intent);
                updateWidgets();
            }
        }
    };

    private final BroadcastReceiver appsReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            // Drop cached icons of the changed package so updated icons show
            if (intent.getData() != null) {
                String prefix = intent.getData().getSchemeSpecificPart() + "/";
                for (String key : iconCache.snapshot().keySet()) {
                    if (key.startsWith(prefix)) iconCache.remove(key);
                }
            }
            reloadAppsAndBuild();
        }
    };

    @Override
    protected void onDestroy() {
        try { unregisterReceiver(appsReceiver); } catch (Exception ignored) {}
        super.onDestroy();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureWindow();

        // Keep AOD service alive inside the protected Launcher process
        try {
            if (AodService.isEnabled(this)) {
                Intent svc = new Intent(this, AodService.class);
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc);
                else startService(svc);
            }
        } catch (Exception ignored) {
        }

        buildUi();
        // Stays registered while paused, so installs/removals are not missed
        IntentFilter pf = new IntentFilter();
        pf.addAction(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(appsReceiver, pf, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(appsReceiver, pf);
        reloadAppsAndBuild();
        updateWidgets();
    }

    private void configureWindow() {
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
        } else {
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.TRANSPARENT);

        // Subtle wallpaper scrim for crisp white icon labels
        View scrim = new View(this);
        GradientDrawable sg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] { 0x66000000, 0x00000000, 0x00000000, 0x80000000 });
        scrim.setBackground(sg);
        root.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        homeLayer = new LinearLayout(this);
        homeLayer.setOrientation(LinearLayout.VERTICAL);
        homeLayer.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Pager containing pages
        pager = new HorizontalScrollView(this);
        pager.setHorizontalScrollBarEnabled(false);
        pager.setOverScrollMode(View.OVER_SCROLL_NEVER);
        pager.setFillViewport(true);
        pagesContainer = new LinearLayout(this);
        pagesContainer.setOrientation(LinearLayout.HORIZONTAL);
        pager.addView(pagesContainer, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Smooth page snap + swipe-down to open Spotlight
        pager.setOnTouchListener(new View.OnTouchListener() {
            float downX = 0f;
            float downY = 0f;
            boolean dragging = false;
            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                int act = ev.getActionMasked();
                if (act == MotionEvent.ACTION_DOWN) {
                    downX = ev.getX();
                    downY = ev.getY();
                    dragging = false;
                } else if (act == MotionEvent.ACTION_MOVE) {
                    float dx = ev.getX() - downX;
                    float dy = ev.getY() - downY;
                    if (Math.abs(dx) > dp(12)) dragging = true;
                    int screenH = getResources().getDisplayMetrics().heightPixels;
                    if (!dragging && downY > screenH * 0.22f && dy > dp(32) && Math.abs(dy) > Math.abs(dx) * 1.5f) {
                        if (spotlightOverlay != null && spotlightOverlay.getVisibility() != View.VISIBLE) {
                            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                            openSpotlight();
                            return true;
                        }
                    }
                } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                    final int pageW = Math.max(1, pager.getWidth());
                    final int sx = pager.getScrollX();
                    final float dx = ev.getX() - downX;
                    int target = Math.round((float) sx / (float) pageW);
                    if (Math.abs(dx) > pageW * 0.14f) {
                        target = dx < 0 ? Math.min(pageCount - 1, currentPage + 1)
                                : Math.max(0, currentPage - 1);
                    }
                    final int finalTarget = Math.max(0, Math.min(pageCount - 1, target));
                    pager.post(new Runnable() {
                        @Override
                        public void run() {
                            animateToPage(finalTarget, pageW);
                        }
                    });
                    return dragging;
                }
                return false;
            }
        });

        homeLayer.addView(pager, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Page indicator dots
        dotsRow = new LinearLayout(this);
        dotsRow.setOrientation(LinearLayout.HORIZONTAL);
        dotsRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dotsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dotsLp.bottomMargin = dp(8);
        homeLayer.addView(dotsRow, dotsLp);

        // iOS Spotlight Search pill
        LinearLayout searchPill = new LinearLayout(this);
        searchPill.setOrientation(LinearLayout.HORIZONTAL);
        searchPill.setGravity(Gravity.CENTER);
        searchPill.setPadding(dp(16), dp(7), dp(16), dp(7));
        GradientDrawable spBg = new GradientDrawable();
        spBg.setColor(0x38FFFFFF);
        spBg.setCornerRadius(dp(16));
        spBg.setStroke(dp(1), 0x22FFFFFF);
        searchPill.setBackground(spBg);

        TextView spTxt = new TextView(this);
        spTxt.setText("Поиск");
        spTxt.setTextColor(0xE6FFFFFF);
        spTxt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        spTxt.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        searchPill.addView(spTxt);

        searchPill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                openSpotlight();
            }
        });

        LinearLayout searchWrap = new LinearLayout(this);
        searchWrap.setGravity(Gravity.CENTER);
        searchWrap.addView(searchPill, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        swLp.bottomMargin = dp(12);
        homeLayer.addView(searchWrap, swLp);

        // Frosted Glass Floating Dock
        dockRow = new LinearLayout(this);
        dockRow.setOrientation(LinearLayout.HORIZONTAL);
        dockRow.setGravity(Gravity.CENTER);
        dockRow.setPadding(dp(14), dp(12), dp(14), dp(12));
        int hMargin = Math.round(getResources().getDisplayMetrics().widthPixels * 0.055f);
        GradientDrawable dockBg = new GradientDrawable();
        dockBg.setColor(0xCC1C1C1E);
        dockBg.setCornerRadius(dp(28));
        dockBg.setStroke(dp(1), 0x22FFFFFF);
        dockRow.setBackground(dockBg);
        LinearLayout.LayoutParams dockLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dockLp.leftMargin = hMargin;
        dockLp.rightMargin = hMargin;
        dockLp.bottomMargin = dp(8);
        homeLayer.addView(dockRow, dockLp);

        root.addView(homeLayer);

        // Spotlight Search overlay
        buildSpotlightOverlay();
        root.addView(spotlightOverlay);

        doneEditPill = new TextView(this);
        doneEditPill.setText("Готово");
        doneEditPill.setTextColor(0xFFFFFFFF);
        doneEditPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        doneEditPill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        doneEditPill.setPadding(dp(18), dp(8), dp(18), dp(8));
        GradientDrawable doneBg = new GradientDrawable();
        doneBg.setColor(0xE60A84FF);
        doneBg.setCornerRadius(dp(18));
        doneEditPill.setBackground(doneBg);
        doneEditPill.setVisibility(View.GONE);
        doneEditPill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                exitEditMode();
            }
        });
        FrameLayout.LayoutParams doneLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        doneLp.topMargin = dp(42);
        doneLp.rightMargin = dp(18);
        root.addView(doneEditPill, doneLp);

        // Safe insets padding
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                if (Build.VERSION.SDK_INT >= 30) {
                    topInset = insets.getInsets(WindowInsets.Type.statusBars()).top;
                    bottomInset = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
                } else {
                    topInset = insets.getSystemWindowInsetTop();
                    bottomInset = insets.getSystemWindowInsetBottom();
                }
                homeLayer.setPadding(0, Math.max(dp(12), topInset + dp(8)),
                        0, Math.max(dp(10), bottomInset + dp(4)));
                spotlightOverlay.setPadding(dp(18), Math.max(dp(24), topInset + dp(18)),
                        dp(18), Math.max(dp(18), bottomInset + dp(12)));
                if (doneEditPill != null && doneEditPill.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                    FrameLayout.LayoutParams dlp = (FrameLayout.LayoutParams) doneEditPill.getLayoutParams();
                    dlp.topMargin = Math.max(dp(18), topInset + dp(8));
                    doneEditPill.setLayoutParams(dlp);
                }
                return insets;
            }
        });

        setContentView(root);
    }

    private LinearLayout buildTopWidgets() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(16), dp(4), dp(16), dp(16));

        // Left: Date Glass Widget
        LinearLayout dateCard = new LinearLayout(this);
        dateCard.setOrientation(LinearLayout.VERTICAL);
        dateCard.setGravity(Gravity.CENTER_VERTICAL);
        dateCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        dateCard.setBackground(glassCardBg(0x9E1C1C1E));

        wMonth = new TextView(this);
        wMonth.setTextColor(0xFFFF453A);
        wMonth.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        wMonth.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        wMonth.setLetterSpacing(0.08f);
        dateCard.addView(wMonth);

        wDay = new TextView(this);
        wDay.setTextColor(0xFFFFFFFF);
        wDay.setTextSize(TypedValue.COMPLEX_UNIT_SP, 38);
        wDay.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        wDay.setIncludeFontPadding(false);
        wDay.setFontFeatureSettings("tnum");
        dateCard.addView(wDay);

        wWeekday = new TextView(this);
        wWeekday.setTextColor(0xCCFFFFFF);
        wWeekday.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        wWeekday.setMaxLines(1);
        dateCard.addView(wWeekday);

        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(116), 1f);
        lp1.rightMargin = dp(8);
        row.addView(dateCard, lp1);

        // Right: Status Glass Widget (Battery + Alarm + AOD Shortcut)
        LinearLayout statCard = new LinearLayout(this);
        statCard.setOrientation(LinearLayout.VERTICAL);
        statCard.setGravity(Gravity.CENTER_VERTICAL);
        statCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        statCard.setBackground(glassCardBg(0x9E1C1C1E));

        TextView sh = new TextView(this);
        sh.setText("СТАТУС");
        sh.setTextColor(0x99FFFFFF);
        sh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        sh.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        sh.setLetterSpacing(0.08f);
        statCard.addView(sh);

        wBattery = new TextView(this);
        wBattery.setTextColor(0xFFFFFFFF);
        wBattery.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        wBattery.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        wBattery.setFontFeatureSettings("tnum");
        statCard.addView(wBattery);

        wAlarm = new TextView(this);
        wAlarm.setTextColor(0xCCFFFFFF);
        wAlarm.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        wAlarm.setMaxLines(1);
        statCard.addView(wAlarm);

        statCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                startActivity(new Intent(HomeLauncherActivity.this, MainActivity.class));
            }
        });

        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, dp(116), 1f);
        lp2.leftMargin = dp(8);
        row.addView(statCard, lp2);

        return row;
    }

    private void buildSpotlightOverlay() {
        spotlightOverlay = new FrameLayout(this);
        spotlightOverlay.setBackgroundColor(0xF00B0B0E);
        spotlightOverlay.setVisibility(View.GONE);
        spotlightOverlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeSpotlight();
            }
        });

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        inputRow.setPadding(dp(14), dp(8), dp(10), dp(8));
        GradientDrawable spotInBg = new GradientDrawable();
        spotInBg.setColor(0xFF1C1C1E);
        spotInBg.setCornerRadius(dp(22));
        spotInBg.setStroke(dp(1), 0x22FFFFFF);
        inputRow.setBackground(spotInBg);

        spotlightInput = new EditText(this);
        spotlightInput.setHint("Поиск приложений");
        spotlightInput.setHintTextColor(0x88FFFFFF);
        spotlightInput.setTextColor(0xFFFFFFFF);
        spotlightInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        spotlightInput.setBackground(null);
        spotlightInput.setSingleLine(true);
        spotlightInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                renderSpotlightResults(s == null ? "" : s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        inputRow.addView(spotlightInput, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView cancel = new TextView(this);
        cancel.setText("Отмена");
        cancel.setTextColor(0xFF0A84FF);
        cancel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        cancel.setPadding(dp(10), dp(6), dp(6), dp(6));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeSpotlight();
            }
        });
        inputRow.addView(cancel);

        box.addView(inputRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        spotlightResults = new LinearLayout(this);
        spotlightResults.setOrientation(LinearLayout.VERTICAL);
        spotlightResults.setPadding(0, dp(12), 0, dp(24));
        sv.addView(spotlightResults);

        box.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        spotlightOverlay.addView(box, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void openSpotlight() {
        if (Build.VERSION.SDK_INT >= 31 && homeLayer != null) {
            try {
                homeLayer.setRenderEffect(RenderEffect.createBlurEffect(28f, 28f, Shader.TileMode.CLAMP));
            } catch (Exception ignored) {}
        }
        spotlightOverlay.setVisibility(View.VISIBLE);
        spotlightOverlay.setAlpha(0f);
        spotlightOverlay.setTranslationY(-dp(22));
        spotlightOverlay.animate().alpha(1f).translationY(0f)
                .setDuration(240L).setInterpolator(IOS_EASE).withLayer().start();
        spotlightInput.setText("");
        renderSpotlightResults("");
        spotlightInput.requestFocus();
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(spotlightInput, InputMethodManager.SHOW_IMPLICIT);
            }
        }, 80L);
    }

    private void closeSpotlight() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && spotlightInput != null) {
            imm.hideSoftInputFromWindow(spotlightInput.getWindowToken(), 0);
        }
        spotlightOverlay.animate().alpha(0f).translationY(-dp(18))
                .setDuration(190L).setInterpolator(IOS_EASE).withLayer()
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        spotlightOverlay.setVisibility(View.GONE);
                        if (Build.VERSION.SDK_INT >= 31 && homeLayer != null) {
                            try { homeLayer.setRenderEffect(null); } catch (Exception ignored) {}
                        }
                    }
                }).start();
    }

    private void renderSpotlightResults(String query) {
        if (spotlightResults == null) return;
        spotlightResults.removeAllViews();
        String q = query.trim().toLowerCase(Locale.getDefault());
        final android.content.SharedPreferences spFreq = getSharedPreferences(PREFS, MODE_PRIVATE);
        List<AppEntry> sortedSpot = new ArrayList<AppEntry>(allApps);
        Collections.sort(sortedSpot, new Comparator<AppEntry>() {
            @Override
            public int compare(AppEntry a, AppEntry b) {
                int fa = spFreq.getInt("freq_" + a.pkg, 0);
                int fb = spFreq.getInt("freq_" + b.pkg, 0);
                if (fa != fb) return fb - fa;
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        int shown = 0;
        for (final AppEntry app : sortedSpot) {
            if (!TextUtils.isEmpty(q) && !app.label.toLowerCase(Locale.getDefault()).contains(q)) continue;
            if (shown >= 12) break;
            shown++;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setBackground(glassCardBg(0xFF1C1C1E));

            ImageView iv = new ImageView(this);
            iv.setImageDrawable(app.icon);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            clipSquircle(iv, dp(10));
            row.addView(iv, new LinearLayout.LayoutParams(dp(40), dp(40)));

            TextView tv = new TextView(this);
            tv.setText(app.label);
            tv.setTextColor(0xFFFFFFFF);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            tv.setPadding(dp(14), 0, 0, 0);
            tv.setMaxLines(1);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    closeSpotlight();
                    launchApp(app);
                }
            });

            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(8);
            spotlightResults.addView(row, rlp);
        }
    }

    /** Draws adaptive icons as a full square, so the squircle clip shapes them. */
    private Drawable fillSquare(Drawable d) {
        if (Build.VERSION.SDK_INT < 26
                || !(d instanceof android.graphics.drawable.AdaptiveIconDrawable)) return d;
        android.graphics.drawable.AdaptiveIconDrawable a =
                (android.graphics.drawable.AdaptiveIconDrawable) d;
        int size = dp(60);
        int extra = size / 4; // adaptive layers are 1.5x the visible area
        android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(
                size, size, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(bmp);
        for (Drawable layer : new Drawable[] { a.getBackground(), a.getForeground() }) {
            if (layer == null) continue;
            layer.setBounds(-extra, -extra, size + extra, size + extra);
            layer.draw(c);
        }
        return new android.graphics.drawable.BitmapDrawable(getResources(), bmp);
    }

    private void reloadAppsAndBuild() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN, null);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = pm.queryIntentActivities(main, 0);

        allApps.clear();
        for (ResolveInfo ri : resolved) {
            if (ri == null || ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName()) && ri.activityInfo.name.endsWith("HomeLauncherActivity")) {
                continue;
            }
            AppEntry e = new AppEntry();
            CharSequence lbl = ri.loadLabel(pm);
            e.label = lbl == null ? pkg : lbl.toString();
            e.pkg = pkg;
            e.cls = ri.activityInfo.name;
            String iconKey = pkg + "/" + e.cls;
            Drawable cached = iconCache.get(iconKey);
            if (cached == null) {
                cached = fillSquare(ri.loadIcon(pm));
                if (cached != null) iconCache.put(iconKey, cached);
            }
            e.icon = cached;
            e.isSystem = (ri.activityInfo.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0;
            allApps.add(e);
        }

        final List<String> savedOrder = getSavedOrderPkgs();
        Collections.sort(allApps, new Comparator<AppEntry>() {
            @Override
            public int compare(AppEntry a, AppEntry b) {
                int ia = savedOrder.indexOf(a.pkg + "/" + a.cls);
                int ib = savedOrder.indexOf(b.pkg + "/" + b.cls);
                if (ia >= 0 && ib >= 0) return ia - ib;
                if (ia >= 0) return -1;
                if (ib >= 0) return 1;
                return a.label.compareToIgnoreCase(b.label);
            }
        });

        pickDockApps();
        renderPages();
        renderDock();
    }

    private List<String> getSavedDockPkgs() {
        List<String> out = new ArrayList<String>();
        String raw = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_DOCK, "");
        if (!TextUtils.isEmpty(raw)) {
            for (String p : raw.split(",")) {
                if (!TextUtils.isEmpty(p)) out.add(p);
            }
        }
        return out;
    }

    private void saveDockPkgs(List<String> pkgs) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pkgs.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(pkgs.get(i));
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_DOCK, sb.toString()).apply();
    }

    private List<String> getSavedOrderPkgs() {
        List<String> out = new ArrayList<String>();
        String raw = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_ORDER, "");
        if (!TextUtils.isEmpty(raw)) {
            for (String p : raw.split(",")) {
                if (!TextUtils.isEmpty(p)) out.add(p);
            }
        }
        return out;
    }

    private void saveCurrentOrder() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < allApps.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(allApps.get(i).pkg).append("/").append(allApps.get(i).cls);
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_ORDER, sb.toString()).apply();
    }

    private void enterEditMode(AppEntry initial) {
        editMode = true;
        selectedForSwap = initial;
        if (doneEditPill != null) {
            doneEditPill.setVisibility(View.VISIBLE);
            doneEditPill.setAlpha(0f);
            doneEditPill.animate().alpha(1f).setDuration(200L).setInterpolator(IOS_EASE).start();
        }
        renderPages();
    }

    private void exitEditMode() {
        editMode = false;
        selectedForSwap = null;
        if (doneEditPill != null) {
            doneEditPill.animate().alpha(0f).setDuration(180L).setInterpolator(IOS_EASE)
                    .withEndAction(new Runnable() {
                        @Override public void run() {
                            if (doneEditPill != null) doneEditPill.setVisibility(View.GONE);
                        }
                    }).start();
        }
        saveCurrentOrder();
        renderPages();
    }

    private void moveApp(AppEntry dragged, AppEntry target) {
        int from = allApps.indexOf(dragged);
        int to = allApps.indexOf(target);
        if (from < 0 || to < 0 || from == to) return;
        allApps.add(to, allApps.remove(from));
        selectedForSwap = null;
        saveCurrentOrder();
        pickDockApps();
        renderPages();
        renderDock();
    }

    private void flipPageAtEdge(View v, float localX) {
        long now = System.currentTimeMillis();
        if (now - lastDragFlipMs < 700L) return;
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        float x = loc[0] + localX;
        int w = pager.getWidth();
        int next = currentPage;
        if (x < dp(36)) next--;
        else if (x > w - dp(36)) next++;
        if (next == currentPage || next < 0 || next >= pageCount) return;
        lastDragFlipMs = now;
        animateToPage(next, w);
    }

    private void handleEditTap(AppEntry tapped) {
        if (selectedForSwap == null) {
            selectedForSwap = tapped;
            renderPages();
            return;
        }
        if (selectedForSwap == tapped) {
            selectedForSwap = null;
            renderPages();
            return;
        }
        int ia = allApps.indexOf(selectedForSwap);
        int ib = allApps.indexOf(tapped);
        if (ia >= 0 && ib >= 0) {
            Collections.swap(allApps, ia, ib);
            saveCurrentOrder();
            selectedForSwap = null;
            pickDockApps();
            renderPages();
            renderDock();
        }
    }

    private void togglePinDock(AppEntry app) {
        List<String> saved = getSavedDockPkgs();
        if (saved.isEmpty()) {
            for (AppEntry d : dockApps) saved.add(d.pkg);
        }
        if (saved.contains(app.pkg)) {
            saved.remove(app.pkg);
        } else {
            if (saved.size() >= 4) saved.remove(saved.size() - 1);
            saved.add(app.pkg);
        }
        saveDockPkgs(saved);
        pickDockApps();
        renderPages();
        renderDock();
    }

    private void pickDockApps() {
        dockApps.clear();
        gridApps.clear();
        List<String> saved = getSavedDockPkgs();
        List<AppEntry> picked = new ArrayList<AppEntry>();
        for (String sp : saved) {
            if (picked.size() >= 4) break;
            for (AppEntry e : allApps) {
                if (e.pkg.equals(sp) && !picked.contains(e)) {
                    picked.add(e);
                    break;
                }
            }
        }
        String[] preferred = new String[] {
                "dialer", "phone", "contacts",
                "mms", "messaging", "whatsapp", "telegram",
                "chrome", "browser", "firefox",
                "camera"
        };
        for (String kw : preferred) {
            if (picked.size() >= 4) break;
            for (AppEntry e : allApps) {
                if (picked.contains(e)) continue;
                String lp = (e.pkg + " " + e.label).toLowerCase(Locale.ROOT);
                if (lp.contains(kw)) {
                    picked.add(e);
                    break;
                }
            }
        }
        for (AppEntry e : allApps) {
            if (picked.size() >= 4) break;
            if (!picked.contains(e)) picked.add(e);
        }
        dockApps.addAll(picked);
        for (AppEntry e : allApps) {
            if (!dockApps.contains(e)) gridApps.add(e);
        }
    }

    private void renderPages() {
        pagesContainer.removeAllViews();
        final int screenW = getResources().getDisplayMetrics().widthPixels;

        List<List<AppEntry>> chunks = new ArrayList<List<AppEntry>>();
        int idx = 0;
        // Page 0 (with top widgets)
        int end0 = Math.min(gridApps.size(), FIRST_PAGE_ITEMS);
        chunks.add(new ArrayList<AppEntry>(gridApps.subList(0, end0)));
        idx = end0;
        while (idx < gridApps.size()) {
            int end = Math.min(gridApps.size(), idx + OTHER_PAGE_ITEMS);
            chunks.add(new ArrayList<AppEntry>(gridApps.subList(idx, end)));
            idx = end;
        }
        pageCount = Math.max(1, chunks.size());

        for (int p = 0; p < chunks.size(); p++) {
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            if (p == 0) {
                page.addView(buildTopWidgets(), new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            } else {
                page.addView(new Space(this), new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(10)));
            }

            GridLayout grid = new GridLayout(this);
            grid.setColumnCount(COLS);
            int ghMargin = Math.round(screenW * 0.055f);
            grid.setPadding(ghMargin, dp(4), ghMargin, dp(8));

            for (AppEntry app : chunks.get(p)) {
                View tile = buildAppTile(app, true);
                GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
                glp.width = 0;
                glp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
                glp.bottomMargin = dp(14);
                grid.addView(tile, glp);
            }
            page.addView(grid, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            pagesContainer.addView(page, new LinearLayout.LayoutParams(
                    screenW, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        if (currentPage >= pageCount) currentPage = pageCount - 1;
        updateDots();
        updateWidgets();
    }

    private void renderDock() {
        dockRow.removeAllViews();
        for (int i = 0; i < dockApps.size(); i++) {
            View tile = buildAppTile(dockApps.get(i), false);
            dockRow.addView(tile, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    private void animateToPage(int targetPage, int pageW) {
        if (pager == null) return;
        if (pageAnimator != null) pageAnimator.cancel();
        int startX = pager.getScrollX();
        int endX = targetPage * pageW;
        if (startX == endX) return;
        pageAnimator = ValueAnimator.ofInt(startX, endX);
        pageAnimator.setDuration(240L);
        pageAnimator.setInterpolator(IOS_EASE);
        pageAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                if (pager != null) pager.scrollTo((Integer) animation.getAnimatedValue(), 0);
            }
        });
        pageAnimator.start();
        if (targetPage != currentPage) {
            currentPage = targetPage;
            updateDots();
        }
    }

    private void updateDots() {
        dotsRow.removeAllViews();
        if (pageCount <= 1) return;
        int maxDots = Math.min(9, pageCount);
        int activeDot = Math.min(currentPage, maxDots - 1);
        for (int i = 0; i < maxDots; i++) {
            final int targetIdx = i;
            View d = new View(this);
            GradientDrawable gd = new GradientDrawable();
            gd.setShape(GradientDrawable.OVAL);
            gd.setColor(i == activeDot ? 0xFFFFFFFF : 0x66FFFFFF);
            d.setBackground(gd);
            d.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    if (pager != null && pager.getWidth() > 0) {
                        animateToPage(targetIdx, pager.getWidth());
                    }
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(6), dp(6));
            lp.leftMargin = dp(4);
            lp.rightMargin = dp(4);
            dotsRow.addView(d, lp);
        }
    }

    private View buildAppTile(final AppEntry app, boolean showLabel) {
        final LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(dp(4), dp(2), dp(4), dp(2));

        int iconSize = dp(showLabel ? 58 : 56);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(app.icon);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable iconBg = new GradientDrawable();
        iconBg.setColor(0x22000000);
        iconBg.setCornerRadius(Math.round(iconSize * 0.225f));
        iv.setBackground(iconBg);
        clipSquircle(iv, Math.round(iconSize * 0.225f));
        tile.addView(iv, new LinearLayout.LayoutParams(iconSize, iconSize));

        if (showLabel) {
            TextView tv = new TextView(this);
            tv.setText(app.label);
            tv.setTextColor(0xFFFFFFFF);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            tv.setGravity(Gravity.CENTER);
            tv.setMaxLines(1);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setShadowLayer(2f, 0f, 1f, 0x80000000);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.topMargin = dp(4);
            tile.addView(tv, tlp);
        }

        tile.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                int act = event.getActionMasked();
                if (act == MotionEvent.ACTION_DOWN) {
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    v.animate().cancel();
                    v.animate().scaleX(0.92f).scaleY(0.92f).alpha(0.85f).setDuration(80L)
                            .setInterpolator(IOS_EASE).start();
                } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                    v.animate().cancel();
                    v.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(180L)
                            .setInterpolator(IOS_EASE).start();
                }
                return false;
            }
        });

        if (showLabel) {
            tile.setOnDragListener(new View.OnDragListener() {
                @Override
                public boolean onDrag(View v, DragEvent ev) {
                    if (!(ev.getLocalState() instanceof AppEntry)) return false;
                    if (ev.getAction() == DragEvent.ACTION_DRAG_LOCATION) {
                        flipPageAtEdge(v, ev.getX());
                    } else if (ev.getAction() == DragEvent.ACTION_DROP) {
                        final AppEntry dragged = (AppEntry) ev.getLocalState();
                        // Rebuild after the drag dispatch has finished
                        v.post(new Runnable() {
                            @Override public void run() { moveApp(dragged, app); }
                        });
                    }
                    return true;
                }
            });
        }

        if (editMode && showLabel) {
            if (selectedForSwap == app) {
                tile.setScaleX(1.12f);
                tile.setScaleY(1.12f);
                GradientDrawable selRing = new GradientDrawable();
                selRing.setColor(0x280A84FF);
                selRing.setCornerRadius(dp(16));
                selRing.setStroke(dp(2), 0xFF0A84FF);
                tile.setBackground(selRing);
            } else {
                final float baseRot = (Math.abs(app.pkg.hashCode()) % 2 == 0) ? 1.8f : -1.8f;
                tile.setRotation(baseRot);
                final Runnable[] jiggle = new Runnable[1];
                jiggle[0] = new Runnable() {
                    boolean dir = false;
                    @Override
                    public void run() {
                        if (!editMode || !tile.isAttachedToWindow()) {
                            tile.setRotation(0f);
                            return;
                        }
                        dir = !dir;
                        tile.animate().rotation(dir ? -baseRot : baseRot).setDuration(140L)
                                .withEndAction(jiggle[0]).start();
                    }
                };
                tile.postDelayed(jiggle[0], Math.abs(app.pkg.hashCode()) % 120L);
            }
        }

        tile.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (editMode) {
                    handleEditTap(app);
                } else {
                    launchAppFromView(app, v);
                }
            }
        });

        tile.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                if (editMode && showLabel) {
                    v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    v.startDragAndDrop(null, new View.DragShadowBuilder(v), app, 0);
                    return true;
                }
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                showAppMenu(app);
                return true;
            }
        });

        return tile;
    }

    private void showAppMenu(final AppEntry app) {
        final android.app.Dialog[] dlgRef = new android.app.Dialog[1];
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF51C1C1E);
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), 0x26FFFFFF);
        sheet.setBackground(bg);

        // Header: icon + app name
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(dp(18), dp(14), dp(18), dp(12));
        ImageView hiv = new ImageView(this);
        hiv.setImageDrawable(app.icon);
        hiv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        clipSquircle(hiv, dp(8));
        hdr.addView(hiv, new LinearLayout.LayoutParams(dp(30), dp(30)));
        TextView htv = new TextView(this);
        htv.setText(app.label);
        htv.setTextColor(0xFFF2F2F7);
        htv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        htv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        htv.setPadding(dp(12), 0, 0, 0);
        htv.setMaxLines(1);
        htv.setEllipsize(TextUtils.TruncateAt.END);
        hdr.addView(htv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sheet.addView(hdr);

        addMenuDivider(sheet);
        addMenuRow(sheet, "Открыть", 0xFFF2F2F7, new Runnable() {
            @Override public void run() { if (dlgRef[0] != null) dlgRef[0].dismiss(); launchApp(app); }
        });
        addMenuDivider(sheet);
        addMenuRow(sheet, "Изменить порядок", 0xFF0A84FF, new Runnable() {
            @Override public void run() { if (dlgRef[0] != null) dlgRef[0].dismiss(); enterEditMode(app); }
        });
        addMenuDivider(sheet);
        boolean inDock = dockApps.contains(app);
        addMenuRow(sheet, inDock ? "Убрать из Дока" : "Закрепить в Доке", 0xFFF2F2F7, new Runnable() {
            @Override public void run() { if (dlgRef[0] != null) dlgRef[0].dismiss(); togglePinDock(app); }
        });
        addMenuDivider(sheet);
        addMenuRow(sheet, "О приложении", 0xFFF2F2F7, new Runnable() {
            @Override public void run() {
                if (dlgRef[0] != null) dlgRef[0].dismiss();
                try {
                    Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                    i.setData(Uri.parse("package:" + app.pkg));
                    startActivity(i);
                } catch (Exception ignored) {}
            }
        });
        if (!app.isSystem) {
            addMenuDivider(sheet);
            addMenuRow(sheet, "Удалить", 0xFFFF453A, new Runnable() {
                @Override public void run() {
                    if (dlgRef[0] != null) dlgRef[0].dismiss();
                    try {
                        Intent i = new Intent(Intent.ACTION_DELETE);
                        i.setData(Uri.parse("package:" + app.pkg));
                        startActivity(i);
                    } catch (Exception ignored) {}
                }
            });
        }

        android.app.Dialog dlg = new android.app.Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setContentView(sheet);
        dlgRef[0] = dlg;
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dlg.getWindow().setDimAmount(0.55f);
        }
        dlg.show();
        if (dlg.getWindow() != null) {
            int w = Math.min(dp(270), getResources().getDisplayMetrics().widthPixels - dp(64));
            dlg.getWindow().setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        sheet.setAlpha(0f);
        sheet.setScaleX(0.88f);
        sheet.setScaleY(0.88f);
        sheet.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(220L).setInterpolator(IOS_EASE).withLayer().start();
    }

    private void addMenuDivider(LinearLayout parent) {
        View line = new View(this);
        line.setBackgroundColor(0x1EFFFFFF);
        parent.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.5f))));
    }

    private void addMenuRow(LinearLayout parent, String label, int color, final Runnable action) {
        TextView row = new TextView(this);
        row.setText(label);
        row.setTextColor(color);
        row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        row.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        row.setPadding(dp(18), dp(14), dp(18), dp(14));
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                action.run();
            }
        });
        parent.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void launchAppFromView(AppEntry app, View anchor) {
        long now = System.currentTimeMillis();
        if (now - lastAppLaunchMs < 300L) return;
        lastAppLaunchMs = now;
        try {
            android.content.SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
            String fk = "freq_" + app.pkg;
            sp.edit().putInt(fk, sp.getInt(fk, 0) + 1).apply();
        } catch (Exception ignored) {}
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_LAUNCHER);
            i.setClassName(app.pkg, app.cls);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            if (anchor != null && anchor.getWidth() > 0 && anchor.getHeight() > 0) {
                ActivityOptions opts = ActivityOptions.makeScaleUpAnimation(
                        anchor, 0, 0, anchor.getWidth(), anchor.getHeight());
                startActivity(i, opts.toBundle());
            } else {
                startActivity(i);
            }
        } catch (Exception ignored) {
            launchApp(app);
        }
    }

    private void launchApp(AppEntry app) {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_LAUNCHER);
            i.setClassName(app.pkg, app.cls);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);
        } catch (Exception ignored) {
            try {
                Intent fallback = getPackageManager().getLaunchIntentForPackage(app.pkg);
                if (fallback != null) startActivity(fallback);
            } catch (Exception ignored2) {}
        }
    }

    private void updateWidgets() {
        Locale loc = Locale.getDefault();
        Date now = Calendar.getInstance().getTime();
        if (wMonth != null) wMonth.setText(new SimpleDateFormat("LLL", loc).format(now).replace(".", "").toUpperCase(loc));
        if (wDay != null) wDay.setText(new SimpleDateFormat("d", loc).format(now));
        if (wWeekday != null) {
            String dow = new SimpleDateFormat("EEEE", loc).format(now);
            if (dow.length() > 1) dow = Character.toUpperCase(dow.charAt(0)) + dow.substring(1);
            wWeekday.setText(dow);
        }
        if (wBattery != null) {
            if (batteryPct >= 0) wBattery.setText(batteryPct + (batteryCharging ? "% +" : "%"));
            else wBattery.setText("—");
        }
        if (wAlarm != null) {
            String alarmText = "Настройки AOD →";
            try {
                AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
                AlarmManager.AlarmClockInfo info = am == null ? null : am.getNextAlarmClock();
                if (info != null) {
                    boolean h24 = DateFormat.is24HourFormat(this);
                    alarmText = "Будильник " + new SimpleDateFormat(h24 ? "HH:mm" : "h:mm", loc)
                            .format(new Date(info.getTriggerTime()));
                }
            } catch (Exception ignored) {}
            wAlarm.setText(alarmText);
        }
    }

    private void readBattery(Intent i) {
        if (i == null) return;
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        if (level >= 0 && scale > 0) batteryPct = Math.round(level * 100f / scale);
        int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        batteryCharging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL;
    }

    private void playUnlockCascade() {
        homeLayer.animate().cancel();
        homeLayer.setAlpha(0.55f);
        homeLayer.setScaleX(1.06f);
        homeLayer.setScaleY(1.06f);
        homeLayer.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(340L)
                .setInterpolator(IOS_EASE)
                .withLayer()
                .start();
    }

    private void clipSquircle(View v, final int radiusPx) {
        v.setClipToOutline(true);
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
            }
        });
    }

    private GradientDrawable glassCardBg(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(22));
        d.setStroke(dp(1), 0x22FFFFFF);
        return d;
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(pkgReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(pkgReceiver, f);

        updateWidgets();

        long sinceUnlock = System.currentTimeMillis() - lastUnlockAt;
        if (firstLaunch || (lastUnlockAt > 0L && sinceUnlock < 2200L)) {
            firstLaunch = false;
            lastUnlockAt = 0L;
            playUnlockCascade();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        try { unregisterReceiver(pkgReceiver); } catch (Exception ignored) {}
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (spotlightOverlay != null && spotlightOverlay.getVisibility() == View.VISIBLE) {
            closeSpotlight();
        }
        if (editMode) {
            exitEditMode();
        }
        playUnlockCascade();
    }

    @Override
    public void onBackPressed() {
        if (spotlightOverlay != null && spotlightOverlay.getVisibility() == View.VISIBLE) {
            closeSpotlight();
        } else if (editMode) {
            exitEditMode();
        }
        // Real launchers ignore Back on the Home screen.
    }
}
