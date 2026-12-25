// Drizzle, GPL v2. Follows Rainmeter's FileView (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import java.io.File;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The files of a folder, in the skins folder or on the phone. One measure reads them, others with Path=[It] show them one by one. */
final class FileView extends Measure {
    private static final class Entry {
        String name = "", path = "", ext = "";
        boolean folder;
        long size, date;
    }

    /** What the measure with a real path has. */
    private String path = "", given, sort = "name", finish = "", wildcard = "*";
    private int count = 1, recursive, offset;
    private boolean ascending, dotDot, showFiles, showFolders, hidden, noExtension, only, stale = true, busy, told;
    private List<String> extensions = List.of();
    private List<Entry> files = List.of();
    private double fileCount, folderCount, folderSize;

    private String type = "folderpath", icon = "", from = "";
    private int index;
    private boolean ignoreCount;

    FileView(Skin s, String n) { super(s, n); }

    private FileView parent() {
        if (from.isEmpty()) return this;
        Measure m = skin.measure(from);
        return m instanceof FileView && ((FileView) m).from.isEmpty() ? (FileView) m : null;
    }

    @Override void read(Reader r) {
        super.read(r);
        String p = r.text("Path", "", false).trim();
        from = p.length() > 2 && p.startsWith("[") && p.endsWith("]") && !p.startsWith("[#") ? p.substring(1, p.length() - 1) : "";
        if (from.isEmpty()) {
            p = r.text("Path", "").trim();
            // where a skin went by itself stays until the skin says another place
            if (!p.equals(given)) {
                given = p;
                path = p.isEmpty() ? "" : skin.absolute(p.replace('/', '\\'));
                if (!path.isEmpty() && !path.endsWith("\\")) path += "\\";
                stale = true;
            }
            sort = Text.low(r.text("SortType", "Name")).trim();
            count = Math.max(1, r.whole("Count", 1));
            recursive = r.whole("Recursive", 0);
            ascending = r.flag("SortAscending", true);
            dotDot = r.flag("ShowDotDot", true);
            showFiles = r.flag("ShowFile", true);
            showFolders = r.flag("ShowFolder", true);
            hidden = r.flag("ShowHidden", true);
            noExtension = r.flag("HideExtensions", false);
            String e = r.text("Extensions", "");
            only = !e.isEmpty();
            if (!only) e = r.text("ExcludeExtensions", "");
            extensions = new ArrayList<>();
            for (String x : e.split(";")) if (!x.trim().isEmpty()) extensions.add(Text.low(x.trim()).replaceFirst("^\\.", ""));
            wildcard = r.text("WildcardSearch", "*");
            finish = r.action("FinishAction");
        } else if (started && parent() == null) skin.error(name, "Invalid Path: \"" + p + "\"");
        index = Math.max(1, r.whole("Index", 1)) - 1;
        ignoreCount = r.flag("IgnoreCount", false);
        type = Text.low(r.text("Type", "FolderPath")).trim();
        icon = r.text("IconPath", "");
    }

    private Entry entry(FileView p) {
        int i = ignoreCount ? index : index % p.count + p.offset;
        return i >= 0 && i < p.files.size() ? p.files.get(i) : null;
    }

    @Override void measure() {
        value = 0;
        FileView p = parent();
        if (p == null) return;
        if (p == this && stale && !busy) look();
        Entry e = entry(p);
        switch (type) {
            case "filecount": value = p.fileCount; break;
            case "foldercount": value = p.folderCount; break;
            case "foldersize": value = p.folderSize; break;
            case "filesize": value = e == null ? 0 : e.size; break;
            case "filedate": value = e == null || e.date == 0 ? 0 : at(e).toLocalDateTime().toEpochSecond(ZoneOffset.UTC) + Measures.Time.SINCE_1601;
        }
    }
    private ZonedDateTime at(Entry e) { return Instant.ofEpochMilli(e.date).atZone(skin.phone().now().getZone()); }

    @Override String ownString() {
        FileView p = parent();
        if (p == null) return substitute("");
        Entry e = entry(p);
        switch (type) {
            case "filecount": case "foldercount": case "foldersize": return null;
            case "folderpath": return substitute(p.path);
            case "filesize": return e == null || e.folder ? substitute("") : null;
        }
        if (e == null) return substitute("");
        boolean up = e.name.equals("..");
        switch (type) {
            case "filename": { int dot = p.noExtension && !e.folder ? e.name.lastIndexOf('.') : -1; return substitute(dot > 0 ? e.name.substring(0, dot) : e.name); }
            case "filetype": return substitute(e.ext);
            case "filedate": return substitute(e.date == 0 ? "" : at(e).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT, FormatStyle.SHORT)));
            case "filepath": return substitute(up ? p.path : e.path + e.name);
            case "pathtofile": return substitute(up ? p.path : e.path);
            // Android has no icons for files, but a picture can stand for itself
            case "icon": return substitute(!icon.isEmpty() ? skin.absolute(icon) : e.ext.matches("(?i)png|jpe?g|bmp|gif|webp|ico") ? e.path + e.name : "");
        }
        return substitute("");
    }

    /** Reads the folder behind the scenes. */
    private void look() {
        busy = true;
        stale = false;
        FileView copy = new FileView(skin, name);        // the options as they are now
        copy.path = path; copy.sort = sort; copy.recursive = recursive; copy.ascending = ascending; copy.dotDot = dotDot; copy.showFiles = showFiles; copy.showFolders = showFolders;
        copy.hidden = hidden; copy.only = only; copy.extensions = extensions; copy.wildcard = wildcard;
        skin.host.work(() -> {
            boolean there = copy.scan();
            skin.host.later(() -> {
                busy = false;
                if (!skin.alive()) return;
                files = copy.files;
                fileCount = copy.fileCount;
                folderCount = copy.folderCount;
                folderSize = copy.folderSize;
                if (!there && !told) { told = true; skin.warning(name, "Can't read " + path + (path.startsWith("S:") ? "" : ". It isn't there, or Android has to allow it in Settings, Files")); }
                if (!finish.isEmpty()) skin.run(finish, this);
            }, 0);
        });
    }

    private boolean scan() {
        List<Entry> found = new ArrayList<>();
        if (path.isEmpty()) {
            for (char l = 'A'; l <= 'Z'; l++) if (skin.phone().folder(l + ":\\") != null) { Entry e = new Entry(); e.name = l + ":\\"; e.folder = true; found.add(e); folderCount++; }
            files = found;
            return true;
        }
        File root = skin.find(path);
        boolean there = root != null && root.isDirectory();
        ArrayDeque<Object[]> todo = new ArrayDeque<>();
        if (there) todo.add(new Object[]{root, path});
        Extras.Glob glob = new Extras.Glob(wildcard);
        long until = System.nanoTime() + 20_000_000_000L;
        for (boolean first = true; !todo.isEmpty() && System.nanoTime() < until; first = false) {
            Object[] at = todo.poll();
            File[] all = ((File) at[0]).listFiles();
            if (all == null) { there &= !first; continue; }
            for (File f : all) {
                String n = f.getName();
                if (!hidden && n.startsWith(".")) continue;
                boolean folder = f.isDirectory();
                if (folder && recursive > 0 && !java.nio.file.Files.isSymbolicLink(f.toPath())) todo.add(new Object[]{f, at[1] + n + "\\"});
                Entry e = new Entry();
                e.name = n;
                e.path = (String) at[1];
                e.folder = folder;
                e.date = f.lastModified();
                int dot = folder ? -1 : n.lastIndexOf('.');
                if (dot >= 0) e.ext = n.substring(dot + 1);
                if (!folder) e.size = f.length();
                if (!glob.is(n) || folder && !showFolders || !folder && (!showFiles || !extensions.isEmpty() && extensions.contains(Text.low(e.ext)) != only)) continue;
                if (folder) folderCount++; else { fileCount++; folderSize += e.size; }
                // with 1 the folders below only count, with 2 their files are in the list too
                if ((first || recursive == 2) && found.size() < 20_000 && !(recursive == 2 && folder)) found.add(e);
            }
        }
        Comparator<Entry> name = Comparator.comparing(e -> Text.low(e.name)), by = sort.equals("size") ? Comparator.comparingLong(e -> e.size) : sort.equals("type") ? Comparator.comparing((Entry e) -> Text.low(e.ext)).thenComparing(name) : sort.equals("date") ? Comparator.comparingLong(e -> e.date) : name;
        Comparator<Entry> own = ascending ? by : by.reversed(), names = sort.equals("date") ? own : ascending ? name : name.reversed();
        found.sort((a, b) -> a.folder != b.folder ? a.folder ? -1 : 1 : (a.folder ? names : own).compare(a, b));
        if (dotDot && recursive != 2) { Entry up = new Entry(); up.name = ".."; up.folder = true; found.add(0, up); }
        files = found;
        return there;
    }

    private void go(String to) { path = to; offset = 0; stale = true; told = false; }
    private void up() {
        String p = path.replaceFirst("\\\\+$", "");
        int i = p.lastIndexOf('\\');
        go(i < 0 ? "" : p.substring(0, i + 1));
    }

    @Override void command(String c) {
        FileView p = parent();
        if (p == null) return;
        String[] w = Text.low(c.trim()).split("\\s+", 2);
        if (p == this) {
            int most = Math.max(0, files.size() - count), n = w.length > 1 ? Math.max(1, Text.whole(w[1], 1)) : 1;
            switch (w[0]) {
                case "update": offset = 0; stale = true; told = false; return;
                case "pageup": offset = Math.max(0, offset - count); return;
                case "pagedown": offset = Math.min(most, offset + count); return;
                case "indexup": offset = Math.max(0, offset - n); return;
                case "indexdown": offset = Math.min(most, offset + n); return;
                case "previousfolder": if (recursive != 2) up(); return;
                case "contextmenu": case "properties": skin.host.run(skin, path, ""); return;
            }
        } else {
            Entry e = entry(p);
            if (e == null) return;
            switch (w[0]) {
                case "followpath":
                    if (p.recursive == 2) break;
                    if (e.name.equals("..")) p.up();
                    else if (e.folder) p.go(p.path + e.name + (e.name.endsWith("\\") ? "" : "\\"));
                    else skin.host.run(skin, e.path + e.name, "");
                    return;
                case "open": case "contextmenu": case "properties": skin.host.run(skin, e.name.equals("..") ? p.path : e.path + e.name, ""); return;
            }
        }
        skin.warning(name, "!CommandMeasure: Unknown command: " + c);
    }
}
