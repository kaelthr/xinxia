package com.kaelthr.xinxia;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class SpamFilter {
    private static final String PREFS = "settings";
    private static final String KEY = "spam_keywords";
    private static final String COUNT_KEY = "spam_filtered_count";
    private static final String LEGACY_DEFAULT =
            "广告\n推广\n中奖\n贷款\n博彩\n刷单\n返利\n免费领取\n点击领取\n退订\n代开发票\n日赚\n兼职刷单\n低息贷款\n高额返利\n加微信领";
    public static String raw(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!p.getBoolean("spam_rules_migrated", false)) {
            String old = p.getString(KEY, "");
            if (normalize(old).equals(normalize(LEGACY_DEFAULT))) {
                p.edit().putString(KEY, "").putBoolean("spam_rules_migrated", true).apply();
                return "";
            }
            p.edit().putBoolean("spam_rules_migrated", true).apply();
        }
        String raw = p.getString(KEY, "");
        return raw == null ? "" : raw;
    }

    public static List<String> keywords(Context context) {
        List<String> out = new ArrayList<>();
        for (String line : raw(context).split("[\\r\\n,，]+")) {
            String k = line.trim();
            if (!k.isEmpty()) {
                out.add(k);
            }
        }
        return out;
    }

    public static void save(Context context, String raw) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY, normalize(raw))
                .apply();
    }

    public static String normalize(String raw) {
        Set<String> seen = new LinkedHashSet<>();
        if (raw != null) {
            for (String line : raw.split("[\\r\\n,，]+")) {
                String k = line.trim();
                if (!k.isEmpty()) {
                    seen.add(k);
                }
            }
        }
        StringBuilder sb = new StringBuilder();
        for (String k : seen) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(k);
        }
        return sb.toString();
    }

    public static boolean isSpam(Context context, String title, String text, String label) {
        String hay = ((title == null ? "" : title) + " "
                + (text == null ? "" : text) + " "
                + (label == null ? "" : label)).toLowerCase();
        for (String k : keywords(context)) {
            if (hay.contains(k.toLowerCase())) {
                return true;
            }
        }
        return false;
    }

    public static void recordFiltered(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        p.edit().putInt(COUNT_KEY, p.getInt(COUNT_KEY, 0) + 1).apply();
    }

    public static int filteredCount(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(COUNT_KEY, 0);
    }
}
