// Drizzle, GPL v2.
package app.drizzle;

import android.app.Activity;
import android.content.res.Configuration;
import android.os.Bundle;

import app.drizzle.ui.Desktop;
import app.drizzle.ui.MessageActivity;
import app.drizzle.ui.Widgets;

/** Only here so that everything in the process shares one desktop. */
public final class App extends android.app.Application {
    private Desktop desktop;

    @Override public void onCreate() {
        super.onCreate();
        app.drizzle.ui.Crash.watch(this);
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            private void count(Activity a, int n) { if (!(a instanceof MessageActivity)) MessageActivity.pages += n; }
            @Override public void onActivityStarted(Activity a) { count(a, 1); }
            @Override public void onActivityStopped(Activity a) { count(a, -1); }
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityResumed(Activity a) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {}
        });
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
