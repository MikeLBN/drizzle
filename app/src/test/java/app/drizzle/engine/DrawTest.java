package app.drizzle.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.function.BiConsumer;

/** How the meters look, with a picture of each kind. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class DrawTest {
    private static final int NIGHT = 0xFF16202A;
    private Desk d;
    @Before public void desk() throws Exception { d = new Desk(false); }

    static byte[] png(int w, int h, BiConsumer<Canvas, Paint> what) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        what.accept(new Canvas(b), new Paint(Paint.ANTI_ALIAS_FLAG));
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, o);
        return o.toByteArray();
    }

    private Bitmap show(String name, String skin) throws IOException {
        Skin s = d.write(skin);
        d.settle(0);
        s.update();
        assertEquals(java.util.List.of(), s.messages());
        Desk.save(Desk.picture(s, 2, NIGHT), name);
        return Desk.picture(s, 1, 0);
    }

    private static int lines(Skin s, String m) { return s.meter(m).h; }

    @Test public void longText() throws Exception {
        String style = "[S]\nFontFace=Selawik\nFontSize=11\nFontColor=255,255,255\nAntiAlias=1\nW=200\nSolidColor=255,255,255,20\n", words = "Text=Rain is water in drops that have condensed from vapor and then fall.\n";
        show("text", "[Rainmeter]\nBackgroundMargins=10,10,10,10\nAccurateText=1\n" + style + "[A]\nMeter=String\nMeterStyle=S\n" + words + "[B]\nMeter=String\nMeterStyle=S\nY=8R\nClipString=1\n" + words
                + "[C]\nMeter=String\nMeterStyle=S\nY=8R\nClipString=2\n" + words + "[D]\nMeter=String\nMeterStyle=S\nY=8R\nH=34\nClipString=1\nStringAlign=Center\nX=100\n" + words
                + "[E]\nMeter=String\nMeterStyle=S\nY=8R\nX=0\nInlineSetting=GradientColor | 90 | 255,120,80 ; 0.0 | 80,160,255 ; 1.0\nInlinePattern=.*\nFontSize=22\nText=Gradient\n"
                + "[F]\nMeter=String\nMeterStyle=S\nY=8R\nInlineSetting=Underline\nInlinePattern=drops\nInlineSetting2=Color | 120,200,255\nInlinePattern2=water\nInlineSetting3=Weight | 700\nInlinePattern3=^Rain\nClipString=2\n" + words
                + "[G]\nMeter=String\nMeterStyle=S\nY=8R\nStringEffect=Shadow\nFontEffectColor=0,0,0,200\nTrailingSpaces=1\nPadding=6,4,6,4\nText=Shadow and padding");
        Skin s = d.write("[Rainmeter]\nAccurateText=1\n" + style + "[A]\nMeter=String\nMeterStyle=S\n" + words + "[B]\nMeter=String\nMeterStyle=S\nClipString=1\n" + words + "[C]\nMeter=String\nMeterStyle=S\nClipString=2\n" + words + "[D]\nMeter=String\nMeterStyle=S\nClipString=2\nClipStringH=40\n" + words + "[N]\nMeter=String\nFontFace=Selawik\nFontSize=11\nText=one#CRLF#two#CRLF#three");
        assertEquals("one line without ClipString=2", lines(s, "A"), lines(s, "B"));
        assertTrue(lines(s, "C") >= 3 * lines(s, "B") - 6);
        assertTrue(lines(s, "D") <= 40);
        assertTrue(lines(s, "N") > 2.5 * lines(s, "A"));
        assertEquals(200, s.meter("C").w);
    }

    @Test public void pictures() throws Exception {
        d.put("a.png", png(60, 40, (c, p) -> { p.setColor(0xFF2080FF); c.drawRect(0, 0, 60, 40, p); p.setColor(0xFFFFD020); c.drawCircle(15, 20, 12, p); p.setColor(0xFFFFFFFF); c.drawRect(40, 0, 60, 10, p); }));
        d.put("mask.png", png(60, 40, (c, p) -> { p.setColor(0xFFFFFFFF); c.drawOval(0, 0, 60, 40, p); }));
        Bitmap b = show("images", "[Rainmeter]\nBackgroundMargins=10,10,10,10\n[A]\nMeter=Image\nImageName=a.png\n[B]\nMeter=Image\nImageName=a.png\nX=10R\nGreyscale=1\n[C]\nMeter=Image\nImageName=a.png\nX=10R\nImageTint=255,80,80\n[D]\nMeter=Image\nImageName=a.png\nX=10R\nImageAlpha=100\n"
                + "[E]\nMeter=Image\nImageName=a.png\nX=0\nY=50\nImageFlip=Both\n[F]\nMeter=Image\nImageName=a.png\nX=10R\nY=r\nImageCrop=0,0,30,40\n[G]\nMeter=Image\nImageName=a.png\nX=10R\nY=r\nW=80\nH=40\nPreserveAspectRatio=1\nSolidColor=255,255,255,40\n[H]\nMeter=Image\nImageName=a.png\nX=10R\nY=r\nW=40\nH=40\nPreserveAspectRatio=2\n"
                + "[I]\nMeter=Image\nImageName=a.png\nX=0\nY=100\nMaskImageName=mask.png\n[J]\nMeter=Image\nImageName=a.png\nX=10R\nY=r\nW=130\nH=40\nTile=1\n[K]\nMeter=Image\nImageName=a.png\nX=10R\nY=r\nImageRotate=30\n[L]\nMeter=Image\nX=0\nY=170\nW=270\nH=16\nSolidColor=255,120,60\nSolidColor2=60,120,255\nGradientAngle=0\nBevelType=1");
        assertEquals("as it is", 0xFF2080FF, b.getPixel(35, 20));
        assertEquals("both ways around", 0xFFFFD020, b.getPixel(45, 50 + 20));
        assertEquals("the mask cuts the corners", 0, b.getPixel(1, 101) >>> 24);
        int g = b.getPixel(70 + 30, 30);
        assertEquals("gray", g & 255, g >> 8 & 255);
    }

    @Test public void backgrounds() throws Exception {
        d.put("frame.png", png(30, 30, (c, p) -> { p.setColor(0xFF405060); c.drawRoundRect(0, 0, 30, 30, 10, 10, p); p.setColor(0xFF90C0FF); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2); c.drawRoundRect(1, 1, 29, 29, 9, 9, p); }));
        Bitmap b = show("frame", "[Rainmeter]\nBackground=frame.png\nBackgroundMode=3\nBackgroundMargins=10,10,10,10\n[T]\nMeter=String\nFontFace=Selawik\nFontSize=14\nFontColor=255,255,255\nAntiAlias=1\nText=A frame that grows with it");
        assertEquals("the border keeps its width", 0xFF90C0FF, b.getPixel(b.getWidth() / 2, 1));
        assertNotEquals(0xFF90C0FF, b.getPixel(b.getWidth() / 2, 3));
        assertEquals("round corners", 0, b.getPixel(0, 0) >>> 24);
        Skin s = d.write("[Rainmeter]\nBackgroundMode=2\nSolidColor=255,0,0\nSolidColor2=0,0,255\nGradientAngle=0\n[T]\nMeter=Image\nW=100\nH=10");
        Bitmap k = Desk.picture(s, 1, 0);
        assertTrue((k.getPixel(2, 5) >> 16 & 255) != (k.getPixel(97, 5) >> 16 & 255));
    }

    @Test public void dials() throws Exception {
        d.put("needle.png", png(60, 6, (c, p) -> { p.setColor(0xFFFF6040); c.drawRect(0, 2, 60, 4, p); }));
        Bitmap b = show("dials", "[Rainmeter]\nBackgroundMargins=10,10,10,10\n[C]\nMeasure=Calc\nFormula=0.3\n[H]\nMeasure=Time\n[Ring]\nMeter=Roundline\nMeasureName=C\nW=100\nH=100\nSolid=1\nLineStart=30\nLineLength=45\nStartAngle=(Rad(-90))\nRotationAngle=(Rad(360))\nLineColor=120,200,255\nAntiAlias=1\n"
                + "[Back]\nMeter=Roundline\nW=100\nH=100\nSolid=1\nLineStart=30\nLineLength=45\nLineColor=255,255,255,30\nAntiAlias=1\n"
                + "[Hours]\nMeter=Roundline\nMeasureName=H\nX=120\nW=100\nH=100\nLineLength=25\nLineWidth=5\nStartAngle=(Rad(-90))\nValueRemainder=43200\nLineColor=255,255,255\nAntiAlias=1\n[Minutes]\nMeter=Roundline\nMeasureName=H\nX=120\nW=100\nH=100\nLineLength=42\nLineWidth=3\nStartAngle=(Rad(-90))\nValueRemainder=3600\nLineColor=255,255,255\nAntiAlias=1\n"
                + "[Needle]\nMeter=Rotator\nMeasureName=C\nImageName=needle.png\nX=240\nW=100\nH=100\nOffsetX=10\nOffsetY=3\nStartAngle=(Rad(180))\nRotationAngle=(Rad(180))");
        assertEquals("at 12:15 on the ring there is color, with the ground over it", 0xFF88CFFF, b.getPixel(50 + 27, 50 - 27));
        assertEquals("at 9 only the ground", 30, b.getPixel(13, 50) >>> 24, 2);
        assertEquals("nothing in the middle", 0, b.getPixel(50, 50));
    }

    @Test public void frames() throws Exception {
        d.put("digits.png", png(120, 16, (c, p) -> { p.setTextSize(16); for (int i = 0; i < 10; i++) { p.setColor(0xFF203040); c.drawRect(i * 12, 0, i * 12 + 11, 16, p); p.setColor(0xFFFFFFFF); c.drawText("" + i, i * 12 + 1, 14, p); } }));
        d.put("level.png", png(20, 100, (c, p) -> { for (int i = 0; i < 5; i++) { p.setColor(0xFF000000 | 50 * i << 8 | 255 - 50 * i << 16); c.drawRect(0, i * 20, 20, i * 20 + 20, p); } }));
        Skin s = d.write("[Rainmeter]\nBackgroundMargins=10,10,10,10\n[N]\nMeasure=Calc\nFormula=407\n[P]\nMeasure=Calc\nFormula=0.5\nDynamicVariables=1\n[D]\nMeter=Bitmap\nMeasureName=N\nBitmapImage=digits.png\nBitmapFrames=10\nBitmapExtend=1\nBitmapDigits=5\nBitmapSeparation=1\n[L]\nMeter=Bitmap\nMeasureName=P\nBitmapImage=level.png\nBitmapFrames=5\nX=10R");
        assertEquals(5 * 12 + 4, s.meter("D").w);
        assertEquals(20, s.meter("L").h);
        Desk.save(Desk.picture(s, 2, NIGHT), "frames");
        int before = Desk.picture(s, 1, 0).getPixel(64 + 10 + 5, 15);
        s.run("[!SetOption P Formula 1][!UpdateMeasure P][!UpdateMeter L]", null);
        assertNotEquals(before, Desk.picture(s, 1, 0).getPixel(64 + 10 + 5, 15));
    }

    /** The change from one picture to the next runs by itself, and only as long as it takes. */
    @Test public void movingFrames() throws Exception {
        d.put("m.png", png(60, 10, (c, p) -> { for (int i = 0; i < 6; i++) { p.setColor(0xFF000000 | 40 * i); c.drawRect(i * 10, 0, i * 10 + 10, 10, p); } }));
        Skin s = d.write("[Rainmeter]\nTransitionUpdate=50\n[P]\nMeasure=Calc\nFormula=0\nDynamicVariables=1\n[L]\nMeter=Bitmap\nMeasureName=P\nBitmapImage=m.png\nBitmapFrames=6\nBitmapTransitionFrames=2");
        d.settle(0);
        s.run("[!SetOption P Formula 1][!UpdateMeasure P][!UpdateMeter L][!Redraw]", null);
        java.util.Set<Integer> seen = new java.util.LinkedHashSet<>();
        for (int i = 0; i < 12; i++) { seen.add(Desk.picture(s, 1, 0).getPixel(5, 5) & 255); d.settle(50); }
        assertTrue(seen.toString(), seen.size() >= 3);
        assertTrue("nothing more to do", d.waiting.isEmpty());
        assertFalse(s.meter("L").moving());
    }

    @Test public void shapes() throws Exception {
        Bitmap b = show("shapes", "[Rainmeter]\nBackgroundMargins=10,10,10,10\n[S]\nMeter=Shape\nShape=Rectangle 0,0,60,40,12 | Fill Color 80,160,255 | StrokeWidth 3 | Stroke Color 255,255,255\nShape2=Ellipse 100,20,25,20 | Fill LinearGradient G | StrokeWidth 0\nShape3=Line 140,5,190,35 | StrokeWidth 6 | Stroke Color 255,200,60 | StrokeStartCap Round | StrokeEndCap Triangle\n"
                + "Shape4=Arc 0,90,60,90,30,30 | Fill Color 0,0,0,0 | StrokeWidth 4 | Stroke Color 120,220,120\nShape5=Curve 70,90,130,90,100,40 | Fill Color 0,0,0,0 | StrokeWidth 3 | StrokeDashes 2,1\nShape6=Path P | Fill RadialGradient R | StrokeWidth 1 | Offset 140,50\nShape7=Rectangle 0,110,40,40 | Fill Color 255,90,90 | StrokeWidth 0\nShape8=Ellipse 40,130,20 | Fill Color 255,90,90 | StrokeWidth 0\nShape9=Combine Shape7 | Exclude Shape8\n"
                + "Shape10=Rectangle 80,115,40,30 | Fill Color 160,120,255 | StrokeWidth 0 | Rotate 30\nG=90 | 255,120,60 ; 0.0 | 255,220,80 ; 1.0\nR=0,0 | 255,255,255 ; 0.0 | 60,120,255 ; 1.0\nP=0,0 | LineTo 40,0 | CurveTo 40,40,60,20 | LineTo 0,40 | ClosePath 1");
        assertEquals(0xFF50A0FF, b.getPixel(30, 20));
        assertEquals("taken out", 0, b.getPixel(35, 130) >>> 24);
        assertEquals(0xFFFF5A5A, b.getPixel(8, 115));
        assertTrue("filled inside", b.getPixel(155, 70) >>> 24 == 255);
    }
}
