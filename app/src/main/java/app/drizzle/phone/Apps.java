// Drizzle, GPL v2.
package app.drizzle.phone;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.AlarmClock;
import android.provider.MediaStore;
import android.provider.Telephony;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import app.drizzle.engine.Phone.Fact;

/** The apps on the phone, for skins that show or open them: by package, by name, or by what they are for, like Browser. */
public final class Apps {
    private Apps() {}

    /** One with an icon on the home screen. */
    public static final class One {
        public final String id, name;
        private final ResolveInfo info;
        One(PackageManager m, ResolveInfo i) { info = i; id = i.activityInfo.packageName; name = String.valueOf(i.loadLabel(m)).trim(); }
        public Intent start() { return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(id, info.activityInfo.name); }
        public Drawable icon(Context c) { return info.loadIcon(c.getPackageManager()); }
    }

    private static final Intent ALL = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);

    /** All but Drizzle, by name. */
    public static List<One> all(Context c) {
        PackageManager m = c.getPackageManager();
        List<One> l = new ArrayList<>();
        for (ResolveInfo i : m.queryIntentActivities(ALL, 0)) if (!i.activityInfo.packageName.equals(c.getPackageName())) l.add(new One(m, i));
        java.text.Collator by = java.text.Collator.getInstance();
        l.sort((a, b) -> by.compare(a.name, b.name));
        return l;
    }

    /** The app for a package, a purpose or a name, or null. */
    public static One find(Context c, String what) {
        String w = what.trim(), low = w.toLowerCase(Locale.ROOT);
        if (w.isEmpty()) return null;
        PackageManager m = c.getPackageManager();
        // what the user has chosen for it, or else the first that can do it
        Intent purpose = purpose(low);
        String usual = low.equals("messages") ? Telephony.Sms.getDefaultSmsPackage(c) : null;
        if (usual != null && of(m, usual) != null) return of(m, usual);
        if (purpose != null) {
            ResolveInfo first = m.resolveActivity(purpose, PackageManager.MATCH_DEFAULT_ONLY);
            One o = first == null || first.activityInfo == null ? null : of(m, first.activityInfo.packageName);
            if (o != null) return o;
            for (ResolveInfo i : m.queryIntentActivities(purpose, 0)) if ((o = of(m, i.activityInfo.packageName)) != null) return o;
        }
        One is = w.indexOf('.') > 0 ? of(m, w) : null;
        if (is != null || low.length() < 3) return is;
        String plain = low.replaceAll("[^\\p{L}\\p{N}]", "");
        int best = 0;
        for (One o : all(c)) {
            String label = o.name.toLowerCase(Locale.ROOT);
            int fits = label.replaceAll("[^\\p{L}\\p{N}]", "").equals(plain) ? 3 : List.of(label.split("[^\\p{L}\\p{N}]+")).contains(low) ? 2 : List.of(o.id.toLowerCase(Locale.ROOT).split("\\.")).contains(low) ? 1 : 0;
            if (fits > best) { best = fits; is = o; }
        }
        return is;
    }
    private static One of(PackageManager m, String id) {
        List<ResolveInfo> l = m.queryIntentActivities(new Intent(ALL).setPackage(id), 0);
        return l.isEmpty() ? null : new One(m, l.get(0));
    }
    private static Intent purpose(String w) {
        switch (w) {
            case "phone": return new Intent(Intent.ACTION_DIAL);
            case "messages": return new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"));
            case "camera": return new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
            case "browser": return new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE);
            case "mail": return new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"));
            case "maps": return new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0"));
            case "clock": return new Intent(AlarmClock.ACTION_SHOW_ALARMS);
            case "settings": return new Intent(android.provider.Settings.ACTION_SETTINGS);
            case "music": return main(Intent.CATEGORY_APP_MUSIC);
            case "gallery": return main(Intent.CATEGORY_APP_GALLERY);
            case "calendar": return main(Intent.CATEGORY_APP_CALENDAR);
            case "calculator": return main(Intent.CATEGORY_APP_CALCULATOR);
            default: return null;
        }
    }
    private static Intent main(String kind) { return new Intent(Intent.ACTION_MAIN).addCategory(kind); }

    /** AppName, and AppIcon as a picture's path. Empty texts when there is no such app. */
    static Fact fact(Context c, boolean icon, String what) {
        One o = find(c, what);
        if (o == null) return new Fact(0, "");
        return new Fact(1, icon ? picture(c, o) : o.name);
    }

    private static final int SIZE = 192;
    /** Its icon as a file, drawn anew when the app has changed. */
    private static String picture(Context c, One o) {
        long changed = 0;
        try { changed = c.getPackageManager().getPackageInfo(o.id, 0).lastUpdateTime; } catch (PackageManager.NameNotFoundException e) { /* gone this moment */ }
        File dir = AndroidPhone.cache(c), f = new File(dir, "App-" + o.id + "-" + Long.toHexString(changed) + ".png");
        String path = app.drizzle.engine.Files.CACHE + f.getName();
        if (f.length() > 0) return path;
        File[] old = dir.listFiles((d, n) -> n.startsWith("App-" + o.id + "-"));
        if (old != null) for (File x : old) x.delete();
        dir.mkdirs();
        Bitmap b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Drawable i = o.icon(c);
        i.setBounds(0, 0, SIZE, SIZE);
        i.draw(new Canvas(b));
        try (FileOutputStream out = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, out); } catch (IOException e) { f.delete(); return ""; } finally { b.recycle(); }
        return path;
    }
}
