package com.kaelthr.xinxia;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

public class AiTodoOptions {
    private static final String PREFS = "settings";
    private static final String KEY = "ai_todo_auto_options";
    private static final String CUSTOM_KEY = "ai_todo_auto_custom";
    private static final String CUSTOM_ENABLED_KEY = "ai_todo_auto_custom_enabled";
    public static final String[] KEYS = {"work", "reply", "schedule"};
    public static final String[] LABELS = {
            "只关注工作/学习相关消息",
            "只关注需要回复或确认的消息",
            "优先带时间/地点的安排"
    };
    public static final String[] PROMPTS = {
            "只关注工作/学习相关消息",
            "只关注需要回复或确认的消息",
            "优先处理带时间或地点的安排"
    };

    public static Set<String> selected(Context context) {
        Set<String> saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getStringSet(KEY, Collections.<String>emptySet());
        Set<String> out = new HashSet<>();
        if (saved != null) {
            for (String key : KEYS) {
                if (saved.contains(key)) {
                    out.add(key);
                }
            }
        }
        return out;
    }

    public static void save(Context context, Set<String> selected) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putStringSet(KEY, new HashSet<>(selected)).apply();
    }

    public static Set<String> custom(Context context) {
        Set<String> saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getStringSet(CUSTOM_KEY, Collections.<String>emptySet());
        return saved == null ? new LinkedHashSet<String>() : new LinkedHashSet<>(saved);
    }

    public static void saveCustom(Context context, Set<String> custom) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putStringSet(CUSTOM_KEY, new HashSet<>(custom)).apply();
    }

    public static Set<String> customEnabled(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!p.contains(CUSTOM_ENABLED_KEY)) {
            return custom(context);
        }
        Set<String> saved = p.getStringSet(CUSTOM_ENABLED_KEY, Collections.<String>emptySet());
        Set<String> custom = custom(context);
        Set<String> out = new LinkedHashSet<>();
        if (saved != null) {
            for (String text : custom) {
                if (saved.contains(text)) {
                    out.add(text);
                }
            }
        }
        return out;
    }

    public static void saveCustomEnabled(Context context, Set<String> enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putStringSet(CUSTOM_ENABLED_KEY, new HashSet<>(enabled)).apply();
    }

    public static String prompt(Context context) {
        Set<String> selected = selected(context);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < KEYS.length; i++) {
            if (selected.contains(KEYS[i])) {
                if (sb.length() > 0) {
                    sb.append("；");
                }
                sb.append(PROMPTS[i]);
            }
        }
        Set<String> enabled = customEnabled(context);
        for (String text : custom(context)) {
            if (text == null || text.trim().isEmpty() || !enabled.contains(text)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("；");
            }
            sb.append(text.trim());
        }
        return sb.toString();
    }
}
