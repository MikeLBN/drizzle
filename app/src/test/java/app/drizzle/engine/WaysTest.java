package app.drizzle.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.nio.file.Files;
import java.util.stream.Collectors;

/** The ways people write skins, from a walk through Rainmeter's source, and not from the skins that ship with the app. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class WaysTest {
    private static final String BOX = "Meter=Image\nW=40\nH=40\nSolidColor=255,255,255\n";
    private Desk d;
    @Before public void desk() throws Exception { d = new Desk(false); }
    private static String text(Skin s, String m) { return s.measure(m).string(0, 1, -1, false); }
    private String said() { return d.log.entries().stream().map(e -> e.message).collect(Collectors.joining("\n")); }
    private String ran() { String r = d.ran.toString(); d.ran.clear(); return r; }

    /** The same action, however it's written, on every meter that has a size. */
    @Test public void everyMeterTakesEveryClick() throws Exception {
        d.put("i.png", DrawTest.png(90, 30, (c, p) -> c.drawColor(-1)));
        String[] meters = {"String\nText=Hello there\nFontSize=20", "Image\nSolidColor=1,2,3\nW=40\nH=40", "Image\nImageName=i", "Bar\nMeasureName=C\nW=40\nH=40", "Line\nMeasureName=C\nW=40\nH=40", "Histogram\nMeasureName=C\nW=40\nH=40",
                "Roundline\nMeasureName=C\nW=40\nH=40", "Shape\nShape=Rectangle 0,0,40,40", "Rotator\nMeasureName=C\nImageName=i\nW=40\nH=40", "Bitmap\nMeasureName=C\nBitmapImage=i\nBitmapFrames=3", "Button\nButtonImage=i"};
        String[] actions = {"[!SetClip A]", "!SetClip A", "!SetClip \"A\"", "[!SetClip \"A\"]", "!RainmeterSetClip A", "[!RainmeterSetClip \"A\"]", "!Execute [!SetClip A]", "!RainmeterExecute [!SetClip A]", "  [!SetClip A]  ", "\"!SetClip A\"", "[!SETCLIP \"\"\"A\"\"\"]"};
        for (String m : meters) for (String key : new String[]{"LeftMouseUpAction", "LeftMouseDownAction", "LeftMouseDoubleClickAction", "leftmouseupaction", "RightMouseUpAction", "MouseOverAction"}) {
            Skin s = d.write("[Rainmeter]\nUpdate=-1\n[C]\nMeasure=Calc\nFormula=1\n[M]\nMeter=" + m + "\n" + key + "=!SetClip A\n");
            s.update();
            Skin.Spot at = s.spots(9).get(0);
            s.tap(at.x, at.y);
            assertEquals(m + " " + key, "[copy A]", ran());
        }
        for (String a : actions) {
            Skin s = d.write("[M]\n" + BOX + "LeftMouseUpAction=" + a + "\n");
            s.tap(5, 5);
            assertEquals(a, "[copy A]", ran());
        }
    }

    @Test public void otherMouseButtons() throws Exception {
        Skin s = d.write("[Rainmeter]\nMiddleMouseUpAction=[!SetClip middle]\n[A]\n" + BOX + "LeftMouseUpAction=[!SetClip left]\nRightMouseDownAction=[!SetClip right]\nX2MouseUpAction=[!SetClip forward]\n[B]\n" + BOX + "X=100\nRightMouseUpAction=[!SetClip only]\n");
        s.tap(5, 5);
        s.tap(105, 5);
        assertEquals("[copy left, copy only]", ran());
        for (String[] k : s.otherButtons(5, 5)) s.press(k[1], 5, 5);
        assertEquals("[copy right, copy middle, copy forward]", ran());
        assertEquals(2, s.otherButtons(105, 5).size());
        s.run("[!DisableMouseAction A RightMouseDownAction]", null);
        assertEquals(2, s.otherButtons(5, 5).size());
        // sideways wheels count as a wheel
        s = d.write("[A]\nMeter=Image\nSolidColor=1,1,1\nW=90\nH=30\nMouseScrollLeftAction=[!SetClip l]\nMouseScrollRightAction=[!SetClip r]\n");
        s.tap(5, 5);
        s.tap(85, 5);
        assertEquals("[copy l, copy r]", ran());
    }

    /** A phone has no mouse that rests on something, so the menu of a held skin shows them. */
    @Test public void toolTips() throws Exception {
        Skin s = d.write("[C]\nMeasure=Calc\nFormula=1536\n[A]\nMeasureName=C\nToolTipTitle=Sent\nToolTipText=%1 bytes\n" + BOX + "[B]\nToolTipText=No\nToolTipHidden=1\n" + BOX + "X=100\n");
        s.update();
        assertEquals("Sent\n1536 bytes", s.tip(5, 5));
        assertEquals("", s.tip(105, 5));
    }

    @Test public void focusAndWake() throws Exception {
        Skin s = d.write("[Rainmeter]\nOnFocusAction=[!SetClip on]\nOnUnfocusAction=[!SetClip off]\nOnWakeAction=[!SetClip awake]\n[A]\n" + BOX);
        s.tap(5, 5);
        s.tap(6, 6);
        s.focus(false);
        s.focus(false);
        s.woke();
        assertEquals("[copy on, copy off, copy awake]", ran());
    }

    @Test public void paths() throws Exception {
        d.put("@Resources/img/a.png", DrawTest.png(30, 10, (c, p) -> c.drawColor(-1)));
        d.put("@Resources/more.inc", "[Variables]\nFrom=file\n".getBytes());
        File out = Files.createTempDirectory("phone").toFile();
        Files.write(new File(out, "b.png").toPath(), DrawTest.png(20, 10, (c, p) -> c.drawColor(-1)));
        d.phone.music = out;
        for (String p : new String[]{"#@#img\\a.png", "#@#/img/a.png", "#@#img/a", "@Resources\\img\\a", "..\\Test\\@Resources\\img\\a.png", "../Test/@Resources//img/A.PNG", ".\\@Resources\\img\\a.png", "#ROOTCONFIGPATH#@Resources\\img\\a.png", "#CURRENTPATH#@Resources\\img\\a.png", "#SKINSPATH#Test\\x\\..\\@Resources\\img\\a.png", "\"#@#img\\a.png\""}) {
            Skin s = d.write("[Variables]\n@Include=#@#..\\@Resources\\more.inc\n[A]\nMeter=Image\nImageName=" + p + "\n");
            s.update();
            assertEquals(p + said(), 30, s.place("A")[2]);
            assertEquals("file", s.parser.variable("From"));
        }
        d.phone.at = p -> p.equals("D:\\Music\\b.png") ? new File(out, "b.png") : null;
        Skin s = d.write("[A]\nMeter=Image\nImagePath=..\\Test\\@Resources\\img\nImageName=a\n[B]\nMeter=Image\nImageName=D:\\Music\\b.png\n[C]\nMeter=Image\nImageName=..\\..\\..\\etc\\x.png\n");
        s.update();
        assertEquals(30, s.place("A")[2]);
        assertEquals("a picture of the phone's own", 20, s.place("B")[2]);
        assertEquals("nothing outside", 0, s.place("C")[2]);
    }

    @Test public void windowsVariables() throws Exception {
        Skin s = d.write("[U]\nMeasure=String\nString=%USERNAME% on %ComputerName% in %UserProfile%\\Pictures, 50% of %NOTHING%\n[W]\nMeasure=String\nString=[SkinW] [DisplayWorkAreaW] [DisplayCount] [SkinZoomFactor] [Nothing]\nDynamicVariables=1\n[A]\n" + BOX);
        s.update();
        s.update();
        assertEquals("Alex on Phone in C:\\Pictures, 50% of %NOTHING%", text(s, "U"));
        assertEquals("40 1080 1 1 [Nothing]", text(s, "W"));
    }

    /** Every bang that Rainmeter has is known, and says so when it does nothing here. */
    @Test public void everyBang() throws Exception {
        d.log.debug = true;
        String all = "Refresh Redraw Update SetUpdate|1000 ForceEnableVisibleMode Hide Show Toggle HideFade ShowFade ToggleFade FadeDuration|1 HideMeter|A ShowMeter|A ToggleMeter|A MoveMeter|1|1|A UpdateMeter|A DisableMouseAction|A|* ClearMouseAction|A|X1MouseUpAction EnableMouseAction|A|* ToggleMouseAction|A|* "
                + "DisableMeasure|M EnableMeasure|M ToggleMeasure|M PauseMeasure|M UnpauseMeasure|M TogglePauseMeasure|M UpdateMeasure|M PluginBang|K ShowBlur HideBlur ToggleBlur AddBlur|Rectangle RemoveBlur|Rectangle Move|1|1 SetAnchor|1|1 SetZoomFactor|1 ZPos|1 ChangeZPos|1 ClickThrough|1 Draggable|1 "
                + "SnapEdges|1 KeepOnScreen|1 AutoSelectScreen|1 SetTransparency|255 SetVariable|a|b SetOption|A|X|1 SetOptionGroup|G|X|1 HideMeterGroup|G ShowMeterGroup|G ToggleMeterGroup|G UpdateMeterGroup|G DisableMouseActionGroup|*|G ClearMouseActionGroup|X1MouseUpAction|G EnableMouseActionGroup|*|G "
                + "ToggleMouseActionGroup|*|G DisableMeasureGroup|G EnableMeasureGroup|G ToggleMeasureGroup|G PauseMeasureGroup|G UnpauseMeasureGroup|G TogglePauseMeasureGroup|G UpdateMeasureGroup|G SkinCustomMenu RefreshGroup|G UpdateGroup|G RedrawGroup|G HideGroup|G ShowGroup|G ToggleGroup|G HideFadeGroup|G "
                + "ShowFadeGroup|G ToggleFadeGroup|G ZPosGroup|1|G ClickThroughGroup|1|G DraggableGroup|1|G SnapEdgesGroup|1|G FadeDurationGroup|1|G KeepOnScreenGroup|1|G AutoSelectScreenGroup|1|G SetTransparencyGroup|255|G SetVariableGroup|a|b|G DisableMouseActionSkinGroup|*|G ClearMouseActionSkinGroup|*|G "
                + "EnableMouseActionSkinGroup|*|G ToggleMouseActionSkinGroup|*|G ActivateConfig|Test DeactivateConfig|Test ToggleConfig|Test|t.ini DeactivateConfigGroup|G LoadLayout|x SetClip|x SendKey|VolumeUp About Debug Manage SkinMenu TrayMenu ResetStats Log|x RefreshApp Quit Restart EditSkin LsBoxHook "
                + "SetWindowPosition|1|1 Skin:Load|Test Skin:Unload|Test Skin:Toggle|Test|t.ini Skin:Edit";
        for (String b : all.split(" ")) {
            d.skins.clear();
            Skin s = d.write("[Rainmeter]\nGroup=G\n[M]\nMeasure=Calc\nFormula=1\nGroup=G\n[A]\nGroup=G\n" + BOX);
            int before = said().length();
            StringBuilder c = new StringBuilder("!" + b.split("\\|")[0]);
            for (int i = 1; i < b.split("\\|").length; i++) c.append(" \"").append(b.split("\\|")[i]).append('"');
            s.run("[" + c + "]", null);
            assertFalse(b + ": " + d.log.entries().get(d.log.entries().size() - 1), d.log.entries().stream().anyMatch(e -> e.level == Log.Level.ERROR || e.level == Log.Level.WARNING));
        }
        Skin s = d.write("[A]\n" + BOX);
        s.run("[!SkinMenu]", null);
        assertTrue(ran().endsWith("manage]"));
    }

    @Test public void countersByOtherNames() throws Exception {
        String u = "\nMeasure=Plugin\nPlugin=UsageMonitor\n", p = "\nMeasure=Plugin\nPlugin=PerfMon.dll\n";
        Skin s = d.write("[Cpu]" + u + "Alias=CPU\n[Ram]" + u + "Alias=RAM\nIndex=0\n[Top]" + u + "Alias=CPU\nIndex=1\n[Total]" + u + "Category=Process\nCounter=% Processor Time\nName=_Total\n[Down]" + u + "Alias=NETDOWN\n"
                + "[P]" + p + "PerfMonObject=Processor Information\nPerfMonCounter=% Processor Time\nPerfMonInstance=_Total\n[Free]" + p + "PerfMonObject=Memory\nPerfMonCounter=Available MBytes\n[Up]" + p + "PerfMonObject=System\nPerfMonCounter=System Up Time\n"
                + "[Adv]\nMeasure=Plugin\nPlugin=AdvancedCPU\n[W]\nMeasure=Plugin\nPlugin=WiFiStatus\nWiFiInfoType=PHY\n[Dom]\nMeasure=SysInfo\nSysInfoType=DOMAIN_NAME\n[A]\n" + BOX);
        d.phone.about.put("wifi_phy", "802.11ax");
        s.update();
        s.update();
        assertEquals(23.4, s.measure("Cpu").value(), 0.01);
        assertEquals(0.234, s.measure("Cpu").relative(), 0.001);
        assertEquals(5.21 * FakePhone.GB, s.measure("Ram").value(), 1);
        assertEquals(Measure.NO_DATA, text(s, "Top"));
        assertEquals(23.4, s.measure("Total").value(), 0.01);
        assertEquals(3.2 * FakePhone.MB, s.measure("Down").value(), 1);
        assertEquals(23.4, s.measure("P").value(), 0.01);
        assertEquals((7.42 - 5.21) * 1024, s.measure("Free").value(), 1);
        assertEquals(3 * 86400 + 7 * 3600 + 5 * 60 + 12, s.measure("Up").value(), 0);
        assertEquals(0.234, s.measure("Adv").relative(), 0.001);
        assertEquals("802.11ax", text(s, "W"));
        assertEquals("", text(s, "Dom"));
        assertEquals("[UsageMonitor for single programs]", Skin.look(d, d.files, "Test", "t.ini").missing.toString());
    }

    /** A tone of 1000 Hz at half of what is possible, as a visualizer sees it. */
    @Test public void soundLevels() throws Exception {
        String kid = "\nMeasure=Plugin\nPlugin=AudioLevel\nParent=S\n";
        Skin s = d.write("[S]\nMeasure=Plugin\nPlugin=AudioLevel.dll\nFFTSize=2048\nFFTOverlap=1024\nFFTAttack=0\nFFTDecay=0\nBands=10\nFreqMin=20\nFreqMax=20000\nSensitivity=60\nPort=Output\nOnAudioStartAction=[!SetClip on]\nOnAudioEndAction=[!SetClip off]\n"
                + "[L]" + kid + "Type=RMS\nChannel=L\n[P]" + kid + "Type=Peak\nChannel=Sum\n[F]" + kid + "Type=FFT\nFFTIdx=43\n[Off]" + kid + "Type=FFT\nFFTIdx=400\n[FF]" + kid + "Type=FFTFreq\nFFTIdx=43\n[Bad]" + kid + "Type=Loud\n"
                + "[B5]" + kid + "Type=Band\nBandIdx=5\n[B0]" + kid + "Type=Band\nBandIdx=0\n[B9]" + kid + "Type=Band\nBandIdx=9\n[BF]" + kid + "Type=BandFreq\nBandIdx=5\n[On]" + kid + "Type=DeviceStatus\n[M]\n" + BOX);
        assertEquals("[asks sound]", ran());
        for (int i = 0; i < 40; i++) {
            float[] w = new float[1024];
            for (int k = 0; k < w.length; k++) w[k] = (float) (0.5 * Math.sin(2 * Math.PI * 1000 * (k + i * 777) / 48000));
            d.phone.sound = new Phone.Sound(w, 48000, true);
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(50));
            s.update();
        }
        assertEquals("[copy on]", ran());
        assertEquals(0.3535, s.measure("L").value(), 0.01);
        assertEquals(0.48, s.measure("P").value(), 0.03);
        assertEquals(1007, s.measure("FF").value(), 0);
        assertTrue(s.measure("F").value() + " " + s.measure("Off").value(), s.measure("F").value() > 0.9 && s.measure("Off").value() < 0.3);
        assertTrue(s.measure("B5").value() + " " + s.measure("B0").value() + " " + s.measure("B9").value(), s.measure("B5").value() > 0.6 && s.measure("B0").value() < 0.3 && s.measure("B9").value() < 0.3);
        assertEquals(20 * Math.pow(1000, 0.55), s.measure("BF").value(), 0.5);
        assertEquals(1, s.measure("On").value(), 0);
        assertTrue(said().contains("Invalid Type: 'loud'"));
        d.phone.sound = null;
        for (int i = 0; i < 100; i++) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(50)); s.update(); }
        assertEquals(0, s.measure("L").value(), 0.001);
        assertEquals(0, s.measure("F").value(), 0);
        assertEquals("[copy off]", ran());
        assertEquals("[]", Skin.look(d, d.files, "Test", "t.ini").missing.toString());
    }

    @Test public void fileView() throws Exception {
        for (String f : new String[]{"b.txt", "A.png", "c.TXT", "sub/x.txt", "sub/deep/y.txt", "Zoo/z.txt"}) d.put("Files/" + f, new byte[f.length()]);
        String kid = "\nMeasure=Plugin\nPlugin=FileView\nPath=[V]\n";
        Skin s = d.write("[V]\nMeasure=Plugin\nPlugin=FileView\nPath=#CURRENTPATH#Files\nCount=3\nFinishAction=[!SetClip done]\n[N1]" + kid + "Type=FileName\nIndex=1\n[N2]" + kid + "Type=FileName\nIndex=2\n[N3]" + kid + "Type=FileName\nIndex=3\n"
                + "[P3]" + kid + "Type=FilePath\nIndex=3\n[Size]" + kid + "Type=FileSize\nIndex=3\n[Icon]" + kid + "Type=Icon\nIndex=1\n[Count]" + kid + "Type=FileCount\n[Where]" + kid + "Type=FolderPath\n[M]\n" + BOX);
        s.update();
        d.settle(10);
        s.update();
        assertEquals("[copy done]", ran());
        assertEquals(".. sub Zoo", text(s, "N1") + " " + text(s, "N2") + " " + text(s, "N3"));
        assertEquals("3", text(s, "Count"));
        s.run("[!CommandMeasure V PageDown][!UpdateMeasure *]", null);
        assertEquals("A.png b.txt c.TXT", text(s, "N1") + " " + text(s, "N2") + " " + text(s, "N3"));
        assertEquals("S:\\Skins\\Test\\Files\\c.TXT 5", text(s, "P3") + " " + text(s, "Size"));
        assertEquals("S:\\Skins\\Test\\Files\\A.png", text(s, "Icon"));
        s.run("[!CommandMeasure N2 Open]", null);
        assertEquals("[S:\\Skins\\Test\\Files\\b.txt]", ran());
        s.run("[!CommandMeasure V \"IndexUp 9\"][!UpdateMeasure *][!CommandMeasure N2 FollowPath][!UpdateMeasure V]", null);
        d.settle(10);
        s.update();
        assertEquals("S:\\Skins\\Test\\Files\\sub\\", text(s, "Where"));
        assertEquals(".. deep x.txt", text(s, "N1") + " " + text(s, "N2") + " " + text(s, "N3"));
        s.run("[!CommandMeasure N1 FollowPath][!UpdateMeasure V]", null);
        d.settle(10);
        assertEquals("S:\\Skins\\Test\\Files\\", text(s, "Where"));

        s = d.write("[V]\nMeasure=Plugin\nPlugin=Plugins\\FileView.dll\nPath=Files\nCount=9\nRecursive=2\nExtensions=txt\nSortType=Size\nSortAscending=0\n[N1]" + kid + "Type=FileName\n[Count]" + kid + "Type=FileCount\n[M]\n" + BOX);
        s.update();
        d.settle(10);
        s.update();
        assertEquals("y.txt 5", text(s, "N1") + " " + text(s, "Count"));
        assertEquals("[]", s.messages().toString());
        s = d.write("[V]\nMeasure=Plugin\nPlugin=FileView\nPath=C:\\Nowhere\n[M]\n" + BOX);
        s.update();
        d.settle(10);
        assertTrue(s.messages().toString(), s.messages().toString().contains("Can't read C:\\Nowhere"));
        assertNull(d.files.find("S:\\Skins\\Test\\..\\..\\x"));
    }
}
