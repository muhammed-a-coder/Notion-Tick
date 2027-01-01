package com.muhammedacoder.notiontick;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * The home screen widget. Tapping a row flips it on the spot, queues the tick and
 * asks for a sync. Tapping the header asks for a refresh.
 */
public class TickWidget extends AppWidgetProvider {

    static final String ACTION_TICK = "com.muhammedacoder.notiontick.TICK";
    static final String ACTION_REFRESH = "com.muhammedacoder.notiontick.REFRESH";

    private static final int MAX_ROWS = 9;

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        Scheduler.ensure(context);
        Scheduler.syncNow(context);
        render(context);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (ACTION_TICK.equals(action)) {
            String key = intent.getStringExtra("key");
            String page = intent.getStringExtra("page");
            boolean value = intent.getBooleanExtra("val", true);
            if (key != null && Store.get(context).connected()) {
                Store.get(context).queue(key, page, value);
                render(context);
                Scheduler.syncNow(context);
            }
            return;
        }
        if (ACTION_REFRESH.equals(action)) {
            Store.get(context).setStatus("syncing");
            render(context);
            Scheduler.syncNow(context);
            return;
        }
        super.onReceive(context, intent);
    }

    static void render(Context ctx) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(ctx);
            int[] ids = manager.getAppWidgetIds(new ComponentName(ctx, TickWidget.class));
            if (ids == null || ids.length == 0) return;
            RemoteViews views = build(ctx);
            for (int id : ids) manager.updateAppWidget(id, views);
        } catch (Exception ignored) {
        }
    }

    private static RemoteViews build(Context ctx) {
        Store store = Store.get(ctx);
        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_tick);

        JSONObject cache = store.cache();
        JSONArray pending = store.pending();

        int day = Calendar.getInstance().get(Calendar.DAY_OF_MONTH);
        // Never show yesterday's row under today's date: a tick there would land on the wrong page.
        boolean fresh = cache != null && cache.optInt("day", -1) == day;
        JSONArray items = fresh ? cache.optJSONArray("items") : new JSONArray();
        String pageId = fresh ? cache.optString("pageId") : "";
        rv.setTextViewText(R.id.title, "Day " + day);
        rv.setTextViewText(R.id.badge, new SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(new Date()));

        rv.removeAllViews(R.id.rows);

        int total = items == null ? 0 : items.length();
        int shown = 0;
        for (int i = 0; i < total && shown < MAX_ROWS; i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            String key = item.optString("key");
            boolean checked = item.optBoolean("checked");

            // A tick that has not reached Notion yet wins over the last thing the server said.
            for (int j = 0; j < pending.length(); j++) {
                JSONObject op = pending.optJSONObject(j);
                if (op != null && key.equals(op.optString("k"))) checked = op.optBoolean("v");
            }

            RemoteViews row = new RemoteViews(ctx.getPackageName(), R.layout.widget_row);
            row.setTextViewText(R.id.label, item.optString("label"));
            row.setImageViewResource(R.id.icon, checked ? R.drawable.check_on : R.drawable.check_off);
            row.setTextColor(R.id.label, checked ? 0xFF6E7686 : 0xFFE9ECF2);

            Intent tick = new Intent(ctx, TickWidget.class)
                    .setAction(ACTION_TICK)
                    .putExtra("key", key)
                    .putExtra("page", pageId)
                    .putExtra("val", !checked);
            row.setOnClickPendingIntent(R.id.row, PendingIntent.getBroadcast(ctx, shown, tick,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

            rv.addView(R.id.rows, row);
            shown++;
        }

        if (total > shown) {
            rv.setViewVisibility(R.id.more, View.VISIBLE);
            rv.setTextViewText(R.id.more, "+" + (total - shown) + " more");
        } else {
            rv.setViewVisibility(R.id.more, View.GONE);
        }

        String note = cache == null ? "" : cache.optString("note");
        if (note != null && !note.isEmpty()) {
            rv.setViewVisibility(R.id.note, View.VISIBLE);
            rv.setTextViewText(R.id.note, note);
        } else {
            rv.setViewVisibility(R.id.note, View.GONE);
        }

        rv.setTextViewText(R.id.status, statusLine(store, cache, fresh, pending, total));

        Intent refresh = new Intent(ctx, TickWidget.class).setAction(ACTION_REFRESH);
        rv.setOnClickPendingIntent(R.id.header, PendingIntent.getBroadcast(ctx, 99, refresh,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        return rv;
    }

    private static String statusLine(Store store, JSONObject cache, boolean fresh, JSONArray pending, int total) {
        if (!store.connected()) return "Open Notion Tick to connect";
        String status = store.status();
        if ("syncing".equals(status)) return "Syncing";
        if (pending.length() > 0) {
            return pending.length() == 1 ? "1 tick waiting" : pending.length() + " ticks waiting";
        }
        if (status != null && !status.isEmpty()) return status;
        if (cache == null) return "Waiting for the first sync";
        if (!fresh) return "Updating for today";
        if (total == 0) return "Nothing on today's row yet";
        long at = cache == null ? 0L : cache.optLong("fetchedAt");
        if (at > 0L) {
            return "Synced " + new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(at));
        }
        return "";
    }
}
