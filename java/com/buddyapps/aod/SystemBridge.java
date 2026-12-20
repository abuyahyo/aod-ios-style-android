package com.buddyapps.aod;

import android.content.Context;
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

    static int getSystemAodState(Context context) {
        try {
            return Settings.Secure.getInt(context.getContentResolver(), "doze_always_on", -1);
        } catch (Exception e) {
            return -1;
        }
    }
}
