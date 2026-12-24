// Drizzle, GPL v2.
package app.drizzle.ui;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Where the skins are on screens of different shapes, in pixels. Only what the user arranged is kept; the rest is worked out from it. */
final class Places {
    /** What happens to the skins when the screen turns: a layout for each shape, the same pixels, or the same parts of the screen. */
    enum Turn {
        EACH("Separate layouts", "Horizontal and vertical each keep their own"), SAME("No change", "Skins stay where they are, some may end up off screen"), SCALE("Proportional", "Skins spread out with the screen");
        final String shown, about;
        Turn(String shown, String about) { this.shown = shown; this.about = about; }
    }

    /** x, y and zoom of each skin on a screen of one size. */
    static final class Arrangement {
        int w, h;
        final Map<String, float[]> skins = new LinkedHashMap<>();
        Arrangement(int w, int h) { this.w = w; this.h = h; }
        float[] get(String config) { return skins.get(config.toLowerCase(Locale.ROOT)); }
        void put(String config, float x, float y, float zoom) { skins.put(config.toLowerCase(Locale.ROOT), new float[]{x, y, zoom}); }

        /** The same screen, though perhaps with a bar more or less. */
        boolean near(int w, int h) { return (w > h) == (this.w > this.h) && Math.abs(w - this.w) <= 0.15f * this.w && Math.abs(h - this.h) <= 0.15f * this.h; }

        JSONObject json() throws JSONException {
            JSONObject s = new JSONObject();
            for (Map.Entry<String, float[]> e : skins.entrySet()) s.put(e.getKey(), new JSONArray().put(e.getValue()[0]).put(e.getValue()[1]).put(e.getValue()[2]));
            return new JSONObject().put("w", w).put("h", h).put("skins", s);
        }

        static Arrangement of(JSONObject o) throws JSONException {
            Arrangement a = new Arrangement(o.getInt("w"), o.getInt("h"));
            if (a.w <= 0 || a.h <= 0) throw new JSONException("no size");
            JSONObject s = o.getJSONObject("skins");
            for (Iterator<String> i = s.keys(); i.hasNext(); ) { String k = i.next(); JSONArray v = s.getJSONArray(k); a.put(k, (float) v.getDouble(0), (float) v.getDouble(1), Desktop.limit((float) v.getDouble(2))); }
            return a;
        }
    }

    private static final int MOST = 8;
    /** For SAME and SCALE. */
    Arrangement one;
    /** For EACH, the last one changed first. */
    final List<Arrangement> each = new ArrayList<>();

    Arrangement near(int w, int h) { for (Arrangement a : each) if (a.near(w, h)) return a; return null; }

    void put(Arrangement a) {
        each.removeIf(o -> o.near(a.w, a.h));
        each.add(0, a);
        while (each.size() > MOST) each.remove(each.size() - 1);
    }

    String json(boolean withOne) {
        try {
            JSONArray l = new JSONArray();
            for (Arrangement a : each) l.put(a.json());
            JSONObject o = new JSONObject().put("each", l);
            if (withOne && one != null) o.put("one", one.json());
            return o.toString();
        } catch (JSONException e) { return "{}"; }
    }

    void read(String s) {
        one = null;
        each.clear();
        try {
            JSONObject o = new JSONObject(s);
            if (o.has("one")) one = Arrangement.of(o.getJSONObject("one"));
            JSONArray l = o.optJSONArray("each");
            if (l != null) for (int i = 0; i < l.length() && i < MOST; i++) each.add(Arrangement.of(l.getJSONObject(i)));
        } catch (JSONException e) { /* the skins' own places are used */ }
    }
}
