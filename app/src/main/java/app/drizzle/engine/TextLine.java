// Drizzle, GPL v2. Follows Rainmeter's TextFormat and inline settings (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;

/** Text in which each character can have its own size, font, color and spacing, on as many lines as it needs. */
final class TextLine {
    /** Font sizes in skins are points at 96 dpi. */
    static final float POINT = 4f / 3f;

    /** What text looks like where no InlineSetting says otherwise. */
    static final class Look {
        String face = "Arial"; float points = 10; int weight; boolean italic; int color; boolean smooth;
        /** AccurateText=1. Else text has the room around it that Windows' older drawing gave it. */
        boolean accurate;
        List<Inline> inlines = new ArrayList<>();
    }

    /** One InlineSetting with its InlinePattern. */
    static final class Inline {
        String kind, face = "", textCase = "";
        double a, b;
        int color;
        Regex pattern;      // null for all of the text
        boolean hasA, hasB;
        /** The stops of a gradient. */
        int[] colors; float[] places;
    }

    private static final class Style {
        float size, before, after, blur, dx, dy;
        String face, features = "";
        int weight, color, shadow;
        boolean italic, underline, strike, inline;     // inline: the face comes from an InlineSetting
        Inline gradient;
        Style copy() {
            Style s = new Style();
            s.size = size; s.before = before; s.after = after; s.blur = blur; s.dx = dx; s.dy = dy; s.face = face; s.features = features; s.weight = weight; s.color = color; s.shadow = shadow;
            s.gradient = gradient; s.inline = inline; s.italic = italic; s.underline = underline; s.strike = strike;
            return s;
        }
        boolean same(Style o) {
            return size == o.size && before == o.before && after == o.after && blur == o.blur && dx == o.dx && dy == o.dy && face.equals(o.face) && features.equals(o.features) && inline == o.inline && gradient == o.gradient && weight == o.weight
                    && color == o.color && shadow == o.shadow && italic == o.italic && underline == o.underline && strike == o.strike;
        }
    }

    private final List<Row> rows = new ArrayList<>();

    private static final class Piece { Style style; String text; Paint paint; float width; float shift; }
    private static final class Row { final List<Piece> pieces = new ArrayList<>(); float width, ascent, descent, gap; int from, to; boolean more; }

    /** Parses "Size | 15"; null when Rainmeter would stop reading here. */
    static Inline inline(Parser p, String setting, String pattern, Skin log) {
        List<String> v = new ArrayList<>();
        for (String s : setting.split("\\|")) if (!s.trim().isEmpty()) v.add(s.trim());
        if (v.isEmpty()) return null;
        Inline n = new Inline();
        n.kind = Text.low(v.get(0));
        String one = v.size() > 1 ? v.get(1) : null, two = v.size() > 2 ? v.get(2) : null;
        switch (n.kind) {
            case "none": case "italic": case "oblique": case "underline": case "strikethrough": break;
            case "size": case "weight": if (one == null) return null; n.a = p.toDouble(one, 0); break;
            case "color": if (one == null) return null; n.color = p.toColor(one); break;
            case "face": if (one == null) return null; n.face = one; break;
            case "case": if (one == null) return null; n.textCase = Text.low(one); break;
            case "characterspacing":
                if (one == null) return null;
                n.hasA = !one.startsWith("*");
                n.a = n.hasA ? p.toDouble(one, 0) : 0;
                n.hasB = two != null && !two.startsWith("*");
                n.b = n.hasB ? p.toDouble(two, 0) : 0;
                break;
            case "shadow":
                if (v.size() < 5) return null;
                n.a = p.toDouble(v.get(1), 0);
                n.b = p.toDouble(v.get(2), 0);
                n.textCase = v.get(3);
                n.color = p.toColor(v.get(4));
                break;
            case "typography": if (one == null || one.length() != 4) return null; n.textCase = "'" + one.replace("'", "") + "' " + (two == null ? 1 : Text.whole(two, 1)); break;
            case "stretch": n.kind = "none"; break;      // Android has no equal
            default:
                if (!n.kind.startsWith("gradientcolor") || one == null) return null;
                n.kind = "gradient";
                n.a = p.toDouble(one, 0);
                int stops = v.size() - 2;
                if (stops < 1) return null;
                n.colors = new int[Math.max(2, stops)];
                n.places = new float[n.colors.length];
                for (int i = 0; i < stops; i++) {
                    List<String> c = Parser.split(v.get(i + 2), ';');
                    if (c.size() == 2) { n.colors[i] = p.toColor(c.get(0)); n.places[i] = (float) p.toDouble(c.get(1), 0); }
                }
                if (stops == 1) n.places[1] = n.places[0] < 0.5f ? 1 : 0;
                sort(n.places, n.colors);
        }
        if (!pattern.isEmpty() && !pattern.equals(".*")) {
            try { n.pattern = Regex.of(pattern); }
            catch (Regex.Bad e) { log.error(null, "InlinePattern: " + e.getMessage() + ": " + pattern); n.kind = "none"; }
        }
        return n;
    }

    /** Android wants the stops of a gradient in order. */
    static void sort(float[] places, int[] colors) {
        for (int i = 1; i < places.length; i++) for (int k = i; k > 0 && places[k] < places[k - 1]; k--) {
            float f = places[k]; places[k] = places[k - 1]; places[k - 1] = f;
            int c = colors[k]; colors[k] = colors[k - 1]; colors[k - 1] = c;
        }
    }

    /** The parts of the text a pattern picks: its captures when it has any, else all it matched. */
    static List<int[]> ranges(String s, Regex p) {
        List<int[]> out = new ArrayList<>();
        if (p == null) { if (!s.isEmpty()) out.add(new int[]{0, s.length()}); return out; }
        int at = 0;
        try {
            for (Regex.Match m; at <= s.length() && (m = p.find(s, at)) != null; at = m.end(0)) {
                if (m.end(0) == m.start(0)) break;
                int last = m.count() - 1;
                if (last == 0) out.add(new int[]{m.start(0), m.end(0)});
                for (int g = last; g > 0 && m.start(g) >= 0; g--) out.add(new int[]{m.start(g), m.end(g)});
            }
        } catch (Regex.TooMuch e) { /* the rest stays as it is */ }
        return out;
    }

    private final char[] c;
    private final Style[] at;
    private final Style base;
    private final boolean smooth, accurate;
    private final Fonts fonts;
    /** Points at 96 dpi, for the room around text. */
    private final float px;
    /** The text's size on one line for each of its paragraphs, or as wrap() left it. */
    float width, height;

    TextLine(String s, Look k, Fonts fonts) {
        base = new Style();
        this.fonts = fonts;
        smooth = k.smooth;
        accurate = k.accurate;
        px = k.points * POINT;
        base.face = k.face; base.size = Math.max(0.01f, px); base.weight = k.weight; base.italic = k.italic; base.color = k.color;
        if (!accurate) base.before = base.after = px / 144;
        c = s.toCharArray();
        at = new Style[c.length];
        if (k.inlines.isEmpty()) java.util.Arrays.fill(at, base); else for (int i = 0; i < c.length; i++) at[i] = base.copy();
        for (Inline n : k.inlines) {
            if (n.kind.equals("none")) continue;
            for (int[] r : ranges(s, n.pattern)) for (int i = r[0]; i < r[1]; i++) style(n, at[i], i, r[0]);
        }
        lines(-1);
    }

    private void style(Inline n, Style t, int i, int from) {
        switch (n.kind) {
            case "size": t.size = Math.max(0.01f, (float) n.a * POINT); break;
            case "weight": t.weight = Math.max(1, Math.min(999, (int) n.a)); break;
            case "color": t.color = n.color; t.gradient = null; break;
            case "gradient": t.gradient = n; break;
            case "face": t.face = n.face; t.inline = true; break;
            case "italic": case "oblique": t.italic = true; break;
            case "underline": t.underline = true; break;
            case "typography": t.features += (t.features.isEmpty() ? "" : ", ") + n.textCase; break;
            case "strikethrough": t.strike = true; break;
            case "characterspacing":
                if (n.hasA) t.before = (float) n.a * POINT;
                if (n.hasB) t.after = (float) n.b * POINT;
                break;
            case "shadow": t.dx = (float) n.a; t.dy = (float) n.b; t.blur = (float) Text.number(n.textCase, 0); t.shadow = n.color; break;
            case "case":
                boolean first = i == 0 || !Character.isLetterOrDigit(c[i - 1]);
                c[i] = n.textCase.equals("upper") || n.textCase.equals("proper") && first || n.textCase.equals("sentence") && i == from ? Character.toUpperCase(c[i]) : Character.toLowerCase(c[i]);
        }
    }

    // ---- lines

    /** Breaks the text into lines no wider than this, or only where it says so when wide is negative. */
    private void lines(float wide) {
        rows.clear();
        int from = 0;
        for (int i = 0; i <= c.length; i++) if (i == c.length || c[i] == '\n') { paragraph(from, i, wide); from = i + 1; }
        // a line end at the very end adds no line
        if (rows.size() > 1 && c.length > 2 && c[c.length - 1] == '\n') rows.remove(rows.size() - 1);
        width = height = 0;
        for (Row r : rows) { width = Math.max(width, r.width); height += r.ascent + r.descent + r.gap; }
        if (c.length == 0 || width <= 0) { height = 0; return; }
        // the gap between lines isn't there when there is one line
        if (new String(c).indexOf('\n') < 0) height -= rows.get(0).gap;
        if (accurate) { width = (float) Math.ceil(width - 0.001f); height = (float) Math.ceil(height - 0.001f); }
        else { width += px / 3; height += px / 8; }
    }

    private void paragraph(int from, int to, float wide) {
        if (wide < 0 || to == from) { rows.add(row(from, to)); return; }
        float[] w = new float[to - from];
        for (int i = from; i < to; ) {
            int j = i + 1;
            while (j < to && at[j].same(at[i])) j++;
            float[] part = new float[j - i];
            paint(at[i]).getTextWidths(c, i, j - i, part);
            System.arraycopy(part, 0, w, i - from, j - i);
            i = j;
        }
        BreakIterator b = BreakIterator.getLineInstance();
        b.setText(new String(c, from, to - from));
        int start = 0;
        while (start < w.length) {
            float sum = 0, solid = 0;     // solid: without the spaces at the end, which may hang over
            int i = start;
            for (; i < w.length; i++) { sum += w[i]; if (!Character.isWhitespace(c[from + i])) { solid = sum; if (solid > wide + 0.01f && i > start) break; } }
            int end = i;
            if (i < w.length) {
                end = b.isBoundary(i) ? i : b.preceding(i);
                if (end <= start) { end = i; if (Character.isLowSurrogate(c[from + end]) && end > start + 1) end--; }      // one long word
            }
            Row r = row(from + start, from + end);
            r.more = end < w.length;
            rows.add(r);
            start = end;
        }
    }

    /** The size it takes when it's broken into lines of this width. Without AccurateText the room at the sides counts too. */
    void wrap(float wide) { lines(Math.max(0, wide)); height += 1; }

    /**
     * Fits the text into a box: broken into lines, those that don't fit left out, with "…" where text is missing.
     * With room for one line only, it isn't broken, so that as much as possible shows.
     */
    void fit(float wide, float high) {
        wide = Math.max(0, wide);
        lines(wide);
        float y = 0;
        int fits = 0;
        for (Row r : rows) { y += r.ascent + r.descent + r.gap; if (y > high + 2 + r.gap) break; fits++; }
        if (fits >= rows.size()) return;
        if (fits <= 1) {
            lines(-1);
            while (rows.size() > 1) rows.remove(rows.size() - 1);
            Row r = rows.get(0);
            if (r.width > wide + 0.01f) rows.set(0, shorten(r, wide));
            return;
        }
        while (rows.size() > fits) rows.remove(rows.size() - 1);
        rows.set(fits - 1, shorten(rows.get(fits - 1), wide));
        rows.get(fits - 1).more = false;
    }

    /** Ends a line with "…" within the width. */
    private Row shorten(Row r, float wide) {
        int to = r.to;
        while (to > r.from) {
            Style last = at[to - 1];
            float dots = paint(last).measureText("…");
            Row n = row(r.from, to);
            if (n.width + dots <= wide || to == r.from + 1) {
                Piece p = new Piece();
                p.text = "…";
                p.paint = paint(last);
                p.width = dots;
                p.style = last;
                p.shift = (last.before - last.after) / 2;
                while (!n.pieces.isEmpty() && n.pieces.get(n.pieces.size() - 1).text.trim().isEmpty()) n.pieces.remove(n.pieces.size() - 1);
                n.pieces.add(p);
                n.width += dots;
                return n;
            }
            to--;
        }
        return r;
    }

    private Row row(int from, int to) {
        Row r = new Row();
        r.from = from;
        r.to = to;
        int solid = to;
        while (solid > from && Character.isWhitespace(c[solid - 1])) solid--;     // spaces at the end have no width
        int i = from;
        while (i < to) {
            int j = i + 1;
            while (j < to && j != solid && (at[j].same(at[i]) || Character.isLowSurrogate(c[j]))) j++;
            Piece p = new Piece();
            p.text = new String(c, i, j - i);
            p.style = at[i];
            p.paint = paint(at[i]);
            p.width = p.paint.measureText(p.text);
            // spacing before each letter; Android puts half of it on each side
            p.shift = (at[i].before - at[i].after) / 2;
            r.pieces.add(p);
            if (i < solid) r.width += p.width;
            metrics(r, p.paint);
            i = j;
        }
        if (r.pieces.isEmpty()) metrics(r, paint(base));
        return r;
    }

    private static void metrics(Row r, Paint p) {
        Paint.FontMetrics m = p.getFontMetrics();
        r.ascent = Math.max(r.ascent, -m.ascent);
        r.descent = Math.max(r.descent, m.descent);
        r.gap = Math.max(r.gap, m.leading);
    }

    private final java.util.Map<Style, Paint> paints = new java.util.IdentityHashMap<>();

    private Paint paint(Style s) {
        Paint p = paints.get(s);
        if (p != null) return p;
        p = new Paint(Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG | (smooth ? Paint.ANTI_ALIAS_FLAG : 0));
        p.setTypeface(fonts.get(s.face, s.weight, s.italic, s.inline));
        p.setTextSize(s.size);
        p.setColor(s.color);
        p.setUnderlineText(s.underline);
        p.setStrikeThruText(s.strike);
        if (!s.features.isEmpty()) p.setFontFeatureSettings(s.features);
        p.setLetterSpacing((s.before + s.after) / s.size);
        if (s.shadow != 0) p.setShadowLayer(Math.max(0.01f, s.blur), s.dx, s.dy, s.shadow);
        paints.put(s, p);
        return p;
    }

    // ---- drawing

    /** align: 0 left, 1 center, 2 right, 3 justify; down: 0 top, 1 center, 2 bottom, both within the box. */
    void draw(Canvas k, float x, float y, float wide, float high, int align, int down, Integer onlyColor) {
        float tall = 0, gap = rows.isEmpty() ? 0 : rows.get(0).gap, extra = px / 8 - gap;
        for (Row r : rows) tall += r.ascent + r.descent + r.gap;
        y += down == 0 ? 0 : down == 1 ? (high - tall - extra) / 2 : high - tall - extra;
        if (!accurate) x += align == 0 || align == 3 ? px / 6 : align == 2 ? -px / 6 : 0;
        for (int n = 0; n < rows.size(); n++) {
            Row r = rows.get(n);
            float to = x + (align == 1 ? (wide - r.width) / 2 : align == 2 ? wide - r.width : 0), stretch = 0;
            if (n > 0) y += r.gap;
            if (align == 3 && r.more) { int spaces = 0; for (int i = r.from; i < r.to; i++) if (c[i] == ' ') spaces++; if (r.to > r.from && c[r.to - 1] == ' ') spaces--; if (spaces > 0) stretch = Math.max(0, (wide - r.width) / spaces); }
            y += r.ascent;
            for (Piece p : r.pieces) {
                Paint paint = p.paint;
                if (onlyColor != null) { paint = new Paint(paint); paint.setColor(onlyColor); }
                else if (p.style.gradient != null) paint = gradient(p, to, y - r.ascent, y + r.descent);
                if (stretch == 0) k.drawText(p.text, to + p.shift, y, paint);
                else {
                    float word = to;
                    for (String w : p.text.split("(?<= )")) { k.drawText(w, word + p.shift, y, paint); word += paint.measureText(w) + (w.endsWith(" ") ? stretch : 0); }
                    to = word - p.width;
                }
                to += p.width;
            }
            y += r.descent;
        }
    }

    private static Paint gradient(Piece p, float left, float top, float bottom) {
        Inline g = p.style.gradient;
        Paint n = new Paint(p.paint);
        double r = Math.toRadians(g.a), dx = Math.cos(r), dy = Math.sin(r), half = (Math.abs(p.width * dx) + Math.abs((bottom - top) * dy)) / 2;
        float cx = left + p.width / 2, cy = (top + bottom) / 2;
        n.setColor(0xFF000000);
        n.setShader(new LinearGradient((float) (cx + dx * half), (float) (cy + dy * half), (float) (cx - dx * half), (float) (cy - dy * half), g.colors, g.places, Shader.TileMode.CLAMP));
        return n;
    }

    /** Without a limit in height; broken into lines only with a width of 0 or more. */
    void plain(float wide) { lines(wide); }

    /** The visible text, for tests. */
    String visible() {
        StringBuilder b = new StringBuilder();
        for (Row r : rows) { if (b.length() > 0) b.append('\n'); for (Piece p : r.pieces) b.append(p.text); }
        return b.toString();
    }
}
