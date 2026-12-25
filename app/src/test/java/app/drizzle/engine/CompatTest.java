package app.drizzle.engine;

import static org.junit.Assert.assertArrayEquals;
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
import java.util.List;
import java.util.stream.Collectors;

/** The measures, bangs and touches of Rainmeter that skins from anywhere use. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class CompatTest {
    private static final String M = "\n[M]\nMeter=String\nText=x\n";
    private Desk d;
    @Before public void desk() throws Exception { d = new Desk(false); }

    private static String text(Skin s, String m) { return s.measure(m).string(0, 1, -1, false); }
    private String said() { return d.log.entries().stream().map(e -> e.message).collect(Collectors.joining("\n")); }

    // ---- measures

    @Test public void actionTimer() throws Exception {
        Skin s = d.write("[Variables]\nN=0\n[A]\nMeasure=Plugin\nPlugin=ActionTimer\nActionList1=Wait 100 | One | Wait 200 | Repeat Up, 50, 3\nOne=[!SetVariable N 1]\nUp=[!Log up#*N*#]\n" + M);
        s.run("[!CommandMeasure A \"Execute 1\"]", null);
        assertEquals("0", s.parser.variable("N"));
        d.settle(100);
        assertEquals("1", s.parser.variable("N"));
        s.run("[!CommandMeasure A \"Execute 1\"]", null);
        assertTrue(said(), said().contains("is currently running"));
        d.settle(200);
        assertEquals(1, ups());
        d.settle(100);
        assertEquals("three times, 50 ms apart", 3, ups());
        s.run("[!CommandMeasure A \"Execute 1\"][!ActionTimer:Stop A 1]", null);
        s.run("[!SetVariable N 5]", null);
        d.settle(1000);
        assertEquals("stopped", "5", s.parser.variable("N"));
    }

    private long ups() { return d.log.entries().stream().filter(e -> e.message.startsWith("up")).count(); }

    @Test public void loop() throws Exception {
        Skin s = d.write("[L]\nMeasure=Loop\nStartValue=1\nEndValue=3\nLoopCount=2" + M);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 8; i++) { b.append((int) s.measure("L").value()); s.update(); }
        assertEquals("12312333", b.toString());
        s.run("[!CommandMeasure L Reset]", null);
        s.update();
        assertEquals(1, s.measure("L").value(), 0);
    }

    @Test public void quotesAndFolders() throws Exception {
        d.put("q.txt", "a%b%c".getBytes());
        for (String f : new String[]{"pics/a.jpg", "pics/b.PNG", "pics/c.txt", "pics/more/d.jpg", "pics/.hidden"}) d.put(f, new byte[100]);
        Skin s = d.write("[Q]\nMeasure=Plugin\nPlugin=QuotePlugin\nPathName=q.txt\nSeparator=%\n[P]\nMeasure=Quote\nPathName=#CURRENTPATH#pics\nSubfolders=0\nFileFilter=*.jpg;*.png\n"
                + "[F]\nMeasure=Plugin\nPlugin=FolderInfo\nFolder=#CURRENTPATH#pics\nIncludeSubFolders=1\nInfoType=FileCount\n[D]\nMeasure=FolderInfo\nFolder=[F]\nInfoType=FolderCount\n[B]\nMeasure=FolderInfo\nFolder=[F]\nInfoType=FolderSize\n[J]\nMeasure=FolderInfo\nFolder=#CURRENTPATH#pics\nRegExpFilter=(?i)\\.jpg$" + M);
        d.settle(0);
        java.util.Set<String> seen = new java.util.HashSet<>(), pics = new java.util.HashSet<>();
        for (int i = 0; i < 60; i++) { s.update(); seen.add(text(s, "Q")); pics.add(text(s, "P")); }
        assertEquals(java.util.Set.of("a", "b", "c"), seen);
        assertEquals(java.util.Set.of("S:\\Skins\\Test\\pics\\a.jpg", "S:\\Skins\\Test\\pics\\b.PNG"), pics);
        assertEquals(4, s.measure("F").value(), 0);
        assertEquals(1, s.measure("D").value(), 0);
        assertEquals(400, s.measure("B").value(), 0);
        assertEquals(1, s.measure("J").value(), 0);
    }

    @Test public void pingAndNetwork() throws Exception {
        Skin s = d.write("[P]\nMeasure=Plugin\nPlugin=PingPlugin\nDestAddress=example.com\nFinishAction=[!Log back]\n[N]\nMeasure=Ping\nDestAddress=nowhere\nTimeoutValue=-1\n[C]\nMeasure=NetIn\nCumulative=1\n[A]\nMeasure=SysInfo\nSysInfoType=IP_ADDRESS\nSysInfoData=Best\n"
                + "[W]\nMeasure=SwapMemory\n[T]\nMeasure=SwapMemory\nTotal=1\n[K]\nMeasure=CPU\nProcessor=2" + M);
        d.settle(0);
        s.update();
        assertEquals(12, s.measure("P").value(), 0);
        assertEquals(-1, s.measure("N").value(), 0);
        assertTrue(said(), said().contains("back"));
        assertEquals(70 * FakePhone.MB, s.measure("C").value(), 0);
        assertEquals("192.168.1.20", text(s, "A"));
        assertEquals(20, s.measure("K").value(), 0);
        assertTrue(s.measure("T").value() >= 4 * FakePhone.GB && s.measure("W").value() < s.measure("T").value());
    }

    @Test public void nowPlaying() throws Exception {
        String own = "[P]\nMeasure=NowPlaying\nPlayerName=Spotify\nPlayerType=TITLE\nTrackChangeAction=[!Log changed]\n[A]\nMeasure=NowPlaying\nPlayerName=[P]\nPlayerType=ARTIST\n[T]\nMeasure=NowPlaying\nPlayerName=[P]\nPlayerType=POSITION\n[L]\nMeasure=NowPlaying\nPlayerName=[P]\nPlayerType=DURATION\n[G]\nMeasure=Plugin\nPlugin=NowPlaying\nPlayerName=[P]\nPlayerType=PROGRESS\n[R]\nMeasure=NowPlaying\nPlayerName=[P]\nPlayerType=RATING\n[S]\nMeasure=NowPlaying\nPlayerName=[P]\nPlayerType=STATE\n";
        Skin s = d.write(own + M);
        assertEquals("asked for once", List.of("asks music"), d.ran);
        assertEquals("Song", text(s, "P"));
        assertEquals("Band", text(s, "A"));
        assertEquals("01:05", text(s, "T"));
        assertEquals("04:20", text(s, "L"));
        assertEquals(25, s.measure("G").value(), 0);
        assertEquals(0.8, s.measure("R").relative(), 1e-9);
        d.phone.player.tracks++;
        d.phone.player.title = "Next";
        s.update();
        d.settle(0);
        assertEquals("Next", text(s, "P"));
        assertTrue(said(), said().contains("changed"));
        s.run("[!CommandMeasure P PlayPause][!CommandMeasure P Next][!CommandMeasure P \"SetPosition 50\"][!CommandMeasure P \"SetPosition +10\"][!NowPlaying:Previous P]", null);
        assertEquals("[pause, next, seek 130, seek 156, previous]", d.phone.player.done.toString());

        d.phone.player.allowed = false;
        d.phone.player.done.clear();
        s = d.write(own + "[M]\nMeter=String\nMeasureName=P");
        assertEquals("–", s.shown("M"));
        s.run("[!CommandMeasure P Next][!CommandMeasure P PlayPause]", null);
        assertEquals("the keys of a headset work anyway", "[key nexttrack, key playpause]", d.phone.player.done.toString());
        d.phone.player.state = 1;
        s = d.write(own + "[M]\nMeter=String\nMeasureName=P");
        assertEquals("that something plays is known anyway", 1, s.measure("S").value(), 0);
        s = d.write("[K]\nMeasure=MediaKey" + M);
        s.run("[!CommandMeasure K PrevTrack][!CommandMeasure K VolumeUp][!CommandMeasure K Nonsense]", null);
        assertEquals("[key nexttrack, key playpause, key prevtrack]", d.phone.player.done.toString());
        assertEquals(67, d.phone.volume, 0);
        assertTrue(said(), said().contains("Unknown command: Nonsense"));
        // the plugin's old names, the bang that replaced it, and what skins write for other Windows plugins
        d.phone.player.done.clear();
        for (String name : new String[]{"MediaKey", "MediaKey.dll", "Plugins\\MediaKey.dll"}) {
            s = d.write("[K]\nMeasure=Plugin\nPlugin=" + name + M);
            s.run("[!CommandMeasure \"K\" \"PlayPause\"][!PluginBang \"K Stop\"]", null);
        }
        s.run("[!SendKey MediaNextTrack][!SendKey MediaPlayPause][!SendKey VolumeDown][!SendKey VolumeMute][!SendKey F5]", null);
        assertEquals("[key playpause, key stop, key playpause, key stop, key playpause, key stop, key nexttrack, key playpause]", d.phone.player.done.toString());
        assertEquals(60, d.phone.volume, 0);
        assertTrue(d.phone.muted);
        assertTrue(said(), said().contains("There is no key F5"));
        d.phone.player.allowed = true;
        d.phone.player.position = 65;
        String web = "\nMeasure=Plugin\nPlugin=WebNowPlaying\nPlayerType=";
        s = d.write("[A]" + web + "Title\n[B]" + web + "Player\n[C]" + web + "Remaining\n[D]" + web + "SupportsSkipNext\n[E]" + web + "Cover\nDefaultPath=none.png\n[F]\nMeasure=Plugin\nPlugin=MediaPlayer.dll\nPlayerType=Artist" + M);
        assertEquals("Next Player 03:15 none.png Band", text(s, "A") + " " + text(s, "B") + " " + text(s, "C") + " " + text(s, "E") + " " + text(s, "F"));
        assertEquals(1, s.measure("D").value(), 0);
        d.phone.player.done.clear();
        s.run("[!CommandMeasure A ToggleThumbsUp][!CommandMeasure A Shuffle]", null);
        assertTrue(d.phone.player.rating == 5 && d.phone.player.mixed);
    }

    @Test public void times() throws Exception {
        Skin s = d.write("[A]\nMeasure=Time\nTimeStamp=2024-02-29T13:05:06\nTimeStampFormat=%Y-%m-%dT%H:%M:%S\nFormat=%d %B %Y %I:%M %p\n[B]\nMeasure=Time\nTimeStamp=1700000000\nTimeStampFormat=%s\nFormat=%Y-%m-%d %H:%M:%S\n[Z]\nMeasure=Time\nTimeZone=-5\nDaylightSavingTime=0\nFormat=%H:%M\n[E]\nMeasure=Time\nTimeStamp=DSTEnd2026\nFormat=%Y-%m-%d\n[X]\nMeasure=Time\nTimeStamp=soon\nTimeStampFormat=%Y" + M);
        assertEquals("29 February 2024 01:05 PM", text(s, "A"));
        assertEquals("2023-11-14 22:13:20", text(s, "B"));
        assertEquals("09:04", text(s, "Z"));
        assertEquals("2026-10-25", text(s, "E"));
        assertTrue(said(), said().contains("Parsing error"));
    }

    @Test public void expressions() throws Exception {
        Skin s = d.write("[A]\nMeasure=String\nString=abc 12\nIfMatch=^[a-z]+ \\d++$\nIfMatchAction=[!Log yes]\nIfMatch2=(?<=x)c\nIfNotMatchAction2=[!Log not]\n[B]\nMeasure=String\nString=2 GB of 4 GB\nRegExpSubstitute=1\nSubstitute=\"(?i)(\\d) gb\":\"<\\1>\",\"of\":\"/\"\n[U]\nMeasure=Calc\nFormula=Random\nUpdateRandom=1\nUniqueRandom=1\nLowBound=1\nHighBound=6" + M);
        assertTrue(said(), said().contains("yes") && said().contains("not"));
        assertEquals("<2> / <4>", text(s, "B"));
        java.util.List<Double> all = new java.util.ArrayList<>();
        for (int i = 0; i < 17; i++) { all.add(s.measure("U").value()); s.update(); }
        boolean each = false;
        for (int i = 0; i < 6; i++) each |= new java.util.HashSet<>(all.subList(i, i + 6)).size() == 6 && new java.util.HashSet<>(all.subList(i + 6, i + 12)).size() == 6;
        assertTrue("each number once before any comes again: " + all, each);
    }

    // ---- typing

    @Test public void inputText() throws Exception {
        Skin s = d.write("[Variables]\nCity=\n[I]\nMeasure=Plugin\nPlugin=InputText\nDefaultValue=Lisbon\nInputLimit=20\nCommand1=[!SetVariable City \"$UserInput$\"] DefaultValue=\"New York\"\nCommand2=[!Log \"to [I]\"]\nOnDismissAction=[!Log \"never mind\"]" + M);
        s.run("[!CommandMeasure I \"ExecuteBatch All\"]", null);
        assertEquals("New York", d.question.text);
        assertEquals(20, d.question.most);
        d.answer.accept(" Paris ");
        assertEquals("Paris", s.parser.variable("City"));
        assertTrue(said(), said().contains("to Paris"));
        assertEquals("Paris", text(s, "I"));
        s.run("[!CommandMeasure I \"ExecuteBatch 1\"]", null);
        d.answer.accept(null);
        assertTrue(said(), said().contains("never mind"));
        assertEquals("Paris", s.parser.variable("City"));
    }

    @Test public void textEdit() throws Exception {
        Skin s = d.write("[E]\nMeter=TextEdit\nW=100\nH=20\nPlaceholderText=Type here\nInputFilter=RegExp\nInputRegExp=(\\w+) ?(\\w*)\nMaxLength=9\nOnSubmitAction=[!Log \"<[$Input]|[$Input:Match2]>\"]\n");
        assertEquals("Type here", s.shown("E"));
        assertTrue(s.tap(5, 5));
        assertEquals("Type here", d.question.hint);
        d.answer.accept("one two and more");
        assertEquals("what doesn't fit isn't taken", "Type here", s.shown("E"));
        s.tap(5, 5);
        d.answer.accept("one two");
        assertEquals("one two", s.shown("E"));
        assertTrue(said(), said().contains("<one two|two>"));
        s.run("[!TextEdit:SetText E new][!TextEdit:Submit E]", null);
        assertEquals("new", s.shown("E"));
        s.run("[!TextEdit:Clear]", null);
        assertEquals("Type here", s.shown("E"));
    }

    // ---- touch

    @Test public void buttons() throws Exception {
        d.put("b.png", DrawTest.png(30, 10, (c, p) -> { for (int i = 0; i < 3; i++) { p.setColor(new int[]{0xFFFF0000, 0xFF00FF00, 0xFF0000FF}[i]); c.drawRect(i * 10, 0, i * 10 + 10, 10, p); } }));
        Skin s = d.write("[B]\nMeter=Button\nButtonImage=b.png\nX=5\nY=5\nButtonCommand=[!Log \"pressed $MouseX$\"]\nLeftMouseUpAction=[!Log \"and this\"]");
        assertArrayEquals(new int[]{5, 5, 10, 10}, s.place("B"));
        assertTrue(s.tap(8, 8));
        assertTrue(said(), said().contains("pressed 3") && said().contains("and this"));
    }

    @Test public void whereTheFingerIs() throws Exception {
        Skin s = d.write("[A]\nMeter=Image\nSolidColor=0,0,0\nX=10\nY=10\nW=100\nH=50\nLeftMouseUpAction=[!Log \"$MouseX$ $MouseY$ $MouseX:%$ [$MouseY:%]\"]");
        s.tap(60, 20);
        assertTrue(said(), said().contains("50 10 51 22"));
        s.run("[!DisableMouseAction A LeftMouseUpAction]", null);
        assertFalse(s.tap(60, 21));
        s.run("[!EnableMouseAction A *]", null);
        assertTrue(s.tap(60, 22));
        s.run("[!ClearMouseAction A LeftMouseUpAction]", null);
        assertFalse(s.tap(60, 23));
    }

    /** What lies outside of a container can't be touched. */
    @Test public void containers() throws Exception {
        Skin s = d.write("[C]\nMeter=Shape\nShape=Rectangle 0,0,40,40 | Fill Color 255,255,255\nX=10\nY=10\nW=40\nH=40\n[I]\nMeter=Image\nContainer=C\nX=20\nY=0\nW=100\nH=20\nSolidColor=255,0,0\nLeftMouseUpAction=[!Log hit]\n[J]\nMeter=Image\nContainer=C\nX=0\nY=5R\nW=5\nH=5\nSolidColor=0,0,255");
        assertEquals("a container's items don't make the skin bigger", 50, s.width);
        assertArrayEquals(new int[]{30, 10, 100, 20}, s.place("I"));
        assertArrayEquals(new int[]{10, 35, 5, 5}, s.place("J"));
        assertTrue(s.tap(45, 15));
        assertFalse(s.tap(60, 15));
        android.graphics.Bitmap b = Desk.picture(s, 1, 0xFF000000);
        assertEquals(0xFFFF0000, b.getPixel(45, 15));
        assertEquals(0xFF000000, b.getPixel(12, 12));
    }

    // ---- bangs

    @Test public void windowBangs() throws Exception {
        Skin s = d.write("[Rainmeter]\nGroup=All | Mine\nOnDisplayMetricsChangeAction=[!Log turned]\n[M]\nMeter=Image\nSolidColor=0,0,0\nW=100\nH=50");
        s.run("[!Move 10 20][!SetWindowPosition 50% 100R 50% 0][!ZPos 1][!ZPos -1][!SetClip \"a b\"][!EditSkin][!Manage][!RefreshApp][PlayStop]", null);
        assertEquals("[move 10 20, move 490 2300, front true, front false, copy a b, edit Test t.ini, manage, refresh all, silence]", d.ran.toString());
        s.run("[!Hide]", null);
        assertTrue(s.hidden);
        s.run("[!ShowGroup Mine][!SetTransparency 50%][!ClickThrough 1][!SetAnchor 1 1]", null);
        assertFalse(s.hidden);
        assertFalse(said(), said().contains("Invalid bang"));
        s.screenChanged();
        assertTrue(said(), said().contains("turned"));
        s.run("[!SetTransparency 128]", null);
        int half = Desk.picture(s, 1, 0xFFFFFFFF).getPixel(5, 5) & 255;
        assertTrue("" + half, half > 120 && half < 135);
    }

    @Test public void sounds() throws Exception {
        d.put("ding.wav", new byte[10]);
        Skin s = d.write(M);
        s.run("[Play ding.wav][PlayLoop S:\\Skins\\Test\\ding.wav][PlayStop]", null);
        assertEquals("[play ding.wav, loop ding.wav, silence]", d.ran.toString());
    }

    @Test public void newerForms() throws Exception {
        Skin s = d.write("[L]\nMeasure=Loop" + M);
        s.update();
        s.update();
        s.run("[!Skin:Load Other a.ini][!Skin:Unload Other][!Loop:Reset]", null);
        assertEquals("[show Other a.ini, hide Other]", d.ran.toString());
        assertEquals(1, s.measure("L").value(), 0);
        s.run("[!Nothing:Else]", null);
        assertTrue(said(), said().contains("Invalid bang: !Nothing:Else"));
    }

    /** A folder with a file for each thing Rainmeter's own defaults use keeps working without any of it on the phone. */
    @Test public void nothingIsMadeUp() throws Exception {
        Skin s = d.write("[R]\nMeasure=RecycleManager\n[A]\nMeasure=Plugin\nPlugin=AudioLevel\n[S]\nMeasure=Script\nScriptFile=x.lua\n[M]\nMeter=String\nMeasureName=R\nMeasureName2=A\nText=%1 %2");
        assertEquals("– –", s.shown("M"));
        assertNull(s.measure("Z"));
        assertEquals(3, s.messages().size());
    }

    /** Buttons as media skins on Windows have them. */
    @Test public void buttonsOfMediaSkins() throws Exception {
        String key = "[K]\nMeasure=Plugin\nPlugin=MediaKey\n[T]\nMeasure=Plugin\nPlugin=NowPlaying\nPlayerName=Spotify\nPlayerType=Title\n";
        String box = "Meter=Image\nW=40\nH=40\nSolidColor=255,255,255\n";
        // another picture under the mouse, by showing another meter
        Skin s = d.write(key + "[Play]\n" + box + "MouseOverAction=[!HideMeter Play][!ShowMeter Play2][!Redraw]\nLeftMouseUpAction=[!CommandMeasure K PlayPause]\n"
                + "[Play2]\n" + box + "Hidden=1\nMouseLeaveAction=[!ShowMeter Play][!HideMeter Play2][!Redraw]\nLeftMouseUpAction=[!CommandMeasure K PlayPause]\n"
                // a glow behind it, which does nothing itself
                + "[Glow]\n" + box + "X=100\nHidden=1\n[Next]\n" + box + "X=100\nMouseOverAction=[!ShowMeter Glow][!Redraw]\nMouseLeaveAction=[!HideMeter Glow]\nLeftMouseDownAction=!RainmeterPluginBang \"K NextTrack\"\n"
                + "[Back]\n" + box + "X=200\nLeftMouseUpAction=[!PluginBang K PrevTrack]\n");
        s.update();
        assertTrue(s.tap(20, 20));
        assertTrue(s.tap(20, 20));
        assertTrue(s.tap(120, 20));
        assertTrue(s.tap(220, 20));
        assertEquals("[key playpause, key playpause, key nexttrack, key prevtrack]", d.phone.player.done.toString());
        assertTrue(said(), said().contains("PlayPause: done"));
        d.settle(3000);
        assertTrue(said(), said().contains("NextTrack: nothing changed after it"));
        // a cover that brings the buttons to light: that tap wasn't for the player
        d.phone.player.done.clear();
        s = d.write(key + "[Cover]\nMeter=Image\nW=200\nH=200\nSolidColor=9,9,9\nMouseOverAction=[!ShowMeter Play]\nLeftMouseUpAction=[!CommandMeasure K Stop]\n[Play]\n" + box + "X=80\nY=80\nHidden=1\nLeftMouseUpAction=[!CommandMeasure K PlayPause]\n");
        s.update();
        assertTrue(s.tap(100, 100));
        assertEquals("[]", d.phone.player.done.toString());
        assertTrue(s.tap(100, 100));
        assertEquals("[key playpause]", d.phone.player.done.toString());
    }

    /** A bar with media buttons the way many suites have it: Meter=Button with mouse actions and no ButtonCommand, in a skin that never updates by itself. */
    @Test public void buttonMetersWithMouseActions() throws Exception {
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(96, 32, android.graphics.Bitmap.Config.ARGB_8888);
        // a ring, so its middle is empty
        android.graphics.Paint p = new android.graphics.Paint();
        p.setStyle(android.graphics.Paint.Style.STROKE);
        p.setColor(-1);
        for (int i = 0; i < 3; i++) new android.graphics.Canvas(b).drawCircle(16 + 32 * i, 16, 14, p);
        java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
        b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, png);
        for (String n : new String[]{"prev", "play", "next"}) d.put("@Resources/img/" + n + ".png", png.toByteArray());
        Skin s = d.write("[Rainmeter]\nMouseLeaveAction=[!delay 150][!HideFade]\nMouseScrollUpAction=!CommandMeasure \"MeasureMediaKey\" \"VolumeUp\"\nMouseScrollDownAction=!CommandMeasure \"MeasureMediaKey\" \"VolumeDown\"\n"
                + "MiddleMouseUpAction=[!Refresh]\nUpdate=-1\n[MeasureMediaKey]\nMeasure=MediaKey\n"
                + "[Prev]\nMeter=Button\nButtonImage=#@#/img/prev.png\nLeftMouseUpAction=!CommandMeasure \"MeasureMediaKey\" \"PrevTrack\"\n"
                + "[Play]\nMeter=Button\nButtonImage=#@#/img/play\nx=39r\nLeftMouseUpAction=!CommandMeasure \"MeasureMediaKey\" \"PlayPause\"\nRightMouseUpAction=!CommandMeasure \"MeasureMediaKey\" \"Stop\"\nDynamicVariables=1\n"
                + "[Next]\nMeter=Button\nButtonImage=#@#/img/next.png\nx=32r\nLeftMouseUpAction=!CommandMeasure \"MeasureMediaKey\" \"NextTrack\"\n");
        s.update();
        assertEquals("[]", s.messages().toString());
        assertEquals(103, s.width);
        for (int x : new int[]{16, 55, 87, 41, 2}) assertTrue(s.tap(x, x == 2 ? 3 : 16));
        assertEquals("[key prevtrack, key playpause, key nexttrack, key playpause, key prevtrack]", d.phone.player.done.toString());
        // the same through the places that a widget has for taps
        d.phone.player.done.clear();
        java.util.List<Skin.Spot> l = s.spots(20);
        for (Skin.Spot k : l.subList(l.size() - 3, l.size())) assertTrue(s.tap(k.x, k.y));
        assertEquals("[key prevtrack, key playpause, key nexttrack]", d.phone.player.done.toString());

        // Rainmeter runs both when there are both, also with the finger's hover and press, and the skin's own click when the button has none
        d.phone.player.done.clear();
        s = d.write("[Rainmeter]\nUpdate=-1\nLeftMouseUpAction=[!CommandMeasure K Stop]\n[K]\nMeasure=MediaKey\n[A]\nMeter=Button\nButtonImage=#@#img\\prev\nButtonCommand=[!CommandMeasure K PrevTrack]\nLeftMouseUpAction=[!CommandMeasure K PlayPause]\n"
                + "MouseOverAction=[!CommandMeasure K Stop]\nLeftMouseDownAction=[!CommandMeasure K NextTrack]\n[B]\nMeter=Button\nButtonImage=#@#img\\prev\nX=100\nButtonCommand=[!CommandMeasure K PrevTrack]\n");
        s.update();
        l = s.spots(20);
        assertTrue(s.tap(l.get(l.size() - 2).x, l.get(l.size() - 2).y));
        assertEquals("[key prevtrack, key stop, key nexttrack, key playpause]", d.phone.player.done.toString());
        d.phone.player.done.clear();
        assertTrue(s.tap(l.get(l.size() - 1).x, l.get(l.size() - 1).y));
        assertEquals("[key prevtrack, key stop]", d.phone.player.done.toString());
    }

    @Test public void drizzleIgnore() throws Exception {
        d.put("more.inc", "[FromFile]\nMeter=String\nText=no\n".getBytes());
        String rest = "[Variables]\nOnly=Second\n[Metadata]\nName=x\n[Second]\nMeasure=Plugin\nPlugin=SomeWindows.dll\n[Look]\nX=30\n@Include=more.inc\n"
                + "[A]\nMeter=String\nMeterStyle=Look\nText=a\nLeftMouseUpAction=[!UpdateMeasure Second][!HideMeter B][!SetOption B Text y][!ToggleMeter Nowhere]\n"
                + "[B]\nMeter=String\nMeasureName=Second\nX=5r\n[C]\nMeter=String\nText=c\nX=0r\n[Sum]\nMeasure=Calc\nFormula=Second + 1\n";
        d.put("list.inc", "[Rainmeter]\nDrizzleIgnore=#Only#|[Look] | b | Variables | Typo\n".getBytes());
        Skin s = d.write("[Rainmeter]\nUpdate=1000\nDrizzleIgnore=#Only#|[Look] | b | Variables | Typo\n" + rest);
        s.update();
        assertEquals("[Rainmeter, Variables, Metadata, A, C, Sum]", s.parser.sections.toString());
        assertEquals("Second", s.parser.variable("Only"));
        assertEquals(0, s.meter("A").x(false));
        assertEquals("[]", s.messages().toString());
        s.run(s.meter("A").mouse.get(Mouse.Touch.CLICK), s.meter("A"));
        assertEquals("only what isn't left out is a problem: " + s.messages(), 1, s.messages().size());
        assertTrue(said(), said().contains("left out Second, Look, b") && said().contains("there is no section Typo") && said().contains("a skin needs Variables"));
        assertEquals("nothing left that Android can't do", "[]", Skin.look(d, d.files, "Test", "t.ini").missing.toString());
        // the list in a file of its own, and with commas
        s = d.write("[Rainmeter]\nUpdate=1000\n@Include=list.inc\n" + rest);
        assertEquals("[Rainmeter, Variables, Metadata, A, C, Sum]", s.parser.sections.toString());
        s = d.write("[Rainmeter]\nDrizzleIgnore=Second, Look, B,Sum\n" + rest);
        assertEquals("[Rainmeter, Variables, Metadata, A, C]", s.parser.sections.toString());
    }
}
