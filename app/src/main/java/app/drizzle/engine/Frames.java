// Drizzle, GPL v2. Follows Rainmeter's Bitmap and Button meters (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import android.graphics.Canvas;
import android.graphics.RectF;

/** Meters that show one of several pictures side by side in a file. */
final class Frames {
    private Frames() {}

    static final class Bitmap extends Meter {
        private final Picture picture;
        private int frames = 1, gap, digits, between, align;
        private boolean zero, extend;
        private double value, before;
        /** When the change from one frame to the next began, or 0. */
        private long since;
        Bitmap(Skin s, String n) { super(s, n); picture = new Picture(s, n, "", false); }

        @Override void read(Reader r) {
            int oldW = w, oldH = h;
            super.read(r);
            frames = Math.max(1, r.whole("BitmapFrames", 1));
            zero = r.flag("BitmapZeroFrame", false);
            gap = r.whole("BitmapSeparation", 0);
            extend = r.flag("BitmapExtend", false);
            digits = r.whole("BitmapDigits", 0);
            between = Math.max(0, Math.min(frames - 1, r.whole("BitmapTransitionFrames", 0)));
            String a = Text.low(r.text("BitmapAlign", ""));
            align = a.equals("right") ? 2 : a.equals("center") ? 1 : 0;
            picture.read(r);
            if (!picture.load(r.text("BitmapImage", ""))) return;
            int more = extend ? Math.max(0, (digits - 1) * gap) : 0, times = extend ? Math.max(1, digits) : 1;
            boolean down = picture.height() > picture.width();
            w = down ? picture.width() : picture.width() / frames * times + more;
            h = down ? picture.height() / frames * times + more : picture.height();
            w += padding[0] + padding[2];
            h += padding[1] + padding[3];
            if (started && (w != oldW || h != oldH)) skin.resized = true;
        }

        private int real() { return Math.max(1, frames / (between + 1)); }

        @Override boolean update() {
            if (!super.update() || measures.isEmpty()) return false;
            Measure m = measures.get(0);
            double v = extend ? m.value() : m.relative();
            if (between > 0) {
                if ((int) (v * real()) != (int) (value * real())) { before = value; since = skin.host.millis(); } else since = 0;
            }
            value = v;
            return true;
        }

        @Override boolean moving() { return since > 0; }

        private void frame(Canvas c, float x, float y, float wide, float tall, int frame) {
            boolean down = picture.height() > picture.width();
            int sx = down ? 0 : (int) wide * frame, sy = down ? (int) tall * frame : 0;
            picture.draw(c, x, y, x + wide, y + tall, sx, sy, sx + (int) wide, sy + (int) tall);
        }

        @Override void draw(Canvas c) {
            if (picture.bitmap == null) return;
            RectF b = box();
            int real = real();
            long passed = since == 0 ? 0 : skin.host.millis() - since, all = (long) (between + 1) * skin.transitionEvery;
            if (!extend) {
                int frame = zero ? (value > 0 ? (int) (value * (real - 1)) * (between + 1) : 0) : Math.min((int) (value * real), real - 1) * (between + 1);
                if (since > 0) {
                    if (passed > all) since = 0;
                    else frame = Math.max(0, ((int) (before * real) * (between + 1) + (int) ((value - before) * passed / all * frames)) % frames);
                }
                frame(c, b.left, b.top, b.width(), b.height(), frame);
                return;
            }
            int n = Math.max(1, digits), more = Math.max(0, (digits - 1) * gap);
            boolean down = picture.height() > picture.width();
            float wide = down ? b.width() : (b.width() - more) / n, tall = down ? (b.height() - more) / n : b.height();
            long v = Math.max(0, (long) value), old = Math.max(0, (long) before);
            int base = frames == 1 ? 2 : real, count = digits;
            if (count <= 0) { count = 0; long t = v; do { count++; t /= frames == 1 ? 2 : frames; } while (t > 0 && count < 64); }
            int offset = align == 2 ? 0 : align == 1 ? count * ((int) wide + gap) / 2 : count * ((int) wide + gap);
            boolean over = passed > all;
            for (int i = 0; i < count; i++) {
                offset -= (int) wide + gap;
                int frame = (int) (v % real) * (between + 1);
                if (since > 0 && !over) {
                    int range = ((int) (v % real) - (int) (old % real)) * (between + 1);
                    if (range < 0) range += frames;
                    int by = (int) (range * passed / all);
                    if (by <= range) frame = ((int) (old % real) * (between + 1) + by) % frames;
                }
                frame(c, b.left + offset, b.top, wide, tall, frame);
                v /= Math.max(2, base);
                old /= Math.max(2, base);
            }
            if (over) since = 0;
        }
    }

    /** Three pictures: as it lies there, held down, and with the mouse over it. */
    static final class Button extends Meter {
        private final Picture picture;
        String command = "";
        private int state;
        Button(Skin s, String n) { super(s, n); picture = new Picture(s, n, "", false); }
        @Override void read(Reader r) {
            super.read(r);
            command = r.action("ButtonCommand");
            picture.read(r);
            if (!picture.load(r.text("ButtonImage", ""))) return;
            boolean down = picture.height() > picture.width();
            w = picture.width() / (down ? 1 : 3) + padding[0] + padding[2];
            h = picture.height() / (down ? 3 : 1) + padding[1] + padding[3];
        }
        private int[] part(int frame) {
            boolean down = picture.height() > picture.width();
            int pw = picture.width() / (down ? 1 : 3), ph = picture.height() / (down ? 3 : 1);
            return new int[]{down ? 0 : pw * frame, down ? ph * frame : 0, pw, ph};
        }
        @Override void draw(Canvas c) {
            if (picture.bitmap == null) return;
            RectF b = box();
            int[] p = part(state);
            picture.draw(c, b.left, b.top, b.left + p[2], b.top + p[3], p[0], p[1], p[0] + p[2], p[1] + p[3]);
        }
        /** Shows it held down for a moment, as a finger does. */
        void press() {
            state = 1;
            skin.host.redraw(skin);
            skin.host.later(() -> { state = 0; skin.host.redraw(skin); }, 150);
        }
        boolean on(int x, int y) {
            if (hidden || !touched(x, y)) return false;
            if (picture.bitmap == null || filled()) return true;
            // a finger is too wide for Rainmeter's rule that the pixel has to be solid, so what is close to one counts too
            RectF b = box();
            int[] p = part(0);
            int px = x - (int) b.left, py = y - (int) b.top, near = 6;
            for (int i = Math.max(0, px - near); i <= Math.min(p[2] - 1, px + near); i += 3) for (int k = Math.max(0, py - near); k <= Math.min(p[3] - 1, py + near); k += 3)
                if (picture.bitmap.getPixel(p[0] + i, p[1] + k) >>> 24 != 0) return true;
            return false;
        }
    }
}
