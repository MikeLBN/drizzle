// Drizzle, GPL v2. Follows Rainmeter's GeneralImage (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.media.ExifInterface;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** A picture file with the image options of its section: crop, colors, flip and turn, in that order. */
final class Picture {
    private final Skin skin;
    private final String section, prefix;
    private final boolean whole;
    private String path = "", loaded, options = "";
    private int[] crop;
    private boolean gray, exif;
    private int flip;
    private float turn;
    private float[] colors;
    /** The finished picture, or null. */
    Bitmap bitmap;

    /** The prefix is "Primary" and so on for a histogram's pictures. whole: Bar and Histogram pictures can't be cropped or turned. */
    Picture(Skin skin, String section, String prefix, boolean whole) { this.skin = skin; this.section = section; this.prefix = prefix; this.whole = whole; }

    int width() { return bitmap == null ? 0 : bitmap.getWidth(); }
    int height() { return bitmap == null ? 0 : bitmap.getHeight(); }

    void read(Reader r) {
        path = r.text(prefix + "ImagePath", "");
        if (!path.isEmpty() && !path.endsWith("\\") && !path.endsWith("/")) path += "\\";
        crop = null;
        turn = 0;
        if (!whole) {
            String s = r.text(prefix + "ImageCrop", "");
            if (!s.isEmpty()) {
                List<String> p = Parser.split(s, ',');
                if (p.size() < 4) skin.error(section, prefix + "ImageCrop=" + s + " is not valid");
                else {
                    crop = new int[5];
                    for (int i = 0; i < 4; i++) crop[i] = r.p.toInt(p.get(i), 0);
                    crop[4] = p.size() > 4 && !p.get(4).isEmpty() ? r.p.toInt(p.get(4), 1) : 1;
                    if (crop[2] < 0 || crop[3] < 0) crop = null;
                }
            }
            turn = (float) r.number(prefix + "ImageRotate", 0);
        }
        gray = r.flag(prefix + "Greyscale", false);
        exif = r.flag(prefix + "UseExifOrientation", false);
        String f = Text.low(r.text(prefix + "ImageFlip", "none")).trim();
        flip = f.equals("horizontal") ? 1 : f.equals("vertical") ? 2 : f.equals("both") ? 3 : 0;

        int tint = r.color(prefix + "ImageTint", 0xFFFFFFFF), alpha = Math.max(0, Math.min(255, r.whole(prefix + "ImageAlpha", tint >>> 24)));
        float[] own = {(tint >> 16 & 255) / 255f, (tint >> 8 & 255) / 255f, (tint & 255) / 255f, alpha / 255f};
        colors = new float[20];
        boolean plain = true;
        for (int in = 0; in < 5; in++) {
            // Rainmeter's rows are what goes in, Android's what comes out
            List<String> p = Parser.split(r.text(prefix + "ColorMatrix" + (in + 1), ""), ';');
            boolean given = p.size() == 5;
            for (int out = 0; out < 4; out++) {
                float v = given ? (float) r.p.toDouble(p.get(out), 0) : in < 4 && in == out ? own[in] : 0;
                if (v != (in == out ? 1 : 0)) plain = false;
                colors[out * 5 + in] = in == 4 ? v * 255 : v;
            }
        }
        if (plain) colors = null;
        options = java.util.Arrays.toString(crop) + gray + exif + flip + " " + turn + java.util.Arrays.toString(colors);
    }

    /** Loads the file, unless it's the same as before. */
    boolean load(String name) {
        if (name.isEmpty() || name.equals(Measure.NO_DATA)) { loaded = null; bitmap = null; return false; }
        String p = skin.absolute(path + name);
        if (p.indexOf('.', Math.max(p.lastIndexOf('\\'), p.lastIndexOf('/')) + 1) < 0) p += ".png";
        File f = skin.find(p);
        String key = p + "|" + (f == null ? 0 : f.lastModified() + "|" + f.length()) + "|" + options;
        if (key.equals(loaded)) return bitmap != null;
        loaded = key;
        try { bitmap = f != null && f.isFile() ? finish(BitmapFactory.decodeFile(f.getPath()), f) : null; }
        catch (OutOfMemoryError e) { bitmap = null; skin.error(section, "The picture is too big: " + p); return false; }
        if (bitmap == null) skin.error(section, "Unable to open: " + p + (f == null && !p.startsWith("S:") ? ". It is outside the skins folder: Android has to allow it in Settings, Files" : ""));
        return bitmap != null;
    }

    private Bitmap finish(Bitmap b, File f) {
        if (b == null) return null;
        if (exif) {
            int how = 1;
            try { how = new ExifInterface(f.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1); } catch (IOException e) { /* it has none */ }
            int[] degrees = {0, 0, 0, 180, 180, 90, 90, 270, 270};
            if (how > 1 && how < 9) b = change(b, degrees[how], how == 2 || how == 4 || how == 5 || how == 7 ? 1 : 0);
        }
        if (crop != null) {
            int w = b.getWidth(), h = b.getHeight(), x = crop[0], y = crop[1], from = crop[4];
            if (from == 2 || from == 3) x += w;
            if (from == 3 || from == 4) y += h;
            if (from == 5) { x += w / 2; y += h / 2; }
            if (crop[2] == 0 || crop[3] == 0) return null;
            Bitmap n = Bitmap.createBitmap(crop[2], crop[3], Bitmap.Config.ARGB_8888);
            new Canvas(n).drawBitmap(b, -x, -y, null);
            b = n;
        }
        if (gray || colors != null) {
            ColorMatrix m = new ColorMatrix();
            if (gray) m.set(new float[]{0.299f, 0.587f, 0.114f, 0, 0, 0.299f, 0.587f, 0.114f, 0, 0, 0.299f, 0.587f, 0.114f, 0, 0, 0, 0, 0, 1, 0});
            if (colors != null) m.postConcat(new ColorMatrix(colors));
            Paint p = new Paint();
            p.setColorFilter(new ColorMatrixColorFilter(m));
            Bitmap n = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
            new Canvas(n).drawBitmap(b, 0, 0, p);
            b = n;
        }
        if (flip != 0) b = change(b, 0, flip);
        return turn == 0 ? b : change(b, turn, 0);
    }

    private static Bitmap change(Bitmap b, float degrees, int flip) {
        Matrix m = new Matrix();
        if (flip != 0) m.postScale((flip & 1) != 0 ? -1 : 1, (flip & 2) != 0 ? -1 : 1);
        m.postRotate(degrees);
        return Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
    }

    // ---- drawing

    private static final Paint SMOOTH = new Paint(Paint.FILTER_BITMAP_FLAG);

    void draw(Canvas c, float left, float top, float right, float bottom, int x0, int y0, int x1, int y1) {
        if (bitmap != null && right > left && bottom > top && x1 > x0 && y1 > y0) c.drawBitmap(bitmap, new Rect(x0, y0, x1, y1), new RectF(left, top, right, bottom), SMOOTH);
    }

    /** The edges keep their size, the rest is stretched. m: left, top, right, bottom. */
    void stretch(Canvas c, RectF b, int[] m) {
        int w = width(), h = height();
        float[] dx = {b.left, b.left + m[0], b.right - m[2], b.right}, dy = {b.top, b.top + m[1], b.bottom - m[3], b.bottom};
        int[] sx = {0, m[0], w - m[2], w}, sy = {0, m[1], h - m[3], h};
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) draw(c, dx[i], dy[j], dx[i + 1], dy[j + 1], sx[i], sy[j], sx[i + 1], sy[j + 1]);
    }

    void tile(Canvas c, RectF b) {
        if (bitmap == null) return;
        int across = (int) Math.ceil(b.width() / width()), down = (int) Math.ceil(b.height() / height());
        if (across * down <= 400) {     // one by one, because a shader blends the edges of neighbors when the skin is zoomed
            c.save();
            c.clipRect(b);
            Paint one = new Paint(Paint.FILTER_BITMAP_FLAG);
            for (int y = 0; y < down; y++) for (int x = 0; x < across; x++) c.drawBitmap(bitmap, b.left + x * width(), b.top + y * height(), one);
            c.restore();
            return;
        }
        BitmapShader s = new BitmapShader(bitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        Matrix m = new Matrix();
        m.setTranslate(b.left, b.top);
        s.setLocalMatrix(m);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        p.setShader(s);
        c.drawRect(b, p);
    }
}
