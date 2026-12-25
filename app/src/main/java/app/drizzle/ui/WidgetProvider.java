// Drizzle, GPL v2.
package app.drizzle.ui;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import java.util.List;

import app.drizzle.App;

/** What Android and the home screen tell about the widgets. */
public final class WidgetProvider extends AppWidgetProvider {
    static final String TAP = "app.drizzle.TAP", MINUTE = "app.drizzle.MINUTE";

    private static Widgets widgets(Context c) { return ((App) c.getApplicationContext()).widgets(); }

    @Override public void onReceive(Context c, Intent i) {
        String what = i.getAction() == null ? "" : i.getAction();
        if (what.equals(TAP) && i.getData() != null) {
            List<String> p = i.getData().getPathSegments();
            widgets(c).tap(Integer.parseInt(p.get(0)), Integer.parseInt(p.get(1)), Integer.parseInt(p.get(2)), i.getSourceBounds());
        } else if (what.equals(MINUTE)) {
            PendingResult r = goAsync();
            widgets(c).minute(() -> { if (r != null) r.finish(); });
        } else if (what.startsWith("android.appwidget.")) super.onReceive(c, i);
        else if (Widgets.any(c)) widgets(c).start();        // the phone or an update of the app started, or the clock was set
    }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { widgets(c).again(ids); }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { widgets(c).again(id); }
    @Override public void onDeleted(Context c, int[] ids) { widgets(c).gone(ids); }
    @Override public void onRestored(Context c, int[] old, int[] now) { widgets(c).restored(old, now); }
}
