package com.kaelthr.xinxia;

import android.app.PendingIntent;
import android.content.Context;

import java.util.LinkedHashMap;
import java.util.Map;

public class NotificationLauncher {
    private static final int MAX = 200;
    private static final LinkedHashMap<String, PendingIntent> CACHE =
            new LinkedHashMap<String, PendingIntent>(32, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, PendingIntent> eldest) {
                    return size() > MAX;
                }
            };

    public static void remember(String key, PendingIntent intent) {
        if (key == null || key.trim().isEmpty() || intent == null) {
            return;
        }
        synchronized (CACHE) {
            CACHE.put(key, intent);
        }
    }

    public static boolean launch(Context context, String key) {
        if (key == null) {
            return false;
        }
        PendingIntent intent;
        synchronized (CACHE) {
            intent = CACHE.get(key);
        }
        if (intent == null) {
            return false;
        }
        try {
            intent.send();
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
