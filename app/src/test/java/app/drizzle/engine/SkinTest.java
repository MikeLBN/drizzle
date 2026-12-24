package app.drizzle.engine;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.List;

/** Rules other skins rely on, with small skins written for each. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class SkinTest {
    private Desk d;
    @Before public void desk() throws Exception { d = new Desk(false); }

    private String text(String options) throws Exception { return d.write("[Rainmeter]\n[Variables]\nA=5\nName=A\nB=#A#0\n[M]\nMeasure=Calc\nFormula=1234.5\nMaxValue=2469\n[S]\nMeasure=String\nString=x.y\n[T]\nMeter=String\nMeasureName=M\n" + options).shown("T"); }

    @Test public void variables() throws Exception {
        assertEquals("50 5 #A# #None#", text("Text=#B# [#[#Name]] #*A*# #None#"));
        assertEquals("€", text("Text=[\\8364]"));
    }

    @Test public void sectionVariables() throws Exception {
        assertEquals("1234.5|1234.50|50|50.0|1.2|2469|x\\.y|[Nope]|[M]", text("DynamicVariables=1\nText=[M]|[M:2]|[M:%]|[M:%,1]|[M:/1000,1]|[M:MaxValue]|[S:EscapeRegExp]|[Nope]|[*M*]"));
    }

    @Test public void numbers() throws Exception {
        assertEquals("1234", text(""));             // Rainmeter rounds halves to even here
        assertEquals("1.2", text("Scale=1000.0"));     // a scale with a point gives one decimal
        assertEquals("1", text("Scale=1000"));
        assertEquals("50%", text("Percentual=1\nPostfix=%"));
        assertEquals("1.2 k", text("AutoScale=1\nNumOfDecimals=1"));
        assertEquals("X: 1234.50", text("Prefix=\"X: \"\nNumOfDecimals=2"));
    }

    @Test public void substitute() throws Exception {
        assertEquals("one two", d.write("[Rainmeter]\n[S]\nMeasure=String\nString=1 2\nSubstitute=\"1\":\"one\",\"2\":\"two\"\n[T]\nMeter=String\nMeasureName=S").shown("T"));
        assertEquals("none", d.write("[Rainmeter]\n[S]\nMeasure=String\nString=\nSubstitute=\"\":\"none\"\n[T]\nMeter=String\nMeasureName=S").shown("T"));
        assertEquals("b-a", d.write("[Rainmeter]\n[S]\nMeasure=String\nString=a-b\nRegExpSubstitute=1\nSubstitute=\"^(.)-(.)$\":\"\\2-\\1\"\n[T]\nMeter=String\nMeasureName=S").shown("T"));
        assertEquals("ab", d.write("[Rainmeter]\n[S]\nMeasure=String\nString=a b\nSubstitute=\" \":\"\"\n[T]\nMeter=String\nMeasureName=S").shown("T"));
    }

    @Test public void actions() throws Exception {
        Skin s = d.write("[Rainmeter]\n[Variables]\nN=0\n[C]\nMeasure=Calc\nFormula=Counter\nIfCondition=C = 2\nIfTrueAction=[!SetVariable N \"two words\"][!SetOption T Text \"#*N*#\"]\nIfFalseAction=[!Log no]\n[T]\nMeter=String\nText=start\n");
        assertEquals("start", s.shown("T"));
        s.update();
        assertEquals("two words", s.shown("T"));
        s.run("[!HideMeter T][!ToggleMeter T][!SetOption T X (2*3)][!UpdateMeter T][!Redraw]", null);
        assertEquals(6, s.place("T")[0]);
        s.run("[!SetVariable N 1][!Delay 500][!SetVariable N 2]", null);
        assertEquals("1", s.parser.variable("N"));
        d.later.get(0).run();
        assertEquals("2", s.parser.variable("N"));
        assertEquals(List.of(), s.messages());
        assertEquals("no", d.log.entries().get(0).message);
    }

    @Test public void arguments() throws Exception {
        Skin s = d.write("[Rainmeter]\n[T]\nMeter=String\nText=x");
        assertEquals("[a, b c, , d\"e f\"]", s.args("a \"b c\" \"\" \"\"\"d\"e f\"\"\"\"", null).toString());
    }

    @Test public void relativePlaces() throws Exception {
        Skin s = d.write("[Rainmeter]\n[A]\nMeter=Bar\nX=10\nY=5\nW=100\nH=20\n[B]\nMeter=Bar\nX=3r\nY=4R\nW=10\nH=10\n[C]\nMeter=Bar\nX=2R\nY=r\nW=10\nH=10\n");
        assertArrayEquals(new int[]{13, 29, 10, 10}, s.place("B"));
        assertArrayEquals(new int[]{25, 29, 10, 10}, s.place("C"));
        assertEquals(110, s.width);
        assertEquals(39, s.height);
    }

    @Test public void inlineRanges() throws Exception {
        Regex p = Regex.of("(?:GB|%|free|(R )|(W ))");
        StringBuilder b = new StringBuilder();
        String t = "R 5GB W 1%";
        for (int[] r : TextLine.ranges(t, p)) b.append('<').append(t, r[0], r[1]).append('>');
        assertEquals("<R ><GB><W ><%>", b.toString());
    }

    @Test public void colors() throws Exception {
        Parser p = d.write("[Rainmeter]\n[T]\nMeter=String\nText=x").parser;
        assertEquals(0x23A1C6EA, p.toColor("161, 198, 234,35"));
        assertEquals(0xFFFF8000, p.toColor("FF8000"));
        assertEquals(0x80FF8000, p.toColor("FF800080"));
        assertEquals(0xFF0A1414, p.toColor("(5*2),20,20"));
    }

    @Test public void whatIsMissingIsSaid() throws Exception {
        Skin s = d.write("[Rainmeter]\n[W]\nMeasure=RecycleManager\n[T]\nMeter=String\nMeasureName=W\n[R]\nMeter=Svg\n");
        assertEquals("–", s.shown("T"));
        assertEquals(2, s.messages().size());
        assertTrue(s.messages().toString(), s.messages().get(0).contains("Measure=RecycleManager isn't supported"));
    }

    @Test public void whatIsMissingIsFoundWithoutRunning() throws Exception {
        Desk d = new Desk(false);
        java.io.File dir = new java.io.File(d.files.dir, "Test");
        dir.mkdirs();
        java.nio.file.Files.write(new java.io.File(dir, "t.ini").toPath(), ("[Rainmeter]\nOnRefreshAction=[!WriteKeyValue A B C]\n[Metadata]\nName=A name\nAuthor=Me | You\n[Variables]\nP=AudioLevel\n[A]\nMeasure=Plugin\nPlugin=Plugins\\#P#.dll\n"
                + "[B]\nMeasure=RecycleManager\n[C]\nMeasure=CPU\n[D]\nMeasure=UsageMonitor\nAlias=GPU\n[E]\nMeasure=SysInfo\nSysInfoType=IDLE_TIME\n[M]\nMeter=Svg\n[N]\nMeter=String\nText=x").getBytes());
        Skin.Look l = Skin.look(d, d.files, "Test", "t.ini");
        assertEquals("[Plugins\\AudioLevel.dll, RecycleManager, UsageMonitor: GPU, SysInfo idle_time, Svg meter]", l.missing.toString());
        assertEquals("A name", l.metadata.get("name"));
        assertEquals(null, l.error);
        assertTrue(d.log.entries().isEmpty() && d.ran.isEmpty());
    }

    @Test public void theSuiteOnAPhone() throws Exception {
        Desk d = new Desk();
        d.phone.read = d.phone.write = Double.NaN;
        for (String[] s : PictureTest.ALL) assertEquals(s[0], s[0].startsWith("Drive") ? "[UsageMonitor: drive speeds]" : "[]", Skin.look(d, d.files, "HistogramW11\\" + s[0], s[1]).missing.toString());
        assertEquals(List.of(), d.log.entries());
    }

    @Test public void appBangs() throws Exception {
        Desk d = new Desk(false);
        Skin s = d.write("[M]\nMeter=String\nText=x");
        s.run("[!LoadLayout \"My layout\"][!SetZoomFactor 1.5][!SetWallpaper t.ini Fit]", null);
        assertEquals("[layout My layout, zoom 150.0, wallpaper t.ini fit]", d.ran.toString());
    }
}
