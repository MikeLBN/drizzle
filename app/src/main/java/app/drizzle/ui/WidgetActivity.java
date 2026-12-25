// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import app.drizzle.App;
import app.drizzle.engine.Files;
import app.drizzle.engine.Skin;

/** Which skin a widget shows, picked from a list with their pictures, and how often it updates. */
public final class WidgetActivity extends Activity {
    private Desktop desk;
    private Widget widget;
    private boolean live = true;
    private TextView everySecond, everyMinute;
    private ListView list;
    /** Id, file, name and the line under it. */
    private final List<String[]> skins = new ArrayList<>();

    static Intent of(Context c, int id) { return new Intent(c, WidgetActivity.class).setData(Uri.parse("drizzle://widget/" + id)).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id); }

    /** Asks the home screen for a new one. Its page opens once it's there. */
    static void add(Activity a) {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        a.getSystemService(AppWidgetManager.class).requestPinAppWidget(new ComponentName(a, WidgetProvider.class), null, PendingIntent.getActivity(a, 0, new Intent(a, WidgetActivity.class), flags));
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
        setResult(RESULT_CANCELED, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id));
        desk = ((App) getApplication()).desktop();
        widget = desk.widgets.get(id);
        if (widget == null) { finish(); return; }
        live = widget.live;
        LinearLayout all = Ui.column(this), bar = Ui.row(this), pace = Ui.row(this);
        all.setBackgroundColor(Ui.PANEL);
        bar.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 4));
        bar.addView(Ui.text(this, "Widget", 20, Ui.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(Ui.button(this, widget.config.isEmpty() ? "Cancel" : "Done", this::finish));
        all.addView(bar);
        everySecond = Ui.button(this, "", () -> pace(true));
        everyMinute = Ui.button(this, "", () -> pace(false));
        pace.setPadding(Ui.dp(this, 12), Ui.dp(this, 2), Ui.dp(this, 12), Ui.dp(this, 8));
        pace.addView(everySecond, Ui.gap(this, -2, -2, 0, 2));
        pace.addView(everyMinute, Ui.gap(this, -2, -2, 0, 2));
        all.addView(pace);
        for (Map.Entry<String, List<String>> e : desk.all().entrySet()) for (String f : e.getValue()) {
            String config = Desktop.config(e.getKey()), folder = Desktop.folder(e.getKey());
            int i = config.lastIndexOf('\\');
            String about = (i < 0 ? "" : config.substring(0, i)) + (folder.isEmpty() ? "" : (i < 0 ? "" : ", ") + new java.io.File(folder).getName());
            skins.add(new String[]{e.getKey(), f, config.substring(i + 1) + (e.getValue().size() > 1 ? ", " + f.replaceFirst("(?i)\\.ini$", "") : ""), about});
        }
        list = new ListView(this);
        list.setDivider(null);
        list.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), Ui.dp(this, 24));
        list.setClipToPadding(false);
        list.setAdapter(new Rows());
        list.setOnItemClickListener((g, v, i, x) -> choose(skins.get(i)));
        all.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        Ui.clear(all);
        setContentView(all);
        for (int i = 0; i < skins.size(); i++) if (is(skins.get(i))) list.setSelection(Math.max(0, i - 1));
        showPace();
    }

    private boolean is(String[] s) { return !widget.config.isEmpty() && s[0].equalsIgnoreCase(Desktop.id(widget.config, widget.folder)) && s[1].equalsIgnoreCase(widget.file); }

    private void showPace() {
        everySecond.setText((live ? "● " : "") + "Live");
        everyMinute.setText((live ? "" : "● ") + "Once a minute");
    }
    private void pace(boolean live) { this.live = live; showPace(); if (!widget.config.isEmpty()) desk.widgets.live(widget, live); }

    private void choose(String[] s) {
        widget.live = live;
        desk.widgets.set(widget, s[0], s[1]);
        setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget.id));
        finish();
    }

    @Override protected void onDestroy() { main.removeCallbacksAndMessages(null); super.onDestroy(); }

    // ---- the list

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, Bitmap> pictures = new HashMap<>();
    private final Deque<String[]> todo = new ArrayDeque<>();
    private boolean drawing;

    private static String key(String[] s) { return s[0] + "\\" + s[1]; }

    /** One skin after the other, those asked for last first, so that scrolling goes on. */
    private void draw() {
        String[] s = todo.pollFirst();
        drawing = s != null;
        if (s == null) return;
        if (!pictures.containsKey(key(s))) {
            pictures.put(key(s), picture(s));
            for (int i = 0; i < list.getChildCount(); i++) { ImageView v = (ImageView) ((ViewGroup) list.getChildAt(i)).getChildAt(0); if (key(s).equals(v.getTag())) v.setImageBitmap(pictures.get(key(s))); }
        }
        main.postDelayed(this::draw, 16);
    }

    /** What the skin looks like now: the one that runs, or one only loaded for this. Null when it can't be drawn. */
    private Bitmap picture(String[] s) {
        Skin k = null, own = null;
        Desktop.Placed p = desk.find(s[0]);
        if (p != null && p.file.equalsIgnoreCase(s[1])) k = p.skin;
        for (Widget w : desk.widgets.all()) if (k == null && w.skin != null && Desktop.id(w.config, w.folder).equalsIgnoreCase(s[0]) && w.file.equalsIgnoreCase(s[1])) k = w.skin;
        try {
            Files in = desk.files(Desktop.folder(s[0]));
            if (k == null) { if (in == null) return null; desk.phone.sample(); k = own = Skin.still(new Still(desk), in, Desktop.config(s[0]), s[1]); }
            if (k.width <= 0 || k.height <= 0) return null;
            float scale = Math.min(Ui.dp(this, 2), Math.min(Ui.dp(this, 132) / (float) k.width, Ui.dp(this, 84) / (float) k.height));
            Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(k.width * scale)), Math.max(1, Math.round(k.height * scale)), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.scale(scale, scale);
            k.draw(c);
            return b;
        } catch (IOException | RuntimeException e) { return null; }
        finally { if (own != null) own.close(); }
    }

    private final class Rows extends BaseAdapter {
        @Override public int getCount() { return skins.size(); }
        @Override public Object getItem(int i) { return skins.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View old, ViewGroup g) {
            WidgetActivity a = WidgetActivity.this;
            LinearLayout r = (LinearLayout) old;
            if (r == null) {
                r = Ui.row(a);
                r.setPadding(Ui.dp(a, 10), Ui.dp(a, 6), Ui.dp(a, 10), Ui.dp(a, 6));
                ImageView p = new ImageView(a);
                p.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                GradientDrawable box = new GradientDrawable();
                box.setColor(0xFF283040);
                box.setCornerRadius(Ui.dp(a, 8));
                p.setBackground(box);
                int gap = Ui.dp(a, 6);
                p.setPadding(gap, gap, gap, gap);
                r.addView(p, new LinearLayout.LayoutParams(Ui.dp(a, 144), Ui.dp(a, 96)));
                LinearLayout t = Ui.column(a);
                t.setPadding(Ui.dp(a, 14), 0, 0, 0);
                t.addView(Ui.text(a, "", 16, Ui.TEXT));
                TextView about = Ui.text(a, "", 13, Ui.FAINT);
                about.setMaxLines(2);
                about.setEllipsize(TextUtils.TruncateAt.END);
                t.addView(about);
                r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            }
            String[] s = skins.get(i);
            ImageView p = (ImageView) r.getChildAt(0);
            p.setTag(key(s));
            p.setImageBitmap(pictures.get(key(s)));
            if (!pictures.containsKey(key(s))) { todo.addFirst(s); if (!drawing) { drawing = true; main.post(a::draw); } }
            LinearLayout t = (LinearLayout) r.getChildAt(1);
            TextView name = (TextView) t.getChildAt(0);
            name.setText(s[2]);
            name.setTextColor(is(s) ? Ui.ACCENT : Ui.TEXT);
            ((TextView) t.getChildAt(1)).setText(s[3]);
            return r;
        }
    }
}
