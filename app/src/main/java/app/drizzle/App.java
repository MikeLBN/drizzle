// Drizzle, GPL v2.
package app.drizzle;

/** Only here so that everything in the process shares one desktop. */
public final class App extends android.app.Application {
    private app.drizzle.ui.Desktop desktop;

    @Override public void onCreate() { super.onCreate(); app.drizzle.ui.Crash.watch(this); }

    public app.drizzle.ui.Desktop desktop() {
        if (desktop == null) desktop = new app.drizzle.ui.Desktop(this);
        return desktop;
    }
}
