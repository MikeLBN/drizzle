// Drizzle, GPL v2.
package app.drizzle.ui;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.Settings;

import java.io.File;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import app.drizzle.R;

/**
 * Folders and files anywhere on the phone, its cards and sticks. Android's own folder picker refuses the top folder and Downloads,
 * hands out links and not folders, and is missing on many TVs. So this one asks for file access and lists the folders itself.
 */
final class Storage {
    private Storage() {}

    static boolean allowed(Activity a) {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return a.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    /** For pictures Android has a permission of its own, which every TV can give. */
    static boolean pictures(Activity a) {
        return a.checkSelfPermission(Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_IMAGES : Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED || allowed(a);
    }

    static void askPictures(Activity a, int code) {
        if (a instanceof WallpaperActivity) ((WallpaperActivity) a).going();
        a.requestPermissions(Build.VERSION.SDK_INT >= 34 ? new String[]{Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED}
                : new String[]{Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_IMAGES : Manifest.permission.READ_EXTERNAL_STORAGE}, code);
    }

    static void ask(Activity a, int code) {
        Ui.box(a, "Access to files").setView(Ui.pad(a, Ui.words(a, "Android asks once, so that Drizzle can use folders you pick. It opens nothing else.")))
                .setPositiveButton("Continue", (d, w) -> {
                    if (Build.VERSION.SDK_INT < 30) { if (a instanceof WallpaperActivity) ((WallpaperActivity) a).going(); a.requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE}, code); return; }
                    try { a.startActivityForResult(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + a.getPackageName())), code); }
                    catch (RuntimeException e) {
                        try { a.startActivityForResult(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION), code); }
                        catch (RuntimeException e2) { Ui.say(a, "This device has no setting for file access"); }
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    /** The phone's storage, then cards and sticks. */
    static Map<String, File> roots(Activity a) {
        Map<String, File> m = new LinkedHashMap<>();
        StorageManager sm = a.getSystemService(StorageManager.class);
        if (Build.VERSION.SDK_INT >= 30) {
            for (StorageVolume v : sm.getStorageVolumes()) if (v.getDirectory() != null) m.put(v.isPrimary() ? "Internal storage" : v.getDescription(a), v.getDirectory());
        } else for (File f : a.getExternalFilesDirs(null)) {
            int i = f == null ? -1 : f.getPath().indexOf("/Android/");
            StorageVolume v = f == null ? null : sm.getStorageVolume(f);
            if (i > 0 && v != null) m.put(v.isPrimary() ? "Internal storage" : v.getDescription(a), new File(f.getPath().substring(0, i)));
        }
        return m;
    }

    /** Lists the drives, or a folder. endings: null to pick a folder, else the files that can be picked. */
    static void browse(Activity a, File dir, String[] endings, Consumer<File> done) {
        Map<String, File> roots = roots(a);
        Ui.Menu m = new Ui.Menu(a);
        if (dir == null) {
            for (Map.Entry<String, File> e : roots.entrySet()) m.add(R.drawable.i_folder, e.getKey(), () -> browse(a, e.getValue(), endings, done));
            m.show("Storage");
            return;
        }
        boolean top = roots.containsValue(dir);
        if (endings == null) m.add(R.drawable.i_check, "Use this folder", () -> done.accept(dir)).add(R.drawable.i_add, "New folder", () -> Ui.ask(a, "New folder", "", s -> {
            File f = new File(dir, s);
            if (s.isEmpty() || s.contains("/") || s.startsWith(".") || !f.mkdir()) { Ui.say(a, "Can't create this folder"); browse(a, dir, null, done); } else browse(a, f, null, done);
        })).line();
        if (!top || roots.size() > 1) m.add(R.drawable.i_up, "Up", () -> browse(a, top ? null : dir.getParentFile(), endings, done));
        File[] all = dir.listFiles();
        if (all == null) all = new File[0];
        Arrays.sort(all, (x, y) -> x.isDirectory() != y.isDirectory() ? x.isDirectory() ? -1 : 1 : x.getName().compareToIgnoreCase(y.getName()));
        for (File f : all) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) m.add(R.drawable.i_folder, f.getName(), () -> browse(a, f, endings, done));
            else if (endings != null) for (String e : endings) if (f.getName().toLowerCase(java.util.Locale.ROOT).endsWith(e)) { m.add(R.drawable.i_log, f.getName(), () -> done.accept(f)); break; }
        }
        m.show(top ? label(roots, dir) : dir.getName());
    }

    private static String label(Map<String, File> roots, File dir) { for (Map.Entry<String, File> e : roots.entrySet()) if (e.getValue().equals(dir)) return e.getKey(); return dir.getName(); }

    /** A path as a person would say it. */
    static String shown(Activity a, File f) {
        for (Map.Entry<String, File> e : roots(a).entrySet()) if (f.getPath().startsWith(e.getValue().getPath())) return e.getKey() + f.getPath().substring(e.getValue().getPath().length());
        return f.getPath();
    }
}
