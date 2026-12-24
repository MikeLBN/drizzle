// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.provider.Settings;
import android.service.dreams.DreamService;

import app.drizzle.App;

/** The skins as a screensaver: for TVs, most of which have no live wallpapers, and for a phone on its charger. */
public final class Saver extends DreamService {
    private Desktop desk;
    private DeskView view;

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        desk = ((App) getApplication()).desktop();
        view = new DeskView(this, desk, new DeskView.Menu() {
            @Override public void open(Desktop.Placed p) {}
            @Override public void moving(boolean on) {}
        });
        setContentView(view);
    }

    @Override public void onDreamingStarted() { super.onDreamingStarted(); desk.show(view); view.invalidate(); }
    @Override public void onDreamingStopped() { desk.gone(view); super.onDreamingStopped(); }

    /** Only the user can pick a screensaver, so this opens the place where it's picked. */
    static void set(Activity a, Desktop desk) {
        Intent page = new Intent(Settings.ACTION_DREAM_SETTINGS);
        if (!a.getPackageManager().hasSystemFeature("android.software.leanback")) { if (!desk.open(page)) desk.open(new Intent(Settings.ACTION_SETTINGS)); return; }
        new AlertDialog.Builder(a).setTitle("Screensaver").setMessage("In the TV's settings, look for Screen saver and pick Drizzle.\n\nMany Google TVs hide that choice. There it can be set from a computer with adb:\n\nadb shell settings put secure screensaver_components app.drizzle/.ui.Saver")
                .setPositiveButton("Open settings", (d, w) -> { if (!desk.open(page)) desk.open(new Intent(Settings.ACTION_SETTINGS)); }).setNegativeButton("Close", null).show();
    }
}
