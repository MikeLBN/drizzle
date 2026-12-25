// Drizzle, GPL v2.
package app.drizzle.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

import java.io.File;

/** The landscapes that come with the app: a sky, a sun and three hills, drawn by formulas, so they are sharp on any screen and take no room. */
final class Landscape {
    private Landscape() {}

    /** The size they are drawn in. */
    static final int W = 1600, H = 1000;
    static final String[] NAMES = {"Dusk", "Day", "Evening", "Morning", "Night"};
    /** The sky at the top and at the horizon. The hills are darker shades of the second. */
    private static final int[][] SKIES = {{0xFF264678, 0xFFF4A06E}, {0xFF5AA0DC, 0xFFE1F0FA}, {0xFF1E1A42, 0xFFC85A82}, {0xFF3C786E, 0xFFF0E1AA}, {0xFF141E32, 0xFF5A82AA}};
    private static final int SUN = 0xFFFFECBE, RADIUS = 90;

    /** Stands for one where a file does for a picture. */
    static File file(int which) { return new File("landscape", Integer.toString(which)); }
    /** Which one a file stands for, or -1. */
    static int of(File f) { return "landscape".equals(f.getParent()) ? Integer.parseInt(f.getName()) : -1; }

    /** seen: the part of it that is on the screen. The sun comes in when it would be cut off at a side. */
    static void draw(Canvas c, int which, RectF seen) {
        int[] sky = SKIES[which];
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, H, sky[0], sky[1], Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);
        float left = Math.max(0, seen.left) + RADIUS * 1.3f, right = Math.min(W, seen.right) - RADIUS * 1.3f, x = 350 + 200 * which;
        if (left < right) x = Math.max(left, Math.min(right, x));
        p.setColor(SUN);
        c.drawCircle(x, 260 + 40 * (which % 3), RADIUS, p);
        for (int hill = 0; hill < 3; hill++) {
            Path l = new Path();
            l.moveTo(0, H);
            for (int i = 0; i <= W; i += 4) l.lineTo(i, (float) (H * (0.55 + 0.13 * hill) + 60 * Math.sin(i / (170.0 + 60 * hill) + which * 2 + hill) + 25 * Math.sin(i / 61.0 + which + 3 * hill)));
            l.lineTo(W, H);
            l.close();
            double dark = 0.55 - 0.16 * hill;
            p.setColor(0xFF000000 | (int) ((sky[1] >> 16 & 255) * dark) << 16 | (int) ((sky[1] >> 8 & 255) * dark) << 8 | (int) ((sky[1] & 255) * dark));
            c.drawPath(l, p);
        }
    }

    /** A small one, for choosing. */
    static Bitmap picture(int which, int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Matrix m = new Matrix();
        float s = Math.max(w / (float) W, h / (float) H);
        m.setScale(s, s);
        m.postTranslate((w - W * s) / 2, (h - H * s) / 2);
        c.concat(m);
        draw(c, which, seen(m, w, h));
        return b;
    }

    /** What of it shows on a screen of this size when it's drawn with this matrix. */
    static RectF seen(Matrix m, int w, int h) {
        RectF r = new RectF(0, 0, w, h);
        Matrix back = new Matrix();
        if (m.invert(back)) back.mapRect(r);
        return r;
    }
}
