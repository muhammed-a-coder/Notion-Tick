package com.muhammedacoder.notiontick;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class MainActivity extends Activity {

    private static final int BG = 0xFF0E1015;
    private static final int CARD = 0xFF171A21;
    private static final int STROKE = 0xFF262B36;
    private static final int TEXT = 0xFFEEF1F6;
    private static final int MUTED = 0xFF98A0B0;
    private static final int DIM = 0xFF6E7686;
    private static final int ACCENT = 0xFF7BD88F;
    private static final int INK = 0xFF0E1015;

    private LinearLayout content;

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(32), dp(20), dp(40));
        scroll.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        rebuild();
    }

    private void rebuild() {
        Store store = Store.get(this);
        content.removeAllViews();
        if (store.connected()) {
            showToday();
        } else {
            showSetup();
        }
    }

    /* ---------------------------- setup ---------------------------- */

    private void showSetup() {
        content.addView(heading("Notion Tick"));
        content.addView(paragraph("Your day, ticked from the home screen. Nothing leaves this phone except your own calls to Notion."));

        LinearLayout card = card();
        card.addView(sectionLabel("1  CREATE THE CONNECTION"));
        card.addView(paragraph("Open notion.so/my-integrations, tap New integration, give it any name, and copy the secret it shows."));
        card.addView(button("Open notion.so/my-integrations", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.notion.so/my-integrations")));
                } catch (Exception ignored) {
                }
            }
        }));

        card.addView(sectionLabel("2  PASTE THE SECRET"));
        final EditText tokenField = field("ntn_...");
        card.addView(tokenField);

        card.addView(sectionLabel("3  PICK THE TRACKER"));
        final EditText linkField = field("Optional: paste the tracker link");
        card.addView(linkField);

        card.addView(button("Connect", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                connect(tokenField.getText().toString(), linkField.getText().toString());
            }
        }));
        content.addView(card);

        content.addView(paragraph("The secret is encrypted with a key this phone's Keystore holds and never hands out. It is not inside the app, not in the repo, and no server of ours ever sees it. You can revoke it in Notion whenever you want."));
    }

    private void connect(String rawToken, String rawLink) {
        final String token = rawToken == null ? "" : rawToken.trim();
        final String link = rawLink == null ? "" : rawLink.trim();
        if (token.isEmpty()) {
            toast("Paste the secret first");
            return;
        }
        toast("Checking the secret");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!link.isEmpty()) {
                        final String id = Notion.databaseIdFrom(link);
                        if (id == null) {
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    toast("That does not look like a Notion link");
                                }
                            });
                            return;
                        }
                        final String title = Notion.databaseTitle(token, id);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                confirmDatabase(token, id, title);
                            }
                        });
                        return;
                    }
                    final JSONArray databases = Notion.searchDatabases(token);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            pickDatabase(token, databases);
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            toast(friendly(e));
                        }
                    });
                }
            }
        }).start();
    }

    private void pickDatabase(final String token, JSONArray databases) {
        if (databases == null || databases.length() == 0) {
            new AlertDialog.Builder(this)
                    .setTitle("Nothing shared yet")
                    .setMessage("An integration can only see pages you share with it.\n\nOpen your tracker in Notion, tap the three dots, then Connections, add the integration you just made, and connect again.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        final List<String> titles = new ArrayList<>();
        for (int i = 0; i < databases.length(); i++) {
            JSONObject db = databases.optJSONObject(i);
            titles.add(db == null ? "" : db.optString("title"));
        }
        new AlertDialog.Builder(this)
                .setTitle("Pick your tracker")
                .setItems(titles.toArray(new String[0]), new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        JSONObject db = databases.optJSONObject(which);
                        if (db == null) return;
                        confirmDatabase(token, db.optString("id"), db.optString("title"));
                    }
                })
                .show();
    }

    /** Shows the database title before anything is saved, so the wrong month is easy to catch. */
    private void confirmDatabase(final String token, final String databaseId, final String title) {
        String shown = title == null || title.isEmpty() ? "this database" : title;
        new AlertDialog.Builder(this)
                .setTitle(title == null || title.isEmpty() ? "Connect this database?" : title)
                .setMessage("The widget will show the row in " + shown + " whose Day title is today's date number.\n\nIf you keep more than one month, check this is the current one.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Connect", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        saveAndSync(token, databaseId, title);
                    }
                })
                .show();
    }

    private void saveAndSync(String token, String databaseId, String title) {
        Store store = Store.get(this);
        store.saveToken(token);
        store.saveDatabase(databaseId, title);
        Scheduler.ensure(this);
        toast("Connected to " + title);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String error = Sync.run(MainActivity.this);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        TickWidget.render(MainActivity.this);
                        rebuild();
                        if (error != null) toast(error);
                    }
                });
            }
        }).start();
    }

    /* ---------------------------- today ---------------------------- */

    private void showToday() {
        Store store = Store.get(this);
        JSONObject cache = store.cache();
        JSONArray items = cache == null ? new JSONArray() : cache.optJSONArray("items");
        JSONArray pending = store.pending();
        String pageId = cache == null ? "" : cache.optString("pageId");

        int day = Calendar.getInstance().get(Calendar.DAY_OF_MONTH);
        content.addView(heading("Day " + day));
        String title = store.databaseTitle();
        content.addView(paragraph(title.isEmpty() ? "Connected to Notion" : title));

        LinearLayout card = card();
        int count = items == null ? 0 : items.length();
        if (count == 0) {
            card.addView(paragraph(cache == null
                    ? "No sync yet. Tap Refresh below."
                    : "Nothing on today's row yet."));
        }
        for (int i = 0; i < count; i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            final String key = item.optString("key");
            boolean checked = item.optBoolean("checked");
            for (int j = 0; j < pending.length(); j++) {
                JSONObject op = pending.optJSONObject(j);
                if (op != null && key.equals(op.optString("k"))) checked = op.optBoolean("v");
            }
            final String page = pageId;
            CheckBox box = new CheckBox(this);
            box.setText(item.optString("label"));
            box.setTextColor(TEXT);
            box.setTextSize(15);
            box.setChecked(checked);
            box.setButtonTintList(ColorStateList.valueOf(ACCENT));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(2);
            box.setLayoutParams(lp);
            box.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                    Store.get(MainActivity.this).queue(key, page, isChecked);
                    TickWidget.render(MainActivity.this);
                    Scheduler.syncNow(MainActivity.this);
                }
            });
            card.addView(box);
        }
        content.addView(card);

        String note = cache == null ? "" : cache.optString("note");
        if (note != null && !note.isEmpty()) content.addView(paragraph("Note: " + note));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button refresh = button("Refresh", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toast("Syncing");
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        Sync.run(MainActivity.this);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                TickWidget.render(MainActivity.this);
                                rebuild();
                            }
                        });
                    }
                }).start();
            }
        });
        Button reconnect = button("Reconnect", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Store.get(MainActivity.this).forgetDatabase();
                rebuild();
            }
        });
        row.addView(refresh);
        row.addView(reconnect);
        content.addView(row);

        content.addView(paragraph("Status: " + statusLine(store, pending, count)));
        content.addView(paragraph("Add the widget: long press an empty spot on the home screen, tap Widgets, find Notion Tick, then drag it out."));
        content.addView(paragraph("Rows come from the day row in Notion. Checkbox columns are the habits, to-do blocks in that day's page show up too, and the note line is the quote at the top of the page."));
    }

    private String statusLine(Store store, JSONArray pending, int count) {
        if (pending.length() > 0) {
            return pending.length() == 1 ? "1 tick waiting to be sent" : pending.length() + " ticks waiting to be sent";
        }
        String status = store.status();
        if (status != null && !status.isEmpty()) return status;
        if (count == 0) return "nothing on today's row yet";
        return "up to date";
    }

    /* ---------------------------- small ui kit ---------------------------- */

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }

    private TextView heading(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(26);
        view.setTextColor(TEXT);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(0, 0, 0, dp(8));
        return view;
    }

    private TextView paragraph(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(14);
        view.setTextColor(MUTED);
        view.setLineSpacing(dp(4), 1f);
        view.setPadding(0, 0, 0, dp(16));
        return view;
    }

    private TextView sectionLabel(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(11);
        view.setTextColor(DIM);
        view.setLetterSpacing(0.08f);
        view.setPadding(0, dp(16), 0, dp(8));
        return view;
    }

    private LinearLayout card() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable background = new GradientDrawable();
        background.setColor(CARD);
        background.setCornerRadius(dp(20));
        background.setStroke(dp(1), STROKE);
        layout.setBackground(background);
        layout.setPadding(dp(18), dp(10), dp(18), dp(18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(18);
        layout.setLayoutParams(lp);
        return layout;
    }

    private EditText field(String hint) {
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setTextColor(TEXT);
        input.setHintTextColor(DIM);
        input.setTextSize(14);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        GradientDrawable background = new GradientDrawable();
        background.setColor(BG);
        background.setCornerRadius(dp(12));
        background.setStroke(dp(1), STROKE);
        input.setBackground(background);
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        input.setLayoutParams(lp);
        return input;
    }

    private Button button(String label, boolean primary, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(14);
        GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(dp(14));
        if (primary) {
            background.setColor(ACCENT);
            button.setTextColor(INK);
            button.setTypeface(Typeface.DEFAULT_BOLD);
        } else {
            background.setColor(0x00000000);
            background.setStroke(dp(1), STROKE);
            button.setTextColor(TEXT);
        }
        button.setBackground(background);
        button.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        lp.bottomMargin = dp(6);
        button.setLayoutParams(lp);
        return button;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private String friendly(Exception e) {
        if (e instanceof Notion.ApiError) {
            int code = ((Notion.ApiError) e).code;
            if (code == 401) return "Notion rejected that secret";
            if (code == 404) return "Notion could not find that page";
            return "Notion said no (" + code + ")";
        }
        return "Could not reach Notion. Check the connection and try again.";
    }
}
