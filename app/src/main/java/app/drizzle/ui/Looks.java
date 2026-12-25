// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

import app.drizzle.engine.Files;
import app.drizzle.engine.Skin;

/** What skins look like now, small, one after the other so that scrolling goes on. */
final class Looks {
    private final Activity a;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, Bitmap> pictures = new HashMap<>();
    private final Deque<Object[]> todo = new ArrayDeque<>();
    private boolean drawing;

    Looks(Activity a) { this.a = a; }

    void clear() { pictures.clear(); }
    void stop() { main.removeCallbacksAndMessages(null); todo.clear(); }

    void into(ImageView v, String id, String file) {
        String key = id + "\\" + file;
        v.setTag(key);
        v.setImageBitmap(pictures.get(key));
        if (pictures.containsKey(key)) return;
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
            if (!pictures.containsKey(key)) pictures.put(key, picture((String) o[1], (String) o[2]));
            v.setImageBitmap(pictures.get(key));
        }
        main.postDelayed(this::draw, 8);
    }

    /** The one that runs, or one only loaded for this. Null when it can't be drawn. */
    private Bitmap picture(String id, String file) {
        Desktop desk = Desktop.of(a);
        Skin k = null, own = null;
        for (Desktop d : new Desktop[]{desk, desk.root}) { Desktop.Placed p = d.find(id); if (k == null && p != null && p.file.equalsIgnoreCase(file)) k = p.skin; }
        try {
            Files in = desk.files(Desktop.folder(id));
            if (k == null) { if (in == null) return null; desk.phone.sample(); k = own = Skin.still(new Still(desk), in, Desktop.config(id), file); }
            if (k.width <= 0 || k.height <= 0) return null;
            float scale = Math.min(Ui.dp(a, 1), Math.min(Ui.dp(a, 76) / (float) k.width, Ui.dp(a, 48) / (float) k.height));
            Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(k.width * scale)), Math.max(1, Math.round(k.height * scale)), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.scale(scale, scale);
            k.draw(c);
            return b;
        } catch (IOException | RuntimeException e) { return null; }
        finally { if (own != null) own.close(); }
    }
}
