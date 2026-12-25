// Drizzle, GPL v2. Follows Rainmeter's meters (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.List;

/** The kinds of meter Drizzle draws. */
final class Meters {
    private Meters() {}

    static final int BLACK = 0xFF000000, WHITE = 0xFFFFFFFF, GREEN = 0xFF008000;

    static class Str extends Meter {
        private String prefix = "", postfix = "", text = "", textCase = "", effect = "";
        String shown = "";
        TextLine.Look look = new TextLine.Look();
        private int effectColor, scaling, decimals, clip, clipW, clipH;
        int across, down;
        private double scale = 1, turn;
        private boolean percent, wholeScale, trailing, clipping;
        private TextLine line;
        private float fitW, fitH;

        Str(Skin s, String n) { super(s, n); }
        @Override boolean manyMeasures() { return true; }

        @Override void read(Reader r) {
            int oldW = w, oldH = h;
            super.read(r);
            if (!wSet) w = oldW;
            if (!hSet) h = oldH;
            look = new TextLine.Look();
            look.accurate = skin.accurate;
            look.smooth = smooth;
            look.color = r.color("FontColor", BLACK);
            effectColor = r.color("FontEffectColor", BLACK);
            effect = Text.low(r.text("StringEffect", ""));
            look.face = r.text("FontFace", "Arial");
            if (look.face.isEmpty()) look.face = "Arial";
            look.points = (float) r.number("FontSize", 10);
            if (look.points < 0) look.points = 10;
            style(look, Text.low(r.text("StringStyle", "")));
            int weight = r.whole("FontWeight", 0);
            if (weight > 0 && weight < 1000) look.weight = weight;
            textCase = Text.low(r.text("StringCase", ""));
            clip = r.whole("ClipString", 0);
            clipW = r.whole("ClipStringW", -1);
            clipH = r.whole("ClipStringH", -1);

            String a = Text.low(r.text("StringAlign", "left"));
            across = a.startsWith("right") ? 2 : a.startsWith("center") ? 1 : a.startsWith("justify") ? 3 : 0;
            String v = a.replaceFirst("^(left|right|center|justify)", "");
            down = v.equals("bottom") ? 2 : v.equals("center") ? 1 : 0;

            for (int i = 1; ; i++) {
                String num = i == 1 ? "" : Integer.toString(i), s = r.text("InlineSetting" + num, "");
                if (s.isEmpty()) break;
                TextLine.Inline n = TextLine.inline(r.p, s, r.text("InlinePattern" + num, ""), skin);
                if (n == null) break;
                look.inlines.add(n);
            }
            boolean own = true;      // whether FontFace is used at all
            for (TextLine.Inline n : look.inlines) if (n.kind.equals("face")) { skin.font(n.face, true); own &= n.pattern != null; }
            if (own) skin.font(look.face, false);

            prefix = r.text("Prefix", "");
            postfix = r.text("Postfix", "");
            text = r.text("Text", "");
            turn = r.number("Angle", 0);
            percent = r.flag("Percentual", false);
            decimals = r.whole("NumOfDecimals", -1);
            String auto = r.text("AutoScale", "0");
            int n = Text.whole(auto, 0);
            scaling = n == 0 ? 0 : (n == 2 ? 2 : 1) + (Text.low(auto).contains("k") ? 2 : 0);
            String sc = r.text("Scale", "1");
            wholeScale = sc.indexOf('.') < 0;
            scale = r.p.toDouble(sc, 1);
            if (scale == 0) scale = 1;
            trailing = r.flag("TrailingSpaces", false);
            line = null;
        }

        static void style(TextLine.Look k, String style) { k.weight = style.startsWith("bold") ? Fonts.BOLD : Fonts.OWN; k.italic = style.endsWith("italic"); }

        @Override int x(boolean raw) { int x = super.x(raw); return raw ? x : across == 1 ? x - w / 2 : across == 2 ? x - w : x; }
        @Override int y(boolean raw) { int y = super.y(raw); return raw ? y : down == 1 ? y - h / 2 : down == 2 ? y - h : y; }

        String text() {
            int d = decimals != -1 ? decimals : wholeScale && (percent || scaling == 0) ? 0 : 1;
            return prefix + (measures.isEmpty() ? text : text.isEmpty() ? measures.get(0).string(scaling, scale, d, percent) : withMeasures(text, scaling, scale, d, percent)) + postfix;
        }

        @Override boolean update() {
            if (!super.update()) return false;
            set(text());
            return true;
        }

        void set(String s) {
            s = s.replace("\r", "");
            switch (textCase) {
                case "upper": s = s.toUpperCase(java.util.Locale.ROOT); break;
                case "lower": s = Text.low(s); break;
                case "proper":
                    StringBuilder b = new StringBuilder(Text.low(s));
                    for (int i = 0; i < b.length(); i++) if (i == 0 || Character.isWhitespace(b.charAt(i - 1))) b.setCharAt(i, Character.toUpperCase(b.charAt(i)));
                    s = b.toString();
            }
            if (trailing) s += "\u200B";
            if (line != null && s.equals(shown)) return;
            shown = s;
            line = new TextLine(s, look, skin.fonts);
            fitW = -1;
            int oldW = w, oldH = h;
            measureText();
            if (w != oldW || h != oldH) skin.resized = true;
        }

        /** The size the text needs, in as far as the skin doesn't set it. */
        private void measureText() {
            if (wSet && hSet) return;
            int padW = padding[0] + padding[2], padH = padding[1] + padding[3];
            float tw = line.width, th = line.height;
            if (clip == 2) {
                clipping = false;
                float to = -1;
                if (wSet) { to = w - padW; clipping = true; }
                else if (clipW != -1) { to = tw; if (tw > clipW) { to = clipW; clipping = true; } }
                else if (hSet) clipping = th > h - padH;
                else if (clipH != -1 && th > clipH) { clipping = true; th = clipH; }
                if (to >= 0) {
                    if (th > 0) { line.wrap(to); fitW = -1; tw = to; th = line.height; }
                    if (clipH != -1 && th > clipH) th = clipH;
                }
            }
            if (!wSet) w = (int) tw + padW;
            if (!hSet) h = (int) th + padH;
        }

        String shown() { return shown; }

        boolean clips() { return clip == 1 || clip == 2 && (clipping || wSet && hSet); }

        /** Lines and "…" for the box the text has. */
        private void fit(RectF b) {
            if (fitW == b.width() && fitH == b.height()) return;
            fitW = b.width();
            fitH = b.height();
            if (clips()) line.fit(fitW, fitH); else line.plain(across == 3 ? fitW : -1);
        }

        @Override void draw(Canvas c) {
            if (line == null) return;
            RectF b = box();
            fit(b);
            if (turn != 0) c.rotate((float) Math.toDegrees(turn), across == 1 ? b.centerX() : across == 2 ? b.right : b.left, b.top);
            boolean cut = clips();
            if (effect.equals("shadow")) at(c, b, 1, 1, effectColor, cut);
            else if (effect.equals("border")) for (int[] o : new int[][]{{0, 1}, {1, 0}, {0, -1}, {-1, 0}}) at(c, b, o[0], o[1], effectColor, cut);
            at(c, b, 0, 0, null, cut);
        }

        private void at(Canvas c, RectF b, int dx, int dy, Integer color, boolean cut) {
            int save = c.save();
            if (cut) c.clipRect(b.left + dx, b.top + dy, b.right + dx, b.bottom + dy);
            line.draw(c, b.left + dx, b.top + dy, b.width(), b.height(), across, down, color);
            c.restoreToCount(save);
        }
    }

    static final class Bar extends Meter {
        private int color, border;
        private boolean across, flip;
        private double value;
        private final Picture picture;
        Bar(Skin s, String n) { super(s, n); picture = new Picture(s, n, "", true); }
        @Override void read(Reader r) {
            super.read(r);
            color = r.color("BarColor", GREEN);
            across = r.text("BarOrientation", "").equalsIgnoreCase("Horizontal");
            flip = r.flag("Flip", false);
            border = Math.max(0, r.whole("BarBorder", 0));
            picture.read(r);
            if (picture.load(r.text("BarImage", ""))) { w = picture.width() + padding[0] + padding[2]; h = picture.height() + padding[1] + padding[3]; }
        }
        @Override boolean update() {
            if (!super.update() || measures.isEmpty()) return false;
            value = measures.get(0).relative();
            return true;
        }
        @Override void draw(Canvas c) {
            RectF b = box();
            float all = (across ? b.width() : b.height()) - 2 * border, size = (float) (all * Math.max(0, Math.min(1, value)));
            if (picture.bitmap != null) { picture(c, b, Math.round(size)); return; }
            if (size <= 0) return;
            if (across) { if (flip) b.left = b.right - size; else b.right = b.left + size; }
            else { if (flip) b.bottom = b.top + size; else b.top = b.bottom - size; }
            c.drawRect(b, fill(color, smooth));
        }
        /** The picture's first and last pixels are the bar's ends, and as much of it as the value says is between them. */
        private void picture(Canvas c, RectF b, int size) {
            int w = picture.width(), h = picture.height(), k = border;
            if (across) {
                float x = flip ? b.right - size - 2 * k : b.left;
                picture.draw(c, x, b.top, x + k, b.bottom, 0, 0, k, h);
                picture.draw(c, x + k + size, b.top, x + size + 2 * k, b.bottom, w - k, 0, w, h);
                int from = flip ? w - size - k : k;
                picture.draw(c, x + k, b.top, x + k + size, b.bottom, from, 0, from + size, h);
            } else {
                float y = flip ? b.top : b.bottom - size - 2 * k;
                picture.draw(c, b.left, y, b.right, y + k, 0, 0, w, k);
                picture.draw(c, b.left, y + k + size, b.right, y + size + 2 * k, 0, h - k, w, h);
                int from = flip ? k : h - size - k;
                picture.draw(c, b.left, y + k, b.right, y + k + size, 0, from, w, from + size);
            }
        }
    }

    /** What Histogram and Line share: the last values, one for each pixel. */
    abstract static class Graph extends Meter {
        boolean auto, flip, fromLeft, across;
        int pos;
        double[][] values = {};
        Graph(Skin s, String n) { super(s, n); }
        abstract int lines();
        int length() { return Math.max(0, across ? h : w); }
        @Override void read(Reader r) {
            super.read(r);
            auto = r.flag("AutoScale", false);
            flip = r.flag("Flip", false);
            fromLeft = r.text("GraphStart", "").equalsIgnoreCase("Left");
            across = r.text("GraphOrientation", "").equalsIgnoreCase("Horizontal");
        }
        void resize() {
            if (values.length != lines() || values.length > 0 && values[0].length != length()) { values = new double[lines()][length()]; pos = 0; }
        }
        @Override boolean update() {
            if (!super.update() || measures.isEmpty()) return false;
            resize();
            if (length() == 0) return true;
            for (int i = 0; i < values.length && i < measures.size(); i++) { Measure m = measures.get(i); values[i][pos] = m.known ? m.value() : Double.NaN; }
            pos = (pos + 1) % length();
            return true;
        }
        static double powerOfTwo(double v) { double p = 2; while (p < v && p < Double.MAX_VALUE / 2) p *= 2; return p; }
    }

    static final class Histogram extends Graph {
        private final int[] colors = new int[3];
        private final double[] low = new double[2], high = {1, 1};
        private final Picture[] pictures = new Picture[3];
        Histogram(Skin s, String n) { super(s, n); for (int i = 0; i < 3; i++) pictures[i] = new Picture(s, n, new String[]{"Primary", "Secondary", "Both"}[i], true); }
        @Override boolean manyMeasures() { return true; }
        @Override int lines() { return Math.min(2, Math.max(1, measures.size())); }
        @Override void read(Reader r) {
            super.read(r);
            if (measures.size() == 1) { Measure m = skin.measure(r.text("SecondaryMeasureName", "")); if (m != null) measures.add(m); }
            colors[0] = r.color("PrimaryColor", GREEN);
            colors[1] = r.color("SecondaryColor", 0xFFFF0000);
            colors[2] = r.color("BothColor", 0xFFFFFF00);
            String[] files = {r.text("PrimaryImage", ""), r.text("SecondaryImage", ""), r.text("BothImage", "")};
            boolean all = measures.size() < 2 || !files[1].isEmpty() && !files[2].isEmpty();
            if (!all && !files[0].isEmpty()) skin.warning(name, "SecondaryImage and BothImage not defined");
            for (int i = 0; i < 3; i++) { pictures[i].read(r); pictures[i].load(all ? files[i] : ""); }
            if (pictures[0].bitmap != null) { w = pictures[0].width() + padding[0] + padding[2]; h = pictures[0].height() + padding[1] + padding[3]; }
        }
        @Override boolean update() {
            if (!super.update()) return false;
            double top = 0;
            for (int i = 0; i < values.length; i++) {
                low[i] = measures.get(i).min;
                high[i] = measures.get(i).max;
                if (auto) { for (double v : values[i]) if (v > top) top = v; high[i] = powerOfTwo(top); }
            }
            return true;
        }
        private int bar(int line, int at, int size) {
            double range = high[line] - low[line], v = range < 0 ? 0 : range == 0 ? 1 : (values[line][at] - low[line]) / range;
            return Math.max(0, Math.min(size, (int) (size * v)));
        }
        @Override void draw(Canvas c) {
            if (values.length == 0) return;
            RectF b = box();
            int n = (int) (across ? b.height() : b.width()), size = (int) (across ? b.width() : b.height()), len = values[0].length;
            if (n <= 0 || size <= 0 || len == 0) return;
            // all bars of a color are one shape, so neighbors can't overlap or leave gaps when the skin is enlarged
            Path[] paths = {new Path(), new Path(), new Path()};
            for (int i = 0; i < n; i++) {
                int at = (i + pos) % len, one = bar(0, at, size), place = fromLeft && !across || across && flip ? n - 1 - i : i;
                if (values.length == 1) { add(paths[0], b, place, 0, one); continue; }
                int two = bar(1, at, size), both = Math.min(one, two);
                add(paths[2], b, place, 0, both);
                if (two > one) add(paths[1], b, place, both, two); else add(paths[0], b, place, both, one);
            }
            for (int i = 0; i < 3; i++) {
                if (paths[i].isEmpty()) continue;
                if (pictures[i].bitmap == null) { c.drawPath(paths[i], fill(colors[i], false)); continue; }
                int save = c.save();
                c.clipPath(paths[i]);
                pictures[i].draw(c, b.left, b.top, b.left + pictures[i].width(), b.top + pictures[i].height(), 0, 0, pictures[i].width(), pictures[i].height());
                c.restoreToCount(save);
            }
        }
        private void add(Path p, RectF b, int i, int from, int to) {
            if (to <= from) return;
            if (across) {
                if (fromLeft) p.addRect(b.left + from, b.top + i, b.left + to, b.top + i + 1, Path.Direction.CW);
                else p.addRect(b.right - to, b.top + i, b.right - from, b.top + i + 1, Path.Direction.CW);
            } else if (flip) p.addRect(b.left + i, b.top + from, b.left + i + 1, b.top + to, Path.Direction.CW);
            else p.addRect(b.left + i, b.bottom - to, b.left + i + 1, b.bottom - from, Path.Direction.CW);
        }
    }

    static final class Line extends Graph {
        private int count = 1, gridColor;
        private int[] colors = {};
        private double[] scales = {};
        private float width = 1;
        private boolean grid;
        private Paint.Join join = Paint.Join.MITER;
        private float miter = 10;
        Line(Skin s, String n) { super(s, n); }
        @Override boolean manyMeasures() { return true; }
        @Override int lines() { return count; }
        @Override void read(Reader r) {
            super.read(r);
            count = Math.max(0, Math.min(64, r.whole("LineCount", 1)));
            colors = new int[count];
            scales = new double[count];
            for (int i = 0; i < count; i++) {
                String num = i == 0 ? "" : Integer.toString(i + 1);
                colors[i] = r.color("LineColor" + num, WHITE);
                scales[i] = r.number("Scale" + num, 1);
            }
            width = (float) Math.max(1, r.number("LineWidth", 1));
            grid = r.flag("HorizontalLines", false);
            gridColor = r.color("HorizontalLineColor", r.color("HorizontalColor", BLACK));
            String j = r.text("LineJoin", "");
            join = j.equalsIgnoreCase("Round") ? Paint.Join.ROUND : j.equalsIgnoreCase("Bevel") ? Paint.Join.BEVEL : Paint.Join.MITER;
            miter = (float) Math.max(0.1, r.number("MiterLimit", 10));
        }
        @Override void draw(Canvas c) {
            if (values.length == 0 || measures.isEmpty() || length() == 0) return;
            double low = Double.MAX_VALUE, high = -Double.MAX_VALUE;
            for (Measure m : measures) { low = Math.min(low, m.min); high = Math.max(high, m.max); }
            if (auto) {
                double top = 0;
                for (int i = 0; i < count; i++) for (double v : values[i]) if (v * scales[i] > top) top = v * scales[i];
                high = powerOfTwo(top);
            }
            RectF b = box();
            Paint p = new Paint(smooth ? Paint.ANTI_ALIAS_FLAG : 0);
            p.setStyle(Paint.Style.STROKE);
            if (grid) {
                int tall = (int) b.height(), most = tall / 4, power = 2;
                while (power < most) power *= 2;
                int lines = (int) (Math.min(high, Integer.MAX_VALUE) % power) + 1;
                p.setColor(gridColor);
                p.setStrokeWidth(1);
                for (int j = 0; j < lines; j++) {
                    float y = b.bottom - (j + 1) * tall / (lines + 1) - 0.5f;
                    c.drawLine(b.left, y, b.right - 1, y, p);
                }
            }
            p.setStrokeWidth(width);
            p.setStrokeJoin(join);
            p.setStrokeMiter(miter);
            int n = (int) (across ? b.height() : b.width());
            float size = (across ? b.width() : b.height()) - 1;
            for (int i = 0; i < count; i++) {
                Path path = new Path();
                boolean on = false;
                for (int k = 0; k < n; k++) {
                    if (Double.isNaN(values[i][(pos + k) % values[i].length])) { on = false; continue; }    // nothing known, nothing drawn
                    float v = place(values[i][(pos + k) % values[i].length] * scales[i] - low * scales[i], high - low, size);
                    float along = (across ? flip : fromLeft) ? (across ? b.bottom : b.right) - k : (across ? b.top : b.left) + k;
                    float over = across ? b.left + (fromLeft ? v : size - v + 1) : b.top + (flip ? v : size - v + 1);
                    if (!on) path.moveTo(across ? over : along, across ? along : over);
                    else path.lineTo(across ? over : along, across ? along : over);
                    on = true;
                }
                p.setColor(colors[i]);
                c.drawPath(path, p);
            }
        }
        private static float place(double v, double range, float size) {
            if (range == 0) return size;
            if (range < 0) return 0;
            return Math.max(0.55f, Math.min(size + 0.55f, (float) (v * size / range) + 0.55f));
        }
    }

    static final class Image extends Meter {
        private String file = "", mask = "", shown = "";
        private final Picture picture, over;
        private int fitting;
        private boolean tile, still;
        private int[] margins = new int[4];
        Image(Skin s, String n) { super(s, n); picture = new Picture(s, n, "", false); over = new Picture(s, n, "", false); }
        @Override boolean manyMeasures() { return true; }
        @Override void read(Reader r) {
            int oldW = w, oldH = h;
            super.read(r);
            if (!wSet) w = oldW;
            if (!hSet) h = oldH;
            file = r.text("ImageName", "");
            mask = r.text("MaskImageName", "");
            tile = r.flag("Tile", false);
            fitting = tile ? 0 : r.whole("PreserveAspectRatio", 0);
            margins = r.p.toRect(r.text("ScaleMargins", ""));
            picture.read(r);
            over.read(r);
            still = false;
        }
        @Override boolean update() {
            if (!super.update() || still) return false;
            String f = file;
            if (!measures.isEmpty()) {
                f = withMeasures(file, 0, 1, 0, false);
                if (f.equals(file)) f = measures.get(0).string(0, 1, 0, false);       // a name without %1 in it isn't used
            } else still = !dynamic;
            shown = f;
            int oldW = w, oldH = h, padW = padding[0] + padding[2], padH = padding[1] + padding[3];
            if (picture.load(f)) {
                Picture p = over.load(mask) ? over : picture;
                int iw = p.width(), ih = p.height();
                if (!hSet) h = (!wSet || tile ? ih : (w - padW) * ih / iw) + padH;
                if (!wSet) w = (!hSet || tile ? iw : (h - padH) * iw / ih) + padW;
            } else { if (!wSet) w = 0; if (!hSet) h = 0; }
            if (w != oldW || h != oldH) skin.resized = true;
            return true;
        }
        @Override void draw(Canvas c) {
            if (picture.bitmap == null) return;
            RectF b = box();
            int iw = picture.width(), ih = picture.height();
            if (b.width() <= 0 || b.height() <= 0) return;
            float image = iw / (float) ih, meter = b.width() / b.height();
            boolean masked = over.bitmap != null;
            if (tile && !masked) { picture.tile(c, b); return; }
            if (!masked && fitting != 1 && fitting != 2) { picture.stretch(c, b, margins); return; }
            if (!masked && fitting == 1) {
                if (wSet && hSet) {
                    float wide = image > meter ? b.width() : b.height() * image, tall = image > meter ? b.width() / image : b.height();
                    b.set(b.centerX() - wide / 2, b.centerY() - tall / 2, b.centerX() + wide / 2, b.centerY() + tall / 2);
                }
                picture.draw(c, b.left, b.top, b.right, b.bottom, 0, 0, iw, ih);
                return;
            }
            // as much of it as has the meter's shape
            int cw = image > meter ? Math.max(1, Math.round(ih * meter)) : iw, ch = image > meter ? ih : Math.max(1, Math.round(iw / meter)), x = (iw - cw) / 2, y = (ih - ch) / 2;
            if (!masked) { picture.draw(c, b.left, b.top, b.right, b.bottom, x, y, x + cw, y + ch); return; }
            int save = c.saveLayer(b, null);
            picture.draw(c, b.left, b.top, b.right, b.bottom, x, y, x + cw, y + ch);
            Paint keep = new Paint(Paint.FILTER_BITMAP_FLAG);
            keep.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            c.drawBitmap(over.bitmap, null, b, keep);
            c.restoreToCount(save);
        }
    }
}
