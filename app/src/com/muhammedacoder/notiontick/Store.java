package com.muhammedacoder.notiontick;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Everything the app keeps on the phone lives here.
 *
 * The Notion token is encrypted with an AES-256 key that is generated inside the
 * Android Keystore and cannot be read out of it, so the token is never stored as
 * plain text on disk and never leaves the device except in the request header to
 * api.notion.com.
 */
final class Store {

    private static final String PREFS = "notiontick";
    private static final String ALIAS = "notiontick-token";
    private static Store instance;

    private final SharedPreferences p;

    private Store(Context c) {
        p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static synchronized Store get(Context c) {
        if (instance == null) instance = new Store(c.getApplicationContext());
        return instance;
    }

    /* ---------------- token ---------------- */

    boolean hasToken() {
        return p.getString("token", null) != null;
    }

    void saveToken(String token) {
        String clean = token == null ? "" : token.trim();
        if (clean.isEmpty()) {
            p.edit().remove("token").apply();
            return;
        }
        try {
            KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
            ks.load(null);
            if (!ks.containsAlias(ALIAS)) {
                KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
                KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                        ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build();
                kg.init(spec);
                kg.generateKey();
            }
            SecretKey key = (SecretKey) ks.getKey(ALIAS, null);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key);
            byte[] iv = cipher.getIV();
            byte[] body = cipher.doFinal(clean.getBytes(StandardCharsets.UTF_8));
            byte[] blob = new byte[1 + iv.length + body.length];
            blob[0] = (byte) iv.length;
            System.arraycopy(iv, 0, blob, 1, iv.length);
            System.arraycopy(body, 0, blob, 1 + iv.length, body.length);
            p.edit().putString("token", Base64.encodeToString(blob, Base64.NO_WRAP)).apply();
        } catch (Exception e) {
            p.edit().remove("token").apply();
        }
    }

    String token() {
        String stored = p.getString("token", null);
        if (stored == null) return null;
        try {
            byte[] blob = Base64.decode(stored, Base64.NO_WRAP);
            int ivLen = blob[0] & 0xff;
            KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
            ks.load(null);
            SecretKey key = (SecretKey) ks.getKey(ALIAS, null);
            if (key == null) return null;
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, blob, 1, ivLen));
            byte[] body = cipher.doFinal(blob, 1 + ivLen, blob.length - 1 - ivLen);
            return new String(body, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    /* ---------------- database ---------------- */

    String databaseId() {
        return p.getString("db", null);
    }

    String databaseTitle() {
        return p.getString("db_title", "");
    }

    void saveDatabase(String id, String title) {
        p.edit().putString("db", id).putString("db_title", title == null ? "" : title).apply();
    }

    void forgetDatabase() {
        p.edit().remove("db").remove("db_title").remove("cache").apply();
    }

    boolean connected() {
        return databaseId() != null && token() != null;
    }

    /* ---------------- today's items, as last fetched ---------------- */

    JSONObject cache() {
        try {
            String s = p.getString("cache", null);
            return s == null ? null : new JSONObject(s);
        } catch (Exception e) {
            return null;
        }
    }

    void saveCache(JSONObject o) {
        p.edit().putString("cache", o.toString()).apply();
    }

    /* ---------------- ticks that have not reached Notion yet ---------------- */

    JSONArray pending() {
        try {
            String s = p.getString("pending", null);
            return s == null ? new JSONArray() : new JSONArray(s);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    void savePending(JSONArray a) {
        p.edit().putString("pending", a.toString()).apply();
    }

    /** Queue a tick. A second tap on the same row replaces the first, so only the last value is sent. */
    void queue(String key, String pageId, boolean value) {
        JSONArray old = pending();
        JSONArray next = new JSONArray();
        boolean replaced = false;
        for (int i = 0; i < old.length(); i++) {
            JSONObject o = old.optJSONObject(i);
            if (o == null) continue;
            if (key.equals(o.optString("k"))) {
                try {
                    o.put("v", value);
                    o.put("t", System.currentTimeMillis());
                    o.put("a", 0);
                } catch (Exception ignored) {
                }
                replaced = true;
            }
            next.put(o);
        }
        if (!replaced) {
            try {
                next.put(new JSONObject()
                        .put("k", key)
                        .put("p", pageId == null ? "" : pageId)
                        .put("v", value)
                        .put("t", System.currentTimeMillis())
                        .put("a", 0));
            } catch (Exception ignored) {
            }
        }
        savePending(next);
    }

    /* ---------------- last sync message ---------------- */

    void setStatus(String s) {
        p.edit().putString("status", s == null ? "" : s).apply();
    }

    String status() {
        return p.getString("status", "");
    }
}
