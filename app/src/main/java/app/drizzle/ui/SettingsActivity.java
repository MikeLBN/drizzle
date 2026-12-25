// Drizzle, GPL v2.
package app.drizzle.ui;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import app.drizzle.App;
import app.drizzle.BuildConfig;

/** What is set once and then left alone. */
public final class SettingsActivity extends Activity {
    private Desktop desk;
    private Updates updates;
    private LinearLayout list;
    private long asked;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        desk = ((App) getApplication()).desktop();
        updates = new Updates(this, desk, this::show);
        LinearLayout all = Ui.column(this);
        all.setBackgroundColor(Ui.PANEL);
        // not wider than it's easy to read, for tablets and TVs
        int wide = Math.min(getResources().getDisplayMetrics().widthPixels, Ui.dp(this, 640));
        TextView title = Ui.text(this, "Settings", 20, Ui.TEXT);
        title.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 4));
        LinearLayout.LayoutParams t = new LinearLayout.LayoutParams(wide, -2);
        t.gravity = Gravity.CENTER_HORIZONTAL;
        all.addView(title, t);
        list = Ui.column(this);
        list.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), Ui.dp(this, 24));
        FrameLayout middle = new FrameLayout(this);
        middle.addView(list, new FrameLayout.LayoutParams(wide, -2, Gravity.CENTER_HORIZONTAL));
        ScrollView s = new ScrollView(this);
        s.addView(middle);
        all.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        Ui.clear(all);
        setContentView(all);
    }

    @Override protected void onResume() { super.onResume(); show(); }

    private void show() {
        View f = getCurrentFocus();
        Object focus = f == null ? null : f.getTag();
        list.removeAllViews();

        head("Skins");
        row("User name", desk.phone.userName(), () -> Ui.ask(this, "User name", desk.phone.userName(), s -> { desk.prefs.edit().putString("user", s.isEmpty() ? "User" : s).apply(); desk.refreshAll(); show(); }));
        row("Drives", driveNames(), this::drives);
        row("Fonts folder", fontsText(), this::fonts);

        if (desk.widgets.manager != null) {
            head("Widgets");
            for (Widget w : desk.widgets.all()) row(w.name(), w.live ? "Live" : "Once a minute", () -> startActivity(w.page(WidgetActivity.class)));
            if (desk.widgets.manager.isRequestPinAppWidgetSupported()) row("Add a widget", "An area on the home screen for any skins", () -> WidgetActivity.add(this));
        }

        head("Permissions");
        flag("Wi-Fi name", "Android counts it as location", may(Manifest.permission.ACCESS_FINE_LOCATION), this::location);
        flag("Backlight", "Lets the skin change the brightness", Settings.System.canWrite(this), () -> system(Settings.ACTION_MANAGE_WRITE_SETTINGS));
        flag("Music info", "What is playing. Android calls it notification access", desk.phone.music().allowed(), () -> app.drizzle.phone.AndroidMusic.ask(this));
        flag("Open apps from the wallpaper", "Android calls it \"display over other apps\"", Settings.canDrawOverlays(this), () -> system(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));

        head("Screen");
        boolean on = desk.prefs.getBoolean("stayOn", false);
        flag("Keep the screen on", "While Drizzle is open", on, () -> { desk.prefs.edit().putBoolean("stayOn", !on).apply(); show(); });
        Places.Turn turn = desk.turn();
        row("When the screen turns", turn.shown, () -> {
            List<String> names = new ArrayList<>();
            for (Places.Turn t : Places.Turn.values()) names.add(t.shown + "\n" + t.about);
            Ui.choose(this, "When the screen turns", names, turn.ordinal(), i -> { desk.turn(Places.Turn.values()[i]); show(); });
        });
        row("Screensaver", "Show the skins as a screensaver", () -> Saver.set(this, desk));

        head("Log");
        row("Log", desk.log.entries().size() + " entries", () -> desk.about("Log", null));
        flag("Debug mode", "Skins log more, like the files they read", desk.log.debug, () -> { desk.setDebug(!desk.log.debug); show(); });
        flag("Log to a file", "Up to 1 MB, then its older half goes", desk.log.toFile(), () -> { desk.setLogFile(!desk.log.toFile()); show(); });

        head("Updates");
        long last = updates.checked();
        row(Updates.found != null ? "Install Drizzle " + Updates.found.version : "Check for updates", last == 0 ? "Not checked yet" : "Last checked " + DateUtils.getRelativeTimeSpanString(last), updates::go);
        if (updates.hasToken() || updates.needsToken()) row("GitHub token", updates.hasToken() ? "Saved" : "None", updates::token);

        head("About");
        row("Drizzle " + BuildConfig.VERSION_NAME, "Made by Claude, directed by MikeLBN", () -> new AlertDialog.Builder(this).setTitle("Drizzle " + BuildConfig.VERSION_NAME)
                .setMessage("Made by Claude, directed by MikeLBN. Provided as is, without any warranty or liability.\n\nBased on Rainmeter, © Rainmeter Team. GNU GPL v2. Not an official Rainmeter product.").setPositiveButton("Close", null).show());
        if (focus != null) { View v = list.findViewWithTag(focus); if (v != null) v.requestFocus(); }
    }

    // ---- rows

    private void head(String s) {
        TextView t = Ui.text(this, s, 13, Ui.ACCENT);
        t.setPadding(Ui.dp(this, 10), Ui.dp(this, 18), Ui.dp(this, 10), Ui.dp(this, 4));
        t.setAccessibilityHeading(true);
        list.addView(t);
    }

    private LinearLayout row(String name, String about, Runnable r) {
        LinearLayout l = Ui.row(this), t = Ui.column(this);
        l.setPadding(Ui.dp(this, 10), Ui.dp(this, 9), Ui.dp(this, 10), Ui.dp(this, 9));
        l.setMinimumHeight(Ui.dp(this, 52));
        l.setBackground(Ui.back(this, 0, 8));
        l.setFocusable(true);
        l.setTag(name.replaceAll("\\d.*", ""));
        l.setOnClickListener(v -> r.run());
        t.addView(Ui.text(this, name, 16, Ui.TEXT));
        t.addView(Ui.text(this, about, 13, Ui.FAINT));
        l.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        list.addView(l);
        return l;
    }

    private void flag(String name, String about, boolean on, Runnable r) {
        Switch s = new Switch(this);
        s.setChecked(on);
        s.setClickable(false);      // the row is, and a permission is only Android's to change
        s.setFocusable(false);
        row(name, about, r).addView(s);
    }

    // ---- permissions

    private boolean may(String permission) { return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED; }
    private void system(String page) { if (!desk.open(new Intent(page, Uri.parse("package:" + getPackageName())))) details(); }
    private void details() { if (!desk.open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())))) Ui.say(this, "This device has no setting for that"); }

    private void location() {
        if (may(Manifest.permission.ACCESS_FINE_LOCATION)) { details(); return; }
        asked = SystemClock.elapsedRealtime();
        requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
    }

    @Override public void onRequestPermissionsResult(int what, String[] names, int[] results) {
        show();
        if (what == FONTS) { if (Storage.allowed(this)) pickFonts(); return; }
        if (names.length > 0 && !may(Manifest.permission.ACCESS_FINE_LOCATION) && SystemClock.elapsedRealtime() - asked < 400) details();     // refused before, so Android didn't ask
    }

    // ---- the fonts folder

    private static final int FONTS = 2;

    private String fontsText() {
        java.io.File dir = desk.fontsDir();
        if (dir == null) return "None. Its fonts count as installed, as in Windows";
        app.drizzle.engine.FontFolder f = desk.fontFolder();
        String where = Storage.shown(this, dir);
        return f == null || !f.dir.equals(dir) ? where + ", reading" : !f.readable ? where + ", can't be read" : where + ", " + f.files() + (f.files() == 1 ? " font file" : " font files");
    }

    private void fonts() {
        if (desk.fontsDir() == null) { pickFonts(); return; }
        Ui.sheet(this, "Fonts folder", fontsText(), List.of("Choose another folder", "Read again", "Don't use one"),
                List.of(this::pickFonts, () -> desk.checkFonts(this::fontsReady), () -> desk.setFontsDir(null, this::show)));
    }

    private void pickFonts() {
        if (!Storage.allowed(this)) { Storage.ask(this, FONTS); return; }
        java.io.File now = desk.fontsDir(), up = now == null ? null : now.getParentFile();
        Storage.browse(this, up != null && up.canRead() ? up : null, null, dir -> { desk.setFontsDir(dir, this::fontsReady); show(); });
    }

    private void fontsReady() {
        if (isDestroyed()) return;
        show();
        app.drizzle.engine.FontFolder f = desk.fontFolder();
        if (f != null) Ui.say(this, !f.readable ? "This folder can't be read" : f.files() == 0 ? "There are no fonts in this folder" : f.files() + (f.files() == 1 ? " font file" : " font files"));
    }

    @Override protected void onActivityResult(int what, int result, Intent data) { if (what == FONTS && Storage.allowed(this)) pickFonts(); }

    // ---- drives

    private String driveNames() {
        Map<String, String> places = desk.phone.places();
        StringBuilder b = new StringBuilder();
        int none = 0;
        for (char l : new ArrayList<>(desk.phone.asked)) {
            String p = places.get(desk.phone.place(l));
            if (p == null) none++; else b.append(b.length() == 0 ? "" : ", ").append(l).append(": ").append(p);
        }
        if (none > 0) b.append(b.length() == 0 ? "" : ", ").append(none).append(" not assigned");
        return b.length() == 0 ? "No loaded skin shows one" : b.toString();
    }

    private void drives() {
        Map<String, String> places = desk.phone.places();
        List<Character> letters = new ArrayList<>(desk.phone.asked);
        if (letters.isEmpty()) return;
        List<String> names = new ArrayList<>();
        for (char l : letters) names.add(l + ":  " + places.getOrDefault(desk.phone.place(l), "Not assigned"));
        Ui.list(this, "Drives", names, i -> {
            List<String> keys = new ArrayList<>(places.keySet()), what = new ArrayList<>(places.values());
            keys.add("none");
            what.add("Not assigned");
            Ui.choose(this, letters.get(i) + ":", what, keys.indexOf(desk.phone.place(letters.get(i))), k -> { desk.phone.assign(letters.get(i), keys.get(k)); desk.refreshAll(); show(); drives(); });
        });
    }
}
