// Drizzle, GPL v2. Follows Rainmeter's skin installer, DialogInstall (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * A .rmskin package, an old Rainstaller .zip, or a plain .zip with skin folders. Only skins, layouts and fonts are taken
 * from it. Plugins are Windows programs: they are named, never written to the phone, and nothing is run.
 */
public final class Package implements Closeable {
    private static final int FOOTER = 16, MOST_FILES = 20000;
    private static final long MOST_BYTES = 600_000_000L;
    private enum Kind { NEW, OLD, PLAIN }

    public String name = "", author = "", version = "", loadLayout = "";
    public final List<String> loadSkins = new ArrayList<>(), keepVariables = new ArrayList<>();
    /** What is in it. Take a name out to leave that part uninstalled. */
    public final Set<String> skins = new TreeSet<>(String.CASE_INSENSITIVE_ORDER), layouts = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    public final Set<String> plugins = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    public boolean merge;
    /** The picture from the installer's top, or null. */
    public byte[] header;

    private final ZipFile zip;
    private Kind kind = Kind.PLAIN;
    private String root = "";
    private boolean backupPackage;

    /** The file is a private copy: a package's footer is cut off, so that it's a plain zip. */
    public Package(File f) throws IOException {
        boolean packaged = cutFooter(f);
        try { zip = new ZipFile(f, Charset.forName("windows-1252")); }
        catch (IOException | IllegalArgumentException e) { throw new IOException("This isn't a skin package"); }
        try { read(packaged); } catch (IOException | RuntimeException e) { zip.close(); throw e instanceof IOException ? (IOException) e : new IOException("This package is damaged"); }
    }

    /** Whether skins of the same name make way, or get the package's files added. */
    public boolean replaces() { return kind != Kind.PLAIN && !merge; }

    @Override public void close() throws IOException { zip.close(); }

    /**
     * Writes a .rmskin that Rainmeter's installer and Drizzle take: a layout, and the suites it needs or none.
     * suites: the folder of each by its name, which the layout's skins begin with.
     */
    public static void write(File to, String layout, byte[] ini, java.util.Map<String, File> suites) throws IOException {
        java.util.Map<String, File> files = new java.util.LinkedHashMap<>();
        for (java.util.Map.Entry<String, File> s : suites.entrySet()) files.put("Skins/" + s.getKey(), s.getValue());
        write(to, "Name=" + layout + "\r\nAuthor=\r\nVersion=1.0\r\nLoadType=Layout\r\nLoad=" + layout + "\r\n", java.util.Map.of("Layouts/" + layout + "/Rainmeter.ini", ini), files);
    }

    /**
     * Writes one skin with all it needs, or its whole suite. A single one is added to what the other side has of the suite, a whole
     * suite takes the place of the old one.
     */
    public static void write(File to, Skin s, boolean whole) throws IOException {
        java.util.Map<String, File> all = new java.util.LinkedHashMap<>();
        File root = s.files.dir, own = s.files.find(Files.ROOT + s.config), suite = s.files.find(Files.ROOT + s.root());
        whole |= own.equals(suite);
        all.put(at(root, whole ? suite : own), whole ? suite : own);
        File shared = s.files.find(Files.ROOT + s.root() + "\\@Resources");
        if (!whole && shared.isDirectory()) all.put(at(root, shared), shared);
        List<File> more = new ArrayList<>(s.includes());
        // the pictures next to one it shows are most likely those it shows at other times
        for (File f : s.touched()) if (f.isFile()) { File[] beside = f.getParentFile().listFiles(); if (beside != null) for (File b : beside) if (b.isFile()) more.add(b); }
        for (File f : more) {
            String p = at(root, f);
            if (p == null || p.indexOf('/', 6) < 0) continue;
            boolean there = false;
            for (String k : all.keySet()) there |= p.equalsIgnoreCase(k) || Text.starts(p, 0, k + "/");
            if (!there) all.put(p, f);
        }
        String name = whole ? suite.getName() : own.getName(), version = line(s.about("Version"));
        write(to, "Name=" + name + "\r\nAuthor=" + line(s.about("Author")) + "\r\nVersion=" + (version.isEmpty() ? "1.0" : version) + "\r\nLoadType=Skin\r\nLoad=" + s.config + "\\" + s.file + "\r\n"
                + (whole ? "" : "MergeSkins=1\r\n"), java.util.Map.of(), all);
    }
    private static String line(String s) { return s.replaceAll("[\\r\\n]+", " ").trim(); }
    private static String at(File root, File f) {
        String r = root.getPath() + File.separator;
        return f.getPath().startsWith(r) ? "Skins/" + f.getPath().substring(r.length()).replace(File.separatorChar, '/') : null;
    }

    private static void write(File to, String options, java.util.Map<String, byte[]> texts, java.util.Map<String, File> files) throws IOException {
        long[] left = {MOST_BYTES, MOST_FILES};
        try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(to)))) {
            put(z, "RMSKIN.ini", new java.io.ByteArrayInputStream(("\uFEFF[rmskin]\r\n" + options).getBytes(java.nio.charset.StandardCharsets.UTF_16LE)), left);
            for (java.util.Map.Entry<String, byte[]> t : texts.entrySet()) put(z, t.getKey(), new java.io.ByteArrayInputStream(t.getValue()), left);
            for (java.util.Map.Entry<String, File> f : files.entrySet()) all(z, f.getKey(), f.getValue(), left, 0);
        }
        long size = to.length();
        try (RandomAccessFile r = new RandomAccessFile(to, "rw")) {
            r.seek(size);
            r.writeLong(Long.reverseBytes(size));
            r.writeByte(0);
            r.write("RMSKIN\0".getBytes("US-ASCII"));
        }
    }

    private static void all(java.util.zip.ZipOutputStream z, String name, File f, long[] left, int depth) throws IOException {
        if (java.nio.file.Files.isSymbolicLink(f.toPath()) || depth > 30) return;
        File[] in = f.listFiles();
        if (in != null) { for (File x : in) all(z, name + "/" + x.getName(), x, left, depth + 1); return; }
        if (f.isFile()) try (InputStream i = new java.io.FileInputStream(f)) { put(z, name, i, left); }
    }

    private static void put(java.util.zip.ZipOutputStream z, String name, InputStream in, long[] left) throws IOException {
        if (--left[1] < 0) throw new IOException("There are too many files in these skins");
        z.putNextEntry(new ZipEntry(name));
        byte[] b = new byte[65536];
        for (int n; (n = in.read(b)) > 0; z.write(b, 0, n)) if ((left[0] -= n) < 0) throw new IOException("These skins are too big");
        z.closeEntry();
    }

    /** The last 16 bytes of a .rmskin: its size, flags, and RMSKIN. */
    private boolean cutFooter(File f) throws IOException {
        try (RandomAccessFile r = new RandomAccessFile(f, "rw")) {
            long size = r.length() - FOOTER;
            if (size < 22) return false;
            r.seek(size);
            long told = Long.reverseBytes(r.readLong());
            int flags = r.readUnsignedByte();
            byte[] key = new byte[7];
            r.readFully(key);
            if (!new String(key, 0, 6, "US-ASCII").equals("RMSKIN")) return false;
            // the size is counted without the footer's 16 bytes, or with them by some packagers
            if (told != size && told != size + FOOTER) throw new IOException("This package isn't complete");
            backupPackage = flags != 0 && (flags & 1) == 0;
            r.setLength(size);
            return true;
        }
    }

    private static String path(ZipEntry e) { return e.getName().replace('\\', '/').replaceAll("/{2,}", "/"); }

    private void read(boolean packaged) throws IOException {
        List<String> files = new ArrayList<>();
        ZipEntry options = null;
        for (Enumeration<? extends ZipEntry> all = zip.entries(); all.hasMoreElements(); ) {
            ZipEntry e = all.nextElement();
            if (files.size() > MOST_FILES) throw new IOException("There are too many files in this package");
            String p = path(e);
            if (e.isDirectory() || p.endsWith("/")) continue;
            files.add(p);
            if (options == null && p.equalsIgnoreCase("RMSKIN.ini")) { options = e; kind = Kind.NEW; }
            else if (options == null && !packaged && p.substring(p.lastIndexOf('/') + 1).equalsIgnoreCase("Rainstaller.cfg")) { options = e; kind = Kind.OLD; root = p.substring(0, p.lastIndexOf('/') + 1); }
        }
        if (packaged && options == null) throw new IOException("This package has no RMSKIN.ini");
        if (options != null) readOptions(Ini.decode(bytes(options)).text);

        for (String p : files) {
            if (kind == Kind.PLAIN) {
                String s = plain(p);
                int i = s.indexOf('/');
                if (i > 0 && !ignored(s.substring(0, i))) skins.add(s.substring(0, i));
                continue;
            }
            if (!p.startsWith(root)) continue;
            String[] w = p.substring(root.length()).split("/", 3);
            if (w.length == 1) {
                if (w[0].equalsIgnoreCase(kind == Kind.NEW ? "RMSKIN.bmp" : "Rainstaller.bmp") && zip.getEntry(entryName(p)) != null) header = bytes(zip.getEntry(entryName(p)));
                continue;
            }
            if (w.length < 3) continue;
            if (w[0].equalsIgnoreCase("Skins") && !ignored(w[1])) skins.add(w[1]);
            else if (isLayout(w) && !ignored(w[1])) layouts.add(w[1]);
            else if (w[0].equalsIgnoreCase("Plugins") && Text.low(w[2]).endsWith(".dll") && w[2].indexOf('/') < 0) plugins.add(w[2].substring(0, w[2].length() - 4));
        }
        if (skins.isEmpty() && layouts.isEmpty()) throw new IOException("There are no skins in this file");
    }

    /** ZipFile only finds the exact name. */
    private String entryName(String path) {
        for (Enumeration<? extends ZipEntry> all = zip.entries(); all.hasMoreElements(); ) { ZipEntry e = all.nextElement(); if (path(e).equals(path)) return e.getName(); }
        return path;
    }

    private static String plain(String p) { return Text.starts(p, 0, "Skins/") ? p.substring(6) : p; }
    private boolean isLayout(String[] w) { return w[0].equalsIgnoreCase(kind == Kind.NEW ? "Layouts" : "Themes") && Text.low(w[2]).endsWith(kind == Kind.NEW ? ".ini" : ".thm") && w[2].indexOf('/') < 0; }
    private static boolean ignored(String n) { return n.equalsIgnoreCase("Backup") || n.equalsIgnoreCase("@Backup") || n.equalsIgnoreCase("@Vault") || n.equals("__MACOSX"); }

    private void readOptions(String text) {
        boolean neu = kind == Kind.NEW;
        String[] now = {""}, load = {"", ""};
        Ini.parse(text, new Ini.Visitor() {
            @Override public void section(String n) { now[0] = n; }
            @Override public void option(String k, String v) {
                if (!now[0].equalsIgnoreCase(neu ? "rmskin" : "Rainstaller")) return;
                switch (Text.low(k)) {
                    case "name": name = v; break;
                    case "author": author = v; break;
                    case "version": version = v; break;
                    case "mergeskins": case "merge": merge = Text.whole(v, 0) != 0; break;
                    case "variablefiles": case "keepvar": for (String f : v.split("\\|")) if (!f.trim().isEmpty()) keepVariables.add(f.trim()); break;
                    case "loadtype": case "launchtype": load[0] = v; break;
                    case "load": case "launchcommand": load[1] = v;
                }
            }
        });
        if (load[0].isEmpty() || load[1].isEmpty()) return;
        if (load[0].equalsIgnoreCase(neu ? "Skin" : "Load")) for (String s : neu ? new String[]{load[1]} : load[1].split("\\|")) loadSkins.add(s.trim().replace('/', '\\'));
        else loadLayout = load[1];
    }

    /** "966 × 900" when the layout it loads was made in a widget of Drizzle, else "". */
    public String layoutSize() {
        ZipEntry e = loadLayout.isEmpty() ? null : zip.getEntry(entryName("Layouts/" + loadLayout + "/Rainmeter.ini"));
        String[] now = {""}, size = {"", "", ""};
        if (e != null) try { Ini.parse(Ini.decode(bytes(e)).text, new Ini.Visitor() {
            @Override public void section(String n) { now[0] = n; }
            @Override public void option(String k, String v) { if (now[0].equalsIgnoreCase("Drizzle")) { int i = List.of("width", "height", "widget").indexOf(Text.low(k)); if (i >= 0) size[i] = v; } }
        }); } catch (IOException x) { return ""; }
        return size[2].equals("1") ? size[0] + " × " + size[1] : "";
    }

    private byte[] bytes(ZipEntry e) throws IOException {
        if (e.getSize() > 50_000_000) throw new IOException("A file in this package is too big");
        try (InputStream in = zip.getInputStream(e)) { return Ini.bytes(in); }
    }

    // ---- installing

    /** Writes the chosen parts. Skins that are there already go to @Backup first, unless the package adds to them. */
    public void install(File skinsDir, File layoutsDir) throws IOException {
        // every path is checked before the first file is written
        listed.clear();
        for (Enumeration<? extends ZipEntry> all = zip.entries(); all.hasMoreElements(); ) target(all.nextElement(), skinsDir, layoutsDir);
        listed.clear();

        File backup = new File(skinsDir, "@Backup");
        boolean replace = replaces();
        List<File[]> moved = new ArrayList<>();
        if (replace || backupPackage) for (String s : skins) {
            File old = existing(skinsDir, s);
            if (old == null) continue;
            if (backupPackage) { delete(old); continue; }
            File to = new File(backup, old.getName());
            delete(to);
            backup.mkdirs();
            if (!old.renameTo(to)) throw new IOException("Can't move " + s + " to @Backup");
            moved.add(new File[]{old, to});
        }

        listed.clear();
        try { write(skinsDir, layoutsDir); }
        catch (IOException e) {      // back to how it was
            for (File[] m : moved) { delete(m[0]); m[1].renameTo(m[0]); }
            throw e;
        }
        if (replace) for (String f : keepVariables) keep(skinsDir, backup, f);
    }

    private void write(File skinsDir, File layoutsDir) throws IOException {
        long left = MOST_BYTES;
        for (Enumeration<? extends ZipEntry> all = zip.entries(); all.hasMoreElements(); ) {
            ZipEntry e = all.nextElement();
            List<File> to = target(e, skinsDir, layoutsDir);
            if (to.isEmpty()) continue;
            File first = to.get(0);
            first.getParentFile().mkdirs();
            File tmp = new File(first.getPath() + ".tmp");
            try (InputStream in = zip.getInputStream(e); java.io.OutputStream out = new java.io.FileOutputStream(tmp)) {
                byte[] b = new byte[65536];
                for (int n; (n = in.read(b)) > 0; ) {
                    if ((left -= n) < 0) throw new IOException("This package is too big");
                    out.write(b, 0, n);
                }
            } catch (IOException x) { tmp.delete(); throw x; }
            if (!tmp.renameTo(first)) { tmp.delete(); throw new IOException("Can't write " + first.getName()); }
            for (int i = 1; i < to.size(); i++) { to.get(i).getParentFile().mkdirs(); Ini.save(to.get(i), Ini.bytes(first)); }
        }
    }

    /** What was in each folder before installing, by lower-case name. */
    private final java.util.Map<File, java.util.Map<String, String>> listed = new java.util.HashMap<>();

    /** Windows doesn't tell @Resources from @RESOURCES. */
    private File existing(File dir, String name) {
        java.util.Map<String, String> m = listed.computeIfAbsent(dir, k -> {
            java.util.Map<String, String> x = new java.util.HashMap<>();
            String[] all = dir.list();
            if (all != null) for (String n : all) x.put(Text.low(n), n);
            return x;
        });
        String real = m.get(Text.low(name));
        return real == null ? null : new File(dir, real);
    }

    /** Where a file of the package goes; nowhere for all that isn't a skin, a layout or an old package's font. */
    private List<File> target(ZipEntry e, File skinsDir, File layoutsDir) throws IOException {
        List<File> out = new ArrayList<>();
        String p = path(e);
        if (e.isDirectory() || p.endsWith("/")) return out;
        if (kind == Kind.PLAIN) {
            String s = plain(p);
            int i = s.indexOf('/');
            if (i > 0 && skins.contains(s.substring(0, i))) out.add(inside(skinsDir, s));
            return out;
        }
        if (!p.startsWith(root)) return out;
        String[] w = p.substring(root.length()).split("/", 3);
        if (w.length == 3 && w[0].equalsIgnoreCase("Skins") && skins.contains(w[1])) out.add(inside(skinsDir, w[1] + "/" + w[2]));
        else if (w.length == 3 && isLayout(w) && layouts.contains(w[1])) out.add(inside(layoutsDir, w[1] + "/" + w[2].replaceFirst("(?i)\\.thm$", ".ini")));
        else if (w.length == 2 && kind == Kind.OLD && w[0].equalsIgnoreCase("Fonts") && Text.low(w[1]).endsWith(".ttf")) for (String s : skins) out.add(inside(skinsDir, s + "/@Resources/Fonts/" + w[1]));
        return out;
    }

    /** A package can name any path. Only those inside the folder are written. */
    private File inside(File dir, String path) throws IOException {
        File f = dir;
        for (String part : path.split("/")) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..") || part.indexOf(':') >= 0 || part.indexOf('\0') >= 0) throw new IOException("Bad path in the package: " + path);
            File there = existing(f, part);
            if (there == null) { there = new File(f, part); listed.get(f).put(Text.low(part), part); }
            f = there;
        }
        if (!f.getCanonicalPath().startsWith(dir.getCanonicalPath() + File.separator)) throw new IOException("Bad path in the package: " + path);
        return f;
    }

    static void delete(File f) {
        if (!java.nio.file.Files.isSymbolicLink(f.toPath())) { File[] all = f.listFiles(); if (all != null) for (File x : all) delete(x); }
        f.delete();
    }

    /** The values of the person's [Variables] go into the new version of the file. */
    private static void keep(File skinsDir, File backup, String path) {
        try {
            File from = new Files(backup).find(Files.ROOT + path), to = new Files(skinsDir).find(Files.ROOT + path);
            if (from == null || to == null || !from.isFile() || !to.isFile()) return;
            java.util.Map<String, String> old = variables(from), neu = variables(to);
            Ini.Doc d = Ini.decode(Ini.bytes(to));
            boolean any = false;
            for (java.util.Map.Entry<String, String> e : old.entrySet()) if (neu.containsKey(e.getKey()) && !neu.get(e.getKey()).equals(e.getValue())) { d.text = Ini.set(d.text, "Variables", e.getKey(), e.getValue()); any = true; }
            if (any) Ini.save(to, Ini.encode(d));
        } catch (IOException e) { /* the new file stays as it came */ }
    }

    private static java.util.Map<String, String> variables(File f) throws IOException {
        java.util.Map<String, String> m = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        boolean[] in = {false};
        Ini.parse(Ini.decode(Ini.bytes(f)).text, new Ini.Visitor() {
            @Override public void section(String n) { in[0] = n.equalsIgnoreCase("Variables"); }
            @Override public void option(String k, String v) { if (in[0]) m.putIfAbsent(k, v); }
        });
        return m;
    }
}
