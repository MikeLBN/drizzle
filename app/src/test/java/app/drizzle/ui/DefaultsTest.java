package app.drizzle.ui;

import static org.junit.Assert.*;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Set;

import app.drizzle.App;
import app.drizzle.engine.Log;

/** The skins that come with the app: the first start, and what an update does to HistogramW11, which came with it up to 1.0.180. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w360dp-h800dp-xxhdpi")
public class DefaultsTest {
    private final App app = (App) RuntimeEnvironment.getApplication();
    private final SharedPreferences prefs = app.getSharedPreferences("drizzle", 0);
    private File w11() { return new File(app.getFilesDir(), "Skins/HistogramW11"); }

    private static void quiet(Desktop d) {
        for (Log.Entry e : d.log.entries()) assertNotEquals(e.toString(), Log.Level.ERROR, e.level);
        for (Desktop.Placed p : d.placed) { assertNull(p.config + ": " + p.error, p.error); assertNotNull(p.skin); }
    }

    @Test public void firstStart() throws Exception {
        Desktop d = app.desktop();
        StringBuilder b = new StringBuilder();
        for (Desktop.Placed p : d.placed) b.append(p.config).append(' ');
        assertEquals("Drizzle\\Clock Drizzle\\Weather Drizzle\\Controls Drizzle\\System Drizzle\\Network ", b.toString());
        assertEquals("nothing is resized unasked", 100, d.placed.get(0).zoom, 0);
        assertEquals("Drizzle", d.newSuite());
        d.adapt("Drizzle", d.fitZoom("Drizzle"));
        assertNull(d.newSuite());
        float bottom = 0;
        for (Desktop.Placed p : d.placed) {
            assertTrue("skins don't overlap", p.y * d.height >= bottom);
            bottom = p.y * d.height + p.shownHeight();
            assertTrue("fits across", p.x * d.width + p.shownWidth() < d.width);
        }
        assertTrue("all fit on the screen", bottom < d.height);
        assertEquals(15, d.all().size());
        assertFalse(w11().exists());
        quiet(d);
        Bitmap s = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888);
        d.draw(new Canvas(s));
        new File("build/pictures").mkdirs();
        try (FileOutputStream o = new FileOutputStream("build/pictures/first.png")) { s.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test public void firstStartOnATv() {
        Shadows.shadowOf(app.getPackageManager()).setSystemFeature("android.software.leanback", true);
        Desktop d = app.desktop();
        assertEquals(4, d.placed.size());
        assertNull("a TV has no flashlight", d.find("Drizzle\\Controls"));
        quiet(d);
    }

    /** As 1.0.180 left it, with nothing on the screen. */
    private void before() throws Exception {
        W11.onScreen(app);
        prefs.edit().putStringSet("suites", Set.of("HistogramW11", "Drizzle", "Drizzle\\Clock")).putString("layout", "[]").putString("arranged", "{}").putString("zooms", "{\"histogramw11\":200,\"drizzle\":150}").commit();
    }

    @Test public void unusedItGoes() throws Exception {
        before();
        Desktop d = new Desktop(app);
        assertFalse(w11().exists());
        assertEquals("{\"drizzle\":150}", prefs.getString("zooms", ""));
        quiet(d);
        // and one that is put there later is the user's
        W11.unpack(d.skinsDir());
        assertTrue(new Desktop(app).all().containsKey("HistogramW11\\CPU"));
        // what was in it before 1.0.47 counts too, and an install from before 1.0.36 says nothing about suites
        prefs.edit().remove("suites").commit();
        quiet(new Desktop(app));
        assertFalse(w11().exists());
    }

    @Test public void onTheScreenItStays() throws Exception {
        W11.onScreen(app);
        prefs.edit().putStringSet("suites", Set.of("HistogramW11", "Drizzle", "Drizzle\\Clock")).commit();
        for (int i = 0; i < 2; i++) {
            Desktop d = new Desktop(app);
            assertEquals(9, d.placed.size());
            assertEquals(16 + 15, d.all().size());
            quiet(d);
        }
    }

    @Test public void inAWidgetItStays() throws Exception {
        before();
        app.getSharedPreferences(Widget.file(7), 0).edit().putString("draft", "{\"layout\":\"[{\\\"config\\\":\\\"HistogramW11\\\\\\\\Time\\\"}]\"}").commit();
        new Desktop(app);
        assertTrue(new File(w11(), "@RESOURCES/main.inc").isFile());
    }

    @Test public void inALayoutItStays() throws Exception {
        before();
        File f = new File(app.getFilesDir(), "Layouts/Mine/Rainmeter.ini");
        assertTrue(f.getParentFile().mkdirs());
        Files.write(f.toPath(), "[HistogramW11\\CPU]\r\nActive=1\r\n".getBytes(StandardCharsets.UTF_16LE));
        new Desktop(app);
        assertTrue(w11().isDirectory());
    }

    @Test public void anotherSkinNeedsIt() throws Exception {
        before();
        File f = new File(app.getFilesDir(), "Skins/Mine/a.ini");
        assertTrue(f.getParentFile().mkdirs());
        Files.write(f.toPath(), "[Variables]\n@Include=#SKINSPATH#HistogramW11\\@Resources\\main.inc\n".getBytes());
        new Desktop(app);
        assertTrue(w11().isDirectory());
    }

    @Test public void changedItStays() throws Exception {
        before();
        File f = new File(w11(), "CPU/skin.ini");
        Files.write(f.toPath(), "\n; mine".getBytes(), java.nio.file.StandardOpenOption.APPEND);
        new Desktop(app);
        assertTrue(f.isFile());
        assertTrue(new Desktop(app).all().containsKey("HistogramW11\\RAM"));
    }
}
