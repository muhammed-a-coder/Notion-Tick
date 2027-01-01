package com.muhammedacoder.notiontick;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

/**
 * One pass of the loop: send what he ticked, then pull today's row.
 *
 * Ticks are sent first and only removed from the queue once Notion has accepted
 * them, so a tick made offline survives until it lands.
 */
final class Sync {

    /** His habit order. Any other checkbox column lands under these, alphabetically. */
    private static final String[] HABIT_ORDER = {
            "Wake up 6 AM",
            "CS50 / 6.006",
            "School study",
            "Outreach / client work",
            "Shower",
            "In bed 12 AM"
    };

    private Sync() {
    }

    /** Returns null when everything went through, or a short line for the widget when it did not. */
    static String run(Context ctx) {
        Store s = Store.get(ctx);
        String token = s.token();
        String db = s.databaseId();
        if (token == null || db == null) {
            s.setStatus("");
            return null;
        }

        String error = push(s, token);

        try {
            pull(s, token, db);
        } catch (Exception e) {
            if (error == null) error = friendly(e);
        }

        s.setStatus(error == null ? "" : error);
        return error;
    }

    private static String push(Store s, String token) {
        JSONArray pending = s.pending();
        if (pending.length() == 0) return null;

        JSONArray left = new JSONArray();
        String error = null;

        for (int i = 0; i < pending.length(); i++) {
            JSONObject op = pending.optJSONObject(i);
            if (op == null) continue;
            String key = op.optString("k");
            boolean value = op.optBoolean("v");
            try {
                if (key.startsWith("b:")) {
                    Notion.setTodo(token, key.substring(2), value);
                } else {
                    Notion.setCheckbox(token, op.optString("p"), key.substring(2), value);
                }
            } catch (Notion.ApiError e) {
                int attempts = op.optInt("a") + 1;
                boolean giveUp = e.code >= 400 && e.code < 500 && attempts >= 3;
                if (!giveUp) {
                    try {
                        op.put("a", attempts);
                    } catch (Exception ignored) {
                    }
                    left.put(op);
                }
                if (error == null) error = friendly(e);
            } catch (Exception e) {
                try {
                    op.put("a", op.optInt("a") + 1);
                } catch (Exception ignored) {
                }
                left.put(op);
            }
        }

        s.savePending(left);
        if (error == null && left.length() > 0) {
            error = left.length() == 1 ? "1 tick waiting" : left.length() + " ticks waiting";
        }
        return error;
    }

    private static void pull(Store s, String token, String db) throws Exception {
        int day = Calendar.getInstance().get(Calendar.DAY_OF_MONTH);
        JSONObject page = Notion.findDay(token, db, day);

        JSONObject cache = new JSONObject();
        cache.put("day", day);
        cache.put("fetchedAt", System.currentTimeMillis());

        JSONArray items = new JSONArray();
        String note = "";

        if (page == null) {
            cache.put("missing", true);
            cache.put("pageId", "");
        } else {
            String pageId = page.optString("id");
            cache.put("missing", false);
            cache.put("pageId", pageId);

            JSONObject props = page.optJSONObject("properties");
            List<String> names = new ArrayList<>();
            JSONArray keys = props == null ? null : props.names();
            for (int i = 0; keys != null && i < keys.length(); i++) {
                String name = keys.optString(i);
                JSONObject prop = props.optJSONObject(name);
                if (prop != null && "checkbox".equals(prop.optString("type"))) names.add(name);
            }

            List<String> ordered = new ArrayList<>();
            for (String want : HABIT_ORDER) {
                for (String name : names) {
                    if (name.equalsIgnoreCase(want)) {
                        ordered.add(name);
                        break;
                    }
                }
            }
            List<String> rest = new ArrayList<>(names);
            rest.removeAll(ordered);
            Collections.sort(rest, String.CASE_INSENSITIVE_ORDER);
            ordered.addAll(rest);

            for (String name : ordered) {
                JSONObject prop = props.optJSONObject(name);
                items.put(new JSONObject()
                        .put("key", "p:" + name)
                        .put("label", name)
                        .put("checked", prop != null && prop.optBoolean("checkbox"))
                        .put("kind", "prop"));
            }

            JSONArray children = Notion.children(token, pageId);
            for (int i = 0; i < children.length(); i++) {
                JSONObject block = children.optJSONObject(i);
                if (block == null) continue;
                String type = block.optString("type");
                if ("to_do".equals(type)) {
                    String label = Notion.richText(block, "to_do");
                    if (label.isEmpty()) continue;
                    JSONObject inner = block.optJSONObject("to_do");
                    items.put(new JSONObject()
                            .put("key", "b:" + block.optString("id"))
                            .put("label", label)
                            .put("checked", inner != null && inner.optBoolean("checked"))
                            .put("kind", "block"));
                } else if ("quote".equals(type) && note.isEmpty()) {
                    note = Notion.richText(block, "quote");
                } else if ("paragraph".equals(type) && note.isEmpty()) {
                    String text = Notion.richText(block, "paragraph");
                    if (text.length() > 5 && text.regionMatches(true, 0, "note:", 0, 5)) {
                        note = text.substring(5).trim();
                    }
                }
            }
        }

        cache.put("items", items);
        cache.put("note", note);
        s.saveCache(cache);
    }

    private static String friendly(Exception e) {
        if (e instanceof Notion.ApiError) {
            int code = ((Notion.ApiError) e).code;
            if (code == 401) return "Notion rejected the secret";
            if (code == 404) return "Page or database not found";
            if (code == 429) return "Notion is rate limiting";
            return "Notion said no (" + code + ")";
        }
        return "Offline, will retry";
    }
}
