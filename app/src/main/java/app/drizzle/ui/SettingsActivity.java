// Drizzle, GPL v2.
package app.drizzle.ui;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.format.DateUtils;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import app.drizzle.App;
import app.drizzle.BuildConfig;
import app.drizzle.R;

/** What is set once and then left alone. */
public final class SettingsActivity extends Activity {
    private Desktop desk;
    private Updates updates;
    private LinearLayout list, card, permissions;
    private ScrollView scroll;
    private long asked;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        desk = ((App) getApplication()).desktop();
        updates = new Updates(this, desk, this::show);
        build();
        if (b == null) toPermissions(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); toPermissions(i); }

    /** A skin that may not do something yet brings the user right to where it is allowed. */
    private void toPermissions(Intent i) {
        String now = i.getStringExtra("allow");
        if (now != null && !desk.phone.allows(now)) allow(now);
        if (i.getBooleanExtra("permissions", false)) scroll.postDelayed(() -> {
            int y = 0;
            for (View v = permissions; v != null && v != list; v = (View) v.getParent()) y += v.getTop();
            scroll.scrollTo(0, Math.max(0, y - Ui.dp(this, 48)));
        }, 100);
    }

    private void build() {
        LinearLayout page = Ui.column(this);
        page.addView(Ui.bar(this, "Settings", "", false));
        list = Ui.column(this);
        scroll = Ui.scroll(this, list);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        Nav.with(this, page);
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); build(); show(); }

    @Override protected void onResume() {
        super.onResume();
        show();
        if (desk.prefs.getInt("music", 0) != 1) return;       // back from Android's page
        desk.prefs.edit().putInt("music", 3).apply();
        if (!desk.phone.music().allowed() && android.os.Build.VERSION.SDK_INT >= 33) Music.blocked(this, () -> { });
    }

    private void show() {
        View f = getCurrentFocus();
        Object focus = f == null ? null : f.getTag();
        list.removeAllViews();

        boolean wallpapers = WallpaperActivity.wallpapers(this);
        head(wallpapers ? "Live wallpaper" : "Screensaver");
        if (wallpapers) flag("Open apps from it", "Android calls it \"display over other apps\"", Settings.canDrawOverlays(this), () -> system(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
        Places.Turn turn = desk.turn();
        row("When the screen turns", turn.shown, () -> {
            List<String> names = new ArrayList<>();
            for (Places.Turn t : Places.Turn.values()) names.add(t.shown + "\n" + t.about);
            Ui.choose(this, "When the screen turns", names, turn.ordinal(), i -> { desk.turn(Places.Turn.values()[i]); show(); });
        });
        row(wallpapers ? "As a screensaver too" : "Set as the screensaver", "Android's page for screensavers", () -> Saver.set(this, desk));
        row("Start over", "Only the default skins on it", () -> Ui.sure(this, "Unload all skins on the " + (wallpapers ? "wallpaper" : "screensaver") + " and load the default ones? Default files that are missing come back. Widgets stay as they are.", "Start over", () -> {
            try { desk.layouts.save(Layouts.BACKUP, true); desk.startOver(); Ui.say(this, "Done"); } catch (java.io.IOException e) { Ui.say(this, Ui.why(e)); }
        }));

        if (Widgets.can(this)) {
            head("Widgets");
            desk.widgets.start();
            java.util.Collection<Widget> all = desk.widgets.all();
            int live = 0;
            for (Widget w : all) if (w.live) live++;
            int slow = all.size() - live;
            row("All widgets", all.isEmpty() ? "None on the home screen" : slow == 0 ? "Live, once a second" : live == 0 ? "Once a minute" : live + " live, " + slow + " once a minute", () -> {
                if (all.isEmpty()) Ui.say(this, "There are no widgets on the home screen"); else Ui.choose(this, "Update all widgets", Widget.PACES, -1, i -> { for (Widget w : all) w.live(i == 0); show(); });
            });
            row("New widgets", desk.widgets.newLive() ? "Start live" : "Start with once a minute", () -> Ui.choose(this, "New widgets", Widget.PACES, desk.widgets.newLive() ? 0 : 1, i -> { desk.prefs.edit().putBoolean("newLive", i == 0).apply(); show(); }));
        }

        head("All skins");
        row("User name", desk.phone.userName(), () -> Ui.ask(this, "User name", desk.phone.userName(), s -> { desk.prefs.edit().putString("user", s.isEmpty() ? "User" : s).apply(); desk.refreshAll(); show(); }));
        row("Drives", driveNames(), this::drives);
        row("Fonts folder", fontsText(), this::fonts);
        row("Edit on a PC", PcServer.on == null ? "In the browser of a PC in the same network" : "On, at " + PcServer.on.address, () -> startActivity(new Intent(this, PcActivity.class)));

        head("What skins may use");
        permissions = card;
        flag("Wi-Fi name", "Android counts it as location", may(Manifest.permission.ACCESS_FINE_LOCATION), this::location);
        flag("Backlight", "Lets the skin change the brightness", Settings.System.canWrite(this), () -> system(Settings.ACTION_MANAGE_WRITE_SETTINGS));
        flag("Music info", "Android calls it notification access", desk.phone.music().allowed(), () -> Music.go(this));
        flag("Sound levels", "Android calls it recording audio. Not the microphone", desk.phone.allows("sound"), () -> allow("sound"));
        flag("Notifications", "Skins that send some with !Android Notify", desk.phone.allows("notify"), () -> allow("notify"));
        if (desk.phone.has("steps")) flag("Steps", "Android calls it physical activity", desk.phone.allows("steps"), () -> allow("steps"));
        if (desk.phone.has("nearby")) flag("Bluetooth devices", "Android calls it nearby devices", desk.phone.allows("nearby"), () -> allow("nearby"));
        flag("Files", "For skins that show pictures or files of the phone", Storage.allowed(this), () -> { if (Storage.allowed(this)) details(); else Storage.ask(this, FILES); });

        head("App");
        boolean on = desk.prefs.getBoolean("stayOn", false);
        flag("Keep the screen on", "While Drizzle is open", on, () -> { desk.prefs.edit().putBoolean("stayOn", !on).apply(); show(); });
        row("Log", desk.log.entries().size() + " entries", () -> desk.about("Log", null));
        flag("Debug mode", "Skins log more, like the files they read", desk.log.debug, () -> { desk.setDebug(!desk.log.debug); show(); });
        flag("Log to a file", "Up to 1 MB, then its older half goes", desk.log.toFile(), () -> { desk.setLogFile(!desk.log.toFile()); show(); });

        long last = updates.checked();
        row(Updates.found != null ? "Install Drizzle " + Updates.found.version : "Check for updates", last == 0 ? "Not checked yet" : (Updates.found != null ? "You have " + BuildConfig.VERSION_NAME : "Up to date") + ", checked " + DateUtils.getRelativeTimeSpanString(last), updates::go);
        if (updates.hasToken() || updates.needsToken()) row("GitHub token", updates.hasToken() ? "Saved" : "None", updates::token);

        row("Drizzle " + BuildConfig.VERSION_NAME, "Made by Claude, directed by MikeLBN", () -> Ui.box(this, "Drizzle " + BuildConfig.VERSION_NAME)
                .setView(Ui.pad(this, Ui.words(this, "Made by Claude, directed by MikeLBN. Provided as is, without any warranty or liability.\n\nBased on Rainmeter, © Rainmeter Team. GNU GPL v2. Not an official Rainmeter product."))).setPositiveButton("Close", null).show());
        row("GitHub", "github.com/" + app.drizzle.phone.Updater.REPO, () -> desk.open(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/" + app.drizzle.phone.Updater.REPO))));
        if (focus != null) { View v = list.findViewWithTag(focus); if (v != null) v.requestFocus(); } else if (Ui.tv(this)) list.requestFocus();
    }

    // ---- rows

    private void head(String s) { card = Ui.card(this, list, s); }

    private LinearLayout row(String name, String about, Runnable r) {
        LinearLayout l = Ui.item(this, 0, name, about, r);
        l.setTag(name.replaceAll("\\d.*", ""));
        card.addView(l);
        return l;
    }

    private void flag(String name, String about, boolean on, Runnable r) {
        Switch s = new Switch(this);
        s.setChecked(on);
        s.setClickable(false);      // the row is, and a permission is only Android's to change
        s.setFocusable(false);
        Ui.tint(s);
        row(name, about, r).addView(s);
    }

    // ---- permissions

    private boolean may(String permission) { return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED; }
    private void system(String page) { if (!desk.open(new Intent(page, Uri.parse("package:" + getPackageName())))) details(); }
    private void details() { if (!desk.open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())))) Ui.say(this, "This device has no setting for that"); }

    private String wanted = Manifest.permission.ACCESS_FINE_LOCATION;
    private void allow(String what) {
        if (desk.phone.allows(what)) { details(); return; }
        asked = SystemClock.elapsedRealtime();
        requestPermissions(new String[]{wanted = Desktop.permission(what)}, 1);
    }

    private void location() {
        if (may(Manifest.permission.ACCESS_FINE_LOCATION)) { details(); return; }
        asked = SystemClock.elapsedRealtime();
        wanted = Manifest.permission.ACCESS_FINE_LOCATION;
        requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
    }

    @Override public void onRequestPermissionsResult(int what, String[] names, int[] results) {
        show();
        if (what == FONTS) { if (Storage.allowed(this)) pickFonts(); return; }
        if (names.length > 0 && !may(wanted) && SystemClock.elapsedRealtime() - asked < 400) details();     // refused before, so Android didn't ask
    }

    // ---- the fonts folder

    private static final int FONTS = 2, FILES = 3;

    private String fontsText() {
        java.io.File dir = desk.fontsDir();
        if (dir == null) return "None. Its fonts count as installed, as in Windows";
        app.drizzle.engine.FontFolder f = desk.fontFolder();
        String where = Storage.shown(this, dir);
        return f == null || !f.dir.equals(dir) ? where + ", reading" : !f.readable ? where + ", can't be read" : where + ", " + f.files() + (f.files() == 1 ? " font file" : " font files");
    }

    private void fonts() {
        if (desk.fontsDir() == null) { pickFonts(); return; }
        new Ui.Menu(this).words(fontsText()).add(R.drawable.i_folder, "Choose another folder", this::pickFonts).add(R.drawable.i_refresh, "Read again", () -> desk.checkFonts(this::fontsReady))
                .add(R.drawable.i_close, "Don't use one", () -> desk.setFontsDir(null, this::show)).show("Fonts folder");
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
