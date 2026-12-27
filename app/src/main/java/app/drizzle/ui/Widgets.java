// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The widgets on the home screen. Android shows a widget as pictures that the app sends, so a skin moves once a second at best.
 * For that the app has to be running: it is while it's the wallpaper, and else a service keeps it so. An alarm at each full minute
 * does the rest. Nothing happens while the screen is off, and the alarm doesn't wake the phone.
 */
public final class Widgets {
    final Desktop desk;
    final Context c;
    /** Null on devices without widgets, like TVs. */
    final AppWidgetManager manager;
    final Handler main = new Handler(Looper.getMainLooper());
    private final ComponentName provider;
    private final TreeMap<Integer, Widget> widgets = new TreeMap<>();
    private final Runnable tick = this::tick;
    private boolean started, on = true, watching;
    private long startedAt;
    /** The service that keeps the app running for live widgets. */
    WidgetService service;
    private int tapped = -1;
    private long tappedAt;
    /** What skins do away from the screen, like getting a page. */
    int busy;
    private Runnable whenDone;

    Widgets(Desktop desk) {
        this.desk = desk;
        c = desk.c;
        manager = can(c) ? AppWidgetManager.getInstance(c) : null;
        provider = new ComponentName(c, WidgetProvider.class);
        // widgets that rest between the minutes show that too
        desk.phone.onNews(() -> { main.removeCallbacks(rest); main.postDelayed(rest, 200); });
    }
    private final Runnable rest = this::rest;
    private void rest() {
        if (!started || !on) return;
        until = SystemClock.uptimeMillis() + 3000;
        for (Widget w : new ArrayList<>(widgets.values())) if (!(w.live && ticks())) w.updateNow();
    }

    static boolean can(Context c) { return c.getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_APP_WIDGETS) && !Ui.tv(c); }

    /** How new widgets start. */
    boolean newLive() { return desk.prefs.getBoolean("newLive", true); }

    // ---- which there are

    private int[] ids() { return manager == null ? new int[0] : manager.getAppWidgetIds(provider); }

    /** Whether there are any, without loading a skin. */
    public static boolean any(Context c) {
        AppWidgetManager m = can(c) ? AppWidgetManager.getInstance(c) : null;
        return m != null && m.getAppWidgetIds(new ComponentName(c, WidgetProvider.class)).length > 0;
    }

    /** Loads what isn't loaded yet, and keeps things going. */
    public void start() {
        if (manager == null) return;
        if (!started) startedAt = SystemClock.uptimeMillis();
        started = true;
        JSONObject one = kept();
        List<Integer> ids = new ArrayList<>();
        for (int id : ids()) ids.add(id);
        for (Integer id : new ArrayList<>(widgets.keySet())) if (!ids.contains(id)) widgets.remove(id).forget();
        for (int id : ids) if (!widgets.containsKey(id)) {
            Widget w = new Widget(this, id);
            widgets.put(id, w);
            w.load(one.optJSONObject("" + id));
            w.again();
        }
        if (!ids.isEmpty() && desk.prefs.contains("widgets")) desk.prefs.edit().remove("widgets").apply();
        keep();
    }

    Collection<Widget> all() { if (!started) start(); return widgets.values(); }
    Widget get(int id) { if (!widgets.containsKey(id)) start(); return widgets.get(id); }

    /** The skin of each widget in 1.0.64, which had one. */
    private JSONObject kept() { try { return new JSONObject(desk.prefs.getString("widgets", "{}")); } catch (JSONException e) { return new JSONObject(); } }

    /** After a backup came to a new phone, where the home screen gave them other numbers. */
    void restored(int[] old, int[] now) {
        JSONObject from = kept(), to = kept();
        try { for (int i = 0; i < old.length; i++) { JSONObject o = from.optJSONObject("" + old[i]); if (o != null) to.put("" + now[i], o); } } catch (JSONException e) { return; }
        if (desk.prefs.contains("widgets")) desk.prefs.edit().putString("widgets", to.toString()).apply();
        List<Map<String, ?>> own = new ArrayList<>();
        for (int id : old) own.add(c.getSharedPreferences(Widget.file(id), Context.MODE_PRIVATE).getAll());
        for (int i = 0; i < old.length; i++) {
            SharedPreferences.Editor e = c.getSharedPreferences(Widget.file(now[i]), Context.MODE_PRIVATE).edit().clear();
            for (Map.Entry<String, ?> x : own.get(i).entrySet()) if (x.getValue() instanceof Boolean) e.putBoolean(x.getKey(), (Boolean) x.getValue()); else e.putString(x.getKey(), String.valueOf(x.getValue()));
            e.apply();
        }
        for (Widget w : widgets.values()) w.forget();
        widgets.clear();
        start();
    }

    /** The home screen asks for them again, or one has another size. */
    void again(int... ids) { start(); for (int id : ids) { Widget w = widgets.get(id); if (w != null) w.again(); } }
    void gone(int... ids) {
        start();
        for (int id : ids) {
            Widget w = widgets.remove(id);
            if (w != null) w.forget();
            c.deleteSharedPreferences(Widget.file(id));
            desk.prefs.edit().remove("real " + id + " 0").remove("real " + id + " 1").apply();
            desk.layouts.delete(Layouts.WIDGET + id);
        }
        keep();
    }
    public void turned() { for (Widget w : widgets.values()) w.again(); }

    /**
     * How big it is on the screen as it's held now, in pixels, and 1 when that is sideways. Some home screens tell a size that isn't the
     * one they give it, and then what is drawn and where taps go don't match. A tap tells the real one, so that goes first.
     */
    int[] size(int id) {
        int[] s = told(id);
        String real = desk.prefs.getString("real " + id + " " + s[2], ""), told = s[0] + " " + s[1] + " ";
        if (real.startsWith(told)) { String[] r = real.substring(told.length()).split(" "); return new int[]{Integer.parseInt(r[0]), Integer.parseInt(r[1]), s[2]}; }
        // most likely off by as much as the last one
        String[] off = desk.prefs.getString("off " + s[2], "0 0").split(" ");
        return new int[]{Math.max(s[0] / 2, s[0] + Integer.parseInt(off[0])), Math.max(s[1] / 2, s[1] + Integer.parseInt(off[1])), s[2]};
    }

    /** What a tap on it said about its size. */
    void real(int id, int w, int h) {
        Widget k = get(id);
        if (k == null) return;
        int[] told = told(id), now = size(id);
        if (Math.abs(w - now[0]) <= 1 && Math.abs(h - now[1]) <= 1 || w < told[0] * 0.4 || h < told[1] * 0.4 || w > told[0] * 1.8 || h > told[1] * 1.8) return;
        desk.log.debug("", "Widget: " + w + "x" + h + ", not " + now[0] + "x" + now[1]);
        desk.prefs.edit().putString("real " + id + " " + told[2], told[0] + " " + told[1] + " " + w + " " + h).putString("off " + told[2], (w - told[0]) + " " + (h - told[1])).apply();
        k.real(w, h);
    }

    private int[] told(int id) {
        Bundle o = manager.getAppWidgetOptions(id);
        boolean wide = c.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        int w = o.getInt(wide ? AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH : AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), h = o.getInt(wide ? AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT : AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
        android.util.DisplayMetrics m = c.getResources().getDisplayMetrics();
        if (w <= 0 || h <= 0) {
            AppWidgetProviderInfo i = manager.getAppWidgetInfo(id);       // the home screen didn't say yet
            return new int[]{i == null ? Math.round(250 * m.density) : i.minWidth, i == null ? Math.round(110 * m.density) : i.minHeight, wide ? 1 : 0};
        }
        // not bigger than the screen, which is about as much as Android takes
        return new int[]{Math.min(Math.round(w * m.density), m.widthPixels), Math.min(Math.round(h * m.density), m.heightPixels), wide ? 1 : 0};
    }

    // ---- when they update

    private boolean isWallpaper() {
        WallpaperInfo i = WallpaperManager.getInstance(c).getWallpaperInfo();
        return i != null && i.getPackageName().equals(c.getPackageName());
    }

    private boolean wantsLive() { for (Widget w : widgets.values()) if (w.live && w.moves()) return true; return false; }

    /** Whether anybody could see a widget. */
    boolean awake() { return on; }
    /** Whether live widgets update once a second now. */
    private boolean ticks() { return on && (service != null || desk.seen()); }
    boolean tapped(int id) { return tapped == id && SystemClock.uptimeMillis() - tappedAt < 3000; }
    /** Whether a skin may do things by itself now. */
    boolean runs(Widget w) { return on && (w.live && ticks() || tapped(w.id) || busy > 0 || SystemClock.uptimeMillis() < until); }

    /** Sees to the alarm and the service. */
    void keep() {
        on = c.getSystemService(PowerManager.class).isInteractive();
        if (widgets.isEmpty()) {
            c.getSystemService(AlarmManager.class).cancel(alarm());
            main.removeCallbacks(tick);
            if (service != null) service.stop();
            return;
        }
        alarmNext();
        boolean live = wantsLive();
        if (live && !watching) {
            watching = true;
            IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
            f.addAction(Intent.ACTION_SCREEN_OFF);
            c.registerReceiver(new BroadcastReceiver() { @Override public void onReceive(Context x, Intent i) { screen(Intent.ACTION_SCREEN_ON.equals(i.getAction())); } }, f);
        }
        // the wallpaper keeps the app running by itself
        boolean need = live && !isWallpaper();
        if (need && service == null) {
            try { c.startForegroundService(new Intent(c, WidgetService.class)); }
            catch (IllegalStateException | SecurityException e) { desk.log.debug("", "Widgets: once a minute for now, Android didn't let Drizzle keep running"); }
        } else if (!need && service != null) service.stop();
        wake();
    }

    void service(WidgetService s) { service = s; if (!started) start(); else wake(); }

    void screen(boolean on) {
        this.on = on;
        if (on) { start(); update(true); }
        wake();
    }

    /** Goes on with once a second, or stops it. */
    void wake() {
        main.removeCallbacks(tick);
        if (!started || !on) return;
        for (Widget w : widgets.values()) w.rouse();
        if (ticks() && wantsLive()) main.post(tick);
    }

    private void tick() {
        if (!ticks()) return;
        update(false);
        // just after the clock's second changes, so a clock never skips one
        main.removeCallbacks(tick);
        main.postDelayed(tick, 1005 - System.currentTimeMillis() % 1000);
    }

    private void update(boolean all) {
        desk.phone.sample();
        for (Widget w : new ArrayList<>(widgets.values())) if (all || w.live) w.update();
    }

    /** Until when also widgets that rest between the minutes go on: some seconds after the last thing that happened. */
    private long until;

    /** At each full minute. A skin that was just loaded has no speeds and loads yet, so it gets a second round. */
    void minute(Runnable done) {
        start();
        boolean fresh = SystemClock.uptimeMillis() - startedAt < 5000;
        if (on && !widgets.isEmpty()) {
            until = SystemClock.uptimeMillis() + 3000;
            for (Widget w : new ArrayList<>(widgets.values())) { w.look(); w.rouse(); }
            update(true);
            if (fresh) main.postDelayed(() -> update(true), 1100);
        }
        // skins that get something from the web have some seconds for it
        if (busy == 0 && !fresh) { done.run(); return; }
        Runnable[] once = {done};
        Runnable end = () -> { if (once[0] != null) { once[0].run(); once[0] = null; } };
        whenDone = end;
        main.postDelayed(end, busy > 0 ? 9000 : 1500);
    }

    /** Something from the web came. What the skin does next, like getting a second page, doesn't wait for the next minute. */
    void done() {
        busy--;
        until = SystemClock.uptimeMillis() + 3000;
        main.postDelayed(() -> { for (Widget w : new ArrayList<>(widgets.values())) if (!(w.live && ticks())) w.updateNow(); if (busy == 0 && whenDone != null) { main.postDelayed(whenDone, 200); whenDone = null; } }, 300);
    }

    private PendingIntent alarm() { return PendingIntent.getBroadcast(c, 0, new Intent(c, WidgetProvider.class).setAction(WidgetProvider.MINUTE).addFlags(Intent.FLAG_RECEIVER_FOREGROUND), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE); }

    private void alarmNext() {
        AlarmManager a = c.getSystemService(AlarmManager.class);
        long next = System.currentTimeMillis() / 60000 * 60000 + 60050;
        if (Build.VERSION.SDK_INT >= 31 && !a.canScheduleExactAlarms()) a.set(AlarmManager.RTC, next, alarm()); else a.setExact(AlarmManager.RTC, next, alarm());
    }

    /** area: where on the screen what was tapped is. x is less than 0 when it was no place where a tap does something. */
    void tap(int id, int x, int y, android.graphics.Rect area) {
        Widget w = get(id);
        if (w == null || x < -1) return;        // a part of the widget that 1.0.179 made to tap. It is there until the widget is drawn again, and no measure of the widget
        if (area != null && area.width() > 0 && area.height() > 0) {
            int[] at = w.tapped(x, y, area.width(), area.height());
            x = at[0];
            y = at[1];
        }
        if (x < 0) return;
        tapped = id;
        tappedAt = SystemClock.uptimeMillis();
        on = true;
        w.rouse();
        w.tap(x, y);
        // what the tap did, like the next song, may take a moment to show
        for (int ms : new int[]{300, 1000, 2000}) main.postDelayed(() -> { desk.phone.sample(); w.updateNow(); }, ms);
        // other widgets may show the same
        main.postDelayed(rest, 1100);
    }
}
