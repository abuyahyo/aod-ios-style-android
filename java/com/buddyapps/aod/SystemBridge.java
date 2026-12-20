package com.buddyapps.aod;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.provider.Settings;

/**
 * Helper for elevated non-root capabilities via ADB / Shizuku (WRITE_SECURE_SETTINGS).
 * Zero external libraries required.
 */
final class SystemBridge {

    static final String PERM_WRITE_SECURE = "android.permission.WRITE_SECURE_SETTINGS";
    static final String GRANT_CMD = "adb shell pm grant com.buddyapps.aod android.permission.WRITE_SECURE_SETTINGS";
    static final String SHIZUKU_CMD = "pm grant com.buddyapps.aod android.permission.WRITE_SECURE_SETTINGS";

    private SystemBridge() {}

    static boolean hasWriteSecureSettings(Context context) {
        try {
            return context.checkSelfPermission(PERM_WRITE_SECURE) == PackageManager.PERMISSION_GRANTED;
        } catch (Exception e) {
            return false;
        }
    }

    /** Attempts to disable stock Android/OEM Always-On Display so our app doesn't conflict. */
    static boolean setSystemAodEnabled(Context context, boolean enabled) {
        if (!hasWriteSecureSettings(context)) return false;
        try {
            Settings.Secure.putInt(context.getContentResolver(), "doze_always_on", enabled ? 1 : 0);
            Diag.log(context, "Системный AOD: " + (enabled ? "вкл" : "выкл"));
            return true;
        } catch (Exception e) {
            Diag.log(context, "Ошибка WRITE_SECURE_SETTINGS: " + e.getMessage());
            return false;
        }
    }

    static final String SHIZUKU_PKG = "moe.shizuku.privileged.api";

    static boolean isShizukuInstalled(Context context) {
        try {
            context.getPackageManager().getPackageInfo(SHIZUKU_PKG, 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static boolean launchShizuku(Context context) {
        try {
            Intent i = context.getPackageManager().getLaunchIntentForPackage(SHIZUKU_PKG);
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(i);
                return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    static boolean openDeveloperOptions(Context context) {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(i);
            return true;
        } catch (Exception ignored) {
            try {
                Intent s = new Intent(Settings.ACTION_SETTINGS);
                s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(s);
                return true;
            } catch (Exception ignored2) {}
        }
        return false;
    }

    static int getSystemAodState(Context context) {
        try {
            return Settings.Secure.getInt(context.getContentResolver(), "doze_always_on", -1);
        } catch (Exception e) {
            return -1;
        }
    }
}
