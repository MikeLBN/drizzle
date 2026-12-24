// Drizzle, GPL v2.
package app.drizzle.ui;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ImageDecoder;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** What is behind the skins: a gradient, a color, or pictures with the ways Windows can place them and some more. */
public final class Background {
    /** "gradient", "color" or "picture". */
    public String kind = "gradient";
    public int color1 = 0xFF1B2735, color2 = 0xFF090A0F, color = 0xFF000000;
    /** Clockwise from "top to bottom", in degrees. */
    public int angle = 335;
    /** "fill", "fit", "stretch", "center" or "tile". */
    public String fit = "fill";
    /** Where the picture sits when it's bigger or smaller than the screen, 0 to 100. */
    public int x = 50, y = 50;
    public int zoom = 100, turn, blur, dim, saturation = 100;
    public boolean mirror;
    /** Minutes until the next picture; 0 for never. */
    public int every;
    public final List<String> pictures = new ArrayList<>();
    public int at;
    private long since;

    private final SharedPreferences prefs;
    public final File dir;
    private Bitmap drawn;
    private String drawnFor = "";
    /** Kept while the picture is being adjusted, so that a slider doesn't read the file each time. */
    private Bitmap source;
    private String sourceFor = "";
    private final int[] real = {0, 0};
    boolean adjusting;

    public Background(SharedPreferences prefs, File files) {
        this.prefs = prefs;
        dir = new File(files, "Pictures");
        dir.mkdirs();
        String now = prefs.getString("back", null);
        if (now != null) { read(now); return; }
        // how 1.0.6 kept it
        String old = prefs.getString("background", "gradient");
        if (old.startsWith("#")) { kind = "color"; color = (int) Long.parseLong(old.substring(1), 16) | 0xFF000000; }
        File one = new File(files, "background");
        if (one.isFile() && one.renameTo(new File(dir, "1"))) { pictures.add("1"); if (old.equals("picture")) kind = "picture"; }
        save();
    }

    public JSONObject json() {
        try {
            return new JSONObject().put("kind", kind).put("color1", color1).put("color2", color2).put("color", color).put("angle", angle).put("fit", fit).put("x", x).put("y", y).put("zoom", zoom)
                    .put("turn", turn).put("blur", blur).put("dim", dim).put("saturation", saturation).put("mirror", mirror).put("every", every).put("pictures", new JSONArray(pictures)).put("at", at);
        } catch (JSONException e) { return new JSONObject(); }
    }

    public void read(String s) {
        try {
            JSONObject o = new JSONObject(s);
            kind = o.optString("kind", "gradient");
            color1 = o.optInt("color1", color1); color2 = o.optInt("color2", color2); color = o.optInt("color", color); angle = o.optInt("angle", angle);
            fit = o.optString("fit", "fill");
            x = o.optInt("x", 50); y = o.optInt("y", 50); zoom = Math.max(10, o.optInt("zoom", 100)); turn = o.optInt("turn", 0) / 90 * 90; blur = o.optInt("blur", 0); dim = o.optInt("dim", 0);
            saturation = o.optInt("saturation", 100); mirror = o.optBoolean("mirror"); every = Math.max(0, o.optInt("every", 0)); at = o.optInt("at", 0);
            pictures.clear();
            JSONArray a = o.optJSONArray("pictures");
            // names only: a layout can't point anywhere else
            if (a != null) for (int i = 0; i < a.length(); i++) if (new File(dir, new File(a.getString(i)).getName()).isFile()) pictures.add(new File(a.getString(i)).getName());
        } catch (JSONException e) { kind = "gradient"; }
        since = System.currentTimeMillis();
    }

    public void save() { prefs.edit().putString("back", json().toString()).apply(); }

    // ---- pictures

    /** A new file for a picture; keep it with add(). */
    public File fresh() { int n = 1; while (new File(dir, Integer.toString(n)).exists()) n++; return new File(dir, Integer.toString(n)); }

    public static boolean isPicture(File f) {
        int[] size = {0};
        try { decode(f, 16, 16, size); } catch (IOException | RuntimeException e) { return false; }
        return size[0] > 0;
    }

    public void add(File f) { pictures.add(f.getName()); at = pictures.size() - 1; kind = "picture"; since = System.currentTimeMillis(); save(); }

    public void remove(int i, java.util.Set<String> used) {
        String n = pictures.remove(i);
        if (at >= pictures.size()) at = 0;
        if (!used.contains(n)) new File(dir, n).delete();
        save();
    }

    public void next() { if (pictures.size() > 1) { at = (at + 1) % pictures.size(); since = System.currentTimeMillis(); save(); } }

    /** Moves on to the next picture when it's time. */
    boolean turnPage() {
        if (every <= 0 || pictures.size() < 2 || !kind.equals("picture")) return false;
        long now = System.currentTimeMillis();
        if (since == 0 || since > now) since = now;
        if (now - since < every * 60_000L) return false;
        next();
        return true;
    }

    /** Turned the right way up and not much bigger than needed. */
    private static Bitmap decode(File f, int w, int h, int[] size) throws IOException {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(f), (d, info, src) -> {
            int iw = info.getSize().getWidth(), ih = info.getSize().getHeight(), n = 1;
            size[0] = iw;
            size[1 % size.length] = size.length > 1 ? ih : iw;
            while (iw / (n * 2) >= w && ih / (n * 2) >= h) n *= 2;
            while ((long) (iw / n) * (ih / n) > 40_000_000L) n *= 2;
            d.setTargetSampleSize(n);
            d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
    }

    void adjusting(boolean on) { adjusting = on; if (!on) source = null; }

    // ---- drawing

    public void draw(Canvas c, int w, int h) {
        if (kind.equals("color")) { c.drawColor(color | 0xFF000000); return; }
        if (kind.equals("picture") && !pictures.isEmpty()) {
            String key = json() + "/" + w + "x" + h;
            if (!key.equals(drawnFor)) { drawnFor = key; drawn = picture(new File(dir, pictures.get(Math.min(at, pictures.size() - 1))), w, h); }
            if (drawn != null) { c.drawBitmap(drawn, 0, 0, null); return; }
        }
        c.drawPaint(gradient(color1, color2, angle, w, h));
    }

    static Paint gradient(int a, int b, int angle, int w, int h) {
        double r = Math.toRadians(angle + 90), dx = Math.cos(r), dy = Math.sin(r), half = (Math.abs(w * dx) + Math.abs(h * dy)) / 2;
        Paint p = new Paint(Paint.DITHER_FLAG);
        p.setShader(new LinearGradient((float) (w / 2.0 - dx * half), (float) (h / 2.0 - dy * half), (float) (w / 2.0 + dx * half), (float) (h / 2.0 + dy * half), a | 0xFF000000, b | 0xFF000000, Shader.TileMode.CLAMP));
        return p;
    }

    private Bitmap picture(File f, int w, int h) {
        Bitmap src;
        boolean side = turn % 180 != 0;
        String key = f + "/" + w + "x" + h + "/" + side;
        try { src = source != null && sourceFor.equals(key) ? source : decode(f, side ? h : w, side ? w : h, real); } catch (IOException | RuntimeException | OutOfMemoryError e) { return null; }
        source = adjusting ? src : null;
        sourceFor = key;
        // sizes as the picture has them, however small it was read
        float iw = side ? real[1] : real[0], ih = side ? real[0] : real[1], sx = 1, sy = 1;
        switch (fit) {
            case "fill": sx = sy = Math.max(w / iw, h / ih); break;
            case "fit": sx = sy = Math.min(w / iw, h / ih); break;
            case "stretch": sx = w / iw; sy = h / ih; break;
        }
        sx *= zoom / 100f;
        sy *= zoom / 100f;
        float dw = iw * sx, dh = ih * sy, left = (w - dw) * x / 100f, top = (h - dh) * y / 100f;

        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(color | 0xFF000000);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        if (saturation != 100) { ColorMatrix m = new ColorMatrix(); m.setSaturation(saturation / 100f); p.setColorFilter(new ColorMatrixColorFilter(m)); }
        if (fit.equals("tile")) {
            float fromX = left % dw, fromY = top % dh;
            if (fromX > 0) fromX -= dw;
            if (fromY > 0) fromY -= dh;
            if (dw >= 4 && dh >= 4) for (float ty = fromY; ty < h; ty += dh) for (float tx = fromX; tx < w; tx += dw) c.drawBitmap(src, place(src, tx, ty, dw, dh), p);
        } else c.drawBitmap(src, place(src, left, top, dw, dh), p);
        if (blur > 0) out = blur(out, blur);
        if (dim > 0) new Canvas(out).drawColor(Math.round(dim * 2.55f) << 24);
        return out;
    }

    private Matrix place(Bitmap b, float left, float top, float w, float h) {
        Matrix m = new Matrix();
        m.postTranslate(-b.getWidth() / 2f, -b.getHeight() / 2f);
        if (mirror) m.postScale(-1, 1);
        m.postRotate(turn);
        boolean side = turn % 180 != 0;
        m.postScale(w / (side ? b.getHeight() : b.getWidth()), h / (side ? b.getWidth() : b.getHeight()));
        m.postTranslate(left + w / 2, top + h / 2);
        return m;
    }

    /** Three box blurs on a smaller copy look like a smooth one. strength: 1 to 100. */
    static Bitmap blur(Bitmap b, int strength) {
        float radius = strength * Math.min(b.getWidth(), b.getHeight()) / 1500f;
        int shrink = Math.max(1, (int) (radius / 4));
        int w = Math.max(1, b.getWidth() / shrink), h = Math.max(1, b.getHeight() / shrink), r = Math.max(1, Math.round(radius / shrink));
        Bitmap small = Bitmap.createScaledBitmap(b, w, h, true);
        int[] a = new int[w * h], t = new int[w * h];
        small.getPixels(a, 0, w, 0, 0, w, h);
        for (int i = 0; i < 3; i++) { box(a, t, w, h, r); box(t, a, h, w, r); }
        small = Bitmap.createBitmap(a, w, h, Bitmap.Config.ARGB_8888);
        Bitmap out = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
        new Canvas(out).drawBitmap(small, null, new RectF(0, 0, b.getWidth(), b.getHeight()), new Paint(Paint.FILTER_BITMAP_FLAG));
        return out;
    }

    /** Blurs the rows of an opaque picture and turns it on its side. */
    private static void box(int[] in, int[] out, int w, int h, int r) {
        int n = 2 * r + 1;
        for (int y = 0; y < h; y++) {
            int row = y * w, red = 0, green = 0, blue = 0;
            for (int i = -r; i <= r; i++) { int p = in[row + Math.max(0, Math.min(w - 1, i))]; red += p >> 16 & 255; green += p >> 8 & 255; blue += p & 255; }
            for (int x = 0; x < w; x++) {
                out[x * h + y] = 0xFF000000 | red / n << 16 | green / n << 8 | blue / n;
                int p = in[row + Math.max(0, x - r)], q = in[row + Math.min(w - 1, x + r + 1)];
                red += (q >> 16 & 255) - (p >> 16 & 255);
                green += (q >> 8 & 255) - (p >> 8 & 255);
                blue += (q & 255) - (p & 255);
            }
        }
    }
}
