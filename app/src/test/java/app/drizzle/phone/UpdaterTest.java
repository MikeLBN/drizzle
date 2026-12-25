package app.drizzle.phone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import app.drizzle.engine.TinyServer;

/** Updates before and after the repository can be seen by everyone. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class UpdaterTest {
    private final List<String> asked = Collections.synchronizedList(new ArrayList<>());
    private TinyServer server;

    private void github(boolean open, String more) throws IOException {
        server = new TinyServer((p, h, a) -> {
            String key = h.get("Authorization");
            asked.add(p + " " + key);
            String at = "http://" + h.get("Host");
            if (more != null) { a.send(403, new byte[0], more); return; }
            if (!open && !"Bearer good".equals(key)) { a.send(key == null ? 404 : 401, "{}".getBytes()); return; }
            a.send(200, ("{\"tag_name\":\"v1.0.99\",\"assets\":[{\"name\":\"drizzle-1.0.99.apk\",\"url\":\"" + at + "/repos/MikeLBN/drizzle/releases/assets/1\",\"digest\":\"sha256:" + "ab".repeat(32) + "\"}]}").getBytes());
        });
        Updater.api = server.at;
    }
    @After public void back() throws IOException { Updater.api = "https://api.github.com"; server.close(); }

    @Test public void whilePrivate() throws Exception {
        github(false, null);
        assertThrows(Updater.NeedsToken.class, () -> Updater.latest(""));
        Updater.Release r = Updater.latest("good");
        assertEquals(99, r.number);
        assertFalse(r.open);
        assertTrue(assertThrows(IOException.class, () -> Updater.latest("old")).getMessage().contains("refused the token"));
    }

    @Test public void oncePublic() throws Exception {
        github(true, null);
        assertTrue(Updater.latest("").open);
        assertTrue(Updater.latest("good").open);
        for (String s : asked) assertEquals("the token stays on the phone", "/repos/MikeLBN/drizzle/releases/latest null", s);
    }

    @Test public void tooManyQuestions() throws Exception {
        github(true, "X-RateLimit-Remaining: 0");
        assertTrue(assertThrows(IOException.class, () -> Updater.latest("")).getMessage().contains("too many questions"));
    }

    private static String texts(android.view.View v) {
        if (v instanceof android.widget.TextView) return v.getVisibility() == android.view.View.VISIBLE ? ((android.widget.TextView) v).getText() + "|" : "";
        StringBuilder b = new StringBuilder();
        if (v instanceof android.view.ViewGroup && v.getVisibility() == android.view.View.VISIBLE) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) b.append(texts(((android.view.ViewGroup) v).getChildAt(i)));
        return b.toString();
    }
    private static String window() { return texts(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView()); }
    private static void until(String what) throws InterruptedException {
        for (int i = 0; i < 200 && !window().contains(what); i++) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); }
        assertTrue(what + " in " + window(), window().contains(what));
    }

    /** Every step of a check can be seen, from the tap on. */
    @Test public void saysWhatItDoes() throws Exception {
        int[] version = {0}, code = {200};
        byte[] apk = new byte[400_000];
        String[] sha = {"ab".repeat(32)};
        server = new TinyServer((p, h, a) -> {
            if (p.endsWith("/latest")) a.send(code[0], ("{\"tag_name\":\"v1.0." + version[0] + "\",\"assets\":[{\"name\":\"drizzle.apk\",\"size\":" + apk.length + ",\"url\":\"" + Updater.api + "/repos/MikeLBN/drizzle/releases/assets/1\",\"digest\":\"sha256:" + sha[0] + "\"}]}").getBytes());
            else a.send(200, apk);
        });
        Updater.api = server.at;
        org.robolectric.shadows.ShadowEnvironment.addExternalDir("build/storage");
        app.drizzle.ui.SettingsActivity s = org.robolectric.Robolectric.buildActivity(app.drizzle.ui.SettingsActivity.class).setup().get();
        android.view.View page = s.getWindow().getDecorView();
        page.findViewWithTag("Check for updates").performClick();
        assertTrue("at once: " + window(), window().contains("Asking GitHub"));
        until("is the newest version");
        assertTrue(window().contains("Close"));
        org.robolectric.shadows.ShadowDialog.getLatestDialog().dismiss();
        assertTrue(texts(page), texts(page).contains("Up to date, checked"));

        code[0] = 500;
        page.findViewWithTag("Check for updates").performClick();
        until("GitHub answered 500");
        code[0] = 200;
        version[0] = 9999999;
        android.app.AlertDialog d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertEquals("Try again", d.getButton(-1).getText().toString());
        d.getButton(-1).performClick();
        until("Drizzle 1.0.9999999 is out, 0.4 MB. You have ");
        d.getButton(-1).performClick();
        assertTrue(window(), window().contains("Downloading Drizzle 1.0.9999999"));
        until("The download was damaged");
        StringBuilder b = new StringBuilder();
        for (byte x : java.security.MessageDigest.getInstance("SHA-256").digest(apk)) b.append(String.format("%02x", x));
        sha[0] = b.toString();
        d.dismiss();
        page.findViewWithTag("Install Drizzle ").performClick();
        until("is out");
        // what is known of the release came before, so a new look gets the right number
        java.lang.reflect.Field f = Class.forName("app.drizzle.ui.Updates").getDeclaredField("found");
        f.setAccessible(true);
        ((Updater.Release) f.get(null)).sha = "sha256:" + sha[0];
        ((android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog()).getButton(-1).performClick();
        until("Android asks you now");
        Updater.ended.accept("Android didn't install it: no");
        until("Android didn't install it: no");
        f.set(null, null);
    }
}
