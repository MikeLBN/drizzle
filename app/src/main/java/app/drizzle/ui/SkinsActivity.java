// Drizzle, GPL v2. The folders of Rainmeter's Manage window.
package app.drizzle.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import app.drizzle.R;
import app.drizzle.engine.Files;
import app.drizzle.engine.Ini;
import app.drizzle.engine.Package;
import app.drizzle.engine.Skin;

/** All skins in their folders, with a check in front of the loaded ones. Skins that don't fully work on Android are amber. */
public final class SkinsActivity extends Activity {
    private static final int PACKAGE = 1, FONT = 2, ACCESS_FOLDER = 3, ACCESS_PACKAGE = 4, ACCESS_FONT = 5;

    /** A folder: other folders in it, and its .ini files when it's a skin. */
    private static final class Node {
        final String name, config;
        /** The name with its skins folder. */
        final String id;
        final TreeMap<String, Node> in = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        final List<String> files = new ArrayList<>();
        Node(String name, String config, String folder) { this.name = name; this.config = config; id = Desktop.id(config, folder); }
    }

    private Desktop desk;
    private LinearLayout list;
    private ScrollView scroll;
    /** Where rows go now. */
    private LinearLayout into;
    private final Set<String> open = new HashSet<>();
    /** One tree for each skins folder. */
    private final java.util.LinkedHashMap<Files, Node> trees = new java.util.LinkedHashMap<>();
    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private String fontFor;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        desk = Desktop.of(this);
        LinearLayout all = Ui.column(this), bar = Ui.bar(this, "Skins", desk.isWidget() ? "In the widget" : "", true, Ui.iconButton(this, R.drawable.i_folder, "Folders", this::folders), Ui.withIcon(Ui.button(this, "Install", this::pickPackage), R.drawable.i_install));
        all.addView(bar);
        list = Ui.column(this);
        scroll = Ui.scroll(this, list);
        all.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        all.setBackgroundColor(Ui.BACK);
        Ui.whole(this);
        Ui.clear(all);
        setContentView(all);
        for (Desktop.Placed p : desk.placed) for (int i = p.config.indexOf('\\'); i > 0; i = p.config.indexOf('\\', i + 1)) open.add(Desktop.id(p.config.substring(0, i), Desktop.folder(p.id())));
        read();
        importing = getIntent().getBooleanExtra("import", false);
        if (b == null) { if (importing) pickPackage(); else opened(getIntent()); }
    }

    /** Opened by Import on the page of the wallpaper or a widget, which comes back once that is done. */
    private boolean importing;
    private void imported() { if (importing) finish(); else show(); }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); opened(i); }
    /** Opened from the page of the wallpaper or a widget, this is a part of it, and Save is there. Opened by a package it is on its own. */
    private boolean here;
    @Override protected void onStart() { super.onStart(); if (!here && (desk.editing() || desk.draft())) { here = true; desk.enter(); } }
    @Override protected void onStop() { if (here) { here = false; desk.leave(); } super.onStop(); }
    @Override public void onBackPressed() { if (isTaskRoot() && desk.edited()) startActivity(desk.page(desk.isWidget() ? WidgetActivity.class : MainActivity.class)); super.onBackPressed(); }

    @Override protected void onResume() { super.onResume(); desk.front = this; show(); }
    @Override protected void onPause() { desk.front = null; super.onPause(); }
    @Override protected void onDestroy() { looks.stop(); work.shutdownNow(); super.onDestroy(); }

    // ---- the tree

    private void read() {
        Desktop d = desk;
        List<String[]> todo = new ArrayList<>();
        trees.clear();
        for (Files in : desk.folders()) {
            Node tree = new Node("", "", in.id);
            trees.put(in, tree);
            for (Map.Entry<String, List<String>> e : desk.all(in).entrySet()) {
                Node n = tree;
                for (String part : e.getKey().split("\\\\")) { Node up = n; n = n.in.computeIfAbsent(part, k -> new Node(part, up.config.isEmpty() ? part : up.config + "\\" + part, in.id)); }
                n.files.addAll(e.getValue());
                for (String f : e.getValue()) if (d.seen(n.id, f) == null) todo.add(new String[]{n.id, f});
            }
            if (tree.in.size() == 1) open.add(tree.in.firstEntry().getValue().id);
        }
        show();
        if (todo.isEmpty()) return;
        work.execute(() -> {
            long shown = 0;
            for (String[] t : todo) {
                if (Thread.interrupted()) return;
                d.look(t[0], t[1]);
                if (System.nanoTime() - shown > 500_000_000L) { shown = System.nanoTime(); runOnUiThread(this::show); }
            }
            runOnUiThread(this::show);
        });
    }

    void show() {
        View f = getCurrentFocus();
        Object focus = f == null ? null : f.getTag();
        list.removeAllViews();
        for (Map.Entry<Files, Node> e : trees.entrySet()) {
            Files in = e.getKey();
            if (trees.size() > 1) {
                TextView t = Ui.medium(Ui.text(this, where(in), 13, Ui.FAINT));
                t.setPadding(Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 14), 0);
                t.setTag("folder " + in.id);
                list.addView(t);
            }
            if (e.getValue().in.isEmpty()) {
                TextView t = Ui.text(this, in.there() ? "No skins in this folder" : "This folder isn't there now", 15, Ui.FAINT);
                t.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 6));
                list.addView(t);
            }
            // each suite is a card
            for (Node n : e.getValue().in.values()) { into = Ui.card(this, list, ""); add(n, 0); }
        }
        if (focus != null) { View v = list.findViewWithTag(focus); if (v != null) v.requestFocus(); } else if (Ui.tv(this)) list.requestFocus();
    }

    /** Skin files in a folder and below it: all, loaded, and not fully working. */
    private int[] count(Node n) {
        int[] c = {n.files.size(), 0, 0};
        Desktop.Placed p = desk.find(n.id);
        for (String f : n.files) {
            if (p != null && p.file.equalsIgnoreCase(f)) c[1]++;
            Skin.Look l = desk.seen(n.id, f);
            if (l != null && !l.missing.isEmpty()) c[2]++;
        }
        for (Node x : n.in.values()) { int[] k = count(x); for (int i = 0; i < 3; i++) c[i] += k[i]; }
        return c;
    }

    private void add(Node n, int depth) {
        boolean is = open.contains(n.id);
        int[] c = count(n);
        LinearLayout r = line(depth, n.id, () -> { if (!open.remove(n.id)) open.add(n.id); show(); });
        ImageView arrow = Ui.icon(this, R.drawable.i_chevron, Ui.FAINT);
        arrow.setRotation(is ? 90 : 0);
        r.addView(arrow, Ui.gap(this, Ui.dp(this, 18), Ui.dp(this, 18), 0, 6));
        TextView name = Ui.text(this, n.name, depth == 0 ? 17 : 16, Ui.TEXT);
        if (depth == 0) Ui.medium(name);
        name.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 8), 0);
        r.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        if (c[1] > 0) {
            TextView on = Ui.medium(Ui.text(this, depth == 0 ? c[1] + " on" : "On", 12, Ui.ACCENT));
            on.setPadding(Ui.dp(this, 9), Ui.dp(this, 4), Ui.dp(this, 9), Ui.dp(this, 4));
            on.setBackground(Ui.shape(this, 0x24A1C6EA, 12));
            r.addView(on, Ui.gap(this, -2, -2, 0, 4));
        }
        if (c[2] > 0) r.addView(warn(), Ui.gap(this, Ui.dp(this, 18), Ui.dp(this, 18), 0, 6));
        r.addView(dots(n.id, "About " + n.name, () -> folder(n)));
        r.setOnLongClickListener(v -> { folder(n); return true; });
        r.setContentDescription(n.name + ", folder");
        into.addView(r);
        if (!is) return;
        for (Node x : n.in.values()) add(x, depth + 1);
        for (String f : n.files) file(n, f, depth + 1);
    }

    private ImageView warn() { ImageView v = Ui.icon(this, R.drawable.i_warn, Ui.WARN); v.setContentDescription("Not all of it works on Android"); return v; }

    private void file(Node n, String f, int depth) {
        Desktop.Placed p = desk.find(n.id);
        boolean on = p != null && p.file.equalsIgnoreCase(f);
        Skin.Look l = desk.seen(n.id, f);
        LinearLayout r = line(depth, n.id + "\\" + f, () -> {
            Desktop.Placed now = desk.find(n.id);
            // one variant of a skin at a time, as in Rainmeter
            if (now != null && now.file.equalsIgnoreCase(f)) desk.remove(now); else desk.add(n.id, f);
            show();
        });
        ImageView look = new ImageView(this);
        look.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        look.setBackground(Ui.shape(this, Ui.HIGH, 10));
        int in = Ui.dp(this, 4);
        look.setPadding(in, in, in, in);
        looks.into(look, n.id, f);
        r.addView(look, Ui.gap(this, Ui.dp(this, 84), Ui.dp(this, 56), 0, 4));
        LinearLayout t = Ui.column(this);
        t.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
        boolean bad = l != null && !l.missing.isEmpty();
        t.addView(Ui.text(this, f, 15, Ui.TEXT));
        TextView about = bad ? Ui.text(this, "Not on Android: " + String.join(", ", l.missing), 12, Ui.WARN) : l != null && l.error != null ? Ui.text(this, l.error, 12, Ui.BAD) : null;
        if (about != null) { about.setPadding(0, Ui.dp(this, 4), 0, 0); t.addView(about); }
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        CheckBox b = Ui.check(this, "", on);
        b.setPadding(0, 0, 0, 0);
        b.setClickable(false);
        b.setFocusable(false);
        r.addView(b);
        r.addView(dots(n.id + "\\" + f, "About " + f, () -> details(n.id, f)));
        r.setOnLongClickListener(v -> { details(n.id, f); return true; });
        into.addView(r);
    }

    private final Looks looks = new Looks(this);

    private View dots(String tag, String about, Runnable click) {
        ImageView v = Ui.iconButton(this, R.drawable.i_more, about, click);
        v.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.FAINT));
        v.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        v.setTag(tag + "/more");
        return v;
    }

    /** A folder can be unloaded or deleted as a whole, the skins that came with the app like any other. */
    void folder(Node n) {
        int[] c = count(n);
        Ui.Menu m = new Ui.Menu(this).words(c[0] + (c[0] == 1 ? " skin file" : " skin files") + (c[1] > 0 ? ", " + c[1] + " on" : ""));
        if (c[1] > 0) m.add(R.drawable.i_close, "Unload", () -> { for (Desktop.Placed p : desk.below(n.id)) desk.remove(p); show(); });
        m.add(R.drawable.i_delete, "Delete", () -> Ui.sure(this, "Delete " + Desktop.shown(n.id) + " with all its files? This can't be undone.", "Delete", () -> { try { desk.delete(n.id); } catch (IOException e) { Ui.say(this, Ui.why(e)); } read(); }));
        m.show(n.name);
    }

    private LinearLayout line(int depth, String tag, Runnable click) {
        LinearLayout r = Ui.row(this);
        r.setPadding(Ui.dp(this, 6 + 12 * Math.min(depth, 1) + 8 * Math.max(0, depth - 1)), Ui.dp(this, 5), Ui.dp(this, 2), Ui.dp(this, 5));
        r.setMinimumHeight(Ui.dp(this, 52));
        r.setBackground(Ui.back(this, 0, 16));
        r.setFocusable(true);
        r.setTag(tag);
        r.setOnClickListener(v -> click.run());
        return r;
    }

    // ---- one skin

    void details(String id, String file) {
        Skin.Look l = desk.look(id, file);
        Desktop.Placed p = desk.find(id);
        String config = Desktop.config(id);
        Skin s = p != null && p.file.equalsIgnoreCase(file) ? p.skin : null;
        StringBuilder b = new StringBuilder(config);
        if (trees.size() > 1) for (Files in : trees.keySet()) if (in.id.equals(Desktop.folder(id))) b.append("\n").append(where(in));
        for (String k : new String[]{"name", "author", "version", "license", "information"}) {
            String v = l.metadata.get(k);
            if (v != null && !v.isEmpty()) b.append("\n").append(Character.toUpperCase(k.charAt(0))).append(k.substring(1)).append(": ").append(v.replace(" | ", "\n").replace("|", "\n"));
        }
        if (l.error != null) b.append("\n\n").append(l.error);
        if (!l.missing.isEmpty()) b.append("\n\nNot on Android:\n").append(String.join("\n", l.missing));
        boolean fonts = s != null && !s.standIns().isEmpty();
        if (fonts) { b.append("\n\nFonts that aren't here:"); for (Map.Entry<String, String> e : s.standIns().entrySet()) b.append("\n").append(e.getKey()).append(", shown in ").append(e.getValue()); }
        if (s != null && !s.messages().isEmpty()) b.append("\n\nMessages:\n").append(String.join("\n", s.messages()));

        Ui.Menu m = new Ui.Menu(this).words(b);
        if (fonts) m.add(R.drawable.i_add, "Add the font to " + Desktop.suite(config), () -> { fontFor = Desktop.suite(id); pick(FONT, ACCESS_FONT); });
        m.add(s != null ? R.drawable.i_close : R.drawable.i_check, s != null ? "Unload" : "Load", () -> { if (s != null) desk.remove(p); else desk.add(id, file); show(); });
        m.add(R.drawable.i_edit, "Edit", () -> desk.edit(id, file));
        m.show(file);
    }

    // ---- the skins folders

    private String where(Files in) { return in.id.isEmpty() ? "In the app" : Storage.shown(this, new File(in.id)); }

    /** The one in the app is always there. Others are added and removed, and their files stay as they are. */
    private void folders() {
        Ui.Menu m = new Ui.Menu(this).add(R.drawable.i_add, "Add a folder", () -> { if (Storage.allowed(this)) choose(); else Storage.ask(this, ACCESS_FOLDER); });
        for (Files in : desk.folders()) if (!in.id.isEmpty()) m.add(R.drawable.i_close, "Remove " + where(in), () -> remove(in));
        m.add(R.drawable.i_refresh, "Read again", () -> { looks.clear(); desk.refreshAll(); read(); });
        m.show("Skins folders");
    }

    private void remove(Files in) {
        int loaded = 0;
        for (Desktop.Placed p : desk.shown()) if (Desktop.folder(p.id()).equals(in.id)) loaded++;
        Runnable go = () -> { desk.removeFolder(in.id); read(); };
        if (loaded == 0) go.run(); else Ui.sure(this, (loaded == 1 ? "One skin" : loaded + " skins") + " in the " + desk.place() + " will be unloaded. The files stay.", "Remove", go);
    }

    private void choose() {
        Storage.browse(this, null, null, dir -> {
            if (!desk.addFolder(dir)) { Ui.say(this, "This folder is there already"); return; }
            read();
            scroll.post(() -> { View v = list.findViewWithTag("folder " + dir.getPath()); if (v != null) scroll.smoothScrollTo(0, v.getTop()); });
        });
    }

    // ---- packages

    private void pickPackage() { pick(PACKAGE, ACCESS_PACKAGE); }

    /** Android's picker where there is one, which needs no permission, else the app's own. */
    private void pick(int what, int access) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        boolean tv = getPackageManager().hasSystemFeature("android.software.leanback");
        if (!tv && i.resolveActivity(getPackageManager()) != null) try { startActivityForResult(i, what); return; } catch (RuntimeException e) { /* the other way */ }
        if (!Storage.allowed(this)) { Storage.ask(this, access); return; }
        Storage.browse(this, null, what == FONT ? new String[]{".ttf", ".otf", ".ttc"} : new String[]{".rmskin", ".zip"}, f -> took(what, Uri.fromFile(f)));
    }

    @Override protected void onActivityResult(int what, int result, Intent data) {
        if (what >= ACCESS_FOLDER) { granted(what); return; }
        if (result == RESULT_OK && data != null && data.getData() != null) took(what, data.getData());
        else if (importing) finish();
    }

    @Override public void onRequestPermissionsResult(int what, String[] names, int[] results) { granted(what); }

    private void granted(int what) {
        if (!Storage.allowed(this)) return;
        if (what == ACCESS_FOLDER) choose(); else pick(what == ACCESS_FONT ? FONT : PACKAGE, what);
    }

    /** A package opened from another app. */
    private void opened(Intent i) {
        Uri u = i == null ? null : Intent.ACTION_SEND.equals(i.getAction()) ? i.getParcelableExtra(Intent.EXTRA_STREAM) : i.getData();
        if (u != null && !"drizzle".equals(u.getScheme())) took(PACKAGE, u);
    }

    private InputStream stream(Uri u) throws IOException {
        InputStream in;
        try { in = "file".equals(u.getScheme()) ? new FileInputStream(String.valueOf(u.getPath())) : getContentResolver().openInputStream(u); } catch (SecurityException e) { throw new IOException("Android doesn't allow reading this file"); }
        if (in == null) throw new IOException("Can't read the file");
        return in;
    }

    private void took(int what, Uri u) {
        if (what == FONT) { addFont(u); return; }
        Package[] p = {null};
        busy(() -> { try (InputStream in = stream(u)) { p[0] = desk.open(in); } }, () -> install(p[0]));
    }

    private void addFont(Uri u) {
        if (fontFor == null) return;
        Files in = desk.files(Desktop.folder(fontFor));
        if (in == null) return;
        File dir = in.find(Files.ROOT + Desktop.config(fontFor) + "\\@Resources\\Fonts");
        busy(() -> {
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Can't create " + dir.getName());
            File tmp = new File(dir, "new.font");
            try (InputStream from = stream(u)) { Ini.save(tmp, Ini.bytes(from)); }
            String family = app.drizzle.engine.Fonts.family(tmp);
            if (family == null) { tmp.delete(); throw new IOException("This isn't a font file"); }
            File to = new File(dir, app.drizzle.engine.Fonts.fileName(tmp));
            if (!tmp.renameTo(to)) { tmp.delete(); throw new IOException("Can't write " + to.getName()); }
        }, () -> { desk.refreshAll(); show(); Ui.say(this, "Added"); });
    }

    private void install(Package p) {
        Files home = desk.home(p.skins);
        LinearLayout all = Ui.column(this);
        all.setPadding(Ui.dp(this, 22), Ui.dp(this, 8), Ui.dp(this, 22), 0);
        if (p.header != null) {
            android.graphics.Bitmap b = BitmapFactory.decodeByteArray(p.header, 0, p.header.length);
            if (b != null) { ImageView v = new ImageView(this); v.setImageBitmap(b); v.setAdjustViewBounds(true); all.addView(v, new LinearLayout.LayoutParams(-1, -2)); }
        }
        String about = (p.author.isEmpty() ? "" : "By " + p.author) + (p.version.isEmpty() ? "" : (p.author.isEmpty() ? "Version " : ", version ") + p.version);
        if (!about.isEmpty()) all.addView(Ui.text(this, about, 14, Ui.FAINT));
        for (boolean skins : new boolean[]{true, false}) for (String n : new ArrayList<>(skins ? p.skins : p.layouts)) {
            CheckBox b = Ui.check(this, "", true);
            boolean there = skins && home.find(Files.ROOT + n).isDirectory();
            b.setText((skins ? n : "Layout: " + n) + (there ? p.replaces() ? " (the old one goes to @Backup)" : " (added to yours)" : ""));
            b.setOnCheckedChangeListener((v, on) -> { Set<String> to = skins ? p.skins : p.layouts; if (on) to.add(n); else to.remove(n); });
            all.addView(b);
        }
        CheckBox load = Ui.check(this, p.loadLayout.isEmpty() ? "Load the skin" : "Load the layout", true);
        String size = p.layoutSize();
        // a widget's layout goes into a widget, and which one only the user knows
        if (!size.isEmpty() && !desk.isWidget()) {
            load.setChecked(false);
            all.addView(Ui.text(this, "This layout is for a widget of " + size + ". Once it's installed, open a widget and tap Layouts.", 14, Ui.FAINT));
        } else if (!p.loadLayout.isEmpty() || !p.loadSkins.isEmpty()) all.addView(load);
        if (!p.plugins.isEmpty()) {
            TextView t = Ui.text(this, "Plugins are Windows programs and stay out: " + String.join(", ", p.plugins), 13, Ui.WARN);
            t.setPadding(0, Ui.dp(this, 8), 0, 0);
            all.addView(t);
        }
        ScrollView s = new ScrollView(this);
        s.addView(all);
        Ui.box(this, p.name.isEmpty() ? "Install skins" : p.name).setView(s).setNegativeButton("Cancel", null)
                .setPositiveButton("Install", (d, w) -> busy(() -> p.install(home.dir, desk.layoutsDir()), () -> installed(p, home.id, load.isChecked())))
                .setOnDismissListener(d -> { }).show();
    }

    private void installed(Package p, String folder, boolean load) {
        try { p.close(); } catch (IOException e) { /* only a copy */ }
        looks.clear();
        desk.refreshAll();
        if (load) {
            if (!p.loadLayout.isEmpty() && p.layouts.contains(p.loadLayout)) { MainActivity.load(this, desk, p.loadLayout, this::imported); Ui.say(this, "Installed"); return; }
            for (String c : p.loadSkins) {
                int i = c.lastIndexOf('\\');
                boolean ini = c.toLowerCase(java.util.Locale.ROOT).endsWith(".ini");
                desk.add(Desktop.id(ini && i > 0 ? c.substring(0, i) : c, folder), ini && i > 0 ? c.substring(i + 1) : "");
            }
        }
        for (String s : p.skins) open.add(Desktop.id(s, folder));
        read();
        Ui.say(this, "Installed");
        if (importing) finish();
    }

    private interface Work { void run() throws IOException; }

    private void busy(Work w, Runnable done) {
        AlertDialog d = Ui.box(this, "One moment").setCancelable(false).show();
        new Thread(() -> {
            String error = null;
            try { w.run(); } catch (IOException | RuntimeException e) { error = Ui.why(e); }
            String e = error;
            runOnUiThread(() -> { if (isDestroyed()) return; d.dismiss(); if (e == null) done.run(); else { Ui.say(this, e); read(); } });
        }).start();
    }
}
