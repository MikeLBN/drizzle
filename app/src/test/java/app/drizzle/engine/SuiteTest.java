package app.drizzle.engine;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Color;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.List;

/** Every HistogramW11 skin, from the original files. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class SuiteTest {
    private Desk d;

    @Before public void desk() throws Exception { d = new Desk(); }

    private void shows(Skin s, String label, String value) {
        assertEquals(label, s.shown("Label"));
        assertEquals(value, s.shown("Value"));
        assertEquals("messages of " + s.config, List.of(), s.messages());
    }

    private static int pixel(Skin s, int x, int y) { return Desk.picture(s, 1, Color.BLACK).getPixel(x, y); }
    private static boolean near(int a, int b) { return Math.abs(Color.red(a) - Color.red(b)) + Math.abs(Color.green(a) - Color.green(b)) + Math.abs(Color.blue(a) - Color.blue(b)) < 12; }

    @Test public void time() throws Exception {
        shows(d.w11("Time", "skin.ini"), "Thursday, December 24", "15:04:09");
        shows(d.w11("Time", "24.ini"), "Thursday, December 24", "15:04:09");
        shows(d.w11("Time", "12.ini"), "Thursday, December 24", "03:04 PM");
    }

    @Test public void upTime() throws Exception {
        shows(d.w11("UpTime", "username.ini"), "Alex", "03 days 07:05");
        shows(d.w11("UpTime", "pcname.ini"), "Phone", "03 days 07:05");
        shows(d.w11("UpTime", "username + pcname.ini"), "Alex • Phone", "03 days 07:05");
    }

    @Test public void cpu() throws Exception {
        Skin s = d.w11("CPU", "skin.ini");
        shows(s, "Processor • 1804 MHz", "23%");
        d.phone.estimated = true;
        s.update();
        assertEquals("~23%", s.shown("Value"));
        d.phone.cpu = d.phone.mhz = Double.NaN;
        s.update();
        shows(s, "Processor • – MHz", "–%");
    }

    @Test public void ram() throws Exception { shows(d.w11("RAM", "skin.ini"), "Memory   7.42GB", "5.21GB (70%)"); }

    @Test public void battery() throws Exception {
        Skin s = d.w11("Battery", "skin.ini");
        shows(s, "Battery", "76%");
        assertTrue(near(pixel(s, 100, 26), Color.rgb(154, 188, 118)));
        assertFalse(near(pixel(s, 400, 26), Color.rgb(154, 188, 118)));
        d.phone.plugged = d.phone.charging = true;
        s.update();
        shows(s, "Plugged In• charging", "76%");
        assertTrue(near(pixel(s, 100, 26), Color.rgb(11, 219, 248)));
        d.phone.plugged = d.phone.charging = false;
        d.phone.battery = 20;
        s.update();
        shows(s, "Battery• low", "20%");
        d.phone.battery = 3;
        s.update();
        shows(s, "Battery• critically low", "3%");
        d.phone.battery = 50;
        s.update();
        shows(s, "Battery", "50%");
    }

    @Test public void net() throws Exception {
        shows(d.w11("NET", "ethernet.ini"), "Ethernet", "↓ 3.20MB/s ↑ 0.41MB/s");
        Skin s = d.w11("NET", "WiFi.ini");
        shows(s, "Home", "↓ 3.20MB/s ↑ 0.41MB/s");
        d.phone.wifi = "";
        for (int i = 0; i < 31; i++) s.update();
        assertEquals("Wi-Fi", s.shown("Label"));
    }

    @Test public void drive() throws Exception {
        Skin s = d.w11("Drive", "skin.ini");
        // Android doesn't tell drive speeds
        shows(s, "C: 91.30GB (38%) free", "R –MB/s W –MB/s");
        assertEquals("Internal storage (C:)", s.shown("Label2"));
        assertEquals("238.42GB", s.shown("Value2"));
        d.phone.read = 12.5 * FakePhone.MB;
        d.phone.write = 3 * FakePhone.MB;
        s.update();
        assertEquals("R 12.50MB/s W 3.00MB/s", s.shown("Value"));
        assertTrue(near(pixel(s, 100, 26), Color.rgb(154, 188, 118)));
        d.phone.c = new Phone.Drive(100 * FakePhone.GB, 4 * FakePhone.GB, "Internal storage");
        for (int i = 0; i < 6; i++) s.update();
        assertTrue("over 90% used is red", near(pixel(s, 100, 26), Color.rgb(231, 81, 76)));
    }

    @Test public void drivesThatArentThere() throws Exception {
        for (String[] k : new String[][]{{"Drive2", "D"}, {"Drive3", "E"}, {"Drive4", "B"}, {"Drive5", "Z"}}) {
            Skin s = d.w11(k[0], "skin.ini");
            shows(s, k[1] + ": –GB (–%) free", "R –MB/s W –MB/s");
            assertEquals("Not assigned (" + k[1] + ":)", s.shown("Label2"));
        }
        for (String[] k : new String[][]{{"Storage", "D"}, {"Storage2", "Y"}, {"Storage3", "Z"}})
            shows(d.w11(k[0], "skin.ini"), "Not assigned (" + k[1] + ":) • –GB", "–% free");
    }

    @Test public void storage() throws Exception {
        d.phone.d = new Phone.Drive(119.2 * FakePhone.GB, 11 * FakePhone.GB, "SD card");
        Skin s = d.w11("Storage", "skin.ini");
        shows(s, "SD card (D:) • 119.20GB", "9% free");
        assertTrue("over 90% used is red", near(pixel(s, 100, 26), Color.rgb(231, 81, 76)));
    }

    @Test public void volume() throws Exception {
        Skin s = d.w11("Volume", "skin.ini");
        shows(s, "Speaker", "60%");
        assertTrue(s.scrolls());
        assertTrue(s.tap(470, 10));
        assertEquals("65%", s.shown("Value"));
        s.tap(5, 10);
        s.tap(5, 10);
        assertEquals("55%", s.shown("Value"));
        s.tap(240, 10);
        assertTrue(d.phone.muted);
        assertEquals("-1%", s.shown("Value"));
        s.tap(240, 10);
        assertEquals("55%", s.shown("Value"));
    }

    @Test public void backlight() throws Exception {
        Skin s = d.w11("Backlight", "skin.ini");
        shows(s, "Backlight", "45%");
        s.tap(470, 10);
        assertEquals("50%", s.shown("Value"));
        s.tap(5, 10);
        assertEquals("45%", s.shown("Value"));
    }

    @Test public void tapShowsTheOtherSideOfADrive() throws Exception {
        Skin s = d.w11("Drive", "skin.ini");
        Bitmap one = Desk.picture(s, 1, Color.BLACK);
        s.tap(100, 10);
        assertTrue(s.over);
        assertEquals("1", s.option("Label", "Hidden"));
        assertEquals("0", s.option("Label2", "Hidden"));
        assertFalse(one.sameAs(Desk.picture(s, 1, Color.BLACK)));
        assertEquals(List.of(), d.ran);
        s.tap(100, 10);
        assertEquals(List.of("C:"), d.ran);
        s.leave();
        assertTrue(one.sameAs(Desk.picture(s, 1, Color.BLACK)));
    }

    @Test public void taskManager() throws Exception {
        d.w11("CPU", "skin.ini").tap(100, 10);
        assertEquals(List.of("taskmgr"), d.ran);
    }

    /** The places Rainmeter works out: whole pixels, each graph counted from the meter before it. */
    @Test public void places() throws Exception {
        Skin s = d.w11("CPU", "skin.ini");
        assertEquals(List.of("HistogramBG", "Histogram", "Line", "Label", "Value"), s.meterNames());
        assertArrayEquals(new int[]{0, 27, 483, 67}, s.place("HistogramBG"));
        assertArrayEquals(new int[]{1, 28, 480, 64}, s.place("Histogram"));
        assertArrayEquals(new int[]{1, 28, 480, 64}, s.place("Line"));
        assertEquals(482, s.place("Value")[0] + s.place("Value")[2]);
        assertEquals(483, s.width);
        assertEquals(94, s.height);

        s = d.w11("Volume", "skin.ini");
        assertArrayEquals(new int[]{0, 25, 482, 3}, s.place("Bar"));
        assertEquals(28, s.height);
    }

    @Test public void includesKeepRainmetersOrder() throws Exception {
        assertEquals(List.of("HistogramBG", "Line", "Line2", "Histogram", "Histogram2", "Label", "Value"), d.w11("NET", "ethernet.ini").meterNames());
        Skin s = d.w11("NET", "WiFi.ini");
        assertEquals(List.of("Value", "Label", "Bar", "HistogramBG", "Histogram", "Histogram2", "Line", "Line2"), s.meterNames());
        assertEquals("10r", s.option("HistogramBG", "Y"));
        assertEquals("120", s.option("Variables", "NetSpeed"));
    }

    /** 23.4% of 64 pixels is 14 pixels, at the right edge first. */
    @Test public void histogramDrawsTheValue() throws Exception {
        Skin s = d.w11("CPU", "skin.ini");
        Bitmap b = Desk.picture(s, 1, Color.BLACK);
        int right = 480, bottom = 28 + 64, back = b.getPixel(200, bottom - 5);
        assertFalse(near(back, b.getPixel(right, bottom - 5)));
        assertTrue(near(back, b.getPixel(right, bottom - 30)));
    }

    @Test public void autoScaleFromTheMenu() throws Exception {
        Skin s = d.w11("CPU", "skin.ini");
        List<String[]> menu = s.menu();
        assertEquals("Edit Main Config", menu.get(0)[0]);
        assertEquals("  Auto Scale ON", menu.get(2)[0].startsWith(" ") ? menu.get(2)[0] : "  " + menu.get(2)[0]);
        s.run(menu.get(0)[1], null);
        assertEquals(List.of(Files.ROOT + "HistogramW11\\@Resources\\main.inc"), d.ran);
        s.run(menu.get(2)[1], null);
        assertEquals(List.of(), s.messages());
        assertEquals(1, d.refreshes);
        Skin again = d.w11("CPU", "skin.ini");
        assertEquals("1", again.option("Variables", "AS"));
        assertEquals("• Auto Scale ON", again.menu().get(2)[0]);
        assertEquals("Auto Scale OFF", again.menu().get(3)[0].trim());
    }
}
