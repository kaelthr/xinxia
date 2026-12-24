package com.kaelthr.xinxia;

import android.content.Context;

public class CleanupRules {
    private static final String PREFS = "settings";
    private static final String KEY = "cleanup_hours";
    public static final int[] OPTIONS = new int[]{1, 24, 168};

    public static int hours(Context context) {
        int h = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY, 24);
        return h > 0 ? h : 24;
    }

    public static void save(Context context, int hours) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(KEY, hours).apply();
    }

    public static String label(Context context) {
        int h = hours(context);
        if (h == 1) {
            return "1 小时";
        }
        if (h == 168) {
            return "7 天";
        }
        if (h == 24) {
            return "24 小时";
        }
        if (h % 24 == 0) {
            return (h / 24) + " 天";
        }
        return h + " 小时";
    }
}
