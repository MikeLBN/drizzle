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
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** What is behind the skins: a gradient, a color, pictures, or a folder of them, with the ways Windows can place them and some more. */
public final class Background {
    /** "gradient", "color", "landscape", "picture" or "folder". In a widget also "none". */
    public String kind = "gradient";
    public int color1 = 0xFF1B2735, color2 = 0xFF090A0F, color = 0xFF000000;
    /** Clockwise from "top to bottom", in degrees. */
    public int angle = 335;
    /** "fill", "fit", "stretch", "center" or "tile". */
    public String fit = "fill";
    /** Where the picture sits when it's bigger or smaller than the screen, 0 to 100. */
    public int x = 50, y = 50;
    /** How far a widget's corners are round, in pixels. */
    public int corners;
    /** How much of what is behind a widget shows through its background, in percent. The skins stay as they are. */
    public int clearness;
    public int zoom = 100, turn, blur, dim, saturation = 100;
    public boolean mirror;
    /** Seconds until the next picture; 0 for never. */
    public int every;
    /** The slideshow's folder, or "", and which of its pictures shows. */
    public String folder = "", slide = "";
    public boolean mixed;
    public final List<String> pictures = new ArrayList<>();
    public int at;
    /** Which of the app's landscapes. */
    public int scene;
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

    // the next picture is made ready behind what shows, and then fades in
    private static final int FADE = 700;
    private final Handler main = new Handler(Looper.getMainLooper());
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "pictures"); t.setDaemon(true); return t; });
    private Bitmap before;
    private long fadeFrom, looked, saved;
    private boolean busy;
    private int width, height;
    private Slides slides;
    /** What is wrong with the folder, or null. */
    private String problem;
    /** Something new is to be drawn. */
    Runnable changed = () -> { };
    /** The folder was looked at. */
    Runnable read = () -> { };
    Consumer<String> note = s -> { };
    /** Asks Android to look for new pictures in a folder, because apps see only those that it has listed. */
    Consumer<File> scan = f -> { };
    private long scanned;

    /** Whether there may be none, so that the wallpaper shows. */
    final boolean clear;

    public Background(SharedPreferences prefs, File files) { this(prefs, files, false); }

    Background(SharedPreferences prefs, File files, boolean clear) {
        this.prefs = prefs;
        this.clear = clear;
        dir = new File(files, "Pictures");
        dir.mkdirs();
        String now = prefs.getString("back", null);
        if (now != null) { read(now); return; }
        if (clear) { kind = "none"; return; }
        // how 1.0.6 kept it
        String old = prefs.getString("background", "gradient");
        if (old.startsWith("#")) { kind = "color"; color = (int) Long.parseLong(old.substring(1), 16) | 0xFF000000; }
        File one = new File(files, "background");
        if (one.isFile() && one.renameTo(new File(dir, "1"))) { pictures.add("1"); if (old.equals("picture")) kind = "picture"; }
        save();
    }

    boolean round() { return clear && corners > 0 && !kind.equals("none"); }

    /** Takes away what is outside of the round corners, with smooth edges. */
    void cut(Canvas c, int w, int h) {
        float r = Math.min(corners, Math.min(w, h) / 2f);
        android.graphics.Path p = new android.graphics.Path();
        p.setFillType(android.graphics.Path.FillType.EVEN_ODD);
        p.addRect(0, 0, w, h, android.graphics.Path.Direction.CW);
        p.addRoundRect(0, 0, w, h, r, r, android.graphics.Path.Direction.CW);
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
        c.drawPath(p, t);
    }

    public JSONObject json() {
        try {
            JSONObject o = new JSONObject();
            // only with some, so that what older versions saved doesn't look changed
            if (corners > 0) o.put("corners", corners);
            if (clearness > 0) o.put("transparency", clearness);
            return o.put("kind", kind).put("color1", color1).put("color2", color2).put("color", color).put("angle", angle).put("fit", fit).put("x", x).put("y", y).put("zoom", zoom)
                    .put("turn", turn).put("blur", blur).put("dim", dim).put("saturation", saturation).put("mirror", mirror).put("seconds", every).put("folder", folder).put("slide", slide).put("mixed", mixed).put("pictures", new JSONArray(pictures)).put("at", at).put("scene", scene);
        } catch (JSONException e) { return new JSONObject(); }
    }

    public void read(String s) {
        try {
            JSONObject o = new JSONObject(s);
            kind = o.optString("kind", "gradient");
            if (kind.equals("none") && !clear) kind = "gradient";
            color1 = o.optInt("color1", color1); color2 = o.optInt("color2", color2); color = o.optInt("color", color); angle = o.optInt("angle", angle);
            fit = o.optString("fit", "fill");
            x = o.optInt("x", 50); y = o.optInt("y", 50); zoom = Math.max(10, o.optInt("zoom", 100)); turn = o.optInt("turn", 0) / 90 * 90; blur = o.optInt("blur", 0); dim = o.optInt("dim", 0);
            saturation = o.optInt("saturation", 100); mirror = o.optBoolean("mirror"); every = Math.max(0, o.optInt("seconds", o.optInt("every", 0) * 60)); at = o.optInt("at", 0); scene = Math.max(0, Math.min(Landscape.NAMES.length - 1, o.optInt("scene", 0)));
            corners = Math.max(0, o.optInt("corners", 0));
            clearness = Math.max(0, Math.min(100, o.optInt("transparency", 0)));
            folder = o.optString("folder", ""); slide = o.optString("slide", ""); mixed = o.optBoolean("mixed");
            pictures.clear();
            JSONArray a = o.optJSONArray("pictures");
            // names only: a layout can't point anywhere else
            if (a != null) for (int i = 0; i < a.length(); i++) if (new File(dir, new File(a.getString(i)).getName()).isFile()) pictures.add(new File(a.getString(i)).getName());
        } catch (JSONException e) { kind = "gradient"; }
        since = System.currentTimeMillis();
    }

    public void save() { saved = SystemClock.elapsedRealtime(); prefs.edit().putString("back", json().toString()).apply(); }

    // ---- pictures

    /** A new file for a picture; keep it with add(). */
    public File fresh() { int n = 1; while (new File(dir, Integer.toString(n)).exists()) n++; return new File(dir, Integer.toString(n)); }

    public static boolean isPicture(File f) {
        int[] size = {0};
        try { decode(f, 16, 16, size); } catch (IOException | RuntimeException e) { return false; }
        return size[0] > 0;
    }

    public void add(File f) { pictures.add(f.getName()); at = pictures.size() - 1; kind = "picture"; since = System.currentTimeMillis(); save(); }

    public void show(int i) { if (kind.equals("landscape")) scene = i; else at = i; since = System.currentTimeMillis(); }

    /** Its file stays until tidy(). */
    public void remove(int i) {
        pictures.remove(i);
        if (at > i || at >= pictures.size()) at = Math.max(0, at - 1);
        save();
    }

    /** Deletes the copies nothing shows anymore. used: what layouts still need. */
    public void tidy(java.util.Set<String> used) {
        String[] all = dir.list();
        if (all != null) for (String n : all) if (!pictures.contains(n) && !used.contains(n)) new File(dir, n).delete();
    }

    // ---- one after the other

    /** A folder as the slideshow. */
    public void folder(File f) {
        folder = f.getPath();
        slide = "";
        kind = "folder";
        if (every == 0) every = 60;
        save();
        next();
    }

    int count() { return slides == null ? 0 : slides.count(); }
    String problem() { return problem; }
    boolean busy() { return busy; }
    boolean fading() { return before != null; }

    /** Milliseconds until there is something to do. */
    long due() {
        if (busy) return 60_000;
        if (kind.equals("folder") && !folder.isEmpty() && (slides == null || problem != null)) return Math.max(100, looked + (slides == null ? 0 : 10_000) - SystemClock.elapsedRealtime());
        if (every <= 0 || !(kind.equals("folder") && !folder.isEmpty() || kind.equals("picture") && pictures.size() > 1 || kind.equals("landscape"))) return 60_000;
        long now = System.currentTimeMillis();
        if (since == 0 || since > now) since = now;
        return Math.max(0, since + every * 1000L - now);
    }

    /** Goes on when it's time. */
    void tick() {
        if (busy || width == 0) return;
        // after a start the picture from last time stays, and the folder is only looked at
        boolean first = kind.equals("folder") && !folder.isEmpty() && (slides == null || !slides.dir.getPath().equals(folder));
        if (first) go(slide.isEmpty() || drawn == null); else if (due() <= 100) go(true);
    }

    public void next() { scanned = 0; if (width > 0 && !busy) go(true); }

    /** Makes the next picture ready. turn: false only looks at the folder. */
    private void go(boolean turn) {
        boolean fromFolder = kind.equals("folder"), own = kind.equals("landscape");
        if (fromFolder ? folder.isEmpty() : !own && (!kind.equals("picture") || pictures.size() < 2)) return;
        busy = true;
        looked = SystemClock.elapsedRealtime();
        if (fromFolder && (slides == null || !slides.dir.getPath().equals(folder))) { slides = new Slides(new File(folder)); problem = null; }
        if (fromFolder && (scanned == 0 || looked - scanned > 300_000)) { scanned = looked; scan.accept(slides.dir); }
        Slides s = slides;
        Look look = look();
        int w = width, h = height, to = own ? (scene + 1) % Landscape.NAMES.length : pictures.isEmpty() ? 0 : (at + 1) % pictures.size();
        String was = slide, name = own || pictures.isEmpty() ? "" : pictures.get(to);
        boolean any = mixed;
        WORK.execute(() -> {
            File f = null;
            Bitmap b = null;
            String wrong = null;
            try {
                if (fromFolder) {
                    s.read();
                    if (s.count() == 0) wrong = s.dir.isDirectory() ? "No pictures in this folder" : "This folder isn't there now";
                    f = was.isEmpty() ? null : new File(was);
                    for (int i = 0; turn && b == null && i < 50 && (f = s.next(f, any)) != null; i++) if ((b = look.picture(f, w, h)) == null) s.bad(f);
                } else b = look.picture(f = own ? Landscape.file(to) : new File(dir, name), w, h);
            } catch (RuntimeException e) { wrong = "This folder can't be read"; }
            File got = f;
            Bitmap ready = b;
            String is = wrong;
            main.post(() -> {
                busy = false;
                if (fromFolder && s == slides) {
                    if (is != null && !is.equals(problem)) note.accept(is + ": " + s.dir);
                    problem = is;
                    read.run();
                }
                since = System.currentTimeMillis();
                boolean still = fromFolder ? kind.equals("folder") && s == slides && folder.equals(s.dir.getPath()) : own ? kind.equals("landscape") : kind.equals("picture") && to < pictures.size() && pictures.get(to).equals(name);
                if (still && own) scene = to; else if (still && !fromFolder) at = to;
                if (still && ready != null) {
                    if (fromFolder) slide = got.getPath();
                    if (drawn != null && drawn != ready && android.animation.ValueAnimator.areAnimatorsEnabled()) { before = drawn; fadeFrom = SystemClock.uptimeMillis(); }
                    drawn = ready;
                    drawnFor = look.key(got, w, h);
                    if (SystemClock.elapsedRealtime() - saved > 60_000) save();
                }
                changed.run();
            });
        });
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

    /** The file that shows, or null. */
    private File file() {
        if (kind.equals("landscape")) return Landscape.file(scene);
        if (kind.equals("folder")) return slide.isEmpty() ? null : new File(slide);
        return kind.equals("picture") && !pictures.isEmpty() ? new File(dir, pictures.get(Math.min(at, pictures.size() - 1))) : null;
    }

    public void draw(Canvas c, int w, int h) {
        width = w;
        height = h;
        if (kind.equals("none")) return;
        if (!clear || clearness == 0) { paint(c, w, h); return; }
        int was = c.saveLayerAlpha(0, 0, w, h, Math.round(255 * (100 - clearness) / 100f));
        paint(c, w, h);
        c.restoreToCount(was);
    }

    private void paint(Canvas c, int w, int h) {
        if (kind.equals("color")) { c.drawColor(color | 0xFF000000); return; }
        File f = file();
        if (f != null) {
            Look look = look();
            String key = look.key(f, w, h);
            if (!key.equals(drawnFor)) { drawnFor = key; before = null; drawn = picture(look, f, w, h); }
            if (drawn != null) {
                float t = before == null ? 1 : (SystemClock.uptimeMillis() - fadeFrom) / (float) FADE;
                if (t >= 1 || t < 0 || before.getWidth() != w || before.getHeight() != h) before = null; else c.drawBitmap(before, 0, 0, null);
                Paint p = null;
                if (before != null) { p = new Paint(); p.setAlpha(Math.round(255 * t)); }
                c.drawBitmap(drawn, 0, 0, p);
                return;
            }
        }
        c.drawPaint(gradient(color1, color2, angle, w, h));
    }

    static Paint gradient(int a, int b, int angle, int w, int h) {
        double r = Math.toRadians(angle + 90), dx = Math.cos(r), dy = Math.sin(r), half = (Math.abs(w * dx) + Math.abs(h * dy)) / 2;
        Paint p = new Paint(Paint.DITHER_FLAG);
        p.setShader(new LinearGradient((float) (w / 2.0 - dx * half), (float) (h / 2.0 - dy * half), (float) (w / 2.0 + dx * half), (float) (h / 2.0 + dy * half), a | 0xFF000000, b | 0xFF000000, Shader.TileMode.CLAMP));
        return p;
    }

    /** While it's being adjusted, the file is read only once. */
    private Bitmap picture(Look look, File f, int w, int h) {
        if (!adjusting || Landscape.of(f) >= 0) { source = null; return look.picture(f, w, h); }
        String key = f + "/" + w + "x" + h + "/" + look.side;
        try {
            if (source == null || !sourceFor.equals(key)) source = decode(f, look.side ? h : w, look.side ? w : h, real);
            sourceFor = key;
            return look.place(source, real, w, h);
        } catch (IOException | RuntimeException | OutOfMemoryError e) { source = null; return null; }
    }

    private Look look() { return new Look(this); }

    /** How a picture is shown. It doesn't change, so that another thread can work with it. */
    private static final class Look {
        final String fit;
        final int x, y, zoom, turn, blur, dim, saturation, color;
        final boolean mirror, side;

        Look(Background b) {
            fit = b.fit; x = b.x; y = b.y; zoom = b.zoom; turn = b.turn; blur = b.blur; dim = b.dim; saturation = b.saturation; color = b.color; mirror = b.mirror;
            side = turn % 180 != 0;
        }

        String key(File f, int w, int h) { return f + "/" + w + "x" + h + "/" + fit + "/" + x + "/" + y + "/" + zoom + "/" + turn + "/" + blur + "/" + dim + "/" + saturation + "/" + color + "/" + mirror; }

        /** Null when it isn't a picture Android can open. */
        Bitmap picture(File f, int w, int h) {
            int[] real = {0, 0};
            int scene = Landscape.of(f);
            if (scene >= 0) try { return place(null, scene, new int[]{Landscape.W, Landscape.H}, w, h); } catch (OutOfMemoryError e) { return null; }
            try { return place(decode(f, side ? h : w, side ? w : h, real), real, w, h); } catch (IOException | RuntimeException | OutOfMemoryError e) { return null; }
        }

        Bitmap place(Bitmap src, int[] real, int w, int h) { return place(src, -1, real, w, h); }

        /** src: the picture, or null for one of the landscapes. */
        private Bitmap place(Bitmap src, int scene, int[] real, int w, int h) {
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
                if (dw >= 4 && dh >= 4) for (float ty = fromY; ty < h; ty += dh) for (float tx = fromX; tx < w; tx += dw) draw(c, src, scene, tx, ty, dw, dh, p);
            } else draw(c, src, scene, left, top, dw, dh, p);
            if (blur > 0) out = blur(out, blur);
            if (dim > 0) new Canvas(out).drawColor(Math.round(dim * 2.55f) << 24);
            return out;
        }

        private void draw(Canvas c, Bitmap src, int scene, float left, float top, float w, float h, Paint p) {
            if (src != null) { c.drawBitmap(src, place(src.getWidth(), src.getHeight(), left, top, w, h), p); return; }
            Matrix m = place(Landscape.W, Landscape.H, left, top, w, h);
            int was = p.getColorFilter() == null ? c.save() : c.saveLayer(null, p);
            c.concat(m);
            Landscape.draw(c, scene, Landscape.seen(m, c.getWidth(), c.getHeight()));
            c.restoreToCount(was);
        }

        private Matrix place(int bw, int bh, float left, float top, float w, float h) {
            Matrix m = new Matrix();
            m.postTranslate(-bw / 2f, -bh / 2f);
            if (mirror) m.postScale(-1, 1);
            m.postRotate(turn);
            m.postScale(w / (side ? bh : bw), h / (side ? bw : bh));
            m.postTranslate(left + w / 2, top + h / 2);
            return m;
        }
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
