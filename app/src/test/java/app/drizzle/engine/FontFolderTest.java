package app.drizzle.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** A folder that plays C:\Windows\Fonts. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class FontFolderTest {
    private File dir, index;

    @Before public void folder() throws Exception {
        dir = Files.createTempDirectory("fonts").toFile();
        index = new File(Files.createTempDirectory("index").toFile(), "fonts.index");
    }

    private static float width(Typeface t) { Paint p = new Paint(); p.setTypeface(t); p.setTextSize(100); return p.measureText("Thursday 0123"); }

    /** Selawik's files under another seven-letter name. */
    static byte[] renamed(String from, String name) throws Exception {
        byte[] b = Files.readAllBytes(new File(Desk.assets(), "fonts/" + from).toPath()), was = "Selawik".getBytes("UTF-16BE"), is = name.getBytes("UTF-16BE");
        assertEquals(was.length, is.length);
        for (int i = 0; i + was.length < b.length; i++) { boolean same = true; for (int k = 0; k < was.length && same; k++) same = b[i + k] == was[k]; if (same) System.arraycopy(is, 0, b, i, is.length); }
        return b;
    }

    private File put(String file, byte[] b) throws Exception { File f = new File(dir, file); f.getParentFile().mkdirs(); Files.write(f.toPath(), b); return f; }

    private void family(String name) throws Exception { for (String s : new String[]{"selawk", "selawkb", "selawkl", "selawksb"}) put(name + "-" + s + ".ttf", renamed(s + ".ttf", name)); }

    /** Several fonts in one file, as in msgothic.ttc. */
    private static byte[] collection(byte[]... fonts) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(b);
        int at = 12 + 4 * fonts.length;
        o.writeInt(0x74746366);
        o.writeInt(0x00010000);
        o.writeInt(fonts.length);
        for (byte[] f : fonts) { o.writeInt(at); at += (f.length + 3) / 4 * 4; }
        at = 12 + 4 * fonts.length;
        for (byte[] f : fonts) {
            ByteBuffer c = ByteBuffer.allocate((f.length + 3) / 4 * 4);
            c.put(f);
            for (int i = 0, n = c.getShort(4); i < n; i++) c.putInt(12 + 16 * i + 8, c.getInt(12 + 16 * i + 8) + at);
            o.write(c.array());
            at += c.capacity();
        }
        return b.toByteArray();
    }

    private Fonts fonts() { Fonts f = new Fonts(List.of(), new File(Desk.assets(), "fonts")); f.folder(FontFolder.read(dir, index, null)); return f; }

    @Test public void countsAsInstalled() throws Exception {
        family("Windows");
        Fonts f = fonts();
        assertNull(f.standIn("Windows", false));
        assertNull(f.standIn("WINDOWS LIGHT", true));
        assertEquals("Windows-selawkl.ttf in the fonts folder", f.source("Windows Light", false));
        float usual = width(f.get("Windows", Fonts.OWN, false, false)), light = width(f.get("Windows Light", Fonts.OWN, false, false)), bold = width(f.get("Windows", Fonts.BOLD, false, false)), semi = width(f.get("Windows Semibold", Fonts.OWN, false, false));
        assertTrue(light != usual && usual < semi && semi < bold);
        // a weight picks from the whole family, whichever of its names was used
        assertEquals(bold, width(f.get("Windows Light", 700, false, false)), 0.01f);
        assertEquals(light, width(f.get("Windows", 300, false, false)), 0.01f);
        // bold makes a light one a little bolder, as GDI's fonts do in Rainmeter
        assertEquals(usual, width(f.get("Windows Light", Fonts.BOLD, false, false)), 0.01f);
    }

    @Test public void aMissingFontIsTheRealSegoeUi() throws Exception {
        assertEquals("Selawik", fonts().standIn("Nowhere", false));
        for (String s : new String[]{"selawk.ttf", "selawkb.ttf"}) {
            // "Selawik" and "Segoe U" have the same length, so the test asks the way the names allow: by a file with the full name
            byte[] b = Files.readAllBytes(new File(Desk.assets(), "fonts/" + s).toPath());
            put(s, named(b, "Segoe UI"));
        }
        Fonts f = fonts();
        assertNull(f.standIn("Segoe UI", false));
        assertEquals("Segoe UI", f.standIn("BlinkMacSystemFont", true));
        assertEquals("selawk.ttf in the fonts folder", f.source("BlinkMacSystemFont", true));
        assertTrue(width(f.get("Nowhere", Fonts.BOLD, false, false)) > width(f.get("Nowhere", Fonts.OWN, false, false)));
    }

    /** The same font with a new name table at its end. */
    static byte[] named(byte[] font, String family) throws Exception {
        byte[] s = family.getBytes("UTF-16BE");
        ByteBuffer n = ByteBuffer.allocate(6 + 12 * 2 + s.length);
        n.putShort((short) 0).putShort((short) 2).putShort((short) 30);
        for (int id : new int[]{1, 4}) n.putShort((short) 3).putShort((short) 1).putShort((short) 0x409).putShort((short) id).putShort((short) s.length).putShort((short) 0);
        n.put(s);
        int at = (font.length + 3) / 4 * 4;
        ByteBuffer b = ByteBuffer.allocate(at + (n.capacity() + 3) / 4 * 4);
        b.put(font);
        for (int i = 0, k = b.getShort(4); i < k; i++) if (b.getInt(12 + 16 * i) == 0x6E616D65) { b.putInt(12 + 16 * i + 8, at); b.putInt(12 + 16 * i + 12, n.capacity()); }
        System.arraycopy(n.array(), 0, b.array(), at, n.capacity());
        return b.array();
    }

    @Test public void windowsOtherNames() throws Exception {
        put("arial.ttf", named(Files.readAllBytes(new File(Desk.assets(), "fonts/selawkb.ttf").toPath()), "Arial"));
        Fonts f = fonts();
        assertEquals("the real one before Android's", "arial.ttf in the fonts folder", f.source("Arial", false));
        assertEquals("arial.ttf in the fonts folder", f.source("Helvetica", false));
        assertEquals("Android's verdana", f.source("Verdana", false));
    }

    @Test public void collections() throws Exception {
        put("two.TTC", collection(renamed("selawk.ttf", "Font On"), renamed("selawkb.ttf", "Font Tw")));
        Fonts f = fonts();
        assertNull(f.standIn("Font On", false));
        assertNull(f.standIn("Font Tw", false));
        assertTrue(width(f.get("Font Tw", Fonts.OWN, false, false)) > width(f.get("Font On", Fonts.OWN, false, false)));
    }

    /** FontFace: folder, then suite. An inline Face: suite, then folder. */
    @Test public void order() throws Exception {
        put("a.ttf", renamed("selawk.ttf", "Both It"));
        File suite = Files.createTempDirectory("suite").toFile();
        Files.write(new File(suite, "b.ttf").toPath(), renamed("selawkb.ttf", "Both It"));
        Fonts f = fonts().suite(suite);
        assertEquals("a.ttf in the fonts folder", f.source("Both It", false));
        assertEquals("b.ttf in the suite", f.source("Both It", true));
    }

    @Test public void onlyChangesAreRead() throws Exception {
        family("Windows");
        put("more/deep.ttf", renamed("selawk.ttf", "Another"));
        put("old.fon", new byte[]{'M', 'Z', 1, 2});
        put("broken.ttf", new byte[]{0, 1, 0, 0, 0, 9});
        put("readme.txt", new byte[]{1});
        FontFolder a = FontFolder.read(dir, index, null);
        assertEquals(5, a.files());
        assertEquals(2, a.families());
        assertEquals("[broken.ttf, old.fon]", a.others.toString());
        assertSame(a, FontFolder.read(dir, index, a));
        FontFolder k = FontFolder.known(dir, index);
        assertNotNull(k);
        assertEquals(a.files(), k.files());
        assertSame("the index is the same", k, FontFolder.read(dir, index, k));
        assertNull(FontFolder.known(Files.createTempDirectory("x").toFile(), index));

        put("new.ttf", renamed("selawk.ttf", "New One"));
        assertTrue(new File(dir, "more/deep.ttf").delete());
        FontFolder b = FontFolder.read(dir, index, k);
        assertNotSame(k, b);
        Fonts f = new Fonts(List.of(), null);
        f.folder(b);
        assertNull(f.standIn("New One", false));
        assertNotNull(f.standIn("Another", false));

        for (File x : dir.listFiles()) x.delete();
        assertTrue(dir.delete());
        FontFolder gone = FontFolder.read(dir, index, b);
        assertFalse(gone.readable);
        assertSame(gone, FontFolder.read(dir, index, gone));
        assertFalse(FontFolder.known(dir, index).readable);
        Files.write(index.toPath(), new byte[]{0, 0, 0, 1, 0, 3, 'a'});
        assertTrue(dir.mkdir());
        assertNull("a damaged index is read again", FontFolder.known(dir, index));
        assertEquals(0, FontFolder.read(dir, index, gone).files());
    }

    /** A skin with every family of a real fonts folder: the one that comes with Android. */
    @Test public void aRealFolder() throws Exception {
        String at = System.getProperty("robolectric.nativeruntime.fontdir");
        assertNotNull(at);
        FontFolder f = FontFolder.read(new File(at), index, null);
        TreeSet<String> families = new TreeSet<>();
        List<String> variable = new ArrayList<>();
        for (FontFile.Face x : f.faces()) { if (x.at == null) families.add(x.group); else variable.add(x.family); }
        assertFalse("variable fonts have their named styles", variable.isEmpty());
        Desk d = new Desk(false);
        d.fonts = new Fonts(List.of(), new File(Desk.assets(), "fonts"));
        d.fonts.folder(f);
        d.log.debug = true;
        StringBuilder b = new StringBuilder("[Rainmeter]\nBackgroundMode=2\nSolidColor=22,27,36\n[L]\nFontColor=255,255,255\nFontSize=20\nAntiAlias=1\nX=20\nY=6R\n");
        int n = 0;
        TreeSet<String> shown = new TreeSet<>();
        for (String s : families.descendingSet()) {
            // the test copies have a version in the names of some weights: take the group with the regular, show the plain name
            String name = s.replaceAll("\\d.*", "").trim();
            if (!name.matches("Arbutus Slab|Arvo|Carrois Gothic SC|Coming Soon|Cutive Mono|Dancing Script|Lato|NanumGothic|Noto Serif|Roboto") || !shown.add(name)) continue;
            b.append("[M").append(n++).append("]\nMeter=String\nMeterStyle=L\nFontFace=").append(s).append("\nText=").append(name).append("  0123\n");
            if (name.matches("Dancing Script|Lato|Noto Serif|Roboto")) b.append("[M").append(n++).append("]\nMeter=String\nMeterStyle=L\nStringStyle=BoldItalic\nFontFace=").append(s).append("\nText=").append(name).append(" bold italic  0123\n");
        }
        Skin s = d.write(b.toString());
        assertTrue(s.standIns().toString(), s.standIns().isEmpty());
        assertTrue(d.log.entries().stream().anyMatch(e -> e.message.startsWith("Font ") && e.message.endsWith(" in the fonts folder")));
        Desk.save(Desk.picture(s, 2, Color.BLACK), "fonts");
        for (FontFile.Face x : f.faces()) if (x.at == null && x.axes.containsKey("wght")) assertTrue(x.family, width(d.fonts.get(x.group, 700, false, false)) != width(d.fonts.get(x.group, 400, false, false)));
    }
}
