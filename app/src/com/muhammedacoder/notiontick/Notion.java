package com.muhammedacoder.notiontick;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** The four Notion calls this app needs, and nothing else. */
final class Notion {

    private static final String BASE = "https://api.notion.com/v1";
    private static final String VERSION = "2022-06-28";

    static final class ApiError extends Exception {
        final int code;

        ApiError(int code, String message) {
            super(message);
            this.code = code;
        }
    }

    private Notion() {
    }

    private static String read(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static JSONObject call(String token, String method, String path, JSONObject body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + path).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(20000);
        c.setReadTimeout(20000);
        c.setRequestProperty("Authorization", "Bearer " + token);
        c.setRequestProperty("Notion-Version", VERSION);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("Accept", "application/json");
        if (body != null) {
            c.setDoOutput(true);
            OutputStream out = c.getOutputStream();
            out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            out.close();
        }
        int code = c.getResponseCode();
        String text = read(code >= 400 ? c.getErrorStream() : c.getInputStream());
        c.disconnect();
        if (code >= 400) throw new ApiError(code, text);
        return text.isEmpty() ? new JSONObject() : new JSONObject(text);
    }

    /** Every database the integration has been given access to. */
    static JSONArray searchDatabases(String token) throws Exception {
        JSONObject body = new JSONObject()
                .put("filter", new JSONObject().put("value", "database").put("property", "object"))
                .put("page_size", 50);
        JSONObject res = call(token, "POST", "/search", body);
        JSONArray out = new JSONArray();
        JSONArray results = res.optJSONArray("results");
        for (int i = 0; results != null && i < results.length(); i++) {
            JSONObject r = results.optJSONObject(i);
            if (r == null) continue;
            String object = r.optString("object");
            String id = r.optString("id");
            if ("data_source".equals(object)) {
                JSONObject parent = r.optJSONObject("parent");
                String parentId = parent == null ? "" : parent.optString("database_id");
                if (!parentId.isEmpty()) id = parentId;
            } else if (!"database".equals(object)) {
                continue;
            }
            out.put(new JSONObject()
                    .put("id", id)
                    .put("title", plainTitle(r.optJSONArray("title"))));
        }
        return out;
    }

    static String databaseTitle(String token, String dbId) throws Exception {
        JSONObject db = call(token, "GET", "/databases/" + dbId, null);
        return plainTitle(db.optJSONArray("title"));
    }

    private static String plainTitle(JSONArray arr) {
        if (arr == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null) sb.append(o.optString("plain_text"));
        }
        return sb.toString().trim();
    }

    /** The row of the database whose Day title is today's day number. */
    static JSONObject findDay(String token, String dbId, int day) throws Exception {
        JSONObject body = new JSONObject().put("page_size", 100);
        JSONObject res = call(token, "POST", "/databases/" + dbId + "/query", body);
        JSONArray results = res.optJSONArray("results");
        if (results == null) return null;
        String plain = String.valueOf(day);
        String padded = day < 10 ? "0" + day : plain;
        JSONObject loose = null;
        for (int i = 0; i < results.length(); i++) {
            JSONObject page = results.optJSONObject(i);
            if (page == null) continue;
            String title = pageTitle(page);
            if (title.equals(plain) || title.equals(padded)) return page;
            if (loose == null && (title.endsWith(" " + plain) || title.endsWith(" " + padded))) loose = page;
        }
        return loose;
    }

    static String pageTitle(JSONObject page) {
        JSONObject props = page.optJSONObject("properties");
        if (props == null) return "";
        JSONArray names = props.names();
        if (names == null) return "";
        for (int i = 0; i < names.length(); i++) {
            JSONObject prop = props.optJSONObject(names.optString(i));
            if (prop == null || !"title".equals(prop.optString("type"))) continue;
            return plainTitle(prop.optJSONArray("title"));
        }
        return "";
    }

    /** Everything in the body of the day page: the to-do items and the note line. */
    static JSONArray children(String token, String pageId) throws Exception {
        JSONObject res = call(token, "GET", "/blocks/" + pageId + "/children?page_size=100", null);
        JSONArray results = res.optJSONArray("results");
        return results == null ? new JSONArray() : results;
    }

    static void setCheckbox(String token, String pageId, String property, boolean value) throws Exception {
        JSONObject props = new JSONObject().put(property, new JSONObject().put("checkbox", value));
        call(token, "PATCH", "/pages/" + pageId, new JSONObject().put("properties", props));
    }

    static void setTodo(String token, String blockId, boolean value) throws Exception {
        JSONObject body = new JSONObject().put("to_do", new JSONObject().put("checked", value));
        call(token, "PATCH", "/blocks/" + blockId, body);
    }

    static String richText(JSONObject block, String key) {
        JSONObject inner = block.optJSONObject(key);
        if (inner == null) return "";
        return plainTitle(inner.optJSONArray("rich_text"));
    }

    /** Pulls the database id out of a Notion link, so the link can be pasted instead of picked. */
    static String databaseIdFrom(String link) {
        if (link == null) return null;
        String text = link.trim();
        int cut = text.indexOf('?');
        if (cut > 0) text = text.substring(0, cut);
        cut = text.indexOf('#');
        if (cut > 0) text = text.substring(0, cut);
        String hex = text.replaceAll("[^0-9a-fA-F]", "");
        if (hex.length() < 32) return null;
        hex = hex.substring(hex.length() - 32).toLowerCase();
        return hex.substring(0, 8) + "-" + hex.substring(8, 12) + "-" + hex.substring(12, 16)
                + "-" + hex.substring(16, 20) + "-" + hex.substring(20);
    }
}
