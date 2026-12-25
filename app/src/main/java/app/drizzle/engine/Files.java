// Drizzle, GPL v2.
package app.drizzle.engine;

import java.io.File;

/** One skins folder. Skins speak Windows: "S:\Skins\Suite\@Resources\main.inc". This finds the real file, ignoring letter case. */
public final class Files {
    /** What #SKINSPATH# is. The drive letter isn't one a skin would ask about. */
    public static final String ROOT = "S:\\Skins\\";
    /** Where covers and pictures from the web are while a skin shows them. */
    public static final String CACHE = "S:\\Cache\\";
    public final File dir;
    private final File cache;
    /** Which skins folder it is: "" for the built-in one, else its path. */
    public final String id;

    public Files(File dir) { this(dir, null); }
    public Files(File dir, File cache) { this(dir, cache, ""); }
    public Files(File dir, File cache, String id) { this(dir, cache, id, null); }
    private Files(File dir, File cache, String id, String only) { this.dir = dir; this.cache = cache; this.id = id; this.only = only; }

    /** When the user picked a suite itself and not the folder around it: its name. Nothing else there counts. */
    public final String only;
    public static Files suite(File suite, File cache) { return new Files(suite.getParentFile(), cache, suite.getPath(), suite.getName()); }
    /** Whether a folder is a suite and not a folder with suites. */
    public static boolean isSuite(File dir) {
        String[] all = dir.getParentFile() == null ? null : dir.list();
        if (all != null) for (String n : all) if (n.equalsIgnoreCase("@Resources")) return true;
        return false;
    }
    /** Whether it can be reached now. A card may be out. */
    public boolean there() { return only == null ? dir.isDirectory() : new File(dir, only).isDirectory(); }

    /** A name in the cache that isn't taken yet. */
    String fresh(String name) {
        if (name.length() > 80) name = name.substring(name.length() - 80);
        int dot = name.lastIndexOf('.');
        String a = dot > 0 ? name.substring(0, dot) : name, b = dot > 0 ? name.substring(dot) : "", n = name;
        for (int i = 1; new File(cache, n).exists(); i++) n = a + "_" + i + b;
        cache.mkdirs();
        try { new File(cache, n).createNewFile(); } catch (java.io.IOException e) { /* the download says so */ }
        return n;
    }

    public static boolean absolute(String p) {
        return p.startsWith("\\\\") || p.length() > 2 && p.charAt(1) == ':' && (p.charAt(2) == '\\' || p.charAt(2) == '/');
    }

    public static String folder(String path) {
        int i = Math.max(path.lastIndexOf('\\'), path.lastIndexOf('/'));
        return i < 0 ? "" : path.substring(0, i + 1);
    }

    /** The real file, or null when the path isn't in the skins folder. A file that doesn't exist is still returned. */
    public File find(String path) {
        String p = path.replace('/', '\\');
        boolean kept = Text.starts(p, 0, CACHE);
        if (!kept && !Text.starts(p, 0, ROOT)) return null;
        File f = kept ? cache : dir;
        if (f == null) return null;
        // ".." goes up as on Windows, but never out of the skins folder
        java.util.ArrayList<String> parts = new java.util.ArrayList<>();
        for (String part : p.substring((kept ? CACHE : ROOT).length()).split("\\\\+")) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (!part.equals("..")) parts.add(part); else if (parts.isEmpty()) return null; else parts.remove(parts.size() - 1);
        }
        for (String part : parts) {
            if (f == dir && only != null && !part.equalsIgnoreCase(only)) return null;
            File next = new File(f, part);
            if (!next.exists()) {
                String[] all = f.list();
                if (all != null) for (String n : all) if (n.equalsIgnoreCase(part)) { next = new File(f, n); break; }
            }
            f = next;
        }
        return f;
    }
}
