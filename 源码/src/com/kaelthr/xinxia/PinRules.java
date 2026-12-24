package com.kaelthr.xinxia;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class PinRules {
    private static final String PREFS = "settings";
    private static final String KEY = "pin_keywords";
    private static final String LEGACY_DEFAULT =
            "验证码\n取件码\n开会\n会议\n老板\n客户\n账单\n还款\n截止\n紧急\n记得\n别迟到";
    public static String raw(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!p.getBoolean("pin_rules_migrated", false)) {
            String old = p.getString(KEY, "");
            if (normalize(old).equals(normalize(LEGACY_DEFAULT))) {
                p.edit().putString(KEY, "").putBoolean("pin_rules_migrated", true).apply();
                return "";
            }
            p.edit().putBoolean("pin_rules_migrated", true).apply();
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

    public static boolean matches(Context context, String title, String text, String label) {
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
}
