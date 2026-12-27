// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import app.drizzle.App;
import app.drizzle.R;
import app.drizzle.engine.Files;
import app.drizzle.engine.Skin;

/**
 * Every skin with its picture, suite by suite and folder by folder, which fold. A tap shows it bigger and puts it on the wallpaper or into a widget, whose page opens with it.
 * Opened from such a page (extra INTO) a tap puts it in there or takes it off, and holding it shows the rest.
 */
public final class GalleryActivity extends Activity {

    static final String INTO = "into";

    /** One file of a skin: those with several look different in each. */
    static final class One {
        final String id, file, suite, name;
        /** The folders between the suite and the skin's own. */
        final String under;
        /** The file's own name when the skin has others, else empty. */
        final String variant;
        One(String id, String file, String suite, String under, String name, String variant) { this.under = under; this.id = id; this.file = file; this.suite = suite; this.name = name; this.variant = variant; }
        String title() { return variant.isEmpty() ? name : name + ", " + variant; }
    }

    /** The line with the name of a suite, or of a folder in one. A tap folds what is below it. */
    static final class Head {
        final String name, key;
        final boolean suite, open;
        final int count;
        Head(String name, String key, boolean suite, boolean open, int count) { this.name = name; this.key = key; this.suite = suite; this.open = open; this.count = count; }
        @Override public String toString() { return name; }
    }

    private Desktop desk;
    private boolean wallpapers, widgets, into;
    /** What was in there when this opened, by id and file. Those come first. */
    private final java.util.Set<String> before = new java.util.HashSet<>();
    private List<One> all;
    /** What the list shows: names of suites and folders, and the skins of a line. */
    private final List<Object> rows = new ArrayList<>();
    private EditText find;
    private ListView list;
    private TextView none;
    private int columns, wide;
    private Looks small, big;
    /** A skin may look different when this comes back from the editor. */
    private boolean edited;
    /** Only the newest look through the skins goes on. */
    private volatile int reading;

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int i) { return rows.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int i) { return rows.get(i) instanceof Head ? 0 : 1; }
        // the skins in a line are pressed, not the line
        @Override public boolean isEnabled(int i) { return false; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public View getView(int i, View was, ViewGroup in) {
            GalleryActivity a = GalleryActivity.this;
            if (rows.get(i) instanceof Head) return head((Head) rows.get(i), (LinearLayout) was);
            LinearLayout l = (LinearLayout) was;
            if (l == null || l.getChildCount() != columns) {
                l = new LinearLayout(a);
                l.setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 12), 0);
                int m = Ui.dp(a, 5);
                for (int k = 0; k < columns; k++) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1); p.setMargins(m, m, m, m); l.addView(cell(), p); }
            }
            List<?> line = (List<?>) rows.get(i);
            for (int k = 0; k < columns; k++) fill(l.getChildAt(k), k < line.size() ? (One) line.get(k) : null);
            return l;
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        into = getIntent().getBooleanExtra(INTO, false);
        desk = into ? Desktop.of(this) : ((App) getApplication()).desktop();
        if (into) for (Desktop.Placed p : desk.placed) before.add(key(p.id(), p.file));
        wallpapers = WallpaperActivity.wallpapers(this);
        widgets = Widgets.can(this);
        LinearLayout page = Ui.column(this);
        View install = Ui.withIcon(Ui.button(this, "Install", () -> startActivity((into ? desk.page(SkinsActivity.class) : new Intent(this, SkinsActivity.class)).putExtra("install", true))), R.drawable.i_install);
        // folders, fonts of a suite, and deleting
        page.addView(Ui.bar(this, "Skins", !into ? "" : desk.isWidget() ? "In the widget" : wallpapers ? "On the wallpaper" : "On the screen", true, into ? new View[]{Ui.iconButton(this, R.drawable.i_log, "Files and folders", () -> startActivity(desk.page(SkinsActivity.class))), install} : new View[]{install}));
        find = Ui.field(this, "Find a skin");
        find.setSingleLine();
        find.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence x, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence x, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable e) { fill(); }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 4));
        page.addView(find, p);
        none = Ui.text(this, "One moment", 15, Ui.FAINT);
        none.setPadding(Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 20), 0);
        page.addView(none);
        list = new ListView(this);
        list.setId(android.R.id.list);
        list.setDivider(null);
        list.setClipToPadding(false);
        list.setPadding(0, 0, 0, Ui.dp(this, 16));
        list.setItemsCanFocus(true);
        list.setAdapter(adapter);
        page.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        Ui.whole(this);
        Ui.clear(page);
        setContentView(page);
        if (widgets && !into) desk.widgets.start();
    }

    // ---- what folds

    private View head(Head h, LinearLayout was) {
        LinearLayout out = was, r;
        if (out == null) {
            out = Ui.column(this);
            r = Ui.row(this);
            r.setBackground(Ui.back(this, 0, 16));
            r.setMinimumHeight(Ui.dp(this, 48));
            r.addView(Ui.icon(this, R.drawable.i_chevron, Ui.FAINT), new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
            TextView name = Ui.medium(Ui.text(this, "", 17, Ui.TEXT));
            name.setSingleLine();
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
            r.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(Ui.text(this, "", 14, Ui.FAINT));
            if (android.os.Build.VERSION.SDK_INT >= 28) r.setAccessibilityHeading(true);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.setMargins(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
            out.addView(r, p);
        }
        r = (LinearLayout) out.getChildAt(0);
        r.setPadding(Ui.dp(this, h.suite ? 8 : 24), 0, Ui.dp(this, 14), 0);
        r.getChildAt(0).setRotation(h.open ? 90 : 0);
        TextView name = (TextView) r.getChildAt(1);
        name.setText(h.name);
        name.setTextSize(h.suite ? 17 : 15);
        name.setTextColor(h.suite ? Ui.TEXT : Ui.FAINT);
        ((TextView) r.getChildAt(2)).setText(String.valueOf(h.count));
        r.setTag(h.key);
        r.setContentDescription(h.name + ", " + (h.count == 1 ? "1 skin" : h.count + " skins") + (h.open ? ", open" : ", folded"));
        r.setOnClickListener(v -> fold(h));
        return out;
    }

    /** Kept, so that the gallery opens as it was left. */
    private void fold(Head h) {
        if (!find.getText().toString().trim().isEmpty()) return;      // what was looked for is never hidden
        android.content.SharedPreferences s = getSharedPreferences("gallery", MODE_PRIVATE);
        s.edit().putBoolean(h.key, !h.open).apply();
        fill();
        // a remote stays on it
        if (!list.isInTouchMode()) list.post(() -> { View v = list.findViewWithTag(h.key); if (v != null) v.requestFocus(); });
    }

    private static String key(String id, String file) { return (id + "\\" + file).toLowerCase(Locale.ROOT); }

    /** From the page of the wallpaper or a widget this is a part of it, and Save is there. */
    private boolean here;
    @Override protected void onStart() { super.onStart(); if (into && !here) { here = true; desk.enter(); } }
    @Override protected void onStop() { if (here) { here = false; desk.leave(); } super.onStop(); }
    @Override protected void onPause() { if (into) desk.front = null; super.onPause(); }

    @Override protected void onResume() {
        super.onResume();
        if (into) desk.front = this;
        if (edited) { edited = false; if (small != null) { small.clear(); big.clear(); } }
        read();
    }
    @Override protected void onDestroy() { reading++; stop(); super.onDestroy(); }
    private void stop() { if (small != null) { small.stop(); big.stop(); } }
    @Override public void onConfigurationChanged(Configuration k) { super.onConfigurationChanged(k); fill(); }

    /** The folders may have thousands of files, so not while this page is drawn. */
    private void read() {
        int mine = ++reading;
        List<Files> folders = desk.folders();
        new Thread(() -> {
            List<One> l = new ArrayList<>();
            for (Files in : folders) for (Map.Entry<String, List<String>> e : desk.all(in).entrySet()) {
                String config = e.getKey(), id = Desktop.id(config, in.id);
                int cut = config.indexOf('\\'), last = config.lastIndexOf('\\');
                for (String f : e.getValue()) l.add(new One(id, f, Desktop.shown(Desktop.suite(id)), cut == last ? "" : config.substring(cut + 1, last).replace("\\", " / "), config.substring(last + 1), e.getValue().size() < 2 ? "" : f.replaceFirst("(?i)\\.ini$", "")));
            }
            runOnUiThread(() -> { if (mine == reading) { boolean first = all == null; all = l; fill(); if (first && Ui.tv(this)) list.requestFocus(); } });
            // what doesn't work of each
            long shown = System.nanoTime();
            boolean news = false;
            for (One o : l) {
                if (mine != reading) return;
                if (desk.seen(o.id, o.file) != null) continue;
                desk.look(o.id, o.file);
                news = true;
                if (System.nanoTime() - shown > 700_000_000L) { shown = System.nanoTime(); news = false; runOnUiThread(adapter::notifyDataSetChanged); }
            }
            if (news) runOnUiThread(adapter::notifyDataSetChanged);
        }, "gallery").start();
    }

    private void fill() {
        if (all == null) return;
        int now = getResources().getConfiguration().screenWidthDp;
        if (now != wide) {      // the pictures are made as big as they show
            wide = now;
            columns = Math.max(2, wide / (Ui.wide(this) ? 220 : 190));
            stop();
            small = new Looks(this, (wide - 24) / columns - 42, 96);
            big = new Looks(this, Math.min(420, wide - 72), 200);
        }
        String want = find.getText().toString().trim().toLowerCase(Locale.ROOT);
        rows.clear();
        // each suite with its folders. The skins that lie in no folder come first
        Map<String, Map<String, List<One>>> suites = new java.util.LinkedHashMap<>();
        java.util.Set<String> every = new java.util.HashSet<>();
        if (!before.isEmpty()) suites.put("", new java.util.TreeMap<>());
        for (One o : all) {
            boolean on = before.contains(key(o.id, o.file));
            String suite = on ? "" : Desktop.suite(o.id);
            every.add(Desktop.suite(o.id));
            if (!(o.suite + " " + o.under + " " + o.title() + " " + o.file).toLowerCase(Locale.ROOT).contains(want)) continue;
            suites.computeIfAbsent(suite, k -> new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER)).computeIfAbsent(on ? "" : o.under, k -> new ArrayList<>()).add(o);
        }
        android.content.SharedPreferences left = getSharedPreferences("gallery", MODE_PRIVATE);
        for (Map.Entry<String, Map<String, List<One>>> e : suites.entrySet()) {
            int n = 0;
            for (List<One> l : e.getValue().values()) n += l.size();
            if (n == 0) continue;
            boolean loaded = e.getKey().isEmpty();
            // many suites start folded, so that all of them can be seen
            boolean open = !want.isEmpty() || left.getBoolean(e.getKey(), loaded || every.size() <= 3);
            rows.add(new Head(loaded ? "Loaded" : e.getValue().values().iterator().next().get(0).suite, e.getKey(), true, open, n));
            if (!open) continue;
            for (Map.Entry<String, List<One>> in : e.getValue().entrySet()) {
                if (!in.getKey().isEmpty()) {
                    String key = e.getKey() + "\\" + in.getKey();
                    boolean is = !want.isEmpty() || left.getBoolean(key, true);
                    rows.add(new Head(in.getKey(), key, false, is, in.getValue().size()));
                    if (!is) continue;
                }
                for (int i = 0; i < in.getValue().size(); i += columns) rows.add(in.getValue().subList(i, Math.min(in.getValue().size(), i + columns)));
            }
        }
        none.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        none.setText(all.isEmpty() ? "No skins yet" : "No skin has this in its name");
        adapter.notifyDataSetChanged();
    }

    // ---- a skin in the list

    private GradientDrawable behind() {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF2A3B52, 0xFF131A26});
        g.setCornerRadius(Ui.dp(this, Ui.SMALL));
        return g;
    }

    private ImageView picture() {
        ImageView v = new ImageView(this);
        v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        v.setBackground(behind());
        int in = Ui.dp(this, 8);
        v.setPadding(in, in, in, in);
        return v;
    }

    private View cell() {
        LinearLayout c = Ui.column(this), r = Ui.row(this);
        c.setBackground(Ui.back(this, Ui.CARD, Ui.ROUND));
        int m = Ui.dp(this, 8);
        c.setPadding(m, m, m, Ui.dp(this, 12));
        c.setFocusable(true);
        c.addView(picture(), new LinearLayout.LayoutParams(-1, Ui.dp(this, 112)));
        r.setPadding(Ui.dp(this, 4), Ui.dp(this, 10), 0, 0);
        TextView name = Ui.medium(Ui.text(this, "", 15, Ui.TEXT)), where = Ui.text(this, "", 13, Ui.ACCENT);
        name.setSingleLine();
        name.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView warn = Ui.icon(this, R.drawable.i_warn, Ui.WARN);
        r.addView(warn, new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18)));
        r.addView(Ui.icon(this, R.drawable.i_check, Ui.ACCENT), new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
        c.addView(r);
        where.setPadding(Ui.dp(this, 4), Ui.dp(this, 5), 0, 0);
        c.addView(where);
        return c;
    }

    private void fill(View v, One o) {
        LinearLayout c = (LinearLayout) v, r = (LinearLayout) c.getChildAt(1);
        c.setVisibility(o == null ? View.INVISIBLE : View.VISIBLE);
        c.setTag(o == null ? null : o.id + "\\" + o.file);
        if (o == null) { c.getChildAt(0).setTag(null); return; }
        small.into((ImageView) c.getChildAt(0), o.id, o.file);
        ((TextView) r.getChildAt(0)).setText(o.title());
        boolean bad = bad(o);
        r.getChildAt(1).setVisibility(bad ? View.VISIBLE : View.GONE);
        r.getChildAt(2).setVisibility(into && in(desk, o) ? View.VISIBLE : View.GONE);
        String where = where(o);
        TextView w = (TextView) c.getChildAt(2);
        w.setText(where);
        w.setVisibility(where.isEmpty() ? View.GONE : View.VISIBLE);
        c.setContentDescription(o.title() + (where.isEmpty() ? "" : ", " + where) + (bad ? ", not all of it works on Android" : ""));
        c.setOnClickListener(x -> { if (into) pick(o); else open(o); });
        if (into) c.setOnLongClickListener(x -> { open(o); return true; });
    }

    private boolean bad(One o) { Skin.Look l = desk.seen(o.id, o.file); return l != null && !l.missing.isEmpty(); }
    private static boolean in(Desktop d, One o) { Desktop.Placed p = d.find(o.id); return p != null && p.file.equalsIgnoreCase(o.file); }

    private String where(One o) {
        if (into) return !in(desk, o) ? "" : desk.isWidget() ? "In this widget" : wallpapers ? "On the wallpaper" : "On the screen";
        List<String> l = new ArrayList<>();
        if (in(desk, o)) l.add(wallpapers ? "On the wallpaper" : "On the screen");
        int n = 0;
        if (widgets) for (Widget w : desk.widgets.all()) if (in(w, o)) n++;
        if (n > 0) l.add((l.isEmpty() ? "In " : "in ") + (n == 1 ? "a widget" : n + " widgets"));
        return String.join(", ", l);
    }

    /** Puts it in or takes it off, so that several go in one after the other. */
    private void pick(One o) {
        Desktop.Placed p = desk.find(o.id);
        if (p != null && p.file.equalsIgnoreCase(o.file)) desk.remove(p); else desk.added = desk.add(o.id, o.file);
        adapter.notifyDataSetChanged();
    }

    // ---- one skin

    private void open(One o) {
        Skin.Look l = desk.look(o.id, o.file);
        StringBuilder b = new StringBuilder();
        String about = l.metadata.get("information"), author = l.metadata.get("author");
        if (about != null) b.append(about.replace(" | ", "\n").replace("|", "\n"));
        if (author != null && !author.isEmpty()) b.append(b.length() == 0 ? "" : "\n").append("By ").append(author);
        if (l.error != null) b.append(b.length() == 0 ? "" : "\n\n").append(l.error);
        if (!l.missing.isEmpty()) b.append(b.length() == 0 ? "" : "\n\n").append("Not on Android: ").append(String.join(", ", l.missing));
        ImageView v = picture();
        Ui.Menu m = new Ui.Menu(this).view(v, Ui.dp(this, Ui.wide(this) ? 180 : 216)).words(b);
        boolean on = in(desk, o);
        if (into) m.add(on ? R.drawable.i_close : R.drawable.i_add, on ? "Unload" : "Load", () -> pick(o));
        else m.add(wallpapers ? R.drawable.i_wallpaper : R.drawable.i_screen, wallpapers ? "Add to the wallpaper" : "Add to the screensaver", already(desk, o), () -> to(desk, o));
        if (widgets && !into) m.add(R.drawable.i_widgets, "Add to a widget", () -> widget(o));
        m.add(R.drawable.i_edit, "Edit", () -> { edited = true; desk.edit(o.id, o.file); });
        m.show(o.title());
        v.post(() -> big.into(v, o.id, o.file));      // once it is on the screen
    }

    /** One skin is in a place once, as in Rainmeter. */
    private static String already(Desktop d, One o) {
        Desktop.Placed p = d.find(o.id);
        return p == null ? "" : p.file.equalsIgnoreCase(o.file) ? "It is there already" : "Takes the place of " + p.file;
    }

    /** Its page opens with the skin in it, where it is moved, sized and saved. */
    private void to(Desktop d, One o) {
        startActivity(d.page(d.isWidget() ? WidgetActivity.class : WallpaperActivity.class).putExtra(WallpaperActivity.ADD, o.id).putExtra(WallpaperActivity.FILE, o.file));
    }

    /** Which of them, by how they look now, or a new one. */
    private void widget(One o) {
        desk.widgets.start();
        List<Widget> l = new ArrayList<>(desk.widgets.all());
        if (l.isEmpty()) { fresh(o); return; }
        AlertDialog[] d = {null};
        LinearLayout rows = Ui.column(this);
        for (Widget w : l) {
            w.fit();
            rows.addView(line(new DeskPicture(this, w, Ui.dp(this, 92)), w.name(), already(w, o), () -> { d[0].dismiss(); to(w, o); }));
        }
        android.widget.FrameLayout plus = new android.widget.FrameLayout(this);
        plus.setBackground(Ui.shape(this, Ui.HIGH, Ui.SMALL));
        plus.addView(Ui.icon(this, R.drawable.i_add, Ui.ACCENT), new android.widget.FrameLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30), android.view.Gravity.CENTER));
        rows.addView(line(plus, "A new widget", "", () -> { d[0].dismiss(); fresh(o); }));
        d[0] = new Ui.Menu(this).view(rows, -2).show("Add " + o.title() + " to");
    }

    private View line(View picture, String name, String about, Runnable r) {
        LinearLayout l = Ui.row(this), t = Ui.column(this);
        l.setBackground(Ui.back(this, 0, 16));
        l.setFocusable(true);
        l.setContentDescription(name);
        l.setOnClickListener(v -> r.run());
        l.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        l.addView(picture, new LinearLayout.LayoutParams(Ui.dp(this, 148), Ui.dp(this, 92)));
        t.setPadding(Ui.dp(this, 14), 0, 0, 0);
        TextView n = Ui.text(this, name, 16, Ui.TEXT);
        n.setMaxLines(2);
        n.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(n);
        if (!about.isEmpty()) { TextView s = Ui.text(this, about, 13, Ui.FAINT); s.setPadding(0, Ui.dp(this, 4), 0, 0); t.addView(s); }
        l.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        return l;
    }

    /** The home screen makes it, and then its page opens with the skin in it. */
    private void fresh(One o) {
        if (!WidgetActivity.add(this, o.id, o.file)) Ui.box(this, "Add a widget").setView(Ui.pad(this, Ui.words(this, "Hold the home screen, tap Widgets, then Drizzle. Then add the skin to it from here."))).setPositiveButton("OK", null).show();
    }
}
