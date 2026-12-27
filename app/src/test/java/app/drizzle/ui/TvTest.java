package app.drizzle.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;

import app.drizzle.App;

/** The app on a TV, with only the keys of a remote. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w960dp-h540dp-land-television-xhdpi")
public class TvTest {
    private final App app = (App) RuntimeEnvironment.getApplication();

    @Before public void storage() { org.robolectric.shadows.ShadowEnvironment.addExternalDir(new File("build/storage").getPath()); }
    @Before public void tv() { Shadows.shadowOf(app.getPackageManager()).setSystemFeature("android.software.leanback", true); }

    private static DeskView desk(View v) {
        if (v instanceof DeskView) return (DeskView) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { DeskView d = desk(((ViewGroup) v).getChildAt(i)); if (d != null) return d; }
        return null;
    }

    private static void key(DeskView v, int code) { v.onKeyDown(code, new KeyEvent(KeyEvent.ACTION_DOWN, code)); ShadowLooper.idleMainLooper(); }

    @Test public void remote() throws Exception {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false);
        Desktop d = app.desktop();
        org.robolectric.android.controller.ActivityController<WallpaperActivity> all = Robolectric.buildActivity(WallpaperActivity.class).setup();
        WallpaperActivity a = all.get();
        View v = a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1920, 1080);
        ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS);
        android.app.AlertDialog q = (android.app.AlertDialog) ShadowDialog.getLatestDialog();
        assertTrue(q.isShowing());
        q.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(1920, d.width);
        for (Desktop.Placed p : d.placed) assertTrue(p.config + " is on the screen", p.x * d.width + p.shownWidth() <= d.width && p.y * d.height + p.shownHeight() <= d.height);
        for (Desktop.Placed p : d.placed) for (Desktop.Placed o : d.placed) if (p != o) assertFalse(p.config + " covers " + o.config, p.x * d.width < o.x * d.width + o.shownWidth() && o.x * d.width < p.x * d.width + p.shownWidth()
                && p.y * d.height < o.y * d.height + o.shownHeight() && o.y * d.height < p.y * d.height + p.shownHeight());

        DeskView k = desk(v);
        assertNotNull(k);
        k.requestFocus();
        key(k, KeyEvent.KEYCODE_DPAD_DOWN);        // marks the first skin
        key(k, KeyEvent.KEYCODE_DPAD_DOWN);
        Bitmap b = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File("build/pictures/tv.png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
        key(k, KeyEvent.KEYCODE_DPAD_CENTER);
        android.app.AlertDialog m = (android.app.AlertDialog) ShadowDialog.getLatestDialog();
        assertTrue(m.isShowing() && m != q);
        java.util.ArrayList<View> found = new java.util.ArrayList<>();
        m.getWindow().getDecorView().findViewsWithText(found, "Move", View.FIND_VIEWS_WITH_TEXT);
        assertTrue("a remote can reach it", ((View) found.get(0).getParent().getParent()).isFocusable());
        ((View) found.get(0).getParent().getParent()).performClick();
        ShadowLooper.idleMainLooper();
        float x = d.placed.get(1).x;
        key(k, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertTrue(d.placed.get(1).x > x);
        assertTrue(k.back());

        // down past the lowest skin are the buttons, left of them the skins again, and left of those the app's places
        java.util.ArrayList<View> b2 = new java.util.ArrayList<>();
        v.findViewsWithText(b2, "Layouts", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        ViewGroup tiles = (ViewGroup) b2.get(0).getParent();
        for (int i = 0; i < 30 && !tiles.hasFocus(); i++) key(k, KeyEvent.KEYCODE_DPAD_DOWN);
        assertTrue(tiles.hasFocus());
        assertEquals(k, b2.get(0).focusSearch(View.FOCUS_LEFT));
        View place = k.focusSearch(View.FOCUS_LEFT);
        assertNotNull(place);
        // after a while only the skins are there, as big as the screen
        assertTrue(k.getWidth() < 1920);
        k.requestFocus();
        all.windowFocusChanged(true);
        ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.SECONDS);
        v.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1920, 1080);
        assertEquals(1920, k.getWidth());
    }

    /** The start page: the screensaver, no widgets, and every button in reach of the arrows. */
    @Test public void startPage() throws Exception {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false);
        app.desktop();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        View v = a.getWindow().getDecorView();
        for (int i = 0; i < 100; i++) { Thread.sleep(20); ShadowLooper.idleMainLooper(); }
        v.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1920, 1080);
        assertTrue(v.findViewWithTag("add") == null);
        View f = v.findViewWithTag("wallpaper");
        assertTrue(f.requestFocus());
        assertEquals("pc", f.focusSearch(View.FOCUS_UP).getTag());
        java.util.List<Object> down = new java.util.ArrayList<>();
        for (int i = 0; i < 4 && f != null; i++) { f.requestFocus(); down.add(f.getTag()); f = f.focusSearch(View.FOCUS_DOWN); }
        assertEquals("[wallpaper, skins, install skins]", down.subList(0, 3).toString());
        assertEquals("install fonts", v.findViewWithTag("install skins").focusSearch(View.FOCUS_RIGHT).getTag());
        v.findViewWithTag("wallpaper").requestFocus();
        Bitmap b = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File("build/pictures/tv-home.png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test public void settings() throws Exception {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false);
        app.desktop();
        SettingsActivity a = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        View v = a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1920, 1080);
        ShadowLooper.idleMainLooper();
        // Down reaches every row, one after the other
        java.util.List<Object> rows = new java.util.ArrayList<>();
        View f = v.findViewWithTag("When the screen turns");
        while (f != null && rows.size() < 50) { assertTrue(f.requestFocus()); rows.add(f.getTag()); f = f.focusSearch(View.FOCUS_DOWN); if (f != null && rows.contains(f.getTag())) break; }
        assertEquals("[When the screen turns, Set as the screensaver, Start over, User name, Drives, Fonts folder, PC editor, Wi-Fi name, Backlight, Music info, Sound levels, Notifications, Files, Keep the screen on, Log, Debug mode, Log to a file, Check for updates, Drizzle , GitHub]", rows.toString());
        v.findViewWithTag("Backlight").requestFocus();
        Bitmap b = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File("build/pictures/tv-settings.png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test public void log() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false);
        LogActivity a = Robolectric.buildActivity(LogActivity.class).setup().get();
        View v = a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1920, 1080);
        ShadowLooper.idleMainLooper();
        View tab = v.findViewWithTag("tab 0"), tool = v.findViewWithTag("copy");
        assertEquals("the tools are under the tabs", tool.getParent(), tab.focusSearch(View.FOCUS_DOWN).getParent());
        assertEquals("share", tool.focusSearch(View.FOCUS_RIGHT).getTag());
        View list = tool.focusSearch(View.FOCUS_DOWN);
        assertTrue(String.valueOf(list), list instanceof android.widget.ListView);
        assertEquals("the way back up", "tools", list.focusSearch(View.FOCUS_UP).getTag().toString().startsWith("tab") ? "tabs" : "tools");
    }

    @Test public void screensaver() {
        Saver s = Robolectric.setupService(Saver.class);
        assertNotNull(s);
    }
}
