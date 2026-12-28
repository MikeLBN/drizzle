// Drizzle, GPL v2.
package app.drizzle.ui;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

import app.drizzle.engine.Files;
import app.drizzle.engine.FontFolder;
import app.drizzle.engine.Fonts;
import app.drizzle.engine.Host;
import app.drizzle.engine.Ini;
import app.drizzle.engine.Log;
import app.drizzle.engine.Phone;
import app.drizzle.engine.Skin;
import app.drizzle.phone.AndroidPhone;

/**
 * The skins on the screen: where they are, when they update, and what a tap does. The wallpaper and the app show the same one.
 * Each widget is a small one of its own, with its own skins, places and background, and shares everything else with it.
 */
public class Desktop implements Host {
    /** A place that shows the skins. Updates run only while there is one. */
    public interface Screen { void redraw(); }

    /** A skin and its place, as parts of the screen's width and height. */
    public static final class Placed {
        public final String config;
        public String file;
        /** Which skins folder it is from: "" for the built-in one, else its path. Null when nothing says so: the first one that has it. */
        String folder;
        /** Where it was found. */
        Files in;
        /** For a layout from Rainmeter whose skin isn't here yet: which of the skin's files it is. */
        int variant;
        /** Its file isn't there now, like on a card that was taken out. It doesn't show, and comes back in its place with the file. */
        public boolean waiting;
        public float x, y;
        /** Percent of the skin's own pixels, as Rainmeter's Zoom. */
        public float zoom = 100;
        /** The size of the screen in its own pixels, as it was told when it started. */
        String area = "";
        public Skin skin;
        public String error;
        long due;
        /** When it last updated. */
        long updated;
        Placed(String config, String file, String folder, float x, float y) { this.config = config; this.file = file; this.folder = folder; this.x = x; this.y = y; }
        /** Tells skins with the same name in two folders apart. */
        public String id() { return Desktop.id(config, folder); }
        public int width() { return skin == null ? 300 : skin.width; }
        public int height() { return skin == null ? 24 : skin.height; }
        public float scale() { return zoom / 100; }
        public float shownWidth() { return width() * scale(); }
        public float shownHeight() { return height() * scale(); }
    }

    public static final float GAP = 14;

    /** The one of the wallpaper, which has all that a widget shares with it. */
    public final Desktop root;
    public final Context c;
    /** A widget has its own for its skins, places, sizes and background. */
    public final SharedPreferences prefs;
    public final AndroidPhone phone;
    /** The skins folders: the one in the app first, then those the user added. */
    private final List<Files> folders;
    private Fonts fonts;
    public final Background background;
    public final Layouts layouts;
    public final List<Placed> placed = new ArrayList<>();
    public final Log log;
    /** Runs after each round of updates; only while the log shows a skin's values. */
    Runnable ticked;
    private final Set<Screen> screens = new LinkedHashSet<>();
    final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick, drawNow = this::drawNow;
    private boolean drawPlanned;
    public int width = 1080, height = 2400;

    /** The skins as widgets, which are apart from those on the screen. */
    public final Widgets widgets;

    public Desktop(Context c) { this(c, true); }

    /** load: whether the skins on the screen are loaded right away. Widgets alone don't need them. */
    public Desktop(Context c, boolean load) {
        root = this;
        this.c = c;
        folders = new java.util.concurrent.CopyOnWriteArrayList<>();
        prefs = c.getSharedPreferences("drizzle", Context.MODE_PRIVATE);
        phone = new AndroidPhone(c, prefs);
        log = new Log(new File(c.getFilesDir(), "Drizzle.log"));
        log.debug = prefs.getBoolean("debug", false);
        log.toFile(prefs.getBoolean("logFile", false));
        empty(AndroidPhone.cache(c));
        readFolders();
        background = new Background(prefs, c.getFilesDir());
        listen();
        layouts = new Layouts(this, new File(c.getFilesDir(), "Layouts"), Layouts.BACKUP);
        android.util.DisplayMetrics m = c.getResources().getDisplayMetrics();
        width = m.widthPixels;
        height = m.heightPixels;
        about();
        loadFonts();
        if (fontsDir() != null) {       // as it was last time, so that nothing jumps; changes are looked for behind it
            folder = FontFolder.known(fontsDir(), fontIndex());
            fonts.folder(folder);
            if (folder != null) tellFonts();
            checkFonts(null);
        }
        unpackDefaults();
        widgets = new Widgets(this);
        if (load) ready();
    }

    /** A widget's. */
    Desktop(Desktop root, SharedPreferences own, String backup) {
        this.root = root;
        c = root.c;
        prefs = own;
        phone = root.phone;
        log = root.log;
        folders = root.folders;
        fonts = root.fonts;
        background = new Background(own, c.getFilesDir(), true);
        listen();
        layouts = new Layouts(this, root.layouts.dir, backup);
        widgets = root.widgets;
        ready = true;
        places.held = 0;
    }

    private void listen() {
        background.changed = () -> { planDraw(); wake(); };
        background.scan = f -> android.media.MediaScannerConnection.scanFile(c, new String[]{f.getPath()}, null, null);
        background.note = s -> log.notice("Background", s);
    }

    /** The page of the app for the skins here: the wallpaper's or this widget's. */
    Intent page(Class<?> what) { return new Intent(c, what); }
    /** The skins a page is for. */
    static Desktop of(android.app.Activity a) {
        Desktop d = ((app.drizzle.App) a.getApplication()).desktop();
        int id = a.getIntent() == null ? 0 : a.getIntent().getIntExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
        Widget w = id == 0 ? null : d.widgets.get(id);
        return w == null ? d : w;
    }
    boolean isWidget() { return root != this; }
    /** What sizes are for, in the app's words. */
    String place() { return isWidget() ? "widget" : "screen"; }
    /** The wallpaper's and all widgets'. */
    List<Desktop> everywhere() { List<Desktop> l = new ArrayList<>(root.widgets.all()); l.add(0, root); return l; }

    /** Tells skins that the screen went on. For the wallpaper's desktop, which speaks for all. */
    private void watchScreen() {
        android.content.IntentFilter f = new android.content.IntentFilter(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        c.registerReceiver(new android.content.BroadcastReceiver() {
            @Override public void onReceive(Context x, Intent i) {
                boolean on = Intent.ACTION_SCREEN_ON.equals(i.getAction());
                phone.screen[on ? 1 : 0] = System.currentTimeMillis();
                if (on) for (Desktop d : everywhere()) for (Skin s : d.skins()) s.woke();
            }
        }, f);
    }

    private boolean ready;
    /** Loads the skins on the screen, if they aren't yet. */
    public void ready() {
        if (ready) return;
        ready = true;
        watchScreen();
        unfinished();
        if (prefs.contains("layout")) { old = !prefs.contains("arranged"); fromOneSize(); load(); } else firstLayout();
    }
    /** Whether the skins show somewhere now. */
    boolean seen() { return !screens.isEmpty(); }

    /** 1.0.6 had one size for all skins. They keep it. */
    private void fromOneSize() {
        if (prefs.getString("layout", "").contains("\"zoom\"") || !prefs.getString("layout", "").contains("config")) return;
        float zoom = Math.round(100f * Math.min(width, height) / Math.max(200, Math.min(3000, prefs.getInt("across", 536))));
        try {
            JSONArray a = new JSONArray(prefs.getString("layout", "[]"));
            for (int i = 0; i < a.length(); i++) if (!a.getJSONObject(i).has("zoom")) a.getJSONObject(i).put("zoom", zoom);
            prefs.edit().putString("layout", a.toString()).apply();
        } catch (JSONException e) { /* load() starts over */ }
        prefs.edit().remove("across").apply();
        try {
            JSONArray a = new JSONArray(prefs.getString("layout", "[]"));
            for (int i = 0; i < a.length(); i++) setSuiteZoom(a.getJSONObject(i).getString("config"), zoom);
        } catch (JSONException e) { /* asked again */ }
    }

    // ---- the skins that come with the app

    /** Each suite is unpacked once, so what the user changes or deletes stays that way. One that came with an update waits in the list. */
    private void unpackDefaults() {
        // up to 1.0.36 there was one, and nothing said that it had been unpacked
        Set<String> had = new java.util.HashSet<>(prefs.getStringSet("suites", ownSkins().isDirectory() ? Set.of("HistogramW11") : Set.of())), has = new java.util.HashSet<>(had);
        ownSkins().mkdirs();
        for (String[] s : gone()) if (has.remove(s[0])) try { retire(s); } catch (IOException e) { log.error("", "Can't look through " + s[0] + ": " + e.getMessage()); }
        for (String n : defaults()) try {
            if (!has.contains(suiteOf(n)) && !new File(ownSkins(), suiteOf(n)).exists()) unpack(n, ownSkins());
            has.add(suiteOf(n));
            if (!n.endsWith(".zip")) addNew(n, has);
        } catch (IOException e) { log.error("", "Can't unpack " + n + ": " + e.getMessage()); }
        if (!has.equals(had)) prefs.edit().putStringSet("suites", has).apply();
    }

    /** Suites that came with an older version, each with the CRC-32 of all files it had. */
    private List<String[]> gone() {
        List<String[]> l = new ArrayList<>();
        try (InputStream in = c.getAssets().open("Defaults/Gone.txt")) {
            for (String s : new String(Ini.bytes(in), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) if (!s.isBlank()) l.add(s.trim().split(" "));
        } catch (IOException e) { log.error("", "Can't read which suites are gone: " + e.getMessage()); }
        return l;
    }

    /** Deletes one of those, once, but only if it's as it came and nothing names it: no wallpaper, widget, saved layout or other skin. */
    private void retire(String[] suite) throws IOException {
        File dir = new File(ownSkins(), suite[0]);
        if (!dir.isDirectory()) return;
        String name = suite[0].toLowerCase(java.util.Locale.ROOT);
        Set<String> kept = new LinkedHashSet<>(Set.of("drizzle"));
        String[] all = new File(c.getDataDir(), "shared_prefs").list();
        if (all != null) for (String s : all) if (s.endsWith(".xml")) kept.add(s.substring(0, s.length() - 4));
        for (String k : kept) for (java.util.Map.Entry<String, ?> e : c.getSharedPreferences(k, Context.MODE_PRIVATE).getAll().entrySet())
            if (e.getValue() instanceof String && !List.of("zooms", "arranged").contains(e.getKey()) && ((String) e.getValue()).toLowerCase(java.util.Locale.ROOT).contains(name)) return;
        if (names(layouts.dir, name, null) || names(ownSkins(), name, dir) || !cameSo(dir, Set.of(suite))) return;
        empty(dir);
        JSONObject o = zooms();
        o.remove(name);
        prefs.edit().putString("zooms", o.toString()).apply();
        log.notice("", suite[0] + " doesn't come with Drizzle anymore. Nothing used it, so it's gone");
    }
    /** Whether a file in a folder has this name in it. */
    private static boolean names(File f, String name, File but) throws IOException {
        if (f.equals(but)) return false;
        File[] in = f.listFiles();
        if (in != null) { for (File x : in) if (names(x, name, but)) return true; return false; }
        if (!f.isFile() || !f.getName().toLowerCase(java.util.Locale.ROOT).matches(".*\\.(ini|inc|json|txt)")) return false;
        // Rainmeter's own files have two bytes for each letter
        return new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.ISO_8859_1).replace("\0", "").toLowerCase(java.util.Locale.ROOT).contains(name);
    }
    private static boolean cameSo(File f, Set<String> sums) throws IOException {
        File[] in = f.listFiles();
        if (in != null) { for (File x : in) if (!cameSo(x, sums)) return false; return true; }
        java.util.zip.CRC32 k = new java.util.zip.CRC32();
        k.update(java.nio.file.Files.readAllBytes(f.toPath()));
        return sums.contains(String.format(java.util.Locale.ROOT, "%08x", k.getValue()));
    }

    /** A skin that an update brought to a suite which is there already comes in too, once. */
    private void addNew(String suite, Set<String> has) throws IOException {
        boolean told = false;
        for (String s : has) told |= s.startsWith(suite + "\\");
        // what it had before Drizzle kept that
        if (!told) for (String s : new String[]{"Clock", "Weather", "Music", "System", "Network", "Note"}) if (had(suite)) has.add(suite + "\\" + s);
        String[] all = c.getAssets().list("Defaults/" + suite);
        Set<String> folders = new LinkedHashSet<>();
        if (all != null) for (String s : all) if (!s.startsWith("@")) folders.add(s.replaceFirst("/.*", ""));
        for (String s : folders) {
            File to = new File(ownSkins(), suite + "/" + s);
            if (!has.contains(suite + "\\" + s) && had(suite) && !to.exists()) unpackAsset("Defaults/" + suite + "/" + s, to);
            has.add(suite + "\\" + s);
        }
    }
    private boolean had(String suite) { return new File(ownSkins(), suite).isDirectory(); }

    /** A suite is a .zip file or a folder. */
    private List<String> defaults() {
        List<String> l = new ArrayList<>();
        try {
            String[] all = c.getAssets().list("Defaults");
            // the tests' Android lists the files below too
            if (all != null) for (String n : all) { n = n.replaceFirst("/.*", ""); if (!n.endsWith(".txt") && !l.contains(n)) l.add(n); }
        } catch (IOException e) { log.error("", "Can't list the default skins: " + e.getMessage()); }
        return l;
    }
    private static String suiteOf(String name) { return name.endsWith(".zip") ? name.substring(0, name.length() - 4) : name; }

    private void unpack(String name, File to) throws IOException {
        if (name.endsWith(".zip")) try (InputStream in = c.getAssets().open("Defaults/" + name); app.drizzle.engine.Package p = open(in)) { p.install(to, layouts.dir); }
        else unpackAsset("Defaults/" + name, new File(to, name));
    }
    private void unpackAsset(String from, File to) throws IOException {
        // a folder can't be opened
        try (InputStream i = c.getAssets().open(from)) { to.getParentFile().mkdirs(); Ini.save(to, Ini.bytes(i)); return; } catch (java.io.FileNotFoundException e) { /* so it is one */ }
        String[] in = c.getAssets().list(from);
        if (in == null || in.length == 0) throw new IOException("Can't read " + from);
        for (String n : in) unpackAsset(from + "/" + n, new File(to, n));
    }

    /** Which of them are on the screen at first, from top to bottom: config and file. Some are only for a phone. */
    private List<String[]> firstSkins() {
        List<String[]> l = new ArrayList<>();
        try (InputStream in = c.getAssets().open("Defaults/Layout.txt")) {
            for (String s : new String(Ini.bytes(in), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) if (s.indexOf('|') > 0 && !(s.trim().endsWith("|phone") && Ui.tv(c))) l.add(s.trim().split("\\|"));
        } catch (IOException e) { log.error("", "Can't read the first layout: " + e.getMessage()); }
        return l;
    }

    /** The first layout again. Default skins that aren't in the built-in folder anymore come back; nothing there is replaced. */
    public void startOver() throws IOException {
        File fresh = new File(c.getCacheDir(), "Defaults");
        empty(fresh);
        fresh.mkdirs();
        try { for (String n : defaults()) unpack(n, fresh); copy(fresh, ownSkins()); } finally { empty(fresh); }
        looks.clear();
        firstLayout();
    }

    private static void empty(File f) {
        File[] all = java.nio.file.Files.isSymbolicLink(f.toPath()) ? null : f.listFiles();
        if (all != null) for (File x : all) empty(x);
        f.delete();
    }

    /** Unloads what is in a folder of a skins folder and deletes it. */
    public void delete(String id) throws IOException {
        String config = config(id);
        Files files = files(folder(id));
        File f = files == null ? null : files.find(Files.ROOT + config);
        if (config.isEmpty() || f == null || f.equals(files.dir) || !f.exists()) return;
        for (Desktop d : everywhere()) for (Placed p : d.below(id)) d.remove(p);
        empty(f);
        looks.clear();
        if (config.indexOf('\\') < 0) { JSONObject o = root.zooms(); o.remove(id.toLowerCase(java.util.Locale.ROOT)); root.prefs.edit().putString("zooms", o.toString()).apply(); }
        if (f.exists()) throw new IOException("Some files in " + f.getName() + " can't be deleted");
        log.notice("", "Deleted " + config);
    }

    // ---- the log

    /** The first lines of the log: what a report about a problem needs. */
    private void about() {
        for (String s : facts()) log.notice("", s);
        String crash = Crash.last(c);
        if (crash != null) log.error("", crash);
        if (log.debug) debugFacts();
    }

    List<String> facts() {
        if (isWidget()) return root.facts();
        android.util.DisplayMetrics m = c.getResources().getDisplayMetrics();
        return List.of("Drizzle " + app.drizzle.BuildConfig.VERSION_NAME, "OS: Android " + android.os.Build.VERSION.RELEASE + " (" + android.os.Build.VERSION.SDK_INT + "), " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL,
                "Screen: " + m.widthPixels + "x" + m.heightPixels + ", " + m.densityDpi + " dpi", "SkinPath: " + folders.stream().map(f -> f.dir.getPath()).collect(java.util.stream.Collectors.joining(", ")), "Fonts folder: " + (fontsDir() == null ? "none" : fontsDir().getPath()));
    }

    private void debugFacts() {
        phone.sample();
        log.debug("", "Processor load: " + (Double.isNaN(phone.cpu()) ? "not known yet" : phone.cpuEstimated() ? "estimated from the clock speed" : "from the cores' idle time"));
        log.debug("", "Drive speeds: " + (phone.tellsDiskRates() ? "given" : "hidden by Android"));
        log.debug("", "Allowed: Wi-Fi name " + yes(c.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED)
                + ", backlight " + yes(Settings.System.canWrite(c)) + ", open apps from the wallpaper " + yes(Settings.canDrawOverlays(c)));
    }

    private static String yes(boolean b) { return b ? "yes" : "no"; }

    void setDebug(boolean on) {
        if (isWidget()) { root.setDebug(on); return; }
        prefs.edit().putBoolean("debug", on).apply();
        log.debug = on;
        if (on) { debugFacts(); refreshAll(); }      // skins say most while they load
    }

    void setLogFile(boolean on) {
        if (isWidget()) { root.setLogFile(on); return; }
        prefs.edit().putBoolean("logFile", on).apply();
        log.toFile(on);
        if (on) for (String s : facts()) log.notice("", s);
    }

    /** Pictures that a background or a layout still needs. */
    Set<String> pictures() {
        Set<String> l = layouts.pictures();
        for (Desktop d : everywhere()) {
            l.addAll(d.background.pictures);
            // also those of what is saved while something else shows
            for (String k : new String[]{"saved", "draft"}) try {
                JSONArray a = new JSONObject(new JSONObject(d.prefs.getString(k, "{}")).optString("back", "{}")).optJSONArray("pictures");
                for (int i = 0; a != null && i < a.length(); i++) l.add(a.getString(i));
            } catch (JSONException e) { /* there are none */ }
        }
        return l;
    }

    void clearLog() { log.clear(); Crash.forget(c); }

    // ---- the skins folders

    /** A skin's name together with its folder. In the built-in folder that is just the name. No name can hold a |. */
    static String id(String config, String folder) { return folder == null || folder.isEmpty() ? config : config + "|" + folder; }
    static String config(String id) { int i = id.indexOf('|'); return i < 0 ? id : id.substring(0, i); }
    static String folder(String id) { int i = id.indexOf('|'); return i < 0 ? "" : id.substring(i + 1); }
    /** The name for people, with the folder only where it isn't the built-in one. */
    /** Each place a skin is in. Widgets have no names, so one of several is told by what else is in it. here: the one whose page asks, or null. */
    List<String> places(String id, String file, Desktop here) {
        List<String> l = new ArrayList<>();
        java.util.function.Predicate<Desktop> in = d -> { Placed p = d.find(id); return p != null && p.file.equalsIgnoreCase(file); };
        if (in.test(root)) l.add(WallpaperActivity.wallpapers(c) ? "On the wallpaper" : "On the screen");
        List<Widget> all = Widgets.can(c) ? new ArrayList<>(root.widgets.all()) : new ArrayList<>();
        int alone = 0;
        for (Widget w : all) {
            if (!in.test(w)) continue;
            if (w == here) { l.add("In this widget"); continue; }
            if (all.size() == 1) { l.add("In a widget"); continue; }
            List<String> with = new ArrayList<>();
            for (Placed p : w.placed) if (!p.id().equalsIgnoreCase(id)) with.add(p.config.substring(p.config.lastIndexOf('\\') + 1));
            if (with.isEmpty()) alone++;
            else l.add("In a widget with " + (with.size() < 4 ? String.join(", ", with) : String.join(", ", with.subList(0, 2)) + " and " + (with.size() - 2) + " more"));
        }
        if (alone > 0) l.add(alone == 1 ? "Alone in a widget" : "Alone in " + alone + " widgets");
        return l;
    }

    static String shown(String id) { return folder(id).isEmpty() ? id : config(id) + " (" + new File(folder(id)).getName() + ")"; }

    public File ownSkins() { return new File(c.getFilesDir(), "Skins"); }
    /** The built-in skins folder. */
    public File skinsDir() { return folders.get(0).dir; }
    public List<Files> folders() { return new ArrayList<>(folders); }
    /** Null when the folder was removed. */
    Files files(String folder) { for (Files f : folders) if (f.id.equals(folder)) return f; return null; }

    private void readFolders() {
        folders.clear();
        folders.add(new Files(ownSkins(), AndroidPhone.cache(c)));
        // up to 1.0.32 one folder took the place of the built-in one
        String one = prefs.getString("skins", null);
        if (one != null) {
            if (!prefs.contains("folders") && !new File(one).equals(ownSkins())) prefs.edit().putString("folders", new JSONArray().put(one).toString()).apply();
            prefs.edit().remove("skins").apply();
        }
        try {
            JSONArray a = new JSONArray(prefs.getString("folders", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                folders.add(o != null ? Files.suite(new File(o.getString("suite")), AndroidPhone.cache(c)) : new Files(new File(a.getString(i)), AndroidPhone.cache(c), a.getString(i)));
            }
        } catch (JSONException e) { /* only the built-in one */ }
    }

    private void keepFolders() {      // the wallpaper's settings hold them
        JSONArray a = new JSONArray();
        try { for (Files f : folders) if (!f.id.isEmpty()) a.put(f.only == null ? f.id : new JSONObject().put("suite", f.id)); } catch (JSONException e) { return; }
        root.prefs.edit().putString("folders", a.toString()).apply();
        root.looks.clear();
    }

    /** One more folder with skins, anywhere the app may read. False when it is there already. */
    public boolean addFolder(File dir) {
        if (dir.equals(ownSkins()) || files(dir.getPath()) != null) return false;
        folders.add(Files.isSuite(dir) ? Files.suite(dir, AndroidPhone.cache(c)) : new Files(dir, AndroidPhone.cache(c), dir.getPath()));
        keepFolders();
        for (Desktop d : everywhere()) d.look();
        return true;
    }

    /** Its skins leave the screen, its files stay. The built-in folder can't go. */
    public void removeFolder(String folder) {
        if (folder.isEmpty() || files(folder) == null) return;
        for (Desktop d : everywhere()) for (Placed p : new ArrayList<>(d.placed)) if (folder.equals(p.folder)) d.remove(p);
        folders.removeIf(f -> f.id.equals(folder));
        keepFolders();
    }

    /** Where a package goes: to the suite it updates, or into the built-in folder. */
    Files home(java.util.Collection<String> suites) {
        for (Files f : folders) for (String s : suites) { File d = f.find(Files.ROOT + s); if (d != null && d.isDirectory()) return f; }
        return folders.get(0);
    }

    /** The skins on the screen that are in a folder or below it. */
    public List<Placed> below(String id) {
        List<Placed> l = new ArrayList<>();
        String config = config(id).toLowerCase(java.util.Locale.ROOT) + "\\";
        for (Placed p : placed) if ((p.config + "\\").toLowerCase(java.util.Locale.ROOT).startsWith(config) && folder(id).equals(p.folder == null ? "" : p.folder)) l.add(p);
        return l;
    }

    /** The real file of a skin, or null when it isn't there now. */
    private File there(Placed p) {
        if (p.folder != null) return there(p, files(p.folder));
        // the folders the user added come first: up to 1.0.32 theirs was the only one
        boolean all = true;
        for (int i = 1; i <= folders.size(); i++) {
            Files in = folders.get(i % folders.size());
            all &= in.there();
            File f = there(p, in);
            if (f == null) continue;
            if (all) p.folder = in.id;       // else the folder that isn't there now may have it
            return f;
        }
        return null;
    }

    /** Settles from which folder it is, when nothing says so. */
    void find(Placed p) { there(p); }

    private static File there(Placed p, Files in) {
        if (in == null) return null;
        if (p.file.isEmpty()) {
            List<String> l = variants(in, p.config);
            if (l.isEmpty()) return null;
            p.file = l.get(Math.max(0, Math.min(p.variant, l.size()) - 1));
        }
        File f = in.find(Files.ROOT + p.config + "\\" + p.file);
        if (f == null || !f.isFile()) return null;
        p.in = in;
        return f;
    }

    private long looked;
    /** Takes skins off the screen whose folder is gone, and puts them back when it is there again. */
    void look() {
        looked = SystemClock.uptimeMillis();
        boolean other = false;
        for (Placed p : new ArrayList<>(placed)) {
            if (p.waiting ? there(p) == null : p.skin == null || p.in.there() && (p.folder != null || !reachable())) continue;
            restart(p);
            other = true;
        }
        if (other) { store(); planDraw(); }
    }
    private boolean reachable() { for (Files f : folders) if (!f.there()) return false; return true; }
    private boolean looks() { if (folders.size() > 1) return true; for (Placed p : placed) if (p.waiting) return true; return false; }

    /** One line in the log for all skins that went at the same time. */
    private final List<String> lost = new ArrayList<>();
    private void lost(Placed p) {
        if (lost.isEmpty()) main.post(() -> { log.notice("", "Not there now, back " + (isWidget() ? "in the widget" : "on the screen") + " with their files: " + String.join(", ", lost)); lost.clear(); });
        lost.add(p.config);
    }

    /** Copies a skins folder, without replacing anything. */
    public static void copy(File from, File to) throws IOException {
        if (from.isDirectory()) {
            if (!to.isDirectory() && !to.mkdirs()) throw new IOException("Can't create " + to.getName());
            File[] all = from.listFiles();
            if (all != null) for (File f : all) copy(f, new File(to, f.getName()));
        } else if (!to.exists()) Ini.save(to, Ini.bytes(from));
    }

    // ---- sizes

    /** The suite of a skin, with its folder when it isn't in the built-in one. */
    static String suite(String id) { String config = config(id); int i = config.indexOf('\\'); return id(i < 0 ? config : config.substring(0, i), folder(id)); }

    private JSONObject zooms() { try { return new JSONObject(prefs.getString("zooms", "{}")); } catch (JSONException e) { return new JSONObject(); } }

    /** The size chosen for a suite, or 0 when nothing was chosen yet. */
    public float suiteZoom(String id) {
        String s = suite(id).toLowerCase(java.util.Locale.ROOT);
        JSONObject o = zooms();
        float own = (float) o.optDouble(s, o.optDouble(config(s), 0));
        return own == 0 && isWidget() ? root.suiteZoom(id) : own;       // as big as on the wallpaper
    }

    public void setSuiteZoom(String id, float zoom) {
        JSONObject o = zooms();
        try { o.put(suite(id).toLowerCase(java.util.Locale.ROOT), limit(zoom)); } catch (JSONException e) { return; }
        prefs.edit().putString("zooms", o.toString()).apply();
    }

    /** Rainmeter's limits. */
    static float limit(float zoom) { return Math.max(10, Math.min(500, zoom)); }

    /** A suite on the screen whose size nobody chose yet, or null. */
    public String newSuite() { for (Placed p : placed) if (p.skin != null && suiteZoom(p.id()) == 0) return suite(p.id()); return null; }

    /** The size at which a suite is as big as other things on this screen, or as big as fits when that would be too much. */
    public float fitZoom(String suite) {      // see Widget
        float wide = 1;
        for (Placed p : placed) if (p.skin != null && suite(p.id()).equalsIgnoreCase(suite)) wide = Math.max(wide, p.skin.width);
        float density = c.getResources().getDisplayMetrics().densityDpi / 160f;
        float zoom = (float) Math.floor(100 * Math.min(density, width * 0.9f / wide));
        while (zoom > 50 && !fits(suite, zoom / 100)) zoom -= 1;
        return limit(zoom);
    }

    float top() { return Flow.top(width, height); }

    /** Whether a suite's skins have room in columns, the way room() places them. */
    boolean fits(String suite, float scale) {
        float left = 0.05f * width, x = left, y = top(), wide = 0;
        for (Placed p : placed) {
            if (p.skin == null || !suite(p.id()).equalsIgnoreCase(suite)) continue;
            float w = p.skin.width * scale, h = p.skin.height * scale;
            if (y > top() && y + h > height * 0.97f) { x += wide + left / 2; y = top(); wide = 0; }
            wide = Math.max(wide, w);
            if (x + w > width - left / 2) return false;
            y += h + GAP * scale;
        }
        return true;
    }

    /** Sets the size of a suite's skins and puts them below each other again. */
    public void adapt(String suite, float zoom) {
        setSuiteZoom(suite, zoom);
        List<Placed> these = new ArrayList<>();
        for (Placed p : new ArrayList<>(placed)) if (suite(p.id()).equalsIgnoreCase(suite)) { these.add(p); placed.remove(p); }
        boolean alone = shown().isEmpty();
        for (Placed p : these) { p.zoom = limit(zoom); restart(p); room(p); placed.add(p); }
        if (alone) center();
        save();
        planDraw();
        wake();
    }

    /** Moves a single column of skins to the middle. */
    private void center() {
        float left = 1, right = 0;
        for (Placed p : shown()) { if (left < 1 && Math.abs(p.x - left) > 0.001f) return; left = p.x; right = Math.max(right, p.x + p.shownWidth() / width); }
        float by = (1 - right - left) / 2;
        if (by > 0) for (Placed p : shown()) p.x += by;
    }

    public void setZoom(Placed p, float zoom) {
        p.zoom = limit(zoom);
        planDraw();
    }

    // ---- changes wait for Save

    /**
     * While a page of the app changes the skins here, what the home screen shows is what was saved last. "saved" keeps that meanwhile, and
     * "draft" keeps changes that nobody saved yet, for the next time the page opens. Without either, everything is saved.
     */
    private boolean editing;
    private int pages;
    /** What was there when it was saved last, in short. */
    private String mark = "";

    boolean editing() { return editing; }
    /** Whether something waits for Save, also from last time. */
    boolean edited() { return editing ? !shape().equals(mark) : draft(); }
    boolean draft() { return prefs.contains("draft"); }

    /** Which skins there are, where and how big, and what is behind them. A slideshow goes on by itself. */
    private String shape() {
        StringBuilder b = new StringBuilder();
        for (Placed p : placed) b.append(p.id()).append('/').append(p.file).append(' ').append(Math.round(p.x * width)).append(' ').append(Math.round(p.y * height)).append(' ').append(Math.round(p.zoom * 10)).append('\n');
        try { return b.append(still(background.json().toString())).append(own()).toString(); } catch (JSONException e) { return b.toString(); }
    }

    /** What else a widget has. */
    Object own() { return ""; }
    void own(JSONObject from) { }

    JSONObject state() {
        try { return new JSONObject().put("layout", prefs.getString("layout", "[]")).put("arranged", prefs.getString("arranged", "{}")).put("back", background.json().toString()); }
        catch (JSONException e) { return new JSONObject(); }
    }

    private void state(String s) {
        JSONObject o;
        try { o = new JSONObject(s); } catch (JSONException e) { return; }
        for (Placed p : placed) if (p.skin != null) p.skin.close();
        placed.clear();
        prefs.edit().putString("layout", o.optString("layout", "[]")).putString("arranged", o.optString("arranged", "{}")).apply();
        background.read(o.optString("back", "{}"));
        background.save();
        own(o);
        load();
        if (sized) { arrange(); store(); }
        planDraw();
        wake();
    }

    /** A page for the skins here opens. */
    void enter() { pages++; edit(); }
    /** It is gone. When no other one took its place, the home screen has what was saved. */
    void leave() { if (pages > 0 && --pages == 0) park(); }

    /** For a page on top of those whose skins change now: they stay as they are. Gives back what ends that. */
    Runnable join() {
        List<Desktop> l = everywhere();
        l.removeIf(d -> !d.editing);
        for (Desktop d : l) d.pages++;
        return () -> { for (Desktop d : l) d.leave(); };
    }

    void edit() {
        if (editing) return;
        editing = true;
        String draft = prefs.getString("draft", null);
        prefs.edit().putString("saved", state().toString()).remove("draft").apply();
        if (draft == null) mark = shape(); else { state(draft); mark = "draft"; }
    }

    /** Save: what is there now is what the home screen shows. */
    void keep() {
        if (!editing) return;
        prefs.edit().putString("saved", state().toString()).apply();
        mark = shape();
        planDraw();
    }

    /** Back to what was saved. */
    void discard() {
        String saved = prefs.getString("saved", null);
        if (editing && saved != null) { state(saved); mark = shape(); }
        prefs.edit().remove("draft").apply();
    }

    void park() {
        if (!editing) return;
        String saved = prefs.getString("saved", null);
        if (saved != null && edited()) { prefs.edit().putString("draft", state().toString()).apply(); state(saved); }
        editing = false;
        prefs.edit().remove("saved").apply();
        planDraw();
    }

    /** The home screen shows a moment before Android says that the page is gone. */
    void calm() { if (editing && front == null) park(); }

    /** The page for the skins here that is in front. What a widget's skins open goes on top of it, so that Back comes back to it. */
    android.app.Activity front;

    /** The app ended while a page was open. */
    void unfinished() {
        String saved = prefs.getString("saved", null);
        if (saved == null) return;
        SharedPreferences.Editor e = prefs.edit().remove("saved");
        try {
            JSONObject s = new JSONObject(saved);
            if (!s.optString("layout").equals(prefs.getString("layout", "[]")) || !still(s.optString("back")).equals(still(background.json().toString()))) {
                e.putString("draft", state().toString()).putString("layout", s.optString("layout", "[]")).putString("arranged", s.optString("arranged", "{}"));
                background.read(s.optString("back", "{}"));
                background.save();
                own(s);
            }
        } catch (JSONException x) { /* then it stays as it is */ }
        e.apply();
    }
    /** A background without what a slideshow changes by itself. */
    private static String still(String back) throws JSONException { JSONObject o = new JSONObject(back); o.remove("slide"); if (o.optInt("seconds") > 0) { o.remove("at"); o.remove("scene"); } return o.toString(); }

    // ---- layout

    /** The default skins from top to bottom. */
    public void firstLayout() {
        for (Placed p : new ArrayList<>(placed)) remove(p);
        places.read("{}");
        if (isWidget()) { save(); return; }
        for (String[] s : firstSkins()) if (folders.get(0).find(Files.ROOT + s[0] + "\\" + s[1]).isFile()) add(s[0], s[1]);
        save();
    }

    /** Finds a place for one that was just added. */
    void enter(Placed p) { room(p); }

    /** The one from the gallery, until the page looked whether it has room. */
    Placed added;

    /** Below the lowest skin, or at the top of a new column when there is no room. */
    void room(Placed p) {
        float left = 0.05f * width, top = top(), x = left, y = top, right = left;
        for (Placed o : shown()) {
            float ox = o.x * width, oy = o.y * height;
            if (ox > x + 1 && ox >= right) { x = ox; y = top; }
            if (Math.abs(ox - x) <= o.shownWidth() / 2) y = Math.max(y, oy + o.shownHeight() + GAP * o.scale());
            right = Math.max(right, ox + o.shownWidth());
        }
        if (y > top && y + p.shownHeight() > height * 0.97f) {
            y = top;
            x = right + left / 2 + p.shownWidth() <= width ? right + left / 2 : left;
        }
        p.x = x / width;
        p.y = y / height;
    }

    public Placed add(String id, String file) {
        if (file.isEmpty()) { List<String> l = variants(id); if (l.isEmpty()) return null; file = l.get(0); }
        Placed old = find(id);
        Placed p = new Placed(config(id), file, folder(id), 0, 0);
        p.zoom = suiteZoom(id) == 0 ? 100 : suiteZoom(id);
        if (old != null) { p.x = old.x; p.y = old.y; p.zoom = old.zoom; remove(old); }
        start(p);
        if (old == null) enter(p);
        place(p);
        placed.add(p);
        record(false);
        store();
        planDraw();
        wake();
        return p;
    }

    public void remove(Placed p) {
        log.notice(p.config + "\\" + p.file, "Deactivating skin");
        if (p.skin != null) p.skin.close();
        placed.remove(p);
        record(false);
        store();
        planDraw();
    }

    public Placed find(String id) { for (Placed p : placed) if (p.id().equalsIgnoreCase(id)) return p; return null; }

    /** The skins that show, without those whose files aren't there now. */
    public List<Placed> shown() { List<Placed> l = new ArrayList<>(); for (Placed p : placed) if (!p.waiting) l.add(p); return l; }

    private Placed of(Skin s) { for (Placed p : placed) if (p.skin == s) return p; return null; }

    /** Which skin is being started: it may ask for the screen's size before it is known by itself. */
    private Placed starting;

    String area(Placed p) { return Math.round(width / p.scale()) + " " + Math.round(height / p.scale()); }

    void start(Placed p) {
        p.error = null;
        boolean was = p.waiting;
        p.waiting = there(p) == null;
        if (p.waiting) {
            if (!was) lost(p);
            p.skin = null;
            p.due = Long.MAX_VALUE / 2;
            return;
        }
        p.area = area(p);
        starting = p;
        try { p.skin = new Skin(this, p.in, p.config, p.file); }
        catch (IOException | RuntimeException e) { p.skin = null; p.error = e.getMessage() == null ? e.toString() : e.getMessage(); log.error(p.config + "\\" + p.file, p.error + (e instanceof RuntimeException ? "\n" + Crash.trace(e, 8) : "")); }
        starting = null;
        p.updated = millis();
        p.due = SystemClock.uptimeMillis() + (p.skin == null ? Long.MAX_VALUE / 2 : Math.max(16, p.skin.updateEvery));
        place(p);
    }

    // ---- where they are on screens of different shapes

    final Places places = new Places();
    /** Whether the screen's real size is known yet. */
    boolean sized;
    /** Whether the skins were placed by a version that didn't know shapes yet. */
    private boolean old;

    Places.Turn turn() { try { return Places.Turn.valueOf(root.prefs.getString("turn", "EACH")); } catch (IllegalArgumentException e) { return Places.Turn.EACH; } }

    /** Every way keeps the places that were set in it, so trying another one loses nothing. */
    void turn(Places.Turn t) {
        prefs.edit().putString("turn", t.name()).apply();
        for (Desktop d : everywhere()) { if (d.sized) { d.arrange(); d.store(); } d.planDraw(); }
    }

    public void size(int w, int h) {
        if (w <= 0 || h <= 0 || sized && w == width && h == height) return;
        boolean first = !sized;
        // before 1.0.21 each skin had one place, on a phone most likely set upright
        android.content.res.Configuration k = c.getResources().getConfiguration();
        boolean phoneSize = k.smallestScreenWidthDp < 600 && (k.uiMode & android.content.res.Configuration.UI_MODE_TYPE_MASK) != android.content.res.Configuration.UI_MODE_TYPE_TELEVISION;
        if (first && old && w > h && phoneSize) { width = Math.min(w, h); height = Math.max(w, h); sized = true; record(true); }
        boolean was = editing && edited();
        width = w;
        height = h;
        sized = true;
        arrange();
        for (Placed p : placed) place(p);
        if (editing && !was) mark = shape();        // only the screen changed
        if (!first) for (Placed p : new ArrayList<>(placed)) if (p.skin != null) p.skin.screenChanged();
    }

    /** Where a skin is in an arrangement. Up to 1.0.32 those didn't say from which folder. */
    private float[] in(Places.Arrangement a, Placed p) { float[] s = a.get(p.id()); return s == null && find(p.config) == null ? a.get(p.config) : s; }

    private Places.Arrangement now() {
        Places.Arrangement a = new Places.Arrangement(width, height);
        a.held = places.held;
        for (Placed p : placed) a.put(p.id(), p.x * width, p.y * height, p.zoom);
        return a;
    }

    /** Keeps the places as they are now. Those Drizzle worked out itself for a new shape are kept only once the user changes something there. */
    void record(boolean byUser) {
        if (!sized) return;
        if (turn() != Places.Turn.EACH) places.one = now();
        else if (byUser || places.each.isEmpty() || places.near(width, height) != null) places.put(now());
        prefs.edit().putString("arranged", places.json(true)).apply();
    }

    /** Puts the skins where they belong on a screen of this size. */
    void arrange() {
        Places.Turn t = turn();
        Places.Arrangement a = t == Places.Turn.EACH ? places.near(width, height) : places.one;
        if (a == null) {
            if (t != Places.Turn.EACH || places.each.isEmpty()) { record(true); return; }
            flow(places.each.get(0));
            return;
        }
        List<Placed> lost = new ArrayList<>();
        for (Placed p : placed) {
            float[] s = in(a, p);
            if (s == null) { lost.add(p); continue; }
            p.zoom = s[2];
            // a widget that only got another size keeps its skins where they are
            boolean spread = t == Places.Turn.SCALE && (places.held < 0 || places.held != a.held);
            p.x = s[0] / (spread ? a.w : width);
            p.y = s[1] / (spread ? a.h : height);
        }
        // loaded while the screen had another shape
        List<Placed> all = new ArrayList<>(placed);
        placed.removeAll(lost);
        for (Placed p : lost) { room(p); placed.add(p); }
        placed.clear();
        placed.addAll(all);
    }

    /** A first arrangement for a new shape, from the one the user changed last. */
    private void flow(Places.Arrangement from) {
        List<Flow.Box> boxes = new ArrayList<>();
        float low = 0, left = from.w * 0.05f;
        for (float[] s : from.skins.values()) left = Math.min(left, Math.max(0, s[0]));
        float gap = GAP;
        for (Placed p : placed) {
            float[] s = in(from, p);
            if (s == null) continue;
            p.zoom = s[2];
            gap = Math.max(gap, GAP * p.scale());
            Flow.Box b = new Flow.Box(s[0], s[1], p.shownWidth(), p.shownHeight());
            // a skin that was pushed over the edge comes back whole
            b.x = Math.max(0, Math.min(b.x, from.w - b.w));
            b.y = Math.max(0, Math.min(b.y, from.h - b.h));
            low = Math.max(low, b.y + b.h);
        }
        List<Placed> all = shown();
        for (Placed p : all) {
            float[] s = in(from, p);
            Flow.Box b = new Flow.Box(s == null ? left : Math.max(0, Math.min(s[0], from.w - p.shownWidth())), s == null ? low + gap : Math.max(0, Math.min(s[1], from.h - p.shownHeight())), p.shownWidth(), p.shownHeight());
            if (s == null) low = b.y + b.h;
            boxes.add(b);
        }
        float smaller = Flow.to(boxes, from.w, from.h, width, height, gap);
        for (int i = 0; i < all.size(); i++) {
            Placed p = all.get(i);
            p.x = boxes.get(i).x / width;
            p.y = boxes.get(i).y / height;
            p.zoom = limit(p.zoom * smaller);
        }
    }

    String places() { return !isWidget() && turn() == Places.Turn.EACH ? places.json(false) : ""; }

    /** After a layout is loaded: its places on a screen of the size it was saved on, and those for other shapes when it has them. */
    void loaded(int w, int h, String others, boolean fit) {
        Places.Arrangement a = new Places.Arrangement(w, h);
        a.held = places.held;
        for (Placed p : placed) a.put(p.id(), p.x * w, p.y * h, p.zoom);
        if (isWidget()) {
            places.read("{}");
            if (w == width && h == height) { places.each.add(a); places.one = a; arrange(); }
            else if (fit) flow(a);
            else for (Placed p : placed) { p.x = p.x * w / width; p.y = p.y * h / height; }
            save();
            return;
        }
        places.read(others.isEmpty() ? "{}" : others);
        if (places.each.isEmpty()) places.each.add(a);
        places.one = a;
        if (sized) arrange();
        prefs.edit().putString("arranged", places.json(true)).apply();
        store();
    }

    private void place(Placed p) { if (p.skin != null) { p.skin.x = Math.round(p.x * width / p.scale()); p.skin.y = Math.round(p.y * height / p.scale()); } }

    /** After the user moved or sized something. */
    public void save() { record(true); store(); }

    void store() {
        JSONArray a = new JSONArray();
        try { for (Placed p : placed) a.put(new JSONObject().put("config", p.config).put("file", p.file).put("folder", p.folder).put("variant", p.variant).put("x", p.x).put("y", p.y).put("zoom", p.zoom)); } catch (JSONException e) { return; }
        prefs.edit().putString("layout", a.toString()).apply();
        for (Placed p : placed) place(p);
    }

    void load() {
        places.read(prefs.getString("arranged", "{}"));
        try {
            JSONArray a = new JSONArray(prefs.getString("layout", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Placed p = new Placed(o.getString("config"), o.getString("file"), o.has("folder") ? o.getString("folder") : null, (float) o.getDouble("x"), (float) o.getDouble("y"));
                p.zoom = limit((float) o.optDouble("zoom", 100));
                p.variant = o.optInt("variant");
                start(p);
                placed.add(p);
            }
            store();
        } catch (JSONException e) { firstLayout(); }
    }

    @Override public void refreshAll() {
        if (isWidget()) { root.refreshAll(); return; }
        fonts.forget();
        looks.clear();
        if (PcServer.on != null) PcServer.on.drop();
        for (Desktop d : everywhere()) d.reload();
    }
    private void reload() { for (Placed p : placed) restart(p); planDraw(); wake(); }

    void restart(Placed p) { if (p.skin != null) p.skin.close(); start(p); }

    // ---- skins on the phone

    /** Every skin with its .ini files, by id, from all skins folders. */
    public TreeMap<String, List<String>> all() {
        TreeMap<String, List<String>> m = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Files f : folders) all(f).forEach((config, ini) -> m.put(id(config, f.id), ini));
        return m;
    }

    /** The skins in one folder by their names. */
    TreeMap<String, List<String>> all(Files in) {
        TreeMap<String, List<String>> m = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        scan(in.only == null ? in.dir : new File(in.dir, in.only), in.only == null ? "" : in.only, m, 0, new int[]{MOST_DIRS});
        return m;
    }

    /** Someone may add the top of a big card. */
    private static final int MOST_DIRS = 10_000;

    private static void scan(File dir, String config, TreeMap<String, List<String>> m, int depth, int[] left) {
        File[] l = depth > 8 || left[0]-- <= 0 ? null : dir.listFiles();
        if (l == null) return;
        java.util.Arrays.sort(l);
        List<String> ini = new ArrayList<>();
        for (File f : l) {
            if (f.isDirectory()) { if (!hidden(f.getName(), config.isEmpty())) scan(f, config.isEmpty() ? f.getName() : config + "\\" + f.getName(), m, depth + 1, left); }
            else if (f.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".ini") && !config.isEmpty()) ini.add(f.getName());
        }
        if (!ini.isEmpty()) m.put(config, ini);
    }

    private static boolean hidden(String folder, boolean top) { return folder.startsWith("@") || folder.startsWith(".") || top && folder.equalsIgnoreCase("Backup"); }

    public List<String> variants(String id) { Files f = files(folder(id)); return f == null ? new ArrayList<>() : variants(f, config(id)); }

    private static List<String> variants(Files in, String config) {
        List<String> ini = new ArrayList<>();
        File dir = config.isEmpty() ? null : in.find(Files.ROOT + config);
        File[] l = dir == null ? null : dir.listFiles();
        if (l == null) return ini;
        java.util.Arrays.sort(l);
        for (File f : l) if (f.isFile() && f.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".ini")) ini.add(f.getName());
        return ini;
    }

    /** A copy of a package to read and install from; see Package. */
    public app.drizzle.engine.Package open(InputStream in) throws IOException {
        File f = new File(c.getCacheDir(), "package.rmskin");
        try (java.io.OutputStream out = new java.io.FileOutputStream(f)) {
            byte[] b = new byte[65536];
            long size = 0;
            for (int n; (n = in.read(b)) > 0; out.write(b, 0, n)) if ((size += n) > 300_000_000) throw new IOException("The file is too big");
        }
        return new app.drizzle.engine.Package(f);
    }

    public File layoutsDir() { return layouts.dir; }

    /** The phone's fonts and Selawik, which stands in for Segoe UI. Fonts added in 1.0.6 are still there under their own names. */
    private void loadFonts() {
        File own = new File(c.getFilesDir(), "Selawik");
        if (!own.isDirectory() && own.mkdirs()) for (String n : new String[]{"selawk.ttf", "selawkb.ttf", "selawkl.ttf", "selawksb.ttf", "selawksl.ttf"})
            try (InputStream in = c.getAssets().open("fonts/" + n)) { Ini.save(new File(own, n), Ini.bytes(in)); } catch (IOException e) { log.error("", "Can't unpack the fonts: " + e.getMessage()); }
        fonts = new Fonts(List.of(new File(c.getFilesDir(), "Fonts"), new File("/system/fonts"), new File("/product/fonts"), new File("/system_ext/fonts")), own);
    }

    // ---- the fonts the user installed for all skins

    File ownFontsDir() { return new File(c.getFilesDir(), "Fonts"); }
    List<File> ownFonts() {
        File[] l = ownFontsDir().listFiles(f -> f.isFile() && f.getName().matches("(?i).*\\.(ttf|otf|ttc)"));
        if (l == null) return new ArrayList<>();
        java.util.Arrays.sort(l);
        return new ArrayList<>(java.util.Arrays.asList(l));
    }

    /** Keeps a font, or every font of a .zip, and gives their names. */
    List<String> installFonts(InputStream in) throws IOException {
        java.io.BufferedInputStream b = new java.io.BufferedInputStream(in, 1 << 16);
        b.mark(4);
        boolean zip = b.read() == 'P' && b.read() == 'K';
        b.reset();
        File dir = ownFontsDir();
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Can't create " + dir.getName());
        List<String> names = new ArrayList<>();
        if (!zip) { names.add(installFont(dir, b)); return names; }
        try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(b)) {
            for (java.util.zip.ZipEntry e; (e = z.getNextEntry()) != null && names.size() < 500; ) {
                String n = e.getName().substring(e.getName().lastIndexOf('/') + 1);
                if (!e.isDirectory() && !n.startsWith(".") && n.matches("(?i).*\\.(ttf|otf|ttc)")) names.add(installFont(dir, z));
            }
        }
        if (names.isEmpty()) throw new IOException("There are no fonts in this file");
        return names;
    }
    private static String installFont(File dir, InputStream in) throws IOException {
        File tmp = File.createTempFile("new", ".font", dir);
        try {
            try (java.io.OutputStream o = new java.io.FileOutputStream(tmp)) {
                byte[] k = new byte[1 << 16];
                long all = 0;
                for (int n; (n = in.read(k)) > 0; ) { if ((all += n) > 64 << 20) throw new IOException("This file is too big for a font"); o.write(k, 0, n); }
            }
            if (Fonts.family(tmp) == null) throw new IOException("This isn't a font file");
            File to = new File(dir, Fonts.fileName(tmp));
            if (!tmp.renameTo(to)) throw new IOException("Can't write " + to.getName());
            return to.getName().replaceFirst("\\.\\w+$", "");
        } finally { tmp.delete(); }
    }
    void fontsChanged() { loadFonts(); if (folder != null) fonts.folder(folder); refreshAll(); }

    // ---- the fonts folder, whose fonts count as installed

    private FontFolder folder;
    private long fontsChecked;
    private boolean checking;
    private final java.util.concurrent.ExecutorService worker = java.util.concurrent.Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "fonts"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); return t; });

    public File fontsDir() { String s = prefs.getString("fonts", null); return s == null ? null : new File(s); }
    FontFolder fontFolder() { return folder; }
    private File fontIndex() { return new File(c.getFilesDir(), "fonts.index"); }

    /** done runs once the fonts are there. */
    void setFontsDir(File dir, Runnable done) {
        if (dir == null) {
            prefs.edit().remove("fonts").apply();
            fontIndex().delete();
            boolean had = folder != null;
            folder = null;
            fonts.folder(null);
            log.notice("", "Fonts folder: none");
            if (had) refreshAll();
            if (done != null) done.run();
            return;
        }
        prefs.edit().putString("fonts", dir.getPath()).apply();
        checkFonts(done);
    }

    /** Looks for new, changed and removed files behind the scenes. Skins start again only when there are any. */
    void checkFonts(Runnable done) {
        File dir = fontsDir();
        if (dir == null || checking && done == null) { if (done != null) done.run(); return; }
        checking = true;
        FontFolder before = folder;
        worker.execute(() -> {
            FontFolder now = null;
            try { now = FontFolder.read(dir, fontIndex(), before); } catch (RuntimeException e) { log.error("", "Fonts folder: " + Crash.trace(e, 8)); }
            FontFolder f = now;
            main.post(() -> {
                checking = false;
                fontsChecked = SystemClock.uptimeMillis();
                if (f != null && f != folder && dir.equals(fontsDir())) {
                    folder = f;
                    fonts.folder(f);
                    tellFonts();
                    refreshAll();
                }
                if (done != null) done.run();
            });
        });
    }

    private void tellFonts() {
        if (!folder.readable) { log.warning("", "The fonts folder can't be read: " + folder.dir); return; }
        log.notice("", "Fonts folder: " + folder.files() + " files, " + folder.families() + " families");
        if (!folder.others.isEmpty()) log.debug("", "Files in it that Android can't use: " + String.join(", ", folder.others));
    }

    // ---- time

    public void show(Screen s) {
        if (screens.isEmpty() && fontsDir() != null && SystemClock.uptimeMillis() - fontsChecked > 30000) checkFonts(null);
        screens.add(s);
        go();
        wake();
        widgets.wake();
    }
    /** What skins planned while they rested. */
    void go() {
        List<Runnable> now = new ArrayList<>(waiting);
        waiting.clear();
        for (Runnable r : now) main.post(r);
    }
    public void gone(Screen s) { screens.remove(s); if (screens.isEmpty()) { main.removeCallbacks(tick); widgets.wake(); } }

    void wake() { main.removeCallbacks(tick); if (!screens.isEmpty()) main.post(tick); }

    private void tick() {
        if (screens.isEmpty()) return;
        long now = SystemClock.uptimeMillis(), next = now + 60000;
        boolean sampled = false;
        for (Placed p : new ArrayList<>(placed)) {
            if (p.skin == null || p.skin.updateEvery <= 0) continue;
            int every = Math.max(16, p.skin.updateEvery);
            if (p.due <= now) {
                if (!sampled) { phone.sample(); sampled = true; }
                p.updated = millis();
                try { p.skin.update(); } catch (RuntimeException e) { fail(p, e); continue; }
                // once a second means just after the clock's second changes, so a clock never skips one
                p.due = every == 1000 ? now + 1005 - System.currentTimeMillis() % 1000 : Math.max(now + 16, p.due + every);
                if (p.due < now) p.due = now + every;
            }
            next = Math.min(next, p.due);
        }
        background.tick();
        next = Math.min(next, now + background.due());
        if (folder != null && !folder.readable && now - fontsChecked > 10000) checkFonts(null);      // the card may be back
        if (looks()) {
            if (now - looked >= 5000) look();
            next = Math.min(next, looked + 5000);
        }
        if (ticked != null) ticked.run();
        main.removeCallbacks(tick);
        main.postAtTime(tick, next);
    }

    void fail(Placed p, RuntimeException e) {
        p.error = String.valueOf(e);
        log.error(p.config + "\\" + p.file, Crash.trace(e, 8));
        p.skin = null;
        planDraw();
    }

    public void planDraw() { if (!drawPlanned) { drawPlanned = true; main.post(drawNow); } }
    private void drawNow() { drawPlanned = false; for (Screen s : new ArrayList<>(screens)) s.redraw(); }

    // ---- drawing

    public void draw(Canvas k) {
        // round corners also cut the skins that reach into them
        int save = background.round() ? k.saveLayer(0, 0, width, height, null) : 0;
        background.draw(k, width, height);
        if (background.fading()) main.postDelayed(this::planDraw, 25);
        skins(k);
        if (save > 0) { background.cut(k, width, height); k.restoreToCount(save); }
    }

    /** Only the skins, without what is behind them. */
    void skins(Canvas k) {
        for (Placed p : shown()) {
            int save = k.save();
            k.translate(Math.round(p.x * width), Math.round(p.y * height));
            k.scale(p.scale(), p.scale());
            if (p.skin != null) try { p.skin.draw(k); } catch (RuntimeException e) { fail(p, e); }
            if (p.skin == null) {
                Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
                t.setColor(0xFFE7514C);
                t.setTextSize(14);
                k.drawText(p.config + ": " + p.error, 0, 16, t);
            }
            k.restoreToCount(save);
        }
    }

    // ---- touch

    public Placed at(float px, float py) {
        for (int i = placed.size() - 1; i >= 0; i--) {
            Placed p = placed.get(i);
            float x = p.x * width, y = p.y * height;
            if (p.waiting || p.skin != null && p.skin.hidden) continue;
            if (px >= x && py >= y && px < x + p.shownWidth() && py < y + p.shownHeight()) return p;
        }
        return null;
    }

    public void tap(float px, float py) {
        Placed hit = at(px, py);
        root.tapped = SystemClock.uptimeMillis();
        for (Placed p : new ArrayList<>(placed)) if (p != hit && p.skin != null) { p.skin.leave(); if (p.skin != null) p.skin.focus(false); }
        if (hit == null || hit.skin == null) return;
        Skin s = hit.skin;
        try { s.tap((int) ((px - hit.x * width) / hit.scale()), (int) ((py - hit.y * height) / hit.scale())); } catch (RuntimeException e) { fail(hit, e); return; }
        if (s.over) { main.removeCallbacksAndMessages(s); main.postAtTime(s::leave, s, SystemClock.uptimeMillis() + 6000); }
    }

    // ---- Host

    @Override public Phone phone() { return phone; }
    @Override public Fonts fonts() { return fonts; }
    /** What each skin file has that doesn't work here; filled as the Skins list asks. */
    private final java.util.concurrent.ConcurrentHashMap<String, Skin.Look> looks = new java.util.concurrent.ConcurrentHashMap<>();
    public Skin.Look look(String id, String file) {
        if (isWidget()) return root.look(id, file);
        Files in = files(folder(id));
        return looks.computeIfAbsent(id + "\\" + file, k -> Skin.look(this, in == null ? folders.get(0) : in, config(id), file));
    }
    public Skin.Look seen(String id, String file) { return root.looks.get(id + "\\" + file); }

    private float scaleOf(Skin s) {
        if (Looper.myLooper() != Looper.getMainLooper()) return 1;        // only looking through skins
        Placed p = of(s); if (p == null) p = starting;
        return p == null ? 1 : p.scale();
    }
    @Override public int screenWidth(Skin s) { return Math.round(width / scaleOf(s)); }
    @Override public int screenHeight(Skin s) { return Math.round(height / scaleOf(s)); }
    @Override public void zoom(Skin s, double percent) { Placed p = of(s); if (p != null) { setZoom(p, (float) percent); save(); } }
    @Override public void loadLayout(String name) { main.post(() -> { try { layouts.load(name); } catch (IOException e) { log.error("", "!LoadLayout: " + e.getMessage()); } }); }
    @Override public void wallpaper(File picture, String position) {
        if (isWidget()) { root.wallpaper(picture, position); return; }
        File to = background.fresh();
        try { Ini.save(to, Ini.bytes(picture)); } catch (IOException e) { log.error("", "!SetWallpaper: " + e.getMessage()); return; }
        if (!Background.isPicture(to)) { to.delete(); log.error("", "!SetWallpaper: Not a picture: " + picture.getName()); return; }
        if (List.of("center", "tile", "stretch", "fit", "fill").contains(position)) background.fit = position;
        background.add(to);
        planDraw();
    }
    @Override public Log log() { return log; }
    @Override public void about(String page, Skin s) { open(page(LogActivity.class).putExtra("page", page).putExtra("skin", s == null ? null : id(s.config, s.files.id))); }
    @Override public void redraw(Skin s) { planDraw(); }
    /** What skins planned while nobody sees them; it goes on when they show again. */
    private final List<Runnable> waiting = new ArrayList<>();
    @Override public void later(Runnable r, long ms) { main.postDelayed(() -> { if (!goes() && waiting.size() < 1000) waiting.add(r); else r.run(); }, ms); }
    /** Whether skins may do things by themselves now. */
    boolean goes() { return seen(); }
    @Override public long millis() { return SystemClock.elapsedRealtime(); }

    private final java.util.concurrent.ThreadPoolExecutor helpers = new java.util.concurrent.ThreadPoolExecutor(3, 3, 20, java.util.concurrent.TimeUnit.SECONDS, new java.util.concurrent.LinkedBlockingQueue<>(),
            r -> { Thread t = new Thread(null, r, "skins", 1 << 20); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); return t; });
    { helpers.allowCoreThreadTimeOut(true); }
    @Override public void work(Runnable r) { root.helpers.execute(r); }

    /** Questions that wait for AskActivity, by number. */
    final android.util.SparseArray<Object[]> questions = new android.util.SparseArray<>();
    private int question;
    @Override public void ask(Skin s, Question q, java.util.function.Consumer<String> answer) {
        if (isWidget()) { root.ask(s, q, answer); return; }
        questions.put(++question, new Object[]{q, answer, s.config});
        open(new Intent(c, AskActivity.class).putExtra("question", question).addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS));
        if (!Settings.canDrawOverlays(c)) log.notice(s.config + "\\" + s.file, "If no window opens from the wallpaper, allow it in Settings: Live wallpaper, Open apps from it");
    }

    /** Lets the user choose an app, whose package then stands in the skin's file. */
    void pickApp(Skin s, String variable) {
        root.questions.put(++root.question, new Object[]{null, (java.util.function.Consumer<String>) id -> s.run("[!WriteKeyValue Variables \"" + variable + "\" \"" + id + "\"][!Refresh]", null), s.config});
        open(new Intent(c, PickAppActivity.class).putExtra("question", root.question).addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS));
    }

    private final Runnable keepPlaces = this::save;
    @Override public void move(Skin s, int x, int y) {
        Placed p = of(s);
        if (p == null) return;
        p.x = x * p.scale() / width;
        p.y = y * p.scale() / height;
        place(p);
        planDraw();
        main.removeCallbacks(keepPlaces);
        main.postDelayed(keepPlaces, 2000);
    }
    @Override public void front(Skin s, boolean on) {
        Placed p = of(s);
        if (p == null || placed.get(on ? placed.size() - 1 : 0) == p) return;
        placed.remove(p);
        placed.add(on ? placed.size() : 0, p);
        store();
        planDraw();
    }
    @Override public void copy(String text) { c.getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText("Drizzle", text)); }
    @Override public void edit(Skin from, String config, String file) { String id = inFolder(from, config); if (id != null) edit(id, file); }
    /** Opens a skin's file in the editor. */
    void edit(String id, String file) {
        List<String> l = file.isEmpty() ? variants(id) : List.of(file);
        if (!l.isEmpty() && files(folder(id)) != null) run(files(folder(id)), "", Files.ROOT + config(id) + "\\" + l.get(0), "");
    }

    /** The skin another one means by a name: the one in its own skins folder, else the first there is. */
    private String inFolder(Skin from, String config) {
        List<String> ids = new ArrayList<>();
        if (from != null) ids.add(id(config, from.files.id));
        for (Files f : folders) ids.add(id(config, f.id));
        for (String s : ids) if (!variants(s).isEmpty()) return s;
        return null;
    }
    private Placed onScreen(Skin from, String config) {
        Placed p = from == null ? null : find(id(config, from.files.id));
        if (p == null || p.skin == null) for (Placed o : placed) if (o.skin != null && o.config.equalsIgnoreCase(config)) return o;
        return p;
    }
    @Override public void menu(Skin s) { open(page(isWidget() ? WidgetActivity.class : WallpaperActivity.class).putExtra("menu", id(s.config, s.files.id))); }
    @Override public void manage() { open(page(isWidget() ? WidgetActivity.class : WallpaperActivity.class)); }

    private android.media.MediaPlayer sound;
    @Override public void play(File f, boolean loop) {
        if (isWidget()) { root.play(f, loop); return; }
        if (sound != null) { sound.release(); sound = null; }
        if (f == null) return;
        android.media.MediaPlayer m = sound = new android.media.MediaPlayer();
        try {
            m.setDataSource(f.getPath());
            m.setLooping(loop);
            m.setOnPreparedListener(android.media.MediaPlayer::start);
            m.setOnCompletionListener(x -> { if (sound == m) sound = null; m.release(); });
            m.prepareAsync();
        } catch (IOException | RuntimeException e) { log.error("", "Can't play " + f.getName()); m.release(); sound = null; }
    }

    /** A loaded skin that shows what is playing, while Android doesn't let it. */
    String wantsMusic;
    @Override public void asksMusic(Skin s) {
        if (phone.music().allowed()) return;
        wantsMusic = s.config;
        log.notice(s.config + "\\" + s.file, "It shows what is playing, which you can allow in Settings: Music info");
    }
    /** What loaded skins show that Android doesn't let them, with the skin's name. */
    final java.util.Map<String, String> wants = new java.util.LinkedHashMap<>();
    @Override public void android(Skin s, String section, List<String> words) { main.post(() -> Actions.run(this, s, s.config + "\\" + s.file + (section == null ? "" : " - [" + section + "]"), words)); }
    /** When a skin was tapped last. */
    long tapped = -60000;
    @Override public void asks(Skin s, String what) {
        if (phone.allows(what)) return;
        if (s.config.equals(wants.put(what, s.config))) return;      // said already
        if (what.equals("notify")) { log.notice(s.config + "\\" + s.file, "It sends notifications, which you can allow in Settings: Notifications"); return; }
        log.notice(s.config + "\\" + s.file, "It shows " + (what.equals("steps") ? "your steps" : what.equals("sound") ? "how loud the sound is" : "Bluetooth devices") + ", which you can allow in Settings: " + (what.equals("steps") ? "Steps" : what.equals("sound") ? "Sound levels" : "Bluetooth devices"));
    }
    /** The permission behind it. */
    static String permission(String what) { return what.equals("notify") ? "android.permission.POST_NOTIFICATIONS" : what.equals("sound") ? android.Manifest.permission.RECORD_AUDIO : what.equals("steps") ? android.Manifest.permission.ACTIVITY_RECOGNITION : android.Manifest.permission.BLUETOOTH_CONNECT; }

    @Override public void refresh(Skin s) { main.post(() -> { Placed p = of(s); if (p != null) { restart(p); planDraw(); wake(); } }); }
    @Override public Skin skin(Skin from, String config) { Placed p = onScreen(from, config); return p == null ? null : p.skin; }
    @Override public Iterable<Skin> skins() { List<Skin> l = new ArrayList<>(); for (Placed p : placed) if (p.skin != null) l.add(p.skin); return l; }
    @Override public void show(Skin from, String config, String file) {
        main.post(() -> {
            String id = inFolder(from, config);
            boolean is = id != null && file.isEmpty();
            if (id != null) for (String f : variants(id)) is |= f.equalsIgnoreCase(file);
            if (is) add(id, file); else log.error(from.config + "\\" + from.file, "!ActivateConfig: There is no " + config + (file.isEmpty() ? "" : "\\" + file));
        });
    }
    @Override public void hide(Skin from, String config) { main.post(() -> { Placed p = onScreen(from, config); if (p != null) remove(p); }); }

    @Override public void run(Skin s, String command, String args) { run(s == null ? folders.get(0) : s.files, s == null ? "" : s.config + "\\" + s.file, command, args); }

    private void run(Files in, String from, String command, String args) {
        File f = in.find(command);
        if (f != null) {
            if (f.isFile() && command.toLowerCase(java.util.Locale.ROOT).matches(".*\\.(ini|inc|txt|lua|cfg)")) open(new Intent(c, EditActivity.class).putExtra("path", f.getPath()));
            else if (!f.isFile() || !Shared.open(this, f)) log.error(from, "Can't open: " + command);
            return;
        }
        Programs.run(this, from, command, args);
    }

    void drive(char letter) {
        String p = phone.place(Character.toUpperCase(letter));
        if (p.equals("none")) return;
        Uri root = android.provider.DocumentsContract.buildRootUri("com.android.externalstorage.documents", p.equals("internal") ? "primary" : p);
        if (!open(new Intent(Intent.ACTION_VIEW).setDataAndType(root, "vnd.android.document/root").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)))
            open(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));
    }

    public boolean open(Intent i) {
        // else Settings may only come to the front, with the page that was open last
        if (i.getAction() != null && i.getAction().startsWith("android.settings.")) i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK);
        try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; }
        catch (ActivityNotFoundException | SecurityException e) { return false; }
    }
}
