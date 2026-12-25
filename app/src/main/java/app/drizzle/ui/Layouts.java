// Drizzle, GPL v2. Follows Rainmeter's layouts (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.ui;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.drizzle.engine.Ini;
import app.drizzle.engine.Text;

/**
 * Which skins are loaded, where and how big, under a name. Each layout is a folder with a Rainmeter.ini in Rainmeter's own format,
 * so the layouts in .rmskin packages work too. Loading one keeps what was there before as @Backup.
 */
public final class Layouts {
    public static final String BACKUP = "@Backup", WIDGET = "@Widget ";
    public final File dir;
    /** What was there before the last one, which each widget keeps for itself. */
    final String backup;
    private final Desktop desk;

    Layouts(Desktop desk, File dir, String backup) { this.desk = desk; this.dir = dir; this.backup = backup; dir.mkdirs(); }

    public List<String> names() {
        List<String> l = new ArrayList<>();
        String[] all = dir.list();
        if (all != null) for (String n : all) if (file(n).isFile() && !n.equalsIgnoreCase(BACKUP) && !n.startsWith(WIDGET)) l.add(n);
        l.sort(String.CASE_INSENSITIVE_ORDER);
        return l;
    }

    public boolean hasBackup() { return file(backup).isFile(); }

    private File file(String name) { return new File(new File(dir, name), "Rainmeter.ini"); }

    /** What is wrong with a name, or null. */
    public static String wrong(String name) {
        if (name.isEmpty()) return "A layout needs a name";
        if (name.startsWith("@") || name.startsWith(".") || name.length() > 80 || name.matches(".*[\\\\/:*?\"<>|\\p{Cntrl}].*")) return "This name can't be used";
        return null;
    }

    public void save(String name, boolean withBackground) throws IOException {
        StringBuilder b = new StringBuilder("[Rainmeter]\r\n\r\n");
        int order = 0;
        for (Desktop.Placed p : desk.placed) {
            List<String> v = desk.variants(p.id());
            int at = p.file.isEmpty() ? p.variant : 0;
            for (int i = 0; i < v.size(); i++) if (v.get(i).equalsIgnoreCase(p.file)) at = i + 1;
            b.append('[').append(p.config).append("]\r\nActive=").append(Math.max(1, at)).append(at == 0 ? "\r\nFile=" + p.file : "").append(p.folder == null ? "" : "\r\nFolder=" + p.folder).append("\r\nWindowX=").append(Math.round(p.x * desk.width)).append("\r\nWindowY=").append(Math.round(p.y * desk.height))
                    .append("\r\nZoom=").append(Math.round(p.zoom)).append("\r\nLoadOrder=").append(order++).append("\r\n\r\n");
        }
        // Rainmeter passes over sections it doesn't know
        b.append("[Drizzle]\r\nWidth=").append(desk.width).append("\r\nHeight=").append(desk.height).append("\r\n").append(desk.isWidget() ? "Widget=1\r\n" : "");
        if (!desk.places().isEmpty()) b.append("Places=").append(desk.places()).append("\r\n");
        if (withBackground) b.append("Background=").append(desk.background.json()).append("\r\n");
        File f = file(name);
        if (!f.getParentFile().isDirectory() && !f.getParentFile().mkdirs()) throw new IOException("Can't save " + name);
        Ini.save(f, ("\uFEFF" + b).getBytes(StandardCharsets.UTF_16LE));
    }

    /** A new layout without skins, loaded right away. The background stays. */
    public void empty(String name) throws IOException {
        File f = file(name);
        if (!f.getParentFile().isDirectory() && !f.getParentFile().mkdirs()) throw new IOException("Can't save " + name);
        Ini.save(f, ("\uFEFF[Rainmeter]\r\n\r\n[Drizzle]\r\nWidth=" + desk.width + "\r\nHeight=" + desk.height + "\r\n" + (desk.isWidget() ? "Widget=1\r\n" : "")).getBytes(StandardCharsets.UTF_16LE));
        load(name);
    }

    /** What is in a layout, without loading it. */
    public static final class Look {
        /** Made in a widget. */
        public boolean widget;
        /** Of the screen or the widget it was made for, 0 when it doesn't say. */
        public int width, height;
        /** Its skins, by the names a user knows. */
        public final List<String> skins = new ArrayList<>();
        /** The suites they are in, each with the skin it was found by. */
        final Map<String, Desktop.Placed> suites = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        public String about() { return (width > 0 ? width + " × " + height : "") + (skins.isEmpty() ? "" : (width > 0 ? ", " : "") + String.join(", ", skins)); }
    }

    public Look look(String name) {
        Look l = new Look();
        String[] now = {""};
        Map<String, Map<String, String>> all = new java.util.LinkedHashMap<>();
        try { Ini.parse(Ini.decode(Ini.bytes(file(name))).text, new Ini.Visitor() {
            @Override public void section(String n) { all.putIfAbsent(now[0] = n, new TreeMap<>(String.CASE_INSENSITIVE_ORDER)); }
            @Override public void option(String k, String v) { if (all.containsKey(now[0])) all.get(now[0]).putIfAbsent(k, v); }
        }); } catch (IOException e) { return l; }
        for (Map.Entry<String, Map<String, String>> e : all.entrySet()) {
            Map<String, String> o = e.getValue();
            if (e.getKey().equalsIgnoreCase("Drizzle")) { l.width = number(o, "Width"); l.height = number(o, "Height"); l.widget = number(o, "Widget") > 0; }
            else if (!e.getKey().equalsIgnoreCase("Rainmeter") && number(o, "Active") > 0) {
                l.skins.add(e.getKey().substring(e.getKey().lastIndexOf('\\') + 1));
                Desktop.Placed p = new Desktop.Placed(e.getKey(), o.getOrDefault("File", ""), o.get("Folder"), 0, 0);
                p.variant = number(o, "Active");
                l.suites.putIfAbsent(Desktop.suite(e.getKey()), p);
            }
        }
        return l;
    }

    /**
     * Writes a layout into a package for another phone, or for Rainmeter. The folders and pictures of this phone mean nothing there, so
     * they stay out. withSkins: all files of the suites it uses go in too.
     */
    public void export(String name, boolean withSkins, File to) throws IOException {
        String text = Ini.decode(Ini.bytes(file(name))).text.replaceAll("(?m)^Folder=.*(\\R|$)", "");
        Matcher m = Pattern.compile("(?m)^Background=(.*)(\\R|$)").matcher(text);
        if (m.find() && m.group(1).matches(".*\"kind\":\"(picture|folder)\".*")) text = m.replaceAll("");
        Map<String, File> suites = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (withSkins) for (Map.Entry<String, Desktop.Placed> e : look(name).suites.entrySet()) {
            desk.find(e.getValue());
            File f = e.getValue().in == null ? null : e.getValue().in.find(app.drizzle.engine.Files.ROOT + e.getKey());
            if (f == null || !f.isDirectory()) throw new IOException(e.getKey() + " isn't here, so it can't go along");
            suites.put(f.getName(), f);
        }
        app.drizzle.engine.Package.write(to, name, ("\uFEFF" + text).getBytes(StandardCharsets.UTF_16LE), suites);
    }

    public void load(String name) throws IOException { load(name, false); }

    /** fit: in a widget of another size than the layout is for, the skins get bigger or smaller with it. Else they keep their size and place. */
    public void load(String name, boolean fit) throws IOException {
        File f = null;
        String[] all = dir.list();
        if (all != null) for (String n : all) if (n.equalsIgnoreCase(name)) f = file(n);
        if (f == null || !f.isFile()) throw new IOException("There is no layout named " + name);
        String text = Ini.decode(Ini.bytes(f)).text;
        if (!name.equalsIgnoreCase(backup)) save(backup, true);
        read(text, fit);
    }

    private void read(String text, boolean fit) {
        // the same skin from two folders has two sections, which differ in Folder
        List<Map.Entry<String, Map<String, String>>> order = new ArrayList<>();
        Ini.parse(text, new Ini.Visitor() {
            @Override public void section(String n) { order.add(Map.entry(n, new TreeMap<>(String.CASE_INSENSITIVE_ORDER))); }
            @Override public void option(String k, String v) { if (!order.isEmpty()) order.get(order.size() - 1).getValue().putIfAbsent(k, v); }
        });
        Set<String> seen = new LinkedHashSet<>();
        order.removeIf(e -> !seen.add(Text.low(Desktop.id(e.getKey(), e.getValue().get("Folder")))));
        Map<String, String> found = null;
        for (Map.Entry<String, Map<String, String>> e : order) if (e.getKey().equalsIgnoreCase("Drizzle") && found == null) found = e.getValue();
        Map<String, String> own = found;
        order.removeIf(e -> e.getKey().equalsIgnoreCase("Rainmeter") || e.getValue() == own);
        int w = own == null ? 0 : number(own, "Width"), h = own == null ? 0 : number(own, "Height");

        order.removeIf(e -> number(e.getValue(), "Active") <= 0);
        order.sort((a, b) -> number(a.getValue(), "LoadOrder") - number(b.getValue(), "LoadOrder"));

        for (Desktop.Placed p : new ArrayList<>(desk.placed)) if (p.skin != null) p.skin.close();
        desk.placed.clear();
        for (Map.Entry<String, Map<String, String>> e : order) {
            Map<String, String> o = e.getValue();
            Desktop.Placed p = new Desktop.Placed(e.getKey(), o.getOrDefault("File", ""), o.get("Folder"), 0, 0);
            p.variant = number(o, "Active");
            desk.find(p);
            float zoom = number(o, "Zoom"), suite = desk.suiteZoom(p.id());
            p.zoom = zoom > 0 ? Desktop.limit(zoom) : suite > 0 ? suite : 100;
            if (zoom > 0 && suite == 0) desk.setSuiteZoom(p.id(), zoom);
            desk.start(p);
            // this app knows the screen the places are for; Windows' pixels stay as they are, but on the screen
            p.x = position(o.getOrDefault("WindowX", "0"), w > 0 ? w : desk.width);
            p.y = position(o.getOrDefault("WindowY", "0"), h > 0 ? h : desk.height);
            if (w <= 0) {
                p.x = Math.max(0, Math.min(p.x, 1 - p.shownWidth() / desk.width));
                p.y = Math.max(0, Math.min(p.y, 1 - p.shownHeight() / desk.height));
            }
            desk.placed.add(p);
        }
        if (own != null && own.containsKey("Background")) { desk.background.read(own.get("Background")); desk.background.save(); }
        desk.loaded(w > 0 ? w : desk.width, h > 0 ? h : desk.height, own == null ? "" : own.getOrDefault("Places", ""), fit);
        desk.planDraw();
        desk.wake();
    }

    private static int number(Map<String, String> o, String key) { return Text.whole(o.getOrDefault(key, ""), 0); }

    /** "100", "50%", "20R" (from the right or bottom edge) and "100@2" (on another monitor), as a part of the screen. */
    static float position(String s, float screen) {
        String u = s.trim().toUpperCase(Locale.ROOT);
        int monitor = u.indexOf('@');
        if (monitor >= 0) u = u.substring(0, monitor);
        float v = (float) Text.number(u, 0);
        if (u.contains("%")) v = v * screen / 100;
        if (u.contains("R") || u.contains("B")) v = screen - v;
        return v / screen;
    }

    public void delete(String name) {
        File d = new File(dir, name);
        File[] all = d.listFiles();
        if (all != null) for (File f : all) f.delete();
        d.delete();
    }

    public void rename(String from, String to) throws IOException {
        File t = new File(dir, to);
        if (t.exists() && !from.equalsIgnoreCase(to)) throw new IOException("There is a layout with this name already");
        if (!new File(dir, from).renameTo(t)) throw new IOException("Can't rename " + from);
    }

    /** Pictures a layout still needs. */
    public Set<String> pictures() {
        Set<String> used = new LinkedHashSet<>();
        String[] all = dir.list();
        if (all != null) for (String n : all) if (file(n).isFile()) try {
            Matcher m = Pattern.compile("(?m)^Background=.*\"pictures\":\\[([^\\]]*)\\]").matcher(Ini.decode(Ini.bytes(file(n))).text);
            if (m.find()) for (String s : m.group(1).split(",")) used.add(s.replaceAll("[\" ]", ""));
        } catch (IOException e) { /* nothing to keep for it */ }
        return used;
    }
}
