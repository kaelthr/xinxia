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

import org.json.JSONObject;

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
            long savedId;
            NotificationStore store = new NotificationStore(this);
            try {
                savedId = store.save(pkg, label, titleText, bodyText,
                        sbn.getPostTime(), key, category, pinned, actionNeeded);
            } finally {
                store.close();
            }
            NotificationLauncher.remember(key, n.contentIntent);
            sendBroadcast(new Intent(ACTION_REFRESH).setPackage(getPackageName()));
            if (savedId > 0 && !pinned && !actionNeeded) {
                maybeAutoTodo(this, savedId, pkg, label, titleText, bodyText);
            }
        } catch (Exception e) {
            Log.w(TAG, "onNotificationPosted failed", e);
        }
    }

    private void maybeAutoTodo(final android.content.Context context, final long sourceId,
                               final String pkg, final String label, final String title, final String body) {
        SharedPreferences prefs = context.getSharedPreferences("settings", MODE_PRIVATE);
        Set<String> excluded = prefs.getStringSet("ai_todo_auto_excluded",
                Collections.<String>emptySet());
        if (!prefs.getBoolean("ai_todo_auto", false)
                || (excluded != null && excluded.contains(pkg))
                || !AiClient.isConfigured(context) || !AiClient.hasNetwork(context)) {
            if (prefs.getBoolean("ai_todo_auto", false)) {
                Log.d(TAG, "auto todo skipped: " + (AiClient.isConfigured(context)
                        ? "no network" : "ai not configured"));
            }
            return;
        }
        NotificationStore check = new NotificationStore(context);
        try {
            if (check.hasAiTodo(sourceId)) {
                return;
            }
        } finally {
            check.close();
        }
        String options = AiTodoOptions.prompt(context);
        String prompt = "你是信匣的待办整理助手。判断下面这条通知是否真的需要用户之后回复、决定、准备或记住去处理。"
                + "普通闲聊、广告、验证码、无需行动的信息不要生成待办。不要编造。"
                + (options.isEmpty() ? "" : "偏好：" + options + "。")
                + "只返回 JSON，不要解释、不要 markdown："
                + "需要时返回 {\"todo\":true,\"title\":\"简短待办标题，不要句号\",\"note\":\"来源和上下文\",\"category\":\"工作/社交/账单/快递/其他\"}；"
                + "不需要就返回 {\"todo\":false}。\n\n"
                + "来源：" + label + "\n标题：" + title + "\n内容：" + body;
        AiClient.completeAsync(context, prompt, new AiClient.Callback() {
            @Override
            public void onResult(String text, String error) {
                if (error != null || text == null) {
                    Log.w(TAG, "auto todo ai failed: " + (error == null ? "empty response" : error));
                    return;
                }
                try {
                    String raw = text.trim();
                    int start = raw.indexOf('{');
                    int end = raw.lastIndexOf('}');
                    if (start < 0 || end <= start) {
                        Log.w(TAG, "auto todo invalid response: no json object");
                        return;
                    }
                    JSONObject obj = new JSONObject(raw.substring(start, end + 1));
                    if (!obj.optBoolean("todo", false)) {
                        return;
                    }
                    String todoTitle = obj.optString("title", "").trim()
                            .replace("。", "").replace("．", "");
                    if (todoTitle.isEmpty()) {
                        return;
                    }
                    if (todoTitle.length() > 80) {
                        todoTitle = todoTitle.substring(0, 80);
                    }
                    String note = obj.optString("note", "").trim();
                    if (note.isEmpty()) {
                        note = "来自 " + label + "：" + body;
                    }
                    if (note.length() > 300) {
                        note = note.substring(0, 300);
                    }
                    String category = obj.optString("category", "").trim();
                    if (!"工作".equals(category) && !"社交".equals(category)
                            && !"账单".equals(category) && !"快递".equals(category)) {
                        category = "其他";
                    }
                    NotificationStore store = new NotificationStore(context);
                    try {
                        if (store.hasAiTodo(sourceId)) {
                            return;
                        }
                        store.addAiTodo(sourceId, todoTitle, note, category);
                    } finally {
                        store.close();
                    }
                    context.sendBroadcast(new Intent(ACTION_REFRESH).setPackage(context.getPackageName()));
                } catch (Exception e) {
                    Log.w(TAG, "auto todo parse failed", e);
                }
            }
        });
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
