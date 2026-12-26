// Drizzle, GPL v2.
package app.drizzle.engine;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What a .ttf, .otf or .ttc file says about the fonts in it, read without loading them. */
final class FontFile {
    private FontFile() {}

    /** One font, or one named style of a variable font. */
    static final class Face {
        File file;
        /** width is 1 to 9 with 5 for normal, as in the file. */
        int index, weight = 400, width = 5;
        boolean italic;
        /** The family as GDI knows it, like "Segoe UI Light", and as DirectWrite does, like "Segoe UI". */
        String family = "", group = "";
        /** All names it is found by, in small letters. */
        Set<String> names = new LinkedHashSet<>();
        /** A variable font's axes: least, usual and most. */
        Map<String, float[]> axes = Map.of();
        /** Where on its axes a named style is; null for the font itself. */
        Map<String, Float> at;

        private float[] weights() { return axes.get("wght"); }
        int lightest() { float[] w = weights(); return w == null ? weight : (int) w[0]; }
        int boldest() { float[] w = weights(); return w == null ? weight : (int) w[2]; }

        void write(DataOutput o) throws IOException {
            o.writeInt(index);
            o.writeInt(weight);
            o.writeInt(width);
            o.writeBoolean(italic);
            o.writeUTF(family);
            o.writeUTF(group);
            o.writeInt(names.size());
            for (String n : names) o.writeUTF(n);
            o.writeInt(axes.size());
            for (Map.Entry<String, float[]> e : axes.entrySet()) { o.writeUTF(e.getKey()); for (float f : e.getValue()) o.writeFloat(f); }
            o.writeInt(at == null ? -1 : at.size());
            if (at != null) for (Map.Entry<String, Float> e : at.entrySet()) { o.writeUTF(e.getKey()); o.writeFloat(e.getValue()); }
        }

        static Face read(DataInput i, File file) throws IOException {
            Face f = new Face();
            f.file = file;
            f.index = i.readInt();
            f.weight = i.readInt();
            f.width = i.readInt();
            f.italic = i.readBoolean();
            f.family = i.readUTF();
            f.group = i.readUTF();
            for (int n = i.readInt(); n > 0; n--) f.names.add(i.readUTF());
            int n = i.readInt();
            if (n > 0) f.axes = new LinkedHashMap<>();
            for (; n > 0; n--) f.axes.put(i.readUTF(), new float[]{i.readFloat(), i.readFloat(), i.readFloat()});
            n = i.readInt();
            if (n >= 0) f.at = new LinkedHashMap<>();
            for (; n > 0; n--) f.at.put(i.readUTF(), i.readFloat());
            return f;
        }
    }

    static boolean isCollection(File file) { try (RandomAccessFile r = new RandomAccessFile(file, "r")) { return r.readInt() == 0x74746366; } catch (IOException e) { return false; } }
    static boolean isCff(File file) { try (RandomAccessFile r = new RandomAccessFile(file, "r")) { return r.readInt() == 0x4F54544F; } catch (IOException e) { return false; } }

    /** Whether a font says that it has the letters A to Z. */
    static boolean latin(Face f) {
        try (RandomAccessFile r = new RandomAccessFile(f.file, "r")) {
            long start = 0;
            if (r.readInt() == 0x74746366) { r.seek(12 + 4L * f.index); start = r.readInt() & 0xFFFFFFFFL; }
            r.seek(start + 4);
            int tables = r.readUnsignedShort();
            r.skipBytes(6);
            for (int i = 0; i < tables; i++) {
                int t = r.readInt();
                r.readInt();
                long at = r.readInt() & 0xFFFFFFFFL;
                r.readInt();
                if (t != 0x4F532F32) continue;
                r.seek(at + 42);
                return (r.readInt() & 1) != 0;
            }
        } catch (IOException | RuntimeException e) { /* as if it had them */ }
        return true;
    }

    /** The fonts in a file; none when it isn't a font file. */
    static List<Face> read(File file) {
        List<Face> out = new ArrayList<>();
        try (RandomAccessFile r = new RandomAccessFile(file, "r")) {
            int tag = r.readInt();
            long[] starts = {0};
            if (tag == 0x74746366) {        // a collection
                r.seek(8);
                starts = new long[Math.min(64, Math.max(0, r.readInt()))];
                for (int i = 0; i < starts.length; i++) starts[i] = r.readInt() & 0xFFFFFFFFL;
            } else if (tag != 0x00010000 && tag != 0x4F54544F && tag != 0x74727565) return out;
            for (int i = 0; i < starts.length; i++) face(r, starts[i], file, i, out);
        } catch (IOException | RuntimeException e) { /* not one Android could use either */ }
        return out;
    }

    private static float fixed(RandomAccessFile r) throws IOException { return r.readInt() / 65536f; }

    private static void face(RandomAccessFile r, long start, File file, int index, List<Face> out) throws IOException {
        Face f = new Face();
        f.file = file;
        f.index = index;
        r.seek(start + 4);
        int tables = r.readUnsignedShort();
        r.skipBytes(6);
        long name = 0, os2 = 0, fvar = 0;
        for (int i = 0; i < tables; i++) {
            int t = r.readInt();
            r.readInt();
            long at = r.readInt() & 0xFFFFFFFFL;
            r.readInt();
            if (t == 0x6E616D65) name = at; else if (t == 0x4F532F32) os2 = at; else if (t == 0x66766172) fvar = at;
        }
        if (name == 0) return;
        if (os2 != 0) {
            r.seek(os2 + 4);
            int w = r.readUnsignedShort(), x = r.readUnsignedShort();
            f.weight = w < 10 ? w * 100 : Math.min(1000, w);
            if (x >= 1 && x <= 9) f.width = x;
            r.seek(os2 + 62);
            f.italic = (r.readUnsignedShort() & 0x201) != 0;
        }

        // the named styles of a variable font, like "SemiBold Condensed"; Windows lists each like a family
        Map<Integer, String> wanted = new HashMap<>();
        List<Map<String, Float>> styles = new ArrayList<>();
        List<Integer> styleNames = new ArrayList<>();
        if (fvar != 0) {
            r.seek(fvar + 4);
            long axes = fvar + r.readUnsignedShort();
            r.readUnsignedShort();
            int count = Math.min(64, r.readUnsignedShort()), size = r.readUnsignedShort(), named = Math.min(256, r.readUnsignedShort()), nameSize = r.readUnsignedShort();
            f.axes = new LinkedHashMap<>();
            for (int i = 0; i < count; i++) {
                r.seek(axes + (long) i * size);
                byte[] tag = new byte[4];
                r.readFully(tag);
                f.axes.put(new String(tag, StandardCharsets.ISO_8859_1), new float[]{fixed(r), fixed(r), fixed(r)});
            }
            if (f.axes.size() == count) for (int i = 0; i < named; i++) {
                r.seek(axes + (long) count * size + (long) i * nameSize);
                int id = r.readUnsignedShort();
                r.readUnsignedShort();
                Map<String, Float> at = new LinkedHashMap<>();
                for (String t : f.axes.keySet()) at.put(t, fixed(r));
                wanted.put(id, "");
                styleNames.add(id);
                styles.add(at);
            }
        }

        r.seek(name + 2);
        int count = Math.min(5000, r.readUnsignedShort());
        long strings = name + r.readUnsignedShort();
        int bestFamily = 0, bestGroup = 0;
        Map<Integer, Integer> best = new HashMap<>();
        for (int i = 0; i < count; i++) {
            r.seek(name + 6 + 12L * i);
            int platform = r.readUnsignedShort();
            r.readUnsignedShort();
            int language = r.readUnsignedShort(), id = r.readUnsignedShort(), length = r.readUnsignedShort(), at = r.readUnsignedShort();
            // the family as GDI knows it, the full name, and the family as DirectWrite knows it
            boolean mine = id == 1 || id == 4 || id == 16;
            if (!mine && !wanted.containsKey(id) || length > 1000) continue;
            byte[] b = new byte[length];
            r.seek(strings + at);
            r.readFully(b);
            String s = new String(b, platform == 1 ? StandardCharsets.ISO_8859_1 : StandardCharsets.UTF_16BE).trim();
            if (s.isEmpty()) continue;
            int score = platform == 3 ? language == 0x409 ? 3 : 2 : 1;
            if (mine && f.names.size() < 100) f.names.add(Text.low(s));
            if (id == 1 && score > bestFamily) { bestFamily = score; f.family = s; }
            if (id == 16 && score > bestGroup) { bestGroup = score; f.group = s; }
            if (wanted.containsKey(id) && score > best.getOrDefault(id, 0)) { best.put(id, score); wanted.put(id, s); }
        }
        if (f.names.isEmpty()) return;
        if (f.family.isEmpty()) f.family = f.group;
        if (f.group.isEmpty()) f.group = f.family;
        out.add(f);

        for (int i = 0; i < styles.size(); i++) {
            String n = wanted.get(styleNames.get(i));
            if (n.isEmpty() || n.equalsIgnoreCase("Regular")) continue;
            Face s = new Face();
            s.file = file;
            s.index = index;
            s.axes = f.axes;
            s.at = styles.get(i);
            s.weight = Math.round(s.at.getOrDefault("wght", (float) f.weight));
            s.width = f.width;
            s.italic = f.italic;
            s.family = f.group + " " + n;
            s.group = f.group;
            s.names.add(Text.low(s.family));
            if (!f.family.equals(f.group)) s.names.add(Text.low(f.family + " " + n));
            out.add(s);
        }
    }
}
