package com.buddyapps.aod;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Reads lock-screen notifications (grouped like iOS) and active media session (Now Playing). */
public class NotifService extends NotificationListenerService {

    public static class Item {
        public String pkg, app, title, text;
        public long time;
        public int count = 1;
        public boolean isPrivate;
        public Drawable icon;
        public PendingIntent contentIntent;
    }

    public static class MediaInfo {
        public String pkg, title, artist;
        public Bitmap art;
        public boolean playing;
        public long durationMs;
        public long positionMs;
        public long positionTimeElapsed;
    }

    static volatile List<Item> items = new ArrayList<>();
    static volatile int totalCount = 0;
    static volatile MediaInfo media = null;
    static volatile MediaController activeController = null;
    static volatile Runnable onChange;

    private final Map<String, Drawable> iconCache = new LinkedHashMap<>();
    private final Map<String, String> labelCache = new LinkedHashMap<>();

    static boolean hasAccess(Context context) {
        try {
            String flat = android.provider.Settings.Secure.getString(
                    context.getContentResolver(), "enabled_notification_listeners");
            return flat != null && flat.contains(context.getPackageName());
        } catch (Exception e) { return false; }
    }

    static void togglePlayPause() {
        MediaController mc = activeController;
        if (mc == null) return;
        PlaybackState state = mc.getPlaybackState();
        if (state != null && state.getState() == PlaybackState.STATE_PLAYING) mc.getTransportControls().pause();
        else mc.getTransportControls().play();
    }

    static void skipNext() { if (activeController != null) activeController.getTransportControls().skipToNext(); }
    static void skipPrev() { if (activeController != null) activeController.getTransportControls().skipToPrevious(); }

    @Override public void onListenerConnected() { refresh(); }
    @Override public void onNotificationPosted(StatusBarNotification sbn) { refresh(); }
    @Override public void onNotificationRemoved(StatusBarNotification sbn) { refresh(); }

    private void refresh() {
        refreshMedia();
        Map<String, Item> grouped = new LinkedHashMap<>();
        int total = 0;
        try {
            StatusBarNotification[] active = getActiveNotifications();
            if (active != null) {
                List<Item> raw = new ArrayList<>();
                for (StatusBarNotification sbn : active) {
                    Item item = toItem(sbn);
                    if (item != null) raw.add(item);
                }
                Collections.sort(raw, new Comparator<Item>() {
                    @Override public int compare(Item a, Item b) { return Long.compare(b.time, a.time); }
                });
                total = raw.size();
                for (Item it : raw) {
                    Item existing = grouped.get(it.pkg);
                    if (existing == null) grouped.put(it.pkg, it);
                    else existing.count += 1;
                }
            }
        } catch (Exception ignored) {}
        List<Item> list = new ArrayList<>(grouped.values());
        if (list.size() > 4) list = list.subList(0, 4);
        items = list;
        totalCount = total;
        Runnable cb = onChange;
        if (cb != null) { try { cb.run(); } catch (Exception ignored) {} }
    }

    private void refreshMedia() {
        try {
            MediaSessionManager msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm == null) { media = null; activeController = null; return; }
            List<MediaController> sessions = msm.getActiveSessions(new ComponentName(this, NotifService.class));
            MediaController chosen = null;
            for (MediaController mc : sessions) {
                PlaybackState st = mc.getPlaybackState();
                if (st != null && st.getState() == PlaybackState.STATE_PLAYING) { chosen = mc; break; }
                if (chosen == null && st != null && st.getState() == PlaybackState.STATE_PAUSED) chosen = mc;
            }
            activeController = chosen;
            if (chosen == null) { media = null; return; }
            MediaMetadata meta = chosen.getMetadata();
            if (meta == null) { media = null; return; }
            String title = meta.getString(MediaMetadata.METADATA_KEY_TITLE);
            if (TextUtils.isEmpty(title)) { media = null; return; }
            MediaInfo info = new MediaInfo();
            info.pkg = chosen.getPackageName();
            info.title = title;
            String artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST);
            info.artist = artist == null ? "" : artist;
            info.art = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (info.art == null) info.art = meta.getBitmap(MediaMetadata.METADATA_KEY_ART);
            PlaybackState st = chosen.getPlaybackState();
            info.playing = st != null && st.getState() == PlaybackState.STATE_PLAYING;
            info.durationMs = meta.getLong(MediaMetadata.METADATA_KEY_DURATION);
            if (st != null) {
                info.positionMs = st.getPosition();
                info.positionTimeElapsed = st.getLastPositionUpdateTime();
                if (info.positionTimeElapsed <= 0) info.positionTimeElapsed = SystemClock.elapsedRealtime();
            }
            media = info;
        } catch (Exception e) { media = null; activeController = null; }
    }

    private Item toItem(StatusBarNotification sbn) {
        try {
            Notification n = sbn.getNotification();
            if (n == null) return null;
            String pkg = sbn.getPackageName();
            if (pkg == null || pkg.equals(getPackageName()) || pkg.equals("android")) return null;
            if ((n.flags & Notification.FLAG_ONGOING_EVENT) != 0) return null;
            if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return null;
            if (n.visibility == Notification.VISIBILITY_SECRET) return null;
            RankingMap rankings = getCurrentRanking();
            if (rankings != null) {
                Ranking r = new Ranking();
                if (rankings.getRanking(sbn.getKey(), r) && (r.getImportance() <= NotificationManager.IMPORTANCE_MIN
                        || r.isAmbient() || r.getLockscreenVisibilityOverride() == Notification.VISIBILITY_SECRET)) return null;
            }
            Bundle extras = n.extras;
            if (extras == null) return null;
            String title = getText(extras, Notification.EXTRA_TITLE);
            String text = getText(extras, Notification.EXTRA_TEXT);
            if (TextUtils.isEmpty(title) && TextUtils.isEmpty(text)) return null;
            Item item = new Item();
            item.pkg = pkg;
            item.title = title;
            item.text = text;
            item.time = sbn.getPostTime();
            item.isPrivate = (n.visibility == Notification.VISIBILITY_PRIVATE);
            item.contentIntent = n.contentIntent;
            item.app = getAppLabel(pkg);
            item.icon = getAppIcon(pkg);
            if (item.icon == null && n.getLargeIcon() != null) {
                try { item.icon = n.getLargeIcon().loadDrawable(this); } catch (Exception ignored) {}
            }
            if (item.icon == null && n.getSmallIcon() != null) {
                try {
                    Drawable sm = n.getSmallIcon().loadDrawable(this);
                    if (sm != null) {
                        sm = sm.mutate();
                        sm.setTint(0xF2FFFFFF);
                        item.icon = sm;
                    }
                } catch (Exception ignored) {}
            }
            return item;
        } catch (Exception e) { return null; }
    }

    private static String getText(Bundle extras, String key) {
        CharSequence value = extras.getCharSequence(key);
        return value == null ? "" : value.toString();
    }

    private String getAppLabel(String pkg) {
        if (labelCache.containsKey(pkg)) return labelCache.get(pkg);
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            String label = String.valueOf(pm.getApplicationLabel(info));
            if (!TextUtils.isEmpty(label) && !label.equals(pkg)) {
                labelCache.put(pkg, label);
                return label;
            }
        } catch (Exception ignored) {}
        String friendly = friendlyPackageName(pkg);
        labelCache.put(pkg, friendly);
        return friendly;
    }

    private String friendlyPackageName(String pkg) {
        if (pkg == null) return "Приложение";
        String low = pkg.toLowerCase(Locale.ROOT);
        if (low.contains("googlequicksearchbox")) return "Google";
        if (low.contains("youtube")) return "YouTube";
        if (low.contains("whatsapp")) return "WhatsApp";
        if (low.contains("telegram") || low.contains("messenger.t")) return "Telegram";
        if (low.contains("instagram")) return "Instagram";
        if (low.contains("android.gm")) return "Gmail";
        if (low.contains("vending")) return "Google Play";
        if (low.contains("chrome")) return "Chrome";
        if (low.contains("spotify")) return "Spotify";
        if (low.contains("calendar")) return "Календарь";
        int dot = pkg.lastIndexOf('.');
        String last = dot >= 0 && dot < pkg.length() - 1 ? pkg.substring(dot + 1) : pkg;
        if (last.length() > 1) return Character.toUpperCase(last.charAt(0)) + last.substring(1);
        return pkg;
    }

    private Drawable getAppIcon(String pkg) {
        if (iconCache.containsKey(pkg)) return iconCache.get(pkg);
        try {
            Drawable icon = getPackageManager().getApplicationIcon(pkg);
            if (icon != null) { icon = icon.mutate(); iconCache.put(pkg, icon); }
            return icon;
        } catch (Exception e) { return null; }
    }
}
