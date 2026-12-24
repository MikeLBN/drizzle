// Drizzle, GPL v2.
package app.drizzle.ui;

import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Small pictures of pictures, and of folders with pictures in them. They come in as they are ready. */
final class Thumbs {
    private Thumbs() {}

    private static final ExecutorService WORK = Executors.newFixedThreadPool(2, r -> { Thread t = new Thread(r, "thumbs"); t.setDaemon(true); return t; });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> KEPT = new LruCache<>((int) Math.min(24_000_000, Runtime.getRuntime().maxMemory() / 8)) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    /** Shows a file, or the first picture in a folder, in a view that shows something else before and maybe after. */
    static void into(ImageView v, File f, int size) {
        String key = f + "/" + f.lastModified() + "/" + size;
        v.setTag(key);
        Bitmap b = KEPT.get(key);
        v.setImageBitmap(b);
        if (b != null) return;
        WORK.execute(() -> {
            if (!key.equals(v.getTag())) return;        // scrolled away
            File one = f.isDirectory() ? first(f, 0, new int[]{400}) : f;
            if (one == null) return;
            Bitmap made;
            try {
                made = ImageDecoder.decodeBitmap(ImageDecoder.createSource(one), (d, info, src) -> {
                    int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                    float s = Math.min(1, size / (float) Math.min(w, h));
                    // a very long one isn't needed in full
                    s = Math.min(s, 4f * size / Math.max(w, h));
                    d.setTargetSize(Math.max(1, Math.round(w * s)), Math.max(1, Math.round(h * s)));
                    d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
            } catch (IOException | RuntimeException | OutOfMemoryError e) { return; }
            KEPT.put(key, made);
            MAIN.post(() -> { if (key.equals(v.getTag())) v.setImageBitmap(made); });
        });
    }

    private static File first(File d, int deep, int[] left) {
        File[] in = d.listFiles();
        if (in == null) return null;
        Arrays.sort(in, (a, b) -> Slides.compare(b.getName(), a.getName()));      // cameras name by date, so this is a new one
        for (File f : in) if (left[0]-- > 0 && Slides.named(f) && f.isFile()) return f;
        if (deep < 3) for (File f : in) if (left[0] > 0 && !f.getName().startsWith(".") && f.isDirectory()) { File x = first(f, deep + 1, left); if (x != null) return x; }
        return null;
    }
}
