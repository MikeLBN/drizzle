package app.drizzle.engine;

import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.Random;

/** Draws the suite with Android's own graphics code into build/pictures, to look at and to check for ink. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class PictureTest {
    static final String[][] ALL = {{"Time", "skin.ini"}, {"Time", "24.ini"}, {"Time", "12.ini"}, {"UpTime", "username.ini"}, {"UpTime", "pcname.ini"}, {"UpTime", "username + pcname.ini"},
            {"Battery", "skin.ini"}, {"CPU", "skin.ini"}, {"RAM", "skin.ini"}, {"NET", "WiFi.ini"}, {"NET", "ethernet.ini"}, {"Drive", "skin.ini"}, {"Drive2", "skin.ini"}, {"Drive3", "skin.ini"},
            {"Drive4", "skin.ini"}, {"Drive5", "skin.ini"}, {"Storage", "skin.ini"}, {"Storage2", "skin.ini"}, {"Storage3", "skin.ini"}, {"Volume", "skin.ini"}, {"Backlight", "skin.ini"}};

    /** Runs the skins for a while with readings that move, so the graphs have something in them. */
    static void live(Desk d, int seconds) {
        Random r = new Random(7);
        double cpu = 25, in = 2, out = 0.3, used = 5.2;
        for (int i = 0; i < seconds; i++) {
            cpu = Math.max(4, Math.min(96, cpu + r.nextGaussian() * 9 + (25 - cpu) * 0.08));
            in = Math.max(0, in + r.nextGaussian() * 5 + (12 - in) * 0.05);
            out = Math.max(0, out + r.nextGaussian() * 1.5 + (4 - out) * 0.05);
            used = Math.max(4, Math.min(7, used + r.nextGaussian() * 0.03));
            d.phone.cpu = cpu;
            d.phone.in = in * FakePhone.MB;
            d.phone.out = out * FakePhone.MB;
            d.phone.used = used * FakePhone.GB;
            d.phone.now = d.phone.now.plusSeconds(1);
            d.phone.up++;
            for (Skin s : d.skins) s.update();
        }
    }

    static Bitmap stack(Desk d, int width, int height, int gap) {
        Bitmap b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint back = new Paint();
        back.setShader(new LinearGradient(0, 0, width, height, 0xFF1B2735, 0xFF090A0F, Shader.TileMode.CLAMP));
        c.drawPaint(back);
        float scale = width * 0.9f / 482, y = width * 0.05f;
        for (Skin s : d.skins) {
            c.save();
            c.translate(width * 0.05f, y);
            c.scale(scale, scale);
            s.draw(c);
            c.restore();
            y += (s.height + gap) * scale;
        }
        return b;
    }

    @Test public void everySkinDrawsSomething() throws Exception {
        Desk d = new Desk();
        d.phone.d = new Phone.Drive(119.2 * FakePhone.GB, 11 * FakePhone.GB, "SD card");
        for (String[] s : ALL) d.w11(s[0], s[1]);
        live(d, 600);
        for (int i = 0; i < ALL.length; i++) {
            Bitmap b = Desk.picture(d.skins.get(i), 2, Color.BLACK);
            int ink = 0;
            for (int y = 0; y < b.getHeight(); y++) for (int x = 0; x < b.getWidth(); x++) if ((b.getPixel(x, y) & 0xFFFFFF) > 0x303030) ink++;
            assertTrue(ALL[i][0] + "\\" + ALL[i][1] + " drew " + ink + " bright pixels", ink > 300);
        }
        Desk.save(stack(d, 1080, 3600, 14), "all");
    }

    @Test public void theFirstLayout() throws Exception {
        Desk d = new Desk();
        for (String s : new String[]{"Time", "UpTime", "Battery", "CPU", "RAM", "NET", "Drive", "Volume", "Backlight"})
            d.w11(s, s.equals("UpTime") ? "username.ini" : s.equals("NET") ? "WiFi.ini" : "skin.ini");
        live(d, 600);
        Desk.save(stack(d, 1080, 1500, 14), "suite");
    }
}
