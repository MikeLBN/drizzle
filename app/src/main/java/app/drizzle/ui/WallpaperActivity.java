// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import app.drizzle.R;


/**
 * The wallpaper as it will look, a little smaller, with its skins to move and size in it, and below it what else there is to do.
 * On a TV everything but the skins leaves after a while.
 */
public class WallpaperActivity extends Activity implements DeskView.Menu {
    Desktop desk;
    DeskView view;
    private LinearLayout page;
    private View nav;
    View header;
    FrameLayout stage;
    /** The tiles, or the background's settings in their place. */
    FrameLayout tools;
    private LinearLayout tiles;
    private TextView save, set;
    /** Below the header, only when there is something in it: setting the wallpaper. */
    private LinearLayout todo;
    /** What a widget says about itself, between it and the buttons. */
    View below;
    private BackgroundPanel panel;
    private boolean tv, asking, resting;
    private final Runnable rest = this::rest;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) { exported = b.getString("exported"); withSkins = b.getBoolean("withSkins"); }
        desk = Desktop.of(this);
        tv = Ui.tv(this);
        view = new DeskView(this, desk, this);
        view.setId(View.generateViewId());
        build();
    }

    private void build() {
        boolean wide = Ui.wide(this);
        if (view.getParent() != null) ((ViewGroup) view.getParent()).removeView(view);
        header = header();
        header.setBackgroundColor(Ui.BACK);
        stage = new FrameLayout(this);
        int m = dp(desk.isWidget() ? 0 : 12);
        stage.setPadding(m, desk.isWidget() ? 0 : dp(2), m, desk.isWidget() ? 0 : dp(wide ? 14 : 8));
        stage.addView(view);
        tiles = new LinearLayout(this);
        tiles.setOrientation(wide ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        tile(R.drawable.i_skins, "Skins", () -> startActivity(desk.page(GalleryActivity.class).putExtra(GalleryActivity.INTO, true)));
        tile(R.drawable.i_layouts, "Layouts", this::layouts);
        tile(R.drawable.i_background, "Background", this::background);
        tools = new FrameLayout(this);
        tools.setBackgroundColor(Ui.BACK);
        tools.addView(tiles, new FrameLayout.LayoutParams(-1, -2, wide ? Gravity.CENTER : Gravity.TOP));
        tiles.setPadding(dp(wide ? 6 : 11), dp(6), dp(wide ? 14 : 11), dp(6));
        page = Ui.column(this);
        page.addView(header, new LinearLayout.LayoutParams(-1, -2));
        if (todo != null) page.addView(todo, new LinearLayout.LayoutParams(-1, -2));
        if (wide) {
            LinearLayout both = new LinearLayout(this);
            both.addView(stage, new LinearLayout.LayoutParams(0, -1, 1));
            both.addView(tools, new LinearLayout.LayoutParams(-2, -1));
            tiles.getLayoutParams().width = dp(140);
            if (below != null) page.addView(below, new LinearLayout.LayoutParams(-1, -2));
            page.addView(both, new LinearLayout.LayoutParams(-1, 0, 1));
        } else {
            page.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));
            if (below != null) page.addView(below, new LinearLayout.LayoutParams(-1, -2));
            page.addView(tools, new LinearLayout.LayoutParams(-1, -2));
        }
        show(page);
        if (panel != null) place();
        if (tv && !resting) tiles.requestFocus();
        chrome(!resting);
    }

    /** With the app's places around it. */
    void show(LinearLayout page) { nav = Nav.with(this, page); }

    LinearLayout header() {
        set = Ui.withIcon(Ui.button(this, "Set " + (wallpapers(this) ? "wallpaper" : "screensaver"), () -> { desk.keep(); if (wallpapers(this)) setWallpaper(); else Saver.set(this, desk); }), wallpapers(this) ? R.drawable.i_wallpaper : R.drawable.i_screen);
        todo = Ui.row(this);
        todo.setPadding(dp(17), 0, dp(12), dp(8));
        todo.setBackgroundColor(Ui.BACK);
        todo.addView(set, Ui.gap(this, -2, -2, 0, 3));
        return Ui.bar(this, wallpapers(this) ? "Wallpaper" : "Screensaver", "", false, saves());
    }

    /** The button Save, which is bright while there is something to save. */
    TextView saves() { save = Ui.primary(this, "Save", this::save); save.setContentDescription("Save"); bright = true; return save; }
    private boolean bright;
    @Override public void changed() {
        boolean on = desk.edited();
        if (save == null || on == bright) return;
        bright = on;
        Ui.dim(save, !on);
    }

    void save() {
        if (panel != null) panel.done();
        desk.keep();
        changed();
        Ui.say(this, "Saved");
    }

    /** Asks about changes that aren't saved before another page takes the place of this one. */
    void leaving(Runnable go) {
        if (!desk.edited()) { go.run(); return; }
        Ui.box(this, "Save your changes?").setView(Ui.pad(this, Ui.words(this, "The " + (desk.isWidget() ? "widget" : wallpapers(this) ? "wallpaper" : "screensaver") + " stays as it was until you save.")))
                .setPositiveButton("Save", (d, w) -> { save(); go.run(); }).setNegativeButton("Don't save", (d, w) -> { desk.discard(); go.run(); }).setNeutralButton("Cancel", null).show();
    }

    private boolean here;
    @Override protected void onStart() { super.onStart(); if (!here) { here = true; desk.enter(); } }
    @Override protected void onStop() {
        if (here) { here = false; desk.leave(); }
        super.onStop();
    }

    /** The home button doesn't ask, so this says it while Android still shows what the app says. */
    private boolean going;
    /** Something of Android's comes to the front for a moment, and this page stays. */
    void going() { going = true; }
    @Override public void startActivityForResult(Intent i, int what, Bundle b) { going = true; super.startActivityForResult(i, what, b); }
    @Override protected void onUserLeaveHint() { if (!going && !isFinishing() && desk.edited()) Ui.say(this, "Not saved yet. Your changes wait in Drizzle."); super.onUserLeaveHint(); }

    private void tile(int icon, String name, Runnable r) {
        boolean wide = tiles.getOrientation() == LinearLayout.VERTICAL;
        LinearLayout.LayoutParams p = wide ? new LinearLayout.LayoutParams(-1, dp(76)) : new LinearLayout.LayoutParams(0, -2, 1);
        if (wide) p.setMargins(0, dp(4), 0, dp(4)); else p.setMargins(dp(4), 0, dp(4), 0);
        tiles.addView(Ui.tile(this, icon, name, r), p);
    }

    int dp(float v) { return Ui.dp(this, v); }

    /** Many TVs have no live wallpapers, but a screensaver. */
    static boolean wallpapers(android.content.Context c) { return c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_LIVE_WALLPAPER) || !Ui.tv(c); }

    @Override protected void onNewIntent(android.content.Intent i) { super.onNewIntent(i); setIntent(i); }

    @Override protected void onResume() {
        super.onResume();
        going = false;
        desk.front = this;
        desk.edit();
        desk.show(view);
        changed();
        view.size();
        view.invalidate();
        if (desk.root.prefs.getBoolean("stayOn", false)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        String menu = getIntent().getStringExtra("menu"), add = getIntent().getStringExtra(ADD), file = getIntent().getStringExtra(FILE);
        for (String s : new String[]{"menu", ADD, FILE}) getIntent().removeExtra(s);
        Desktop.Placed own = menu == null ? null : desk.find(menu);
        view.post(own != null ? () -> open(own) : add != null && file != null ? () -> { add(add, file); askSize(); } : this::askSize);
        awake();
        if (set == null) return;
        showSet();
    }

    /** A skin that was chosen in the gallery, and its file. */
    static final String ADD = "add", FILE = "file";

    /** It comes in like one from the list of skins, with a frame around it. The home screen has it after Save. */
    private void add(String id, String file) {
        Desktop.Placed p = desk.find(id);
        if (p == null || !p.file.equalsIgnoreCase(file)) {
            p = desk.add(id, file);
            say(tv ? "Added. Save keeps it." : "Drag it where you want it, then tap Save");
        }
        desk.added = p;
        view.choose(p);
        changed();
    }

    private void showSet() { if (set != null) todo.setVisibility(wallpapers(this) && isSet(this) || resting ? View.GONE : View.VISIBLE); }

    @Override protected void onPause() { desk.front = null; desk.gone(view); view.removeCallbacks(rest); super.onPause(); }

    @Override public void below() { tiles.requestFocus(); }
    @Override public void moving(boolean on) { }

    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); build(); showSet(); }

    // ---- a TV shows only the skins after a while

    private void chrome(boolean on) {
        resting = !on;
        header.setVisibility(on ? View.VISIBLE : View.GONE);
        showSet();
        tools.setVisibility(on ? View.VISIBLE : View.GONE);
        if (nav != null) nav.setVisibility(on && panel == null ? View.VISIBLE : View.GONE);
        if (!desk.isWidget() && tv) { int m = on ? dp(12) : 0; stage.setPadding(m, 0, m, on ? dp(14) : 0); }
    }

    private void awake() {
        view.removeCallbacks(rest);
        if (resting && panel == null) { chrome(true); if (tv) tiles.requestFocus(); }
        if (tv) view.postDelayed(rest, 15000);
    }

    private void rest() { if (panel == null && view.quiet()) { chrome(false); view.requestFocus(); view.unmark(); } }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        boolean asleep = resting && panel == null;
        awake();
        return asleep && e.getKeyCode() != KeyEvent.KEYCODE_BACK || super.dispatchKeyEvent(e);
    }

    @Override public void onBackPressed() { if (panel != null) panel.done(); else if (!view.back()) leaving(super::onBackPressed); }

    // ---- sizes

    /** Skins have their own pixels, which are small on a phone. Asked once for each suite. */
    private void askSize() {
        String suite = asking || isFinishing() ? null : desk.newSuite();
        if (suite == null) { if (!askRoom()) askMusic(); return; }
        asking = true;
        boolean was = desk.edited();
        int fit = Math.round(desk.fitZoom(suite)), wide = 0;
        for (Desktop.Placed p : desk.placed) if (Desktop.suite(p.id()).equalsIgnoreCase(suite)) wide = Math.max(wide, p.width());
        int[] zoom = {100};
        Ui.box(this, "Size of " + Desktop.shown(suite))
                .setView(Ui.pad(this, Ui.words(this, "It is " + wide + " pixels wide and this " + desk.place() + " " + desk.width + ".")))
                .setPositiveButton("Fit this " + desk.place() + ", " + fit + "%", (d, w) -> zoom[0] = fit)
                .setNegativeButton("Its own pixels, 100%", null)
                .setOnDismissListener(d -> {
                    asking = false;
                    if (zoom[0] == 100) desk.setSuiteZoom(suite, 100); else desk.adapt(suite, zoom[0]);
                    if (!was) desk.keep();       // they just said what they want
                    askSize();
                }).show();
    }

    /** A widget is small: a skin that comes into a full one would lie on the others. */
    private boolean askRoom() {
        Desktop.Placed p = asking || isFinishing() ? null : desk.added;
        if (p == null) return false;
        desk.added = null;
        Widget w = desk.isWidget() ? (Widget) desk : null;
        int all = w == null || p.skin == null || !desk.placed.contains(p) || !w.covers(p) ? 0 : Math.round(100 * w.smaller(false));
        if (all == 0) return false;
        asking = true;
        Ui.box(this, "No room for " + p.config.substring(p.config.lastIndexOf('\\') + 1))
                .setView(Ui.pad(this, Ui.words(this, "It lies on the others now. You can also make the widget bigger on the home screen.")))
                .setPositiveButton(all > 99 ? "Put them next to each other" : "Make all smaller, " + all + "%", (d, x) -> { w.smaller(true); changed(); }).setNegativeButton("Keep the sizes", null)
                .setOnDismissListener(d -> { asking = false; askMusic(); }).show();
        return true;
    }

    /** Once, when a skin shows what is playing. */
    private void askMusic() {
        String skin = desk.wantsMusic;
        if (asking || isFinishing() || askMore() || skin == null || desk.phone.music().allowed()) return;
        int asked = desk.root.prefs.getInt("music", desk.root.prefs.getBoolean("musicAsked", false) ? 2 : 0);
        if (asked > 1) return;
        asking = true;
        // the second time is right after Android's page, when nothing came of it
        desk.root.prefs.edit().putInt("music", asked == 0 ? 2 : 3).apply();
        if (asked == 1) { if (android.os.Build.VERSION.SDK_INT < 33) asking = false; else Music.blocked(this, () -> asking = false); return; }
        Music.ask(this, skin.substring(skin.lastIndexOf('\\') + 1), () -> asking = false);
    }

    /** Once for each, when a skin shows steps, Bluetooth devices or the sound, or sends notifications. */
    private boolean askMore() {
        for (java.util.Map.Entry<String, String> e : desk.wants.entrySet()) {
            String what = e.getKey(), done = "asked " + what;
            if (desk.phone.allows(what) || what.equals("notify") && android.os.Build.VERSION.SDK_INT < 33 || desk.root.prefs.getBoolean(done, false)) continue;
            asking = true;
            desk.root.prefs.edit().putBoolean(done, true).apply();
            boolean steps = what.equals("steps"), sound = what.equals("sound"), notify = what.equals("notify");
            Ui.box(this, steps ? "Count your steps?" : sound ? "Show the sound?" : notify ? "Let skins send notifications?" : "Show Bluetooth devices?")
                    .setView(Ui.pad(this, Ui.words(this, e.getValue().substring(e.getValue().lastIndexOf('\\') + 1) + (steps ? " shows the steps that the phone counts. Android calls it physical activity." : sound ? " moves to the sound that the phone plays. Android calls it recording audio, but Drizzle never uses the microphone, and keeps nothing." : notify ? " has something to tell you. This only lets Drizzle show notifications, not read those of other apps." : " shows what is connected, like headphones. Android calls it nearby devices."))))
                    .setPositiveButton("Allow", (d, w) -> { going(); requestPermissions(new String[]{Desktop.permission(what)}, 7); }).setNegativeButton("Not now", null)
                    .setOnDismissListener(d -> { asking = false; view.post(this::askSize); }).show();
            return true;
        }
        return false;
    }

    private void size(Desktop.Placed p) {
        // on the wallpaper what fits the whole suite, in a widget what fits this one
        int fit = desk.isWidget() ? (int) ((Widget) desk).fill(p) : Math.round(desk.fitZoom(Desktop.suite(p.id())));
        List<Integer> zooms = new ArrayList<>(new java.util.TreeSet<>(List.of(50, 75, 100, 125, 150, 200, 250, 300, 400, fit)));
        List<String> names = new ArrayList<>();
        for (int z : zooms) names.add(z + "%" + (z == 100 ? ", its own pixels" : z == fit ? ", fits this " + desk.place() : ""));
        names.add("Other");
        names.add("All of " + Desktop.suite(p.config) + " like this one");
        Ui.choose(this, "Size", names, zooms.indexOf(Math.round(p.zoom)), i -> {
            if (i < zooms.size()) { desk.setZoom(p, zooms.get(i)); if (desk.isWidget() && zooms.get(i) == fit) { p.x = Math.max(0, Math.min(p.x, 1 - p.shownWidth() / desk.width)); p.y = Math.max(0, Math.min(p.y, 1 - p.shownHeight() / desk.height)); } desk.save(); }
            else if (i == zooms.size()) Ui.ask(this, "Size in percent, 10 to 500", Integer.toString(Math.round(p.zoom)), t -> { if (t.matches("\\d{2,3}%?")) { desk.setZoom(p, Integer.parseInt(t.replace("%", ""))); desk.save(); } });
            else desk.adapt(Desktop.suite(p.id()), p.zoom);
        });
    }

    // ---- wallpaper

    static boolean isSet(android.content.Context c) { WallpaperInfo i = WallpaperManager.getInstance(c).getWallpaperInfo(); return i != null && i.getPackageName().equals(c.getPackageName()); }

    private void setWallpaper() {
        Intent i = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, new ComponentName(this, Wallpaper.class));
        try { startActivity(i); } catch (RuntimeException e) {
            try { startActivity(new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)); } catch (RuntimeException e2) { say("This device has no live wallpapers"); }
        }
    }

    void say(String s) { Ui.say(this, s); }

    private static String noExt(String f) { return f.replaceFirst("(?i)\\.ini$", ""); }

    // ---- layouts

    void layouts() {
        Ui.Menu m = new Ui.Menu(this).add(R.drawable.i_add, "Save as a new layout", () -> Ui.ask(this, "Name", "", s -> saveLayout(s, false)))
                .add(R.drawable.i_layouts, "New empty layout", () -> Ui.ask(this, "Name", "", this::emptyLayout))
                .add(R.drawable.i_install, "Import", () -> startActivity(desk.page(SkinsActivity.class).putExtra("import", true)));
        if (desk.layouts.hasBackup()) m.add(R.drawable.i_undo, "Back to before the last layout", () -> loadLayout(desk.layouts.backup));
        List<String> all = desk.layouts.names();
        // those of widgets and those of the wallpaper go in either, but most often one wants its own
        for (boolean own : new boolean[]{true, false}) {
            boolean first = true;
            for (String l : all) {
                Layouts.Look k = desk.layouts.look(l);
                if ((k.widget == desk.isWidget()) != own) continue;
                if (first) m.unbox(k.widget ? "For widgets" : wallpapers(this) ? "For the wallpaper" : "For the screen");
                first = false;
                m.add(R.drawable.i_layouts, l, k.about(), () -> layout(l));
            }
        }
        m.show("Layouts");
    }

    private void layout(String l) {
        new Ui.Menu(this).add(R.drawable.i_check, "Load", () -> loadLayout(l)).add(R.drawable.i_check, "Save over it", () -> saveLayout(l, true)).add(R.drawable.i_share, "Export", () -> export(l))
                .add(R.drawable.i_edit, "Rename", () -> Ui.ask(this, "Name", l, s -> { String wrong = Layouts.wrong(s); if (wrong != null) { say(wrong); return; } try { desk.layouts.rename(l, s); } catch (IOException e) { say(Ui.why(e)); } }))
                .add(R.drawable.i_delete, "Delete", () -> Ui.sure(this, "Delete the layout " + l + "?", "Delete", () -> desk.layouts.delete(l))).show(l);
    }

    private void saveLayout(String name, boolean over) {
        String wrong = Layouts.wrong(name);
        if (wrong != null) { say(wrong); return; }
        for (String l : desk.layouts.names()) if (!over && l.equalsIgnoreCase(name)) { Ui.sure(this, "Replace the layout " + l + "?", "Replace", () -> saveLayout(l, true)); return; }
        java.util.function.IntConsumer save = i -> { try { desk.layouts.save(name, i == 0); say("Saved"); } catch (IOException e) { say(Ui.why(e)); } };
        if (desk.background.kind.equals("none")) save.accept(0); else Ui.list(this, name, List.of("Skins and background", "Skins only"), save);
    }

    /** Nothing on the screen but the background, under a name. What was there can be brought back. */
    private void emptyLayout(String name) {
        String wrong = Layouts.wrong(name);
        if (wrong != null) { say(wrong); return; }
        for (String l : desk.layouts.names()) if (l.equalsIgnoreCase(name)) { say("There is a layout with this name already"); return; }
        try { desk.layouts.empty(name); } catch (IOException e) { say(Ui.why(e)); }
    }

    private void loadLayout(String l) { load(this, desk, l, this::askSize); }

    /** In a widget of another size, the user says what to do with the skins. */
    static void load(Activity a, Desktop desk, String l, Runnable then) {
        Layouts.Look k = desk.layouts.look(l);
        java.util.function.Consumer<Boolean> load = fit -> {
            try { desk.layouts.load(l, fit); } catch (IOException e) { Ui.say(a, Ui.why(e)); return; }
            List<String> gone = new ArrayList<>();
            for (Desktop.Placed p : desk.placed) if (p.waiting) gone.add(p.config);
            if (!gone.isEmpty()) Ui.say(a, "Not on this phone: " + String.join(", ", gone));
            then.run();
        };
        if (!desk.isWidget() || k.width <= 0 || Math.abs(k.width - desk.width) <= 2 && Math.abs(k.height - desk.height) <= 2) { load.accept(false); return; }
        Ui.box(a, l).setView(Ui.pad(a, Ui.words(a, "It was made for " + k.width + " × " + k.height + ", and this widget is " + desk.width + " × " + desk.height + ".")))
                .setPositiveButton("Keep the sizes", (d, w) -> load.accept(false)).setNegativeButton("Fit this widget", (d, w) -> load.accept(true)).show();
    }

    private static final int EXPORT = 71;
    private String exported;
    private boolean withSkins;

    private void export(String l) {
        Layouts.Look k = desk.layouts.look(l);
        String suites = String.join(", ", k.suites.keySet());
        Ui.list(this, "Export " + l, List.of("Only the layout\nThe other phone needs the same skins", "With its skins\nAll files of " + suites + ". Skins can hold private things, like your city or a key"), i -> {
            exported = l;
            withSkins = i == 1;
            try { startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, l + ".rmskin"), EXPORT); }
            catch (RuntimeException e) { say("This device has no place to save files"); }
        });
    }

    private void export(Uri to) {
        String l = exported;
        android.app.AlertDialog d = Ui.box(this, "One moment").setCancelable(false).show();
        new Thread(() -> {
            String said = "Exported";
            java.io.File f = new java.io.File(getCacheDir(), "export.rmskin");
            try {
                desk.layouts.export(l, withSkins, f);
                try (java.io.OutputStream out = getContentResolver().openOutputStream(to, "wt")) { java.nio.file.Files.copy(f.toPath(), out); }
            } catch (IOException | RuntimeException e) { said = Ui.why(e); } finally { f.delete(); }
            String s = said;
            runOnUiThread(() -> { if (!isDestroyed()) d.dismiss(); say(s); });
        }, "export").start();
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putString("exported", exported); b.putBoolean("withSkins", withSkins); }

    // ---- one skin

    /** Hold a skin: its own menu first, then the rest. */
    @Override public void open(Desktop.Placed p) {
        Ui.Menu m = new Ui.Menu(this);
        List<String[]> own = new ArrayList<>();
        // no line at the top or the end, and never two of them
        if (p.skin != null) for (String[] k : p.skin.menu()) {
            boolean line = k[0].replace("-", "").isEmpty();
            if (line ? !own.isEmpty() && own.get(own.size() - 1) != null : !k[1].isEmpty()) own.add(line ? null : k);
        }
        if (!own.isEmpty() && own.get(own.size() - 1) == null) own.remove(own.size() - 1);
        // what the mouse's other buttons do in this place, or in the skin's middle with a remote
        boolean hand = !view.byKeys() && desk.at(view.touchX(), view.touchY()) == p;
        int x = !hand ? p.width() / 2 : (int) ((view.touchX() - p.x * desk.width) / p.scale()), y = !hand ? p.height() / 2 : (int) ((view.touchY() - p.y * desk.height) / p.scale());
        List<String[]> buttons = p.skin == null ? new ArrayList<>() : p.skin.otherButtons(x, y);
        String tip = p.skin == null ? "" : p.skin.tip(x, y);
        if (!own.isEmpty() || !buttons.isEmpty() || !tip.isEmpty()) {
            m.box("Skin");
            m.words(tip);
            for (String[] k : own) if (k == null) m.line(); else m.add(0, k[0], () -> { if (p.skin != null) p.skin.run(k[1], null); });
            if (!own.isEmpty() && !buttons.isEmpty()) m.line();
            for (String[] k : buttons) m.add(0, k[0], () -> { if (p.skin != null) p.skin.press(k[1], x, y); });
            m.unbox("App");
        }
        for (String f : desk.variants(p.id())) if (!f.equalsIgnoreCase(p.file)) m.add(R.drawable.i_swap, "Switch to " + noExt(f), () -> desk.add(p.id(), f));
        if (view.byKeys()) {      // what fingers do otherwise
            m.add(R.drawable.i_move, "Move", () -> view.startMove(p));
            if (p.skin != null) {
                m.add(R.drawable.i_tap, "Click", () -> desk.tap((p.x + p.shownWidth() / desk.width / 2) * desk.width, p.y * desk.height + p.shownHeight() / 2));
                if (p.skin.scrolls()) for (int side = 0; side < 2; side++) { int k = side; m.add(R.drawable.i_move, k == 0 ? "Scroll up" : "Scroll down", () -> { desk.tap(p.x * desk.width + p.shownWidth() * (k == 0 ? 0.95f : 0.05f), p.y * desk.height + p.shownHeight() / 2); view.post(() -> open(p)); }); }
            }
        }
        m.add(R.drawable.i_size, "Size: " + Math.round(p.zoom) + "%", () -> size(p));
        m.add(R.drawable.i_edit, "Edit " + p.file, () -> { if (p.skin != null) desk.run(p.skin, app.drizzle.engine.Files.ROOT + p.config + "\\" + p.file, ""); });
        if (p.skin != null) m.add(R.drawable.i_debug, "Debug", () -> desk.about("Skin", p.skin));
        m.add(R.drawable.i_refresh, "Refresh", desk::refreshAll);
        m.add(R.drawable.i_close, "Unload", () -> desk.remove(p));
        m.show(p.config.substring(p.config.lastIndexOf('\\') + 1));
    }

    // ---- background

    /** Its settings take the place of the tiles, so that all of the screen stays in view above them. */
    void background() {
        if (panel != null) return;
        panel = new BackgroundPanel(this, desk, () -> { tools.removeView(panel.view); panel = null; tiles.setVisibility(View.VISIBLE); chrome(true); awake(); arrange(); });
        place();
        view.post(() -> { if (panel != null) panel.focus(); });      // once it has a size
    }

    private void place() {
        if (panel.view.getParent() != null) ((ViewGroup) panel.view.getParent()).removeView(panel.view);
        tiles.setVisibility(View.GONE);
        boolean wide = Ui.wide(this);
        tools.addView(panel.view, new FrameLayout.LayoutParams(wide ? dp(380) : -1, wide ? -1 : -2));
        chrome(true);
        arrange();
    }
    /** Whether the background's settings are in the place of the tiles. */
    boolean setting() { return panel != null; }
    /** What is where may be another now. */
    void arrange() { }

    // ---- files

    @Override protected void onActivityResult(int what, int result, Intent data) {
        if (what == EXPORT && result == RESULT_OK && data != null && data.getData() != null && exported != null) export(data.getData());
        if (what != BackgroundPanel.PICTURES || result != RESULT_OK || data == null) return;
        List<Uri> all = new ArrayList<>();
        if (data.getClipData() != null) for (int i = 0; i < data.getClipData().getItemCount(); i++) all.add(data.getClipData().getItemAt(i).getUri());
        else if (data.getData() != null) all.add(data.getData());
        if (all.isEmpty()) return;
        background();       // Android may have ended the app while the gallery was open
        panel.took(all);
    }

    @Override public void onRequestPermissionsResult(int what, String[] names, int[] results) { if (panel != null) panel.answered(what, names, results); }
}
