package app.drizzle.engine;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** WebParser with a small web server. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class WebTest {
    private Desk d;
    private TinyServer server;
    private String at;
    private final List<String> asked = java.util.Collections.synchronizedList(new ArrayList<>());
    private volatile String page = "<title>News &amp; weather</title><temp>21</temp><wind>7</wind><img src=\"/a.png\">";

    @Before public void start() throws Exception {
        d = new Desk(false);
        server = new TinyServer((p, h, a) -> {
            asked.add(p + " " + h.get("User-Agent") + " " + h.get("X-Key"));
            if (p.equals("/moved")) a.send(302, new byte[0], "Location: /page");
            else if (p.equals("/round")) a.send(302, new byte[0], "Location: /round");
            else if (p.equals("/huge")) { java.io.OutputStream o = a.start(200); byte[] b = new byte[1 << 20]; for (int i = 0; i < 40; i++) o.write(b); }
            else a.send(p.equals("/gone") ? 404 : 200, p.equals("/a.png") ? new byte[]{1, 2, 3} : page.getBytes("UTF-8"));
        });
        at = server.at;
    }
    @After public void stop() throws Exception { server.close(); }

    private Skin skin(String more) throws Exception {
        Skin s = d.write("[Rainmeter]\n[W]\nMeasure=WebParser\nUrl=" + at + "/page\nRegExp=(?siU)<title>(.*)</title>.*<temp>(.*)</temp>.*<img src=\"(.*)\"\nStringIndex=1\n" + more + "\n[M]\nMeter=String\nMeasureName=W");
        d.settle(0);
        s.update();
        return s;
    }
    private static String text(Skin s, String m) { return s.measure(m).string(0, 1, -1, false); }
    private String said() { return d.log.entries().stream().map(e -> e.message).collect(java.util.stream.Collectors.joining("\n")); }

    @Test public void partsOfAPage() throws Exception {
        Skin s = skin("DecodeCharacterReference=1\nHeader=X-Key: 7\nFinishAction=[!Log \"done [W]\"]\nDynamicVariables=1\n"
                + "[T]\nMeasure=WebParser\nUrl=[W]\nStringIndex=2\n[P]\nMeasure=Plugin\nPlugin=Plugins\\WebParser.dll\nUrl=[W]\nStringIndex=3\nDownload=1\nFinishAction=[!Log got]\n[F]\nMeasure=Calc\nFormula=T*2");
        assertEquals("News & weather", s.shown("M"));
        assertEquals("21", text(s, "T"));
        assertEquals(42, s.measure("F").value(), 0);
        assertEquals(List.of("/page Rainmeter WebParser plugin 7", "/a.png Rainmeter WebParser plugin null"), asked);
        String file = text(s, "P");
        assertTrue(file, file.startsWith("S:\\Cache\\") && file.endsWith("a.png"));
        File f = d.files.find(file);
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(f.toPath()));
        assertTrue(said(), said().contains("done News & weather") && said().contains("got"));
        s.close();
        assertFalse("only kept while it shows", f.exists());
    }

    @Test public void howOften() throws Exception {
        Skin s = skin("");
        for (int i = 0; i < 598; i++) { d.settle(1000); s.update(); }
        assertEquals("every ten minutes when the skin says nothing", 1, asked.size());
        for (int i = 0; i < 5; i++) { d.settle(1000); s.update(); }
        assertEquals(2, asked.size());
        d.settle(3_600_000);        // the screen was off
        s.update();
        d.settle(0);
        assertEquals("new right after it's on again", 3, asked.size());
        s.run("[!CommandMeasure W Update]", null);
        s.update();
        assertEquals("at once when the skin says so", 4, asked.size());
    }

    @Test public void noSkinHammersASite() {
        for (String h : new String[]{"localhost", "127.0.0.1", "192.168.1.5", "nas", "nas.local"}) assertTrue(h, Web.atHome("http://" + h + "/x"));
        for (String h : new String[]{"example.com", "172.32.0.1", "8.8.8.8", "[2001:db8::1]"}) assertFalse(h, Web.atHome("https://" + h + "/x"));
        assertEquals(15, Web.GAP);
    }

    @Test public void json() throws Exception {
        page = "{\"now\":{\"temp\":21.50,\"big\":12345678,\"sky\":\"clear\"},\"days\":[{\"max\":1},{\"max\":2,\"a/b\":true}]}";
        Skin s = d.write("[W]\nMeasure=WebParser\nUrl=" + at + "/json\nJsonPointer=/now\n[T]\nMeasure=WebParser\nUrl=[W]\nJsonPointer=/temp\n[S]\nMeasure=WebParser\nUrl=[W]\nJsonPointer=/sky\n[N]\nMeasure=WebParser\nUrl=[W]\nJsonPointer=/none\nErrorString=nothing\n[M]\nMeter=String\nText=x");
        d.settle(0);
        assertEquals("21.5", text(s, "T"));
        assertEquals("clear", text(s, "S"));
        assertEquals("nothing", text(s, "N"));
        s = d.write("[W]\nMeasure=WebParser\nUrl=" + at + "/json\nJsonPointer=1\n[T]\nMeasure=WebParser\nUrl=[W]\nJsonPointer=/days/1/max\n[S]\nMeasure=WebParser\nUrl=[W]\nJsonPointer=/days/1/a~1b\n[M]\nMeter=String\nText=x");
        d.settle(0);
        assertEquals("2", text(s, "T"));
        assertEquals("true", text(s, "S"));
    }

    @Test public void partsOfParts() throws Exception {
        page = "<ul><li>one</li><li>two</li></ul>";
        Skin s = d.write("[W]\nMeasure=WebParser\nUrl=" + at + "/moved\nRegExp=(?siU)<ul>(.*)</ul>\n[T]\nMeasure=WebParser\nUrl=[W]\nRegExp=(?siU)<li>(.*)</li>.*<li>(.*)</li>\nStringIndex=1\nStringIndex2=2\n[M]\nMeter=String\nText=x");
        d.settle(0);
        assertEquals("two", text(s, "T"));
        assertEquals("a redirect is followed", 2, asked.size());
    }

    @Test public void whatGoesWrong() throws Exception {
        d.write("[W]\nMeasure=WebParser\nUrl=" + at + "/page\nRegExp=nope(.*)\nErrorString=none\nOnRegExpErrorAction=[!Log changed]\nFinishAction=[!Log fine]\n[M]\nMeter=String\nMeasureName=W");
        d.settle(0);
        assertTrue(said(), said().contains("RegExp matching error (-1)") && said().contains("changed") && !said().contains("fine"));
        for (String[] c : new String[][]{{"http://127.0.0.1:1/x", "(Fetch error)"}, {"ftp://127.0.0.1/x", "Not a web address"}, {at + "/round", "Too many redirects"}, {at + "/huge", "More than 8 MB"}, {"file://#SKINSPATH#../../etc/passwd", "File not found"}, {"file:///etc/passwd", "File not found"}}) {
            d.log.clear();
            d.write("[W]\nMeasure=WebParser\nUrl=" + c[0] + "\nOnConnectErrorAction=[!Log offline]\n[M]\nMeter=String\nText=x");
            d.settle(0);
            assertTrue(c[0] + ": " + said(), said().contains(c[1]) && said().contains("offline"));
        }
        d.log.clear();
        page = "a".repeat(100_000) + "b";
        long t = System.nanoTime();
        Skin s = d.write("[W]\nMeasure=WebParser\nUrl=" + at + "/slow\nRegExp=^(a+)+$\nErrorString=none\n[M]\nMeter=String\nMeasureName=W");
        d.settle(0);
        s.update();
        assertEquals("none", s.shown("M"));
        assertTrue(said(), said().contains("takes too long"));
        assertTrue("" + (System.nanoTime() - t) / 1e9, System.nanoTime() - t < 20e9);
    }

    /** A page can't put actions into a skin. */
    @Test public void aPageIsOnlyText() throws Exception {
        page = "<title>x\"][!Log bad][\"</title><temp>1</temp><img src=\"b\">";
        Skin s = skin("FinishAction=[!SetOption M Text \"[W]\"][!SetVariable V \"[W]\"]");
        assertFalse(said(), said().lines().anyMatch(l -> l.equals("bad")));
        assertEquals("x\"][!Log bad][\"", s.parser.variable("V"));
    }

    @Test public void downloads() throws Exception {
        Skin s = d.write("[W]\nMeasure=WebParser\nUrl=" + at + "/a.png\nDownload=1\nDownloadFile=pictures\\today.png\nFinishAction=[!Log saved]\n[X]\nMeasure=WebParser\nUrl=" + at + "/gone\nDownload=1\nOnDownloadErrorAction=[!Log lost]\n"
                + "[O]\nMeasure=WebParser\nUrl=" + at + "/a.png\nDownload=1\nDownloadFile=..\\..\\..\\..\\out.png\n[M]\nMeter=String\nMeasureName=W");
        d.settle(0);
        s.update();
        assertEquals("S:\\Skins\\Test\\DownloadFile\\pictures\\today.png", s.shown("M"));
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(new File(d.files.dir, "Test/DownloadFile/pictures/today.png").toPath()));
        assertTrue(said(), said().contains("saved") && said().contains("lost") && said().contains("Download failed: The server answered 404") && said().contains("Not in the skins folder"));
    }

    @Test public void filesAndLetters() throws Exception {
        d.put("data.txt", "\uFEFFgrün 5".getBytes("UTF-16LE"));
        d.put("old.txt", new byte[]{(byte) 0xA3, 'x'});
        Skin s = d.write("[W]\nMeasure=WebParser\nUrl=file://#CURRENTPATH#data.txt\nRegExp=(?s)(.*) \\d\nStringIndex=1\n[P]\nMeasure=WebParser\nUrl=file://#CURRENTPATH#old.txt\nRegExp=(.*)\nCodePage=1250\n[M]\nMeter=String\nText=x");
        d.settle(0);
        assertEquals("grün", text(s, "W"));
        assertEquals("Łx", text(s, "P"));
        assertEquals("é€<&nope;é&#x;", Entities.decode("&eacute;&euro;&lt;&nope;&#233;&#x;", 1, false));
        assertEquals("&eacute;é", Entities.decode("&eacute;&#233;", 2, false));
        assertEquals("aé", Entities.decode("a\\u00e9", 0, true));
    }
}
