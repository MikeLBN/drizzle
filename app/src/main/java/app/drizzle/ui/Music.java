// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;

import app.drizzle.phone.AndroidMusic;

/** The way to Android's permission to see what is playing, which it hides well. */
final class Music {
    private Music() {}

    static void ask(Activity a, String skin, Runnable done) {
        Ui.box(a, "Show what is playing?").setView(Ui.pad(a, Ui.words(a, skin + " shows the title, artist and cover from any music app. Android gives them only to apps with notification access. Drizzle doesn't read your notifications.")))
                .setPositiveButton("Allow", (d, w) -> go(a)).setNegativeButton("Not now", null).setOnDismissListener(d -> done.run()).show();
    }

    /** Opens Android's page. When the person comes back without it, they hear once what may be in the way. */
    static void go(Activity a) {
        Desktop.of(a).root.prefs.edit().putInt("music", 1).apply();
        AndroidMusic.ask(a);
    }

    /** From Android 13 on the switch is locked for apps that aren't from a store. */
    static void blocked(Activity a, Runnable done) {
        Ui.box(a, "Did Android block it?").setView(Ui.pad(a, Ui.words(a, "Android locks this switch for apps from outside the Play Store. To unlock it, open App info, tap ⋮ and then Allow restricted settings. After that, allow it again.")))
                .setPositiveButton("App info", (d, w) -> {
                    Desktop.of(a).root.prefs.edit().putInt("music", 0).apply();       // asks again on the way back
                    try { a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName()))); } catch (RuntimeException e) { Ui.say(a, "This device has no setting for that"); }
                }).setNegativeButton("Close", null).setOnDismissListener(d -> done.run()).show();
    }
}
