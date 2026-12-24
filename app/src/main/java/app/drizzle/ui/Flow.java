// Drizzle, GPL v2.
package app.drizzle.ui;

import java.util.ArrayList;
import java.util.List;

/**
 * Makes an arrangement for a screen of another shape. What fits stays together as it is. Otherwise it is taken apart where there are
 * gaps, columns first and then what is below each other, and put into new columns in the same order. Skins get smaller only when
 * there is no other way to fit them.
 */
final class Flow {
    private Flow() {}

    static final class Box {
        float x, y, w, h;
        Box(float x, float y, float w, float h) { this.x = x; this.y = y; this.w = w; this.h = h; }
    }

    /** Boxes that keep their places to each other, and the gap above them. */
    private static final class Block {
        final List<Box> in;
        final float left, top, w, h, gap;
        Block(List<Box> in, float gap) {
            this.in = in;
            this.gap = gap;
            float l = Float.MAX_VALUE, t = Float.MAX_VALUE, r = -Float.MAX_VALUE, b = -Float.MAX_VALUE;
            for (Box x : in) { l = Math.min(l, x.x); t = Math.min(t, x.y); r = Math.max(r, x.x + x.w); b = Math.max(b, x.y + x.h); }
            left = l; top = t; w = r - l; h = b - t;
        }
    }

    /** How far from the top the skins start, below the status bar. */
    static float top(float w, float h) { return Math.min(0.09f * h, 0.12f * w); }

    /** Moves the boxes from a screen of w0 x h0 to one of w1 x h1. Returns how much smaller they got, 1 for not at all. */
    static float to(List<Box> boxes, float w0, float h0, float w1, float h1, float gap) {
        if (boxes.isEmpty()) return 1;
        Block all = new Block(boxes, 0);
        float right0 = Math.max(0, w0 - all.left - all.w), left0 = Math.max(0, all.left), top0 = Math.max(0, all.top), bottom0 = Math.max(0, h0 - all.top - all.h);
        float side = Math.min(Math.min(left0, right0), 0.05f * Math.min(w1, h1)), top = Math.min(top0, top(w1, h1)), bottom = Math.min(bottom0, 0.03f * h1);
        float wide = w1 - 2 * side, high = h1 - top - bottom;
        // left, middle or right, and the top or lower down, as before
        float across = left0 + right0 < 1 ? 0.5f : left0 / (left0 + right0), down = top0 <= top(w0, h0) + 1 || top0 + bottom0 < 1 ? 0 : top0 / (top0 + bottom0);
        for (float s = 1; ; s *= 0.96f) {
            List<Block> blocks = new ArrayList<>();
            if (all.w * s <= wide && all.h * s <= high) blocks.add(all); else cut(boxes, wide / s, high / s, gap, blocks, true, 0);
            List<List<Block>> columns = new ArrayList<>();
            float y = 0, total = 0, most = 0, w = 0, between = Math.max(side, 2 * gap * s);
            boolean fits = true;
            for (Block b : blocks) {
                if (columns.isEmpty() || y + (b.gap + b.h) * s > high + 0.5f) { if (!columns.isEmpty()) total += w + between; columns.add(new ArrayList<>()); y = -b.gap * s; w = 0; }
                columns.get(columns.size() - 1).add(b);
                y += (b.gap + b.h) * s;
                w = Math.max(w, b.w * s);
                most = Math.max(most, y);
                fits &= b.h * s <= high + 0.5f;
            }
            total += w;
            if (!(fits && total <= wide + 0.5f) && s > 0.25f) continue;
            float x = side + across * Math.max(0, wide - total), y0 = top + down * Math.max(0, high - most);
            for (List<Block> c : columns) {
                float cw = 0;
                y = y0 - c.get(0).gap * s;
                for (Block b : c) {
                    y += b.gap * s;
                    for (Box o : b.in) { o.x = x + (o.x - b.left) * s; o.y = y + (o.y - b.top) * s; o.w *= s; o.h *= s; }
                    y += b.h * s;
                    cw = Math.max(cw, b.w * s);
                }
                x += cw + between;
            }
            return s;
        }
    }

    private static void cut(List<Box> g, float wide, float high, float gap, List<Block> out, boolean first, float above) {
        Block whole = new Block(g, above);
        if (!first && whole.w <= wide && whole.h <= high) { out.add(whole); return; }
        for (int way = 0; way < 2; way++) {
            boolean columns = way == 0;
            List<List<Box>> parts = split(g, columns);
            if (parts.size() < 2) continue;
            float end = 0;
            for (int i = 0; i < parts.size(); i++) {
                Block p = new Block(parts.get(i), 0);
                cut(parts.get(i), wide, high, gap, out, false, i == 0 ? above : columns ? gap : Math.min(p.top - end, 4 * gap));
                end = p.top + p.h;
            }
            return;
        }
        out.add(whole);
    }

    /** Parts with a gap between them from left to right, or from top to bottom. */
    private static List<List<Box>> split(List<Box> g, boolean columns) {
        List<Box> l = new ArrayList<>(g);
        l.sort((a, b) -> Float.compare(columns ? a.x : a.y, columns ? b.x : b.y));
        List<List<Box>> out = new ArrayList<>();
        float end = 0;
        for (Box b : l) {
            float from = columns ? b.x : b.y, to = from + (columns ? b.w : b.h);
            if (out.isEmpty() || from >= end - 2) { out.add(new ArrayList<>()); end = to; }
            out.get(out.size() - 1).add(b);
            end = Math.max(end, to);
        }
        return out;
    }
}
