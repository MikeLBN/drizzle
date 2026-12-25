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
import android.view.WindowInsets;

import java.util.List;

/** A widget in its real size, where its skins are added, moved and sized like those on the wallpaper. */
public final class WidgetActivity extends MainActivity {
    /** Asks the home screen for a new one. Its page opens once it's there. */
    static void add(Activity a) {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        a.getSystemService(AppWidgetManager.class).requestPinAppWidget(new ComponentName(a, WidgetProvider.class), null, PendingIntent.getActivity(a, 0, new Intent(a, WidgetActivity.class), flags));
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!desk.isWidget()) { finish(); return; }       // it was removed
        // it stays there however this page is left
        setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, ((Widget) desk).id));
        // the widget has another size when the phone is turned, and the home screen most likely doesn't turn
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LOCKED);
    }

    @Override void buttons() {
        button("Skins", () -> startActivity(desk.page(SkinsActivity.class)));
        button("Layouts", this::layouts);
        button("Background", this::background);
        button("Updates", this::updates);
        button("Done", this::finish);
    }

    @Override void insets(WindowInsets i) {
        view.above = i.getSystemWindowInsetTop() + dp(20);
        view.below = i.getSystemWindowInsetBottom() + dp(76);
        view.size();
    }

    @Override protected void onResume() {
        if (desk.isWidget()) { ((Widget) desk).fit(); ((Widget) desk).front = this; }
        super.onResume();
    }

    @Override protected void onPause() { if (desk.isWidget()) ((Widget) desk).front = null; super.onPause(); }

    private void updates() {
        if (!desk.isWidget()) return;
        Widget w = (Widget) desk;
        Ui.choose(this, "Updates", List.of("Live\nOnce a second", "Once a minute\nUses less battery"), w.live ? 0 : 1, i -> w.live(i == 0));
    }
}
