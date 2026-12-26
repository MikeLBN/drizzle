package app.drizzle.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;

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

/** Whole skins: those that come with the app, and Rainmeter's own when they are there. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class WholeSkinsTest {
    private static final String[] ALL = {"Clock", "Weather", "Music", "System", "Network", "Note", "Phone", "Controls", "Levels", "Alarm", "Apps", "Battery", "Steps", "Compass", "Spectrum"};

    static void copy(File from, File to) throws java.io.IOException {
        if (from.isDirectory()) { to.mkdirs(); for (File f : from.listFiles()) copy(f, new File(to, f.getName())); }
        else Files.copy(from.toPath(), to.toPath());
    }

    /** The suite Drizzle, as it comes with the app. */
    private static Desk drizzle() throws Exception {
        Desk d = new Desk(false);
        copy(new File(Desk.suite().getParentFile(), "Drizzle"), new File(d.files.dir, "Drizzle"));
        return d;
    }
    private static Skin open(Desk d, String s) throws Exception { Skin k = d.open("Drizzle\\" + s, s + ".ini"); d.settle(0); k.update(); return k; }
    private static String file(Desk d, String p) throws Exception { return new String(Files.readAllBytes(new File(d.files.dir, "Drizzle/" + p).toPath()), "UTF-8"); }
    private static boolean shows(Skin s, String m) { return !s.meter(m).hidden; }

    /** What the weather service sends, so that the test needs no internet. Only its form matters. */
    private static final String PLACE = "{\"results\":[{\"id\":1,\"name\":\"Testville\",\"latitude\":40.5,\"longitude\":-74.25,\"country\":\"Nowhere\"}],\"generationtime_ms\":0.5}";
    private static final String WEATHER = "{\"latitude\":40.5,\"current\":{\"time\":\"2026-12-24T14:45\",\"interval\":900,\"temperature_2m\":-0.3,\"weather_code\":2,\"is_day\":1},"
            + "\"daily\":{\"time\":[\"2026-12-24\",\"2026-12-25\",\"2026-12-26\"],\"weather_code\":[61,75,0],\"temperature_2m_max\":[4.6,0.4,-12.5],\"temperature_2m_min\":[-3.2,-8.0,-20.1]}}";

    private static void site(Desk d, String at, String city) throws Exception {
        File f = new File(d.files.dir, "Drizzle/Weather/Weather.ini");
        String s = file(d, "Weather/Weather.ini");
        assertTrue(s.contains("https://geocoding-api.open-meteo.com/") && s.contains("https://api.open-meteo.com/"));
        s = s.replaceAll("https://(geocoding-)?api.open-meteo.com", at).replaceFirst("(?m)^City=.*$", "City=" + city);
        Files.write(f.toPath(), s.getBytes("UTF-8"));
    }

    private static void seconds(Desk d, int n) { for (int i = 0; i < n; i++) { PictureTest.live(d, 1); d.settle(1000); } }

    @Test public void weather() throws Exception {
        List<String> asked = Collections.synchronizedList(new java.util.ArrayList<>());
        String[] place = {PLACE}, sky = {WEATHER};
        try (TinyServer server = new TinyServer((p, h, a) -> { asked.add(p); a.send(200, (p.startsWith("/v1/search") ? place[0] : sky[0]).getBytes("UTF-8")); })) {
            Desk d = drizzle();
            site(d, server.at, "");
            Skin s = open(d, "Weather");
            seconds(d, 30);
            assertEquals("nothing is fetched or shown before there is a city", "[]", asked.toString());
            assertTrue(shows(s, "Ask") && !shows(s, "Say") && !shows(s, "NowText") && !shows(s, "Source"));
            Desk.save(Desk.picture(s, 3, 0xFF33406F), "weather-ask");
            s.tap(180, 80);
            d.answer.accept("Test ville");
            assertTrue(file(d, "Weather/Weather.ini").contains("\nCity=Test ville\r\n"));
            assertEquals(1, d.refreshes);

            d = drizzle();
            site(d, server.at, "Test ville, Süd");
            s = open(d, "Weather");
            seconds(d, 5);
            assertEquals(asked.toString(), 2, asked.size());
            assertTrue(asked.get(0), asked.get(0).endsWith("&name=Test%20ville%2C%20S%C3%BCd"));
            assertTrue(asked.get(1), asked.get(1).startsWith("/v1/forecast?latitude=40.5&longitude=-74.25&") && asked.get(1).contains("&temperature_unit=celsius&"));
            assertTrue(!shows(s, "Ask") && !shows(s, "Say") && shows(s, "NowText") && shows(s, "Source"));
            assertEquals("0\u00B0", s.shown("NowText"));
            assertEquals("Testville", s.shown("PlaceText"));
            assertEquals("Partly cloudy", s.shown("SkyText"));
            assertEquals("Thu\n5\u00B0 / -3\u00B0", s.shown("DayText"));
            assertEquals("Fri\n0\u00B0 / -8\u00B0", s.shown("DayText2"));
            assertEquals("Weather data by Open-Meteo.com, 14:45", s.shown("Source"));
            assertEquals("SunCloud", s.measure("Icon").string(0, 1, -1, false));
            assertEquals("Rain Snow Sun", s.measure("Icon1").string(0, 1, -1, false) + " " + s.measure("Icon2").string(0, 1, -1, false) + " " + s.measure("Icon3").string(0, 1, -1, false));
            assertEquals("", String.join("\n", s.messages()));
            Desk.save(Desk.picture(s, 3, 0xFF33406F), "weather");
            for (int i = 0; i < 880; i++) { d.settle(1000); s.update(); }
            assertEquals("not more often than every 15 minutes", 2, asked.size());
            d.settle(60_000);
            s.update();
            assertEquals(3, asked.size());
            s.tap(120, 40);
            assertTrue(file(d, "Weather/Weather.ini").contains("\nFahrenheit=1\r\n"));

            // an error instead of the weather, and then the weather
            sky[0] = "{\"error\":true,\"reason\":\"Too many concurrent requests\"}";
            asked.clear();
            d = drizzle();
            site(d, server.at, "Testville");
            s = open(d, "Weather");
            seconds(d, 5);
            assertEquals("No weather right now", s.shown("Say"));
            assertTrue("no degrees that nobody measured", shows(s, "Say") && !shows(s, "NowText") && !shows(s, "DayText"));
            assertEquals(2, asked.size());
            sky[0] = WEATHER;
            for (int i = 0; i < 310; i++) { d.settle(1000); s.update(); }
            seconds(d, 5);
            assertEquals(3, asked.size());
            assertTrue(!shows(s, "Say") && shows(s, "NowText"));
            assertEquals("Thu\n5\u00B0 / -3\u00B0", s.shown("DayText"));
            asked.clear();

            place[0] = "{\"generationtime_ms\":0.4}";
            d = drizzle();
            site(d, server.at, "Xyzzy");
            s = open(d, "Weather");
            seconds(d, 5);
            assertEquals("Can't find Xyzzy", s.shown("Say"));
            assertTrue(shows(s, "Say") && !shows(s, "NowText"));
            assertEquals(1, asked.size());
        }
        // no connection, and then there is one
        Desk d = drizzle();
        site(d, "http://127.0.0.1:1", "Testville");
        Skin s = open(d, "Weather");
        seconds(d, 5);
        assertEquals("No connection", s.shown("SayHint"));
        assertTrue(!shows(s, "NowText"));
        int before = d.log.entries().stream().mapToInt(e -> e.message.contains("Fetch error") ? e.times : 0).sum();
        seconds(d, 130);
        int after = d.log.entries().stream().mapToInt(e -> e.message.contains("Fetch error") ? e.times : 0).sum();
        assertTrue("tried again each minute, not each second: " + before + " " + after, before == 1 && after > 1 && after < 5);
    }

    @Test public void phone() throws Exception {
        Desk d = drizzle();
        Skin s = open(d, "Phone");
        assertEquals("a phone that tells nothing", "\u2013", s.shown("Alarm"));
        assertEquals("\u2013", s.shown("Charge"));
        Desk.save(Desk.picture(s, 3, 0xFF33406F), "phone-unknown");
        d.phone.facts.put("nextalarm", new Phone.Fact(13443000000.0, "Mon 07:30"));
        d.phone.facts.put("batterytemperature", new Phone.Fact(28.44, null));
        d.phone.facts.put("batterypower", new Phone.Fact(-1.26, null));
        d.phone.facts.put("batterystatus", new Phone.Fact(2, "Charging"));
        d.phone.facts.put("timetofull", new Phone.Fact(4500, "1:15"));
        d.phone.facts.put("ringer", new Phone.Fact(2, "Ring"));
        d.phone.facts.put("donotdisturb", new Phone.Fact(0, "Off"));
        d.phone.facts.put("volumering", new Phone.Fact(70, null));
        d.phone.facts.put("operator", new Phone.Fact(1, "Testnet"));
        d.phone.facts.put("mobiletype", new Phone.Fact(5, "5G"));
        d.phone.facts.put("mobilesignal", new Phone.Fact(75, null));
        for (int i = 0; i < 11; i++) s.update();
        assertEquals("Mon 07:30", s.shown("Alarm"));
        assertEquals("28.4 \u00B0C, -1.3 W", s.shown("Battery"));
        assertEquals("Charging, full in 1:15", s.shown("Charge"));
        assertEquals("Ring, 70%", s.shown("Sound"));
        assertEquals("Testnet 5G", s.shown("Mobile"));
        Desk.save(Desk.picture(s, 3, 0xFF33406F), "phone");
        d.phone.facts.put("donotdisturb", new Phone.Fact(1, "On"));
        d.phone.facts.put("batterystatus", new Phone.Fact(0, "Discharging"));
        d.phone.facts.put("timetofull", new Phone.Fact(0, ""));
        d.phone.facts.put("nextalarm", new Phone.Fact(0, ""));
        for (int i = 0; i < 11; i++) s.update();
        assertEquals("Do not disturb", s.shown("Sound"));
        assertEquals("Discharging", s.shown("Charge"));
        assertEquals("None", s.shown("Alarm"));
    }

    private static void fact(Desk d, String t, double n, String s) { d.phone.facts.put(t, new Phone.Fact(n, s)); }
    private static void show(Desk d, Skin s, String name) throws Exception { d.settle(1000); for (int i = 0; i < 61; i++) s.update(); d.settle(1000); Desk.save(Desk.picture(s, 3, 0xFF33406F), name); assertEquals(name, "", String.join("\n", s.messages())); }
    /** Taps, and tells what the phone was to do. */
    private static String tap(Desk d, Skin s, int x, int y) { d.ran.clear(); s.tap(x, y); d.settle(1000); return String.join("; ", d.ran); }

    @Test public void controls() throws Exception {
        Desk d = drizzle();
        Skin s = open(d, "Controls");
        show(d, s, "controls-unknown");
        String[] t = {"flashlight", "donotdisturb", "autorotate", "wifion", "bluetoothon", "locationon", "powersave"};
        for (String x : t) fact(d, x, 0, "Off");
        fact(d, "ringer", 2, "Ring");
        show(d, s, "controls-off");
        assertEquals("Ring", s.shown("RingerName"));
        assertEquals("!Android Flashlight Toggle", tap(d, s, 60, 40));
        assertEquals("!Android Ringer Toggle", tap(d, s, 140, 75));
        assertEquals("!Android DoNotDisturb Toggle", tap(d, s, 220, 40));
        assertEquals("!Android AutoRotate Toggle", tap(d, s, 300, 40));
        assertEquals("!Android Wifi", tap(d, s, 60, 130));
        assertEquals("!Android PowerSave", tap(d, s, 300, 130));
        for (String x : t) fact(d, x, 1, "On");
        fact(d, "ringer", 1, "Vibrate");
        show(d, s, "controls-on");
        assertEquals("Vibrate", s.shown("RingerName"));
    }

    @Test public void levels() throws Exception {
        Desk d = drizzle();
        Skin s = open(d, "Levels");
        show(d, s, "levels-unknown");
        assertEquals("\u2013%", s.shown("MediaPercent"));
        fact(d, "volumemedia", 60, null);
        fact(d, "volumering", 100, null);
        fact(d, "volumealarm", 0, null);
        show(d, s, "levels");
        assertEquals("60%", s.shown("MediaPercent"));
        assertEquals("45%", s.shown("BrightPercent"));
        assertEquals("!Android VolumeMedia 50", tap(d, s, 200, 33));
        assertEquals("!Android Brightness 0", tap(d, s, 110, 150));
        assertTrue(tap(d, s, 289, 150).matches("!Android Brightness (99|100)"));
    }

    @Test public void alarm() throws Exception {
        Desk d = drizzle();
        Skin s = open(d, "Alarm");
        fact(d, "nextalarm", 0, "");
        fact(d, "nextalarmin", 0, "");
        show(d, s, "alarm-none");
        assertEquals("No alarm", s.shown("Alarm"));
        fact(d, "nextalarm", 13443000000.0, "Mon 07:30");
        fact(d, "nextalarmin", 8 * 3600 + 5 * 60, "8:05");
        show(d, s, "alarm");
        assertEquals("Mon 07:30", s.shown("Alarm"));
        assertEquals("in 8 h 5 min", s.shown("In"));
        fact(d, "nextalarmin", 300, "0:05");
        show(d, s, "alarm");
        assertEquals("in 5 min", s.shown("In"));
        assertEquals("!Android Alarm", tap(d, s, 100, 50));
        assertEquals("!Android Timer 3:00 3 min", tap(d, s, 50, 135));
        assertEquals("!Android Timer 25:00 25 min", tap(d, s, 300, 120));
    }

    @Test public void apps() throws Exception {
        Desk d = drizzle();
        String[] all = {"Phone", "Messages", "Browser", "Camera", "Mail", "Maps", "Calendar"};
        for (String a : all) {
            Bitmap b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
            android.graphics.Paint p = new android.graphics.Paint(1);
            p.setColor(0xFF000000 | a.hashCode() | 0x404040);
            new Canvas(b).drawCircle(96, 96, 96, p);
            File f = d.files.find(app.drizzle.engine.Files.CACHE + a + ".png");
            try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
            fact(d, "appname:" + a, 1, a);
            fact(d, "appicon:" + a, 1, app.drizzle.engine.Files.CACHE + a + ".png");
        }
        fact(d, "appname:Music", 0, "");
        fact(d, "appicon:Music", 0, "");
        Skin s = open(d, "Apps");
        show(d, s, "apps");
        assertTrue(shows(s, "Plus8") && !shows(s, "Plus1"));
        assertEquals("Add", s.shown("Name8"));
        assertEquals("!Android App Phone", tap(d, s, 60, 40));
        assertEquals("!Android App Calendar", tap(d, s, 220, 130));
        assertEquals("!Android PickApp App8", tap(d, s, 300, 130));
        assertEquals(8, s.menu().size());
        d.ran.clear();
        s.run(s.menu().get(2)[1], null);
        assertEquals("[!Android PickApp App3]", d.ran.toString());
    }

    @Test public void battery() throws Exception {
        Desk d = drizzle();
        Skin s = open(d, "Battery");
        show(d, s, "battery-unknown");
        assertEquals("Not known", s.shown("Time"));
        fact(d, "batterystatus", 0, "Discharging");
        fact(d, "timetofull", 0, "");
        fact(d, "timetoempty", 66000, "18:20");
        fact(d, "batterytemperature", 28.44, null);
        fact(d, "batteryhealth", 1, "Good");
        for (int i = 0; i < 320; i++) { fact(d, "batterypower", -1.2 - Math.sin(i / 20.0) * 0.6 - (i % 60 < 8 ? 2 : 0), null); s.update(); }
        fact(d, "batterypower", -1.3, null);
        show(d, s, "battery");
        assertEquals("18:20 h left", s.shown("Time"));
        assertEquals("-1.3 W", s.shown("Power"));
        fact(d, "batterystatus", 2, "Charging");
        fact(d, "timetofull", 4500, "1:15");
        fact(d, "timetoempty", 0, "");
        fact(d, "batterypower", 14.2, null);
        show(d, s, "battery-charging");
        assertEquals("1:15 h to full", s.shown("Time"));
        assertEquals("!Android Settings Battery", tap(d, s, 100, 100));
    }

    @Test public void steps() throws Exception {
        Desk d = drizzle();
        Skin s = open(d, "Steps");
        show(d, s, "steps-off");
        assertTrue(shows(s, "Ask") && !shows(s, "Steps"));
        assertEquals("!Android Settings Drizzle", tap(d, s, 200, 60));
        fact(d, "stepstoday", 5120, null);
        show(d, s, "steps");
        assertTrue(!shows(s, "Ask") && shows(s, "Steps"));
        assertEquals("5120", s.shown("Steps"));
        assertEquals("64%", s.shown("Share"));
        assertEquals("about 3.8 km", s.shown("Distance"));
        assertEquals("", tap(d, s, 200, 60));
        s.run(s.menu().get(3)[1], null);
        assertTrue(file(d, "Steps/Steps.ini").contains("\nGoal=12000\r\n") || file(d, "Steps/Steps.ini").contains("\nGoal=12000\n"));
    }

    @Test public void compass() throws Exception {
        Desk d = drizzle();
        Skin s = open(d, "Compass");
        show(d, s, "compass-unknown");
        fact(d, "compass", 225, "SW");
        fact(d, "tiltx", -12, null);
        fact(d, "tilty", 20, null);
        show(d, s, "compass");
        assertEquals("SW", s.shown("Direction"));
        assertEquals("225\u00B0", s.shown("Degrees"));
        assertEquals("Tilt 23\u00B0", s.shown("Tilt"));
        fact(d, "compass", 0, "N");
        fact(d, "tiltx", 0.4, null);
        fact(d, "tilty", 0.2, null);
        show(d, s, "compass-flat");
    }

    @Test public void spectrum() throws Exception {
        Desk d = drizzle();
        Skin s = open(d, "Spectrum");
        show(d, s, "spectrum-off");
        assertTrue(shows(s, "AskText"));
        assertEquals("!Android Settings Drizzle", tap(d, s, 200, 60));
        float[] w = new float[1024];
        for (int i = 0; i < w.length; i++) for (int k = 1; k < 40; k++) w[i] += (float) (Math.sin(2 * Math.PI * 60 * k * k * i / 44100 + k) / (k + 3) * 0.7);
        d.phone.sound = new Phone.Sound(w, 44100, true);
        show(d, s, "spectrum");
        assertTrue(!shows(s, "AskText"));
        assertEquals("", tap(d, s, 200, 60));
    }

    @Test public void musicOnAndOff() throws Exception {
        Desk d = drizzle();
        FakePhone.Player p = d.phone.player;
        p.allowed = false;
        Skin s = open(d, "Music");
        seconds(d, 3);
        assertTrue(shows(s, "NothingText") && !shows(s, "Title") && !shows(s, "Times"));
        assertEquals("Music info is off", s.shown("NothingText"));
        Desk.save(Desk.picture(s, 3, 0xFF33406F), "music-off");
        s.tap(200, 30);
        assertEquals("[open]", p.done.toString());
        p.allowed = true;
        p.active = false;
        p.title = p.artist = "";
        p.state = 0;
        seconds(d, 3);
        assertEquals("Nothing is playing", s.shown("NothingText"));
        assertTrue(shows(s, "Play") && !shows(s, "Pause") && shows(s, "NoCover"));
        p.active = true;
        p.title = "Test song";
        p.artist = "Test band";
        p.state = 1;
        seconds(d, 3);
        assertTrue(shows(s, "Title") && !shows(s, "NothingText") && shows(s, "Pause") && !shows(s, "Play"));
        assertEquals("Test song", s.shown("Title"));
        Desk.save(Desk.picture(s, 3, 0xFF33406F), "music-on");
        p.done.clear();
        s.tap(238, 68);
        s.tap(140, 98);
        s.tap(178, 98);
        s.tap(214, 98);
        assertEquals("[seek 130, previous, pause, next]", p.done.toString());
        assertEquals("", String.join("\n", s.messages()));
    }

    @Test public void clockSystemNetworkNote() throws Exception {
        Desk d = drizzle();
        Skin c = open(d, "Clock"), y = open(d, "System"), n = open(d, "Network"), t = open(d, "Note");
        PictureTest.live(d, 60);
        assertTrue(!shows(c, "Half"));
        Desk.save(Desk.picture(c, 3, 0xFF33406F), "clock");
        Desk.save(Desk.picture(y, 3, 0xFF33406F), "system");
        Desk.save(Desk.picture(n, 3, 0xFF33406F), "network");
        Desk.save(Desk.picture(t, 3, 0xFF33406F), "note");
        assertEquals("76%", y.shown("Value3"));
        c.tap(200, 50);
        assertTrue(file(d, "Clock/Clock.ini").contains("\nTwelve=1\r\n"));
        t.tap(180, 20);
        d.answer.accept("milk \"2%\"\nbread");
        assertEquals("milk \"2%\"\nbread", t.shown("Paper"));
        assertTrue(file(d, "Note/Note.ini"), file(d, "Note/Note.ini").contains("\nInitialText=milk \"2%\"#CRLF#bread\r\n"));
        for (Skin s : d.skins) assertEquals(s.config, "", String.join("\n", s.messages()));
        // after a refresh
        Desk e = new Desk(false);
        copy(d.files.dir, e.files.dir);
        e.phone.hasBattery = false;
        e.phone.battery = Double.NaN;
        c = open(e, "Clock");
        assertTrue(shows(c, "Half"));
        assertEquals("milk \"2%\"\nbread", open(e, "Note").shown("Paper"));
        Desk.save(Desk.picture(c, 3, 0xFF33406F), "clock-12");
        y = open(e, "System");
        assertEquals("\u2013", y.shown("Value3"));
        Desk.save(Desk.picture(y, 3, 0xFF33406F), "system-tv");
        for (String s : ALL) assertEquals(s, "[]", Skin.look(e, e.files, "Drizzle\\" + s, s + ".ini").missing.toString());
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
        copy(new File(Desk.suite().getParentFile(), "Drizzle"), new File(d.files.dir, "Drizzle"));
        for (String s : ALL) d.open("Drizzle\\" + s, s + ".ini");
        for (String[] s : PictureTest.ALL) if (d.skin("HistogramW11\\" + s[0]) == null) d.w11(s[0], s[1]);
        d.settle(0);
        PictureTest.live(d, 400);
        Files.write(new File("build/speed.txt").toPath(), speed(d).getBytes("UTF-8"));
        assertEquals(Collections.emptyList(), d.waiting);
    }
}
