package app.drizzle.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.nio.file.Files;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Whole skins: small ones written for the pictures in the README, and Rainmeter's own when they are there. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class SamplesTest {
    private static final String[] ALL = {"Clock", "Weather", "Music", "System", "Network", "Note"};

    private static File here(String p) { File f = new File(p); return f.exists() ? f : new File("app/" + p); }

    static void copy(File from, File to) throws java.io.IOException {
        if (from.isDirectory()) { to.mkdirs(); for (File f : from.listFiles()) copy(f, new File(to, f.getName())); }
        else Files.copy(from.toPath(), to.toPath());
    }

    static void sky(Canvas c, int w, int h) {
        Paint p = new Paint();
        p.setDither(true);
        p.setShader(new LinearGradient(0, 0, w * 0.6f, h, new int[]{0xFF2C4A6B, 0xFF33406F, 0xFF141B2B}, null, Shader.TileMode.CLAMP));
        c.drawPaint(p);
        p.setShader(new RadialGradient(w * 0.85f, h * 0.12f, w * 0.9f, 0x66E4793F, 0x00E4793F, Shader.TileMode.CLAMP));
        c.drawPaint(p);
        p.setShader(new RadialGradient(w * 0.1f, h * 0.7f, w * 0.9f, 0x449381FF, 0x009381FF, Shader.TileMode.CLAMP));
        c.drawPaint(p);
    }

    private static byte[] cover() {
        return DrawTest.png(300, 300, (c, p) -> {
            p.setShader(new LinearGradient(0, 0, 300, 300, 0xFFF2C865, 0xFFE4793F, Shader.TileMode.CLAMP));
            c.drawPaint(p);
            p.setShader(null);
            for (int i = 0; i < 6; i++) { p.setColor(i % 2 == 0 ? 0xFF33406F : 0xFF9381FF); c.drawCircle(150, 330, 210 - i * 32, p); }
        });
    }

    @Test public void samples() throws Exception {
        Desk d = new Desk(false);
        copy(here("src/test/skins"), d.files.dir);
        d.phone.now = d.phone.now.withHour(10).withMinute(8).withSecond(36);
        d.phone.player.title = "Rain on the Roof";
        d.phone.player.artist = "The Samples";
        d.phone.player.album = "Weather Report";
        d.phone.player.cover = "S:\\Skins\\Samples\\cover.png";
        Files.write(new File(d.files.dir, "Samples/cover.png").toPath(), cover());
        for (String s : ALL) {
            Skin k = d.open("Samples\\" + s, s + ".ini");
            assertEquals(s, "[]", Skin.look(d, d.files, k.config, k.file).missing.toString());
        }
        d.settle(0);
        java.time.ZonedDateTime t = d.phone.now;
        PictureTest.live(d, 400);
        d.phone.now = t;
        d.phone.cpu = 34;
        d.phone.battery = 82;
        for (Skin s : d.skins) { s.update(); assertEquals(s.config, List.of(), s.messages()); }
        int w = 1080, gap = 30;
        float scale = 2.6f, y = 90;
        int h = 90;
        for (Skin s : d.skins) h += s.height * scale + gap;
        Bitmap b = Bitmap.createBitmap(w, h + 60, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        sky(c, w, h + 60);
        for (Skin s : d.skins) {
            c.save();
            c.translate((w - s.width * scale) / 2, y);
            c.scale(scale, scale);
            s.draw(c);
            c.restore();
            y += s.height * scale + gap;
        }
        Desk.save(b, "samples");
        // the same on a wide page
        Bitmap wide = Bitmap.createBitmap(1600, 1000, Bitmap.Config.ARGB_8888);
        c = new Canvas(wide);
        sky(c, 1600, 1000);
        float[] down = {60, 60};
        for (int i = 0; i < d.skins.size(); i++) {
            Skin s = d.skins.get(i);
            int col = down[1] < down[0] ? 1 : 0;
            c.save();
            c.translate(60 + col * 760, down[col]);
            c.scale(2, 2);
            s.draw(c);
            c.restore();
            down[col] += s.height * 2 + 30;
        }
        Desk.save(wide, "samples-wide");
    }

    /** illustro, the skins Rainmeter starts with. They aren't part of this repository; the build fetches them only for this. */
    @Test public void illustro() throws Exception {
        String at = System.getenv("ILLUSTRO");
        Assume.assumeTrue(at != null && new File(at, "Clock").isDirectory());
        Desk d = new Desk(false);
        copy(new File(at), new File(d.files.dir, "illustro"));
        d.phone.d = new Phone.Drive(119.2 * FakePhone.GB, 11 * FakePhone.GB, "SD card");
        Map<String, String> missing = new LinkedHashMap<>();
        for (File dir : new File(at).listFiles()) {
            String[] ini = dir.list((f, n) -> n.endsWith(".ini"));
            if (dir.getName().startsWith("@") || ini == null) continue;
            java.util.Arrays.sort(ini);
            for (String f : ini) {
                Skin s = d.open("illustro\\" + dir.getName(), f);
                missing.put(dir.getName() + "\\" + f, Skin.look(d, d.files, s.config, f).missing.toString());
            }
        }
        for (Map.Entry<String, String> e : missing.entrySet()) assertEquals(e.getKey(), e.getKey().startsWith("Recycle") ? "[RecycleManager]" : "[]", e.getValue());
        PictureTest.live(d, 60);
        StringBuilder problems = new StringBuilder();
        for (Skin s : d.skins) for (String m : s.messages()) problems.append(s.config).append('\\').append(s.file).append(": ").append(m).append('\n');
        problems.append(speed(d));
        Files.write(new File("build/illustro.txt").toPath(), problems.toString().getBytes("UTF-8"));
        assertTrue(missing.size() >= 8);
    }

    /** Time and memory of one update and one drawing of each skin, on the computer that runs the tests. */
    private static String speed(Desk d) throws Exception {
        // by name, because Android's classes, which this is compiled with, don't have it
        Object bean = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null);
        java.lang.reflect.Method bytes = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", long.class);
        long me = Thread.currentThread().getId();
        Bitmap b = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        StringBuilder o = new StringBuilder("skin, update microseconds and KB, drawing microseconds and KB\n");
        for (Skin s : d.skins) {
            for (int i = 0; i < 300; i++) { d.phone.now = d.phone.now.plusSeconds(1); s.update(); s.draw(c); }
            long t = System.nanoTime(), m = (long) bytes.invoke(bean, me);
            for (int i = 0; i < 300; i++) { d.phone.now = d.phone.now.plusSeconds(1); s.update(); }
            long t1 = System.nanoTime(), m1 = (long) bytes.invoke(bean, me);
            for (int i = 0; i < 300; i++) s.draw(c);
            long t2 = System.nanoTime(), m2 = (long) bytes.invoke(bean, me);
            o.append(String.format(java.util.Locale.ROOT, "%-45s %6.0f %6.1f %6.0f %6.1f%n", s.config + "\\" + s.file, (t1 - t) / 3e5, (m1 - m) / 307200.0, (t2 - t1) / 3e5, (m2 - m1) / 307200.0));
        }
        return o.toString();
    }

    @Test public void howFast() throws Exception {
        Desk d = new Desk();
        copy(here("src/test/skins"), d.files.dir);
        for (String s : ALL) d.open("Samples\\" + s, s + ".ini");
        for (String[] s : PictureTest.ALL) if (d.skin("HistogramW11\\" + s[0]) == null) d.w11(s[0], s[1]);
        d.settle(0);
        PictureTest.live(d, 400);
        Files.write(new File("build/speed.txt").toPath(), speed(d).getBytes("UTF-8"));
        assertEquals(Collections.emptyList(), d.waiting);
    }
}
