package com.kaelthr.xinxia;

import android.content.Context;

public class TrashRules {
    private static final String PREFS = "settings";
    private static final String KEY = "trash_keep_days";

    public static int days(Context context) {
        int days = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY, 7);
        if (days < 1 || days > 365) {
            return 7;
        }
        return days;
    }

    public static void save(Context context, int days) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(KEY, days).apply();
    }

    public static String label(Context context) {
        return days(context) + " 天";
    }
}
