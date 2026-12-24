// Drizzle, GPL v2. Follows Rainmeter's MeterShape and Gfx::Shape (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.Shader;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Meter=Shape. */
final class Shapes extends Meter {
    private static final class Bad extends Exception { Bad(String m) { super(m); } }

    private static final class One {
        Path path = new Path();
        /** Where the line goes, when some parts of the path have none. */
        Path line;
        int fill = 0xFFFFFFFF, stroke = 0xFF000000;
        String[] fillGradient, strokeGradient;      // kind, options
        float width = 1, dashOffset, limit = 10;
        float[] dashes = {};
        Paint.Cap cap = Paint.Cap.BUTT;
        Paint.Join join = Paint.Join.MITER;
        float[] rotate, scale, skew, offset;        // values, then the anchor if there is one
        List<String> order = new ArrayList<>();
        boolean used;                               // part of another shape
        Matrix matrix;
        Paint fillPaint, strokePaint;
        Path outline() { return line == null ? path : line; }
    }

    private final Map<String, String> read = new LinkedHashMap<>();
    private List<One> shapes = new ArrayList<>();

    Shapes(Skin s, String n) { super(s, n); }
    @Override boolean manyMeasures() { return true; }

    @Override void read(Reader r) {
        super.read(r);
        boolean changed = read.isEmpty();
        for (Map.Entry<String, String> e : read.entrySet()) if (!r.text(e.getKey(), "").equals(e.getValue())) changed = true;
        if (changed) build(r);
        if (wSet && hSet) return;
        float right = 0, bottom = 0;
        for (One s : shapes) if (!s.used) { RectF b = bounds(s, s.matrix); right = Math.max(right, b.right); bottom = Math.max(bottom, b.bottom); }
        if (!wSet) w = (int) Math.ceil(right) + padding[0] + padding[2];
        if (!hSet) h = (int) Math.ceil(bottom) + padding[1] + padding[3];
    }

    /** An option and what it was, so that a change is seen even in one that a shape only names. */
    private String option(Reader r, String key) { String v = r.text(key, ""); read.put(key, v); return v; }

    private void build(Reader r) {
        read.clear();
        shapes = new ArrayList<>();
        Map<Integer, String> combined = new LinkedHashMap<>();
        for (int i = 1; ; i++) {
            String key = i == 1 ? "Shape" : "Shape" + i, def = option(r, key);
            if (def.isEmpty()) break;
            List<String> parts = parts(def);
            try {
                if (parts.isEmpty()) throw new Bad("Invalid shape: " + def);
                One s = new One();
                String[] is = word(parts.get(0));
                if (is[0].equals("combine")) { s.used = true; combined.put(i - 1, def); }
                else { create(s, r, is[0], is[1], parts.get(0)); for (String m : parts.subList(1, parts.size())) modify(s, r, m, key, false); }
                shapes.add(s);
            } catch (Bad e) { skin.error(name, key + ": " + e.getMessage()); break; }
        }
        for (Map.Entry<Integer, String> e : combined.entrySet())
            try { combine(r, e.getKey(), parts(e.getValue())); } catch (Bad x) { skin.error(name, "Shape" + (e.getKey() + 1) + ": " + x.getMessage()); break; }
        for (One s : shapes) finish(s, r);
    }

    private static List<String> parts(String s) { List<String> l = new ArrayList<>(); for (String p : Parser.split(s, '|')) if (!p.trim().isEmpty()) l.add(p.trim()); return l; }

    /** "Fill Color 1,2,3" is "fill" and "Color 1,2,3". */
    private static String[] word(String s) { String[] w = s.trim().split("\\s+", 2); return new String[]{Text.low(w[0]), w.length > 1 ? w[1] : ""}; }

    private static float[] numbers(Reader r, String s, int least, String what) throws Bad {
        List<String> l = s.trim().isEmpty() ? new ArrayList<>() : Parser.split(s, ',');
        while (!l.isEmpty() && l.get(l.size() - 1).trim().isEmpty()) l.remove(l.size() - 1);
        if (l.size() < least) throw new Bad(what + " has too few parameters");
        float[] a = new float[l.size()];
        for (int i = 0; i < a.length; i++) a[i] = l.get(i).trim().startsWith("*") ? Float.NaN : (float) r.p.toDouble(l.get(i), 0);       // * is the usual value
        return a;
    }

    private static float at(float[] a, int i, float def) { return i < a.length && !Float.isNaN(a[i]) ? a[i] : def; }

    private void create(One s, Reader r, String kind, String rest, String def) throws Bad {
        boolean open = false;
        switch (kind) {
            case "rectangle": {
                float[] a = numbers(r, rest, 4, "Rectangle");
                float rx = Math.min(Math.abs(at(a, 4, 0)), Math.abs(a[2]) / 2), ry = Math.min(Math.abs(at(a, 5, at(a, 4, 0))), Math.abs(a[3]) / 2);
                RectF b = new RectF(a[0], a[1], a[0] + a[2], a[1] + a[3]);
                b.sort();
                if (rx > 0 && ry > 0) s.path.addRoundRect(b, rx, ry, Path.Direction.CW); else s.path.addRect(b, Path.Direction.CW);
                return;
            }
            case "ellipse": {
                float[] a = numbers(r, rest, 3, "Ellipse");
                float rx = Math.abs(a[2]), ry = Math.abs(at(a, 3, a[2]));
                s.path.addOval(new RectF(a[0] - rx, a[1] - ry, a[0] + rx, a[1] + ry), Path.Direction.CW);
                return;
            }
            case "line": {
                float[] a = numbers(r, rest, 4, "Line");
                s.path.moveTo(a[0], a[1]);
                s.path.lineTo(a[2], a[3]);
                return;
            }
            case "arc": {
                float[] a = numbers(r, rest, 4, "Arc");
                s.path.setFillType(Path.FillType.EVEN_ODD);
                s.path.moveTo(a[0], a[1]);
                float rx = at(a, 4, (float) Math.hypot(a[2] - a[0], a[3] - a[1]) / 2);
                arc(s.path, a[0], a[1], a[2], a[3], rx, at(a, 5, rx), at(a, 6, 0), at(a, 7, 0) == 0, at(a, 8, 0) != 0);
                open = at(a, 9, 0) == 0;
                break;
            }
            case "curve": {
                float[] a = numbers(r, rest, 6, "Curve");
                s.path.setFillType(Path.FillType.EVEN_ODD);
                s.path.moveTo(a[0], a[1]);
                if (a.length < 8) { s.path.quadTo(a[4], a[5], a[2], a[3]); open = at(a, 6, 0) == 0; }
                else { s.path.cubicTo(a[4], a[5], a[6], a[7], a[2], a[3]); open = at(a, 8, 0) == 0; }
                break;
            }
            case "path": case "path1": open = path(s, r, option(r, rest.trim()), kind.equals("path1")); break;
            default: throw new Bad("Invalid shape: " + def);
        }
        if (open) s.fill = 0; else s.path.close();
        if (!open && s.line != null) s.line.lineTo(first[0], first[1]);
    }

    private final float[] first = new float[2];

    /** "0,0 | LineTo 10,0 | ArcTo ... | CurveTo ... | ClosePath 1". Says whether it stays open. */
    private boolean path(One s, Reader r, String def, boolean winding) throws Bad {
        List<String> l = parts(def);
        if (l.size() < 2) throw new Bad("Path shape has invalid parameters: " + def);
        float[] p = numbers(r, l.get(0), 2, "Path");
        s.path.setFillType(winding ? Path.FillType.WINDING : Path.FillType.EVEN_ODD);
        s.path.moveTo(p[0], p[1]);
        first[0] = p[0];
        first[1] = p[1];
        Path line = new Path();
        line.moveTo(p[0], p[1]);
        float x = p[0], y = p[1];
        boolean open = true, gaps = false, hide = false;
        for (String part : l.subList(1, l.size())) {
            String[] is = word(part);
            Path[] both = hide ? new Path[]{s.path} : new Path[]{s.path, line};
            float[] a;
            switch (is[0]) {
                case "lineto": a = numbers(r, is[1], 2, "LineTo"); for (Path k : both) k.lineTo(a[0], a[1]); break;
                case "arcto": {
                    a = numbers(r, is[1], 2, "ArcTo");
                    float rx = at(a, 2, (float) Math.hypot(a[0] - x, a[1] - y) / 2);
                    for (Path k : both) arc(k, x, y, a[0], a[1], rx, at(a, 3, rx), at(a, 4, 0), at(a, 5, 0) == 0, at(a, 6, 0) != 0);
                    break;
                }
                case "curveto":
                    a = numbers(r, is[1], 4, "CurveTo");
                    for (Path k : both) if (a.length < 6) k.quadTo(a[2], a[3], a[0], a[1]); else k.cubicTo(a[2], a[3], a[4], a[5], a[0], a[1]);
                    break;
                case "setnostroke": hide = r.p.toInt(is[1], 0) != 0; gaps |= hide; continue;
                case "setroundjoin": continue;
                case "closepath": open = r.p.toInt(is[1], 0) == 0; continue;
                default: throw new Bad("Invalid Path type: " + part);
            }
            x = a[0];
            y = a[1];
            if (hide) line.moveTo(x, y);
        }
        if (gaps) s.line = line;
        return open;
    }

    /** Direct2D's arcs are SVG's: from the current point to x, y on an ellipse. Drawn as curves of a quarter turn at most. */
    static void arc(Path p, float x0, float y0, float x, float y, float rx, float ry, float degrees, boolean clockwise, boolean large) {
        rx = Math.abs(rx);
        ry = Math.abs(ry);
        if (rx == 0 || ry == 0 || x0 == x && y0 == y) { p.lineTo(x, y); return; }
        double phi = Math.toRadians(degrees), cos = Math.cos(phi), sin = Math.sin(phi), dx = (x0 - x) / 2.0, dy = (y0 - y) / 2.0;
        double u = cos * dx + sin * dy, v = -sin * dx + cos * dy, big = u * u / (rx * rx) + v * v / (ry * ry), a = rx, b = ry;
        if (big > 1) { a *= Math.sqrt(big); b *= Math.sqrt(big); }
        double k = Math.sqrt(Math.max(0, (a * a * b * b - a * a * v * v - b * b * u * u) / (a * a * v * v + b * b * u * u))) * (large == clockwise ? -1 : 1);
        double cu = k * a * v / b, cv = -k * b * u / a, cx = cos * cu - sin * cv + (x0 + x) / 2.0, cy = sin * cu + cos * cv + (y0 + y) / 2.0;
        double from = Math.atan2((v - cv) / b, (u - cu) / a), sweep = Math.atan2((-v - cv) / b, (-u - cu) / a) - from;
        if (clockwise && sweep < 0) sweep += 2 * Math.PI; else if (!clockwise && sweep > 0) sweep -= 2 * Math.PI;
        int n = Math.max(1, (int) Math.ceil(Math.abs(sweep) / (Math.PI / 2) - 1e-6));
        double step = sweep / n, t = 4.0 / 3 * Math.tan(step / 4);
        for (int i = 0; i < n; i++) {
            double s = from + i * step, e = s + step;
            double[][] c = {{Math.cos(s) - t * Math.sin(s), Math.sin(s) + t * Math.cos(s)}, {Math.cos(e) + t * Math.sin(e), Math.sin(e) - t * Math.cos(e)}, {Math.cos(e), Math.sin(e)}};
            float[] o = new float[6];
            for (int j = 0; j < 3; j++) { o[2 * j] = (float) (cx + cos * a * c[j][0] - sin * b * c[j][1]); o[2 * j + 1] = (float) (cy + sin * a * c[j][0] + cos * b * c[j][1]); }
            if (i == n - 1) { o[4] = x; o[5] = y; }
            p.cubicTo(o[0], o[1], o[2], o[3], o[4], o[5]);
        }
    }

    private void modify(One s, Reader r, String m, String key, boolean inner) {
        String[] is = word(m);
        try {
            switch (is[0]) {
                case "fill": case "stroke": {
                    boolean fill = is[0].equals("fill");
                    String[] how = word(is[1]);
                    if (how[0].equals("color")) {
                        int c = r.p.toColor(how[1].trim());
                        if (fill) { s.fill = c; s.fillGradient = null; } else { s.stroke = c; s.strokeGradient = null; }
                    } else if (how[0].matches("(linear|radial)gradient1?")) {
                        String[] g = {how[0], option(r, how[1].trim())};
                        if (Parser.split(g[1], '|').size() < 2) throw new Bad(how[0] + " has invalid parameters: " + g[1]);
                        if (fill) s.fillGradient = g; else s.strokeGradient = g;
                    } else throw new Bad(is[0] + " has invalid parameters: " + is[1]);
                    return;
                }
                case "strokewidth": s.width = Math.max(0, at(numbers(r, is[1], 0, ""), 0, 0)); return;
                // Android has one kind of end for both ends and the dashes
                case "strokestartcap": case "strokeendcap": case "strokedashcap": {
                    String c = Text.low(is[1].trim());
                    if (!c.equals("flat")) s.cap = c.equals("square") ? Paint.Cap.SQUARE : Paint.Cap.ROUND;
                    return;
                }
                case "strokelinejoin": {
                    List<String> a = Parser.split(is[1], ',');
                    String j = Text.low(a.get(0));
                    s.join = j.equals("round") ? Paint.Join.ROUND : j.equals("bevel") ? Paint.Join.BEVEL : Paint.Join.MITER;
                    if (a.size() > 1) s.limit = (float) Math.max(1, r.p.toDouble(a.get(1), 10));
                    return;
                }
                case "strokedashes": s.dashes = numbers(r, is[1], 0, ""); return;
                case "strokedashoffset": s.dashOffset = Math.max(0, at(numbers(r, is[1], 0, ""), 0, 0)); return;
                case "extend":
                    if (inner) return;
                    for (String e : is[1].split(",")) if (!e.trim().isEmpty()) for (String x : parts(option(r, e.trim()))) modify(s, r, x, key, true);
                    return;
            }
            if (!move(s, r, is)) skin.error(name, key + ": Invalid shape modifier: " + m);
        } catch (Bad e) { skin.error(name, key + ": " + e.getMessage()); }
    }

    private boolean move(One s, Reader r, String[] is) throws Bad {
        switch (is[0]) {
            case "offset": s.offset = numbers(r, is[1], 2, "Offset"); return true;
            case "rotate": s.rotate = numbers(r, is[1], 1, "Rotate"); return true;
            case "scale": s.scale = numbers(r, is[1], 2, "Scale"); return true;
            case "skew": s.skew = numbers(r, is[1], 2, "Skew"); return true;
            case "transformorder":
                s.order.clear();
                for (String t : is[1].split(",")) { String k = Text.low(t.trim()); if (Arrays.asList("rotate", "scale", "skew", "offset").contains(k) && !s.order.contains(k)) s.order.add(k); }
                return true;
        }
        return false;
    }

    private void combine(Reader r, int id, List<String> parts) throws Bad {
        One from = other(id, word(parts.get(0))[1]), s = new One();
        s.path = moved(from);
        s.fill = from.fill;
        s.stroke = from.stroke;
        s.fillGradient = from.fillGradient;
        s.strokeGradient = from.strokeGradient;
        s.width = from.width;
        s.dashes = from.dashes;
        s.dashOffset = from.dashOffset;
        s.limit = from.limit;
        s.cap = from.cap;
        s.join = from.join;
        from.used = true;
        shapes.set(id, s);
        for (String part : parts.subList(1, parts.size())) {
            String[] is = word(part);
            Path.Op op = is[0].equals("union") ? Path.Op.UNION : is[0].equals("xor") ? Path.Op.XOR : is[0].equals("intersect") ? Path.Op.INTERSECT : is[0].equals("exclude") ? Path.Op.DIFFERENCE : null;
            if (op == null) { if (move(s, r, is)) continue; throw new Bad("definition contains invalid combine: " + part); }
            One o = other(id, is[1]);
            o.used = true;
            s.path.op(moved(o), op);
        }
    }

    private One other(int id, String s) throws Bad {
        String n = Text.low(s.trim());
        int k = n.startsWith("shape") ? Math.max(0, Text.whole(n.substring(5).trim().isEmpty() ? "1" : n.substring(5), 1) - 1) : -1;
        if (k < 0 || k >= shapes.size() || k == id) throw new Bad("cannot combine with: " + s);
        return shapes.get(k);
    }

    private static Path moved(One s) { Path p = new Path(s.path); Matrix m = matrix(s); if (m != null) p.transform(m); return p; }

    // ---- places and paints

    private static RectF bounds(One s, Matrix m) {
        Path line = new Path(s.outline()), fill = new Path(s.path);
        if (m != null) { line.transform(m); fill.transform(m); }
        RectF b = new RectF(), f = new RectF();
        line.computeBounds(b, true);
        fill.computeBounds(f, true);
        b.inset(-s.width / 2, -s.width / 2);
        return new RectF(Math.min(b.left, f.left), Math.min(b.top, f.top), Math.max(b.right, f.right), Math.max(b.bottom, f.bottom));
    }

    private static Matrix matrix(One s) {
        if (s.rotate == null && s.scale == null && s.skew == null && s.offset == null) return null;
        RectF b = bounds(s, null);
        List<String> order = new ArrayList<>(s.order);
        for (String k : new String[]{"rotate", "scale", "skew", "offset"}) if (!order.contains(k)) order.add(k);
        Matrix m = new Matrix();
        for (String k : order) {
            float[] v = k.equals("rotate") ? s.rotate : k.equals("scale") ? s.scale : k.equals("skew") ? s.skew : s.offset;
            if (v == null) continue;
            if (k.equals("offset")) { m.postTranslate(v[0], v[1]); continue; }
            int at = k.equals("rotate") ? 1 : 2;        // the anchor counts from the shape's corner; without one it's the center
            boolean own = v.length >= at + 2;
            float x = b.left + (own ? v[at] : b.width() / 2), y = b.top + (own ? v[at + 1] : b.height() / 2);
            if (at == 1) m.postRotate(v[0], x, y);
            else if (k.equals("scale")) m.postScale(v[0], v[1], x, y);
            else m.postSkew((float) Math.tan(Math.toRadians(v[0])), (float) Math.tan(Math.toRadians(v[1])), x, y);
        }
        return m;
    }

    private void finish(One s, Reader r) {
        if (s.used) return;
        s.matrix = matrix(s);
        s.fillPaint = Meter.fill(s.fill, true);
        if (s.fillGradient != null) gradient(s, s.fillPaint, s.fillGradient, r);
        s.strokePaint = Meter.fill(s.stroke, true);
        if (s.strokeGradient != null) gradient(s, s.strokePaint, s.strokeGradient, r);
        s.strokePaint.setStyle(Paint.Style.STROKE);
        s.strokePaint.setStrokeWidth(s.width);
        s.strokePaint.setStrokeCap(s.cap);
        s.strokePaint.setStrokeJoin(s.join);
        s.strokePaint.setStrokeMiter(s.limit);
        if (s.dashes.length > 0 && s.width > 0) {
            // in line widths, and an odd number goes round twice
            float[] d = new float[s.dashes.length % 2 == 0 ? s.dashes.length : 2 * s.dashes.length];
            float sum = 0;
            for (int i = 0; i < d.length; i++) sum += d[i] = Math.max(0, at(s.dashes, i % s.dashes.length, 0)) * s.width;
            if (sum > 0) s.strokePaint.setPathEffect(new DashPathEffect(d, s.dashOffset * s.width));
        }
    }

    private void gradient(One s, Paint p, String[] g, Reader r) {
        List<String> l = Parser.split(g[1], '|');
        List<float[]> at = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        for (String stop : l.subList(1, l.size())) {
            if (stop.trim().isEmpty()) continue;
            List<String> v = Parser.split(stop, ';');
            boolean ok = v.size() == 2;
            at.add(new float[]{ok ? Math.max(0, Math.min(1, (float) r.p.toDouble(v.get(1), 0))) : 0, at.size()});
            colors.add(ok ? r.p.toColor(v.get(0).trim()) : 0);
        }
        if (at.isEmpty()) return;
        if (at.size() == 1) { at.add(new float[]{at.get(0)[0] < 0.5f ? 1 : 0, 1}); colors.add(0); }
        at.sort((a, b) -> Float.compare(a[0], b[0]));
        float[] places = new float[at.size()];
        int[] c = new int[places.length];
        for (int i = 0; i < c.length; i++) { places[i] = at.get(i)[0]; c[i] = colors.get((int) at.get(i)[1]); }
        RectF b = bounds(s, null);
        p.setColor(0xFFFFFFFF);
        if (g[0].startsWith("linear")) {
            double d = (360 + r.p.toDouble(l.get(0), 0) % 360) % 360;
            float[] from = edge(d, b), to = edge(d + 180, b);
            p.setShader(new LinearGradient(from[0], from[1], to[0], to[1], c, places, Shader.TileMode.CLAMP));
            return;
        }
        float[] v;
        try { v = numbers(r, l.get(0), 2, "RadialGradient"); } catch (Bad e) { skin.error(name, e.getMessage()); return; }
        float rx = Math.abs(at(v, 4, b.width() / 2)), ry = Math.abs(at(v, 5, b.height() / 2));
        if (rx <= 0 || ry <= 0) return;
        // a circle at 0,0 that is stretched and moved into place; Android has no second center before version 12
        Matrix m = new Matrix();
        m.setScale(rx, ry);
        m.postTranslate(b.centerX() + v[0], b.centerY() + v[1]);
        float ox = at(v, 2, 0) / rx, oy = at(v, 3, 0) / ry;
        Shader sh;
        if ((ox != 0 || oy != 0) && ox * ox + oy * oy < 1 && android.os.Build.VERSION.SDK_INT >= 31) {
            long[] wide = new long[c.length];
            for (int i = 0; i < c.length; i++) wide[i] = android.graphics.Color.pack(c[i]);
            sh = new RadialGradient(ox, oy, 0, 0, 0, 1, wide, places, Shader.TileMode.CLAMP);
        } else sh = new RadialGradient(0, 0, 1, c, places, Shader.TileMode.CLAMP);
        sh.setLocalMatrix(m);
        p.setShader(sh);
    }

    /** Where a line at this angle through the middle of the shape leaves the gradient. */
    private static float[] edge(double degrees, RectF b) {
        double a = degrees % 360, t = Math.toRadians(a), tan = Math.atan2(b.height(), b.width());
        double axis = a < 90 ? t : a < 180 ? Math.PI - t : a < 270 ? t - Math.PI : 2 * Math.PI - t;
        double half = Math.hypot(b.width(), b.height()) / 2 * Math.cos(Math.abs(axis - tan));
        return new float[]{(float) (b.centerX() + half * Math.cos(t)), (float) (b.centerY() + half * Math.sin(t))};
    }

    @Override void draw(Canvas c) {
        RectF b = box();
        c.translate(b.left, b.top);
        for (One s : shapes) {
            if (s.used) continue;
            int save = c.save();
            if (s.matrix != null) c.concat(s.matrix);
            c.drawPath(s.path, s.fillPaint);
            if (s.width > 0) c.drawPath(s.outline(), s.strokePaint);
            c.restoreToCount(save);
        }
    }

    /** Only the shapes themselves take a tap. */
    @Override boolean hit(int x, int y) {
        RectF b = box();
        int px = Math.round(x - b.left), py = Math.round(y - b.top);
        for (One s : shapes) {
            if (s.used) continue;
            Path wide = new Path(), at = new Path(s.path);
            s.strokePaint.getFillPath(s.outline(), wide);
            if (s.matrix != null) { wide.transform(s.matrix); at.transform(s.matrix); }
            Region all = new Region(px - 1, py - 1, px + 2, py + 2), g = new Region();
            if (s.fillPaint.getShader() != null || s.fill >>> 24 != 0) if (g.setPath(at, all) && g.contains(px, py)) return true;
            if (s.width > 0 && g.setPath(wide, all) && g.contains(px, py)) return true;
        }
        return false;
    }
}
