// Drizzle, GPL v2.
package drizzle.host;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.FrameLayout;

/** One widget of Drizzle's, laid out in one size and shown at another. */
public final class Host extends Activity {
    private AppWidgetHost host;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        host = new AppWidgetHost(this, 1);
        show(getIntent());
    }
    @Override protected void onNewIntent(Intent i) { if (i.hasExtra("w")) show(i); }
    @Override protected void onStart() { super.onStart(); host.startListening(); }
    @Override protected void onStop() { host.stopListening(); super.onStop(); }

    private void show(Intent i) {
        int w = i.getIntExtra("w", 1142), h = i.getIntExtra("h", 1285), id = getPreferences(0).getInt("id", 0);
        AppWidgetManager m = AppWidgetManager.getInstance(this);
        if (id == 0) {
            id = host.allocateAppWidgetId();
            if (!m.bindAppWidgetIdIfAllowed(id, new ComponentName("app.drizzle", "app.drizzle.ui.WidgetProvider"))) throw new IllegalStateException("not allowed to have widgets");
            getPreferences(0).edit().putInt("id", id).commit();
        }
        AppWidgetProviderInfo info = m.getAppWidgetInfo(id);
        AppWidgetHostView v = host.createView(this, id, info);
        v.setPadding(0, 0, 0, 0);
        float dp = getResources().getDisplayMetrics().density;
        Bundle o = new Bundle();
        for (String s : new String[]{AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH}) o.putInt(s, Math.round(w / dp));
        for (String s : new String[]{AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT}) o.putInt(s, Math.round(h / dp));
        v.updateAppWidgetOptions(o);
        FrameLayout all = new FrameLayout(this);
        all.setClipChildren(false);
        all.addView(v, new FrameLayout.LayoutParams(w, h));
        v.setPivotX(0);
        v.setPivotY(0);
        v.setScaleX(i.getFloatExtra("scale", 1));
        v.setScaleY(i.getFloatExtra("scale", 1));
        v.setTranslationX(i.getIntExtra("x", 0));
        v.setTranslationY(i.getIntExtra("y", 0));
        setContentView(all);
    }
}
