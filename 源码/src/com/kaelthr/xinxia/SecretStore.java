package com.kaelthr.xinxia;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public class SecretStore {
    private static final String PREFS = "settings";
    private static final String KEY_ALIAS = "xinxia_ai_key";
    private static final String ENC_KEY = "ai_key_enc";
    private static final String LEGACY_KEY = "ai_key";

    public static void store(Context context, String plain) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (plain == null || plain.isEmpty()) {
            p.edit().remove(ENC_KEY).remove(LEGACY_KEY).apply();
            return;
        }
        try {
            SecretKey key = getOrCreateKey();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key);
            byte[] iv = cipher.getIV();
            byte[] ct = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            String enc = Base64.encodeToString(iv, Base64.NO_WRAP) + ":"
                    + Base64.encodeToString(ct, Base64.NO_WRAP);
            p.edit().putString(ENC_KEY, enc).remove(LEGACY_KEY).apply();
        } catch (Exception e) {
            p.edit().putString(LEGACY_KEY, plain).remove(ENC_KEY).apply();
        }
    }

    public static String load(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String enc = p.getString(ENC_KEY, "");
        if (enc != null && !enc.isEmpty()) {
            try {
                String[] parts = enc.split(":");
                if (parts.length == 2) {
                    byte[] iv = Base64.decode(parts[0], Base64.NO_WRAP);
                    byte[] ct = Base64.decode(parts[1], Base64.NO_WRAP);
                    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                    cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), new GCMParameterSpec(128, iv));
                    return new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
                }
            } catch (Exception e) {
                return "";
            }
        }
        String plain = p.getString(LEGACY_KEY, "");
        if (plain != null && !plain.isEmpty()) {
            store(context, plain);
            return plain;
        }
        return "";
    }

    private static SecretKey getOrCreateKey() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (!ks.containsAlias(KEY_ALIAS)) {
            KeyGenerator kg = KeyGenerator.getInstance("AES", "AndroidKeyStore");
            KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build();
            kg.init(spec);
            kg.generateKey();
        }
        return (SecretKey) ks.getKey(KEY_ALIAS, null);
    }
}
