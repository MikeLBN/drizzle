// Drizzle, GPL v2.
package app.drizzle;

import android.content.res.Configuration;

import app.drizzle.ui.Desktop;
import app.drizzle.ui.Widgets;

/** Only here so that everything in the process shares one desktop. */
public final class App extends android.app.Application {
    private Desktop desktop;

    @Override public void onCreate() {
        super.onCreate();
        app.drizzle.ui.Crash.watch(this);
        // whatever started the app, the widgets go on with it
        if (Widgets.any(this)) new android.os.Handler(getMainLooper()).post(() -> widgets().start());
    }

    public Desktop desktop() {
        if (desktop == null) desktop = new Desktop(this);
        desktop.ready();
        return desktop;
    }

    /** The widgets, without loading the skins on the wallpaper. */
    public Widgets widgets() {
        if (desktop == null) desktop = new Desktop(this, false);
        return desktop.widgets;
    }

    @Override public void onConfigurationChanged(Configuration k) { super.onConfigurationChanged(k); if (desktop != null) desktop.widgets.turned(); }
}
