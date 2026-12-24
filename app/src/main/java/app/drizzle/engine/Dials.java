// Drizzle, GPL v2. Follows Rainmeter's Roundline and Rotator meters (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Hands, rings and needles. */
final class Dials {
    private Dials() {}

    private static final double FULL = 2 * Math.PI;

    static final class RoundLine extends Meter {
        private double width, length, start, from, turn, startShift, lengthShift, value = 1;
        private boolean solid, angles, starts, lengths;
        private int remainder, color;
        RoundLine(Skin s, String n) { super(s, n); }
        @Override void read(Reader r) {
            super.read(r);
            width = r.number("LineWidth", 1);
            length = r.number("LineLength", 20);
            start = r.number("LineStart", -1);
            from = r.number("StartAngle", 0);
            turn = r.number("RotationAngle", 6.2832);
            remainder = r.whole("ValueRemainder", r.whole("ValueReminder", 0));       // the second is an old misspelling
            color = r.color("LineColor", Meters.BLACK);
            solid = r.flag("Solid", false);
            angles = r.flag("ControlAngle", true);
            starts = r.flag("ControlStart", false);
            lengths = r.flag("ControlLength", false);
            startShift = r.number("StartShift", 0);
            lengthShift = r.number("LengthShift", 0);
        }
        @Override boolean update() {
            if (!super.update()) return false;
            double v = around(remainder);
            value = Double.isNaN(v) ? 1 : v;
            return true;
        }
        private static double limit(double a) { return Math.max(-FULL, Math.min(FULL, a)); }
        @Override void draw(Canvas c) {
            float cx = x(false) + w / 2f, cy = y(false) + h / 2f;
            double inner = start + (starts ? startShift * value : 0), outer = length + (lengths ? lengthShift * value : 0);
            if (!solid) {
                double a = (angles ? turn * value : turn) + from;
                Paint p = fill(color, smooth);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth((float) width);
                if (width > 0) c.drawLine((float) (cx + Math.cos(a) * inner), (float) (cy + Math.sin(a) * inner), (float) (cx + Math.cos(a) * outer), (float) (cy + Math.sin(a) * outer), p);
                return;
            }
            float sweep = (float) Math.toDegrees(limit(turn * value)), at = (float) Math.toDegrees(from);
            if (sweep == 0) return;
            Path path = new Path();
            path.setFillType(Path.FillType.EVEN_ODD);
            // a negative length is on the other side of the middle
            float o = (float) Math.abs(outer), i = (float) Math.abs(inner);
            if (Math.abs(sweep) >= 359.9f) { path.addCircle(cx, cy, o, Path.Direction.CW); if (i > 0) path.addCircle(cx, cy, i, Path.Direction.CW); }
            else {
                float oa = at + (outer < 0 ? 180 : 0), ia = at + (inner < 0 ? 180 : 0);
                path.arcTo(new RectF(cx - o, cy - o, cx + o, cy + o), oa, sweep, true);
                if (i > 0) path.arcTo(new RectF(cx - i, cy - i, cx + i, cy + i), ia + sweep, -sweep, false); else path.lineTo(cx, cy);
                path.close();
            }
            c.drawPath(path, fill(color, smooth));
        }
    }

    static final class Rotator extends Meter {
        private final Picture picture;
        private double offsetX, offsetY, from, turn, value;
        private int remainder;
        Rotator(Skin s, String n) { super(s, n); picture = new Picture(s, n, "", false); }
        @Override void read(Reader r) {
            super.read(r);
            offsetX = r.number("OffsetX", 0);
            offsetY = r.number("OffsetY", 0);
            from = r.number("StartAngle", 0);
            turn = r.number("RotationAngle", FULL);
            remainder = r.whole("ValueRemainder", r.whole("ValueReminder", 0));
            picture.read(r);
            picture.load(r.text("ImageName", ""));
        }
        @Override boolean update() {
            if (!super.update() || measures.isEmpty()) return false;
            value = around(remainder);
            return true;
        }
        @Override void draw(Canvas c) {
            if (picture.bitmap == null) return;
            RectF b = box();
            c.translate(b.left + w / 2f, b.top + h / 2f);
            c.rotate((float) Math.toDegrees(turn * value + from));
            c.translate((float) -offsetX, (float) -offsetY);
            picture.draw(c, 0, 0, picture.width(), picture.height(), 0, 0, picture.width(), picture.height());
        }
    }
}
