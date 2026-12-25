package app.drizzle.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.List;

import app.drizzle.phone.AndroidPhone;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class)
public class PhoneInfoTest {
    private static String m(String name, String type) { return "[" + name + "]\nMeasure=Plugin\nPlugin=Android\nAndroidType=" + type + "\n"; }
    private static String t(String name, String m) { return "[" + name + "]\nMeter=String\nMeasureName=" + m + "\n"; }

    private static Skin open(Desk d, String ini) throws Exception {
        java.io.File f = new java.io.File(d.files.dir, "T/t.ini");
        f.getParentFile().mkdirs();
        java.nio.file.Files.write(f.toPath(), ini.getBytes("UTF-8"));
        return d.open("T", "t.ini");
    }

    @Test public void valuesAndTexts() throws Exception {
        Desk d = new Desk(false);
        d.phone.facts.put("batterytemperature", new Phone.Fact(31.5, null));
        d.phone.facts.put("nextalarm", new Phone.Fact(13443000000.0, "Mon 07:30"));
        d.phone.facts.put("steps", new Phone.Fact(1234, null));
        Skin s = open(d, "[Rainmeter]\nUpdate=1000\n" + m("Heat", "BatteryTemperature") + m("Alarm", "nextalarm") + m("Walk", "Steps") + m("None", "Light") + m("Wrong", "Nonsense")
                + "[Short]\nMeasure=Android\nAndroidType=BatteryTemperature\nMaxValue=63\n"
                + "[Clock]\nMeasure=Time\nTimeStamp=[Alarm:]\nFormat=%H:%M %a\nDynamicVariables=1\n"
                + "[C]\nMeasure=Calc\nFormula=Heat*2\n"
                + t("T1", "Heat") + "NumOfDecimals=1\n" + t("T2", "Alarm") + t("T3", "Walk") + t("T4", "None") + t("T5", "C") + t("T6", "Clock") + t("T7", "Short") + "Percentual=1\n" + t("T8", "Heat") + "Percentual=1\n");
        s.update();
        s.update();
        assertEquals("31.5|Mon 07:30|1234|\u2013|63|50|63", String.join("|", s.shown("T1"), s.shown("T2"), s.shown("T3"), s.shown("T4"), s.shown("T5"), s.shown("T7"), s.shown("T8")));
        assertEquals("the time of the alarm in any format", java.time.LocalDateTime.ofEpochSecond(13443000000L - 11644473600L, 0, java.time.ZoneOffset.UTC).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm EEE", java.util.Locale.US)), s.shown("T6"));
        assertTrue("asked for once: " + d.ran, d.ran.contains("asks steps") && !d.ran.contains("asks nearby"));
        assertTrue(d.log.entries().stream().anyMatch(e -> e.message.contains("Unknown AndroidType=Nonsense")));
    }

    /** No value may end a skin on any phone, and what every phone knows is there. */
    @Test public void aRealPhone() {
        AndroidPhone p = new AndroidPhone(RuntimeEnvironment.getApplication(), RuntimeEnvironment.getApplication().getSharedPreferences("x", 0));
        StringBuilder b = new StringBuilder();
        for (String n : PhoneInfo.names()) { Phone.Fact f = p.fact(Text.low(n)); b.append(n).append(": ").append(f == null ? "-" : f.number + " " + f.text).append('\n'); }
        System.out.println(b);
        for (String n : List.of("Ringer", "VolumeRing", "Network", "AirplaneMode", "ScreenWidth", "RefreshRate", "DarkMode", "Model", "ApiLevel", "Cores", "Language", "NextAlarm")) assertTrue(n + " in\n" + b, !b.toString().contains(n + ": -"));
        assertTrue(b.toString().contains("ApiLevel: 34.0"));
    }

    private static void walk(android.hardware.SensorManager m, android.hardware.Sensor s, float all) {
        android.hardware.SensorEvent e = org.robolectric.shadows.ShadowSensorManager.createSensorEvent(1, android.hardware.Sensor.TYPE_STEP_COUNTER);
        e.values[0] = all;
        org.robolectric.Shadows.shadowOf(m).sendSensorEventToListeners(e);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
    }

    /** The phone counts from its start, a day from its first step that a skin saw. */
    @Test public void stepsOfADay() {
        android.app.Application c = RuntimeEnvironment.getApplication();
        android.hardware.SensorManager m = c.getSystemService(android.hardware.SensorManager.class);
        android.hardware.Sensor s = org.robolectric.shadows.ShadowSensor.newInstance(android.hardware.Sensor.TYPE_STEP_COUNTER);
        android.content.SharedPreferences prefs = c.getSharedPreferences("steps", 0);
        AndroidPhone none = new AndroidPhone(c, prefs);
        assertTrue("no counter, nothing to ask for", none.fact("steps") == null && none.allows("steps") && !none.has("steps"));
        org.robolectric.Shadows.shadowOf(m).addSensor(s);
        AndroidPhone p = new AndroidPhone(c, prefs);
        assertTrue(p.has("steps") && !p.allows("steps") && p.fact("steps") == null);
        org.robolectric.Shadows.shadowOf(c).grantPermissions(android.Manifest.permission.ACTIVITY_RECOGNITION);
        p.fact("steps");
        walk(m, s, 5000);
        assertEquals(5000, p.fact("steps").number, 0);
        assertEquals(0, p.fact("stepstoday").number, 0);
        walk(m, s, 5300);
        assertEquals(300, p.fact("stepstoday").number, 0);
        long today = java.time.LocalDate.now().toEpochDay();
        prefs.edit().putLong("stepsDay", today - 1).commit();       // that was yesterday
        walk(m, s, 5310);
        assertEquals("on from yesterday's last", 10, p.fact("stepstoday").number, 0);
        walk(m, s, 5400);
        assertEquals(100, p.fact("stepstoday").number, 0);
        walk(m, s, 7);
        assertEquals("the phone started again", 100, p.fact("stepstoday").number, 0);
        walk(m, s, 57);
        assertEquals(150, p.fact("stepstoday").number, 0);
        org.robolectric.shadows.ShadowLooper.idleMainLooper(30, java.util.concurrent.TimeUnit.SECONDS);
        walk(m, s, 999);
        assertEquals("nobody asked, so it stopped listening", 57, p.fact("steps").number, 0);
    }

    /** The wiki has them all. */
    @Test public void documented() throws Exception {
        java.io.File f = new java.io.File("wiki/Phone-data.md");
        if (!f.exists()) f = new java.io.File("../wiki/Phone-data.md");
        String s = new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8");
        for (String n : PhoneInfo.names()) assertTrue(n, s.contains("| `" + n + "` |"));
    }
}
