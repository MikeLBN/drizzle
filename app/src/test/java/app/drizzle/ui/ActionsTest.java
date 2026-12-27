package app.drizzle.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.NotificationManager;
import android.content.Intent;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.provider.Settings;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.nio.file.Files;

import app.drizzle.App;
import app.drizzle.engine.Skin;

/** What [!Android ...] has the phone do. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class ActionsTest {
    private final App app = (App) RuntimeEnvironment.getApplication();
    private Desktop d;
    private Desktop.Placed p;

    private void skin(String more) throws Exception {
        d = app.desktop();
        d.adapt("HistogramW11", 200);
        d.setSuiteZoom("Do", 200);
        File f = new File(d.skinsDir(), "Do/It/it.ini");
        assertTrue(f.getParentFile().isDirectory() || f.getParentFile().mkdirs());
        Files.write(f.toPath(), ("[Rainmeter]\nUpdate=1000\n[Phone]\nMeasure=Plugin\nPlugin=Android\nAndroidType=Ringer\n[M]\nMeter=Image\nSolidColor=1,2,3\nW=50\nH=50\n" + more).getBytes());
        p = d.add("Do\\It", "it.ini");
    }
    private void run(String s) { p.skin.run("[!Android " + s + "]", null); ShadowLooper.idleMainLooper(); }
    private String last() { return d.log.entries().get(0).toString(); }
    private void writes(int mode) { Shadows.shadowOf(app.getSystemService(android.app.AppOpsManager.class)).setMode(android.app.AppOpsManager.OPSTR_WRITE_SETTINGS, android.os.Process.myUid(), app.getPackageName(), mode); }
    private Intent next() { return Shadows.shadowOf(app).getNextStartedActivity(); }

    @Test public void soundAndRinger() throws Exception {
        skin("");
        AudioManager a = app.getSystemService(AudioManager.class);
        Shadows.shadowOf(a).setStreamMaxVolume(20);
        run("VolumeMedia 50");
        assertEquals(10, a.getStreamVolume(AudioManager.STREAM_MUSIC));
        run("VolumeMedia +10");
        assertEquals(12, a.getStreamVolume(AudioManager.STREAM_MUSIC));
        run("volumemedia -1");
        assertEquals("a small step still moves it", 11, a.getStreamVolume(AudioManager.STREAM_MUSIC));
        run("VolumeAlarm 100%");
        assertEquals(20, a.getStreamVolume(AudioManager.STREAM_ALARM));
        run("VolumeAlarm loud");
        assertTrue(last(), last().contains("loud needs a number"));
        // the same words for a measure
        p.skin.run("[!CommandMeasure Phone \"Ringer Vibrate\"]", null);
        ShadowLooper.idleMainLooper();
        assertEquals(AudioManager.RINGER_MODE_VIBRATE, a.getRingerMode());
        run("Ringer Toggle");
        assertEquals(AudioManager.RINGER_MODE_NORMAL, a.getRingerMode());

        // silence has to be allowed, and only a tap opens the page for that
        NotificationManager m = app.getSystemService(NotificationManager.class);
        Shadows.shadowOf(m).setNotificationPolicyAccessGranted(false);
        run("Ringer Silent");
        assertEquals(AudioManager.RINGER_MODE_NORMAL, a.getRingerMode());
        assertTrue(last(), last().contains("Do Not Disturb access"));
        assertNull(next());
        d.tapped = android.os.SystemClock.uptimeMillis();
        run("Ringer Silent");
        assertEquals(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, next().getAction());
        Shadows.shadowOf(m).setNotificationPolicyAccessGranted(true);
        run("Ringer Silent");
        assertEquals(AudioManager.RINGER_MODE_SILENT, a.getRingerMode());
        run("DoNotDisturb On");
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, m.getCurrentInterruptionFilter());
        run("DoNotDisturb");
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, m.getCurrentInterruptionFilter());
    }

    @Test public void lightAndScreen() throws Exception {
        skin("");
        run("Flashlight");
        assertTrue(last(), last().contains("no flashlight"));
        CameraManager m = app.getSystemService(CameraManager.class);
        CameraCharacteristics k = org.robolectric.shadows.ShadowCameraCharacteristics.newCameraCharacteristics();
        Shadows.shadowOf(k).set(CameraCharacteristics.FLASH_INFO_AVAILABLE, true);
        Shadows.shadowOf(k).set(CameraCharacteristics.LENS_FACING, CameraCharacteristics.LENS_FACING_BACK);
        Shadows.shadowOf(m).addCamera("0", k);
        run("Flashlight On");
        assertTrue(Shadows.shadowOf(m).getTorchMode("0"));
        run("Flashlight Toggle");
        assertTrue(!Shadows.shadowOf(m).getTorchMode("0"));

        writes(android.app.AppOpsManager.MODE_IGNORED);
        run("Brightness 40");
        assertTrue(last(), last().contains("Modify system settings"));
        writes(android.app.AppOpsManager.MODE_ALLOWED);
        run("Brightness 40");
        assertEquals(102, Settings.System.getInt(app.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS));
        run("Brightness Auto");
        assertEquals(1, Settings.System.getInt(app.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE));
        run("AutoRotate On");
        assertEquals(1, Settings.System.getInt(app.getContentResolver(), Settings.System.ACCELEROMETER_ROTATION));
        run("AutoRotate");
        assertEquals(0, Settings.System.getInt(app.getContentResolver(), Settings.System.ACCELEROMETER_ROTATION));
        run("ScreenTimeout 120");
        assertEquals(120000, Settings.System.getInt(app.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT));
        run("Vibrate 200");
        assertEquals(200, Shadows.shadowOf(app.getSystemService(android.os.Vibrator.class)).getMilliseconds());
        run("Message \"Tea is ready\"");
        assertEquals("Tea is ready", org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
        // without notifications, Android drops that over the home screen
        Shadows.shadowOf(app.getSystemService(android.app.NotificationManager.class)).setNotificationsEnabled(false);
        run("Message \"Tea is cold\"");
        assertEquals("Tea is ready", org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
        android.content.Intent i = Shadows.shadowOf(app).getNextStartedActivity();
        try (org.robolectric.android.controller.ActivityController<MessageActivity> say = org.robolectric.Robolectric.buildActivity(MessageActivity.class, i).setup()) {
            assertEquals(0, MessageActivity.pages);
            assertEquals("Tea is cold", ((android.widget.TextView) ((android.view.ViewGroup) say.get().findViewById(android.R.id.content)).getChildAt(0)).getText().toString());
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(4));
            assertTrue(say.get().isFinishing());
        }
    }

    @Test public void notifications() throws Exception {
        skin("");
        android.app.NotificationManager m = app.getSystemService(android.app.NotificationManager.class);
        org.robolectric.shadows.ShadowNotificationManager n = Shadows.shadowOf(m);
        // not allowed: one line in the log, and Android's question only after a tap
        n.setNotificationsEnabled(false);
        d.tapped = -60000;
        int lines = d.log.entries().size();
        for (int i = 0; i < 5; i++) run("Notify \"Tea is ready\"");
        assertEquals(0, n.size());
        assertNull(next());
        assertEquals(1, d.log.entries().size() - lines);
        assertTrue(last(), last().contains("Settings: Notifications"));
        assertTrue(d.wants.containsKey("notify"));
        d.tapped = android.os.SystemClock.uptimeMillis();
        run("Notify \"Tea is ready\"");
        assertEquals("notify", next().getStringExtra("allow"));
        d.tapped = -60000;
        n.setNotificationsEnabled(true);
        // one value is the text, and the skin's name the title
        run("Notify \"Tea is ready\"");
        assertEquals(1, n.size());
        android.app.Notification o = n.getAllNotifications().get(0);
        assertEquals("It", o.extras.getString("android.title"));
        assertEquals("Tea is ready", o.extras.getString("android.text"));
        assertEquals("skins", o.getChannelId());
        // the next one takes its place, another name stands beside it
        run("Notify Tea \"It is cold now\"");
        assertEquals(1, n.size());
        assertEquals("Tea", n.getAllNotifications().get(0).extras.getString("android.title"));
        run("Notify Mail \"3 new\" Mail");
        assertEquals(2, n.size());
        // swiped away, it stays away while the skin says the same again and again
        m.cancelAll();
        for (int i = 0; i < 5; i++) run("Notify Tea \"It is cold now\"");
        assertEquals(0, n.size());
        run("Notify Tea \"It is warm now\"");
        assertEquals(1, n.size());
        // never more than a few from one skin
        for (int i = 0; i < 20; i++) run("Notify Tea Cup" + i + " Name" + i);
        assertEquals(8, n.size());
        run("NotifyClear Name19");
        assertEquals(7, n.size());
        run("NotifyClear");
        assertEquals(0, n.size());
        run("Notify");
        assertTrue(last(), last().contains("needs a text"));
        assertNull(next());
    }

    @Test public void appsAndPages() throws Exception {
        skin("");
        String[][] want = {{"Settings", "android.settings.SETTINGS"}, {"Settings Wifi", "WIFI_SETTINGS"}, {"Settings \"Dark mode\"", "DARK_THEME_SETTINGS"}, {"Wifi", "panel.action.WIFI"}, {"Bluetooth Toggle", "BLUETOOTH_SETTINGS"}, {"Home", "category.HOME"}, {"Camera", "STILL_IMAGE_CAMERA"},
                {"Dial 123", "tel:123"}, {"Sms 123 Hello", "smsto:123"}, {"Map \"Main Square\"", "geo:0,0?q=Main%20Square"}, {"Search rain", "WEB_SEARCH"}, {"Share \"a b\"", "CHOOSER"}, {"Alarm 7:30 \"Get up\"", "SET_ALARM"}, {"Alarm", "SHOW_ALARMS"}, {"Timer 300 Tea", "SET_TIMER"}};
        for (String[] w : want) {
            run(w[0]);
            Intent i = next();
            assertNotNull(w[0] + ": " + last(), i);
            assertTrue(w[0] + ": " + i, (i + " " + i.getDataString() + " " + i.getCategories()).contains(w[1]));
        }
        run("Timer 300 Tea");
        Intent i = next();
        assertEquals(300, i.getIntExtra(android.provider.AlarmClock.EXTRA_LENGTH, 0));
        assertEquals("Tea", i.getStringExtra(android.provider.AlarmClock.EXTRA_MESSAGE));
        for (String[] w : new String[][]{{"Alarm 25:00", "isn't a time"}, {"Settings Nothing", "no page Nothing"}, {"App Nothing", "no app Nothing"}, {"Fly", "Unknown: Fly"}, {"", "needs to know what to do"}, {"Flashlight Maybe", "no flashlight"}}) {
            run(w[0]);
            assertNull(w[0], next());
            assertTrue(w[0] + ": " + last(), last().contains(w[1]));
        }
        // a look at a skin does nothing on the phone
        Skin.look(d, d.folders().get(0), "Do\\It", "it.ini");
        assertNull(next());
    }

    /** An app with an icon on the home screen. */
    private void install(String id, String name) {
        org.robolectric.shadows.ShadowPackageManager m = Shadows.shadowOf(app.getPackageManager());
        android.content.pm.PackageInfo i = new android.content.pm.PackageInfo();
        i.packageName = id;
        i.applicationInfo = new android.content.pm.ApplicationInfo();
        i.applicationInfo.packageName = id;
        i.applicationInfo.name = name;
        i.applicationInfo.nonLocalizedLabel = name;
        m.installPackage(i);
        android.content.ComponentName c = new android.content.ComponentName(id, id + ".Main");
        m.addActivityIfNotPresent(c);
        android.content.IntentFilter f = new android.content.IntentFilter(Intent.ACTION_MAIN);
        f.addCategory(Intent.CATEGORY_LAUNCHER);
        m.addIntentFilterForActivity(c, f);
    }
    private void can(String id, String action, String category, String scheme) throws Exception {
        android.content.IntentFilter f = new android.content.IntentFilter(action);
        f.addCategory(category);
        f.addCategory(Intent.CATEGORY_DEFAULT);
        if (scheme != null) f.addDataScheme(scheme);
        Shadows.shadowOf(app.getPackageManager()).addIntentFilterForActivity(new android.content.ComponentName(id, id + ".Main"), f);
    }

    @Test public void appsOnThePhone() throws Exception {
        install("org.example.fox", "Fire Fox");
        install("org.example.tunes", "Tunes");
        install("org.example.notes", "Notes");
        can("org.example.fox", Intent.ACTION_VIEW, Intent.CATEGORY_BROWSABLE, "https");
        can("org.example.tunes", Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC, null);
        skin("[Name]\nMeasure=Plugin\nPlugin=Android\nAndroidType=AppName\nApp=#One#\n[Icon]\nMeasure=Plugin\nPlugin=Android\nAndroidType=AppIcon\nApp=#One#\n[TName]\nMeter=String\nMeasureName=Name\n[TIcon]\nMeter=String\nMeasureName=Icon\n[Variables]\nOne=Browser\n");
        for (String[] w : new String[][]{{"App Browser", "org.example.fox"}, {"App Music", "org.example.tunes"}, {"App Notes", "org.example.notes"}, {"App org.example.notes", "org.example.notes"}, {"App \"fire fox\"", "org.example.fox"}}) {
            run(w[0]);
            Intent i = next();
            assertNotNull(w[0] + ": " + last(), i);
            assertEquals(w[0], w[1], i.getComponent().getPackageName());
        }
        assertEquals("Fire Fox", p.skin.shown("TName"));
        File icon = d.folders().get(0).find(p.skin.shown("TIcon"));
        assertTrue(icon + "", icon != null && icon.length() > 0 && icon.getName().startsWith("App-org.example.fox-"));

        // the user picks another one
        run("PickApp One");
        Intent i = next();
        try (org.robolectric.android.controller.ActivityController<PickAppActivity> w = org.robolectric.Robolectric.buildActivity(PickAppActivity.class, i).setup()) {
            android.app.AlertDialog box = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
            android.widget.ListView l = box.findViewById(android.R.id.list);
            assertEquals("none, and the three by name", 4, l.getAdapter().getCount());
            android.widget.LinearLayout row = (android.widget.LinearLayout) l.getAdapter().getView(2, null, l);
            assertEquals("Notes", ((android.widget.TextView) row.getChildAt(1)).getText().toString());
            l.performItemClick(row, 2, 2);
            ShadowLooper.idleMainLooper();
            assertTrue(w.get().isFinishing());
        }
        assertTrue(new String(Files.readAllBytes(new File(d.skinsDir(), "Do/It/it.ini").toPath())).contains("One=org.example.notes"));
        assertEquals("Notes", p.skin.shown("TName"));
        run("PickApp \"a b\"");
        assertNull(next());

        // who taps hears why nothing happens
        run("App Nothing");
        assertNull(org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
        d.tapped = android.os.SystemClock.uptimeMillis();
        run("App Nothing");
        assertEquals("There is no app Nothing", org.robolectric.shadows.ShadowToast.getTextOfLatestToast());

        run("Timer 3:30 Egg");
        assertEquals(210, next().getIntExtra(android.provider.AlarmClock.EXTRA_LENGTH, 0));
        run("Settings Drizzle");
        Intent own = next();
        assertEquals(SettingsActivity.class.getName(), own.getComponent().getClassName());
        org.robolectric.shadows.ShadowEnvironment.addExternalDir(new File("build/storage").getPath());
        try (org.robolectric.android.controller.ActivityController<SettingsActivity> w = org.robolectric.Robolectric.buildActivity(SettingsActivity.class, own).setup()) {
            ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
            assertTrue("at the permissions", scroll(w.get().getWindow().getDecorView()).getScrollY() > 100);
        }
    }
    private static android.widget.ScrollView scroll(android.view.View v) {
        if (v instanceof android.widget.ScrollView) return (android.widget.ScrollView) v;
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) { android.widget.ScrollView s = scroll(((android.view.ViewGroup) v).getChildAt(i)); if (s != null) return s; }
        return null;
    }
}
