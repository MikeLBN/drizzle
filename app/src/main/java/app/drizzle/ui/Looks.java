// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

import app.drizzle.engine.Files;
import app.drizzle.engine.Skin;

/** What skins look like now, small, one after the other so that scrolling goes on. */
final class Looks {
    private final Activity a;
    private final Handler main = new Handler(Looper.getMainLooper());
    /** As much as a part of the memory holds. */
    private final LruCache<String, Bitmap> pictures = new LruCache<>((int) Math.min(48_000_000, Runtime.getRuntime().maxMemory() / 6)) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    /** Those that can't be drawn. */
    private final Set<String> none = new HashSet<>();
    /** The room for one. */
    private final int wide, high;
    private final Deque<Object[]> todo = new ArrayDeque<>();
    private boolean drawing;

    Looks(Activity a) { this(a, 76, 48); }
    Looks(Activity a, int wide, int high) { this.a = a; this.wide = wide; this.high = high; }

    void clear() { pictures.evictAll(); none.clear(); }
    void stop() { main.removeCallbacksAndMessages(null); todo.clear(); }

    void into(ImageView v, String id, String file) {
        String key = id + "\\" + file;
        v.setTag(key);
        Bitmap b = pictures.get(key);
        v.setImageBitmap(b);
        if (b != null || none.contains(key)) return;
        todo.add(new Object[]{v, id, file});
        if (!drawing) { drawing = true; main.post(this::draw); }
    }

    private void draw() {
        Object[] o = todo.poll();
        drawing = o != null;
        if (o == null) return;
        ImageView v = (ImageView) o[0];
        String key = o[1] + "\\" + o[2];
        // the list may have been made anew meanwhile
        if (key.equals(v.getTag()) && v.isAttachedToWindow()) {
            Bitmap b = pictures.get(key);
            if (b == null && !none.contains(key)) { b = picture((String) o[1], (String) o[2]); if (b == null) none.add(key); else pictures.put(key, b); }
            v.setImageBitmap(b);
        }
        main.postDelayed(this::draw, 8);
    }

    /** The one that runs, or one only loaded for this. Null when it can't be drawn. */
    Bitmap picture(String id, String file) {
        Desktop desk = Desktop.of(a);
        Skin k = null, own = null;
        for (Desktop d : new Desktop[]{desk, desk.root}) { Desktop.Placed p = d.find(id); if (k == null && p != null && p.file.equalsIgnoreCase(file)) k = p.skin; }
        try {
            Files in = desk.files(Desktop.folder(id));
            if (k == null) { if (in == null) return null; desk.phone.sample(); k = own = Skin.still(new Still(desk), in, Desktop.config(id), file); }
            if (k.width <= 0 || k.height <= 0) return null;
            float scale = Math.min(Ui.dp(a, 1), Math.min(Ui.dp(a, wide) / (float) k.width, Ui.dp(a, high) / (float) k.height));
            Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(k.width * scale)), Math.max(1, Math.round(k.height * scale)), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.scale(scale, scale);
            k.draw(c);
            return b;
        } catch (IOException | RuntimeException e) { return null; }
        finally { if (own != null) own.close(); }
    }
}
