package app.drizzle.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;

import app.drizzle.App;
import app.drizzle.engine.Fonts;
import app.drizzle.R;
import app.drizzle.engine.Log;
import app.drizzle.engine.PackageTest;
import app.drizzle.engine.Skin;
import app.drizzle.phone.Updater;

/** The app itself, on a pretend phone. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w360dp-h800dp-xxhdpi")
public class DesktopTest {
    private final App app = (App) RuntimeEnvironment.getApplication();

    /** Without a storage, Android can't tell whether files are allowed. */
    @org.junit.Before public void storage() { org.robolectric.shadows.ShadowEnvironment.addExternalDir(new File("build/storage").getPath()); }

    private static void save(Bitmap b, String name) throws IOException {
        File dir = new File("build/pictures");
        dir.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test public void firstStart() {
        Desktop d = app.desktop();
        assertEquals(9, d.placed.size());
        assertEquals("nothing is resized unasked", 100, d.placed.get(0).zoom, 0);
        assertEquals("HistogramW11", d.newSuite());
        assertEquals(201, d.fitZoom("HistogramW11"), 1);
        d.adapt("HistogramW11", d.fitZoom("HistogramW11"));
        assertNull(d.newSuite());
        float bottom = 0;
        for (Desktop.Placed p : d.placed) {
            assertNull(p.config + ": " + p.error, p.error);
            assertNotNull(p.skin);
            assertTrue("skins don't overlap", p.y * d.height >= bottom);
            bottom = p.y * d.height + p.shownHeight();
            assertTrue("fits across", p.x * d.width + p.shownWidth() < d.width);
        }
        assertTrue("all fit on the screen", bottom < d.height);
        assertEquals(16 + 15, d.all().size());
    }

    @Test public void theLayoutStays() {
        Desktop d = app.desktop();
        d.placed.get(3).x = 0.25f;
        d.add("HistogramW11\\Time", "12.ini");
        d.remove(d.find("HistogramW11\\RAM"));
        Desktop again = new Desktop(app);
        assertEquals(8, again.placed.size());
        assertEquals("12.ini", again.find("histogramw11\\time").file);
        assertEquals(0.25f, again.find("HistogramW11\\CPU").x, 0);
        assertNull(again.find("HistogramW11\\RAM"));
    }

    /** What 1.0.6 saved, and what becomes of it. */
    @Test public void updateFrom106() throws Exception {
        android.content.SharedPreferences p = app.getSharedPreferences("drizzle", 0);
        p.edit().putInt("across", 600).putString("background", "#102030").putString("font", "Whatever")
                .putString("layout", "[{\"config\":\"HistogramW11\\\\CPU\",\"file\":\"skin.ini\",\"x\":0.1,\"y\":0.2}]").apply();
        Desktop d = new Desktop(app);
        assertEquals(1, d.placed.size());
        assertEquals("the same size as before", 180, d.placed.get(0).zoom, 0);
        assertEquals(Math.round(Math.min(d.width, d.height) * 100f / 600), d.placed.get(0).zoom, 0);
        assertEquals(0.2f, d.placed.get(0).y, 0);
        assertNull("not asked about its size", d.newSuite());
        assertEquals(0xFF102030, d.background.color);
        assertEquals("color", d.background.kind);
        d.save();
        assertEquals(d.placed.get(0).zoom, new Desktop(app).placed.get(0).zoom, 0);
    }

    private static Bitmap draw(View v, int w, int h) {
        for (int i = 0; i < 2; i++) {
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            v.layout(0, 0, w, h);
            ShadowLooper.idleMainLooper();
        }
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        return b;
    }

    private static android.app.AlertDialog dialog() { return (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog(); }

    @Test public void theAppShowsTheSkins() throws Exception {
        WallpaperActivity a = Robolectric.buildActivity(WallpaperActivity.class).setup().get();
        ShadowLooper.idleMainLooper(3, java.util.concurrent.TimeUnit.SECONDS);
        View v = a.getWindow().getDecorView();
        save(draw(v, 1080, 2400), "own-pixels");
        assertTrue("the offer to fit the screen", dialog().isShowing());
        save(draw(dialog().getWindow().getDecorView(), 960, 620), "offer");
        dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertTrue(app.desktop().placed.get(0).zoom > 150);
        save(draw(v, 1080, 2400), "app");
        assertNotNull(find(v, "Set wallpaper"));
        for (String s : new String[]{"Layouts"}) {
            press(find(v, s));
            ShadowLooper.idleMainLooper();
            assertTrue(s, dialog().isShowing());
            dialog().dismiss();
        }
        // a skin's own entries stand apart from the app's
        Desktop d = app.desktop();
        File f = skin(d.skinsDir(), "Own\\Menu", "[Rainmeter]\nContextTitle=---\nContextTitle2=Next color\nContextAction2=[!SetVariable C 1]\nContextTitle3=-\nContextTitle4=Reset\nContextAction4=[!SetVariable C 0]\nContextTitle5=-\n[Variables]\nC=0\n" + WORD + "x");
        d.add("Own\\Menu", f.getName());
        a.open(d.find("Own\\Menu"));
        ShadowLooper.idleMainLooper();
        View menu = dialog().getWindow().getDecorView();
        save(draw(menu, 960, 1100), "menu");
        ViewGroup box = (ViewGroup) find(menu, "Next color").getParent().getParent().getParent();
        assertNotNull(find(box, "Skin"));
        assertNotNull(find(box, "Reset"));
        assertEquals("a label, two entries and the line between them", 4, box.getChildCount());
        for (String s : new String[]{"App", "Edit skin.ini", "Refresh", "Unload"}) { assertNotNull(s, find(menu, s)); assertNull(s, find(box, s)); }
        press(find(menu, "Next color"));
        assertEquals("1", d.find("Own\\Menu").skin.evaluate("#C#", false));
        assertTrue(!dialog().isShowing());
        // nothing to tell apart
        a.open(d.find("HistogramW11\\Time"));
        ShadowLooper.idleMainLooper();
        assertNotNull(find(dialog().getWindow().getDecorView(), "Unload"));
        dialog().dismiss();
    }

    /** Every skin with its picture; one goes from there to the wallpaper, a widget or a new widget, and waits there for Save. */
    @Test public void gallery() throws Exception {
        Shadows.shadowOf(app.getPackageManager()).setSystemFeature(android.content.pm.PackageManager.FEATURE_APP_WIDGETS, true);
        org.robolectric.shadows.ShadowAppWidgetManager home = Shadows.shadowOf(android.appwidget.AppWidgetManager.getInstance(app));
        int id = home.createWidget(WidgetProvider.class, R.layout.widget);
        sized(id, 340, 260);
        Desktop d = app.desktop();
        for (String s : new String[]{"HistogramW11", "Drizzle", "Mine"}) d.setSuiteZoom(s, 200);
        File two = new File(d.ownSkins(), "Mine\\Two".replace('\\', '/'));
        assertTrue(two.mkdirs());
        for (String f : new String[]{"Big", "Small"}) Files.write(new File(two, f + ".ini").toPath(), ("[Rainmeter]\n[Metadata]\nInformation=The " + f + " one\nAuthor=Me\n[A]\nMeter=String\nText=" + f + "\nFontColor=255,255,255\nFontSize=" + (f.equals("Big") ? 60 : 12) + "\n").getBytes());
        assertTrue(new File(d.ownSkins(), "Mine/Deep/Er/Three").mkdirs());
        Files.copy(new File(two, "Big.ini").toPath(), new File(d.ownSkins(), "Mine/Deep/Er/Three/Three.ini").toPath());
        Widget w = d.widgets.get(id);
        GalleryActivity a = Robolectric.buildActivity(GalleryActivity.class).setup().get();
        View v = a.getWindow().getDecorView();
        android.widget.ListView list = a.findViewById(android.R.id.list);
        until(() -> list.getAdapter().getCount() > 0);
        java.util.List<String> suites = new java.util.ArrayList<>(), names = new java.util.ArrayList<>();
        for (int i = 0; i < list.getAdapter().getCount(); i++) if (list.getAdapter().getItem(i) instanceof GalleryActivity.Head) suites.add(list.getAdapter().getItem(i).toString());
        assertEquals("folders in a suite start folded", java.util.List.of("Drizzle", "HistogramW11", "NET", "Time", "UpTime", "Mine", "Deep", "Two"), suites);
        suites.clear();
        android.content.SharedPreferences.Editor open = app.getSharedPreferences("gallery", 0).edit();
        for (String s : new String[]{"HistogramW11\\NET", "HistogramW11\\Time", "HistogramW11\\UpTime", "Mine\\Deep", "Mine\\Deep\\Er", "Mine\\Two"}) open.putBoolean(s, true);
        open.commit();
        field(v).setText(" ");
        for (int i = 0; i < list.getAdapter().getCount(); i++) {
            Object o = list.getAdapter().getItem(i);
            if (o instanceof GalleryActivity.Head) suites.add(o.toString()); else for (Object x : (java.util.List<?>) o) names.add(((GalleryActivity.One) x).title());
        }
        assertEquals(java.util.List.of("Drizzle", "HistogramW11", "NET", "Time", "UpTime", "Mine", "Deep", "Er", "Two"), suites);
        int files = 0;
        for (java.util.List<String> f : d.all().values()) files += f.size();
        assertEquals("each file once", files, names.size());
        assertTrue(names.toString(), names.containsAll(java.util.List.of("Clock", "Two, Big", "Two, Small")));
        for (int i = 0; i < 3; i++) { draw(v, 1080, 2400); wait(1); }
        save(draw(v, 1080, 2400), "gallery");
        android.widget.EditText find = field(v);
        // a suite and a folder in it fold, it stays so, and looking for a skin finds it all the same
        int lines = list.getAdapter().getCount();
        press((View) find(v, "Drizzle").getParent());
        assertTrue(list.getAdapter().getCount() < lines - 5);
        assertEquals("HistogramW11", list.getAdapter().getItem(1).toString());
        draw(v, 1080, 2400);
        list.setSelection(list.getAdapter().getCount() - 1);
        draw(v, 1080, 2400);
        int less = list.getAdapter().getCount();
        press((View) find(v, "Er").getParent());
        assertEquals("the line of its skin", less - 1, list.getAdapter().getCount());
        list.setSelection(0);
        for (int i = 0; i < 2; i++) { draw(v, 1080, 2400); wait(1); }
        save(draw(v, 1080, 2400), "gallery-folded");
        android.widget.ListView next = Robolectric.buildActivity(GalleryActivity.class).setup().get().findViewById(android.R.id.list);
        until(() -> next.getAdapter().getCount() > 0);
        assertEquals("as it was left", less - 1, next.getAdapter().getCount());
        find.setText("three");
        assertEquals("the suite, two folders and a line", 4, list.getAdapter().getCount());
        find.setText("two,");
        assertEquals("the suite, the folder and one line", 3, list.getAdapter().getCount());
        find.setText("nothing like it");
        assertEquals(0, list.getAdapter().getCount());
        assertNotNull(find(v, "No skin has this in its name"));
        find.setText("clock");
        draw(v, 1080, 2400);

        // to the wallpaper: its page opens with it, and nothing is on the home screen before Save
        press(find(v, "Clock"));
        ShadowLooper.idleMainLooper();
        View sheet = dialog().getWindow().getDecorView();
        wait(1);
        save(draw(sheet, 1080, 1500), "gallery-skin");
        press(find(sheet, "Add to the wallpaper"));
        Intent i = Shadows.shadowOf(a).getNextStartedActivity();
        assertEquals(WallpaperActivity.class.getName(), i.getComponent().getClassName());
        org.robolectric.android.controller.ActivityController<WallpaperActivity> c = Robolectric.buildActivity(WallpaperActivity.class, i).setup();
        wait(1);
        WallpaperActivity p = c.get();
        assertNotNull(d.find("Drizzle\\Clock"));
        assertEquals("it has the frame", d.find("Drizzle\\Clock"), p.view.chosen());
        assertTrue("it waits for Save", d.edited());
        c.pause().resume();
        wait(1);
        int on = d.placed.size();
        assertEquals("only once", 1, d.placed.stream().filter(x -> x.config.equals("Drizzle\\Clock")).count());
        press(find(p.getWindow().getDecorView(), "Save"));
        c.pause().stop().destroy();
        assertNotNull("saved", d.find("Drizzle\\Clock"));

        // to a widget, chosen by how it looks
        find.setText("mine");
        draw(v, 1080, 2400);
        press(find(v, "Big"));
        ShadowLooper.idleMainLooper();
        assertNotNull(find(dialog().getWindow().getDecorView(), "The Big one\nBy Me"));
        press(find(dialog().getWindow().getDecorView(), "Add to a widget"));
        ShadowLooper.idleMainLooper();
        sheet = dialog().getWindow().getDecorView();
        assertNotNull(find(sheet, "A new widget"));
        save(draw(sheet, 1080, 1200), "gallery-widgets");
        press(find(sheet, "Empty"));
        i = Shadows.shadowOf(a).getNextStartedActivity();
        assertEquals(WidgetActivity.class.getName(), i.getComponent().getClassName());
        org.robolectric.android.controller.ActivityController<WidgetActivity> k = Robolectric.buildActivity(WidgetActivity.class, i).setup();
        wait(1);
        assertEquals("Big.ini", w.find("Mine\\Two").file);
        assertEquals("the wallpaper keeps its own", on, d.placed.size());
        k.get().save();
        k.pause().stop().destroy();
        assertNotNull(w.find("Mine\\Two"));

        // another file of the same skin takes its place, and the page that a new widget opens works alike
        k = Robolectric.buildActivity(WidgetActivity.class, w.page(WidgetActivity.class).putExtra(WallpaperActivity.ADD, "Mine\\Two").putExtra(WallpaperActivity.FILE, "Small.ini")).setup();
        wait(1);
        assertEquals("Small.ini", w.find("Mine\\Two").file);
        assertEquals(1, w.placed.size());
        k.get().save();
        k.pause().stop().destroy();

        // a full widget: all get smaller, so that none lies on another
        k = Robolectric.buildActivity(WidgetActivity.class, w.page(WidgetActivity.class).putExtra(WallpaperActivity.ADD, "Drizzle\\Clock").putExtra(WallpaperActivity.FILE, "Clock.ini")).setup();
        wait(1);
        Desktop.Placed clock = w.find("Drizzle\\Clock");
        w.setZoom(clock, w.fill(clock));
        clock.x = clock.y = 0;
        k.get().save();
        k.pause().stop().destroy();
        k = Robolectric.buildActivity(WidgetActivity.class, w.page(WidgetActivity.class).putExtra(WallpaperActivity.ADD, "Drizzle\\Levels").putExtra(WallpaperActivity.FILE, "Levels.ini")).setup();
        wait(1);
        Desktop.Placed levels = w.find("Drizzle\\Levels");
        assertTrue("on the others", w.covers(levels));
        float was = levels.zoom;
        assertNotNull(find(dialog().getWindow().getDecorView(), "No room for Levels"));
        dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(3, w.placed.size());
        for (Desktop.Placed x : w.placed) assertTrue(x.config, !w.covers(x) && x.x >= 0 && x.y >= 0 && x.x * w.width + x.shownWidth() <= w.width + 1 && x.y * w.height + x.shownHeight() <= w.height + 1);
        assertTrue(levels.zoom < was);
        k.get().save();
        k.pause().stop().destroy();
        a.onResume();
        until(() -> { draw(v, 1080, 2400); return find(v, "In a widget") != null; });

        // from the widget's own page: a tap puts one in or takes it off, and the wallpaper stays as it is
        k = Robolectric.buildActivity(WidgetActivity.class, w.page(WidgetActivity.class)).setup();
        press(find(k.get().getWindow().getDecorView(), "Skins"));
        i = Shadows.shadowOf(k.get()).getNextStartedActivity();
        assertEquals(GalleryActivity.class.getName(), i.getComponent().getClassName());
        org.robolectric.android.controller.ActivityController<GalleryActivity> g = Robolectric.buildActivity(GalleryActivity.class, i).setup();
        k.pause().stop();
        View in = g.get().getWindow().getDecorView();
        android.widget.ListView own = g.get().findViewById(android.R.id.list);
        until(() -> own.getAdapter().getCount() > 0);
        for (int n = 0; n < 2; n++) { draw(in, 1080, 2400); wait(1); }
        assertEquals("Loaded", own.getAdapter().getItem(0).toString());
        assertNotNull(find(in, "In the widget"));
        assertNotNull(find(in, "In this widget"));
        save(draw(in, 1080, 2400), "gallery-into");
        press(find(in, "Levels"));
        assertNull("taken off", w.find("Drizzle\\Levels"));
        field(in).setText("compass");
        draw(in, 1080, 2400);
        press(find(in, "Compass"));
        assertNotNull(w.find("Drizzle\\Compass"));
        assertTrue("it waits for Save", w.edited());
        assertEquals(on, d.placed.size());

        // only what is active, once, wherever it is
        field(in).setText("");
        press(find(in, "Active"));
        java.util.List<String> heads = new java.util.ArrayList<>(), active = new java.util.ArrayList<>(), real = new java.util.ArrayList<>();
        for (int n = 0; n < own.getAdapter().getCount(); n++) {
            Object o = own.getAdapter().getItem(n);
            if (o instanceof GalleryActivity.Head) { heads.add(o.toString()); assertTrue(((GalleryActivity.Head) o).open); } else for (GalleryActivity.One x : (GalleryActivity.Line) o) active.add(x.id + "/" + x.file);
        }
        java.util.Set<String> there = new java.util.TreeSet<>();
        for (Desktop x : new Desktop[]{d, w}) for (Desktop.Placed q : x.placed) there.add(q.id() + "/" + q.file);
        java.util.Collections.sort(active);
        real.addAll(there);
        assertEquals(real, active);
        assertEquals("Drizzle", heads.get(0));
        assertTrue(heads.toString(), heads.contains("Time") && !heads.contains("Deep") && !heads.contains("Loaded"));
        for (int n = 0; n < 2; n++) { draw(in, 1080, 2400); wait(1); }
        save(draw(in, 1080, 2400), "gallery-active");
        assertNotNull(find(in, "In this widget"));
        field(in).setText("levels");
        assertNotNull(find(in, "No active skin has this in its name"));
        press(find(in, "Active"));
        field(in).setText("");
        assertEquals("Loaded", own.getAdapter().getItem(0).toString());
        g.pause().stop().destroy();
    }

    /** Where the app opens: the wallpaper and the widgets side by side, how much there is, and installing more. */
    @Test public void startPage() throws Exception {
        Shadows.shadowOf(app.getPackageManager()).setSystemFeature(android.content.pm.PackageManager.FEATURE_APP_WIDGETS, true);
        org.robolectric.shadows.ShadowAppWidgetManager home = Shadows.shadowOf(android.appwidget.AppWidgetManager.getInstance(app));
        int id = home.createWidget(WidgetProvider.class, R.layout.widget);
        sized(id, 340, 200);
        Desktop d = app.desktop();
        d.adapt("HistogramW11", 200);
        d.setSuiteZoom("Drizzle", 200);
        Widget w = d.widgets.get(id);
        w.add("Drizzle\\Clock", "");
        w.save();
        wait(2);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        View v = a.getWindow().getDecorView();
        until(() -> find(v, "in 2 suites") != null);
        save(draw(v, 1080, 2400), "home");
        View one = v.findViewWithTag("wallpaper"), two = v.findViewWithTag("widget " + id);
        assertEquals("as big as each other", one.getWidth() + "x" + one.getHeight(), two.getWidth() + "x" + two.getHeight());
        for (String s : new String[]{"Live wallpaper", "Not set yet", "Clock", "Live", "Add a widget", "fonts"}) assertNotNull(s, find(v, s));
        one.performClick();
        assertEquals(WallpaperActivity.class.getName(), Shadows.shadowOf(a).getNextStartedActivity().getComponent().getClassName());
        two.performClick();
        assertEquals(w, Desktop.of(Robolectric.buildActivity(WidgetActivity.class, Shadows.shadowOf(a).getNextStartedActivity()).get()));
        v.findViewWithTag("install skins").performClick();
        Intent i = Shadows.shadowOf(a).getNextStartedActivity();
        assertTrue(i.getComponent().getClassName().equals(SkinsActivity.class.getName()) && i.getBooleanExtra("install", false));
        v.findViewWithTag("skins").performClick();
        assertEquals(GalleryActivity.class.getName(), Shadows.shadowOf(a).getNextStartedActivity().getComponent().getClassName());

        // fonts, one by one or a .zip of them, for all skins
        assertEquals("Selawik", d.placed.get(0).skin.standIns().get("BlinkMacSystemFont"));
        byte[][] fonts = new byte[2][];
        for (int k = 0; k < 2; k++) try (java.io.InputStream in = app.getAssets().open("fonts/" + (k == 0 ? "selawk.ttf" : "selawkb.ttf"))) { fonts[k] = PackageTest.named(in.readAllBytes(), k == 0 ? "BlinkMacSystemFont" : "Another Font"); }
        File one1 = File.createTempFile("font", ".ttf"), zip = File.createTempFile("font", ".zip"), text = File.createTempFile("font", ".ttf");
        Files.write(one1.toPath(), fonts[0]);
        Files.write(text.toPath(), "not a font".getBytes());
        try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(new FileOutputStream(zip))) {
            z.putNextEntry(new java.util.zip.ZipEntry("Family/readme.txt"));
            z.write(1);
            z.putNextEntry(new java.util.zip.ZipEntry("Family/../../bold.ttf"));
            z.write(fonts[1]);
        }
        v.findViewWithTag("fonts").performClick();
        FontsActivity l = Robolectric.buildActivity(FontsActivity.class, Shadows.shadowOf(a).getNextStartedActivity()).setup().get();
        android.widget.ListView list = l.findViewById(android.R.id.list);
        until(() -> list.getAdapter().getCount() > 3);
        assertEquals("Segoe UI", ((Fonts.Named) list.getAdapter().getItem(1)).name);
        l.install(java.util.List.of(android.net.Uri.fromFile(text)));
        until(() -> "This isn't a font file".equals(org.robolectric.shadows.ShadowToast.getTextOfLatestToast()));
        assertEquals(0, d.ownFonts().size());
        l.install(java.util.List.of(android.net.Uri.fromFile(one1), android.net.Uri.fromFile(zip)));
        until(() -> d.ownFonts().size() == 2 && String.valueOf(org.robolectric.shadows.ShadowToast.getTextOfLatestToast()).startsWith("Installed"));
        assertTrue("the skins started again with it", d.placed.get(0).skin.standIns().isEmpty());
        until(() -> list.getAdapter().getCount() > 0 && Fonts.YOURS.equals(list.getAdapter().getItem(0).toString()));
        View page = l.getWindow().getDecorView();
        save(draw(page, 1080, 2400), "fonts");
        assertEquals("Another Font", ((Fonts.Named) list.getAdapter().getItem(1)).name);
        assertEquals("BlinkMacSystemFont", ((Fonts.Named) list.getAdapter().getItem(2)).name);
        assertEquals(Fonts.WINDOWS_OWN, list.getAdapter().getItem(3).toString());
        // a part folds with a tap, stays so, and its fonts are found all the same
        int rows = list.getAdapter().getCount();
        FontsActivity.Head yours = (FontsActivity.Head) list.getAdapter().getItem(0);
        assertTrue(yours.open);
        assertEquals(2, yours.count);
        list.performItemClick(null, 0, 0);
        assertEquals(rows - 2, list.getAdapter().getCount());
        assertTrue(!app.getSharedPreferences("fonts", 0).getBoolean(Fonts.YOURS, true));
        field(page).setText("another");
        assertEquals("Another Font", ((Fonts.Named) list.getAdapter().getItem(1)).name);
        field(page).setText("");
        assertEquals(rows - 2, list.getAdapter().getCount());
        list.performItemClick(null, 0, 0);
        assertEquals(rows, list.getAdapter().getCount());
        // found by a part of the name, looked at, and removed
        field(page).setText("another");
        assertEquals(2, list.getAdapter().getCount());
        list.performItemClick(null, 1, 1);
        View big = dialog().getWindow().getDecorView();
        save(draw(big, 960, 1100), "font");
        assertNotNull(find(big, "FontFace=Another Font"));
        dialog().getButton(android.content.DialogInterface.BUTTON_NEUTRAL).performClick();
        ShadowLooper.idleMainLooper();
        dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(1, d.ownFonts().size());
        until(() -> list.getAdapter().getCount() == 0);
        field(page).setText("");

        // from the editor: the one that is there is marked, a tap gives the name back
        l = Robolectric.buildActivity(FontsActivity.class, new Intent(app, FontsActivity.class).putExtra("pick", "blinkmacsystemfont")).setup().get();
        android.widget.ListView choose = l.findViewById(android.R.id.list);
        until(() -> choose.getAdapter().getCount() > 2);
        choose.performItemClick(null, 1, 1);
        assertTrue(l.isFinishing());
        assertEquals("BlinkMacSystemFont", Shadows.shadowOf(l).getResultIntent().getStringExtra("name"));
        for (File f : d.ownFonts()) assertTrue(f.delete());
        d.fontsChanged();
    }

    @Test public void settings() throws Exception {
        Shadows.shadowOf(app.getPackageManager()).setSystemFeature(android.content.pm.PackageManager.FEATURE_APP_WIDGETS, true);
        Desktop d = app.desktop();
        d.adapt("HistogramW11", 200);
        SettingsActivity a = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        View v = a.getWindow().getDecorView();
        save(draw(v, 1080, 2400), "settings");
        press(find(v, "User name"));
        android.widget.EditText e = field(dialog().getWindow().getDecorView());
        e.setText("Alex");
        dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertNotNull(find(v, "Alex"));
        assertEquals("Alex", d.phone.userName());
        for (String s : new String[]{"Drives", "User name"}) {
            press(find(v, s));
            ShadowLooper.idleMainLooper();
            assertTrue(s, dialog().isShowing());
            dialog().dismiss();
        }
        // what is for the wallpaper, what is for the widgets, and what is for both
        for (String s : new String[]{"Live wallpaper", "Widgets", "All skins"}) assertNotNull(s, find(v, s));
        press(find(v, "New widgets"));
        press(find(dialog().getWindow().getDecorView(), "Once a minute"));
        assertTrue(!d.widgets.newLive());
        assertNotNull(find(v, "Start with once a minute"));
        press(find(v, "Keep the screen on"));
        assertTrue(d.prefs.getBoolean("stayOn", false));
        press(find(v, "Backlight"));
        assertEquals(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS, Shadows.shadowOf(app).getNextStartedActivity().getAction());
    }

    @Test public void theLog() throws Exception {
        Desktop d = app.desktop();
        d.adapt("HistogramW11", 200);
        d.setDebug(true);
        d.run(d.find("HistogramW11\\Drive").skin, "C:\\Tools\\program.exe", "");
        d.find("HistogramW11\\CPU").skin.run("[!HideMeter Nothing]", null);
        LogActivity a = Robolectric.buildActivity(LogActivity.class).setup().get();
        View v = a.getWindow().getDecorView();
        save(draw(v, 1080, 2400), "log");
        assertNotNull(find(v, "Android has no C:\\Tools\\program.exe"));
        assertNotNull(find(v, "!HideMeter: [Nothing] not found"));
        press(find(v, "Copy"));
        String copied = app.getSystemService(android.content.ClipboardManager.class).getPrimaryClip().getItemAt(0).getText().toString();
        assertTrue(copied, copied.startsWith("Drizzle 1.0.") && copied.contains("\nDebug mode: on\n") && copied.contains("ERRO (") && copied.contains("HistogramW11\\CPU\\skin.ini: !HideMeter"));
        press(find(v, "Share"));
        assertEquals(Intent.ACTION_CHOOSER, Shadows.shadowOf(a).getNextStartedActivity().getAction());
        press(find(v, "Log file"));
        press(find(dialog().getWindow().getDecorView(), "Start logging"));
        assertTrue(new Desktop(app).log.toFile());

        a.onNewIntent(new Intent().putExtra("page", "Skin").putExtra("skin", "HistogramW11\\Time"));
        press(find(v, "Add watch"));
        field(dialog().getWindow().getDecorView()).setText("#CURRENTCONFIG# is #Width# wide");
        dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        save(draw(v, 1080, 2400), "values");
        assertNotNull(find(v, "HistogramW11\\Time is 482 wide"));
        assertNotNull(find(v, "HistogramW11\\Time"));
        assertNotNull(find(v, "Measures"));
        d.clearLog();
        assertTrue(d.log.entries().isEmpty());
        for (String s : new String[]{"Add watch", "HistogramW11\\Time"}) { press(find(v, s)); assertTrue(dialog().isShowing()); dialog().dismiss(); }
        a.finish();
        d.setDebug(false);
        d.setLogFile(false);
    }

    private static void until(java.util.function.BooleanSupplier b) throws Exception { for (int i = 0; i < 200 && !b.getAsBoolean(); i++) { Thread.sleep(25); ShadowLooper.idleMainLooper(); } assertTrue(b.getAsBoolean()); }

    @Test public void aFontsFolder() throws Exception {
        File dir = Files.createTempDirectory("winfonts").toFile();
        for (String f : new String[]{"selawk.ttf", "selawkb.ttf"}) try (java.io.InputStream in = app.getAssets().open("fonts/" + f)) { Files.write(new File(dir, f).toPath(), PackageTest.named(in.readAllBytes(), "BlinkMacSystemFont")); }
        Desktop d = app.desktop();
        assertEquals("Selawik", d.placed.get(0).skin.standIns().get("BlinkMacSystemFont"));
        boolean[] done = {false};
        d.setFontsDir(dir, () -> done[0] = true);
        until(() -> done[0]);
        assertTrue("the skins started again with it", d.placed.get(0).skin.standIns().isEmpty());
        assertEquals(2, d.fontFolder().files());
        // at the next start it's there at once
        Desktop again = new Desktop(app);
        assertTrue(again.placed.get(0).skin.standIns().isEmpty());
        // a font that goes away is noticed
        for (File f : dir.listFiles()) assertTrue(f.delete());
        done[0] = false;
        d.checkFonts(() -> done[0] = true);
        until(() -> done[0]);
        assertEquals("Selawik", d.placed.get(0).skin.standIns().get("BlinkMacSystemFont"));
        SettingsActivity a = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        press(find(a.getWindow().getDecorView(), "Fonts folder"));
        press(find(dialog().getWindow().getDecorView(), "Don't use one"));
        assertNull(d.fontsDir());
        assertNull(d.fontFolder());
    }

    @Test public void whyItStopped() throws Exception {
        assertNull(Crash.last(app));
        Crash.write(app, new IllegalStateException("outside", new RuntimeException("inside")));
        Desktop d = new Desktop(app);
        Log.Entry e = null;
        for (Log.Entry x : d.log.entries()) if (x.level == Log.Level.ERROR) e = x;
        assertNotNull(e);
        assertTrue(e.message, e.message.matches("(?s)Drizzle 1\\.0\\.\\d+ stopped on .*outside.*at app\\.drizzle.*because of .*inside.*"));
        d.clearLog();
        assertNull(Crash.last(app));
    }

    private static android.widget.EditText field(View v) {
        if (v instanceof android.widget.EditText) return (android.widget.EditText) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { android.widget.EditText t = field(((ViewGroup) v).getChildAt(i)); if (t != null) return t; }
        return null;
    }

    private static String where(Desktop d) {
        StringBuilder b = new StringBuilder();
        for (Desktop.Placed p : d.placed) b.append(p.config).append(' ').append(Math.round(p.x * d.width)).append(' ').append(Math.round(p.y * d.height)).append(' ').append(Math.round(p.zoom)).append('\n');
        return b.toString();
    }

    private static void allFit(Desktop d) {
        for (Desktop.Placed p : d.placed) {
            float x = p.x * d.width, y = p.y * d.height;
            assertTrue(where(d), x >= 0 && y >= 0 && x + p.shownWidth() <= d.width + 1 && y + p.shownHeight() <= d.height + 1);
            for (Desktop.Placed o : d.placed) if (o != p) assertTrue(p.config + " covers " + o.config + "\n" + where(d), x + p.shownWidth() <= o.x * d.width + 1 || o.x * d.width + o.shownWidth() <= x + 1 || y + p.shownHeight() <= o.y * d.height + 1 || o.y * d.height + o.shownHeight() <= y + 1);
        }
    }

    private static void move(Desktop d, String config, int x, int y) { Desktop.Placed p = d.find(config); p.x = x / (float) d.width; p.y = y / (float) d.height; d.save(); }

    @Test public void turningTheScreen() throws Exception {
        Desktop d = app.desktop();
        d.size(1080, 2400);
        d.adapt("HistogramW11", 200);
        String upright = where(d);
        WallpaperActivity a = Robolectric.buildActivity(WallpaperActivity.class).setup().get();
        View v = a.getWindow().getDecorView();
        save(draw(v, 1080, 2400), "turn-1");
        assertEquals(upright, where(d));
        RuntimeEnvironment.setQualifiers("w800dp-h360dp-land-xxhdpi");
        save(draw(v, 2400, 1080), "turn-2");
        assertEquals(2400, d.width);
        allFit(d);
        for (Desktop.Placed p : d.placed) assertEquals("the same size", 200, p.zoom, 0);
        RuntimeEnvironment.setQualifiers("w360dp-h800dp-port-xxhdpi");
        draw(v, 1080, 2400);
        assertEquals("back as it was", upright, where(d));

        // both keep what is set in them, also after a restart
        d.size(2400, 1080);
        move(d, "HistogramW11\\Time", 1300, 700);
        d.setZoom(d.find("HistogramW11\\Time"), 120);
        d.save();
        d.keep();
        String flat = where(d);
        d.size(1080, 2400);
        assertEquals(upright, where(d));
        Desktop again = new Desktop(app);
        again.size(2400, 1080);
        assertEquals(flat, where(again));
        again.size(1080, 2400);
        assertEquals(upright, where(again));
        // a bar more or less isn't another screen
        again.size(1080, 2280);
        assertEquals(upright, where(again));

        // a skin loaded in one is in both
        d.size(2400, 1080);
        d.add("HistogramW11\\Storage", "");
        d.size(1080, 2400);
        assertNotNull(d.find("HistogramW11\\Storage"));
        allFit(d);
    }

    @Test public void theOtherWaysToTurn() throws Exception {
        Desktop d = app.desktop();
        d.size(1080, 2400);
        d.adapt("HistogramW11", 200);
        String each = where(d);
        d.turn(Places.Turn.SAME);
        assertEquals(each, where(d));
        d.size(2400, 1080);
        assertEquals("nothing moves, not even what is off the screen", each, where(d));
        assertTrue(d.find("HistogramW11\\Backlight").y > 1);
        move(d, "HistogramW11\\Time", 1500, 300);
        String same = where(d);
        d.size(1080, 2400);
        assertEquals(same, where(d));

        d.turn(Places.Turn.SCALE);
        float x = d.find("HistogramW11\\CPU").x, y = d.find("HistogramW11\\CPU").y;
        d.size(2400, 1080);
        assertEquals(x, d.find("HistogramW11\\CPU").x, 0.001f);
        assertEquals(y, d.find("HistogramW11\\CPU").y, 0.001f);
        assertEquals(200, d.find("HistogramW11\\CPU").zoom, 0);
        d.size(1080, 2400);

        d.turn(Places.Turn.EACH);
        assertEquals("trying the others lost nothing", each, where(d));
        d.turn(Places.Turn.SAME);
        assertEquals(same, where(d));
        assertEquals(Places.Turn.SAME, new Desktop(app).turn());
    }

    /** What 1.0.18 saved, opened with the phone on its side. */
    @Test public void updateLyingDown() throws Exception {
        app.getSharedPreferences("drizzle", 0).edit().putString("layout", "[{\"config\":\"HistogramW11\\\\CPU\",\"file\":\"skin.ini\",\"x\":0.05,\"y\":0.5,\"zoom\":200}]").apply();
        Desktop d = new Desktop(app);
        d.size(2400, 1080);
        allFit(d);
        d.size(1080, 2400);
        assertEquals("HistogramW11\\CPU 54 1200 200\n", where(d));
    }

    @Test public void layoutsForBothShapes() throws Exception {
        Desktop d = app.desktop();
        d.size(1080, 2400);
        d.adapt("HistogramW11", 200);
        String upright = where(d);
        d.size(2400, 1080);
        move(d, "HistogramW11\\Time", 1300, 700);
        String flat = where(d);
        d.layouts.save("Both", false);
        move(d, "HistogramW11\\Time", 0, 0);
        d.size(1080, 2400);
        move(d, "HistogramW11\\Time", 0, 0);
        d.layouts.load("Both");
        assertEquals(upright, where(d));
        d.size(2400, 1080);
        assertEquals(flat, where(d));
    }

    @Test public void backgrounds() throws Exception {
        Desktop d = app.desktop();
        d.adapt("HistogramW11", 200);
        // a picture with a corner of its own, so that turning and mirroring show
        Bitmap b = Bitmap.createBitmap(1600, 1000, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        android.graphics.Paint p = new android.graphics.Paint();
        p.setShader(new android.graphics.LinearGradient(0, 0, 1600, 1000, 0xFFE4793F, 0xFF3F51E4, android.graphics.Shader.TileMode.CLAMP));
        c.drawPaint(p);
        p.setShader(null);
        for (int i = 0; i < 8; i++) { p.setColor(i % 2 == 0 ? 0xFFF2C865 : 0xFF9ABC76); c.drawCircle(150 + i * 190, 300 + i * 60, 90, p); }
        File f = d.background.fresh();
        try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.JPEG, 90, o); }
        assertTrue(Background.isPicture(f));
        d.background.add(f);
        WallpaperActivity a = Robolectric.buildActivity(WallpaperActivity.class).setup().get();
        ShadowLooper.idleMainLooper(3, java.util.concurrent.TimeUnit.SECONDS);
        View v = a.getWindow().getDecorView();
        press(find(v, "Background"));
        d.background.dim = 35;
        d.background.blur = 12;
        save(draw(v, 1080, 2400), "background");
        press(find(v, "Done"));
        assertNotNull(find(v, "Skins"));

        Bitmap all = Bitmap.createBitmap(1080, 480, Bitmap.Config.ARGB_8888);
        Canvas k = new Canvas(all);
        Background g = d.background;
        g.dim = g.blur = 0;
        String[] fits = {"fill", "fit", "stretch", "center", "tile"};
        for (int i = 0; i < 9; i++) {
            g.fit = i < 5 ? fits[i] : "fit";
            g.zoom = i == 3 || i == 4 ? 10 : 100;
            g.turn = i == 5 ? 90 : 0;
            g.mirror = i == 6;
            g.saturation = i == 7 ? 0 : 100;
            g.y = i == 8 ? 0 : 50;
            Bitmap one = Bitmap.createBitmap(110, 440, Bitmap.Config.ARGB_8888);
            g.draw(new Canvas(one), 110, 440);
            k.drawBitmap(one, 10 + i * 119, 20, null);
        }
        save(all, "fits");
        g.remove(0);
        assertTrue("until it is certain", f.exists());
        g.tidy(java.util.Set.of(f.getName()));
        assertTrue("a layout has it", f.exists());
        g.tidy(java.util.Set.of());
        assertTrue(!f.exists());
    }

    private static File picture(File f, int color) throws Exception {
        f.getParentFile().mkdirs();
        Bitmap b = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888);
        b.eraseColor(color);
        try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 90, o); }
        return f;
    }

    private static int middle(Background g) {
        ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);      // it has faded in
        Bitmap b = Bitmap.createBitmap(90, 160, Bitmap.Config.ARGB_8888);
        g.draw(new Canvas(b), 90, 160);
        return b.getPixel(45, 80);
    }

    @Test public void aSlideshow() throws Exception {
        Desktop d = app.desktop();
        Background g = d.background;
        File dir = new File(app.getCacheDir(), "Slides"), two = picture(new File(dir, "2.png"), 0xFFFF0000);
        picture(new File(dir, "10.png"), 0xFF00FF00);
        picture(new File(dir, "More/1.png"), 0xFF0000FF);
        java.nio.file.Files.write(new File(dir, "3.jpg").toPath(), new byte[]{1, 2, 3});
        java.nio.file.Files.write(new File(dir, "notes.txt").toPath(), new byte[]{1, 2, 3});
        middle(g);
        g.folder(dir);
        until(() -> !g.slide.isEmpty());
        assertEquals(two.getPath(), g.slide);
        assertEquals("a slideshow moves", 60, g.every);
        ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(0xFFFF0000, middle(g));
        assertTrue(!g.fading());
        // numbers as numbers, and what isn't a picture is passed over
        g.next();
        until(() -> g.slide.endsWith("10.png"));
        assertEquals("the one that can't be opened is out", 3, g.count());
        g.next();
        until(() -> g.slide.endsWith("More/1.png"));
        // a new one joins in
        picture(new File(dir, "1.png"), 0xFFFFFF00);
        g.next();
        until(() -> g.slide.endsWith("Slides/1.png"));
        assertEquals(4, g.count());
        // kept over a restart, and with the layout
        Background again = new Background(app.getSharedPreferences("other", 0), app.getFilesDir());
        again.read(g.json().toString());
        assertEquals("folder", again.kind);
        assertEquals(0xFFFFFF00, middle(again));

        // the card is out: the picture stays, there is one line in the log, and it goes on when the card is back
        File gone = new File(app.getCacheDir(), "Gone");
        assertTrue(dir.renameTo(gone));
        for (int i = 0; i < 3; i++) { g.next(); until(() -> !g.busy()); }
        assertEquals("This folder isn't there now", g.problem());
        assertEquals(0xFFFFFF00, middle(g));
        int lines = 0;
        for (var e : d.log.entries()) if (e.message.contains("isn't there now")) { lines++; assertEquals("Notice", e.level.shown); }
        assertEquals(1, lines);
        assertTrue(gone.renameTo(dir));
        g.next();
        until(() -> g.problem() == null);
        until(() -> g.slide.endsWith("Slides/2.png"));

        // mixed: each once before any comes again
        g.mixed = true;
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < 4; i++) { String was = g.slide; g.next(); until(() -> !g.slide.equals(was)); seen.add(g.slide); }
        assertTrue(seen.size() >= 3);

        // the panel tells what it is
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.READ_MEDIA_IMAGES);
        WallpaperActivity a = Robolectric.buildActivity(WallpaperActivity.class).setup().get();
        View v = a.getWindow().getDecorView();
        press(find(v, "Background"));
        ShadowLooper.idleMainLooper();
        assertTrue(find(v, "Slideshow").isSelected());
        assertTrue(find(v, "Shuffle").isSelected());
        assertNotNull(find(v, "Change: minute"));
        save(draw(v, 1080, 2400), "slideshow");
        press(find(v, "Folder"));
        ShadowLooper.idleMainLooper();
        android.app.Dialog b = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View w = b.getWindow().getDecorView();
        until(() -> find(w, "5 pictures") != null);
        for (int i = 0; i < 15; i++) { draw(w, 1080, 2400); Thread.sleep(20); ShadowLooper.idleMainLooper(); }
        save(draw(w, 1080, 2400), "browser");
        press(find(w, "Use"));
        assertTrue(!b.isShowing());
        press(find(v, "Cancel"));
        assertNotNull(find(v, "Skins"));
    }

    @Test public void theGallery() throws Exception {
        Desktop d = app.desktop();
        d.adapt("HistogramW11", 200);
        File one = picture(new File(app.getCacheDir(), "one.png"), 0xFFFF0000), two = picture(new File(app.getCacheDir(), "two.png"), 0xFF00FF00);
        WallpaperActivity a = Robolectric.buildActivity(WallpaperActivity.class).setup().get();
        ShadowLooper.idleMainLooper(3, java.util.concurrent.TimeUnit.SECONDS);
        View v = a.getWindow().getDecorView();
        press(find(v, "Background"));
        press(find(v, "Pictures"));
        android.content.Intent i = org.robolectric.Shadows.shadowOf(a).getNextStartedActivityForResult().intent;
        assertEquals("android.provider.action.PICK_IMAGES", i.getAction());
        android.content.Intent got = new android.content.Intent();
        got.setClipData(android.content.ClipData.newRawUri("", android.net.Uri.fromFile(one)));
        got.getClipData().addItem(new android.content.ClipData.Item(android.net.Uri.fromFile(two)));
        a.onActivityResult(BackgroundPanel.PICTURES, android.app.Activity.RESULT_OK, got);
        until(() -> d.background.pictures.size() == 2);
        assertEquals(0xFF00FF00, middle(d.background));
        for (int k = 0; k < 10; k++) { Thread.sleep(20); ShadowLooper.idleMainLooper(); }
        save(draw(v, 1080, 2400), "strip");
        // a tap on a small one shows it
        java.util.ArrayList<View> small = new java.util.ArrayList<>();
        v.findViewsWithText(small, "Picture 1", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        small.get(0).performClick();
        assertEquals(0xFFFF0000, middle(d.background));
        press(find(v, "Done"));
        assertEquals(2, d.background.dir.list().length);
        // Cancel brings back what was there, and keeps no copies
        press(find(v, "Background"));
        press(find(v, "Remove"));
        assertEquals(1, d.background.pictures.size());
        a.onActivityResult(BackgroundPanel.PICTURES, android.app.Activity.RESULT_OK, new android.content.Intent().setData(android.net.Uri.fromFile(two)));
        until(() -> d.background.pictures.size() == 2);
        press(find(v, "Cancel"));
        assertEquals(java.util.List.of("1", "2"), d.background.pictures);
        assertEquals(2, d.background.dir.list().length);
        assertEquals(0xFFFF0000, middle(d.background));
    }

    @Test public void theFolderTree() throws Exception {
        Desktop d = app.desktop();
        d.adapt("HistogramW11", 200);
        File x = new File(d.skinsDir(), "Example/Media/Player");
        assertTrue(x.mkdirs());
        Files.write(new File(x, "player.ini").toPath(), "[Metadata]\nName=Player\nAuthor=Test\n[A]\nMeasure=RecycleManager\n[B]\nMeasure=CoreTemp\n[M]\nMeter=String\nText=x".getBytes());
        Files.write(new File(x, "small.ini").toPath(), "[M]\nMeter=String\nText=x".getBytes());
        d.add("Example\\Media\\Player", "small.ini");
        d.adapt("Example", 200);
        SkinsActivity a = Robolectric.buildActivity(SkinsActivity.class).setup().get();
        for (int i = 0; i < 100 && d.seen("Example\\Media\\Player", "small.ini") == null; i++) Thread.sleep(50);
        ShadowLooper.idleMainLooper();
        View v = a.getWindow().getDecorView();
        find(v, "HistogramW11").getClass();
        press(find(v, "Player"));
        assertNotNull(find(v, "Not on Android: RecycleManager, CoreTemp"));
        press(find(v, "NET"));
        press(find(v, "Drive"));
        save(draw(v, 1080, 2400), "tree");
        assertNotNull(find(v, "ethernet.ini"));
        a.details("Example\\Media\\Player", "player.ini");
        assertTrue(dialog().isShowing());
        dialog().dismiss();
        d.look("HistogramW11\\Time", "skin.ini");
        a.details("HistogramW11\\Time", "skin.ini");
        save(draw(dialog().getWindow().getDecorView(), 960, 1000), "details");
        dialog().dismiss();
        press(find(v, "ethernet.ini"));
        assertEquals("ethernet.ini", d.find("HistogramW11\\NET").file);
    }

    /** A suite that comes with an update waits in the list, and nothing on the screen changes. */
    /** An update of the app has one more skin in a suite. */
    @Test public void aNewSkinInASuite() throws Exception {
        Desktop d = app.desktop();
        d.delete("Drizzle\\Phone");
        d.delete("Drizzle\\Note");
        assertTrue("deleted is deleted", !new Desktop(app).all().containsKey("Drizzle\\Phone"));
        app.getSharedPreferences("drizzle", 0).edit().putStringSet("suites", java.util.Set.of("HistogramW11", "Drizzle")).commit();     // as 1.0.81 left it
        Desktop again = new Desktop(app);
        assertTrue(again.all().containsKey("Drizzle\\Phone"));
        assertTrue("that one was deleted before", !again.all().containsKey("Drizzle\\Note"));
    }

    @Test public void aNewDefaultSuite() throws Exception {
        Desktop d = app.desktop();
        assertEquals("only HistogramW11 is on the screen at first", 9, d.placed.size());
        d.delete("Drizzle");
        d.delete("HistogramW11\\RAM");
        assertEquals("deleted is deleted", 0, new Desktop(app).all().keySet().stream().filter(s -> s.startsWith("Drizzle")).count());
        app.getSharedPreferences("drizzle", 0).edit().remove("suites").apply();     // as an older version left it
        Desktop again = new Desktop(app);
        allShow(again, 8);
        assertEquals(15, again.all().keySet().stream().filter(s -> s.startsWith("Drizzle")).count());
        assertTrue(!again.all().containsKey("HistogramW11\\RAM"));
        Desktop.Placed p = again.add("Drizzle\\Weather", "");
        assertEquals("Tap to choose your city", p.skin.shown("Ask"));
        for (String s : new String[]{"Clock", "Music", "System", "Network", "Note", "Phone", "Controls", "Levels", "Alarm", "Apps", "Battery", "Steps", "Compass", "Spectrum"}) assertNotNull(s, again.add("Drizzle\\" + s, "").skin);
        // as many as fit on one screen
        java.util.List<String> few = java.util.List.of("Clock", "Weather", "Music", "Controls", "Alarm", "Steps");
        again.placed.removeIf(o -> o.config.startsWith("HistogramW11") || !few.contains(o.config.substring(o.config.indexOf('\\') + 1)));
        assertNotNull(again.newSuite());
        again.adapt("Drizzle", again.fitZoom("Drizzle"));
        for (Desktop.Placed o : again.placed) assertEquals("in the middle", 0.5f, o.x + o.shownWidth() / again.width / 2, 0.01f);
        Bitmap b = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888);
        again.draw(new Canvas(b));
        save(b, "drizzle-fits");
    }

    @Test public void layouts() throws Exception {
        Desktop d = app.desktop();
        d.adapt("HistogramW11", 200);
        d.background.kind = "color";
        d.layouts.save("Work", true);
        d.remove(d.find("HistogramW11\\CPU"));
        d.add("HistogramW11\\Time", "12.ini");
        d.placed.get(0).x = 0.4f;
        d.background.kind = "gradient";
        d.layouts.load("work");
        assertEquals(9, d.placed.size());
        assertEquals("skin.ini", d.find("HistogramW11\\Time").file);
        assertEquals(200, d.find("HistogramW11\\CPU").zoom, 0);
        assertEquals("color", d.background.kind);
        d.layouts.load(Layouts.BACKUP);
        assertEquals(8, d.placed.size());
        assertEquals("12.ini", d.find("HistogramW11\\Time").file);
        assertEquals("[Work]", d.layouts.names().toString());
        d.layouts.rename("Work", "Home");
        d.layouts.delete("Home");
        assertTrue(d.layouts.names().isEmpty());

        // one from Windows: variants by number, places off a phone's screen
        File w = new File(d.layoutsDir(), "Windows/Rainmeter.ini");
        assertTrue(w.getParentFile().mkdirs());
        Files.write(w.toPath(), "[Rainmeter]\nSkinPath=C:\\x\n[HistogramW11\\Time]\nActive=2\nWindowX=100%\nWindowY=2000@2\n[HistogramW11\\CPU]\nActive=0\n[Gone\\Skin]\nActive=1\n".getBytes());
        d.layouts.load("Windows");
        assertEquals(1, d.shown().size());
        assertEquals("24.ini", d.placed.get(0).file);
        assertTrue(d.placed.get(0).x * d.width + d.placed.get(0).shownWidth() <= d.width + 1);
        assertEquals(0.9f, Layouts.position("10%R", 1000), 0.001f);
        assertNotNull(Layouts.wrong("a/b"));
    }

    @Test public void packages() throws Exception {
        Desktop d = app.desktop();
        File f = PackageTest.pack(true, "RMSKIN.ini", "[rmskin]\nName=Two clocks\nAuthor=Test\nVersion=2\nLoadType=Skin\nLoad=Clocks\\Big\\a.ini",
                "Skins/Clocks/Big/a.ini", "[T]\nMeasure=Time\n[M]\nMeter=String\nMeasureName=T\nFontSize=40", "Layouts/Clock/Rainmeter.ini", "[Clocks\\Big]\nActive=1", "Plugins/64bit/Sound.dll", "MZ");
        SkinsActivity a = Robolectric.buildActivity(SkinsActivity.class, new Intent(Intent.ACTION_VIEW, android.net.Uri.fromFile(f))).setup().get();
        for (int i = 0; i < 100 && (dialog() == null || dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE) == null || dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).getText().length() == 0); i++) { Thread.sleep(50); ShadowLooper.idleMainLooper(); }
        save(draw(dialog().getWindow().getDecorView(), 960, 900), "install");
        dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        for (int i = 0; i < 100 && d.find("Clocks\\Big") == null; i++) { Thread.sleep(50); ShadowLooper.idleMainLooper(); }
        assertNotNull(d.find("Clocks\\Big"));
        assertEquals("Clocks", app.desktop().placed.get(d.placed.size() - 1).config.split("\\\\")[0]);
        assertEquals("[Clock]", d.layouts.names().toString());
    }

    private static File skin(File folder, String config, String text) throws IOException {
        File f = new File(folder, config.replace('\\', '/') + "/skin.ini");
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), text.getBytes("UTF-8"));
        return f;
    }
    private static final String WORD = "[M]\nMeter=String\nText=";
    /** The log without what is only told. */
    private static String problems(Desktop d) {
        return d.log.entries().stream().filter(e -> e.level == Log.Level.ERROR || e.level == Log.Level.WARNING).map(e -> e.source + ": " + e.message).collect(java.util.stream.Collectors.joining("\n"));
    }
    private static void allShow(Desktop d, int n) {
        assertEquals(n, d.shown().size());
        for (Desktop.Placed p : d.shown()) { assertNull(p.config, p.error); assertNotNull(p.config, p.skin); }
        assertEquals("", problems(d));
    }

    /** What happened on MikeLBN's phone with 1.0.32: a folder without the default skins, while those are on the screen. */
    @Test public void aFolderIsAdded() throws Exception {
        Desktop d = app.desktop();
        ShadowLooper.idleMainLooper();
        d.log.clear();
        File dir = Files.createTempDirectory("mine").toFile();
        skin(dir, "Mine\\Word", WORD + "hello");
        assertTrue(d.addFolder(dir));
        assertTrue("only once", !d.addFolder(dir));
        ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.SECONDS);
        allShow(d, 9);
        String id = Desktop.id("Mine\\Word", dir.getPath());
        d.add(id, "");
        allShow(d, 10);
        assertEquals("hello", d.find(id).skin.shown("M"));
        SkinsActivity a = Robolectric.buildActivity(SkinsActivity.class).setup().get();
        ShadowLooper.idleMainLooper();
        View v = a.getWindow().getDecorView();
        assertNotNull(find(v, "In the app"));
        assertNotNull(find(v, dir.getPath()));
        assertNotNull(find(v, "HistogramW11"));
        assertNotNull(find(v, "Mine"));
        save(draw(v, 1080, 1400), "two-folders");
        Desktop again = new Desktop(app);
        ShadowLooper.idleMainLooper();
        allShow(again, 10);
        assertEquals("hello", again.find(id).skin.shown("M"));
        // the default ones can go while it is there
        again.delete("HistogramW11\\RAM");
        assertEquals(9, again.shown().size());
        again.removeFolder(dir.getPath());
        again.removeFolder("");
        assertEquals(8, again.shown().size());
        assertTrue("its files stay", new File(dir, "Mine/Word/skin.ini").isFile());
        allShow(new Desktop(app), 8);
    }

    @Test public void theSameNameInTwoFolders() throws Exception {
        Desktop d = app.desktop();
        File dir = Files.createTempDirectory("mine").toFile();
        String text = WORD + "#V##W#\n[Variables]\n@Include=#SKINSPATH#HistogramW11\\@Resources\\v.inc\n";
        skin(dir, "HistogramW11\\CPU", text);
        File inc = new File(dir, "HistogramW11/@Resources/v.inc");
        inc.getParentFile().mkdirs();
        Files.write(inc.toPath(), "[Variables]\nV=mine\nW=".getBytes());
        assertTrue(d.addFolder(dir));
        ShadowLooper.idleMainLooper();
        d.log.clear();
        String id = Desktop.id("HistogramW11\\CPU", dir.getPath());
        assertNull("nothing is swapped", d.find(id));
        d.add(id, "");
        d.setZoom(d.find(id), 170);
        d.save();
        allShow(d, 10);
        Desktop.Placed own = d.find("HistogramW11\\CPU"), mine = d.find(id);
        assertTrue(own != mine);
        assertEquals("mine", mine.skin.shown("M"));
        app.drizzle.engine.Skin before = own.skin;
        mine.skin.run("[!WriteKeyValue Variables W new S:\\Skins\\HistogramW11\\@Resources\\v.inc][!Refresh HistogramW11\\CPU]", null);
        ShadowLooper.idleMainLooper();
        assertEquals("a name means the one in the same folder", "minenew", d.find(id).skin.shown("M"));
        assertTrue(before == d.find("HistogramW11\\CPU").skin);
        // layouts and restarts keep them apart
        d.layouts.save("Both", false);
        d.remove(d.find(id));
        d.layouts.load("Both");
        allShow(d, 10);
        assertEquals("minenew", d.find(id).skin.shown("M"));
        assertEquals(170, d.find(id).zoom, 0);
        Desktop again = new Desktop(app);
        allShow(again, 10);
        assertEquals("minenew", again.find(id).skin.shown("M"));
        again.remove(again.find("HistogramW11\\CPU"));
        assertEquals("minenew", again.find(id).skin.shown("M"));
    }

    @Test public void theFolderGoesAndComes() throws Exception {
        Desktop d = app.desktop();
        File dir = Files.createTempDirectory("card").toFile(), away = new File(dir.getPath() + "-out");
        for (int i = 0; i < 5; i++) skin(dir, "Mine\\S" + i, "[Rainmeter]\nUpdate=1000\n" + WORD + i);
        d.addFolder(dir);
        for (int i = 0; i < 5; i++) d.add(Desktop.id("Mine\\S" + i, dir.getPath()), "");
        d.find(Desktop.id("Mine\\S2", dir.getPath())).x = 0.3f;
        d.save();
        Desktop.Screen s = () -> { };
        d.show(s);
        ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS);
        d.log.clear();
        assertTrue(dir.renameTo(away));
        ShadowLooper.idleMainLooper(12, java.util.concurrent.TimeUnit.SECONDS);
        allShow(d, 9);
        assertEquals("one line for all of them", 1, d.log.entries().stream().filter(e -> e.source.isEmpty()).count());
        d.draw(new Canvas(Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)));
        // a restart, a layout and a refresh without it lose nothing
        d.layouts.save("Out", false);
        d.refreshAll();
        d.layouts.load("Out");
        Desktop again = new Desktop(app);
        ShadowLooper.idleMainLooper();
        allShow(again, 9);
        assertEquals(14, again.placed.size());
        assertTrue(away.renameTo(dir));
        ShadowLooper.idleMainLooper(12, java.util.concurrent.TimeUnit.SECONDS);
        allShow(d, 14);
        assertEquals("2", d.find(Desktop.id("Mine\\S2", dir.getPath())).skin.shown("M"));
        assertEquals("in its place", 0.3f, d.find(Desktop.id("Mine\\S2", dir.getPath())).x, 0.001f);
        d.gone(s);
        // one file
        assertTrue(new File(dir, "Mine/S1/skin.ini").delete());
        d.refreshAll();
        ShadowLooper.idleMainLooper();
        allShow(d, 13);
        // empty, unreadable, and a layout of somebody else
        d.addFolder(Files.createTempDirectory("empty").toFile());
        d.addFolder(new File(dir, "nowhere"));
        new File(d.layoutsDir(), "Other").mkdirs();
        Files.write(new File(d.layoutsDir(), "Other/Rainmeter.ini").toPath(), "[illustro\\Clock]\nActive=1\n[illustro\\Disk]\nActive=2\n[HistogramW11\\CPU]\nActive=1".getBytes());
        d.log.clear();
        d.layouts.load("Other");
        ShadowLooper.idleMainLooper();
        allShow(d, 1);
        assertEquals(1, d.log.entries().stream().filter(e -> e.source.isEmpty()).count());
        SkinsActivity a = Robolectric.buildActivity(SkinsActivity.class).setup().get();
        ShadowLooper.idleMainLooper();
        assertNotNull(find(a.getWindow().getDecorView(), "No skins in this folder"));
        assertNotNull(find(a.getWindow().getDecorView(), "This folder isn't there now"));
    }

    /** Up to 1.0.32 a chosen folder took the place of the built-in one. */
    @Test public void updateFrom1032() throws Exception {
        File dir = Files.createTempDirectory("mine").toFile();
        skin(dir, "Mine\\Word", WORD + "hello");
        skin(dir, "HistogramW11\\RAM", WORD + "changed");
        app.desktop();      // unpacks the default skins
        app.getSharedPreferences("drizzle", 0).edit().clear().putString("skins", dir.getPath())
                .putString("zooms", "{\"mine\":150,\"histogramw11\":200}")
                .putString("arranged", "{\"each\":[{\"w\":1080,\"h\":2400,\"skins\":{\"mine\\\\word\":[108,240,150],\"histogramw11\\\\cpu\":[54,1200,200],\"histogramw11\\\\ram\":[540,1200,200]}}]}")
                .putString("layout", "[{\"config\":\"Mine\\\\Word\",\"file\":\"skin.ini\",\"x\":0.1,\"y\":0.1,\"zoom\":150},{\"config\":\"HistogramW11\\\\CPU\",\"file\":\"skin.ini\",\"x\":0.05,\"y\":0.5,\"zoom\":200},{\"config\":\"HistogramW11\\\\RAM\",\"file\":\"skin.ini\",\"x\":0.5,\"y\":0.5,\"zoom\":200}]").apply();
        for (int i = 0; i < 2; i++) {
            Desktop d = new Desktop(app);
            d.size(1080, 2400);
            ShadowLooper.idleMainLooper();
            allShow(d, 3);
            assertEquals(2, d.folders().size());
            assertEquals("hello", d.find(Desktop.id("Mine\\Word", dir.getPath())).skin.shown("M"));
            assertEquals("changed", d.find(Desktop.id("HistogramW11\\RAM", dir.getPath())).skin.shown("M"));
            assertNotNull("back from the built-in folder", d.find("HistogramW11\\CPU"));
            assertEquals(0.5f, d.find(Desktop.id("HistogramW11\\RAM", dir.getPath())).x, 0.001f);
            assertEquals(150, d.find(Desktop.id("Mine\\Word", dir.getPath())).zoom, 0);
            assertNull(d.newSuite());
        }
    }

    /** Picking a suite itself, and not the folder around it. */
    @Test public void aSuiteAsTheFolder() throws Exception {
        Desktop d = app.desktop();
        File dir = Files.createTempDirectory("top").toFile();
        skin(dir, "Mine\\Word", "[Variables]\n@Include=#@#v.inc\n" + WORD + "#V#");
        skin(dir, "Other\\Word", WORD + "no");
        new File(dir, "Mine/@Resources").mkdirs();
        Files.write(new File(dir, "Mine/@Resources/v.inc").toPath(), "[Variables]\nV=yes".getBytes());
        File suite = new File(dir, "Mine");
        d.addFolder(suite);
        String id = Desktop.id("Mine\\Word", suite.getPath());
        assertEquals("[" + id + "]", d.all().keySet().stream().filter(s -> s.contains("|")).collect(java.util.stream.Collectors.toList()).toString());
        d.add(id, "");
        assertEquals("yes", d.find(id).skin.shown("M"));
        assertEquals("yes", new Desktop(app).find(id).skin.shown("M"));
    }

    @Test public void anEmptyLayout() throws Exception {
        Desktop d = app.desktop();
        d.size(1080, 2400);
        d.background.kind = "color";
        WallpaperActivity a = Robolectric.buildActivity(WallpaperActivity.class).setup().get();
        ShadowLooper.idleMainLooper(3, java.util.concurrent.TimeUnit.SECONDS);
        dialog().dismiss();
        View v = a.getWindow().getDecorView();
        press(find(v, "Layouts"));
        ShadowLooper.idleMainLooper();
        press(find(dialog().getWindow().getDecorView(), "New empty layout"));
        ShadowLooper.idleMainLooper();
        field(dialog().getWindow().getDecorView()).setText("Blank");
        dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals("[Blank]", d.layouts.names().toString());
        assertEquals(0, d.placed.size());
        d.size(2400, 1080);
        assertEquals(0, d.placed.size());
        assertEquals("color", d.background.kind);
        d.keep();
        Desktop again = new Desktop(app);
        again.size(1080, 2400);
        assertEquals("still empty after a restart", 0, again.placed.size());
        Desktop.Placed p = again.add("HistogramW11\\CPU", "");
        assertTrue(p.x < 0.2f && p.y < 0.2f);
        again.size(2400, 1080);
        assertEquals(1, again.shown().size());
        again.layouts.load("Blank");
        assertEquals(0, again.placed.size());
        d.layouts.load(Layouts.BACKUP);
        assertEquals("", problems(d));
    }

    /** Taps what has this text, or what it is in. */
    private static void press(View v) { while (!v.hasOnClickListeners()) v = (View) v.getParent(); v.performClick(); }
    private static TextView find(View v, String text) {
        if (v instanceof TextView && text.contentEquals(((TextView) v).getText())) return (TextView) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { TextView t = find(((ViewGroup) v).getChildAt(i), text); if (t != null) return t; }
        return null;
    }

    @Test public void skinsOpenThings() throws Exception {
        Desktop d = app.desktop();
        d.run(null, "S:\\Skins\\HistogramW11\\@Resources\\main.inc", "");
        Intent i = Shadows.shadowOf(app).getNextStartedActivity();
        assertEquals(EditActivity.class.getName(), i.getComponent().getClassName());
        EditActivity e = Robolectric.buildActivity(EditActivity.class, i).setup().get();
        assertTrue(!e.isFinishing());
        View v = e.getWindow().getDecorView();
        draw(v, 1080, 1800);
        save(draw(v, 1080, 1800), "editor");
        d.run(null, "taskmgr", "");
        assertEquals(android.provider.Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS, Shadows.shadowOf(app).getNextStartedActivity().getAction());
        d.run(null, "C:", "");
        assertNotNull(Shadows.shadowOf(app).getNextStartedActivity());
    }

    /** Programs of Windows that a phone has as an app, or as a page of its settings. */
    @Test public void skinsStartPrograms() throws Exception {
        Desktop d = app.desktop();
        org.robolectric.shadows.ShadowPackageManager m = Shadows.shadowOf(app.getPackageManager());
        for (String[] a : new String[][]{{"org.mozilla.firefox", "Firefox"}, {"com.discord", "Chat for games"}, {"com.google.android.calculator", "Calculator"}}) {
            android.content.pm.ActivityInfo i = new android.content.pm.ActivityInfo();
            i.packageName = a[0];
            i.name = a[0] + ".Main";
            i.nonLocalizedLabel = a[1];
            i.applicationInfo = new android.content.pm.ApplicationInfo();
            i.applicationInfo.packageName = a[0];
            android.content.pm.ResolveInfo r = new android.content.pm.ResolveInfo();
            r.activityInfo = i;
            r.nonLocalizedLabel = a[1];
            m.addResolveInfoForIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), r);
        }
        String[][] want = {{"C:\\Program Files\\Mozilla Firefox\\firefox.exe", "", "org.mozilla.firefox"}, {"firefox", "\"https://example.com/a\"", "https://example.com/a"}, {"C:\\Users\\x\\Discord\\Discord.exe", "--start", "com.discord"}, {"https://example.com", "", "https://example.com"},
                {"www.example.com", "", "http://www.example.com"}, {"spotify:user", "", "spotify:user"}, {"mailto:a@example.com", "", "mailto:a@example.com"}, {"calc.exe", "", "APP_CALCULATOR"}, {"mmsys.cpl", "", "SOUND_SETTINGS"}, {"control.exe", "timedate.cpl", "DATE_SETTINGS"}, {"ms-settings:network-wifi", "", "WIFI_SETTINGS"},
                {"control", "", "android.settings.SETTINGS"} };
        for (String[] w : want) {
            d.run(null, w[0], w[1]);
            Intent i = Shadows.shadowOf(app).getNextStartedActivity();
            assertNotNull(w[0], i);
            assertTrue(w[0] + ": " + i + " " + i.getSelector(), (i + " " + i.getSelector() + " " + i.getDataString()).contains(w[2]));
            while (Shadows.shadowOf(app).getNextStartedActivity() != null);
        }
        for (String none : new String[]{"cmd.exe", "C:\\Tools\\Nothing.exe", "C:\\Windows\\System32\\rundll32.exe"}) {
            d.run(null, none, "");
            assertNull(none, Shadows.shadowOf(app).getNextStartedActivity());
            assertTrue(d.log.entries().get(0).message.contains("Android has no"));
        }
    }

    /** The skins that come with the app are the user's like any others. */
    @Test public void theDefaultsCanGo() throws Exception {
        Desktop d = app.desktop();
        d.delete("HistogramW11\\RAM");
        assertNull(d.find("HistogramW11\\RAM"));
        assertEquals(8, d.placed.size());
        assertEquals("an update doesn't bring it back", 8, new Desktop(app).placed.size());
        d.delete("HistogramW11");
        assertEquals(0, d.placed.size());
        Desktop again = new Desktop(app);
        assertEquals(15, again.placed.size() + again.all().size());
        assertNull(again.newSuite());
        File mine = new File(again.skinsDir(), "Mine/a.ini");
        assertTrue(mine.getParentFile().mkdirs());
        Files.write(mine.toPath(), "[M]\nMeter=String\nText=x".getBytes());
        again.add("Mine", "a.ini");
        again.startOver();
        assertEquals(9, again.placed.size());
        assertTrue("nothing else is touched", mine.isFile());
        d.delete("");
        d.delete("..\\..");
        assertTrue(again.skinsDir().isDirectory() && app.getFilesDir().isDirectory());
    }

    @Test public void deletingInTheTree() throws Exception {
        Desktop d = app.desktop();
        d.adapt("HistogramW11", 200);
        SkinsActivity a = Robolectric.buildActivity(SkinsActivity.class).setup().get();
        ShadowLooper.idleMainLooper();
        View v = a.getWindow().getDecorView();
        d.delete("Drizzle");
        v.findViewWithTag("HistogramW11/more").performClick();
        ShadowLooper.idleMainLooper();
        View sheet = dialog().getWindow().getDecorView();
        save(draw(sheet, 960, 620), "folder");
        assertNotNull(find(sheet, "Unload"));
        press(find(sheet, "Delete"));
        ShadowLooper.idleMainLooper();
        dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertNotNull(find(v, "No skins in this folder"));
        assertEquals(0, d.placed.size());
    }

    @Test public void typingIntoASkin() throws Exception {
        Desktop d = app.desktop();
        d.delete("HistogramW11");
        File f = new File(d.skinsDir(), "Note/n.ini");
        assertTrue(f.getParentFile().mkdirs());
        Files.write(f.toPath(), "[E]\nMeter=TextEdit\nW=200\nH=30\nPlaceholderText=Type here\nMaxLength=20".getBytes());
        Desktop.Placed p = d.add("Note", "n.ini");
        d.tap(p.x * d.width + 5, p.y * d.height + 5);
        Intent i = Shadows.shadowOf(app).getNextStartedActivity();
        assertEquals(AskActivity.class.getName(), i.getComponent().getClassName());
        AskActivity a = Robolectric.buildActivity(AskActivity.class, i).setup().get();
        android.widget.EditText e = field(dialog().getWindow().getDecorView());
        assertEquals("Type here", e.getHint().toString());
        e.setText("milk and bread");
        save(draw(dialog().getWindow().getDecorView(), 960, 700), "ask");
        dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals("milk and bread", p.skin.shown("E"));
        assertTrue(a.isFinishing());
        assertEquals(0, d.questions.size());
    }

    @Test public void music() throws Exception {
        Desktop d = app.desktop();
        d.adapt("HistogramW11", 200);
        File f = new File(d.skinsDir(), "Music/m.ini");
        assertTrue(f.getParentFile().mkdirs());
        Files.write(f.toPath(), "[P]\nMeasure=NowPlaying\nPlayerType=Title\n[M]\nMeter=String\nMeasureName=P".getBytes());
        assertNull("nothing is asked for before a skin needs it", d.wantsMusic);
        Desktop.Placed p = d.add("Music", "m.ini");
        assertEquals("Music", d.wantsMusic);
        assertEquals("–", p.skin.shown("M"));
        d.setSuiteZoom("Music", 100);
        WallpaperActivity a = Robolectric.buildActivity(WallpaperActivity.class).setup().get();
        ShadowLooper.idleMainLooper(3, java.util.concurrent.TimeUnit.SECONDS);
        assertTrue(dialog().isShowing());
        save(draw(dialog().getWindow().getDecorView(), 960, 900), "music");
        dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertTrue(Shadows.shadowOf(a).getNextStartedActivity().getAction().contains("NOTIFICATION_LISTENER"));
        // back without it: once more, about what may be in the way, and then never again
        a.onPause();
        a.onResume();
        ShadowLooper.idleMainLooper(3, java.util.concurrent.TimeUnit.SECONDS);
        assertNotNull(find(dialog().getWindow().getDecorView(), "Did Android block it?"));
        save(draw(dialog().getWindow().getDecorView(), 960, 900), "music-blocked");
        dialog().dismiss();
        android.app.Dialog last = dialog();
        a.onPause();
        a.onResume();
        ShadowLooper.idleMainLooper(3, java.util.concurrent.TimeUnit.SECONDS);
        assertTrue("only once", last == dialog() && !last.isShowing());
    }

    @Test public void landscapes() throws Exception {
        Desktop d = app.desktop();
        Background g = d.background;
        assertEquals("nobody's background changes", "gradient", g.kind);
        for (int k = 0; k < Landscape.NAMES.length; k++) {
            g.kind = "landscape";
            g.show(k);
            for (int[] s : new int[][]{{1080, 2400}, {3840, 2160}}) {
                Bitmap b = Bitmap.createBitmap(s[0], s[1], Bitmap.Config.ARGB_8888);
                g.draw(new Canvas(b), s[0], s[1]);
                save(b, "landscape-" + k + (s[0] > s[1] ? "-tv" : ""));
                for (int y : new int[]{0, s[1] - 1}) for (int shift = 0; shift < 24; shift += 8)       // the sky is dithered
                    assertEquals("no edge is left open", b.getPixel(s[0] / 2, y) >> shift & 255, b.getPixel(y == 0 ? 0 : s[0] - 1, y) >> shift & 255, 4);
                int sun = 0;
                for (int x = 0; x < s[0]; x += 8) for (int y = 0; y < s[1] / 2; y += 8) if (b.getPixel(x, y) == 0xFFFFECBE) sun++;
                double r = 90.0 * Math.max(s[0] / 1600.0, s[1] / 1000.0) / 8;
                assertEquals("the whole sun shows", Math.PI * r * r, sun, r * 8);
            }
        }
        // one after the other, without a folder
        g.show(4);
        g.every = 10;
        WallpaperActivity a = Robolectric.buildActivity(WallpaperActivity.class).setup().get();
        View v = a.getWindow().getDecorView();
        draw(v, 1080, 2400);
        g.next();
        for (int i = 0; i < 50 && g.scene != 0; i++) { Thread.sleep(50); ShadowLooper.idleMainLooper(); }
        assertEquals(0, g.scene);
        press(find(v, "Background"));
        ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
        save(draw(v, 1080, 2400), "landscape-panel");
        assertNotNull(find(v, "Change: 10 seconds"));
        press(find(v, "Done"));
        assertEquals("landscape", new Background(d.prefs, app.getFilesDir()).kind);
    }

    private void sized(int id, int w, int h) {
        android.os.Bundle o = new android.os.Bundle();
        o.putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w);
        o.putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h);
        android.appwidget.AppWidgetManager.getInstance(app).updateAppWidgetOptions(id, o);
    }
    private static Bitmap picture(View widget) { return ((android.graphics.drawable.BitmapDrawable) ((android.widget.ImageView) widget.findViewById(R.id.picture)).getDrawable()).getBitmap(); }
    private static String at(Desktop.Placed p, Desktop d) { return Math.round(p.x * d.width) + "," + Math.round(p.y * d.height) + " " + Math.round(p.zoom) + "%"; }
    private static void wait(int seconds) { ShadowLooper.idleMainLooper(seconds, java.util.concurrent.TimeUnit.SECONDS); }

    /** A widget is an area with skins of its own, each with its place and size. */
    @Test public void widgets() throws Exception {
        Shadows.shadowOf(app.getPackageManager()).setSystemFeature(android.content.pm.PackageManager.FEATURE_APP_WIDGETS, true);
        org.robolectric.shadows.ShadowAppWidgetManager home = Shadows.shadowOf(android.appwidget.AppWidgetManager.getInstance(app));
        assertTrue(!Widgets.any(app));
        int one = home.createWidget(WidgetProvider.class, R.layout.widget), two = home.createWidget(WidgetProvider.class, R.layout.widget);
        assertTrue(Widgets.any(app));
        sized(one, 300, 200);
        sized(two, 300, 200);
        File skins = new File(app.getFilesDir(), "Skins");
        String w = "[Rainmeter]\nUpdate=1000\n[Variables]\nN=0\n[C]\nMeasure=Calc\nFormula=C+1\n[Slow]\nMeasure=Calc\nFormula=Slow+1\nUpdateDivider=30\n"
                + "[M]\nMeter=Image\nSolidColor=200,0,0\nW=100\nH=50\n"
                + "[B]\nMeter=Image\nSolidColor=0,200,0\nX=100\nW=50\nH=50\nLeftMouseUpAction=[!SetVariable N (#N#+1)][!UpdateMeter T][!Redraw]\n"
                + "[T]\nMeter=String\nDynamicVariables=1\nText=#N#\n[S]\nMeter=String\nMeasureName=Slow\nY=30";
        File f = skin(skins, "W", w);
        skin(skins, "V", w.replace("200,0,0", "0,0,200"));
        // what 1.0.64 left: one skin that filled its widget, and the other widget once a minute
        Widgets all = app.widgets();
        all.gone(two);
        app.getSharedPreferences("drizzle", 0).edit().putString("widgets", "{\"" + two + "\":{\"config\":\"W\",\"file\":\"skin.ini\",\"folder\":\"\",\"live\":false}}").commit();
        all.start();
        wait(2);
        assertEquals(2, all.all().size());
        assertEquals("Tap to add skins", ((TextView) home.getViewFor(one).findViewById(R.id.text)).getText().toString());
        assertEquals("the skins on the wallpaper aren't loaded for widgets", 0, all.desk.placed.size());
        Widget a = all.get(one), b = all.get(two);
        assertEquals("the skin of 1.0.64 stays, as big as it may be", "75,175 500%", at(b.find("W"), b));
        assertTrue(a.live && !b.live);

        // several skins, each at its own size
        Desktop d = app.desktop();
        d.add("W", "skin.ini");
        d.setZoom(d.find("W"), 150);
        a.setSuiteZoom("W", 200);
        Desktop.Placed red = a.add("W", "skin.ini"), blue = a.add("V", "skin.ini");
        assertEquals("0,0 200%", at(red, a));
        assertEquals("where there is room", "314,0 100%", at(blue, a));
        blue.x = 400f / 900; blue.y = 300f / 600;
        a.setZoom(blue, 300);
        a.save();
        wait(2);
        View v = home.getViewFor(one);
        Bitmap p = picture(v);
        assertEquals("the whole area", "900x600", p.getWidth() + "x" + p.getHeight());
        assertEquals(0xFFC80000, p.getPixel(150, 90));
        assertEquals(0xFF00C800, p.getPixel(250, 50));
        assertEquals(0xFF0000C8, p.getPixel(650, 440));
        assertEquals("the wallpaper shows between them", 0, p.getPixel(350, 50));
        assertEquals("and the wallpaper's own skins stay as they are", 150, d.find("W").zoom, 0);
        // the first three are for taps next to the skins
        View area = v.findViewById(R.id.a3), area2 = v.findViewById(R.id.a4);
        assertEquals("450,300,0,0", v.findViewById(R.id.a2).getPaddingLeft() + "," + v.findViewById(R.id.a2).getPaddingTop() + "," + v.findViewById(R.id.a2).getPaddingRight() + "," + v.findViewById(R.id.a2).getPaddingBottom());
        assertEquals("a small one has room for a finger", "176,0,576,476", area.getPaddingLeft() + "," + area.getPaddingTop() + "," + area.getPaddingRight() + "," + area.getPaddingBottom());
        assertEquals("700,300,50,150", area2.getPaddingLeft() + "," + area2.getPaddingTop() + "," + area2.getPaddingRight() + "," + area2.getPaddingBottom());
        assertEquals(View.GONE, v.findViewById(R.id.a5).getVisibility());

        // a tap reaches the right skin, and only this widget's
        assertTrue(v.findViewById(R.id.t4).hasOnClickListeners());
        int[] s = a.spots().get(1);
        new WidgetProvider().onReceive(app, new Intent(app, WidgetProvider.class).setAction(WidgetProvider.TAP).setData(android.net.Uri.parse("drizzle://widget/" + one + "/" + s[4] + "/" + s[5])));       // what it sends
        wait(1);
        assertEquals("1", blue.skin.shown("T"));
        assertEquals("0", red.skin.shown("T"));
        assertEquals("0", b.find("W").skin.shown("T"));
        assertEquals("0", d.find("W").skin.shown("T"));
        a.front(red.skin, true);
        red.x = 500f / 900; red.y = 280f / 600;
        a.save();
        assertEquals("what is behind another skin can't be tapped", 1, a.spots().size());
        red.x = red.y = 0;
        a.save();

        // another size leaves the skins alone, also when they don't fit for a while
        sized(one, 200, 100);
        all.again(one);
        wait(2);
        assertEquals("600x300", picture(home.getViewFor(one)).getWidth() + "x" + picture(home.getViewFor(one)).getHeight());
        assertEquals("0,0 200%", at(red, a));
        assertEquals("400,300 300%", at(blue, a));
        sized(one, 350, 250);
        all.again(one);
        wait(2);
        assertEquals("1050x750", picture(home.getViewFor(one)).getWidth() + "x" + picture(home.getViewFor(one)).getHeight());
        assertEquals("0,0 200%", at(red, a));
        assertEquals("400,300 300%", at(blue, a));

        // once a minute, what is due every so many updates still comes
        Skin slow = b.find("W").skin;
        String was = slow.shown("S");
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(60));
        boolean[] done = {false};
        all.minute(() -> done[0] = true);
        wait(8);
        assertTrue(done[0]);
        assertEquals("" + (Integer.parseInt(was) + 1), slow.shown("S"));

        // a file goes and comes back
        Files.move(f.toPath(), new File(skins, "W/away").toPath());
        d.refreshAll();
        for (int i = 0; i < 3; i++) { all.minute(() -> {}); wait(2); }
        assertEquals("Not there now: W", ((TextView) home.getViewFor(two).findViewById(R.id.text)).getText().toString());
        assertEquals("the other one stays", 0xFF0000C8, picture(home.getViewFor(one)).getPixel(650, 440));
        assertEquals("one for each widget", 2, d.log.entries().stream().filter(e -> e.message.contains("back in the widget")).count());
        assertEquals(0, d.log.entries().stream().filter(e -> e.level == Log.Level.ERROR).count());
        Files.move(new File(skins, "W/away").toPath(), f.toPath());
        all.minute(() -> {});
        wait(2);
        assertNotNull(a.find("W").skin);

        // after a restart they are as they were
        Widgets again = new Desktop(app, false).widgets;
        again.start();
        assertEquals("0,0 200%", at(again.get(one).find("W"), again.get(one)));
        assertEquals("400,300 300%", at(again.get(one).find("V"), again.get(one)));
        assertEquals("75,175 500%", at(again.get(two).find("W"), again.get(two)));
        assertTrue(again.get(one).live && !again.get(two).live);
        all.gone(one);
        assertEquals(0, app.getSharedPreferences(Widget.file(one), 0).getAll().size());
    }

    /** Its page is the app's first one, for the area. */
    /** Where a chosen font's name goes in a skin's text. */
    @Test public void fontInTheText() {
        String s = "[Variables]\nFont=Arial\nFontSize=12\n[A]\nMeter=String\nFontFace = Segoe UI\nInlineSetting2=Face | Old One \n[C]\nMeter=String\nStyle=X\n[D]\nFontFace=[#Font]\n[E]\nFontFace=#Lost#\n[B]\nFontFace=#Font#\nText=The face=\nFontFace=";
        String[][] all = {{"Font=A", "Arial"}, {"FontFace = S", "Segoe UI"}, {"Setting2=F", "Old One"}, {"FontFace=#Fo", "Arial"}, {"FontFace=[#Fo", "Arial"}, {"FontFace=#Lo", "#Lost#"}, {"[A", "Segoe UI"}, {"Style=X", null}, {"Size=12", ""}, {"Text=The", ""}};
        for (String[] x : all) {
            int[] at = EditActivity.place(s, s.indexOf(x[0]) + x[0].length() - 1);
            assertEquals(x[0], x[1] == null ? 1 : 0, at[2]);
            if (x[1] != null) assertEquals(x[1], s.substring(at[0], at[1])); else assertTrue(x[0], at[0] == s.length() || s.charAt(at[0]) == '\n');
        }
        int[] at = EditActivity.place(s, s.length());
        assertTrue(at[2] == 0 && at[0] == s.length() && at[1] == s.length());
        assertEquals("nothing to put it into", 0, EditActivity.place("", 0)[2]);
    }

    /** Round corners cut the background and the skins, smoothly, and only in widgets with a background. */
    private void cornersOf(Widget w) throws Exception {
        String was = w.background.json().toString();
        assertTrue("nothing new in what is saved without them", !was.contains("corners"));
        w.background.kind = "color";
        w.background.color = 0xFFFFFFFF;
        w.background.corners = 60;
        for (Desktop.Placed p : w.placed) p.x = p.y = 0;
        Bitmap b = Bitmap.createBitmap(w.width, w.height, Bitmap.Config.ARGB_8888);
        w.draw(new android.graphics.Canvas(b));
        save(b, "widget-corners");
        int r = w.width - 1, l = w.height - 1, soft = 0;
        for (int[] p : new int[][]{{0, 0}, {r, 0}, {0, l}, {r, l}, {10, 10}, {r - 10, l - 10}}) assertEquals(p[0] + " " + p[1], 0, b.getPixel(p[0], p[1]) >>> 24);
        for (int[] p : new int[][]{{r / 2, l}, {r / 2, 0}, {0, l / 2}, {r, l / 2}, {r - 20, l - 20}}) assertEquals(p[0] + " " + p[1], 255, b.getPixel(p[0], p[1]) >>> 24);
        for (int x = 0; x < 60; x++) { int k = b.getPixel(x, 12) >>> 24; if (k > 0 && k < 255) soft++; }
        assertTrue("smooth", soft > 0);
        // more than there is room for makes half circles, and it is kept with the background
        w.background.corners = 5000;
        b.eraseColor(0);
        w.draw(new android.graphics.Canvas(b));
        assertEquals(255, b.getPixel(r / 2, l / 2) >>> 24);
        String kept = w.background.json().toString();
        w.background.read(was);
        assertEquals(0, w.background.corners);
        w.background.read(kept);
        assertEquals(5000, w.background.corners);
        w.background.corners = 0;
        // see-through: only the background, not the skins, and never the wallpaper
        w.background.clearness = 40;
        b.eraseColor(0);
        w.background.draw(new android.graphics.Canvas(b), w.width, w.height);
        assertEquals(153, b.getPixel(r / 2, l / 2) >>> 24);
        b.eraseColor(0);
        w.draw(new android.graphics.Canvas(b));
        save(b, "widget-clear");
        kept = w.background.json().toString();
        w.background.read(was);
        assertEquals(0, w.background.clearness);
        w.background.read(kept);
        assertEquals(40, w.background.clearness);
        String own = app.desktop().background.json().toString();
        app.desktop().background.read(kept);
        app.desktop().background.draw(new android.graphics.Canvas(b), w.width, w.height);
        assertEquals(255, b.getPixel(r / 2, l / 2) >>> 24);
        app.desktop().background.read(own);
        w.background.kind = "none";
        assertTrue(!w.background.round());
        w.background.read(was);
        // the wallpaper has the whole screen
        app.desktop().background.corners = 60;
        assertTrue(!app.desktop().background.round());
        app.desktop().background.corners = 0;
    }

    @Test public void widgetPage() throws Exception {
        Shadows.shadowOf(app.getPackageManager()).setSystemFeature(android.content.pm.PackageManager.FEATURE_APP_WIDGETS, true);
        org.robolectric.shadows.ShadowAppWidgetManager home = Shadows.shadowOf(android.appwidget.AppWidgetManager.getInstance(app));
        int id = home.createWidget(WidgetProvider.class, R.layout.widget);
        sized(id, 340, 260);
        Desktop d = app.desktop();
        for (String s : new String[]{"HistogramW11", "Drizzle"}) d.setSuiteZoom(s, 200);
        int on = d.placed.size();
        Widget w = d.widgets.get(id);
        WidgetActivity a = Robolectric.buildActivity(WidgetActivity.class, w.page(WidgetActivity.class)).setup().get();
        View page = a.getWindow().getDecorView();
        save(draw(page, 1080, 2400), "widget-empty");
        for (String s : new String[]{"Skins", "Layouts", "Background", "Live"}) assertNotNull(s, find(page, s));

        SkinsActivity l = Robolectric.buildActivity(SkinsActivity.class, w.page(SkinsActivity.class)).setup().get();
        assertNotNull(find(l.getWindow().getDecorView(), "In the widget"));
        l.onPause();
        l.onStop();
        w.add("Drizzle\\Clock", "Clock.ini");
        w.add("Drizzle\\System", "System.ini");
        assertEquals("the wallpaper keeps its own", on, d.placed.size());
        for (Desktop.Placed p : w.placed) assertTrue(p.config + " fits", p.x >= 0 && p.y >= 0 && p.x * w.width + p.shownWidth() <= w.width + 1 && p.y * w.height + p.shownHeight() <= w.height + 1);
        save(draw(page, 1080, 2400), "widget-page");

        // drag one
        DeskView v = a.view;
        Desktop.Placed p = w.find("Drizzle\\System");
        float x0 = p.x * w.width, y0 = p.y * w.height, left = (v.getWidth() - w.width) / 2f, top = (v.getHeight() - w.height) / 2f;
        long t = android.os.SystemClock.uptimeMillis();
        float fx = left + x0 + 30, fy = top + y0 + 30;
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, fx, fy, 0));
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 50, android.view.MotionEvent.ACTION_MOVE, fx + 137, fy - 91, 0));
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 60, android.view.MotionEvent.ACTION_UP, fx + 137, fy - 91, 0));
        assertTrue("it went along", Math.abs(p.x * w.width - x0 - 137) < 60 && Math.abs(p.y * w.height - y0 + 91) < 60);
        save(draw(page, 1080, 2400), "widget-chosen");
        assertTrue("the dot isn't Android's way back", v.getSystemGestureExclusionRects().get(0).contains((int) (left + p.x * w.width + p.shownWidth()), (int) (top + p.y * w.height + p.shownHeight())));
        // the dot at its corner changes its size
        for (int k = 0; k < 2; k++) v.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 10 + 20 * k, k, left + p.x * w.width + p.shownWidth() - 9, top + p.y * w.height + p.shownHeight() / 2, 0));     // right after a tap too
        float zoom = p.zoom, cx = left + p.x * w.width + p.shownWidth(), cy = top + p.y * w.height + p.shownHeight();
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 100, android.view.MotionEvent.ACTION_DOWN, cx, cy, 0));
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 150, android.view.MotionEvent.ACTION_MOVE, cx - p.shownWidth() / 2, cy - p.shownHeight() / 2, 0));
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 160, android.view.MotionEvent.ACTION_UP, cx - p.shownWidth() / 2, cy - p.shownHeight() / 2, 0));
        assertEquals("half as big", zoom / 2, p.zoom, 1);
        // hold one: the same menu as on the wallpaper
        a.open(p);
        String all = "";
        for (View c : views(dialog().getWindow().getDecorView())) if (c instanceof TextView) all += ((TextView) c).getText() + "\n";
        for (String s : new String[]{"Size: ", "Edit System.ini", "Refresh", "Unload"}) assertTrue(s + " in " + all, all.contains(s));
        dialog().dismiss();

        // a layout of the wallpaper comes in whole, one of the widget has its places, and each has its own way back
        d.layouts.save("Mine", true);
        w.layouts.load("Mine");
        assertEquals(on, w.placed.size());
        assertTrue(w.layouts.hasBackup() && !d.layouts.hasBackup());
        assertEquals("[Mine]", w.layouts.names().toString());
        w.layouts.load(w.layouts.backup);
        assertEquals(2, w.placed.size());
        assertEquals("none", w.background.kind);

        // what is outside after the widget got smaller can still be reached
        p = w.find("Drizzle\\System");
        p.y = 500f / w.height;
        w.save();
        sized(id, 340, 120);
        w.fit();
        assertTrue(p.y > 1);
        save(draw(page, 1080, 2400), "widget-smaller");
        press(find(page, "Background"));
        wait(1);
        save(draw(page, 1080, 2400), "widget-background");
        press(find(page, "Landscapes"));
        press(find(page, "Done"));
        wait(1);
        press(find(page, "Save"));
        a.onPause();
        a.onStop();
        wait(2);
        assertEquals("the area's own background", 0xFF, picture(home.getViewFor(id)).getPixel(w.width - 5, 5) >>> 24);
        assertEquals("gradient", d.background.kind);
        save(picture(home.getViewFor(id)), "widget-picture");
        cornersOf(w);

        // all of them are listed, with their pace
        w.background.kind = "none";
        sized(id, 340, 260);
        int two = home.createWidget(WidgetProvider.class, R.layout.widget);
        sized(two, 340, 100);
        WidgetsActivity all2 = Robolectric.buildActivity(WidgetsActivity.class).setup().get();
        View page2 = all2.getWindow().getDecorView();
        save(draw(page2, 1080, 2400), "widgets");
        assertNotNull(find(page2, "Clock, System"));
        assertNotNull(find(page2, "Empty"));
        press(find(page2, "Live"));
        press(find(dialog().getWindow().getDecorView(), "Once a minute"));
        assertTrue(!w.live);
        press(find(page2, "Clock, System"));
        Intent to = Shadows.shadowOf(all2).getNextStartedActivity();
        assertEquals(WidgetActivity.class.getName(), to.getComponent().getClassName());
        assertEquals(w, Desktop.of(Robolectric.buildActivity(WidgetActivity.class, to).setup().get()));
    }

    private static java.util.List<View> views(View v) {
        java.util.List<View> l = new java.util.ArrayList<>(java.util.List.of(v));
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) l.addAll(views(((ViewGroup) v).getChildAt(i)));
        return l;
    }

    /** Some home screens give a widget another size than they say, and draw its picture smaller. Buttons work where one sees them all the same. */
    @Test public void aWidgetOfAnotherSize() throws Exception {
        Shadows.shadowOf(app.getPackageManager()).setSystemFeature(android.content.pm.PackageManager.FEATURE_APP_WIDGETS, true);
        org.robolectric.shadows.ShadowAppWidgetManager home = Shadows.shadowOf(android.appwidget.AppWidgetManager.getInstance(app));
        int id = home.createWidget(WidgetProvider.class, R.layout.widget);
        sized(id, 300, 200);
        StringBuilder ini = new StringBuilder("[Rainmeter]\nUpdate=1000\n[Variables]\nN=\n[M]\nMeter=Image\nSolidColor=20,30,40\nW=300\nH=200\n");
        for (int i = 0; i < 3; i++) ini.append("[B").append(i).append("]\nMeter=Image\nSolidColor=0,200,").append(80 * i).append("\nX=").append(20 + 90 * i).append("\nY=150\nW=30\nH=30\nLeftMouseUpAction=[!SetVariable N ").append(i).append("]\n");
        ini.append("[T]\nMeter=String\nDynamicVariables=1\nText=#N#\n");
        File f = new File(app.getFilesDir(), "Skins/Buttons/b.ini");
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), ini.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Desktop d = app.desktop();
        d.setSuiteZoom("Buttons", 300);
        Widget w = d.widgets.get(id);
        Desktop.Placed p = w.add("Buttons", "b.ini");
        wait(2);
        assertEquals("900x600", w.width + "x" + w.height);
        // it is 900x420 there, so the picture is seen at 70%
        float seen = 0.7f;
        for (int i = 0; i < 3; i++) {
            // a finger on the button as it looks now
            int x = Math.round((p.x * w.width + (35 + 90 * i) * p.zoom / 100) * seen), y = Math.round((p.y * w.height + 165 * p.zoom / 100) * seen);
            tapSeen(home.getViewFor(id), id, w, x, y, 900, 420);
            if (i == 0 && p.skin.shown("T").isEmpty()) tapSeen(home.getViewFor(id), id, w, x, y, 900, 420);
            wait(2);
            assertEquals("" + i, p.skin.shown("T"));
            assertEquals("the real size", "900x420", w.width + "x" + w.height);
            assertEquals("it looks as before", 210, p.zoom, 0.1f);
            seen = 1;
        }
        assertEquals("and another start knows it", 420, new Desktop(app).widgets.get(id).height);
    }

    /** What the home screen sends for a tap on a widget it made this big. */
    private void tapSeen(View v, int id, Widget w, int x, int y, int wide, int high) {
        String at = "-1/-1";
        android.graphics.Rect r = new android.graphics.Rect(0, 0, wide, high);
        java.util.List<int[]> spots = w.spots();
        for (int i = 0; i < spots.size(); i++) {
            int[] s = spots.get(i);
            android.graphics.Rect a = new android.graphics.Rect(s[0], s[1], wide - (w.width - s[2]), high - (w.height - s[3]));
            if (a.contains(x, y)) { r = a; at = s[4] + "/" + s[5]; }
        }
        Intent t = new Intent(app, WidgetProvider.class).setAction(WidgetProvider.TAP).setData(android.net.Uri.parse("drizzle://widget/" + id + "/" + at));
        t.setSourceBounds(r);
        new WidgetProvider().onReceive(app, t);
    }

    /** The page of a widget says its size in the pixels of skins: one that is as big fills it. */
    @Test public void aSkinAsBigAsTheWidget() throws Exception {
        Shadows.shadowOf(app.getPackageManager()).setSystemFeature(android.content.pm.PackageManager.FEATURE_APP_WIDGETS, true);
        org.robolectric.shadows.ShadowAppWidgetManager home = Shadows.shadowOf(android.appwidget.AppWidgetManager.getInstance(app));
        int id = home.createWidget(WidgetProvider.class, R.layout.widget);
        sized(id, 340, 180);
        Widget w = app.desktop().widgets.get(id);
        WidgetActivity a = Robolectric.buildActivity(WidgetActivity.class, w.page(WidgetActivity.class)).setup().get();
        View page = a.getWindow().getDecorView();
        draw(page, 1080, 2400);
        a.changed();
        assertNotNull(find(page, "1020 × 540"));
        File f = new File(app.getFilesDir(), "Skins/Exact/Exact.ini");
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), "[Rainmeter]\nUpdate=1000\n[M]\nMeter=Image\nSolidColor=200,60,0\nW=1020\nH=540\n[T]\nMeter=String\nFontSize=30\nText=#SCREENAREAWIDTH# x #WORKAREAHEIGHT#\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        w.setSuiteZoom("Exact", 100);
        Desktop.Placed p = w.add("Exact", "Exact.ini");
        assertEquals("0 0 100", Math.round(p.x) + " " + Math.round(p.y) + " " + Math.round(p.zoom));
        assertEquals("1020 x 540", p.skin.shown("T"));
        float left = (a.view.getWidth() - w.width) / 2f, top = (a.view.getHeight() - w.height) / 2f;
        long t = android.os.SystemClock.uptimeMillis();
        for (int k = 0; k < 2; k++) a.view.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + 10 + 20 * k, k, left + 500, top + 300, 0));
        a.changed();
        assertNotNull(find(page, "Exact  1020 × 540  at 0, 0  100%"));
        save(draw(page, 1080, 2400), "widget-exact");
        press(find(page, "Save"));
        a.onPause();
        a.onStop();
        wait(2);
        Bitmap b = picture(home.getViewFor(id));
        for (int[] c : new int[][]{{0, 0}, {1019, 0}, {0, 539}, {1019, 539}}) assertEquals("the corner " + c[0] + ", " + c[1], 0xFFC83C00, b.getPixel(c[0], c[1]));
    }

    /** Taps on the home screen tell where the widget is and how big. Its page has it like that then, and the bars where they aren't in the way. */
    @Test public void whereTheWidgetReallyIs() throws Exception {
        Shadows.shadowOf(app.getPackageManager()).setSystemFeature(android.content.pm.PackageManager.FEATURE_APP_WIDGETS, true);
        org.robolectric.shadows.ShadowAppWidgetManager home = Shadows.shadowOf(android.appwidget.AppWidgetManager.getInstance(app));
        int id = home.createWidget(WidgetProvider.class, R.layout.widget);
        sized(id, 340, 180);
        Widget w = app.desktop().widgets.get(id);
        File f = new File(app.getFilesDir(), "Skins/Exact/Exact.ini");
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), "[M]\nMeter=Image\nSolidColor=200,60,0\nW=1142\nH=2280\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        w.setSuiteZoom("Exact", 100);
        w.add("Exact", "Exact.ini");
        for (Desktop.Placed p : w.placed) p.x = p.y = 0;
        w.keep();
        WidgetActivity a = Robolectric.buildActivity(WidgetActivity.class, w.page(WidgetActivity.class)).setup().get();
        View page = a.getWindow().getDecorView();
        draw(page, 1080, 2400);
        assertEquals(View.VISIBLE, find(page, WidgetActivity.LINE_UP).getVisibility());
        // left, top, width and height in the widget's own pixels, and how big those are on the screen in thousandths: in the middle, close to the top, close to the bottom,
        // all over it, and on a home screen that lays a widget out wider than the screen and then shows it smaller
        int high = 0;
        for (int[] c : new int[][]{{30, 700, 1020, 540, 1000}, {30, 90, 1020, 540, 1000}, {30, 1700, 1020, 540, 1000}, {30, 60, 1020, 2280, 1000}, {68, 120, 1142, 1285, 832}, {68, 1000, 1142, 1285, 832}}) {
            float k = c[4] / 1000f;
            seenAt(id, w, c, -1, 0, 0);
            w.fit();
            // of the same size its scale is known already
            assertEquals("one place isn't enough", c[3] == high, w.spot() != null);
            high = c[3];
            assertEquals(c[2] + "x" + c[3], w.width + "x" + w.height);
            seenAt(id, w, c, -4, c[2] / 2, c[3] / 2);
            float[] at = w.spot();
            assertNotNull(c[0] + ", " + c[1], at);
            assertEquals(c[0], at[0], 1);
            assertEquals(c[1], at[1], 1);
            assertEquals(k, at[2], 0.002f);
            // it covers all of the widget, whatever size that has
            w.placed.get(0).zoom = 100;
            w.placed.get(0).x = w.placed.get(0).y = 0;
            a.arrange();
            Bitmap b = draw(page, 1080, 2400);
            save(b, "widget-place-" + c[1] + "-" + c[4]);
            assertEquals(View.GONE, find(page, WidgetActivity.LINE_UP).getVisibility());
            View hide = find(page, "Hide buttons");
            boolean over = c[3] == 2280;
            assertEquals(over, hide.getVisibility() == View.VISIBLE);
            if (over) { press(hide); b = draw(page, 1080, 2400); save(b, "widget-place-bare"); }
            int l = c[0], t = c[1], r = Math.round(l + c[2] * k), d = Math.round(t + c[3] * k);
            for (int[] q : new int[][]{{l, t, 1, 1}, {r, t, -1, 1}, {l, d, 1, -1}, {r, d, -1, -1}}) {
                assertEquals(l + ", " + t + " inside", 0xFFC83C00, b.getPixel(q[0] + 5 * q[2], q[1] + 5 * q[3]));
                assertTrue(l + ", " + t + " outside", 0xFFC83C00 != b.getPixel(q[0] - 5 * q[2], q[1] + 5 * q[3]));
            }
            if (over) { a.onBackPressed(); assertFalse("back shows the buttons first", a.isFinishing()); }
        }
        // it was moved: one tap is enough, as its scale is known. A drag goes as far as the finger, whatever the scale
        int[] c = {68, 400, 1142, 1285, 832};
        seenAt(id, w, c, -1, 0, 0);
        assertEquals(400, w.spot()[1], 1);
        a.arrange();
        draw(page, 1080, 2400);
        Desktop.Placed p = w.placed.get(0);
        assertEquals(p, w.at(300, 300));
        long t0 = android.os.SystemClock.uptimeMillis();
        float[][] way = {{500, 700}, {560, 780}, {600, 800}};
        for (int i = 0; i < 4; i++) a.view.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0 + 20 * i, i == 0 ? 0 : i == 3 ? 1 : 2, way[Math.min(i, 2)][0], way[Math.min(i, 2)][1], 0));
        assertEquals(100 / 0.832f, p.x * w.width, 3);
        assertEquals(100 / 0.832f, p.y * w.height, 3);
        // what can't be is never shown: a widget that would go beyond the screen
        seenAt(id, w, new int[]{600, 400, 1142, 1285, 832}, -1, 0, 0);
        assertNull(w.spot());
        a.arrange();
        view(a);
        // the background's settings take a lot of room, so it is in the middle then
        press(find(page, "Background"));
        draw(page, 1080, 2400);
        assertTrue(a.view.getHeight() < 2000);
    }
    /** All of the widget is on the screen. */
    private void view(WidgetActivity a) throws Exception {
        Bitmap b = draw(a.getWindow().getDecorView(), 1080, 2400);
        save(b, "widget-not-lined-up");
        assertEquals(View.VISIBLE, find(a.getWindow().getDecorView(), WidgetActivity.LINE_UP).getVisibility());
        assertTrue(0xFFC83C00 != b.getPixel(3, 1000) && 0xFFC83C00 != b.getPixel(1076, 1000));
    }
    /** A tap where the widget has no skin to tap, as Android tells about it: the corner where it is on the screen, and the size from before the home screen's scale. */
    private void seenAt(int id, Widget w, int[] c, int part, int x, int y) {
        Intent t = new Intent(app, WidgetProvider.class).setAction(WidgetProvider.TAP).setData(android.net.Uri.parse("drizzle://widget/" + id + "/" + part + "/-1"));
        int left = Math.round(c[0] + x * c[4] / 1000f), top = Math.round(c[1] + y * c[4] / 1000f);
        t.setSourceBounds(new android.graphics.Rect(left, top, left + c[2] - x, top + c[3] - y));
        if (part == -1) sized(id, c[2] / 3, c[3] / 3);
        w.fit();
        // while its page is open a tap doesn't change its size
        if (part == -1) app.desktop().widgets.real(id, c[2], c[3]);
        new WidgetProvider().onReceive(app, t);
    }

    /** Skins that go by the size of the screen follow the widget's, also through a formula in an included file. Others go on as they are. */
    @Test public void theScreenIsTheWidget() throws Exception {
        Shadows.shadowOf(app.getPackageManager()).setSystemFeature(android.content.pm.PackageManager.FEATURE_APP_WIDGETS, true);
        org.robolectric.shadows.ShadowAppWidgetManager home = Shadows.shadowOf(android.appwidget.AppWidgetManager.getInstance(app));
        int id = home.createWidget(WidgetProvider.class, R.layout.widget);
        sized(id, 340, 180);
        Widget w = app.desktop().widgets.get(id);
        File dir = new File(app.getFilesDir(), "Skins/Area");
        assertTrue(new File(dir, "Plain").mkdirs());
        Files.write(new File(dir, "Size.inc").toPath(), "[Variables]\nWide=(#SCREENAREAWIDTH#/2)\n".getBytes());
        Files.write(new File(dir, "Area.ini").toPath(), "[Rainmeter]\nUpdate=1000\n[Variables]\n@Include=Size.inc\n[M]\nMeter=Image\nSolidColor=200,60,0\nW=#Wide#\nH=#WORKAREAHEIGHT#\n[T]\nMeter=String\nText=#SCREENAREAWIDTH# x #SCREENAREAHEIGHT#\n".getBytes());
        Files.write(new File(dir, "Plain/Plain.ini").toPath(), "[M]\nMeter=Image\nSolidColor=0,60,0\nW=50\nH=50\n".getBytes());
        w.setSuiteZoom("Area", 100);
        Desktop.Placed p = w.add("Area", "Area.ini"), plain = w.add("Area\\Plain", "Plain.ini");
        app.drizzle.engine.Skin same = plain.skin;
        assertEquals("1020 x 540", p.skin.shown("T"));
        assertEquals("510 540", p.width() + " " + p.height());
        // the home screen gives it another size
        sized(id, 200, 100);
        w.fit();
        assertEquals("600 x 300", p.skin.shown("T"));
        assertEquals("300 300", p.width() + " " + p.height());
        // the skin gets another size on the widget's page
        w.setZoom(p, 50);
        w.save();
        assertEquals("1200 x 600", p.skin.shown("T"));
        // a tap told that the home screen has it bigger than it says
        app.desktop().widgets.real(id, 800, 400);
        assertEquals("in its own pixels", Math.round(800 / p.scale()) + " x " + Math.round(400 / p.scale()), p.skin.shown("T"));
        assertEquals("one that doesn't ask goes on", same, plain.skin);
    }

    /** What the home screen shows changes only with Save, and nothing that was done gets lost. */
    @Test public void saving() throws Exception {
        Desktop d = app.desktop();
        for (String s : new String[]{"HistogramW11", "Drizzle"}) d.setSuiteZoom(s, 200);
        org.robolectric.android.controller.ActivityController<WallpaperActivity> k = Robolectric.buildActivity(WallpaperActivity.class).setup();
        WallpaperActivity a = k.get();
        View page = a.getWindow().getDecorView();
        assertNotNull(find(page, "Save"));
        assertFalse("nothing to save yet", d.edited());
        int before = d.placed.size();
        float x = d.placed.get(0).x;
        save(draw(page, 1080, 2400), "save-nothing");

        d.placed.get(0).x = x + 0.1f;
        d.save();
        d.add("Drizzle\\Clock", "Clock.ini");
        ShadowLooper.idleMainLooper();
        assertTrue(d.edited());
        save(draw(page, 1080, 2400), "save-something");
        // a page on top of it belongs to it
        org.robolectric.android.controller.ActivityController<SkinsActivity> s = Robolectric.buildActivity(SkinsActivity.class).setup();
        k.pause().stop();
        assertEquals(before + 1, d.placed.size());
        k.restart().start().resume();
        s.pause().stop();
        assertEquals(before + 1, d.placed.size());
        // the home button
        k.pause().stop();
        assertEquals("as it was", before, d.placed.size());
        assertEquals(x, d.placed.get(0).x, 0.001f);
        assertTrue(d.draft());
        assertEquals("a new start of the app has what was saved", before, new Desktop(app).placed.size());
        k.restart().start().resume();
        assertEquals("and the changes are still there", before + 1, d.placed.size());
        assertEquals(x + 0.1f, d.placed.get(0).x, 0.001f);
        assertTrue(d.edited());
        // the app ends in the middle of it
        Desktop later = new Desktop(app);
        assertEquals(before, later.placed.size());
        assertTrue(later.draft());
        later.enter();
        assertEquals(before + 1, later.placed.size());
        later.leave();
        assertEquals(before, later.placed.size());

        d = app.desktop();
        k.pause().stop();
        k.restart().start().resume();
        press(find(page, "Save"));
        assertFalse(d.edited());
        k.pause().stop();
        assertFalse(d.draft());
        assertEquals("saved", before + 1, d.placed.size());

        // Back asks
        k.restart().start().resume();
        d.remove(d.placed.get(0));
        a.onBackPressed();
        assertFalse(a.isFinishing());
        save(draw(dialog().getWindow().getDecorView(), 960, 900), "save-asks");
        dialog().getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals("not saved", before + 1, d.placed.size());
        assertTrue(a.isFinishing());
    }

    @Test public void savingAWidget() throws Exception {
        android.appwidget.AppWidgetManager m = android.appwidget.AppWidgetManager.getInstance(app);
        Shadows.shadowOf(app.getPackageManager()).setSystemFeature(android.content.pm.PackageManager.FEATURE_APP_WIDGETS, true);
        int id = Shadows.shadowOf(m).createWidget(WidgetProvider.class, R.layout.widget);
        sized(id, 380, 300);
        Desktop d = app.desktop();
        for (String s : new String[]{"HistogramW11", "Drizzle"}) d.setSuiteZoom(s, 200);
        Widget w = d.widgets.get(id);
        org.robolectric.android.controller.ActivityController<WidgetActivity> k = Robolectric.buildActivity(WidgetActivity.class, w.page(WidgetActivity.class)).setup();
        w.add("Drizzle\\Clock", "Clock.ini");
        w.live(false);
        ShadowLooper.idleMainLooper();
        save(draw(k.get().getWindow().getDecorView(), 1080, 2400), "save-widget");
        k.pause().stop();
        assertEquals(0, w.placed.size());
        assertTrue(w.live);
        ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS);
        View shown = Shadows.shadowOf(m).getViewFor(id);
        assertEquals("Not saved yet\nTap to go on", ((android.widget.TextView) shown.findViewById(R.id.text)).getText().toString());
        k.restart().start().resume();
        assertEquals(1, w.placed.size());
        assertFalse(w.live);
        k.pause().stop();
        org.robolectric.android.controller.ActivityController<WidgetActivity> old = k;
        k = Robolectric.buildActivity(WidgetActivity.class, w.page(WidgetActivity.class)).setup();
        assertTrue("no second one behind it", old.get().isFinishing());
        old.destroy();
        assertEquals(1, w.placed.size());
        press(find(k.get().getWindow().getDecorView(), "Save"));
        assertTrue("back to the home screen", k.get().isFinishing());
        k.pause().stop();
        assertEquals(1, w.placed.size());
        assertFalse(w.draft());
    }

    @Test public void stillSkins() throws Exception {
        Desktop d = app.desktop();
        int before = d.log.entries().size();
        for (java.util.Map.Entry<String, java.util.List<String>> e : d.all().entrySet()) for (String f : e.getValue()) {
            Skin s = Skin.still(new Still(d), d.files(""), e.getKey(), f);
            assertTrue(e.getKey(), s.width > 0 && s.height > 0);
            for (Skin.Spot k : s.spots(32)) assertTrue(e.getKey(), k.x >= k.left && k.x < k.right && k.y >= k.top && k.y < k.bottom);
            s.close();
        }
        assertEquals("choosing says nothing in the log", before, d.log.entries().size());
        File ini = new File(d.skinsDir(), "Drizzle/Clock/Clock.ini");
        byte[] was = Files.readAllBytes(ini.toPath());
        Skin clock = Skin.still(new Still(d), d.files(""), "Drizzle\\Clock", "Clock.ini");
        clock.run("[!WriteKeyValue Variables Twelve 1]", null);
        org.junit.Assert.assertArrayEquals("looking changes no file", was, Files.readAllBytes(ini.toPath()));
        Skin weather = Skin.still(new Still(d), d.files(""), "Drizzle\\Weather", "Weather.ini");
        Bitmap w = Bitmap.createBitmap(weather.width, weather.height, Bitmap.Config.ARGB_8888);
        weather.draw(new Canvas(w));
        save(w, "still-weather");
        assertTrue("the clock switches between 12 and 24 hours", Skin.still(new Still(d), d.files(""), "Drizzle\\Clock", "Clock.ini").spots(32).size() > 0);
    }

    @Test public void releases() throws Exception {
        String sha = "sha256:" + "ab".repeat(32), url = "https://api.github.com/repos/MikeLBN/drizzle/releases/assets/1";
        Updater.Release r = Updater.parse("{\"tag_name\":\"v1.0.12\",\"assets\":[{\"name\":\"drizzle-1.0.12.apk\",\"url\":\"" + url + "\",\"digest\":\"" + sha + "\"}]}");
        assertEquals(12, r.number);
        assertEquals("1.0.12", r.version);
        assertThrows(IOException.class, () -> Updater.parse("{\"tag_name\":\"v1.0.12\",\"assets\":[]}"));
        assertThrows(IOException.class, () -> Updater.parse("{\"tag_name\":\"v1.0.12\",\"assets\":[{\"name\":\"a.apk\",\"url\":\"https://evil.example/a\",\"digest\":\"" + sha + "\"}]}"));
    }

    /** A widget's layout, saved, loaded in a widget of another size, and taken to another phone. */
    @Test public void widgetLayouts() throws Exception {
        android.appwidget.AppWidgetManager m = android.appwidget.AppWidgetManager.getInstance(app);
        Shadows.shadowOf(app.getPackageManager()).setSystemFeature(android.content.pm.PackageManager.FEATURE_APP_WIDGETS, true);
        int id = Shadows.shadowOf(m).createWidget(WidgetProvider.class, R.layout.widget), small = Shadows.shadowOf(m).createWidget(WidgetProvider.class, R.layout.widget);
        sized(id, 380, 300);
        sized(small, 380, 180);
        Desktop d = app.desktop();
        d.setSuiteZoom("Drizzle", 200);
        Widget w = d.widgets.get(id), s = d.widgets.get(small);
        w.add("Drizzle\\Clock", "Clock.ini");
        Desktop.Placed note = w.add("Drizzle\\Note", "Note.ini");
        note.x = 120f / w.width;
        note.y = 400f / w.height;
        w.save();
        w.layouts.save("Mine", true);
        d.layouts.save("Big", false);
        Layouts.Look k = d.layouts.look("Mine");
        assertEquals(w.width + " × " + w.height + ", Clock, Note", k.about());
        assertTrue(k.widget && !d.layouts.look("Big").widget);

        // the same pixels, whatever the widget's size
        s.layouts.load("Mine");
        Desktop.Placed n = s.find("Drizzle\\Note");
        assertEquals(120, n.x * s.width, 0.5f);
        assertEquals(400, n.y * s.height, 0.5f);
        assertEquals(note.zoom, n.zoom, 0);
        s.layouts.load("Mine", true);
        n = s.find("Drizzle\\Note");
        assertTrue("fits", n.y * s.height + n.shownHeight() <= s.height + 1);

        File out = new File(app.getCacheDir(), "out.rmskin");
        d.layouts.export("Mine", false, out);
        assertTrue(out.length() < 2000);
        d.layouts.export("Mine", true, out);
        d.layouts.delete("Mine");
        d.delete("Drizzle");
        assertNull(w.find("Drizzle\\Note"));
        try (java.io.InputStream in = new java.io.FileInputStream(out); app.drizzle.engine.Package p = d.open(in)) {
            assertEquals("Mine [Drizzle] [Mine] Mine", p.name + " " + p.skins + " " + p.layouts + " " + p.loadLayout);
            assertEquals(k.width + " × " + k.height, p.layoutSize());
            p.install(new File(app.getFilesDir(), "Skins"), d.layoutsDir());
        }
        d.refreshAll();
        w.layouts.load("Mine");
        assertEquals(2, w.shown().size());
        assertNotNull(w.find("Drizzle\\Note").skin);
        // whose skins aren't there it says so
        d.delete("Drizzle");
        w.layouts.load("Mine");
        assertEquals(0, w.shown().size());
        assertEquals(2, w.placed.size());

        // the page: its own layouts first
        org.robolectric.android.controller.ActivityController<WidgetActivity> page = Robolectric.buildActivity(WidgetActivity.class, w.page(WidgetActivity.class).putExtra("layouts", true)).setup();
        ShadowLooper.idleMainLooper();
        View box = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        save(draw(box, 1080, 1500), "widget-layouts");
        assertNotNull(find(box, "For widgets"));
        assertNotNull(find(box, "Import"));
        page.pause().stop().destroy();
    }
}
