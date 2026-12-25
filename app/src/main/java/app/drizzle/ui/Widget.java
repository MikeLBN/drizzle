// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.PendingIntent;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import app.drizzle.R;
import app.drizzle.engine.Files;
import app.drizzle.engine.Skin;

/** One widget. Its skin runs for it alone: neither the wallpaper nor another widget with the same skin notices. */
final class Widget extends Still {
    final int id;
    /** "" until the user chose one. */
    String config = "", file = "", folder = "";
    /** Once a second where Android lets it, or once a minute. */
    boolean live = true;
    Skin skin;
    /** What to show in place of a skin. */
    String message;
    private final Widgets all;
    private long updated;
    /** What the home screen shows now. */
    private String shown = "";
    private Bitmap now, next;
    private boolean planned, dirty;
    private long pushed;
    private final Runnable push = this::push;
    private final Map<String, PendingIntent> taps = new HashMap<>();
    /** What the skin planned while the widget rests. */
    private final List<Runnable> waiting = new ArrayList<>();

    Widget(Widgets all, int id) { super(all.desk); this.all = all; this.id = id; }

    String name() { return config.isEmpty() ? "No skin" : config.substring(config.lastIndexOf('\\') + 1); }

    // ---- the skin

    void set(String id, String file) { config = Desktop.config(id); folder = Desktop.folder(id); this.file = file; load(); }

    void load() {
        close();
        String was = message;
        message = null;
        if (config.isEmpty()) message = "Tap to choose a skin";
        else if (!there()) {
            message = name() + " isn't there now";
            if (!message.equals(was)) desk.log.notice(source(), "Not there now, back in the widget with its file");
        } else try { skin = new Skin(this, desk.files(folder), config, file); updated = millis(); }
        catch (IOException | RuntimeException e) { fail(e); }
        planPush();
    }

    void close() {
        if (skin != null) skin.close();
        skin = null;
        waiting.clear();
        all.main.removeCallbacksAndMessages(this);
    }

    private String source() { return config + "\\" + file; }

    private void fail(Exception e) {
        message = name() + ": " + Ui.why(e);
        desk.log.error(source(), Ui.why(e) + (e instanceof RuntimeException ? "\n" + Crash.trace(e, 8) : ""));
        skin = null;
        planPush();
    }

    private boolean there() {
        Files in = desk.files(folder);
        File f = in == null ? null : in.find(Files.ROOT + config + "\\" + file);
        return f != null && f.isFile();
    }

    /** The skin's file went, or came back. */
    void look() { if (!config.isEmpty() && there() == (skin == null && message != null && message.endsWith(" isn't there now"))) load(); }

    /** Updates it if it's time. What is due every so many updates comes at the right time also when there are fewer. */
    void update() {
        if (skin == null || skin.updateEvery <= 0) return;
        long time = millis(), every = Math.max(16, skin.updateEvery), n = (time - updated + Math.min(every, 1000) / 5) / every;
        if (n < 1) return;
        updated = time;
        update((int) Math.min(1_000_000_000, n - 1));
    }
    void updateNow() { if (skin != null && skin.updateEvery > 0) update(0); }
    private void update(int missed) { try { skin.update(missed); } catch (RuntimeException e) { fail(e); } }

    void tap(int x, int y) {
        if (skin == null) return;
        try { skin.tap(x, y); } catch (RuntimeException e) { fail(e); return; }
        if (skin == null || !skin.over) return;
        Skin s = skin;
        all.main.removeCallbacksAndMessages(this);
        all.main.postAtTime(s::leave, this, SystemClock.uptimeMillis() + 6000);
    }

    // ---- on the home screen

    /** Shows it as it is now, but not more than once a second unless the user just tapped. */
    private void planPush() {
        dirty = true;
        if (planned || !all.awake()) return;
        planned = true;
        long now = SystemClock.uptimeMillis();
        all.main.postDelayed(push, all.tapped(id) ? 30 : Math.max(0, pushed + 950 - now));
    }

    /** Shows what changed while the screen was off. */
    void wake() {
        if (dirty) planPush();
        if (!all.runs(this)) return;
        List<Runnable> l = new ArrayList<>(waiting);
        waiting.clear();
        for (Runnable r : l) all.main.post(r);
    }

    void forget() { all.main.removeCallbacks(push); close(); }
    /** The home screen lost it, or it has another size. */
    void again() { shown = ""; planPush(); }

    private void push() {
        planned = dirty = false;
        pushed = SystemClock.uptimeMillis();
        int[] size = all.size(id);
        RemoteViews v = new RemoteViews(desk.c.getPackageName(), R.layout.widget);
        String is;
        if (skin == null) {
            is = "text " + message;
            v.setTextViewText(R.id.text, message);
            v.setViewVisibility(R.id.text, View.VISIBLE);
            v.setViewVisibility(R.id.picture, View.GONE);
            for (int i = 0; i < AREAS.length; i++) v.setViewVisibility(AREAS[i], View.GONE);
            v.setOnClickPendingIntent(R.id.text, PendingIntent.getActivity(desk.c, id, new Intent(desk.c, WidgetActivity.class).setData(Uri.parse("drizzle://widget/" + id)).putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            if (is.equals(shown)) return;
        } else {
            float scale = Math.min(size[0] / (float) Math.max(1, skin.width), size[1] / (float) Math.max(1, skin.height));
            int w = Math.max(1, Math.round(skin.width * scale)), h = Math.max(1, Math.round(skin.height * scale)), left = (size[0] - w) / 2, top = (size[1] - h) / 2;
            if (next == null || next.getWidth() != w || next.getHeight() != h) next = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); else next.eraseColor(0);
            Canvas k = new Canvas(next);
            k.scale(scale, scale);
            List<Skin.Spot> spots;
            try { skin.draw(k); spots = skin.spots(AREAS.length); } catch (RuntimeException e) { fail(e); return; }
            v.setViewVisibility(R.id.text, View.GONE);
            v.setViewVisibility(R.id.picture, View.VISIBLE);
            v.setImageViewBitmap(R.id.picture, next);
            v.setContentDescription(R.id.picture, name());
            StringBuilder b = new StringBuilder(size[0] + "x" + size[1]);
            for (int i = 0; i < AREAS.length; i++) {
                Skin.Spot s = i < spots.size() ? spots.get(i) : null;
                v.setViewVisibility(AREAS[i], s == null ? View.GONE : View.VISIBLE);
                if (s == null) continue;
                int l = left + Math.round(s.left * scale), t = top + Math.round(s.top * scale), r = left + Math.round(s.right * scale), d = top + Math.round(s.bottom * scale);
                v.setViewPadding(AREAS[i], Math.max(0, l), Math.max(0, t), Math.max(0, size[0] - r), Math.max(0, size[1] - d));
                v.setOnClickPendingIntent(TAPS[i], tapAt(s.x, s.y));
                b.append(' ').append(l).append(',').append(t).append(',').append(r).append(',').append(d).append(':').append(s.x).append(',').append(s.y);
            }
            is = b.toString();
            if (is.equals(shown) && now != null && next.sameAs(now)) return;
            Bitmap old = now;
            now = next;
            next = old;
        }
        shown = is;
        try { all.manager.updateAppWidget(id, v); }
        catch (RuntimeException e) { desk.log.notice(source(), "The home screen didn't take the widget: " + Ui.why(e)); }
    }

    private PendingIntent tapAt(int x, int y) {
        if (taps.size() > 300) taps.clear();
        return taps.computeIfAbsent(x + "/" + y, k -> PendingIntent.getBroadcast(desk.c, 0, new Intent(desk.c, WidgetProvider.class).setAction(WidgetProvider.TAP).setData(Uri.parse("drizzle://widget/" + id + "/" + k)).addFlags(Intent.FLAG_RECEIVER_FOREGROUND), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
    }

    /** Android's widgets have no free areas to tap, so there are some to put where the skin has something. */
    private static final int[] AREAS = {R.id.a0, R.id.a1, R.id.a2, R.id.a3, R.id.a4, R.id.a5, R.id.a6, R.id.a7, R.id.a8, R.id.a9, R.id.a10, R.id.a11, R.id.a12, R.id.a13, R.id.a14, R.id.a15, R.id.a16, R.id.a17, R.id.a18, R.id.a19, R.id.a20, R.id.a21, R.id.a22, R.id.a23, R.id.a24, R.id.a25, R.id.a26, R.id.a27, R.id.a28, R.id.a29, R.id.a30, R.id.a31}, TAPS = {R.id.t0, R.id.t1, R.id.t2, R.id.t3, R.id.t4, R.id.t5, R.id.t6, R.id.t7, R.id.t8, R.id.t9, R.id.t10, R.id.t11, R.id.t12, R.id.t13, R.id.t14, R.id.t15, R.id.t16, R.id.t17, R.id.t18, R.id.t19, R.id.t20, R.id.t21, R.id.t22, R.id.t23, R.id.t24, R.id.t25, R.id.t26, R.id.t27, R.id.t28, R.id.t29, R.id.t30, R.id.t31};

    // ---- Host

    @Override public void redraw(Skin s) { if (s == skin || skin == null) planPush(); }
    @Override public void later(Runnable r, long millis) { all.main.postDelayed(() -> { if (all.runs(this)) r.run(); else if (waiting.size() < 1000) waiting.add(r); }, millis); }
    @Override public void work(Runnable r) { all.busy++; desk.work(() -> { try { r.run(); } finally { all.main.post(all::done); } }); }
    @Override public void refresh(Skin s) { all.main.post(this::load); }
    @Override public void refreshAll() { all.main.post(all::refreshAll); }
    @Override public Skin skin(Skin from, String config) { return all.skin(this, config); }
    @Override public Iterable<Skin> skins() { return all.skins(); }
    /** A skin may switch to another of its own files. There is room for one skin only. */
    @Override public void show(Skin from, String config, String file) {
        all.main.post(() -> {
            if (!config.equalsIgnoreCase(this.config)) { desk.log.notice(source(), "A widget shows only its own skin, so " + config + " stays closed"); return; }
            for (String f : desk.variants(Desktop.id(this.config, folder))) if (f.equalsIgnoreCase(file)) { this.file = f; load(); all.save(); return; }
        });
    }
    @Override public void about(String page, Skin s) { desk.about(page, null); }
    @Override public void run(Skin s, String command, String args) { desk.run(s, command, args); }
    @Override public void ask(Skin s, Question q, Consumer<String> answer) { desk.ask(s, q, answer); }
    @Override public void loadLayout(String name) { ((app.drizzle.App) desk.c.getApplicationContext()).desktop().loadLayout(name); }
    @Override public void wallpaper(File picture, String position) { desk.wallpaper(picture, position); }
    @Override public void copy(String text) { desk.copy(text); }
    @Override public void edit(Skin from, String config, String file) { desk.edit(from, config, file); }
    @Override public void manage() { desk.manage(); }
    @Override public void play(File sound, boolean loop) { desk.play(sound, loop); }
    @Override public void asksMusic(Skin s) { desk.asksMusic(s); }
}
