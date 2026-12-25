// Drizzle, GPL v2. Rules worked out from Rainmeter's source (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/** Reads and changes ini files the way Rainmeter does: UTF-16, UTF-8 or Windows-1252, whatever the file is. */
public final class Ini {
    private Ini() {}

    public interface Visitor {
        void section(String name);
        void option(String key, String value);
    }

    /** A file's text with what is needed to write it back in the same encoding. */
    public static final class Doc {
        public String text = "";
        Charset charset = StandardCharsets.UTF_8;
        byte[] bom = {};
    }

    static final byte[] BOM16 = {(byte) 0xFF, (byte) 0xFE}, BOM8 = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    public static Doc decode(byte[] b) {
        Doc d = new Doc();
        if (b.length >= 2 && b[0] == BOM16[0] && b[1] == BOM16[1]) {
            d.charset = StandardCharsets.UTF_16LE;
            d.bom = BOM16;
        } else if (b.length >= 3 && b[0] == BOM8[0] && b[1] == BOM8[1] && b[2] == BOM8[2]) {
            d.bom = BOM8;
        } else {
            // without a mark: UTF-8 when all of it is valid, the Windows codepage when not
            try {
                d.text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString();
                return d;
            } catch (CharacterCodingException e) {
                d.charset = Charset.forName("windows-1252");
            }
        }
        d.text = new String(b, d.bom.length, b.length - d.bom.length, d.charset);
        return d;
    }

    public static byte[] encode(Doc d) {
        // letters that the old codepage doesn't have: Rainmeter's own encoding then
        if (!d.charset.newEncoder().canEncode(d.text)) { d.charset = StandardCharsets.UTF_16LE; d.bom = BOM16; }
        byte[] body = d.text.getBytes(d.charset), all = new byte[d.bom.length + body.length];
        System.arraycopy(d.bom, 0, all, 0, d.bom.length);
        System.arraycopy(body, 0, all, d.bom.length, body.length);
        return all;
    }

    public static byte[] bytes(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) { return bytes(in); }
    }

    public static byte[] bytes(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        return out.toByteArray();
    }

    /** Written next to the file first, so a full disk can't leave half a skin. */
    public static void save(File f, byte[] data) throws IOException {
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) { out.write(data); }
        if (!tmp.renameTo(f)) { tmp.delete(); throw new IOException("Can't write " + f.getName()); }
    }

    public static void parse(String text, Visitor v) {
        for (String raw : text.split("\r\n|\r|\n", -1)) {
            String line = Text.trim(raw);
            if (line.isEmpty() || line.charAt(0) == ';') continue;
            String name = sectionName(line);
            if (name != null) { v.section(name); continue; }
            int eq = line.indexOf('=');
            if (eq < 0) continue;
            v.option(Text.trim(line.substring(0, eq)), Text.unquote(Text.trim(line.substring(eq + 1))));
        }
    }

    static String sectionName(String line) {
        line = Text.trim(line);
        if (line.isEmpty() || line.charAt(0) != '[') return null;
        int close = line.indexOf(']');
        return Text.trim(line.substring(1, close < 0 ? line.length() : close));
    }

    /** !WriteKeyValue: changes one value and leaves every other byte of the file as it is. */
    public static void write(File f, String section, String key, String value) throws IOException {
        Doc d = decode(bytes(f));
        d.text = set(d.text, section, key, value);
        save(f, encode(d));
    }

    static String set(String text, String section, String key, String value) {
        int pos = 0, insertAt = -1;
        boolean inside = false;
        while (pos < text.length()) {
            int end = pos;
            while (end < text.length() && text.charAt(end) != '\r' && text.charAt(end) != '\n') end++;
            int next = end;
            if (next < text.length()) next += text.startsWith("\r\n", next) ? 2 : 1;
            String line = text.substring(pos, end), name = sectionName(line), trimmed = Text.trim(line);
            if (name != null) {
                if (inside) break;
                if (name.equalsIgnoreCase(section.trim())) { inside = true; insertAt = next; }
            } else if (inside && !trimmed.isEmpty()) {
                insertAt = next;
                int eq = line.indexOf('=');
                if (trimmed.charAt(0) != ';' && eq >= 0 && Text.trim(line.substring(0, eq)).equalsIgnoreCase(key.trim()))
                    return text.substring(0, pos + eq + 1) + value + "\r\n" + text.substring(next);
            }
            pos = next;
        }
        String entry = key + "=" + value + "\r\n";
        if (insertAt >= 0) {
            String before = text.substring(0, insertAt);
            return before + (endsLine(before) ? "" : "\r\n") + entry + text.substring(insertAt);
        }
        return text + (text.isEmpty() || endsLine(text) ? "" : "\r\n") + "[" + section + "]\r\n" + entry;
    }

    private static boolean endsLine(String s) { return s.endsWith("\n") || s.endsWith("\r"); }
}
