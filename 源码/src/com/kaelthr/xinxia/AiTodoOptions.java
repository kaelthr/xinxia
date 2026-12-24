package com.kaelthr.xinxia;

import android.content.Context;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class AiTodoOptions {
    private static final String PREFS = "settings";
    private static final String KEY = "ai_todo_auto_options";
    public static final String[] KEYS = {"work", "reply", "schedule", "skip_chat"};
    public static final String[] LABELS = {
            "只关注工作/学习相关消息",
            "只关注需要回复或确认的消息",
            "优先带时间/地点的安排",
            "忽略闲聊和表情"
    };
    public static final String[] PROMPTS = {
            "只关注工作/学习相关消息",
            "只关注需要回复或确认的消息",
            "优先处理带时间或地点的安排",
            "忽略闲聊和表情"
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
        return sb.toString();
    }
}
