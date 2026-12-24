package com.kaelthr.xinxia;

import android.app.Notification;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import java.util.Collections;
import java.util.Set;

public class XinxiaListenerService extends NotificationListenerService {
    public static final String ACTION_REFRESH = "com.kaelthr.xinxia.REFRESH";
    private static final String TAG = "Xinxia";

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        try {
            StatusBarNotification[] active = getActiveNotifications();
            if (active != null) {
                for (StatusBarNotification sbn : active) {
                    if (sbn == null || sbn.getNotification() == null) {
                        continue;
                    }
                    NotificationLauncher.remember(sbn.getKey(), sbn.getNotification().contentIntent);
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "onListenerConnected failed", e);
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) {
            return;
        }
        try {
            String pkg = sbn.getPackageName();
            if (pkg == null || getPackageName().equals(pkg)) {
                return;
            }
            Notification n = sbn.getNotification();
            if (n == null) {
                return;
            }
            int flags = n.flags;
            if ((flags & Notification.FLAG_ONGOING_EVENT) != 0
                    || (flags & Notification.FLAG_FOREGROUND_SERVICE) != 0
                    || (flags & Notification.FLAG_GROUP_SUMMARY) != 0
                    || !sbn.isClearable()) {
                return;
            }
            SharedPreferences prefs = getSharedPreferences("settings", MODE_PRIVATE);
            Set<String> excluded = prefs.getStringSet("excluded", Collections.<String>emptySet());
            if (excluded != null && excluded.contains(pkg)) {
                return;
            }
            Bundle extras = n.extras;
            if (extras == null) {
                return;
            }
            CharSequence title = extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
            if (text == null || text.length() == 0) {
                text = extras.getCharSequence(Notification.EXTRA_TEXT);
            }
            if (text == null || text.length() == 0) {
                text = extras.getCharSequence(Notification.EXTRA_SUB_TEXT);
            }
            if ((title == null || title.length() == 0) && (text == null || text.length() == 0)) {
                return;
            }
            String label = appLabel(pkg);
            String titleText = toStr(title);
            String bodyText = toStr(text);
            if (SpamFilter.isSpam(this, titleText, bodyText, label)) {
                SpamFilter.recordFiltered(this);
                return;
            }
            String category = CategoryClassifier.classify(titleText, bodyText);
            boolean pinned = PinRules.matches(this, titleText, bodyText, label);
            boolean actionNeeded = TodoClassifier.needsAction(titleText, bodyText);
            String key = sbn.getKey();
            if (key == null || key.trim().isEmpty()) {
                key = pkg + "|" + titleText + "|" + bodyText;
            }
            NotificationStore store = new NotificationStore(this);
            try {
                store.save(pkg, label, titleText, bodyText,
                        sbn.getPostTime(), key, category, pinned, actionNeeded);
            } finally {
                store.close();
            }
            NotificationLauncher.remember(key, n.contentIntent);
            sendBroadcast(new Intent(ACTION_REFRESH).setPackage(getPackageName()));
        } catch (Exception e) {
            Log.w(TAG, "onNotificationPosted failed", e);
        }
    }

    private static String toStr(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }

    private String appLabel(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return ai.loadLabel(pm).toString();
        } catch (Exception e) {
            return pkg;
        }
    }
}
