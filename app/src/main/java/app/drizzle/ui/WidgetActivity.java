// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import app.drizzle.R;

/** A widget in its real size and place, where its skins are added, moved and sized like those on the wallpaper. */
public final class WidgetActivity extends WallpaperActivity {
    private TextView pace;

    /** Asks the home screen for a new one. Its page opens once it's there. False when it can't be asked. */
    static boolean add(Activity a) { return add(a, null, null); }
    /** With a skin in it, which waits for Save. */
    static boolean add(Activity a, String id, String file) {
        AppWidgetManager m = a.getSystemService(AppWidgetManager.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        return m.isRequestPinAppWidgetSupported() && m.requestPinAppWidget(new ComponentName(a, WidgetProvider.class), null, PendingIntent.getActivity(a, 0, new Intent(a, WidgetActivity.class).putExtra(ADD, id).putExtra(FILE, file), flags));
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!desk.isWidget()) { finish(); return; }       // it was removed
        // one opened before may still be there, and would show up when this one closes
        for (WidgetActivity a : new java.util.ArrayList<>(OPEN)) if (a.desk == desk) a.finish();
        OPEN.add(this);
        if (b == null && getIntent().getBooleanExtra("layouts", false)) getWindow().getDecorView().post(this::layouts);
        android.graphics.Rect all = getIntent().getSourceBounds();        // tapped where all of it does this
        if (all != null && b == null) { desk.widgets.real(((Widget) desk).id, all.width(), all.height()); ((Widget) desk).lies(0, 0, all.left, all.top, all.width(), all.height()); }
        // it stays there however this page is left
        setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, ((Widget) desk).id));
        // the widget has another size when the phone is turned, and the home screen most likely doesn't turn
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LOCKED);
    }

    private static final java.util.Set<WidgetActivity> OPEN = new java.util.LinkedHashSet<>();
    @Override protected void onDestroy() { OPEN.remove(this); super.onDestroy(); }

    // ---- what is where: the wallpaper shows behind the page, so where the widget really is, it has behind it what it has on the home screen

    private FrameLayout all, slot;
    private LinearLayout page;
    /** What the bars have around them without Android's own. */
    private final Map<View, int[]> pads = new HashMap<>();
    private int over, under;
    /** The bars are in the way of the widget. */
    private boolean covered;

    @Override void show(LinearLayout p) {
        Ui.whole(this);
        page = p;
        pads.clear();
        for (View v : new View[]{header, below, tools}) { pads.put(v, new int[]{v.getPaddingTop(), v.getPaddingBottom()}); v.setClickable(true); }
        // the widget is in the slot, or behind everything where it really is
        ViewGroup in = (ViewGroup) stage.getParent();
        int at = in.indexOfChild(stage);
        ViewGroup.LayoutParams like = stage.getLayoutParams();
        in.removeView(stage);
        slot = new FrameLayout(this);
        in.addView(slot, at, like);
        all = new FrameLayout(this);
        all.addView(page);
        all.setOnApplyWindowInsetsListener((v, i) -> {
            over = i.getSystemWindowInsetTop();
            under = i.getSystemWindowInsetBottom();
            all.setPadding(i.getSystemWindowInsetLeft(), 0, i.getSystemWindowInsetRight(), 0);
            arrange();
            return i;
        });
        page.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> { if (b - t != ob - ot || r - l != or - ol) page.post(this::arrange); });
        arrange();
        setContentView(all);
    }

    @Override void arrange() {
        if (page == null || !desk.isWidget()) return;
        float[] place = setting() ? null : ((Widget) desk).spot();
        ViewGroup to = place == null ? slot : all;
        if (stage.getParent() != to) {
            if (stage.getParent() != null) ((ViewGroup) stage.getParent()).removeView(stage);
            to.addView(stage, 0, new FrameLayout.LayoutParams(-1, -1));
        }
        covered = place != null && !order(place);
        if (place == null) order(null);
        hide.setVisibility(covered ? View.VISIBLE : View.GONE);
        if (!covered) page.setVisibility(View.VISIBLE);
        view.place(place);
        stage.post(view::size);
        changed();
    }

    /** Puts the bars above and below the widget, or all of them where it isn't. False if they are in its way in any case. */
    private boolean order(float[] place) {
        int high = page.getHeight();
        List<View> l = List.of(header, slot, below, tools);
        boolean wide = tools.getParent() != page, fits = true;
        if (place != null && high > 0) {
            int[] at = new int[2];
            page.getLocationOnScreen(at);
            int left = Math.round(place[0]) - at[0], top = Math.round(place[1]) - at[1], bottom = top + Math.round(desk.height * place[2]), h = own(header), b = own(below), t = own(tools);
            if (wide) fits = top >= over + h + b && left + desk.width * place[2] <= page.getWidth() - tools.getWidth();
            else if (top >= over + h && bottom <= high - under - b - t) fits = true;
            else if (bottom <= high - under - h - b - t) l = List.of(slot, header, below, tools);
            else if (top >= over + h + b + t) l = List.of(header, below, tools, slot);
            else fits = false;
        }
        if (!wide) for (int i = 0; i < l.size(); i++) if (page.getChildAt(i) != l.get(i)) {
            for (View v : l) page.removeView(v);
            for (View v : l) page.addView(v);
            break;
        }
        for (View v : pads.keySet()) {
            int[] own = pads.get(v);
            boolean last = v == tools && l.get(l.size() - 1) != slot;
            v.setPadding(v.getPaddingLeft(), own[0] + (v == header && l.get(0) == header ? over : 0), v.getPaddingRight(), own[1] + (last ? under : 0));
        }
        return fits;
    }
    /** A bar's height without what it leaves free for Android's own. */
    private int own(View v) { int[] p = pads.get(v); return v.getHeight() - (v.getPaddingTop() - p[0]) - (v.getPaddingBottom() - p[1]); }

    private void bare(boolean on) { page.setVisibility(on ? View.INVISIBLE : View.VISIBLE); }
    @Override public void empty() { if (page != null) bare(false); }
    @Override public void moving(boolean on) { if (covered && page.getVisibility() == View.VISIBLE) page.animate().alpha(on ? 0 : 1).setDuration(120); }
    @Override public void onBackPressed() { if (page != null && page.getVisibility() != View.VISIBLE) bare(false); else super.onBackPressed(); }

    @Override LinearLayout header() {
        pace = Ui.withIcon(Ui.button(this, "", this::updates), R.drawable.i_clock);
        name();
        LinearLayout l = Ui.row(this);
        l.setPadding(dp(20), dp(9), dp(20), dp(3));
        l.setBackgroundColor(Ui.BACK);
        l.addView(size = Ui.medium(Ui.text(this, "", 14, Ui.TEXT)));
        about = Ui.text(this, "", 13, Ui.FAINT);
        about.setSingleLine();
        about.setEllipsize(android.text.TextUtils.TruncateAt.START);
        about.setGravity(android.view.Gravity.END);
        about.setPadding(dp(16), 0, 0, 0);
        l.addView(about, new LinearLayout.LayoutParams(0, -2, 1));
        hide = Ui.medium(Ui.text(this, "Hide buttons", 14, Ui.ACCENT));
        hide.setPadding(dp(16), dp(8), 0, dp(8));
        hide.setOnClickListener(v -> { bare(true); say("Tap an empty spot or go back for the buttons"); });
        hide.setVisibility(View.GONE);
        l.addView(hide);
        hint = Ui.text(this, LINE_UP, 13, Ui.FAINT);
        hint.setPadding(dp(20), 0, dp(20), dp(3));
        LinearLayout both = Ui.column(this);
        both.setBackgroundColor(Ui.BACK);
        both.addView(l);
        both.addView(hint);
        below = both;
        return Ui.bar(this, "Widget", "", true, pace, saves());
    }

    /** The widget's size, and the skin that was touched last: its own size, where it is and how much bigger it shows. All in the pixels that skins have. */
    private TextView size, about, hide, hint;
    static final String LINE_UP = "To line it up, tap two opposite corners of it on the home screen";
    @Override public void changed() {
        super.changed();
        if (size == null || !desk.isWidget()) return;
        size.setText(desk.width + " × " + desk.height);
        Desktop.Placed p = view.chosen();
        hint.setVisibility(((Widget) desk).spot() == null && !desk.placed.isEmpty() ? View.VISIBLE : View.GONE);
        about.setText(p == null ? "" : p.config.substring(p.config.lastIndexOf('\\') + 1) + "  " + p.width() + " × " + p.height() + "  at " + Math.round(p.x * desk.width) + ", " + Math.round(p.y * desk.height) + "  " + Math.round(p.zoom) + "%");
    }

    /** Then the home screen shows it. */
    @Override void save() { super.save(); finish(); }
    @Override void leaving(Runnable go) { super.leaving(() -> { if (!isFinishing()) go.run(); }); }

    private void name() { pace.setText(!desk.isWidget() || ((Widget) desk).live ? "Live" : "Once a minute"); }

    @Override protected void onStart() { if (desk.isWidget()) ((Widget) desk).fit(); super.onStart(); name(); }

    @Override protected void onResume() {
        if (desk.isWidget()) ((Widget) desk).fit();
        super.onResume();
        arrange();
    }

    private void updates() { if (desk.isWidget()) pace(this, (Widget) desk, this::name); }

    static void pace(Activity a, Widget w, Runnable then) {
        Ui.choose(a, "Updates", Widget.PACES, w.live ? 0 : 1, i -> { w.live(i == 0); then.run(); });
    }
}
