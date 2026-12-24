// Drizzle, GPL v2.
package app.drizzle.engine;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * A folder whose fonts count as installed, like C:\Windows\Fonts. What is in its files is read once and kept in an index,
 * so later only files that are new or changed are read.
 */
public final class FontFolder {
    private static final int VERSION = 1, MOST = 10000;

    private static final class Item { String path; long size, time; List<FontFile.Face> faces = new ArrayList<>(); }

    public final File dir;
    /** False while the folder can't be read, like on a card that is out. */
    public final boolean readable;
    private final List<Item> items = new ArrayList<>();
    /** Files Android can't use as fonts, like Windows' old .fon ones. */
    public final TreeSet<String> others = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

    private FontFolder(File dir, boolean readable) { this.dir = dir; this.readable = readable; }

    List<FontFile.Face> faces() { List<FontFile.Face> l = new ArrayList<>(); for (Item i : items) l.addAll(i.faces); return l; }
    public int files() { int n = 0; for (Item i : items) if (!i.faces.isEmpty()) n++; return n; }
    public int families() { TreeSet<String> s = new TreeSet<>(); for (Item i : items) for (FontFile.Face f : i.faces) s.add(Text.low(f.group)); return s.size(); }

    /** The folder as it was last time, at once; null when there is no index of it. */
    public static FontFolder known(File dir, File index) {
        if (dir.list() == null) return new FontFolder(dir, false);
        try (DataInputStream i = new DataInputStream(new BufferedInputStream(new FileInputStream(index), 1 << 16))) {
            if (i.readInt() != VERSION || !i.readUTF().equals(dir.getPath())) return null;
            FontFolder f = new FontFolder(dir, true);
            for (int n = i.readInt(); n > 0; n--) {
                Item x = new Item();
                x.path = i.readUTF();
                x.size = i.readLong();
                x.time = i.readLong();
                File file = new File(dir, x.path);
                for (int k = i.readInt(); k > 0; k--) x.faces.add(FontFile.Face.read(i, file));
                f.items.add(x);
                if (x.faces.isEmpty()) f.others.add(x.path);
            }
            return f;
        } catch (IOException | RuntimeException e) { return null; }
    }

    /** The folder as it is now. Gives back before itself when nothing changed. Takes a while the first time, so not for the main thread. */
    public static FontFolder read(File dir, File index, FontFolder before) {
        List<Item> now = new ArrayList<>();
        boolean readable = list(dir, "", 0, now);
        if (before != null && (!before.dir.equals(dir))) before = null;
        if (before != null && before.readable == readable && before.items.size() == now.size()) {
            boolean same = true;
            for (int i = 0; i < now.size() && same; i++) same = same(now.get(i), before.items.get(i));
            if (same) return before;
        }
        FontFolder f = new FontFolder(dir, readable);
        if (!readable) return f;
        FontFolder from = before != null && before.readable ? before : known(dir, index);
        Map<String, Item> old = new HashMap<>();
        if (from != null) for (Item i : from.items) old.put(i.path, i);
        for (Item i : now) {
            Item o = old.get(i.path);
            if (o != null && same(o, i)) i = o;
            else i.faces = FontFile.read(new File(dir, i.path));
            f.items.add(i);
            if (i.faces.isEmpty()) f.others.add(i.path);
        }
        f.save(index);
        return f;
    }

    private static boolean same(Item a, Item b) { return a.path.equals(b.path) && a.size == b.size && a.time == b.time; }

    private static boolean list(File dir, String at, int depth, List<Item> out) {
        File[] all = dir.listFiles();
        if (all == null) return false;
        java.util.Arrays.sort(all);
        for (File f : all) {
            if (out.size() >= MOST) break;
            String n = f.getName(), l = Text.low(n);
            if (n.startsWith(".")) continue;
            if (l.matches(".*\\.(ttf|otf|ttc|otc|fon|pfb)")) { Item i = new Item(); i.path = at + n; i.size = f.length(); i.time = f.lastModified(); out.add(i); }
            else if (depth < 3 && f.isDirectory()) list(f, at + n + "/", depth + 1, out);
        }
        return true;
    }

    private void save(File index) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (DataOutputStream o = new DataOutputStream(b)) {
            o.writeInt(VERSION);
            o.writeUTF(dir.getPath());
            o.writeInt(items.size());
            for (Item i : items) {
                o.writeUTF(i.path);
                o.writeLong(i.size);
                o.writeLong(i.time);
                o.writeInt(i.faces.size());
                for (FontFile.Face f : i.faces) f.write(o);
            }
            o.flush();
            Ini.save(index, b.toByteArray());
        } catch (IOException e) { index.delete(); }     // it is read again next time
    }
}
