package com.buddyapps.aod;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.Context;
import android.graphics.Rect;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Optional root-free AccessibilityService that listens for system Lock Screen / Keyguard
 * updates and attempts to calibrate the exact vertical position of the system clock so
 * our AOD / StandBy overlay aligns smoothly with MagicOS / Android Keyguard.
 */
public class AodAccessibilityService extends AccessibilityService {

    private static final Pattern CLOCK_TIME_PATTERN = Pattern.compile("^\\d{1,2}:\\d{2}$");
    private static volatile boolean connected = false;
    private long lastScanMs = 0L;

    static boolean isConnected() {
        return connected;
    }

    static boolean isEnabledInSettings(Context context) {
        try {
            String enabled = Settings.Secure.getString(
                    context.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (TextUtils.isEmpty(enabled)) return false;
            return enabled.contains(context.getPackageName() + "/.AodAccessibilityService")
                    || enabled.contains(context.getPackageName() + "/" + AodAccessibilityService.class.getName());
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        connected = true;
        Diag.log(this, "Accessibility служба подключена");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        if (AodActivity.showing) return;

        CharSequence pkgCs = event.getPackageName();
        if (pkgCs == null) return;
        String pkg = pkgCs.toString();
        boolean isSystemUi = pkg.contains("systemui") || pkg.contains("keyguard") || pkg.contains("lockscreen");
        if (!isSystemUi) return;

        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        if (km == null || !km.isKeyguardLocked()) return;

        long now = System.currentTimeMillis();
        if (now - lastScanMs < 1500L) return;
        lastScanMs = now;

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        try {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            int screenH = dm.heightPixels;
            if (screenH <= 0) return;

            Rect foundClock = findClockNode(root, screenH);
            if (foundClock != null && foundClock.height() > 20) {
                float topRatio = (float) foundClock.top / (float) screenH;
                float heightRatio = (float) foundClock.height() / (float) screenH;
                if (topRatio >= 0.04f && topRatio <= 0.45f) {
                    AodService.setDetectedClockTopRatio(this, topRatio);
                    if (heightRatio >= 0.06f && heightRatio <= 0.35f) {
                        AodService.setDetectedClockHeightRatio(this, heightRatio);
                    }
                    Diag.log(this, "Часы системы: top=" + Math.round(topRatio * 100) + "% h=" + Math.round(heightRatio * 100) + "%");
                }
            }
        } catch (Exception ignored) {
        } finally {
            try {
                root.recycle();
            } catch (Exception ignored) {
            }
        }
    }

    private Rect findClockNode(AccessibilityNodeInfo node, int screenH) {
        if (node == null) return null;

        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);

        CharSequence textCs = node.getText();
        String viewId = node.getViewIdResourceName();
        String text = textCs == null ? "" : textCs.toString().trim();

        boolean matchesTime = !text.isEmpty() && CLOCK_TIME_PATTERN.matcher(text).matches();
        boolean matchesId = viewId != null && (viewId.toLowerCase(Locale.ROOT).contains("clock")
                || viewId.toLowerCase(Locale.ROOT).contains("time_view"));

        if ((matchesTime || matchesId)
                && bounds.top >= 0
                && bounds.bottom <= (int) (screenH * 0.55f)
                && bounds.height() >= screenH * 0.04f
                && bounds.width() >= 60) {
            return bounds;
        }

        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null) continue;
            try {
                Rect r = findClockNode(child, screenH);
                if (r != null) return r;
            } finally {
                try {
                    child.recycle();
                } catch (Exception ignored) {
                }
            }
        }
        return null;
    }

    @Override
    public void onInterrupt() {
        connected = false;
    }

    @Override
    public void onDestroy() {
        connected = false;
        super.onDestroy();
    }
}
