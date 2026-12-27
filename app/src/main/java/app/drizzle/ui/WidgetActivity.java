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
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

import app.drizzle.R;

/** A widget in its real size, where its skins are added, moved and sized like those on the wallpaper. */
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
        if (all != null && b == null) desk.widgets.real(((Widget) desk).id, all.width(), all.height());
        // it stays there however this page is left
        setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, ((Widget) desk).id));
        // the widget has another size when the phone is turned, and the home screen most likely doesn't turn
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LOCKED);
    }

    private static final java.util.Set<WidgetActivity> OPEN = new java.util.LinkedHashSet<>();
    @Override protected void onDestroy() { OPEN.remove(this); super.onDestroy(); }

    /** The wallpaper shows between the top and the buttons. */
    @Override void show(LinearLayout page) {
        Ui.whole(this);
        View top = page.getChildAt(0), bottom = page.getChildAt(page.getChildCount() - 1);
        int t = top.getPaddingTop(), b = bottom.getPaddingBottom();
        page.setOnApplyWindowInsetsListener((v, i) -> {
            top.setPadding(top.getPaddingLeft(), t + i.getSystemWindowInsetTop(), top.getPaddingRight(), top.getPaddingBottom());
            bottom.setPadding(0, 0, 0, b + i.getSystemWindowInsetBottom());
            page.setPadding(i.getSystemWindowInsetLeft(), 0, i.getSystemWindowInsetRight(), 0);
            return i;
        });
        setContentView(page);
    }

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
        below = l;
        return Ui.bar(this, "Widget", "", true, pace, saves());
    }

    /** The widget's size, and the skin that was touched last: its own size, where it is and how much bigger it shows. All in the pixels that skins have. */
    private TextView size, about;
    @Override public void changed() {
        super.changed();
        if (size == null || !desk.isWidget()) return;
        size.setText(desk.width + " × " + desk.height);
        Desktop.Placed p = view.chosen();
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
    }

    private void updates() { if (desk.isWidget()) pace(this, (Widget) desk, this::name); }

    static void pace(Activity a, Widget w, Runnable then) {
        Ui.choose(a, "Updates", Widget.PACES, w.live ? 0 : 1, i -> { w.live(i == 0); then.run(); });
    }
}
