// Drizzle, GPL v2. Follows Rainmeter's DialogDebug, its Log and Skins tabs (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

import app.drizzle.R;
import app.drizzle.engine.Log;
import app.drizzle.engine.Skin;

/** The log, and what a skin's measures and variables are right now. Nothing here runs while it's closed. */
public final class LogActivity extends Activity {
    private static final int SAVE = 1;
    /** As much text as another app takes without trouble. */
    private static final int MOST = 200_000;

    /** A row: a heading, a log entry, or a value. */
    private static final class Row {
        String left = "", right = "", text = "";
        int color = Ui.TEXT;
        boolean head;
        Runnable tap;
    }

    private static final class Watch { String text; boolean formula; }
    private static final List<Watch> watches = new ArrayList<>();
    private static final EnumSet<Log.Level> levels = EnumSet.allOf(Log.Level.class);

    private Desktop desk;
    private LinearLayout tabs, tools;
    private EditText filter;
    private ListView list;
    private final Rows rows = new Rows();
    private boolean values;
    private String config = "";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable fill = this::fill;
    private volatile boolean planned;
    /** The skins go on while this page is in front of them. */
    private final Desktop.Screen screen = () -> { };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        desk = Desktop.of(this);
        LinearLayout all = Ui.column(this);
        all.setBackgroundColor(Ui.BACK);
        tabs = Ui.row(this);
        tabs.setPadding(Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3));
        tabs.setBackground(Ui.shape(this, Ui.CARD, 21));
        tools = Ui.row(this);
        tools.setPadding(Ui.dp(this, 11), Ui.dp(this, 2), Ui.dp(this, 11), Ui.dp(this, 10));
        filter = Ui.field(this, "Filter");
        filter.setBackground(Ui.back(this, Ui.CARD, 14));
        filter.setSingleLine(true);
        filter.setTextSize(15);
        filter.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        filter.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable e) { fill(); }
        });
        list = new ListView(this);
        list.setAdapter(rows);
        list.setDivider(new ColorDrawable(0x14FFFFFF));
        list.setDividerHeight(1);
        list.setSelector(new ColorDrawable(0x30A1C6EA));
        list.setOnItemClickListener((p, v, i, id) -> { Runnable r = rows.all.get(i).tap; if (r != null) r.run(); });
        all.addView(Ui.bar(this, "Log", "", true, tabs));
        all.addView(Ui.strip(this, tools));
        LinearLayout.LayoutParams f = new LinearLayout.LayoutParams(-1, -2);
        f.setMargins(Ui.dp(this, 14), 0, Ui.dp(this, 14), Ui.dp(this, 8));
        all.addView(filter, f);
        all.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        Ui.whole(this);
        Ui.clear(all);
        setContentView(all);
        list.requestFocus();
        opened(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); opened(i); }

    private void opened(Intent i) {
        String page = String.valueOf(i.getStringExtra("page")).toLowerCase(Locale.ROOT), c = i.getStringExtra("skin");
        if (c != null) config = c;
        page(List.of("skin", "skins", "measures").contains(page));
    }

    /** It shows the skins that are on the page below, saved or not. */
    private Runnable leave;
    @Override protected void onStart() { super.onStart(); leave = desk.root.join(); }
    @Override protected void onStop() { leave.run(); super.onStop(); }

    @Override protected void onResume() {
        super.onResume();
        desk.show(screen);
        desk.log.changed = () -> { if (!planned) { planned = true; main.postDelayed(fill, 100); } };
        desk.ticked = () -> { if (values) fill(); };
        bars();
        fill();
    }

    @Override protected void onPause() {
        desk.log.changed = null;
        desk.ticked = null;
        main.removeCallbacks(fill);
        desk.gone(screen);
        super.onPause();
    }

    private void page(boolean values) {
        this.values = values;
        filter.setText("");
        filter.setVisibility(values ? View.VISIBLE : View.GONE);
        bars();
        fill();
        list.setSelection(0);
    }

    // ---- buttons

    private void bars() {
        View f = getCurrentFocus();
        Object focus = f == null ? null : f.getTag();
        tabs.removeAllViews();
        tools.removeAllViews();
        add(tabs, 0, "Log", !values, "tab 0", () -> page(false));
        add(tabs, 0, "Skins", values, "tab 1", () -> page(true));
        if (values) {
            add(tools, R.drawable.i_skins, skin() == null ? "Select skin" : Desktop.shown(config), false, "skin", this::pickSkin);
            add(tools, R.drawable.i_add, "Add watch", false, "watch", () -> watch(null));
            add(tools, R.drawable.i_edit, "Edit", false, "edit", () -> { Desktop.Placed p = desk.find(config); if (p != null) desk.edit(config, p.file); });
            add(tools, R.drawable.i_refresh, "Refresh", false, "refresh", () -> { Skin s = skin(); if (s != null) desk.refresh(s); });
        } else {
            add(tools, R.drawable.i_copy, "Copy", false, "copy", () -> copy(report()));
            add(tools, R.drawable.i_share, "Share", false, "share", () -> share(report()));
            add(tools, R.drawable.i_filter, "Type", false, "type", this::types);
            add(tools, R.drawable.i_debug, "Debug mode", desk.log.debug, "debug", () -> { desk.setDebug(!desk.log.debug); bars(); });
            add(tools, R.drawable.i_log, "Log file", false, "file", this::file);
            add(tools, R.drawable.i_delete, "Clear", false, "clear", () -> { desk.clearLog(); fill(); });
        }
        for (LinearLayout l : new LinearLayout[]{tabs, tools}) { View v = focus == null ? null : l.findViewWithTag(focus); if (v != null) v.requestFocus(); }
    }

    private void add(LinearLayout to, int icon, String name, boolean on, String tag, Runnable r) {
        TextView t = Ui.chip(this, name, on, r);
        if (icon != 0) Ui.withIcon(t, icon); else if (!on) t.setBackground(Ui.back(this, 0, 18));
        t.setTag(tag);
        to.addView(t, Ui.gap(this, -2, -2, 0, icon == 0 ? 0 : 3));
    }

    // ---- the log

    private static int color(Log.Level l) { return l == Log.Level.ERROR ? Ui.BAD : l == Log.Level.WARNING ? Ui.WARN : l == Log.Level.NOTICE ? Ui.ACCENT : Ui.FAINT; }

    private void types() {
        Log.Level[] all = Log.Level.values();
        String[] names = new String[all.length];
        boolean[] on = new boolean[all.length];
        for (int i = 0; i < all.length; i++) { names[i] = all[i].shown; on[i] = levels.contains(all[i]); }
        Ui.box(this, "Type").setMultiChoiceItems(names, on, (d, i, is) -> { if (is) levels.add(all[i]); else levels.remove(all[i]); fill(); }).setPositiveButton("Done", null).show();
    }

    private void file() {
        Ui.Menu m = new Ui.Menu(this).words(desk.log.toFile() ? "Logging to Drizzle.log" : "");
        m.add(desk.log.toFile() ? R.drawable.i_close : R.drawable.i_check, desk.log.toFile() ? "Stop logging" : "Start logging", () -> desk.setLogFile(!desk.log.toFile()));
        if (desk.log.hasFile()) {
            m.add(R.drawable.i_log, "Show log file", () -> { String t = fileText(20_000); if (t != null) Ui.box(this, "Drizzle.log").setView(Ui.pad(this, Ui.words(this, t))).setPositiveButton("Close", null).show(); });
            m.add(R.drawable.i_share, "Share log file", () -> { String t = fileText(MOST); if (t != null) share(t); });
            m.add(R.drawable.i_install, "Save a copy", () -> {
                try { startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE, "Drizzle log.txt"), SAVE); }
                catch (RuntimeException e) { Ui.say(this, "This device has no file picker"); }
            });
            m.add(R.drawable.i_delete, "Delete log file", () -> Ui.sure(this, "Delete the log file?", "Delete", () -> { desk.log.deleteFile(); desk.setLogFile(false); }));
        }
        m.show("Log file");
    }

    private String fileText(int most) { try { return desk.log.fileText(most); } catch (IOException e) { Ui.say(this, Ui.why(e)); return null; } }

    @Override protected void onActivityResult(int what, int result, Intent data) {
        Uri to = data == null ? null : data.getData();
        String t = what != SAVE || result != RESULT_OK || to == null ? null : fileText(Integer.MAX_VALUE);
        if (t == null) return;
        try (OutputStream o = getContentResolver().openOutputStream(to)) { if (o == null) throw new IOException("Can't write there"); o.write(t.getBytes(StandardCharsets.UTF_8)); Ui.say(this, "Saved"); }
        catch (IOException | RuntimeException e) { Ui.say(this, Ui.why(e)); }
    }

    /** The shown entries as in Rainmeter.log, newest first, under a few lines about the device. */
    private String report() {
        StringBuilder b = new StringBuilder(String.join("\n", desk.facts())).append("\nDebug mode: ").append(desk.log.debug ? "on" : "off").append("\n");
        for (Log.Entry e : desk.log.entries()) if (levels.contains(e.level) && b.length() < MOST) b.append("\n").append(e);
        return b.toString();
    }

    private void copy(String s) { getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Drizzle", s)); if (android.os.Build.VERSION.SDK_INT < 33) Ui.say(this, "Copied"); }

    private void share(String s) {
        try { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Drizzle log").putExtra(Intent.EXTRA_TEXT, s), null)); }
        catch (RuntimeException e) { Ui.say(this, "Nothing here to share with"); }
    }

    // ---- a skin's values

    private Skin skin() { Desktop.Placed p = desk.find(config); return p == null ? null : p.skin; }

    private void pickSkin() {
        List<String> n = new ArrayList<>();
        for (Desktop.Placed p : desk.shown()) n.add(p.id());
        n.sort(String.CASE_INSENSITIVE_ORDER);
        List<String> shown = new ArrayList<>();
        for (String s : n) shown.add(Desktop.shown(s));
        Ui.choose(this, "Skin", shown, n.indexOf(config), i -> { config = n.get(i); bars(); fill(); list.setSelection(0); });
    }

    private void watch(Watch old) {
        EditText e = Ui.field(this, "#Variable# [Measure]");
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        CheckBox f = Ui.check(this, "Formula", false);
        if (old != null) { e.setText(old.text); f.setChecked(old.formula); }
        LinearLayout l = Ui.column(this);
        l.addView(e);
        l.addView(f);
        AlertDialog.Builder d = Ui.box(this, old == null ? "Add watch" : "Edit watch").setView(Ui.pad(this, l)).setNegativeButton("Cancel", null).setPositiveButton(old == null ? "Add" : "Save", (x, w) -> {
            if (e.length() == 0) return;
            Watch n = old == null ? new Watch() : old;
            n.text = e.getText().toString();
            n.formula = f.isChecked();
            if (old == null) watches.add(n);
            fill();
        });
        if (old != null) d.setNeutralButton("Delete", (x, w) -> { watches.remove(old); fill(); });
        d.show();
    }

    // ---- the list

    private void fill() {
        main.removeCallbacks(fill);
        planned = false;
        List<Row> to = new ArrayList<>();
        if (values) {
            if (skin() == null && !desk.shown().isEmpty() && desk.find(config) == null) { config = desk.shown().get(0).id(); bars(); }
            Skin s = skin();
            Desktop.Placed p = desk.find(config);
            if (s == null) { Row r = new Row(); r.text = p == null || p.waiting ? "No skins are loaded" : String.valueOf(p.error); to.add(r); }
            else {
                String q = filter.getText().toString().toLowerCase(Locale.ROOT);
                group(to, "Watch", watched(s), q);
                group(to, "Measures", s.measureValues(), q);
                group(to, "Variables", s.variableValues(), q);
            }
        } else {
            for (Log.Entry e : desk.log.entries()) {
                if (!levels.contains(e.level)) continue;
                Row r = new Row();
                r.left = e.level.shown + (e.times > 1 ? " ×" + e.times : "");
                r.color = color(e.level);
                r.right = Log.clock(e.time) + (e.source.isEmpty() ? "" : "  " + e.source);
                r.text = e.message.replace("\t", "    ");
                r.tap = () -> Ui.box(this, e.level.shown).setView(Ui.pad(this, Ui.words(this, Log.clock(e.time) + "\n" + (e.source.isEmpty() ? "" : e.source + "\n") + "\n" + e.message))).setPositiveButton("Copy", (d, w) -> copy(e.toString())).setNegativeButton("Close", null).show();
                to.add(r);
            }
            if (to.isEmpty()) { Row r = new Row(); r.text = "Nothing logged"; r.color = Ui.FAINT; to.add(r); }
        }
        rows.all = to;
        rows.notifyDataSetChanged();
    }

    private static List<Object[]> watched(Skin s) {
        List<Object[]> l = new ArrayList<>();
        for (Watch w : watches) l.add(new Object[]{w, s.evaluate(w.text, w.formula)});
        return l;
    }

    private void group(List<Row> to, String name, List<?> values, String q) {
        int at = to.size();
        for (Object o : values) {
            Row r = new Row();
            if (o instanceof Skin.Value) {
                Skin.Value v = (Skin.Value) o;
                r.left = v.name;
                r.text = v.text;
                // the number too when the text says something else
                r.right = v.number.equals(v.text) ? "" : v.number;
                r.tap = () -> value(v);
            } else {
                Watch w = (Watch) ((Object[]) o)[0];
                r.left = w.text;
                r.text = (String) ((Object[]) o)[1];
                r.tap = () -> watch(w);
            }
            r.color = Ui.FAINT;
            if (q.isEmpty() || r.left.toLowerCase(Locale.ROOT).contains(q)) to.add(r);
        }
        if (to.size() == at) return;
        Row h = new Row();
        h.head = true;
        h.text = name;
        to.add(at, h);
    }

    private void value(Skin.Value v) {
        boolean measure = !v.number.isEmpty();
        Ui.Menu m = new Ui.Menu(this).words((measure ? "Number: " + v.number + "\nText: " : "") + v.text + (v.more.isEmpty() ? "" : "\n" + v.more));
        m.add(R.drawable.i_copy, measure ? "Copy text" : "Copy value", () -> copy(v.text));
        if (measure) m.add(R.drawable.i_copy, "Copy number", () -> copy(v.number));
        m.add(R.drawable.i_copy, "Copy name", () -> copy(measure ? "[" + v.name + "]" : "#" + v.name + "#"));
        m.show(v.name);
    }

    private final class Rows extends BaseAdapter {
        List<Row> all = new ArrayList<>();
        @Override public int getCount() { return all.size(); }
        @Override public Object getItem(int i) { return all.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int i) { return i < all.size() && all.get(i).tap != null; }

        @Override public View getView(int i, View old, ViewGroup parent) {
            LinearLayout l = (LinearLayout) old;
            if (l == null) {
                l = Ui.column(LogActivity.this);
                l.setPadding(Ui.dp(LogActivity.this, 20), Ui.dp(LogActivity.this, 10), Ui.dp(LogActivity.this, 20), Ui.dp(LogActivity.this, 10));
                LinearLayout top = new LinearLayout(LogActivity.this);
                top.addView(Ui.text(LogActivity.this, "", 12, Ui.TEXT));
                TextView right = Ui.text(LogActivity.this, "", 12, Ui.FAINT);
                right.setPadding(Ui.dp(LogActivity.this, 8), 0, 0, 0);
                top.addView(right, new LinearLayout.LayoutParams(0, -2, 1));
                l.addView(top);
                TextView text = Ui.text(LogActivity.this, "", 14, Ui.TEXT);
                text.setPadding(0, Ui.dp(LogActivity.this, 3), 0, 0);
                text.setMaxLines(6);
                text.setEllipsize(android.text.TextUtils.TruncateAt.END);
                l.addView(text);
            }
            Row r = all.get(i);
            ViewGroup top = (ViewGroup) l.getChildAt(0);
            TextView left = (TextView) top.getChildAt(0), right = (TextView) top.getChildAt(1), text = (TextView) l.getChildAt(1);
            top.setVisibility(r.left.isEmpty() ? View.GONE : View.VISIBLE);
            left.setText(r.left);
            left.setTextColor(r.color);
            right.setText(r.right);
            text.setText(r.text);
            text.setTextColor(r.head ? Ui.ACCENT : r.left.isEmpty() ? Ui.FAINT : Ui.TEXT);
            return l;
        }
    }
}
