// Drizzle, GPL v2.
package app.drizzle.ui;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.provider.Settings;

import java.io.File;
import java.util.List;
import java.util.Locale;

/** What a skin starts on Windows, with what the phone has for it: addresses, folders, files, settings, and programs that exist as apps. */
final class Programs {
    private Programs() {}

    static void run(Desktop d, String from, String command, String args) {
        String l = command.trim().toLowerCase(Locale.ROOT);
        args = args.trim();
        if (l.isEmpty()) return;
        if (l.startsWith("www.")) { address(d, from, "http://" + command.trim()); return; }
        if (l.startsWith("shell:")) { shell(d, from, command, l.substring(6)); return; }
        if (l.startsWith("ms-settings:")) { open(d, settings(l.substring(12)), Settings.ACTION_SETTINGS); return; }
        // two letters or more, so that it isn't a drive
        if (l.matches("[a-z][a-z0-9+.-]+:.*")) { address(d, from, command.trim()); return; }
        if (l.matches("[a-z]:[\\\\/]?")) { d.drive(l.charAt(0)); return; }
        String name = l.substring(Math.max(l.lastIndexOf('\\'), l.lastIndexOf('/')) + 1);
        if (l.matches("[a-z]:[\\\\/].*") && !name.matches(".*\\.(exe|lnk|bat|cmd|com|msc|cpl|scr|vbs|ps1|url)")) {
            File f = d.phone.folder(command.trim());
            if (f != null && f.isDirectory() && folder(d, f) || f != null && f.isFile() && Shared.open(d, f)) return;
            d.log.warning(from, "Can't open " + command + (f == null ? ". It isn't there, or Android has to allow it in Settings, Files" : ""));
            return;
        }
        if (program(d, from, name.replaceFirst("\\.(exe|lnk|com|msc|cpl)$", ""), args.replaceAll("^\"|\"$", ""))) return;
        d.log.warning(from, "Android has no " + command);
    }

    private static void address(Desktop d, String from, String a) {
        if (!d.open(new Intent(Intent.ACTION_VIEW, Uri.parse(a)))) d.log.warning(from, "No app opens " + a.replaceFirst("(:).*", "$1"));
    }

    private static void open(Desktop d, String... pages) { for (String p : pages) if (p != null && d.open(new Intent(p))) return; }

    private static boolean folder(Desktop d, File f) {
        String root = android.os.Environment.getExternalStorageDirectory().getPath(), p = f.getPath();
        if (!p.startsWith(root + "/")) return false;
        Uri u = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:" + p.substring(root.length() + 1));
        return d.open(new Intent(Intent.ACTION_VIEW).setDataAndType(u, DocumentsContract.Document.MIME_TYPE_DIR).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }

    private static void shell(Desktop d, String from, String command, String what) {
        String f = what.contains("download") ? "Download" : what.contains("picture") ? "Pictures" : what.contains("music") ? "Music" : what.contains("video") ? "Movies" : what.equals("personal") || what.contains("document") ? "Documents" : null;
        if (what.startsWith("appsfolder")) open(d, Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS);
        else if (what.equals("mycomputerfolder") || what.equals("profile")) d.drive('c');
        else if (f == null || !folder(d, new File(android.os.Environment.getExternalStorageDirectory(), f))) d.log.warning(from, "Android has no " + command);
    }

    /** Android's page for a page of Windows' settings, or a part of the control panel. */
    private static String settings(String s) {
        if (s.startsWith("display") || s.startsWith("night") || s.equals("desk")) return Settings.ACTION_DISPLAY_SETTINGS;
        if (s.startsWith("sound") || s.startsWith("apps-volume") || s.equals("mmsys") || s.startsWith("sndvol")) return Settings.ACTION_SOUND_SETTINGS;
        if (s.startsWith("network-wifi") || s.equals("ncpa")) return Settings.ACTION_WIFI_SETTINGS;
        if (s.startsWith("network")) return Settings.ACTION_WIRELESS_SETTINGS;
        if (s.startsWith("bluetooth") || s.equals("fsquirt")) return Settings.ACTION_BLUETOOTH_SETTINGS;
        if (s.startsWith("dateandtime") || s.equals("timedate")) return Settings.ACTION_DATE_SETTINGS;
        if (s.startsWith("regionlanguage") || s.equals("intl")) return Settings.ACTION_LOCALE_SETTINGS;
        if (s.startsWith("batterysaver") || s.startsWith("powersleep") || s.equals("powercfg")) return Intent.ACTION_POWER_USAGE_SUMMARY;
        if (s.startsWith("storagesense") || s.equals("cleanmgr") || s.equals("diskmgmt")) return Settings.ACTION_INTERNAL_STORAGE_SETTINGS;
        if (s.startsWith("appsfeatures") || s.startsWith("defaultapps") || s.equals("appwiz") || s.equals("taskmgr")) return Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS;
        if (s.startsWith("about") || s.equals("sysdm") || s.equals("msinfo32") || s.equals("dxdiag") || s.equals("winver")) return Settings.ACTION_DEVICE_INFO_SETTINGS;
        if (s.startsWith("privacy") && Build.VERSION.SDK_INT >= 29) return Settings.ACTION_PRIVACY_SETTINGS;
        if (s.startsWith("windowsupdate")) return "android.settings.SYSTEM_UPDATE_SETTINGS";
        return null;
    }

    private static boolean program(Desktop d, String from, String p, String args) {
        String page = settings(p);
        if (page != null) { open(d, page, Settings.ACTION_SETTINGS); return true; }
        switch (p) {
            case "control": open(d, settings(args.toLowerCase(Locale.ROOT).replaceFirst("\\.cpl.*", "")), Settings.ACTION_SETTINGS); return true;
            case "explorer": if (args.isEmpty()) d.drive('c'); else run(d, from, args, ""); return true;
            case "cmd": case "powershell": case "pwsh": case "rundll32": case "regedit": case "regsvr32": case "wscript": case "cscript": case "shutdown": case "taskkill": case "nircmd": case "conhost": case "wt": return false;
            case "notepad": case "notepad++": case "code": case "wordpad": case "sublime_text":
                // most often a file of the skin's own
                if (!args.isEmpty()) { d.run((app.drizzle.engine.Skin) null, args, ""); return true; }
        }
        boolean web = p.matches("chrome|firefox|msedge|iexplore|opera|brave|vivaldi|launcher|waterfox|chromium"), link = args.matches("(?i)(https?://|www\\.).*");
        Intent app = app(d, p.equals("msedge") ? "edge" : p.equals("iexplore") ? "browser" : p);
        if (web && link) {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(args.toLowerCase(Locale.ROOT).startsWith("www.") ? "http://" + args : args));
            if (app != null && app.getComponent() != null && d.open(new Intent(i).setPackage(app.getComponent().getPackageName()))) return true;
            return d.open(i);
        }
        if (app != null && d.open(app)) return true;
        String kind = web ? Intent.CATEGORY_APP_BROWSER : p.matches("calc|calculator|win32calc|calc1") ? Intent.CATEGORY_APP_CALCULATOR : p.matches("outlook|thunderbird|hxoutlook|winmail|wlmail|mailbird|olk") ? Intent.CATEGORY_APP_EMAIL
                : p.matches("wmplayer|foobar2000|winamp|itunes|aimp3?|musicbee|mediamonkey|zune|clementine|spotify|tidal|vlc") ? Intent.CATEGORY_APP_MUSIC : p.matches("mspaint|photos|microsoft\\.photos|irfanview|i_view(32|64)|picasa3") ? Intent.CATEGORY_APP_GALLERY
                : p.matches("maps") ? Intent.CATEGORY_APP_MAPS : p.matches("outlookcal|calendar") ? Intent.CATEGORY_APP_CALENDAR : null;
        return kind != null && d.open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, kind));
    }

    /** The app with a program's name: "Firefox" for firefox.exe, or com.discord for discord.exe. */
    private static Intent app(Desktop d, String p) {
        if (p.length() < 3) return null;
        PackageManager m = d.c.getPackageManager();
        List<ResolveInfo> all = m.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        ResolveInfo found = null;
        int best = 0;
        String plain = p.replaceAll("[^\\p{L}\\p{N}]", "");
        for (ResolveInfo i : all) {
            if (i.activityInfo.packageName.equals(d.c.getPackageName())) continue;
            String label = String.valueOf(i.loadLabel(m)).toLowerCase(Locale.ROOT);
            int fits = label.replaceAll("[^\\p{L}\\p{N}]", "").equals(plain) ? 3 : List.of(label.split("[^\\p{L}\\p{N}]+")).contains(p) ? 2 : List.of(i.activityInfo.packageName.toLowerCase(Locale.ROOT).split("\\.")).contains(p) ? 1 : 0;
            if (fits > best) { best = fits; found = i; }
        }
        return found == null ? null : new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(found.activityInfo.packageName, found.activityInfo.name);
    }
}
