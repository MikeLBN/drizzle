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

import app.drizzle.App;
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
        final TreeMap<String, Node> in = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        final List<String> files = new ArrayList<>();
        Node(String name, String config) { this.name = name; this.config = config; }
    }

    private Desktop desk;
    private LinearLayout list;
    private TextView path;
    private final Set<String> open = new HashSet<>();
    private Node tree = new Node("", "");
    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private String fontFor;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        desk = ((App) getApplication()).desktop();
        LinearLayout all = Ui.column(this), bar = Ui.row(this);
        all.setBackgroundColor(Ui.PANEL);
        bar.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 4));
        LinearLayout title = Ui.column(this);
        title.addView(Ui.text(this, "Skins", 20, Ui.TEXT));
        path = Ui.text(this, "", 12, Ui.FAINT);
        title.addView(path);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(Ui.button(this, "Folder", this::folder), Ui.gap(this, -2, -2, 0, 2));
        bar.addView(Ui.button(this, "Install", this::pickPackage), Ui.gap(this, -2, -2, 0, 2));
        all.addView(bar);
        ScrollView s = new ScrollView(this);
        list = Ui.column(this);
        list.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), Ui.dp(this, 24));
        s.addView(list);
        all.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        Ui.clear(all);
        setContentView(all);
        for (Desktop.Placed p : desk.placed) for (int i = p.config.indexOf('\\'); i > 0; i = p.config.indexOf('\\', i + 1)) open.add(p.config.substring(0, i));
        read();
        if (b == null) opened(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); opened(i); }
    @Override protected void onResume() { super.onResume(); show(); }
    @Override protected void onDestroy() { work.shutdownNow(); super.onDestroy(); }

    // ---- the tree

    private void read() {
        tree = new Node("", "");
        for (Map.Entry<String, List<String>> e : desk.all().entrySet()) {
            Node n = tree;
            for (String part : e.getKey().split("\\\\")) { Node up = n; n = n.in.computeIfAbsent(part, k -> new Node(part, up.config.isEmpty() ? part : up.config + "\\" + part)); }
            n.files.addAll(e.getValue());
        }
        if (tree.in.size() == 1) open.add(tree.in.firstEntry().getValue().config);
        path.setText(desk.usesOwnSkins() ? "In the app" : Storage.shown(this, desk.skinsDir()));
        show();
        Desktop d = desk;
        List<String[]> todo = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : desk.all().entrySet()) for (String f : e.getValue()) if (d.seen(e.getKey(), f) == null) todo.add(new String[]{e.getKey(), f});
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
        if (tree.in.isEmpty()) {
            TextView t = Ui.text(this, desk.skinsDir().isDirectory() ? "No skins in this folder" : "This folder can't be read", 15, Ui.FAINT);
            t.setPadding(Ui.dp(this, 10), Ui.dp(this, 16), 0, 0);
            list.addView(t);
        }
        for (Node n : tree.in.values()) add(n, 0);
        if (focus != null) { View v = list.findViewWithTag(focus); if (v != null) v.requestFocus(); }
    }

    /** Skin files in a folder and below it: all, loaded, and not fully working. */
    private int[] count(Node n) {
        int[] c = {n.files.size(), 0, 0};
        Desktop.Placed p = desk.find(n.config);
        for (String f : n.files) {
            if (p != null && p.file.equalsIgnoreCase(f)) c[1]++;
            Skin.Look l = desk.seen(n.config, f);
            if (l != null && !l.missing.isEmpty()) c[2]++;
        }
        for (Node x : n.in.values()) { int[] k = count(x); for (int i = 0; i < 3; i++) c[i] += k[i]; }
        return c;
    }

    private void add(Node n, int depth) {
        boolean is = open.contains(n.config);
        int[] c = count(n);
        LinearLayout r = line(depth, n.config, () -> { if (!open.remove(n.config)) open.add(n.config); show(); });
        TextView arrow = Ui.text(this, is ? "▾" : "▸", 16, Ui.FAINT);
        arrow.setGravity(Gravity.CENTER);
        r.addView(arrow, new LinearLayout.LayoutParams(Ui.dp(this, 32), -2));
        r.addView(Ui.text(this, n.name, 16, c[2] > 0 ? Ui.WARN : Ui.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
        if (c[1] > 0) r.addView(Ui.text(this, c[1] + " loaded", 12, Ui.FAINT));
        r.addView(dots(n.config, "About " + n.name, () -> folder(n)), new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        r.setOnLongClickListener(v -> { folder(n); return true; });
        r.setContentDescription(n.name + ", folder");
        list.addView(r);
        if (!is) return;
        for (Node x : n.in.values()) add(x, depth + 1);
        for (String f : n.files) file(n, f, depth + 1);
    }

    private void file(Node n, String f, int depth) {
        Desktop.Placed p = desk.find(n.config);
        boolean on = p != null && p.file.equalsIgnoreCase(f);
        Skin.Look l = desk.seen(n.config, f);
        LinearLayout r = line(depth, n.config + "\\" + f, () -> {
            Desktop.Placed now = desk.find(n.config);
            // one variant of a skin at a time, as in Rainmeter
            if (now != null && now.file.equalsIgnoreCase(f)) desk.remove(now); else desk.add(n.config, f);
            show();
        });
        CheckBox b = new CheckBox(this);
        b.setChecked(on);
        b.setClickable(false);
        b.setFocusable(false);
        r.addView(b, new LinearLayout.LayoutParams(Ui.dp(this, 32), -2));
        LinearLayout t = Ui.column(this);
        boolean bad = l != null && !l.missing.isEmpty();
        t.addView(Ui.text(this, f, 15, bad ? Ui.WARN : Ui.TEXT));
        if (bad) t.addView(Ui.text(this, "Not on Android: " + String.join(", ", l.missing), 12, Ui.WARN));
        else if (l != null && l.error != null) t.addView(Ui.text(this, l.error, 12, Ui.FAINT));
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(dots(n.config + "\\" + f, "About " + f, () -> details(n.config, f)), new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        r.setOnLongClickListener(v -> { details(n.config, f); return true; });
        list.addView(r);
    }

    private TextView dots(String tag, String about, Runnable click) {
        TextView t = Ui.text(this, "⋮", 20, Ui.FAINT);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.back(this, 0, 20));
        t.setFocusable(true);
        t.setContentDescription(about);
        t.setTag(tag + "/more");
        t.setOnClickListener(v -> click.run());
        return t;
    }

    /** A folder can be unloaded or deleted as a whole, the skins that came with the app like any other. */
    void folder(Node n) {
        int[] c = count(n);
        List<String> names = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        if (c[1] > 0) { names.add("Unload"); r.add(() -> { for (Desktop.Placed p : new ArrayList<>(desk.placed)) if (p.config.equalsIgnoreCase(n.config) || p.config.toLowerCase(java.util.Locale.ROOT).startsWith(n.config.toLowerCase(java.util.Locale.ROOT) + "\\")) desk.remove(p); show(); }); }
        names.add("Delete");
        r.add(() -> Ui.sure(this, "Delete " + n.config + " with all its files? This can't be undone.", "Delete", () -> { try { desk.delete(n.config); } catch (IOException e) { Ui.say(this, Ui.why(e)); } read(); }));
        Ui.sheet(this, n.name, c[0] + (c[0] == 1 ? " skin file" : " skin files") + (c[1] > 0 ? ", " + c[1] + " loaded" : ""), names, r);
    }

    private LinearLayout line(int depth, String tag, Runnable click) {
        LinearLayout r = Ui.row(this);
        r.setPadding(Ui.dp(this, 6 + 22 * depth), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
        r.setMinimumHeight(Ui.dp(this, 46));
        r.setBackground(Ui.back(this, 0, 8));
        r.setFocusable(true);
        r.setTag(tag);
        r.setOnClickListener(v -> click.run());
        return r;
    }

    // ---- one skin

    void details(String config, String file) {
        Skin.Look l = desk.look(config, file);
        Desktop.Placed p = desk.find(config);
        Skin s = p != null && p.file.equalsIgnoreCase(file) ? p.skin : null;
        StringBuilder b = new StringBuilder(config);
        for (String k : new String[]{"name", "author", "version", "license", "information"}) {
            String v = l.metadata.get(k);
            if (v != null && !v.isEmpty()) b.append("\n").append(Character.toUpperCase(k.charAt(0))).append(k.substring(1)).append(": ").append(v.replace(" | ", "\n").replace("|", "\n"));
        }
        if (l.error != null) b.append("\n\n").append(l.error);
        if (!l.missing.isEmpty()) b.append("\n\nNot on Android:\n").append(String.join("\n", l.missing));
        boolean fonts = s != null && !s.standIns().isEmpty();
        if (fonts) { b.append("\n\nFonts that aren't here:"); for (Map.Entry<String, String> e : s.standIns().entrySet()) b.append("\n").append(e.getKey()).append(", shown in ").append(e.getValue()); }
        if (s != null && !s.messages().isEmpty()) b.append("\n\nMessages:\n").append(String.join("\n", s.messages()));

        List<String> n = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        if (fonts) { n.add("Add the font to " + Desktop.suite(config)); r.add(() -> { fontFor = Desktop.suite(config); pick(FONT, ACCESS_FONT); }); }
        n.add(s != null ? "Unload" : "Load");
        r.add(() -> { if (s != null) desk.remove(p); else desk.add(config, file); show(); });
        n.add("Edit");
        r.add(() -> desk.run(null, Files.ROOT + config + "\\" + file, ""));
        Ui.sheet(this, file, b, n, r);
    }

    // ---- the folder

    private void folder() {
        List<String> n = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        n.add("Choose a folder");
        r.add(() -> { if (Storage.allowed(this)) choose(); else Storage.ask(this, ACCESS_FOLDER); });
        if (!desk.usesOwnSkins()) { n.add("Back to the app's own folder"); r.add(() -> use(desk.ownSkins())); }
        n.add("Read again");
        r.add(() -> { desk.refreshAll(); read(); });
        Ui.sheet(this, "Skins folder", desk.usesOwnSkins() ? "In the app" : Storage.shown(this, desk.skinsDir()), n, r);
    }

    private void choose() {
        File now = desk.usesOwnSkins() ? null : desk.skinsDir().getParentFile();
        Storage.browse(this, now != null && now.canRead() ? now : null, null, dir -> {
            File from = desk.skinsDir();
            if (dir.equals(from)) return;
            if (dir.getPath().startsWith(from.getPath() + File.separator)) { Ui.say(this, "That folder is inside the skins folder"); return; }
            Files f = new Files(dir);
            if (hasSkins(f.dir, 0)) { use(dir); return; }
            new AlertDialog.Builder(this).setMessage("There are no skins in " + dir.getName() + ". Copy yours there?")
                    .setPositiveButton("Copy", (d, w) -> busy(() -> Desktop.copy(from, dir), () -> use(dir)))
                    .setNeutralButton("Leave it empty", (d, w) -> use(dir)).setNegativeButton("Cancel", null).show();
        });
    }

    private static boolean hasSkins(File dir, int depth) {
        File[] all = dir.listFiles();
        if (all == null || depth > 4) return false;
        for (File f : all) if (f.isDirectory() ? hasSkins(f, depth + 1) : depth > 0 && f.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".ini")) return true;
        return false;
    }

    private void use(File dir) { desk.setSkinsDir(dir); open.clear(); read(); }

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
    }

    @Override public void onRequestPermissionsResult(int what, String[] names, int[] results) { granted(what); }

    private void granted(int what) {
        if (!Storage.allowed(this)) return;
        if (what == ACCESS_FOLDER) choose(); else pick(what == ACCESS_FONT ? FONT : PACKAGE, what);
    }

    /** A package opened from another app. */
    private void opened(Intent i) {
        Uri u = i == null ? null : Intent.ACTION_SEND.equals(i.getAction()) ? i.getParcelableExtra(Intent.EXTRA_STREAM) : i.getData();
        if (u != null) took(PACKAGE, u);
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
        File dir = desk.files().find(Files.ROOT + fontFor + "\\@Resources\\Fonts");
        busy(() -> {
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Can't create " + dir.getName());
            File tmp = new File(dir, "new.font");
            try (InputStream in = stream(u)) { Ini.save(tmp, Ini.bytes(in)); }
            String family = app.drizzle.engine.Fonts.family(tmp);
            if (family == null) { tmp.delete(); throw new IOException("This isn't a font file"); }
            File to = new File(dir, app.drizzle.engine.Fonts.fileName(tmp));
            if (!tmp.renameTo(to)) { tmp.delete(); throw new IOException("Can't write " + to.getName()); }
        }, () -> { desk.refreshAll(); show(); Ui.say(this, "Added"); });
    }

    private void install(Package p) {
        LinearLayout all = Ui.column(this);
        all.setPadding(Ui.dp(this, 22), Ui.dp(this, 8), Ui.dp(this, 22), 0);
        if (p.header != null) {
            android.graphics.Bitmap b = BitmapFactory.decodeByteArray(p.header, 0, p.header.length);
            if (b != null) { ImageView v = new ImageView(this); v.setImageBitmap(b); v.setAdjustViewBounds(true); all.addView(v, new LinearLayout.LayoutParams(-1, -2)); }
        }
        String about = (p.author.isEmpty() ? "" : "By " + p.author) + (p.version.isEmpty() ? "" : (p.author.isEmpty() ? "Version " : ", version ") + p.version);
        if (!about.isEmpty()) all.addView(Ui.text(this, about, 14, Ui.FAINT));
        for (boolean skins : new boolean[]{true, false}) for (String n : new ArrayList<>(skins ? p.skins : p.layouts)) {
            CheckBox b = new CheckBox(this);
            boolean there = skins && desk.files().find(Files.ROOT + n).isDirectory();
            b.setText((skins ? n : "Layout: " + n) + (there ? p.replaces() ? " (the old one goes to @Backup)" : " (added to yours)" : ""));
            b.setChecked(true);
            b.setOnCheckedChangeListener((v, on) -> { Set<String> to = skins ? p.skins : p.layouts; if (on) to.add(n); else to.remove(n); });
            all.addView(b);
        }
        CheckBox load = new CheckBox(this);
        load.setText(p.loadLayout.isEmpty() ? "Load the skin" : "Load the layout");
        load.setChecked(true);
        if (!p.loadLayout.isEmpty() || !p.loadSkins.isEmpty()) all.addView(load);
        if (!p.plugins.isEmpty()) {
            TextView t = Ui.text(this, "Plugins are Windows programs and stay out: " + String.join(", ", p.plugins), 13, Ui.WARN);
            t.setPadding(0, Ui.dp(this, 8), 0, 0);
            all.addView(t);
        }
        ScrollView s = new ScrollView(this);
        s.addView(all);
        new AlertDialog.Builder(this).setTitle(p.name.isEmpty() ? "Install skins" : p.name).setView(s).setNegativeButton("Cancel", null)
                .setPositiveButton("Install", (d, w) -> busy(() -> p.install(desk.skinsDir(), desk.layoutsDir()), () -> installed(p, load.isChecked())))
                .setOnDismissListener(d -> { }).show();
    }

    private void installed(Package p, boolean load) {
        try { p.close(); } catch (IOException e) { /* only a copy */ }
        desk.refreshAll();
        if (load) {
            try {
                if (!p.loadLayout.isEmpty() && p.layouts.contains(p.loadLayout)) desk.layouts.load(p.loadLayout);
                for (String c : p.loadSkins) {
                    int i = c.lastIndexOf('\\');
                    boolean ini = c.toLowerCase(java.util.Locale.ROOT).endsWith(".ini");
                    desk.add(ini && i > 0 ? c.substring(0, i) : c, ini && i > 0 ? c.substring(i + 1) : "");
                }
            } catch (IOException e) { Ui.say(this, Ui.why(e)); }
        }
        open.addAll(p.skins);
        read();
        Ui.say(this, "Installed");
    }

    private interface Work { void run() throws IOException; }

    private void busy(Work w, Runnable done) {
        AlertDialog d = new AlertDialog.Builder(this).setMessage("One moment").setCancelable(false).show();
        new Thread(() -> {
            String error = null;
            try { w.run(); } catch (IOException | RuntimeException e) { error = Ui.why(e); }
            String e = error;
            runOnUiThread(() -> { if (isDestroyed()) return; d.dismiss(); if (e == null) done.run(); else { Ui.say(this, e); read(); } });
        }).start();
    }
}
