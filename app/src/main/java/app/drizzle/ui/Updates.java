// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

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

    /** The button: shows at once what it does, and every step until Android takes over. */
    void go() { box = new Box(); if (found != null) offer(); else check(true); }

    // ---- the window

    private Box box;

    /** Says what is going on, with a bar while something is, and at most two buttons. */
    private final class Box {
        final TextView words = Ui.words(a, "");
        final ProgressBar bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        final AlertDialog d;
        volatile boolean closed;
        Box() {
            LinearLayout l = Ui.column(a);
            l.addView(words);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.topMargin = Ui.dp(a, 14);
            bar.setMax(1000);
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
            bar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
            l.addView(bar, p);
            d = Ui.box(a, "Update").setView(Ui.pad(a, l)).setPositiveButton("OK", null).setNegativeButton("Close", null).create();
            d.setOnDismissListener(x -> { closed = true; if (box == this) { box = null; Updater.ended = null; } });
            d.show();
        }
        /** done: how far of 1000, -1 for a bar that only moves, -2 for none. */
        void say(String s, int done, String yes, Runnable r) {
            if (closed) return;
            words.setText(s);
            bar.setVisibility(done == -2 ? View.GONE : View.VISIBLE);
            bar.setIndeterminate(done == -1);
            if (done >= 0) bar.setProgress(done);
            Button b = d.getButton(AlertDialog.BUTTON_POSITIVE);
            b.setVisibility(yes == null ? View.GONE : View.VISIBLE);
            b.setText(yes);
            b.setOnClickListener(v -> r.run());
            d.getButton(AlertDialog.BUTTON_NEGATIVE).setText(done == -2 ? "Close" : "Cancel");
        }
    }

    private static String mega(long bytes) { return String.format(java.util.Locale.getDefault(), "%.1f", bytes / 1e6); }

    private void failed(Throwable e, Runnable again) {
        String why = e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException ? "Can't reach GitHub. Is the phone online?" : e instanceof java.net.SocketTimeoutException ? "GitHub didn't answer in time" : e.getMessage() == null ? "Can't reach GitHub" : e.getMessage();
        desk.log.warning("", "Update: " + why + (e.getClass() == IOException.class ? "" : " (" + e + ")"));
        if (box != null) box.say(why, -2, "Try again", again);
    }

    private void offer() {
        box.say("Drizzle " + found.version + " is out" + (found.size > 0 ? ", " + mega(found.size) + " MB" : "") + ". You have " + BuildConfig.VERSION_NAME + ".", -2, "Install", this::install);
        Button b = box.d.getButton(AlertDialog.BUTTON_POSITIVE);
        if (Ui.tv(a)) b.requestFocus();
    }

    private void install() {
        Updater.Release r = found;
        String token = Updater.token(desk.prefs);
        Box own = box;
        own.say("Downloading Drizzle " + r.version, 0, null, null);
        Updater.ended = why -> a.runOnUiThread(() -> { if (why.isEmpty()) { if (box != null) offer(); } else failed(new IOException(why), this::install); });
        long[] shown = {0};
        work(() -> Updater.install(a, r, token, n -> {
            if (own.closed) throw new IOException("Canceled");
            boolean all = r.size > 0 && n >= r.size;
            if (!all && n - shown[0] < 100_000) return;
            shown[0] = n;
            a.runOnUiThread(() -> { if (all) own.say("Checking the download", -1, null, null); else own.say("Downloading Drizzle " + r.version + "\n" + mega(n) + (r.size > 0 ? " of " + mega(r.size) : "") + " MB", r.size > 0 ? (int) (1000 * n / r.size) : -1, null, null); });
        }), () -> own.say("Android asks you now whether to install it. Drizzle closes for a moment, then the new version is there.", -1, null, null), e -> { if (!own.closed) failed(e, this::install); });
    }

    private void check(boolean asked) {
        String token = Updater.token(desk.prefs);
        Updater.Release[] r = {null};
        if (asked) box.say("Asking GitHub for the newest version", -1, null, null);
        work(() -> {
            try { r[0] = Updater.latest(token); } catch (Updater.NeedsToken e) { /* below */ }
            // a private repository looks to a stranger as if it weren't there
            android.content.SharedPreferences.Editor e = desk.prefs.edit().putLong("checked", System.currentTimeMillis()).putBoolean("needsToken", r[0] == null || !r[0].open);
            if (r[0] != null && r[0].open) e.remove("token");       // it isn't needed anymore
            e.apply();
        }, () -> {
            if (r[0] == null) { changed.run(); if (box != null) { box.d.dismiss(); token(); } return; }
            found = r[0].number > BuildConfig.VERSION_CODE ? r[0] : null;
            desk.log.notice("", found == null ? "Update: " + BuildConfig.VERSION_NAME + " is the newest version" : "Update: " + found.version + " is out");
            changed.run();
            if (box == null) return;
            if (found != null) offer(); else box.say("Drizzle " + BuildConfig.VERSION_NAME + " is the newest version.", -2, null, null);
        }, e -> { if (asked) failed(e, () -> check(true)); });
    }

    void token() {
        EditText e = Ui.field(a, "github_pat_…");
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout f = Ui.column(a);
        f.addView(Ui.words(a, "The repository is private, so updates need a read-only GitHub token once:\n\n1. GitHub: Settings > Developer settings > Personal access tokens > Fine-grained tokens > Generate new token\n2. Repository access: Only select repositories > drizzle\n3. Permissions: Contents > Read-only\n4. Generate token, copy it and paste it here\n"));
        f.addView(e);
        AlertDialog.Builder b = Ui.box(a, "GitHub token").setView(Ui.pad(a, f))
                .setPositiveButton("Save", (d, w) -> {
                    String v = e.getText().toString().trim();
                    if (v.isEmpty()) return;
                    try { Updater.setToken(desk.prefs, v); changed.run(); box = new Box(); check(true); } catch (IOException x) { Ui.say(a, Ui.why(x)); }
                }).setNegativeButton("Cancel", null);
        if (hasToken()) b.setNeutralButton("Remove", (d, w) -> { desk.prefs.edit().remove("token").apply(); changed.run(); });
        else b.setNeutralButton("Open GitHub", (d, w) -> desk.open(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/settings/personal-access-tokens/new"))));
        b.show();
    }

    private interface Work { void run() throws IOException; }

    private void work(Work w, Runnable done, java.util.function.Consumer<Throwable> failed) {
        new Thread(() -> {
            Throwable e = null;
            try { w.run(); } catch (IOException | RuntimeException x) { e = x; }
            Throwable why = e;
            a.runOnUiThread(() -> { if (a.isDestroyed()) return; if (why == null) done.run(); else failed.accept(why); });
        }).start();
    }
}
