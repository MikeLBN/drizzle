// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.io.IOException;

import app.drizzle.BuildConfig;
import app.drizzle.phone.Updater;

/** Looks for a new release once a day or when asked, and installs it only after a tap. */
final class Updates {
    /** The new release, once one was found. */
    static Updater.Release found;

    private final Activity a;
    private final Desktop desk;
    private final Runnable changed;

    Updates(Activity a, Desktop desk, Runnable changed) { this.a = a; this.desk = desk; this.changed = changed; }

    boolean hasToken() { return !Updater.token(desk.prefs).isEmpty(); }
    long checked() { return desk.prefs.getLong("checked", 0); }

    /** Whether GitHub didn't show the repository without one the last time. */
    boolean needsToken() { return desk.prefs.getBoolean("needsToken", false); }

    void daily() { if (System.currentTimeMillis() - checked() > 24 * 3600_000L) check(false); }

    /** The button: installs what was found, else looks for something new. */
    void go() { if (found != null) install(); else check(true); }

    private void install() {
        Updater.Release r = found;
        String token = Updater.token(desk.prefs);
        Ui.sure(a, "Install Drizzle " + r.version + "?", "Install", () -> { Ui.say(a, "Downloading"); work(() -> Updater.install(a, r, token), true, () -> { }); });
    }

    private void check(boolean asked) {
        String token = Updater.token(desk.prefs);
        Updater.Release[] r = {null};
        work(() -> {
            try { r[0] = Updater.latest(token); } catch (Updater.NeedsToken e) { /* below */ }
            // a private repository looks to a stranger as if it weren't there
            android.content.SharedPreferences.Editor e = desk.prefs.edit().putLong("checked", System.currentTimeMillis()).putBoolean("needsToken", r[0] == null || !r[0].open);
            if (r[0] != null && r[0].open) e.remove("token");       // it isn't needed anymore
            e.apply();
        }, asked, () -> {
            if (r[0] == null) { changed.run(); if (asked) token(); return; }
            found = r[0].number > BuildConfig.VERSION_CODE ? r[0] : null;
            changed.run();
            if (asked) { if (found != null) install(); else Ui.say(a, "Up to date"); }
        });
    }

    void token() {
        EditText e = new EditText(a);
        e.setHint("github_pat_…");
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout f = Ui.column(a);
        f.setPadding(Ui.dp(a, 22), Ui.dp(a, 10), Ui.dp(a, 22), 0);
        f.addView(Ui.text(a, "The repository is private, so updates need a read-only GitHub token once:\n\n1. GitHub: Settings > Developer settings > Personal access tokens > Fine-grained tokens > Generate new token\n2. Repository access: Only select repositories > drizzle\n3. Permissions: Contents > Read-only\n4. Generate token, copy it and paste it here", 14, Ui.TEXT));
        f.addView(e);
        ScrollView s = new ScrollView(a);
        s.addView(f);
        AlertDialog.Builder b = new AlertDialog.Builder(a).setTitle("GitHub token").setView(s)
                .setPositiveButton("Save", (d, w) -> {
                    String v = e.getText().toString().trim();
                    if (v.isEmpty()) return;
                    try { Updater.setToken(desk.prefs, v); changed.run(); check(true); } catch (IOException x) { Ui.say(a, Ui.why(x)); }
                }).setNegativeButton("Cancel", null);
        if (hasToken()) b.setNeutralButton("Remove", (d, w) -> { desk.prefs.edit().remove("token").apply(); changed.run(); });
        else b.setNeutralButton("Open GitHub", (d, w) -> desk.open(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/settings/personal-access-tokens/new"))));
        b.show();
    }

    private interface Work { void run() throws IOException; }

    private void work(Work w, boolean loud, Runnable done) {
        new Thread(() -> {
            try { w.run(); a.runOnUiThread(() -> { if (!a.isDestroyed()) done.run(); }); }
            catch (IOException | RuntimeException e) { if (loud) a.runOnUiThread(() -> Ui.say(a, e.getMessage() == null ? "Can't reach GitHub" : e.getMessage())); }
        }).start();
    }
}
