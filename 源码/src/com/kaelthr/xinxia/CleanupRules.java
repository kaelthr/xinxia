package com.kaelthr.xinxia;

import android.content.Context;

public class CleanupRules {
    private static final String PREFS = "settings";
    private static final String KEY = "cleanup_hours";
    public static final int[] OPTIONS = new int[]{1, 24, 168};

    public static int hours(Context context) {
        int h = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY, 24);
        for (int option : OPTIONS) {
            if (option == h) {
                return h;
            }
        }
        return 24;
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
        return "24 小时";
    }
}
