package app.drizzle.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** The log as Rainmeter keeps it, and what skins put in it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class LogTest {
    private static List<String> lines(Log l) {
        List<String> out = new ArrayList<>();
        for (Log.Entry e : l.entries()) out.add(0, e.toString().replaceFirst("\\(\\d\\d:\\d\\d:\\d\\d\\.\\d{3}\\) ", ""));
        return out;
    }

    @Test public void logBang() throws Exception {
        Desk d = new Desk(false);
        Skin s = d.write("[Rainmeter]\n[T]\nMeter=String\nText=x");
        s.run("[!Log \"one two\"][!Log a Error][!Log a Warning][!Log a debug][!Log a Error][!Log a Loud]", null);
        assertEquals(List.of("NOTE Test\\t.ini: Refreshing skin", "NOTE Test\\t.ini: one two", "ERRO Test\\t.ini: a", "WARN Test\\t.ini: a", "DBUG Test\\t.ini: a", "ERRO Test\\t.ini: a", "ERRO Test\\t.ini: !Log: Invalid type"), lines(d.log));
    }

    @Test public void problems() throws Exception {
        Desk d = new Desk(false);
        Skin s = d.write("[Rainmeter]\n[I]\nMeasure=SysInfo\nSysInfoType=IDLE_TIME\n[N]\nMeasure=Plugin\nPlugin=Plugins\\Lights.dll\n[C]\nMeasure=Calc\nFormula=1 +\n[T]\nMeter=String\nText=x\n[R]\nMeter=Svg");
        s.run("[!Nonsense2][!Nonsense][!HideMeter Z][!CommandMeasure Z a][!SetVariable][!Redraw Other][!CommandMeasure C a]", null);
        List<String> l = lines(d.log);
        String t = "Test\\t.ini";
        for (String e : new String[]{"WARN " + t + " - [I]: Android doesn't give SysInfo idle_time", "ERRO " + t + " - [N]: Measure=Plugin, Plugin=Plugins\\Lights.dll isn't supported on Android", "ERRO " + t + " - [R]: Meter=Svg isn't supported on Android",
                "ERRO " + t + ": Invalid bang: !Nonsense", "ERRO " + t + ": !HideMeter: [Z] not found", "WARN " + t + ": !CommandMeasure: [Z] not found",
                "ERRO " + t + ": !SetVariable: Incorrect number of arguments", "WARN " + t + ": !Redraw: Skin \"Other\" is not active", "WARN " + t + " - [C]: !CommandMeasure: Not supported"}) assertTrue(e + " in " + l, l.contains(e));
        assertTrue(l.toString(), l.stream().anyMatch(e -> e.startsWith("ERRO " + t + " - [C]: Calc: ")));
        s.run("[!HideMeter Z][!HideMeter Z]", null);
        assertEquals("counted, not repeated", 3, d.log.entries().get(0).times);
    }

    @Test public void debugMode() throws Exception {
        Desk d = new Desk(false);
        String text = "[Rainmeter]\nBlur=1\n[C]\nMeasure=Calc\nFormula=1\n[S]\nTrailingSpaces=1\nFontSize=10\n[T]\nMeter=String\nMeterStyle=S\nText=x\nClipString=2\nLeftMouseUpAction=[!Log hit]\nW=50\nH=50";
        d.write(text);
        assertTrue(lines(d.log).stream().noneMatch(e -> e.startsWith("DBUG")));
        d.log.debug = true;
        Skin s = d.write(text);
        s.tap(5, 5);
        List<String> l = lines(d.log);
        assertTrue(l.toString(), l.contains("DBUG Test\\t.ini: Reading file: S:\\Skins\\Test\\t.ini"));
        assertTrue(l.toString(), l.contains("DBUG Test\\t.ini - [Rainmeter]: Options without effect here: Blur"));
        assertTrue(l.toString(), l.contains("DBUG Test\\t.ini - [T]: Tap at 5,5: [!Log hit]"));
        assertFalse(l.toString(), l.stream().anyMatch(e -> e.contains("- [C]: Options")));
    }

    @Test public void theSuiteInDebugMode() throws Exception {
        Desk d = new Desk();
        d.log.debug = true;
        for (String[] s : PictureTest.ALL) d.w11(s[0], s[1]);
        for (Log.Entry e : d.log.entries()) assertTrue(e.toString(), e.level != Log.Level.ERROR && (e.level != Log.Level.WARNING || e.source.contains("Drive") && e.message.endsWith("drive speeds")));
    }

    @Test public void values() throws Exception {
        Desk d = new Desk(false);
        Skin s = d.write("[Rainmeter]\n[Variables]\nMyName=Seven\n[C]\nMeasure=Calc\nFormula=7/2\nMaxValue=10\n[S]\nMeasure=String\nString=#MyName#\n[T]\nMeter=String\nText=x");
        assertEquals("3.5", s.measureValues().get(0).number);
        assertEquals("Min value: 0\nMax value: 10", s.measureValues().get(0).more);
        assertEquals("Seven", s.measureValues().get(1).text);
        assertEquals("MyName", s.variableValues().get(0).name);
        assertEquals("Seven is 3.5", s.evaluate("#MyName# is [C]", false));
        assertEquals("7", s.evaluate("C * 2", true));
        assertTrue(s.evaluate("C *", true).startsWith("Formula failed to parse: "));
        s.run("[!SetVariable NewOne 1][!About][!Debug Skin Test][!About Skins]", null);
        assertEquals("NewOne", s.variableValues().get(1).name);
        assertEquals(List.of("about ", "about Skin Test", "about Skins"), d.ran);
    }

    @Test public void theFile() throws Exception {
        File f = Files.createTempFile("log", ".log").toFile();
        Log l = new Log(f);
        l.error("a", "not in the file");
        l.toFile(true);
        l.warning("Suite\\Skin\\skin.ini - [M]", "żółw");
        l.waitForFile();
        assertTrue(l.fileText(1000), l.fileText(1000).matches("WARN \\(\\d\\d:\\d\\d:\\d\\d\\.\\d{3}\\) Suite\\\\Skin\\\\skin\\.ini - \\[M]: żółw\n"));
        String big = "x".repeat(Log.LONGEST);
        for (int i = 0; i < 600; i++) l.notice("", i + big);
        l.waitForFile();
        assertTrue("" + f.length(), f.length() <= Log.BIGGEST + 5000);
        assertTrue(l.fileText(10000).contains("599x"));
        assertTrue(l.fileText(Integer.MAX_VALUE).startsWith("NOTE ("));
        assertEquals(Log.MOST, l.entries().size());
        l.deleteFile();
        assertFalse(f.exists() || l.toFile());
    }
}
