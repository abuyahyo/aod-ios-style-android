package com.buddyapps.aod;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;

/** Saved order, dock pins and icon preparation. */
final class AppStore {
    /** Draws adaptive icons as a full square, so the squircle clip shapes them. */
    static Drawable fillSquare(Context ctx, Drawable d) {
        if (Build.VERSION.SDK_INT < 26
                || !(d instanceof android.graphics.drawable.AdaptiveIconDrawable)) return d;
        android.graphics.drawable.AdaptiveIconDrawable a =
                (android.graphics.drawable.AdaptiveIconDrawable) d;
        int size = Ui.dp(ctx, 60);
        int extra = size / 4; // adaptive layers are 1.5x the visible area
        android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(
                size, size, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(bmp);
        for (Drawable layer : new Drawable[] { a.getBackground(), a.getForeground() }) {
            if (layer == null) continue;
            layer.setBounds(-extra, -extra, size + extra, size + extra);
            layer.draw(c);
        }
        return new android.graphics.drawable.BitmapDrawable(ctx.getResources(), bmp);
    }

static List<String> getSavedDockPkgs(Context ctx) {
        List<String> out = new ArrayList<String>();
        String raw = ctx.getSharedPreferences(HomeLauncherActivity.PREFS, Context.MODE_PRIVATE).getString(HomeLauncherActivity.KEY_DOCK, "");
        if (!TextUtils.isEmpty(raw)) {
            for (String p : raw.split(",")) {
                if (!TextUtils.isEmpty(p)) out.add(p);
            }
        }
        return out;
    }

static void saveDockPkgs(Context ctx, List<String> pkgs) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pkgs.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(pkgs.get(i));
        }
        ctx.getSharedPreferences(HomeLauncherActivity.PREFS, Context.MODE_PRIVATE).edit().putString(HomeLauncherActivity.KEY_DOCK, sb.toString()).apply();
    }

static List<String> getSavedOrderPkgs(Context ctx) {
        List<String> out = new ArrayList<String>();
        String raw = ctx.getSharedPreferences(HomeLauncherActivity.PREFS, Context.MODE_PRIVATE).getString(HomeLauncherActivity.KEY_ORDER, "");
        if (!TextUtils.isEmpty(raw)) {
            for (String p : raw.split(",")) {
                if (!TextUtils.isEmpty(p)) out.add(p);
            }
        }
        return out;
    }
}
