// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import app.drizzle.R;
import app.drizzle.engine.Skin;

/**
 * One widget: an area on the home screen with skins of its own, which are placed and sized like those on the wallpaper.
 * They run for it alone: neither the wallpaper nor another widget with the same skin notices.
 */
final class Widget extends Desktop {
    final int id;
    /** Once a second where Android lets it, or once a minute. */
    boolean live;
    static final List<String> PACES = List.of("Live\nOnce a second", "Once a minute\nUses less battery");
    private final Widgets all;
    /** What the home screen shows now. */
    private String shows = "";
    private Bitmap now, next;
    private boolean planned, dirty;
    private long pushed;
    private final Runnable push = this::push;
    private final Map<String, PendingIntent> taps = new HashMap<>();

    static String file(int id) { return "widget" + id; }

    Widget(Widgets all, int id) {
        super(all.desk, all.c.getSharedPreferences(file(id), Context.MODE_PRIVATE), Layouts.WIDGET + id);
        this.all = all;
        this.id = id;
        if (!prefs.contains("live")) prefs.edit().putBoolean("live", all.newLive()).apply();
        live = prefs.getBoolean("live", all.newLive());
    }

    /** Loads its skins. one: the only skin a widget had in 1.0.64, which filled it. It keeps its place and size. */
    void load(JSONObject one) {
        fit();
        unfinished();
        if (prefs.contains("layout")) load();
        else if (one != null && !one.optString("config").isEmpty()) {
            live = one.optBoolean("live", true);
            Placed p = new Placed(one.optString("config"), one.optString("file"), one.optString("folder"), 0, 0);
            start(p);
            p.zoom = fill(p);
            p.x = (width - p.shownWidth()) / 2 / width;
            p.y = (height - p.shownHeight()) / 2 / height;
            placed.add(p);
            prefs.edit().putBoolean("live", live).apply();
            save();
        }
        arrange();
        store();
    }

    /** The names of its skins. */
    String name() {
        StringBuilder b = new StringBuilder();
        for (Placed p : placed) b.append(b.length() == 0 ? "" : ", ").append(p.config.substring(p.config.lastIndexOf('\\') + 1));
        return b.length() == 0 ? "Empty" : b.toString();
    }

    void live(boolean on) {
        live = on;
        prefs.edit().putBoolean("live", on).apply();
        // set in the list, it isn't one of the changes that wait
        if (!editing() && draft()) try { prefs.edit().putString("draft", new JSONObject(prefs.getString("draft", "{}")).put("live", on).toString()).apply(); } catch (org.json.JSONException e) { /* as it was */ }
        all.keep();
    }

    @Override Object own() { return live; }
    @Override void own(JSONObject o) { live = o.optBoolean("live", live); prefs.edit().putBoolean("live", live).apply(); }
    @Override JSONObject state() { try { return super.state().put("live", live); } catch (org.json.JSONException e) { return super.state(); } }
    @Override void park() { boolean was = editing(); super.park(); if (was) { all.keep(); planPush(); } }

    @Override Intent page(Class<?> what) { return new Intent(c, what).setData(Uri.parse("drizzle://widget/" + id)).putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id); }

    /** What changed may be the first skin that moves, or the last. */
    @Override void store() { super.store(); renew(); all.keep(); }

    @Override public boolean open(Intent i) {
        if (front != null) try { front.startActivity(i); return true; } catch (android.content.ActivityNotFoundException | SecurityException e) { return false; }
        return super.open(i);
    }

    // ---- its size

    /** Skins that go by the size of the screen start again when the widget got another one, or they did. */
    private void renew() {
        for (Placed p : new ArrayList<>(placed)) if (p.skin != null && p.skin.usesScreen && !p.area.equals(area(p))) restart(p);
    }

    /** As the home screen has it now. A skin stays at its pixels then, so nothing changes its size but the user. */
    void fit() {
        int[] s = all.size(id);
        if (sized && s[0] == width && s[1] == height && s[2] == places.held) return;
        boolean first = !sized;
        width = s[0];
        height = s[1];
        places.held = s[2];
        sized = true;
        if (first) { renew(); return; }
        arrange();
        record(false);
        store();
        for (Placed p : new ArrayList<>(placed)) if (p.skin != null) p.skin.screenChanged();
    }
    /** The home screen gave it another size than it said, and shows the picture smaller or bigger for that. The skins become what one sees there. */
    void real(int w, int h) {
        float f = Math.min(w / (float) width, h / (float) height);
        for (Placed p : placed) { p.x = p.x * width * f / w; p.y = p.y * height * f / h; p.zoom = limit(p.zoom * f); }
        width = w;
        height = h;
        record(true);
        store();
        for (Placed p : new ArrayList<>(placed)) if (p.skin != null) p.skin.screenChanged();
        again();
    }

    /**
     * Where on the screen it is and how big, which only taps on it tell. Some home screens make a widget smaller after they laid it out. Android then
     * gives the corner of what was tapped where it really is, but its size from before, so it takes taps on two places to know how much smaller.
     * x, y: the corner of what was tapped, in the widget's own pixels. left, top: the same corner on the screen. w, h: all of the widget, in its own pixels.
     */
    void lies(int x, int y, int left, int top, int w, int h) {
        android.graphics.Point s = screen();
        String is = w + " " + h + " " + s.x + " " + s.y;
        List<float[]> l = new ArrayList<>();
        float f = 0;
        String[] was = prefs.getString("taps " + (s.x > s.y ? 1 : 0), "").split("\\|");
        if (was.length > 1 && was[0].equals(is)) {
            f = Float.parseFloat(was[1]);
            for (int i = 2; i < was.length; i++) { String[] n = was[i].split(" "); l.add(new float[]{Float.parseFloat(n[0]), Float.parseFloat(n[1]), Float.parseFloat(n[2]), Float.parseFloat(n[3])}); }
        }
        l.add(new float[]{x, y, left, top});
        if (l.size() > 6) l.remove(0);
        // the newest ones that go together. Those from before it was moved don't
        int from = l.size() - 1;
        while (from > 0 && agree(l.subList(from - 1, l.size()), scale(l.subList(from - 1, l.size())))) from--;
        l = l.subList(from, l.size());
        float far = 0;
        for (float[] p : l) for (float[] q : l) far = Math.max(far, (float) Math.hypot(p[0] - q[0], p[1] - q[1]));
        if (far >= Math.max(w, h) / 4f) { f = scale(l); if (Math.abs(f - 1) < 0.004f) f = 1; } else if (!agree(l, f)) f = 0;
        StringBuilder b = new StringBuilder(is).append('|').append(f);
        for (float[] p : l) b.append('|').append(p[0]).append(' ').append(p[1]).append(' ').append(p[2]).append(' ').append(p[3]);
        prefs.edit().putString("taps " + (s.x > s.y ? 1 : 0), b.toString()).apply();
    }
    private static float[] middle(List<float[]> l) { float[] m = new float[4]; for (float[] p : l) for (int i = 0; i < 4; i++) m[i] += p[i] / l.size(); return m; }
    /** How many of the screen's pixels one of the widget's is, by all of these taps. */
    private static float scale(List<float[]> l) {
        float[] m = middle(l);
        double up = 0, down = 0;
        for (float[] p : l) for (int i = 0; i < 2; i++) { up += (p[i] - m[i]) * (p[i + 2] - m[i + 2]); down += (p[i] - m[i]) * (p[i] - m[i]); }
        return down < 1 ? 1 : (float) (up / down);
    }
    private static boolean agree(List<float[]> l, float f) {
        float[] m = middle(l);
        for (float[] p : l) for (int i = 0; i < 2; i++) if (Math.abs(p[i + 2] - m[i + 2] - f * (p[i] - m[i])) > 2) return false;
        return l.size() < 2 || f > 0.3f && f < 2;
    }
    /** Its upper left corner on the screen and its scale there, or null if that isn't known for sure, or it has another size since. */
    float[] spot() {
        android.graphics.Point s = screen();
        String[] a = prefs.getString("taps " + (s.x > s.y ? 1 : 0), "").split("\\|");
        if (a.length < 3 || a[1].equals("0.0")) return null;
        String[] is = a[0].split(" ");
        if (Math.abs(Integer.parseInt(is[0]) - width) > 2 || Math.abs(Integer.parseInt(is[1]) - height) > 2 || Integer.parseInt(is[2]) != s.x || Integer.parseInt(is[3]) != s.y) return null;
        List<float[]> l = new ArrayList<>();
        for (int i = 2; i < a.length; i++) { String[] n = a[i].split(" "); l.add(new float[]{Float.parseFloat(n[0]), Float.parseFloat(n[1]), Float.parseFloat(n[2]), Float.parseFloat(n[3])}); }
        float f = Float.parseFloat(a[1]), m[] = middle(l), x = m[2] - f * m[0], y = m[3] - f * m[1], spare = 0.02f * Math.max(s.x, s.y);
        // a widget is on the screen, so numbers that say something else are wrong
        return x < -spare || y < -spare || x + f * width > s.x + spare || y + f * height > s.y + spare ? null : new float[]{x, y, f};
    }
    private android.graphics.Point screen() {
        android.graphics.Point p = new android.graphics.Point();
        c.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(android.view.Display.DEFAULT_DISPLAY).getRealSize(p);
        return p;
    }

    /** The areas on the home screen now. */
    private List<int[]> areas = new ArrayList<>();

    /** An area of this size on the screen was tapped, which tells how big the widget is there. Gives the place that was meant. */
    int[] tapped(int x, int y, android.graphics.Rect on) {
        int w = on.width(), h = on.height();
        int k = Math.min(PARTS, -1 - x), s[] = x < 0 ? parts == null ? part(k) : parts[k] : null;
        for (int[] a : areas) if (a[4] == x && a[5] == y && s == null) s = a;
        if (s == null) return new int[]{x, y};
        int allW = w + s[0] + width - s[2], allH = h + s[1] + height - s[3];
        lies(s[0], s[1], on.left, on.top, allW, allH);
        if (editing()) return new int[]{x, y};
        float f = Math.min(allW / (float) width, allH / (float) height);
        int was = width, high = height;
        all.real(id, allW, allH);
        if (x < 0 || was == width && high == height) return new int[]{x, y};
        // seen there, it was somewhere else in the picture
        return Math.abs(f - 1) < 0.03f ? new int[]{Math.round(x * f), Math.round(y * f)} : new int[]{s[0] + w / 2, s[1] + h / 2};
    }

    /** What of the widget has no skin to tap is in parts, so that taps on two of them tell its scale: all of it, and its other three quarters on top of that. */
    private int[][] parts;
    private int[] part(int i) { return new int[]{i % 2 * (width / 2), i / 2 * (height / 2), width, i == 1 ? height / 2 : height}; }

    /** Only the home screen decides. */
    @Override public void size(int w, int h) { }

    /** The size at which a skin is as big as the widget. */
    float fill(Placed p) { return limit(100 * Math.min(width / (float) Math.max(1, p.width()), height / (float) Math.max(1, p.height()))); }

    @Override public float fitZoom(String suite) {
        List<Placed> l = new ArrayList<>();
        for (Placed p : placed) if (p.skin != null && suite(p.id()).equalsIgnoreCase(suite)) l.add(p);
        float zoom = 500;
        for (Placed p : l) zoom = Math.min(zoom, (float) Math.floor(fill(p)));
        while (l.size() > 1 && zoom > 20 && !fits(l, zoom / 100)) zoom--;
        return limit(zoom);
    }

    private boolean fits(List<Placed> l, float scale) {
        List<float[]> there = new ArrayList<>();
        for (Placed p : l) { float[] r = free(there, p.width() * scale, p.height() * scale, GAP * scale); if (r == null) return false; there.add(r); }
        return true;
    }

    /** The highest place where something of this size has room, or null. */
    private float[] free(List<float[]> there, float w, float h, float gap) {
        float[] best = null;
        List<float[]> from = new ArrayList<>(there);
        from.add(new float[]{0, 0, -gap, -gap});
        for (float[] a : from) for (float[] b : from) for (int k = 0; k < 4; k++) {
            float x = (k & 1) == 0 ? a[2] + gap : a[0], y = (k & 2) == 0 ? b[3] + gap : b[1];
            if (x < 0 || y < 0 || x + w > width + 1 || y + h > height + 1 || best != null && (y > best[1] || y == best[1] && x >= best[0])) continue;
            boolean clear = true;
            for (float[] o : there) clear &= x >= o[2] || y >= o[3] || x + w <= o[0] || y + h <= o[1];
            if (clear) best = new float[]{x, y, x + w, y + h};
        }
        return best;
    }

    /** Whether one lies on another. */
    boolean covers(Placed p) {
        float l = p.x * width, t = p.y * height, r = l + p.shownWidth(), b = t + p.shownHeight();
        for (Placed o : shown()) if (o != p && o.skin != null && l < o.x * width + o.shownWidth() - 1 && r > o.x * width + 1 && t < o.y * height + o.shownHeight() - 1 && b > o.y * height + 1) return true;
        return false;
    }

    /** How much smaller all skins have to be to lie next to each other, and with does they are. */
    float smaller(boolean does) {
        List<Placed> l = new ArrayList<>();
        for (Placed p : shown()) if (p.skin != null) l.add(p);
        for (float s = 1; s > 0.1f; s -= 0.01f) {
            List<float[]> there = new ArrayList<>();
            for (Placed p : l) { float k = p.scale() * s; float[] r = free(there, p.width() * k, p.height() * k, GAP * k); if (r == null) break; there.add(r); }
            if (there.size() < l.size()) continue;
            if (does) {
                for (int i = 0; i < l.size(); i++) { Placed p = l.get(i); setZoom(p, p.zoom * s); p.x = there.get(i)[0] / width; p.y = there.get(i)[1] / height; }
                save();
            }
            return s;
        }
        return 0;
    }

    /** One that is too big for the widget at the size it would have on the wallpaper comes in as big as fits. */
    @Override void enter(Placed p) { if (p.skin != null) p.zoom = limit(Math.min(p.zoom, (float) Math.floor(fill(p)))); room(p); }

    /** Where there is room next to the others, else in the corner on top of them. */
    @Override void room(Placed p) {
        List<float[]> there = new ArrayList<>();
        for (Placed o : shown()) if (o != p) there.add(new float[]{o.x * width, o.y * height, o.x * width + o.shownWidth(), o.y * height + o.shownHeight()});
        float[] r = free(there, p.shownWidth(), p.shownHeight(), GAP * p.scale());
        p.x = r == null ? 0 : r[0] / width;
        p.y = r == null ? 0 : r[1] / height;
    }

    // ---- when they update

    /** Updates what is due. What is due every so many updates comes at the right time also when there are fewer. While its page is open, that goes as on the wallpaper. */
    void update() {
        if (seen()) return;
        for (Placed p : new ArrayList<>(placed)) {
            if (p.skin == null || p.skin.updateEvery <= 0) continue;
            long time = millis(), every = Math.max(16, p.skin.updateEvery), n = (time - p.updated + Math.min(every, 1000) / 5) / every;
            if (n < 1) continue;
            p.updated = time;
            update(p, (int) Math.min(1_000_000_000, n - 1));
        }
        background.tick();
    }
    void updateNow() { if (!seen()) for (Placed p : new ArrayList<>(placed)) if (p.skin != null && p.skin.updateEvery > 0) update(p, 0); }
    private void update(Placed p, int missed) { try { p.skin.update(missed); } catch (RuntimeException e) { fail(p, e); } }

    boolean moves() { for (Placed p : placed) if (p.skin != null && p.skin.updateEvery > 0) return true; return false; }

    @Override boolean goes() { return seen() || all.runs(this); }
    @Override public void work(Runnable r) { all.busy++; super.work(() -> { try { r.run(); } finally { all.main.post(all::done); } }); }
    @Override public void gone(Screen s) { super.gone(s); if (dirty) planPush(); }

    // ---- on the home screen

    @Override public void planDraw() { super.planDraw(); planPush(); }

    /** Shows it as it is now, but not more than once a second unless the user just tapped, and not while its page is in front. */
    private void planPush() {
        dirty = true;
        if (planned || !all.awake() || seen() || editing()) return;
        planned = true;
        main.postDelayed(push, all.tapped(id) ? 30 : Math.max(0, pushed + 950 - SystemClock.uptimeMillis()));
    }

    /** Shows what changed while the screen was off. */
    void rouse() { if (dirty) planPush(); if (goes()) go(); }

    void forget() { main.removeCallbacksAndMessages(null); for (Placed p : placed) if (p.skin != null) p.skin.close(); placed.clear(); }
    /** The home screen lost it, or it has another size. */
    void again() { fit(); shows = ""; pushed = 0; planPush(); }

    private void push() {
        planned = false;
        if (editing()) return;
        dirty = false;
        pushed = SystemClock.uptimeMillis();
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        String is;
        boolean none = shown().isEmpty();
        if (none && background.kind.equals("none")) {
            String text = placed.isEmpty() ? draft() ? "Not saved yet\nTap to go on" : c.getString(R.string.widget_empty) : "Not there now: " + name();
            is = "text " + text;
            v.setTextViewText(R.id.text, text);
            v.setViewVisibility(R.id.text, View.VISIBLE);
            v.setViewVisibility(R.id.picture, View.GONE);
            for (int a : AREAS) v.setViewVisibility(a, View.GONE);
            v.setOnClickPendingIntent(R.id.text, open());
            if (is.equals(shows)) return;
        } else {
            if (next == null || next.getWidth() != width || next.getHeight() != height) next = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888); else next.eraseColor(0);
            draw(new Canvas(next));
            v.setViewVisibility(R.id.text, View.GONE);
            v.setViewVisibility(R.id.picture, View.VISIBLE);
            v.setImageViewBitmap(R.id.picture, next);
            v.setContentDescription(R.id.picture, name());
            StringBuilder b = new StringBuilder(width + "x" + height);
            List<int[]> spots = none ? List.of(new int[]{0, 0, width, height, -1, -1}) : spots();
            areas = spots;
            v.setOnClickPendingIntent(R.id.picture, tapAt(-1, -1));
            int free = none ? 0 : PARTS;
            parts = new int[][]{part(0), part(1), part(2), part(3)};
            for (int i = 0; i < AREAS.length; i++) {
                int[] s = i < free ? parts[i + 1] : i - free < spots.size() ? spots.get(i - free) : null;
                v.setViewVisibility(AREAS[i], s == null ? View.GONE : View.VISIBLE);
                if (s == null) continue;
                v.setViewPadding(AREAS[i], s[0], s[1], width - s[2], height - s[3]);
                v.setOnClickPendingIntent(TAPS[i], i < free ? tapAt(-2 - i, -1) : s[4] < 0 ? open() : tapAt(s[4], s[5]));
                for (int k : s) b.append(' ').append(k);
            }
            is = b.toString();
            if (is.equals(shows) && now != null && next.sameAs(now)) return;
            Bitmap old = now;
            now = next;
            next = old;
        }
        shows = is;
        try { all.manager.updateAppWidget(id, v); }
        catch (RuntimeException e) { log.notice("", "The home screen didn't take a widget: " + Ui.why(e)); }
    }

    /** Where a tap does something, from the lowest to the front: left, top, right, bottom, and the point that stands for all of it. */
    List<int[]> spots() {
        List<List<int[]>> each = new ArrayList<>();
        int count = 0;
        for (Placed p : shown()) {
            if (p.skin == null) continue;
            List<int[]> l = new ArrayList<>();
            each.add(l);
            float x = Math.round(p.x * width), y = Math.round(p.y * height), k = p.scale();
            List<Skin.Spot> spots;
            try { spots = p.skin.spots(AREAS.length - PARTS); } catch (RuntimeException e) { fail(p, e); continue; }
            for (Skin.Spot s : spots) {
                int[] r = {Math.max(0, Math.round(x + s.left * k)), Math.max(0, Math.round(y + s.top * k)), Math.min(width, Math.round(x + s.right * k)), Math.min(height, Math.round(y + s.bottom * k)), Math.round(p.x * width + (s.x + 0.5f) * k), Math.round(p.y * height + (s.y + 0.5f) * k)};
                if (r[0] >= r[2] || r[1] >= r[3] || r[4] < 0 || r[5] < 0 || at(r[4], r[5]) != p) continue;       // outside, or behind another skin
                l.add(r);
                count++;
            }
        }
        // no more than there are areas: the skin with the most gives some up
        for (; count > AREAS.length - PARTS; count--) { List<int[]> most = each.get(0); for (List<int[]> l : each) if (l.size() > most.size()) most = l; most.remove(0); }
        List<int[]> flat = new ArrayList<>();
        for (List<int[]> l : each) flat.addAll(l);
        roomy(flat);
        return flat;
    }

    /** The last ones that grew, as they were and as they are. */
    private String small = "";
    private List<int[]> grown = new ArrayList<>();

    /** A button made for a mouse is small for a finger: its area grows to 48 dp where nothing else is in the way, neighbors share what is between them. */
    private void roomy(List<int[]> l) {
        StringBuilder k = new StringBuilder(width + "x" + height);
        for (int[] r : l) for (int i = 0; i < 4; i++) k.append(' ').append(r[i]);
        if (!k.toString().equals(small)) {
            small = k.toString();
            int want = Ui.dp(c, 48), step = Math.max(1, Ui.dp(c, 1));
            grown = new ArrayList<>();
            for (int[] r : l) grown.add(r.clone());
            for (boolean more = true; more; ) {
                more = false;
                for (int i = 0; i < l.size(); i++) for (int side = 0; side < 4; side++) {
                    int[] r = grown.get(i), was = l.get(i);
                    int by = side < 2 ? -step : step, end = side == 2 ? width : side == 3 ? height : 0;
                    // as much on both sides as is missing
                    if (Math.abs(r[side] - was[side]) * 2 >= want - (was[side % 2 + 2] - was[side % 2]) || (side < 2 ? r[side] <= 0 : r[side] >= end)) continue;
                    int[] n = r.clone();
                    n[side] = side < 2 ? Math.max(0, r[side] + by) : Math.min(end, r[side] + by);
                    boolean free = true;
                    for (int j = 0; j < l.size() && free; j++) free = j == i || meet(r, grown.get(j)) || !meet(n, grown.get(j));
                    if (free) { grown.set(i, n); more = true; }
                }
            }
        }
        for (int i = 0; i < l.size(); i++) System.arraycopy(grown.get(i), 0, l.get(i), 0, 4);
    }
    private static boolean meet(int[] a, int[] b) { return a[0] < b[2] && b[0] < a[2] && a[1] < b[3] && b[1] < a[3]; }

    /** Its page. */
    private PendingIntent open() { return PendingIntent.getActivity(c, id, page(WidgetActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | TOLD); }

    /** The home screen may add where on the screen it was tapped, and nothing else of it is used. */
    private static final int TOLD = android.os.Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;

    private PendingIntent tapAt(int x, int y) {
        if (taps.size() > 300) taps.clear();
        return taps.computeIfAbsent(x + "/" + y, k -> PendingIntent.getBroadcast(c, 0, new Intent(c, WidgetProvider.class).setAction(WidgetProvider.TAP).setData(Uri.parse("drizzle://widget/" + id + "/" + k)).addFlags(Intent.FLAG_RECEIVER_FOREGROUND), PendingIntent.FLAG_UPDATE_CURRENT | TOLD));
    }

    private static final int PARTS = 3;
    /** Android's widgets have no free areas to tap, so there are some to put where the skins have something. */
    private static final int[] AREAS = {R.id.a0, R.id.a1, R.id.a2, R.id.a3, R.id.a4, R.id.a5, R.id.a6, R.id.a7, R.id.a8, R.id.a9, R.id.a10, R.id.a11, R.id.a12, R.id.a13, R.id.a14, R.id.a15, R.id.a16, R.id.a17, R.id.a18, R.id.a19, R.id.a20, R.id.a21, R.id.a22, R.id.a23, R.id.a24, R.id.a25, R.id.a26, R.id.a27, R.id.a28, R.id.a29, R.id.a30, R.id.a31, R.id.a32, R.id.a33, R.id.a34, R.id.a35, R.id.a36, R.id.a37, R.id.a38, R.id.a39, R.id.a40, R.id.a41, R.id.a42, R.id.a43, R.id.a44, R.id.a45, R.id.a46, R.id.a47},
            TAPS = {R.id.t0, R.id.t1, R.id.t2, R.id.t3, R.id.t4, R.id.t5, R.id.t6, R.id.t7, R.id.t8, R.id.t9, R.id.t10, R.id.t11, R.id.t12, R.id.t13, R.id.t14, R.id.t15, R.id.t16, R.id.t17, R.id.t18, R.id.t19, R.id.t20, R.id.t21, R.id.t22, R.id.t23, R.id.t24, R.id.t25, R.id.t26, R.id.t27, R.id.t28, R.id.t29, R.id.t30, R.id.t31, R.id.t32, R.id.t33, R.id.t34, R.id.t35, R.id.t36, R.id.t37, R.id.t38, R.id.t39, R.id.t40, R.id.t41, R.id.t42, R.id.t43, R.id.t44, R.id.t45, R.id.t46, R.id.t47};
}
