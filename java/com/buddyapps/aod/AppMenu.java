package com.buddyapps.aod;

import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Long-press context menu of an app icon. */
final class AppMenu {
static void show(final HomeLauncherActivity host, final AppEntry app) {
        final android.app.Dialog[] dlgRef = new android.app.Dialog[1];
        LinearLayout sheet = new LinearLayout(host);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF51C1C1E);
        bg.setCornerRadius(host.dp(18));
        bg.setStroke(host.dp(1), 0x26FFFFFF);
        sheet.setBackground(bg);

        // Header: icon + app name
        LinearLayout hdr = new LinearLayout(host);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(host.dp(18), host.dp(14), host.dp(18), host.dp(12));
        ImageView hiv = new ImageView(host);
        hiv.setImageDrawable(app.icon);
        hiv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        host.clipSquircle(hiv, host.dp(8));
        hdr.addView(hiv, new LinearLayout.LayoutParams(host.dp(30), host.dp(30)));
        TextView htv = new TextView(host);
        htv.setText(app.label);
        htv.setTextColor(0xFFF2F2F7);
        htv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        htv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        htv.setPadding(host.dp(12), 0, 0, 0);
        htv.setMaxLines(1);
        htv.setEllipsize(TextUtils.TruncateAt.END);
        hdr.addView(htv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sheet.addView(hdr);

        addMenuDivider(host, sheet);
        addMenuRow(host, sheet, "Открыть", 0xFFF2F2F7, new Runnable() {
            @Override public void run() { if (dlgRef[0] != null) dlgRef[0].dismiss(); host.launchApp(app); }
        });
        addMenuDivider(host, sheet);
        addMenuRow(host, sheet, "Изменить порядок", 0xFF0A84FF, new Runnable() {
            @Override public void run() { if (dlgRef[0] != null) dlgRef[0].dismiss(); host.enterEditMode(app); }
        });
        addMenuDivider(host, sheet);
        boolean inDock = host.dockApps.contains(app);
        addMenuRow(host, sheet, inDock ? "Убрать из Дока" : "Закрепить в Доке", 0xFFF2F2F7, new Runnable() {
            @Override public void run() { if (dlgRef[0] != null) dlgRef[0].dismiss(); host.togglePinDock(app); }
        });
        addMenuDivider(host, sheet);
        addMenuRow(host, sheet, "О приложении", 0xFFF2F2F7, new Runnable() {
            @Override public void run() {
                if (dlgRef[0] != null) dlgRef[0].dismiss();
                try {
                    Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                    i.setData(Uri.parse("package:" + app.pkg));
                    host.startActivity(i);
                } catch (Exception ignored) {}
            }
        });
        if (!app.isSystem) {
            addMenuDivider(host, sheet);
            addMenuRow(host, sheet, "Удалить", 0xFFFF453A, new Runnable() {
                @Override public void run() {
                    if (dlgRef[0] != null) dlgRef[0].dismiss();
                    try {
                        Intent i = new Intent(Intent.ACTION_DELETE);
                        i.setData(Uri.parse("package:" + app.pkg));
                        host.startActivity(i);
                    } catch (Exception ignored) {}
                }
            });
        }

        android.app.Dialog dlg = new android.app.Dialog(host);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setContentView(sheet);
        dlgRef[0] = dlg;
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dlg.getWindow().setDimAmount(0.55f);
        }
        dlg.show();
        if (dlg.getWindow() != null) {
            int w = Math.min(host.dp(270), host.getResources().getDisplayMetrics().widthPixels - host.dp(64));
            dlg.getWindow().setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        sheet.setAlpha(0f);
        sheet.setScaleX(0.88f);
        sheet.setScaleY(0.88f);
        sheet.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(220L).setInterpolator(host.IOS_EASE).withLayer().start();
    }

private static void addMenuDivider(HomeLauncherActivity host, LinearLayout parent) {
        View line = new View(host);
        line.setBackgroundColor(0x1EFFFFFF);
        parent.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, host.dp(0.5f))));
    }

private static void addMenuRow(HomeLauncherActivity host, LinearLayout parent, String label, int color, final Runnable action) {
        TextView row = new TextView(host);
        row.setText(label);
        row.setTextColor(color);
        row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        row.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        row.setPadding(host.dp(18), host.dp(14), host.dp(18), host.dp(14));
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
}
