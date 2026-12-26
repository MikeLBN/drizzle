// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import app.drizzle.R;

/** The app's places: where it opens, the wallpaper, the widgets and the settings. Below the page, or left of it on a wide screen. */
final class Nav {
    private Nav() {}

    /** Puts a page and the places together and shows them. */
    static LinearLayout with(Activity a, View page) {
        boolean wide = Ui.wide(a);
        LinearLayout all = new LinearLayout(a), nav = new LinearLayout(a);
        all.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        nav.setOrientation(wide ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER);
        nav.setBackgroundColor(Ui.BACK);
        nav.setTag("nav");
        if (wide) nav.setPadding(Ui.dp(a, 6), 0, Ui.dp(a, 6), 0); else nav.setPadding(Ui.dp(a, 12), Ui.dp(a, 6), Ui.dp(a, 12), Ui.dp(a, 6));
        boolean wallpapers = WallpaperActivity.wallpapers(a);
        add(a, nav, wide, R.drawable.i_home, R.drawable.i_home_on, "Home", MainActivity.class);
        add(a, nav, wide, wallpapers ? R.drawable.i_wallpaper : R.drawable.i_screen, wallpapers ? R.drawable.i_wallpaper_on : R.drawable.i_screen_on, wallpapers ? "Wallpaper" : "Screensaver", WallpaperActivity.class);
        if (Widgets.can(a)) add(a, nav, wide, R.drawable.i_widgets, R.drawable.i_widgets_on, "Widgets", WidgetsActivity.class);
        add(a, nav, wide, R.drawable.i_settings, R.drawable.i_settings_on, "Settings", SettingsActivity.class);
        LinearLayout.LayoutParams p = wide ? new LinearLayout.LayoutParams(0, -1, 1) : new LinearLayout.LayoutParams(-1, 0, 1);
        if (wide) { all.addView(nav, new LinearLayout.LayoutParams(Ui.dp(a, 104), -1)); all.addView(page, p); }
        else { all.addView(page, p); all.addView(nav, new LinearLayout.LayoutParams(-1, -2)); }
        all.setBackgroundColor(Ui.BACK);
        Ui.whole(a);
        Ui.clear(all);
        a.setContentView(all);
        return nav;
    }

    private static void add(Activity a, LinearLayout nav, boolean wide, int icon, int on, String name, Class<?> to) {
        boolean here = a.getClass() == to;
        LinearLayout l = Ui.column(a);
        l.setGravity(Gravity.CENTER);
        l.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6));
        l.setBackground(Ui.back(a, 0, 18));
        l.setFocusable(true);
        l.setSelected(here);
        l.setContentDescription(name);
        FrameLayout f = new FrameLayout(a);
        f.setBackground(Ui.shape(a, here ? 0x30A1C6EA : 0, 15));
        f.addView(Ui.icon(a, here ? on : icon, here ? Ui.ACCENT : Ui.FAINT), new FrameLayout.LayoutParams(Ui.dp(a, 24), Ui.dp(a, 24), Gravity.CENTER));
        l.addView(f, new LinearLayout.LayoutParams(Ui.dp(a, 58), Ui.dp(a, 30)));
        TextView t = Ui.medium(Ui.text(a, name, 12, here ? Ui.TEXT : Ui.FAINT));
        t.setSingleLine();
        t.setPadding(0, Ui.dp(a, 5), 0, 0);
        t.setGravity(Gravity.CENTER);
        l.addView(t);
        l.setOnClickListener(v -> { if (here) return; if (a instanceof WallpaperActivity) ((WallpaperActivity) a).leaving(() -> go(a, to)); else go(a, to); });
        LinearLayout.LayoutParams p = wide ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1);
        if (wide) p.setMargins(0, Ui.dp(a, 4), 0, Ui.dp(a, 4));
        nav.addView(l, p);
    }

    /** Home is at the bottom of them, so Back comes to it from the others and leaves the app from there. */
    private static void go(Activity a, Class<?> to) {
        a.startActivity(new Intent(a, to).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        if (!(a instanceof MainActivity)) a.finish();
        a.overridePendingTransition(0, 0);
    }
}
