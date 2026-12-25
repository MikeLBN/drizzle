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
public final class WidgetActivity extends MainActivity {
    private TextView pace;

    /** Asks the home screen for a new one. Its page opens once it's there. False when it can't be asked. */
    static boolean add(Activity a) {
        AppWidgetManager m = a.getSystemService(AppWidgetManager.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        return m.isRequestPinAppWidgetSupported() && m.requestPinAppWidget(new ComponentName(a, WidgetProvider.class), null, PendingIntent.getActivity(a, 0, new Intent(a, WidgetActivity.class), flags));
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!desk.isWidget()) { finish(); return; }       // it was removed
        android.graphics.Rect all = getIntent().getSourceBounds();        // tapped where all of it does this
        if (all != null && b == null) desk.widgets.real(((Widget) desk).id, all.width(), all.height());
        // it stays there however this page is left
        setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, ((Widget) desk).id));
        // the widget has another size when the phone is turned, and the home screen most likely doesn't turn
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LOCKED);
    }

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
        return Ui.bar(this, "Widget", "", true, pace, saves());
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
        Ui.choose(a, "Updates", List.of("Live\nOnce a second", "Once a minute\nUses less battery"), w.live ? 0 : 1, i -> { w.live(i == 0); then.run(); });
    }
}
