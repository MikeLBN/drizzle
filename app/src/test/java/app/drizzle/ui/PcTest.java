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
import app.drizzle.engine.PackageTest;
import app.drizzle.engine.Ini;

/** The page for the PC, asked over a real connection. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w360dp-h800dp-xxhdpi")
public class PcTest {
    private final App app = (App) RuntimeEnvironment.getApplication();
    private Desktop d;
    private PcServer s;
    private String cookie;

    @Before public void start() throws Exception { W11.onScreen(app); d = app.desktop(); s = PcServer.on = new PcServer(d, InetAddress.getByName("127.0.0.1"), 0); }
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

    @Test public void theFilesNextToASkin() throws Exception {
        assertEquals(401, ask("folder?d=0&p=Drizzle", null).status);
        enter();
        File suite = new File(app.getFilesDir(), "Skins/Drizzle");
        Files.write(new File(suite, "Clock/notes.pdf").toPath(), new byte[3]);
        JSONObject top = ask("folder?d=0&p=", null).json(), clock = ask("folder?d=0&p=Drizzle/Clock", null).json();
        assertTrue(top.toString(), top.getJSONArray("dirs").toString().contains("\"Drizzle\""));
        assertEquals("Clock.ini", clock.getJSONArray("files").getJSONObject(0).getString("name"));
        assertEquals("text", clock.getJSONArray("files").getJSONObject(0).getString("kind"));
        assertEquals("another kind only shows", "", clock.getJSONArray("files").getJSONObject(1).getString("kind"));
        assertEquals(3, clock.getJSONArray("files").getJSONObject(1).getInt("size"));
        assertTrue(ask("picture?d=0&p=Drizzle/Clock/notes.pdf", null).status >= 400);
        assertTrue(ask("picture?d=0&p=Drizzle/Clock/Clock.ini", null).status >= 400);
        assertEquals(404, ask("folder?d=0&p=Drizzle/Gone", null).status);
        for (String p : new String[]{"..", "Drizzle/..", "/", "Drizzle/../../databases"}) assertTrue(p, ask("folder?d=0&p=" + p, null).status >= 400);
        Files.createSymbolicLink(new File(suite, "out").toPath(), app.getFilesDir().toPath());
        assertTrue(ask("folder?d=0&p=Drizzle/out", null).status >= 400);
        assertFalse(ask("folder?d=0&p=Drizzle", null).json().getJSONArray("dirs").toString().contains("out"));

        JSONObject sun = ask("picture?d=0&p=Drizzle/@Resources/Weather/Sun.png&most=32", null).json();
        assertEquals(32, size(sun)[0]);
        assertTrue(sun.getInt("w") > 32);
        JSONObject normal = ask("look?d=0&p=Drizzle/Clock/Clock.ini", null).json(), big = ask("look?k=3&d=0&p=Drizzle/Clock/Clock.ini", null).json(), most = ask("look?k=99&d=0&p=Drizzle/Clock/Clock.ini", null).json();
        assertEquals("the colors that variables stand for, also from an included file", "161,198,234", normal.getJSONObject("colors").getString("sky"));
        assertFalse(normal.getJSONObject("colors").has("format0"));
        assertEquals("zoomed in it is drawn bigger", size(normal)[0] * 3, size(big)[0], 2);
        assertEquals("and stays as large as it is", normal.getInt("w"), big.getInt("w"));
        assertTrue("with an end", size(most)[0] <= 2000 && size(most)[0] * size(most)[1] <= 2600000);
    }
    private static int[] size(JSONObject o) throws Exception {
        byte[] b = java.util.Base64.getMimeDecoder().decode(o.getString("png"));
        android.graphics.Bitmap x = android.graphics.BitmapFactory.decodeByteArray(b, 0, b.length);
        return new int[]{x.getWidth(), x.getHeight()};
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
        assertEquals(3, l.getJSONArray("schemes").length());
        assertEquals("the page's own colors, unless others were chosen", 0, l.getInt("scheme"));
        assertTrue(ask("fold.js", null).head.contains("text/javascript"));
        // what is in use, only the file that is loaded, and a change on the phone
        JSONObject in = l.getJSONObject("active");
        assertEquals("On the wallpaper", in.getString("0/HistogramW11/Time/skin.ini"));
        assertTrue(!in.has("0/HistogramW11/Time/24.ini") && !in.has("0/Drizzle/Clock/Clock.ini"));
        assertTrue(files, files.contains("\"HistogramW11/Time/skin.ini\""));
        Desktop.Placed clock = d.add("Drizzle\\Clock", "Clock.ini");
        assertEquals("On the wallpaper", ask("active", null).json().getJSONObject("active").getString("0/Drizzle/Clock/Clock.ini"));
        d.remove(clock);
        assertTrue(!ask("look?d=0&p=Drizzle/Clock/Clock.ini", null).json().getJSONObject("active").has("0/Drizzle/Clock/Clock.ini"));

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
        assertTrue(d.log.toString(), d.log.entries().stream().limit(d.log.entries().size() - was).filter(x -> x.source.contains("Clock.ini")).count() < 6);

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

    private File skins(String p) { return new File(app.getFilesDir(), "Skins/" + p); }
    private void file(String p, String text) throws Exception { skins(p).getParentFile().mkdirs(); Files.write(skins(p).toPath(), text.getBytes(StandardCharsets.UTF_8)); }
    private void mine() throws Exception {
        file("Mine/A/A.ini", "[Rainmeter]\n[Metadata]\nAuthor=Me\nVersion=2.1\n[Variables]\nName=One\n@Include=#@##Name#.inc\n@Include2=#ROOTCONFIGPATH#Shared\\Colors.inc\n[M]\nMeter=String\nFontSize=#Size#\nText=Hello\n[P]\nMeter=Image\nImageName=#ROOTCONFIGPATH#Pictures\\a.png\n");
        file("Mine/@Resources/One.inc", "[Variables]\n@Include=Deep\\Two.inc\n");
        file("Mine/@Resources/Deep/Two.inc", "[Variables]\nSize=10\n");
        file("Mine/Shared/Colors.inc", "[Variables]\nRed=255,0,0\n");
        file("Mine/Shared/Other.inc", "[Variables]\n");
        file("Mine/B/B.ini", "[Rainmeter]\n[M]\nMeter=String\nText=B\n");
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(20, 20, android.graphics.Bitmap.Config.ARGB_8888);
        for (String n : new String[]{"a", "b"}) { ByteArrayOutputStream o = new ByteArrayOutputStream(); b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o); skins("Mine/Pictures").mkdirs(); Files.write(skins("Mine/Pictures/" + n + ".png").toPath(), o.toByteArray()); }
    }
    private static String list(JSONArray a) { return a.toString().replace("\\/", "/").replace("\"", ""); }

    @Test public void filesThatBelongTogether() throws Exception {
        enter();
        mine();
        JSONObject k = ask("look?d=0&p=Mine/A/A.ini", null).json();
        assertEquals(k.toString(), "[Mine/@Resources/One.inc,Mine/@Resources/Deep/Two.inc,Mine/Shared/Colors.inc]", list(k.getJSONArray("includes")));
        assertEquals("[Mine/A/A.ini]", list(ask("users?d=0&p=Mine/@Resources/Deep/Two.inc", null).json().getJSONArray("files")));
        assertEquals("[]", list(ask("users?d=0&p=Mine/Shared/Other.inc", null).json().getJSONArray("files")));
        String users = list(ask("users?d=0&p=Drizzle/@Resources/Look.inc", null).json().getJSONArray("files"));
        assertTrue(users, users.contains("Drizzle/Clock/Clock.ini") && users.contains("Drizzle/Weather/Weather.ini"));

        // the picture follows a change in an included file
        int w = k.getInt("w");
        JSONObject o = ask("file?d=0&p=Mine/@Resources/Deep/Two.inc", null).json();
        assertEquals(200, post("save", new JSONObject().put("d", 0).put("p", "Mine/@Resources/Deep/Two.inc").put("stamp", o.getLong("stamp")).put("text", "[Variables]\nSize=40\n")).status);
        k = ask("look?d=0&p=Mine/A/A.ini", null).json();
        assertTrue(w + " " + k.getInt("w"), k.getInt("w") > 2 * w);
    }

    private static java.util.Map<String, String> entries(byte[] b) throws Exception {
        java.util.Map<String, String> m = new java.util.TreeMap<>();
        try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(b))) {
            for (java.util.zip.ZipEntry e; (e = z.getNextEntry()) != null; ) m.put(e.getName(), Ini.decode(Ini.bytes(z)).text);
        }
        return m;
    }

    @Test public void skinsToThePcAndBack() throws Exception {
        assertEquals(401, ask("download?d=0&p=Drizzle/Clock/Clock.ini", null).status);
        assertEquals(401, ask("upload", new byte[]{1}).status);
        enter();
        mine();
        Answer one = ask("download?d=0&p=Mine/A/A.ini", null);
        assertEquals(200, one.status);
        java.util.Map<String, String> e = entries(one.body);
        assertEquals("[RMSKIN.ini, Skins/Mine/@Resources/Deep/Two.inc, Skins/Mine/@Resources/One.inc, Skins/Mine/A/A.ini, Skins/Mine/Pictures/a.png, Skins/Mine/Pictures/b.png, Skins/Mine/Shared/Colors.inc]", e.keySet().toString());
        String about = e.get("RMSKIN.ini");
        for (String l : new String[]{"[rmskin]", "Name=A", "Author=Me", "Version=2.1", "LoadType=Skin", "Load=Mine\\A\\A.ini", "MergeSkins=1"}) assertTrue(about, (about + "\r\n").contains(l + "\r\n"));
        Answer all = ask("download?d=0&all=1&p=Mine/A/A.ini", null);
        e = entries(all.body);
        assertTrue(e.toString(), e.containsKey("Skins/Mine/B/B.ini") && e.containsKey("Skins/Mine/Shared/Other.inc") && !e.get("RMSKIN.ini").contains("MergeSkins"));

        // one skin is added to the suite, and only what was chosen is installed
        java.nio.file.Files.delete(skins("Mine/A/A.ini").toPath());
        JSONObject o = ask("upload?name=a.rmskin", one.body).json();
        assertTrue(o.toString(), o.getJSONArray("parts").getJSONObject(0).getString("note").startsWith("added to yours"));
        assertEquals("Me", o.getString("author"));
        assertFalse("nothing before the user says so", skins("Mine/A/A.ini").exists());
        assertEquals(200, post("install", new JSONObject().put("id", o.getInt("id"))).status);
        assertFalse(skins("Mine/A/A.ini").exists());
        assertEquals("only once", 409, post("install", new JSONObject().put("id", o.getInt("id")).put("skins", new JSONArray().put("Mine"))).status);
        o = ask("upload", one.body).json();
        o = post("install", new JSONObject().put("id", o.getInt("id")).put("skins", new JSONArray().put("Mine"))).json();
        assertEquals(o.toString(), "Mine/A/A.ini", o.getString("open"));
        assertTrue(skins("Mine/A/A.ini").exists() && skins("Mine/B/B.ini").exists());

        // a whole suite takes the place of the old one
        file("Mine/Extra/Extra.ini", "[Rainmeter]\n");
        o = ask("upload", all.body).json();
        assertTrue(o.toString(), o.getJSONArray("parts").getJSONObject(0).getString("note").contains("@Backup"));
        assertEquals(200, post("install", new JSONObject().put("id", o.getInt("id")).put("skins", new JSONArray().put("Mine"))).status);
        assertFalse(skins("Mine/Extra").exists());
        assertTrue(skins("@Backup/Mine/Extra/Extra.ini").exists() && skins("Mine/B/B.ini").exists());

        // not a package, and one that wants out of the folder
        Answer a = ask("upload", "nothing".getBytes());
        assertEquals(400, a.status);
        assertTrue(new String(a.body), new String(a.body).contains("skin package"));
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(b)) { for (String n : new String[]{"Evil/x.ini", "Evil/../../out.ini"}) { z.putNextEntry(new java.util.zip.ZipEntry(n)); z.write(65); } }
        o = ask("upload", b.toByteArray()).json();
        assertEquals(400, post("install", new JSONObject().put("id", o.getInt("id")).put("skins", new JSONArray().put("Evil"))).status);
        assertFalse(new File(app.getFilesDir(), "out.ini").exists() || skins("Evil").exists());
        for (String n : app.getCacheDir().list()) assertFalse(n, n.startsWith("pc"));
    }

    /** All fonts by name, those of the suite first, and their letters as pictures. */
    @Test public void fonts() throws Exception {
        assertEquals(401, ask("fonts?d=0&p=Mine/A/A.ini", null).status);
        enter();
        mine();
        skins("Mine/@Resources/Fonts").mkdirs();
        try (InputStream in = app.getAssets().open("fonts/selawk.ttf")) { Files.write(skins("Mine/@Resources/Fonts/x.ttf").toPath(), PackageTest.named(in.readAllBytes(), "My Own Font")); }
        JSONArray f = ask("fonts?d=0&p=Mine/A/A.ini", null).json().getJSONArray("fonts");
        assertEquals("My Own Font", f.getJSONObject(0).getString("name"));
        assertEquals("In this suite", f.getJSONObject(0).getString("where"));
        assertTrue(f.toString(), f.length() > 1 && f.getJSONObject(1).getString("name").equals("Segoe UI") && f.getJSONObject(0).getBoolean("latin"));
        assertFalse(ask("fonts?d=0&p=Drizzle/Clock/Clock.ini", null).json().toString().contains("My Own Font"));
        JSONArray l = post("letters", new JSONObject().put("d", 0).put("p", "Mine/A/A.ini").put("names", new JSONArray().put("My Own Font").put("No Such Font"))).json().getJSONArray("letters");
        android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeByteArray(java.util.Base64.getDecoder().decode(l.getString(0)), 0, java.util.Base64.getDecoder().decode(l.getString(0)).length);
        assertTrue(b.getWidth() > 100 && b.getHeight() == 72);
        assertEquals(2, l.length());
    }

    /** The browser names a page by its number in the index, and there is no other way to a page. */
    @Test public void manual() throws Exception {
        assertEquals(401, ask("manual?page=0&id=Refresh", null).status);
        JSONObject index = ask("manual.json", null).json();
        assertTrue(index.getJSONArray("pages").getString(0).startsWith("manual/"));
        enter();
        for (String p : new String[]{"-1", "9999", "https://example.com/", ""}) assertEquals(p, 400, ask("manual?id=x&page=" + p, null).status);
        // what was loaded before is there without a network
        File kept = new File(app.getCacheDir(), "manual/" + index.getJSONArray("pages").getString(0).replace('/', '_') + ".html");
        kept.getParentFile().mkdirs();
        Files.write(kept.toPath(), "<dl><dt id=\"Refresh\"><code>!Refresh</code></dt><dd>Again</dd></dl>".getBytes());
        assertEquals("[[\"dt\",[\"code\",\"!Refresh\"]],[\"dd\",\"Again\"]]", ask("manual?page=0&id=Refresh", null).json().getJSONArray("nodes").toString());
    }

    /** What the page needs to find where a variable is really set: the last file that has it counts, as in Rainmeter. */
    @Test public void textsOfASkin() throws Exception {
        enter();
        mine();
        file("Mine/A/A.ini", "[Variables]\r\nRed=1,2,3\r\n@Include=#@#One.inc\r\n@Include2=#ROOTCONFIGPATH#Shared\\Colors.inc\r\nBlue=0,0,255\r\n[M]\r\nMeter=String\r\n");
        JSONObject o = ask("texts?d=0&p=Mine/A/A.ini", null).json(), from = o.getJSONObject("from");
        assertEquals(4, o.getJSONArray("files").length());
        assertEquals("Mine/A/A.ini", o.getJSONArray("files").getJSONObject(0).getString("p"));
        assertTrue(o.getJSONArray("files").getJSONObject(0).getString("text").startsWith("[Variables]\nRed="));
        assertEquals("Mine/Shared/Colors.inc", from.getString("variables\nred"));
        assertEquals("Mine/@Resources/Deep/Two.inc", from.getString("variables\nsize"));
        assertEquals("Mine/A/A.ini", from.getString("m\nmeter"));
        assertEquals("Mine/A/A.ini", from.getString("variables\nblue"));
    }

    /** Refresh starts the preview's own skin over: a counter in it begins again. */
    @Test public void refreshed() throws Exception {
        enter();
        file("Mine/Count/Count.ini", "[Rainmeter]\nUpdate=100\nDynamicWindowSize=1\n[N]\nMeasure=Calc\nFormula=N+1\n[M]\nMeter=Image\nSolidColor=255,0,0\nW=([N]+5)\nH=10\nDynamicVariables=1\n");
        String w = "d=0&p=Mine/Count/Count.ini";
        int first = ask("look?" + w, null).json().getInt("w"), later = first;
        for (int i = 0; i < 6; i++) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(1)); later = ask("look?" + w, null).json().getInt("w"); }
        assertTrue(first + " to " + later, later > first);
        assertTrue(ask("look?anew=1&" + w, null).json().getInt("w") < later);
    }

    @Test public void droppedFiles() throws Exception {
        enter();
        JSONArray f = post("there", new JSONObject().put("d", 0).put("files", new JSONArray().put("Drizzle/Clock/Clock.ini").put("New/New.ini").put("New/x.exe").put("New/../../x.ini"))).json().getJSONArray("files");
        assertTrue(f.toString(), f.getJSONObject(0).getBoolean("there") && !f.getJSONObject(1).getBoolean("there") && f.getJSONObject(2).has("no") && f.getJSONObject(3).has("no"));
        assertEquals(200, ask("add?d=0&more=1&force=1&p=New/New.ini", "[Rainmeter]\n[M]\nMeter=String\nText=New\n".getBytes()).status);
        assertEquals(200, post("refresh", new JSONObject()).status);
        assertTrue(ask("look?d=0&p=New/New.ini", null).json().has("png"));
    }

    @Test public void onThePhone() throws Exception {
        PcActivity a = Robolectric.buildActivity(PcActivity.class).setup().get();
        assertNotNull(text(a.getWindow().getDecorView(), s.code.substring(0, 3) + " " + s.code.substring(3)));
        text(a.getWindow().getDecorView(), "Turn off").performClick();
        ShadowLooper.idleMainLooper();
        assertNull(PcServer.on);
        assertNotNull(text(a.getWindow().getDecorView(), "Turn on"));

        // the button on the start page is lit while it is on, and opens this page and turns it on
        org.robolectric.android.controller.ActivityController<MainActivity> home = Robolectric.buildActivity(MainActivity.class).setup();
        TextView pc = home.get().getWindow().getDecorView().findViewWithTag("pc");
        assertEquals("PC editor", pc.getContentDescription());
        pc.performClick();
        android.content.Intent i = org.robolectric.Shadows.shadowOf(home.get()).getNextStartedActivity();
        assertEquals(PcActivity.class.getName(), i.getComponent().getClassName());
        assertTrue(i.getBooleanExtra("on", false));
        PcServer.on = s = new PcServer(d, InetAddress.getByName("127.0.0.1"), 0);
        home.pause().resume();
        assertEquals("PC editor, on", pc.getContentDescription());
        s.stop("");
        ShadowLooper.idleMainLooper();
        assertEquals("PC editor", pc.getContentDescription());
        // without a network it says why, and nothing is on
        PcActivity b = Robolectric.buildActivity(PcActivity.class, i).setup().get();
        if (PcServer.on == null) assertNotNull(text(b.getWindow().getDecorView(), "Turn on")); else PcServer.on.stop("");
    }
    private static TextView text(android.view.View v, String s) {
        if (v instanceof TextView && ((TextView) v).getText().toString().equals(s)) return (TextView) v;
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) { TextView t = text(((android.view.ViewGroup) v).getChildAt(i), s); if (t != null) return t; }
        return null;
    }
}
