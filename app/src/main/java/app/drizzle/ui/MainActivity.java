// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;


/** Shows the wallpaper as it will look, with a few buttons to change it. */
public class MainActivity extends Activity implements DeskView.Menu {
    Desktop desk;
    DeskView view;
    private FrameLayout all;
    LinearLayout bar;
    private HorizontalScrollView row;
    private TextView set, update;
    private BackgroundPanel panel;
    private boolean tv, asking;
    private final Runnable rest = this::rest;
    private Updates updates;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        desk = Desktop.of(this);
        updates = new Updates(this, desk.root, this::showUpdate);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        tv = getPackageManager().hasSystemFeature("android.software.leanback");
        all = new FrameLayout(this);
        view = new DeskView(this, desk, this);
        view.setId(View.generateViewId());
        all.addView(view);
        bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER);
        buttons();
        row = new HorizontalScrollView(this);
        row.setFillViewport(true);
        row.setHorizontalScrollBarEnabled(false);
        row.addView(bar);
        all.addView(row, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        bar.setOnApplyWindowInsetsListener((v, i) -> { v.setPadding(0, dp(8), 0, dp(12) + i.getSystemWindowInsetBottom()); insets(i); return i; });
        setContentView(all);
        if (tv) bar.requestFocus();
    }

    void insets(android.view.WindowInsets i) { }

    /** What is at the bottom. */
    void buttons() {
        set = button(wallpapers() ? "Set wallpaper" : "Set screensaver", () -> { if (wallpapers()) setWallpaper(); else Saver.set(this, desk); });
        button("Skins", () -> startActivity(desk.page(SkinsActivity.class)));
        button("Layouts", this::layouts);
        button("Background", this::background);
        button("More", this::more);
        update = button("Update", () -> updates.go());
    }

    int dp(float v) { return Ui.dp(this, v); }

    TextView button(String s, Runnable r) {
        TextView t = Ui.button(this, s, r);
        t.setNextFocusUpId(view.getId());
        bar.addView(t, Ui.gap(this, -2, -2, 0, 2));
        return t;
    }

    /** Many TVs have no live wallpapers, but a screensaver. */
    private boolean wallpapers() { return getPackageManager().hasSystemFeature(PackageManager.FEATURE_LIVE_WALLPAPER) || !tv; }

    @Override protected void onResume() {
        super.onResume();
        desk.show(view);
        view.size();
        view.invalidate();
        if (set != null) set.setVisibility(wallpapers() && isSet() ? View.GONE : View.VISIBLE);
        if (desk.root.prefs.getBoolean("stayOn", false)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        view.post(this::askSize);
        awake();
        if (update == null) return;
        showUpdate();
        updates.daily();
    }

    private void showUpdate() { update.setVisibility(Updates.found == null ? View.GONE : View.VISIBLE); }

    @Override protected void onPause() { desk.gone(view); view.removeCallbacks(rest); super.onPause(); }

    @Override public void below() { bar.requestFocus(); }
    @Override public void moving(boolean on) { if (panel == null) row.animate().alpha(on ? 0 : 1).setDuration(150); }

    // ---- a TV shows only the skins after a while

    private void awake() {
        view.removeCallbacks(rest);
        if (row.getVisibility() != View.VISIBLE && panel == null) { row.setVisibility(View.VISIBLE); if (tv) bar.requestFocus(); }
        if (tv) view.postDelayed(rest, 15000);
    }

    private void rest() { if (panel == null && view.quiet()) { row.setVisibility(View.GONE); view.requestFocus(); view.unmark(); } }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        boolean asleep = row.getVisibility() != View.VISIBLE && panel == null;
        awake();
        return asleep && e.getKeyCode() != KeyEvent.KEYCODE_BACK || super.dispatchKeyEvent(e);
    }

    @Override public void onBackPressed() { if (panel != null) panel.done(); else if (!view.back()) super.onBackPressed(); }

    // ---- sizes

    /** Skins have their own pixels, which are small on a phone. Asked once for each suite. */
    private void askSize() {
        String suite = asking || isFinishing() ? null : desk.newSuite();
        if (suite == null) { askMusic(); return; }
        asking = true;
        int fit = Math.round(desk.fitZoom(suite)), wide = 0;
        for (Desktop.Placed p : desk.placed) if (Desktop.suite(p.id()).equalsIgnoreCase(suite)) wide = Math.max(wide, p.width());
        int[] zoom = {100};
        new AlertDialog.Builder(this).setTitle("Size of " + Desktop.shown(suite))
                .setMessage("It is " + wide + " pixels wide and this " + desk.place() + " " + desk.width + ".")
                .setPositiveButton("Fit this " + desk.place() + ", " + fit + "%", (d, w) -> zoom[0] = fit)
                .setNegativeButton("Its own pixels, 100%", null)
                .setOnDismissListener(d -> {
                    asking = false;
                    if (zoom[0] == 100) desk.setSuiteZoom(suite, 100); else desk.adapt(suite, zoom[0]);
                    askSize();
                }).show();
    }

    /** Once, when a skin shows what is playing. */
    private void askMusic() {
        String skin = desk.wantsMusic;
        if (asking || isFinishing() || skin == null || desk.root.prefs.getBoolean("musicAsked", false) || desk.phone.music().allowed()) return;
        asking = true;
        new AlertDialog.Builder(this).setTitle("Music info").setMessage(skin + " shows what is playing. Android gives that only to apps with notification access. Drizzle doesn't read your notifications.")
                .setPositiveButton("Allow", (d, w) -> app.drizzle.phone.AndroidMusic.ask(this)).setNegativeButton("Not now", null)
                .setOnDismissListener(d -> { asking = false; desk.root.prefs.edit().putBoolean("musicAsked", true).apply(); }).show();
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

    private boolean isSet() { WallpaperInfo i = WallpaperManager.getInstance(this).getWallpaperInfo(); return i != null && i.getPackageName().equals(getPackageName()); }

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
        List<String> n = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        n.add("Save as a new layout"); r.add(() -> Ui.ask(this, "Name", "", s -> saveLayout(s, false)));
        n.add("New empty layout"); r.add(() -> Ui.ask(this, "Name", "", this::emptyLayout));
        for (String l : desk.layouts.names()) { n.add(l); r.add(() -> layout(l)); }
        if (desk.layouts.hasBackup()) { n.add("Back to before the last layout"); r.add(() -> loadLayout(desk.layouts.backup)); }
        Ui.sheet(this, "Layouts", "", n, r);
    }

    private void layout(String l) {
        Ui.sheet(this, l, "", List.of("Load", "Save over it", "Rename", "Delete"), List.of(() -> loadLayout(l), () -> saveLayout(l, true),
                () -> Ui.ask(this, "Name", l, s -> { String wrong = Layouts.wrong(s); if (wrong != null) { say(wrong); return; } try { desk.layouts.rename(l, s); } catch (IOException e) { say(Ui.why(e)); } }),
                () -> Ui.sure(this, "Delete the layout " + l + "?", "Delete", () -> desk.layouts.delete(l))));
    }

    private void saveLayout(String name, boolean over) {
        String wrong = Layouts.wrong(name);
        if (wrong != null) { say(wrong); return; }
        for (String l : desk.layouts.names()) if (!over && l.equalsIgnoreCase(name)) { Ui.sure(this, "Replace the layout " + l + "?", "Replace", () -> saveLayout(l, true)); return; }
        new AlertDialog.Builder(this).setTitle(name).setItems(new String[]{"Skins and background", "Skins only"}, (d, i) -> {
            try { desk.layouts.save(name, i == 0); say("Saved"); } catch (IOException e) { say(Ui.why(e)); }
        }).show();
    }

    /** Nothing on the screen but the background, under a name. What was there can be brought back. */
    private void emptyLayout(String name) {
        String wrong = Layouts.wrong(name);
        if (wrong != null) { say(wrong); return; }
        for (String l : desk.layouts.names()) if (l.equalsIgnoreCase(name)) { say("There is a layout with this name already"); return; }
        try { desk.layouts.empty(name); } catch (IOException e) { say(Ui.why(e)); }
    }

    private void loadLayout(String l) { try { desk.layouts.load(l); askSize(); } catch (IOException e) { say(Ui.why(e)); } }

    // ---- one skin

    /** Hold a skin: its own menu first, then the rest. */
    @Override public void open(Desktop.Placed p) {
        List<String> names = new ArrayList<>();
        List<Runnable> what = new ArrayList<>();
        List<String> skins = new ArrayList<>();
        List<Runnable> skinDoes = new ArrayList<>();
        if (p.skin != null) for (String[] m : p.skin.menu()) {
            boolean line = m[0].replace("-", "").isEmpty();
            // no line at the top, and never two of them
            if (line ? skins.isEmpty() || skins.get(skins.size() - 1).equals("-") : m[1].isEmpty()) continue;
            skins.add(line ? "-" : m[0]);
            skinDoes.add(() -> { if (p.skin != null) p.skin.run(m[1], null); });
        }
        if (!skins.isEmpty() && skins.get(skins.size() - 1).equals("-")) { skins.remove(skins.size() - 1); skinDoes.remove(skinDoes.size() - 1); }
        String[] parts = p.config.split("\\\\");
        for (String f : desk.variants(p.id())) if (!f.equalsIgnoreCase(p.file)) { names.add("Switch to " + noExt(f)); what.add(() -> desk.add(p.id(), f)); }
        if (view.byKeys()) {      // what fingers do otherwise
            names.add("Move"); what.add(() -> view.startMove(p));
            if (p.skin != null) {
                names.add("Click"); what.add(() -> desk.tap((p.x + p.shownWidth() / desk.width / 2) * desk.width, p.y * desk.height + p.shownHeight() / 2));
                if (p.skin.scrolls()) for (int side = 0; side < 2; side++) { int k = side; names.add(k == 0 ? "Scroll up" : "Scroll down"); what.add(() -> { desk.tap(p.x * desk.width + p.shownWidth() * (k == 0 ? 0.95f : 0.05f), p.y * desk.height + p.shownHeight() / 2); view.post(() -> open(p)); }); }
            }
        }
        names.add("Size: " + Math.round(p.zoom) + "%");
        what.add(() -> size(p));
        names.add("Edit " + p.file);
        what.add(() -> { if (p.skin != null) desk.run(p.skin, app.drizzle.engine.Files.ROOT + p.config + "\\" + p.file, ""); });
        if (p.skin != null) { names.add("Debug"); what.add(() -> desk.about("Skin", p.skin)); }
        names.add("Refresh");
        what.add(desk::refreshAll);
        names.add("Unload");
        what.add(() -> desk.remove(p));
        Ui.menu(this, parts[parts.length - 1], skins, skinDoes, names, what);
    }

    // ---- background

    private int panelWidth() { return dp(Math.min(560, getResources().getConfiguration().screenWidthDp - 12)); }

    @Override public void onConfigurationChanged(android.content.res.Configuration k) {
        super.onConfigurationChanged(k);
        if (panel != null) { panel.view.getLayoutParams().width = panelWidth(); panel.view.requestLayout(); }
    }

    void background() {
        if (panel != null) return;
        row.setVisibility(View.GONE);
        panel = new BackgroundPanel(this, desk, () -> { all.removeView(panel.view); panel = null; row.setVisibility(View.VISIBLE); awake(); });
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(panelWidth(), -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        p.bottomMargin = bar.getPaddingBottom();
        all.addView(panel.view, p);
        view.post(() -> { if (panel != null) panel.focus(); });      // once it has a size
    }

    // ---- more

    private void more() {
        List<String> n = List.of("Settings", "Log", "Start over");
        List<Runnable> r = List.of(() -> startActivity(new Intent(this, SettingsActivity.class)),
                () -> desk.about("Log", null),
                () -> Ui.sure(this, "Unload all skins and load the default ones? Default files that are missing come back.", "Start over", () -> { try { desk.layouts.save(Layouts.BACKUP, true); desk.startOver(); } catch (IOException e) { say(Ui.why(e)); return; } askSize(); }));
        Ui.list(this, "More", n, i -> r.get(i).run());
    }

    // ---- files

    @Override protected void onActivityResult(int what, int result, Intent data) {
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
