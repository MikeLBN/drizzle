// Drizzle, GPL v2. Follows Rainmeter's Meter (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.ArrayList;
import java.util.List;

/** One thing a skin draws. */
public abstract class Meter extends Section {
    private static final int ABSOLUTE = 0, FROM_START = 1, FROM_END = 2;
    int posX, posY, w, h;
    private int relX, relY;
    boolean wSet, hSet, hidden, smooth, started;
    int[] padding = new int[4];       // left, top, right, bottom
    private int solid, solid2, bevel, light, dark;
    private double angle;
    private Matrix matrix;
    Meter previous;
    /** The meter this one is inside of, and those inside of this one, which show only where this one draws. */
    Meter container;
    final List<Meter> items = new ArrayList<>();
    final List<Measure> measures = new ArrayList<>();
    Mouse mouse = new Mouse();
    boolean over;
    String toolTip = "", toolTitle = "";

    Meter(Skin skin, String name) { super(skin, name); }

    static boolean known(String type) { return java.util.Arrays.asList("string", "bar", "histogram", "line", "shape", "image", "roundline", "rotator", "bitmap", "button", "textedit").contains(Text.low(type.trim())); }

    static Meter create(String type, Skin s, String name) {
        switch (Text.low(type.trim())) {
            case "string": return new Meters.Str(s, name);
            case "bar": return new Meters.Bar(s, name);
            case "histogram": return new Meters.Histogram(s, name);
            case "line": return new Meters.Line(s, name);
            case "shape": return new Shapes(s, name);
            case "image": return new Meters.Image(s, name);
            case "roundline": return new Dials.RoundLine(s, name);
            case "rotator": return new Dials.Rotator(s, name);
            case "bitmap": return new Frames.Bitmap(s, name);
            case "button": return new Frames.Button(s, name);
            case "textedit": return new Input.TextEdit(s, name);
        }
        s.error(name, "Meter=" + type.trim() + " isn't supported on Android");
        return null;
    }

    @Override Reader reader() { return new Reader(skin.parser, name, this, true); }

    void start() { started = true; }
    /** How many extra measures the meter takes. */
    boolean manyMeasures() { return false; }

    int x(boolean raw) { return relX != ABSOLUTE && previous != null ? previous.x(true) + (relX == FROM_END ? previous.w : 0) + posX : (container == null ? 0 : container.x(true)) + posX; }
    int y(boolean raw) { return relY != ABSOLUTE && previous != null ? previous.y(true) + (relY == FROM_END ? previous.h : 0) + posY : (container == null ? 0 : container.y(true)) + posY; }

    RectF box() {
        float x = x(false), y = y(false);
        return new RectF(x + padding[0], y + padding[1], x + w - padding[2], y + h - padding[3]);
    }

    /** Whether a place is where this meter can show at all. */
    boolean inside(int x, int y) { return container == null || !container.hidden && container.within(x, y) && container.inside(x, y); }
    private boolean within(int x, int y) { int mx = x(false), my = y(false); return x >= mx && x < mx + w && y >= my && y < my + h; }
    final boolean touched(int x, int y) { return inside(x, y) && hit(x, y); }
    boolean hit(int x, int y) { int mx = x(false), my = y(false); return x >= mx && x < mx + w && y >= my && y < my + h; }

    @Override void read(Reader r) {
        super.read(r);
        readContainer(r);
        measures.clear();
        for (int i = 1; ; i++) {
            Measure m = skin.measure(r.text(i == 1 ? "MeasureName" : "MeasureName" + i, ""));
            if (m == null) break;
            measures.add(m);
            if (!manyMeasures()) break;
        }
        String px = r.text("X", "0").trim(), py = r.text("Y", "0").trim();
        relX = relative(px);
        relY = relative(py);
        posX = r.p.toInt(relX == ABSOLUTE ? px : px.substring(0, px.length() - 1), 0);
        posY = r.p.toInt(relY == ABSOLUTE ? py : py.substring(0, py.length() - 1), 0);
        int padW = padding[0] + padding[2], padH = padding[1] + padding[3];
        padding = r.p.toRect(r.text("Padding", ""));
        int newW = r.whole("W", w - padW);
        wSet = r.defined;
        int newH = r.whole("H", h - padH);
        hSet = r.defined;
        w = newW + padding[0] + padding[2];
        h = newH + padding[1] + padding[3];
        hidden = r.flag("Hidden", false);
        solid = r.color("SolidColor", 0);
        solid2 = r.color("SolidColor2", solid);
        angle = r.number("GradientAngle", 0);
        bevel = r.whole("BevelType", 0);
        light = r.color("BevelColor", 0xFFFFFFFF);
        dark = r.color("BevelColor2", 0xFF000000);
        smooth = r.flag("AntiAlias", false);
        toolTip = r.flag("ToolTipHidden", skin.tipsHidden) ? "" : r.text("ToolTipText", "");
        toolTitle = r.text("ToolTipTitle", "");
        mouse.read(r);
        String m = r.text("TransformationMatrix", "");
        matrix = null;
        List<String> n = Parser.split(m, ';');
        if (n.size() == 6) {
            float[] f = new float[6];
            for (int i = 0; i < 6; i++) f[i] = (float) r.p.toDouble(n.get(i), 0);
            matrix = new Matrix();
            matrix.setValues(new float[]{f[0], f[2], f[4], f[1], f[3], f[5], 0, 0, 1});
        }
    }

    void readContainer(Reader r) {
        String c = r.text("Container", "");
        if (c.equalsIgnoreCase(container == null ? "" : container.name)) return;
        Meter to = c.isEmpty() || c.equalsIgnoreCase(name) ? null : skin.meter(c);
        for (Meter m = to; m != null; m = m.container) if (m == this) { to = null; break; }
        if (to == null && !c.isEmpty()) { if (!started) skin.error(name, c.equalsIgnoreCase(name) ? "Container cannot self-reference: " + c : "Invalid container: " + c); if (container == null) return; }
        container = to;
        skin.relate();
    }

    private static int relative(String s) { return s.endsWith("r") ? FROM_START : s.endsWith("R") ? FROM_END : ABSOLUTE; }

    boolean update() { return count(); }

    /** With what is inside of it, as far as this meter covers it. */
    final void showAll(Canvas c) {
        if (items.isEmpty()) { show(c); return; }
        if (w <= 0 || h <= 0 || hidden) return;
        float x = x(false), y = y(false);
        RectF b = new RectF(x, y, x + w, y + h);
        int save = c.saveLayer(b, null);
        for (Meter m : items) m.show(c);
        Paint keep = new Paint();
        keep.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN));
        c.saveLayer(b, keep);
        show(c);
        c.restoreToCount(save);
    }

    /** Whether it moves by itself between updates. */
    boolean moving() { return false; }

    final void show(Canvas c) {
        if (hidden) return;
        int save = c.save();
        if (matrix != null) c.concat(matrix);
        if (solid >>> 24 != 0 || solid2 >>> 24 != 0) {
            float x = x(false), y = y(false);
            c.drawRect(x, y, x + w, y + h, solid == solid2 ? fill(solid, smooth) : gradient(solid, solid2, angle, x, y, w, h));
        }
        if (bevel != 0) { float x = x(false), y = y(false); bevel(c, x, y, x + w, y + h, bevel == 2 ? dark : light, bevel == 2 ? light : dark); }
        draw(c);
        c.restoreToCount(save);
    }

    abstract void draw(Canvas c);

    boolean filled() { return solid >>> 24 != 0 || solid2 >>> 24 != 0; }

    /** Two pixels on each side: light on the left and top, dark on the others. */
    static void bevel(Canvas c, float l, float t, float r, float b, int light, int dark) {
        Paint one = fill(light, false), two = fill(dark, false);
        c.drawRect(l, t, l + 2, b, one);
        c.drawRect(l, t, r, t + 2, one);
        for (int i = 0; i < 2; i++) { c.drawRect(l + i, b - i - 1, r, b - i, two); c.drawRect(r - i - 1, t + i, r - i, b, two); }
    }

    /** 0 to 1, or how far a measure is on its way to the remainder's value: 43200 makes seconds of the day into the hours on a dial. */
    double around(int remainder) {
        if (measures.isEmpty()) return Double.NaN;
        Measure m = measures.get(0);
        if (!m.known) return 0;
        return remainder > 0 ? (double) ((long) m.value() % remainder) / remainder : m.relative();
    }

    static Paint fill(int color, boolean smooth) {
        Paint p = new Paint(smooth ? Paint.ANTI_ALIAS_FLAG : 0);
        p.setColor(color);
        return p;
    }

    static Paint gradient(int a, int b, double degrees, float x, float y, float w, float h) {
        double r = Math.toRadians(degrees), dx = Math.cos(r), dy = Math.sin(r), half = (Math.abs(w * dx) + Math.abs(h * dy)) / 2;
        float cx = x + w / 2, cy = y + h / 2;
        Paint p = new Paint();
        p.setShader(new LinearGradient((float) (cx - dx * half), (float) (cy - dy * half), (float) (cx + dx * half), (float) (cy + dy * half), a, b, Shader.TileMode.CLAMP));
        return p;
    }

    /** %1, %2 ... are the texts of the meter's measures. */
    String withMeasures(String s, int scaling, double scale, int decimals, boolean percent) {
        if (s.indexOf('%') >= 0) for (int i = measures.size(); i > 0; i--) s = s.replace("%" + i, measures.get(i - 1).string(scaling, scale, decimals, percent));
        return s;
    }
}
