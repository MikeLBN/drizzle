package app.drizzle.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Paint;
import android.graphics.Typeface;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;

/** Fonts are found the way Rainmeter finds them. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class FontsTest {
    private static float width(Typeface t) { Paint p = new Paint(); p.setTypeface(t); p.setTextSize(100); return p.measureText("Thursday 0123"); }

    /** Selawik under another name stands for a font of the person's own. */
    private static File renamed(File dir, String from, String name) throws Exception {
        byte[] b = Files.readAllBytes(new File(Desk.assets(), "fonts/" + from).toPath());
        byte[] was = "Selawik".getBytes("UTF-16BE"), is = name.getBytes("UTF-16BE");
        assertEquals(was.length, is.length);
        for (int i = 0; i + was.length < b.length; i++) { boolean same = true; for (int k = 0; k < was.length && same; k++) same = b[i + k] == was[k]; if (same) System.arraycopy(is, 0, b, i, is.length); }
        dir.mkdirs();
        File f = new File(dir, name + "-" + from);
        Files.write(f.toPath(), b);
        return f;
    }

    @Test public void readsNamesAndWeights() {
        List<FontFile.Face> l = FontFile.read(new File(Desk.assets(), "fonts/selawksb.ttf"));
        assertEquals(1, l.size());
        assertEquals(600, l.get(0).weight);
        assertTrue(l.get(0).names.toString(), l.get(0).names.contains("selawik semibold"));
        assertEquals("Selawik", Fonts.family(new File(Desk.assets(), "fonts/selawk.ttf")));
        assertNull(Fonts.family(Desk.suite()));
    }

    @Test public void aMissingFontIsSegoeUi() throws Exception {
        Fonts f = new Desk(false).fonts;
        assertEquals("Selawik", f.standIn("BlinkMacSystemFont", true));
        assertEquals("Selawik", f.standIn("Segoe UI", false));
        assertNull(f.standIn("Arial", false));
        assertEquals("Android's monospace", f.standIn("Consolas", false));
        float normal = width(f.get("BlinkMacSystemFont", 400, false, true)), bold = width(f.get("Segoe UI", 700, false, false)), light = width(f.get("Segoe UI Light", Fonts.OWN, false, false));
        assertTrue(bold > normal);
        assertNotEquals(normal, light, 0.5f);
        assertEquals(normal, width(f.get("Segoe UI Variable Text", 400, false, false)), 0.01f);
    }

    @Test public void theSuitesOwnFont() throws Exception {
        Desk d = new Desk();
        Skin s = d.w11("Time", "skin.ini");
        assertEquals(Map.of("BlinkMacSystemFont", "Selawik"), s.standIns());
        File dir = new File(d.files.dir, "HistogramW11/@RESOURCES/Fonts");
        renamed(dir, "selawkb.ttf", "Inter V");
        File main = new File(d.files.dir, "HistogramW11/@RESOURCES/main.inc");
        Ini.write(main, "Style", "InlineSetting", "Face | Inter V");
        d.fonts = null;
        d.fonts = d.fonts();
        Skin t = d.w11("Time", "skin.ini");
        assertTrue(t.standIns().isEmpty());
        assertTrue("drawn in the suite's bold font", t.place("Label")[2] > s.place("Label")[2]);
    }

    @Test public void oneSkinsLocalFont() throws Exception {
        Desk d = new Desk(false);
        renamed(new File(d.files.dir, "Test"), "selawk.ttf", "My Font");
        Skin s = d.write("[Rainmeter]\nLocalFont=My Font-selawk.ttf\n[M]\nMeter=String\nFontFace=My Font\nText=x");
        assertTrue(s.standIns().toString(), s.standIns().isEmpty());
        assertEquals(List.of(), s.messages());
    }

    /** FontFace takes the installed font when both have the name; an inline Face takes the suite's. */
    @Test public void whichComesFirst() throws Exception {
        File phone = Files.createTempDirectory("f").toFile(), suite = Files.createTempDirectory("f").toFile();
        renamed(phone, "selawk.ttf", "Both It");
        renamed(suite, "selawkb.ttf", "Both It");
        Files.move(new File(suite, "Both It-selawkb.ttf").toPath(), new File(suite, "x.ttf").toPath(), StandardCopyOption.REPLACE_EXISTING);
        Fonts f = new Fonts(List.of(phone), null).suite(suite);
        assertTrue(width(f.get("both it", 400, false, true)) > width(f.get("Both It", 400, false, false)));
    }
}
