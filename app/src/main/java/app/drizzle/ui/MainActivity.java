// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Point;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import app.drizzle.R;
import app.drizzle.engine.Files;

/** Where the app opens: the wallpaper and every widget as they look now, how much is installed, and installing more. */
public final class MainActivity extends Activity {
    private static final int FONTS = 1, ACCESS = 2;

    private Desktop desk;
    private LinearLayout list;
    private Updates updates;
    private final List<DeskPicture> pictures = new ArrayList<>();
    private boolean front;
    /** Skins and suites, counted behind the scenes; -1 before that. */
    private int skins = -1, suites;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        desk = ((app.drizzle.App) getApplication()).desktop();
        updates = new Updates(this, desk, () -> { if (front) show(); });
        build();
    }

    private void build() {
        LinearLayout page = Ui.column(this);
        page.addView(Ui.bar(this, "Drizzle", "", false));
        list = Ui.column(this);
        page.addView(Ui.scroll(this, list), new LinearLayout.LayoutParams(-1, 0, 1));
        Nav.with(this, page);
    }

    @Override public void onConfigurationChanged(Configuration k) { super.onConfigurationChanged(k); rest(); build(); if (front) show(); }
    @Override protected void onResume() { super.onResume(); front = true; show(); count(); updates.daily(); }
    @Override protected void onPause() { front = false; rest(); super.onPause(); }
    private void rest() { for (DeskPicture p : pictures) p.desk.gone(p); pictures.clear(); }

    private void show() {
        View f = getCurrentFocus();
        Object focus = f == null ? null : f.getTag();
        rest();
        list.removeAllViews();
        if (Updates.found != null) Ui.card(this, list, "").addView(Ui.item(this, R.drawable.i_install, "Update to " + Updates.found.version, "You have " + app.drizzle.BuildConfig.VERSION_NAME, updates::go));

        boolean widgets = Widgets.can(this), wallpapers = WallpaperActivity.wallpapers(this);
        head(wallpapers ? widgets ? "On your phone" : "On this device" : "On this TV");
        Point all = DeskView.screen(this);
        desk.size(all.x, all.y);
        List<View> cells = new ArrayList<>();
        String names = names(desk);
        boolean set = !wallpapers || WallpaperActivity.isSet(this);
        cells.add(cell("wallpaper", new DeskPicture(this, desk, picture()), wallpapers ? R.drawable.i_wallpaper : R.drawable.i_screen, wallpapers ? "Live wallpaper" : "Screensaver", names, !set ? "Not set yet" : desk.draft() ? "Not saved yet" : wallpapers ? "On" : "", !set || desk.draft(),
                () -> startActivity(desk.page(WallpaperActivity.class))));
        if (widgets) {
            desk.widgets.start();
            for (Widget w : desk.widgets.all()) {
                w.fit();
                cells.add(cell("widget " + w.id, new DeskPicture(this, w, picture()), R.drawable.i_widgets, "Widget", w.name(), w.draft() ? "Not saved yet" : w.live ? "Live" : "Once a minute", w.draft(), () -> startActivity(w.page(WidgetActivity.class))));
            }
            FrameLayout plus = new FrameLayout(this);
            plus.setBackground(Ui.shape(this, Ui.HIGH, Ui.SMALL));
            plus.addView(Ui.icon(this, R.drawable.i_add, Ui.ACCENT), new FrameLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34), android.view.Gravity.CENTER));
            cells.add(cell("add", plus, R.drawable.i_widgets, "Add a widget", "For any skins", "", false, () -> WidgetsActivity.add(this)));
        }
        grid(cells, Math.max(2, getResources().getConfiguration().screenWidthDp / (Ui.wide(this) ? 230 : 200)));

        head("Skins and fonts");
        int fonts = desk.ownFonts().size();
        app.drizzle.engine.FontFolder folder = desk.fontFolder();
        int more = folder == null ? 0 : folder.files();
        List<View> two = new ArrayList<>();
        two.add(stat("skins", skins < 0 ? " " : Integer.toString(skins), skins == 1 ? "skin" : "skins", skins < 0 ? " " : "in " + suites + (suites == 1 ? " suite" : " suites"), this::load, () -> startActivity(new Intent(this, SkinsActivity.class).putExtra("install", true))));
        two.add(stat("fonts", Integer.toString(fonts + more), fonts + more == 1 ? "font" : "fonts", more > 0 ? more + " in the fonts folder" : "of your own", this::fonts, this::pickFonts));
        grid(two, 2);
        if (focus != null) { View v = list.findViewWithTag(focus); if (v != null) v.requestFocus(); } else if (Ui.tv(this)) list.requestFocus();
        for (DeskPicture p : pictures) p.desk.show(p);
    }

    private int picture() { return Ui.dp(this, 168); }

    private static String names(Desktop d) {
        StringBuilder b = new StringBuilder();
        for (Desktop.Placed p : d.placed) b.append(b.length() == 0 ? "" : ", ").append(p.config.substring(p.config.lastIndexOf('\\') + 1));
        return b.length() == 0 ? "No skins yet" : b.toString();
    }

    private void head(String s) {
        TextView t = Ui.medium(Ui.text(this, s, 13, Ui.FAINT));
        t.setPadding(Ui.dp(this, 8), Ui.dp(this, list.getChildCount() == 0 ? 6 : 22), 0, Ui.dp(this, 2));
        if (android.os.Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        list.addView(t);
    }

    private void grid(List<View> cells, int columns) {
        LinearLayout row = null;
        for (int i = 0; i < cells.size() || i % columns != 0; i++) {
            if (i % columns == 0) { row = new LinearLayout(this); list.addView(row, new LinearLayout.LayoutParams(-1, -2)); }
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
            int m = Ui.dp(this, 5);
            p.setMargins(m, m, m, m);
            row.addView(i < cells.size() ? cells.get(i) : new View(this), p);
        }
    }

    private LinearLayout cell(String tag, View picture, int icon, String kind, String names, String state, boolean news, Runnable open) {
        if (picture instanceof DeskPicture) pictures.add((DeskPicture) picture);
        LinearLayout c = Ui.column(this), r = Ui.row(this);
        c.setBackground(Ui.back(this, Ui.CARD, Ui.ROUND));
        int m = Ui.dp(this, 8);
        c.setPadding(m, m, m, Ui.dp(this, 12));
        c.setFocusable(true);
        c.setTag(tag);
        c.setContentDescription(kind + ": " + names);
        c.setOnClickListener(v -> open.run());
        c.addView(picture, new LinearLayout.LayoutParams(-1, picture()));
        r.setPadding(Ui.dp(this, 4), Ui.dp(this, 10), 0, 0);
        r.addView(Ui.icon(this, icon, Ui.ACCENT), new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18)));
        TextView k = line(Ui.medium(Ui.text(this, kind, 15, Ui.TEXT)));
        k.setPadding(Ui.dp(this, 8), 0, 0, 0);
        r.addView(k, new LinearLayout.LayoutParams(0, -2, 1));
        c.addView(r);
        for (String s : new String[]{names, state}) {
            if (s.isEmpty()) continue;
            TextView t = line(Ui.text(this, s, 13, s.equals(state) && news ? Ui.WARN : Ui.FAINT));
            t.setPadding(Ui.dp(this, 4), Ui.dp(this, 5), 0, 0);
            c.addView(t);
        }
        return c;
    }
    private static TextView line(TextView t) { t.setSingleLine(); t.setEllipsize(TextUtils.TruncateAt.END); return t; }

    private LinearLayout stat(String tag, String number, String what, String more, Runnable open, Runnable install) {
        LinearLayout c = Ui.column(this), top = Ui.column(this), r = Ui.row(this);
        c.setBackground(Ui.shape(this, Ui.CARD, Ui.ROUND));
        int m = Ui.dp(this, 6), in = Ui.dp(this, 10);
        c.setPadding(m, m, m, in);
        // two places for a remote to go to, one below the other
        top.setBackground(Ui.back(this, 0, 14));
        top.setPadding(in, in, in, in);
        top.setFocusable(true);
        top.setTag(tag);
        top.setContentDescription(number + " " + what);
        top.setOnClickListener(v -> open.run());
        r.setGravity(android.view.Gravity.BOTTOM);
        r.setBaselineAligned(true);
        r.addView(Ui.medium(Ui.text(this, number, 28, Ui.TEXT)));
        TextView w = Ui.text(this, what, 15, Ui.TEXT);
        w.setPadding(Ui.dp(this, 7), 0, 0, 0);
        r.addView(w);
        top.addView(r);
        TextView t = line(Ui.text(this, more, 13, Ui.FAINT));
        t.setPadding(0, Ui.dp(this, 4), 0, 0);
        top.addView(t);
        c.addView(top);
        TextView b = Ui.withIcon(Ui.button(this, "Install", install), R.drawable.i_install);
        b.setContentDescription("Install " + tag);
        b.setTag("install " + tag);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.leftMargin = in;
        p.topMargin = Ui.dp(this, 4);
        c.addView(b, p);
        return c;
    }

    // ---- skins

    private void count() {
        new Thread(() -> {
            int n = 0;
            TreeSet<String> s = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            for (Files in : desk.folders()) for (String config : desk.all(in).keySet()) { n++; s.add(Desktop.id(Desktop.suite(config), in.id)); }
            int found = n;
            runOnUiThread(() -> { if (found == skins && suites == s.size()) return; skins = found; suites = s.size(); if (front) show(); });
        }).start();
    }

    /** The list of skins loads them somewhere, so it needs to know where. */
    private void load() {
        List<Desktop> places = new ArrayList<>(List.of(desk));
        List<String> names = new ArrayList<>(List.of((WallpaperActivity.wallpapers(this) ? "Live wallpaper" : "Screensaver") + "\n" + names(desk)));
        if (Widgets.can(this)) for (Widget w : desk.widgets.all()) { places.add(w); names.add("Widget\n" + w.name()); }
        java.util.function.IntConsumer go = i -> startActivity(places.get(i).page(i == 0 ? WallpaperActivity.class : WidgetActivity.class).putExtra("skins", true));
        if (places.size() == 1) go.accept(0); else Ui.choose(this, "Load skins into", names, -1, go);
    }

    // ---- fonts

    private void fonts() {
        Ui.Menu m = new Ui.Menu(this);
        List<File> own = desk.ownFonts();
        m.words(own.isEmpty() ? "Fonts you install count as installed for every skin, as in Windows." : "Installed for every skin. Tap one to remove it.");
        for (File f : own) m.add(0, f.getName().replaceFirst("\\.\\w+$", ""), () -> Ui.sure(this, "Remove " + f.getName() + "?", "Remove", () -> { if (!f.delete()) Ui.say(this, "Can't delete it"); desk.fontsChanged(); show(); }));
        m.line();
        m.add(R.drawable.i_install, "Install fonts", this::pickFonts);
        m.add(R.drawable.i_folder, "Fonts folder", "In Settings: a folder whose fonts count too", () -> startActivity(new Intent(this, SettingsActivity.class)));
        m.show("Fonts");
    }

    private static final String[] ENDINGS = {".ttf", ".otf", ".ttc", ".zip"};

    private void pickFonts() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        if (!Ui.tv(this)) try { startActivityForResult(i, FONTS); return; } catch (RuntimeException e) { /* the other way */ }
        if (!Storage.allowed(this)) { Storage.ask(this, ACCESS); return; }
        Storage.browse(this, null, ENDINGS, f -> install(List.of(Uri.fromFile(f))));
    }

    @Override protected void onActivityResult(int what, int result, Intent data) {
        if (what == ACCESS) { if (Storage.allowed(this)) pickFonts(); return; }
        if (what != FONTS || result != RESULT_OK || data == null) return;
        List<Uri> l = new ArrayList<>();
        if (data.getClipData() != null) for (int i = 0; i < data.getClipData().getItemCount(); i++) l.add(data.getClipData().getItemAt(i).getUri());
        else if (data.getData() != null) l.add(data.getData());
        install(l);
    }
    @Override public void onRequestPermissionsResult(int what, String[] names, int[] results) { if (what == ACCESS && Storage.allowed(this)) pickFonts(); }

    void install(List<Uri> from) {
        android.app.AlertDialog wait = Ui.box(this, "One moment").setCancelable(false).show();
        new Thread(() -> {
            TreeSet<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            String error = null;
            for (Uri u : from) try (java.io.InputStream in = Ui.stream(this, u)) { names.addAll(desk.installFonts(in)); } catch (IOException | RuntimeException e) { error = Ui.why(e); }
            String why = error;
            runOnUiThread(() -> {
                if (!names.isEmpty()) desk.fontsChanged();
                if (isDestroyed()) return;
                wait.dismiss();
                show();
                Ui.say(this, names.isEmpty() ? why == null ? "There are no fonts in it" : why : "Installed " + (names.size() > 3 ? names.size() + " fonts" : String.join(", ", names)) + (why == null ? "" : ". Not all of it: " + why));
            });
        }).start();
    }
}
