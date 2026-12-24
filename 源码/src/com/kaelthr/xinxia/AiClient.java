package com.kaelthr.xinxia;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class AiClient {
    private static final String PREFS = "settings";
    private static final String LEGACY_URL = "https://api.deepseek.com";
    private static final String LEGACY_MODEL = "deepseek-chat";

    public static class Config {
        public String url;
        public String model;
        public String key;
    }

    public interface Callback {
        void onResult(String text, String error);
    }

    public static Config getConfig(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Config c = new Config();
        c.url = p.getString("ai_url", "");
        c.model = p.getString("ai_model", "");
        c.key = SecretStore.load(context);
        if (c.url == null) {
            c.url = "";
        }
        if (c.model == null) {
            c.model = "";
        }
        if (LEGACY_URL.equals(c.url.trim()) && LEGACY_MODEL.equals(c.model.trim())
                && c.key.trim().isEmpty()) {
            c.url = "";
            c.model = "";
        }
        return c;
    }

    public static void saveConfig(Context context, String url, String model, String key) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("ai_url", url == null ? "" : url.trim())
                .putString("ai_model", model == null ? "" : model.trim())
                .apply();
        SecretStore.store(context, key == null ? "" : key.trim());
    }

    public static boolean isConfigured(Context context) {
        Config c = getConfig(context);
        return !c.key.trim().isEmpty() && !c.url.trim().isEmpty() && !c.model.trim().isEmpty();
    }

    public static boolean hasNetwork(Context context) {
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return false;
            }
            Network n = cm.getActiveNetwork();
            if (n == null) {
                return false;
            }
            NetworkCapabilities cap = cm.getNetworkCapabilities(n);
            return cap != null && cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception e) {
            return false;
        }
    }

    public static void completeAsync(Context context, String prompt, Callback callback) {
        final Config cfg = getConfig(context);
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                String text = null;
                String error = null;
                try {
                    Log.d("XinxiaAi", "request start");
                    text = complete(cfg, prompt);
                    Log.d("XinxiaAi", "request ok len=" + (text == null ? -1 : text.length()));
                } catch (Exception e) {
                    error = e.getMessage();
                    if (error == null || error.isEmpty()) {
                        error = e.toString();
                    }
                    Log.d("XinxiaAi", "request error " + error);
                }
                final String ftext = text;
                final String ferror = error;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        callback.onResult(ftext, ferror);
                    }
                });
            }
        }).start();
    }

    private static String complete(Config cfg, String prompt) throws Exception {
        String base = cfg.url == null ? "" : cfg.url.trim();
        if (base.isEmpty()) {
            throw new RuntimeException("未填写接口地址");
        }
        String model = cfg.model == null ? "" : cfg.model.trim();
        if (model.isEmpty()) {
            throw new RuntimeException("未填写模型");
        }
        String key = cfg.key == null ? "" : cfg.key.trim();
        if (key.isEmpty()) {
            throw new RuntimeException("未填写密钥");
        }
        if (!base.startsWith("http://") && !base.startsWith("https://")) {
            base = "https://" + base;
        }
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        String endpoint = base.endsWith("/chat/completions") ? base : base + "/chat/completions";

        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(60000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        conn.setRequestProperty("Authorization", "Bearer " + key);

        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("temperature", 0.2);
        body.put("stream", false);
        JSONArray messages = new JSONArray();
        JSONObject system = new JSONObject();
        system.put("role", "system");
        system.put("content", "你是“信匣”的通知整理助手。只能依据用户提供的通知记录回答，不要编造；用简洁的中文回答；不要使用句号。");
        messages.put(system);
        JSONObject user = new JSONObject();
        user.put("role", "user");
        user.put("content", prompt);
        messages.put(user);
        body.put("messages", messages);

        byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(payload);
        }

        int code = conn.getResponseCode();
        InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
        String raw = readAll(is);
        if (code < 200 || code >= 300) {
            throw new RuntimeException("AI 接口返回 " + code + "：" + shorten(raw));
        }
        JSONObject json = new JSONObject(raw);
        JSONArray choices = json.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            throw new RuntimeException("AI 没有返回内容");
        }
        JSONObject msg = choices.getJSONObject(0).optJSONObject("message");
        String content = msg == null ? "" : msg.optString("content", "");
        content = content.trim();
        if (content.isEmpty()) {
            throw new RuntimeException("AI 没有返回内容");
        }
        return content;
    }

    private static String readAll(InputStream is) throws Exception {
        if (is == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }

    private static String shorten(String text) {
        if (text == null) {
            return "";
        }
        String s = text.replaceAll("\\s+", " ").trim();
        return s.length() > 300 ? s.substring(0, 300) + "…" : s;
    }
}
