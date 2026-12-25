package app.drizzle.ui;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.FutureTask;

import app.drizzle.App;

/** The page for the PC, asked over a real connection. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w360dp-h800dp-xxhdpi")
public class PcTest {
    private final App app = (App) RuntimeEnvironment.getApplication();
    private Desktop d;
    private PcServer s;
    private String cookie;

    @Before public void start() throws Exception { d = app.desktop(); s = PcServer.on = new PcServer(d, InetAddress.getByName("127.0.0.1"), 0); }
    @After public void stop() { s.stop(""); ShadowLooper.idleMainLooper(); }

    private static final class Answer { int status; String head; byte[] body; JSONObject json() throws Exception { return new JSONObject(new String(body, StandardCharsets.UTF_8)); } }

    private Answer raw(String head, byte[] body) throws Exception {
        FutureTask<Answer> t = new FutureTask<>(() -> {
            try (Socket k = new Socket("127.0.0.1", Integer.parseInt(s.address.substring(s.address.indexOf(':') + 1)))) {
                k.getOutputStream().write(head.getBytes(StandardCharsets.UTF_8));
                k.getOutputStream().write(body);
                k.getOutputStream().flush();
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                InputStream in = k.getInputStream();
                byte[] some = new byte[8192];
                for (int n; (n = in.read(some)) > 0; ) b.write(some, 0, n);
                byte[] all = b.toByteArray();
                String text = new String(all, StandardCharsets.ISO_8859_1);
                int end = text.indexOf("\r\n\r\n");
                Answer a = new Answer();
                a.head = text.substring(0, end);
                a.status = Integer.parseInt(a.head.split(" ")[1]);
                a.body = java.util.Arrays.copyOfRange(all, end + 4, all.length);
                return a;
            }
        });
        new Thread(t).start();
        // the main thread is this one, and some answers need it
        while (!t.isDone()) { ShadowLooper.idleMainLooper(); Thread.sleep(5); }
        return t.get();
    }
    private Answer ask(String what, byte[] body, String... more) throws Exception {
        StringBuilder h = new StringBuilder((body == null ? "GET /" : "POST /") + what + " HTTP/1.1\r\nHost: " + s.address + "\r\nX-Drizzle: 1\r\n");
        if (cookie != null) h.append("Cookie: ").append(cookie).append("\r\n");
        if (body != null) h.append("Origin: http://").append(s.address).append("\r\nContent-Length: ").append(body.length).append("\r\n");
        for (String m : more) h.append(m).append("\r\n");
        return raw(h + "\r\n", body == null ? new byte[0] : body);
    }
    private Answer post(String what, JSONObject o) throws Exception { return ask(what, o.toString().getBytes(StandardCharsets.UTF_8)); }
    private void enter() throws Exception {
        Answer a = post("login", new JSONObject().put("code", s.code));
        assertEquals(200, a.status);
        assertTrue(a.head, a.head.contains("HttpOnly; SameSite=Strict"));
        cookie = a.head.replaceAll("(?s).*Set-Cookie: ([^;]+);.*", "$1");
    }

    @Test public void onlyWithTheCode() throws Exception {
        assertTrue(new String(ask("", null).body, StandardCharsets.UTF_8).contains("<title>Drizzle</title>"));
        assertTrue(ask("", null).head.contains("default-src 'none'"));
        for (String w : new String[]{"list", "file?d=0&p=Drizzle/Clock/Clock.ini", "look?d=0&p=Drizzle/Clock/Clock.ini"}) assertEquals(w, 401, ask(w, null).status);
        assertEquals(401, post("save", new JSONObject().put("d", 0).put("p", "Drizzle/Clock/Clock.ini").put("text", "")).status);
        cookie = "drizzle=" + s.code;
        assertEquals(401, ask("list", null).status);
        cookie = null;
        for (int i = 1; i < PcServer.TRIES; i++) assertEquals(403, post("login", new JSONObject().put("code", "x" + i)).status);
        assertNotNull(PcServer.on);
        assertEquals(403, post("login", new JSONObject().put("code", "nope")).status);
        assertNull("off after five wrong ones", PcServer.on);
        assertTrue(PcServer.ended.contains("five"));
    }

    @Test public void notForOtherPages() throws Exception {
        enter();
        assertEquals(200, ask("list", null).status);
        String c = "\r\nCookie: " + cookie;
        assertEquals("a name that points here", 403, raw("GET /list HTTP/1.1\r\nHost: evil.example\r\nX-Drizzle: 1" + c + "\r\n\r\n", new byte[0]).status);
        assertEquals("another page", 403, ask("list", null, "Origin: http://evil.example").status);
        assertEquals("a form can't send the header", 403, raw("POST /new HTTP/1.1\r\nHost: " + s.address + "\r\nContent-Length: 2" + c + "\r\n\r\n", "{}".getBytes()).status);
        assertEquals(405, raw("DELETE /list HTTP/1.1\r\nHost: " + s.address + c + "\r\n\r\n", new byte[0]).status);
    }

    @Test public void nothingOutside() throws Exception {
        enter();
        File out = new File(app.getFilesDir(), "secret.ini"), skins = new File(app.getFilesDir(), "Skins");
        Files.write(out.toPath(), "x".getBytes());
        Files.createSymbolicLink(new File(skins, "Drizzle/link").toPath(), app.getFilesDir().toPath());
        for (String p : new String[]{"../secret.ini", "Drizzle/../../secret.ini", "Drizzle/%2e%2e/%2e%2e/secret.ini", "/etc/hosts.txt", "Drizzle//Clock/Clock.ini", "Drizzle/..%5C..%5Csecret.ini", "Drizzle/link/secret.ini", "S:/x.ini", "Clock.ini", ".hidden/x.ini"})
            assertTrue(p, ask("file?d=0&p=" + p, null).status >= 400);
        assertTrue(ask("file?d=7&p=Drizzle/Clock/Clock.ini", null).status >= 400);
        assertTrue("no other kinds", ask("add?d=0&p=Drizzle/x.apk", new byte[]{1}).status >= 400);
        assertTrue(ask("add?d=0&p=Drizzle/link/x.png", new byte[]{1}).status >= 400);
        assertFalse(new File(app.getFilesDir(), "x.png").exists());
    }

    @Test public void editing() throws Exception {
        enter();
        JSONObject l = ask("list", null).json();
        String files = l.getJSONArray("folders").getJSONObject(0).getJSONArray("files").toString().replace("\\/", "/");
        assertTrue(files, files.contains("\"Drizzle/Clock/Clock.ini\""));
        assertEquals(2, l.getJSONArray("schemes").length());

        File f = new File(app.getFilesDir(), "Skins/Drizzle/Clock/Clock.ini");
        String at = "d=0&p=Drizzle/Clock/Clock.ini";
        JSONObject o = ask("file?" + at, null).json();
        String text = o.getString("text");
        assertFalse(text.contains("\r"));
        JSONObject k = ask("look?" + at, null).json();
        assertTrue(k.toString(), k.getInt("w") > 100 && k.getString("png").length() > 500);
        assertEquals("only the font: " + k.getString("log"), 1, k.getJSONArray("log").length());

        byte[] before = Files.readAllBytes(f.toPath());
        JSONObject save = new JSONObject().put("d", 0).put("p", "Drizzle/Clock/Clock.ini").put("text", text).put("stamp", o.getLong("stamp"));
        assertEquals(200, post("save", save).status);
        assertArrayEquals("saved as it was, with its encoding and line ends", before, Files.readAllBytes(f.toPath()));

        // a mistake shows in the log, and only there
        int was = d.log.entries().size();
        String wrong = text + "\n[Broken]\nMeasure=Calc\nFormula=(1+\n[Name]\nMeter=Nothing\nłąka=1\n";
        o = post("save", save.put("text", wrong).put("force", true)).json();
        k = ask("look?" + at, null).json();
        assertTrue(k.toString(), k.getString("log").contains("Broken") && k.getString("log").contains("Name"));
        assertEquals(wrong, ask("file?" + at, null).json().getString("text"));
        assertTrue(d.log.entries().stream().skip(was).map(e -> e.source + " " + e.message).collect(java.util.stream.Collectors.toList()).toString(), d.log.entries().size() - was < 9);

        // changed on the phone meanwhile
        Files.write(f.toPath(), before);
        f.setLastModified(5000);
        assertEquals(409, post("save", save.put("force", false).put("stamp", o.getLong("stamp"))).status);
        assertArrayEquals(before, Files.readAllBytes(f.toPath()));

        assertEquals(200, post("new", new JSONObject().put("d", 0).put("p", "Mine/Test/Test.ini")).status);
        assertEquals(409, post("new", new JSONObject().put("d", 0).put("p", "Mine/Test/Test.ini")).status);
        k = ask("look?d=0&p=Mine/Test/Test.ini", null).json();
        assertTrue(k.toString(), k.getInt("w") > 20);
        assertEquals(200, ask("add?d=0&p=Mine/@Resources/a.png", new byte[]{1, 2, 3}).status);
        assertEquals(409, ask("add?d=0&p=Mine/@Resources/a.png", new byte[]{1}).status);
        assertEquals(3, new File(app.getFilesDir(), "Skins/Mine/@Resources/a.png").length());

        JSONArray c = post("colors", new JSONObject().put("lines", new JSONArray().put("[Rainmeter]").put("Meter=String").put("; note").put("x"))).json().getJSONArray("styles");
        assertEquals("Meter=String".length(), c.getString(1).length());
        assertFalse(c.getString(0).charAt(1) == c.getString(2).charAt(1));
    }

    @Test public void onThePhone() throws Exception {
        PcActivity a = Robolectric.buildActivity(PcActivity.class).setup().get();
        assertNotNull(text(a.getWindow().getDecorView(), s.code.substring(0, 3) + " " + s.code.substring(3)));
        text(a.getWindow().getDecorView(), "Turn off").performClick();
        ShadowLooper.idleMainLooper();
        assertNull(PcServer.on);
        assertNotNull(text(a.getWindow().getDecorView(), "Turn on"));
    }
    private static TextView text(android.view.View v, String s) {
        if (v instanceof TextView && ((TextView) v).getText().toString().equals(s)) return (TextView) v;
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) { TextView t = text(((android.view.ViewGroup) v).getChildAt(i), s); if (t != null) return t; }
        return null;
    }
}
