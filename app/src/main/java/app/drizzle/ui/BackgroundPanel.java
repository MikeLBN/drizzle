// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntConsumer;

import app.drizzle.engine.Ini;

/** The background's settings at the bottom of the screen, with the result live above them. */
final class BackgroundPanel {
    static final int PICTURES = 11, ACCESS = 12, FOLDER = 13;
    private static final String[] FITS = {"fill", "fit", "stretch", "center", "tile"}, FIT_NAMES = {"Fill", "Fit", "Stretch", "Center", "Tile"};
    private static final int[] EVERY = {0, 10, 30, 60, 600, 1800, 3600, 21600, 86400};
    private static final String[] EVERY_NAMES = {"Never", "10 seconds", "30 seconds", "Minute", "10 minutes", "30 minutes", "Hour", "6 hours", "Day"};

    private final Activity a;
    private final Desktop desk;
    private final Background b;
    private final Runnable close;
    final LinearLayout view;
    private final LinearLayout rows;
    /** The background as it was, for Cancel. */
    private final String before;
    private TextView about;
    private int coming;
    private long asked;

    BackgroundPanel(Activity a, Desktop desk, Runnable close) {
        this.a = a;
        this.desk = desk;
        this.close = close;
        b = desk.background;
        view = Ui.column(a);
        view.setBackground(Ui.shape(a, Ui.CARD, Ui.ROUND));
        view.setClickable(true);
        view.setPadding(Ui.dp(a, 14), Ui.dp(a, 12), Ui.dp(a, 14), Ui.dp(a, 8));
        LinearLayout top = Ui.row(a);
        top.setPadding(Ui.dp(a, 4), 0, 0, Ui.dp(a, 6));
        top.addView(Ui.medium(Ui.text(a, "Background", 18, Ui.TEXT)), new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(Ui.button(a, "Cancel", this::cancel), Ui.gap(a, -2, -2, 0, 2));
        top.addView(Ui.primary(a, "Done", this::done), Ui.gap(a, -2, -2, 0, 2));
        view.addView(top);
        before = b.json().toString();
        rows = Ui.column(a);
        ScrollView s = new ScrollView(a) {
            /** On a phone half of the screen stays for the preview. */
            @Override protected void onMeasure(int w, int h) { super.onMeasure(w, Ui.wide(a) ? h : View.MeasureSpec.makeMeasureSpec(Math.round(View.MeasureSpec.getSize(h) * 0.4f), View.MeasureSpec.AT_MOST)); }
        };
        s.addView(rows);
        s.setVerticalScrollBarEnabled(false);
        view.addView(s, new LinearLayout.LayoutParams(-1, Ui.wide(a) ? 0 : -2, Ui.wide(a) ? 1 : 0));
        b.adjusting(true);
        b.read = this::tell;
        fill();
    }

    void done() {
        b.adjusting(false);
        b.read = () -> { };
        b.save();
        if (coming == 0) b.tidy(desk.pictures());
        close.run();
    }

    void focus() { rows.requestFocus(); }

    private void cancel() { b.read(before); desk.planDraw(); desk.wake(); done(); }

    private void changed() { desk.planDraw(); b.save(); }

    private void buttons(Object... namesAndWork) {
        boolean wide = Ui.wide(a);
        ViewGroup r = wide ? new Ui.Lines(a) : Ui.row(a);
        r.setPadding(wide ? Ui.dp(a, 3) : 0, Ui.dp(a, 4), 0, Ui.dp(a, 4));
        for (int i = 0; i < namesAndWork.length; i += 2) {
            String n = (String) namesAndWork[i];
            TextView t = Ui.chip(a, n.replace(ON, "").replace(MORE, ""), n.startsWith(ON), (Runnable) namesAndWork[i + 1]);
            if (n.endsWith(MORE)) Ui.more(t);
            r.addView(t, Ui.gap(a, -2, -2, 0, 3));
        }
        if (wide) { rows.addView(r); return; }
        HorizontalScrollView s = new HorizontalScrollView(a);
        s.setHorizontalScrollBarEnabled(false);
        s.addView(r);
        rows.addView(s);
        // what is chosen is never out of sight
        s.post(() -> { for (int i = 0; i < r.getChildCount(); i++) { View v = r.getChildAt(i); if (v.isSelected() && v.getRight() > s.getWidth()) s.scrollTo(v.getRight() - s.getWidth() / 2, 0); } });
    }

    private void slider(String name, int from, int to, int step, int now, String unit, IntConsumer c) { rows.addView(Ui.slider(a, name, from, to, step, now, unit, v -> { c.accept(v); changed(); })); }

    private void set(Runnable r) { r.run(); changed(); desk.wake(); fill(); }

    void fill() {
        // a remote stays on the button it pressed
        int row = -1, at = 0;
        for (View v = rows.findFocus(), p; v != null && v != rows; v = p) {
            p = (View) v.getParent();
            if (p == rows) row = rows.indexOfChild(v); else if (p instanceof LinearLayout || p instanceof Ui.Lines) at = ((ViewGroup) p).indexOfChild(v);
        }
        rows();
        if (row < 0) return;
        View r = rows.getChildAt(Math.min(row, rows.getChildCount() - 1));
        ViewGroup in = (ViewGroup) (r instanceof HorizontalScrollView ? ((HorizontalScrollView) r).getChildAt(0) : r instanceof LinearLayout || r instanceof Ui.Lines ? r : rows);
        View to = in.getChildAt(Math.min(at, in.getChildCount() - 1));
        rows.post(() -> { if (!to.requestFocus()) rows.requestFocus(); });
    }

    private void rows() {
        rows.removeAllViews();
        List<Object> kinds = new ArrayList<>();
        if (b.clear) kinds.addAll(Arrays.asList(mark("None", "none"), (Runnable) () -> set(() -> b.kind = "none")));
        kinds.addAll(Arrays.asList(mark("Gradient", "gradient"), (Runnable) () -> set(() -> b.kind = "gradient"), mark("Color", "color"), (Runnable) () -> set(() -> b.kind = "color"),
                mark("Landscapes", "landscape"), (Runnable) () -> set(() -> b.kind = "landscape"),
                mark("Pictures", "picture"), (Runnable) () -> { if (b.pictures.isEmpty()) pick(); else set(() -> b.kind = "picture"); },
                mark("Slideshow", "folder"), (Runnable) () -> { if (b.folder.isEmpty()) folder(); else set(() -> b.kind = "folder"); }));
        buttons(kinds.toArray());
        about = null;
        if (b.kind.equals("none")) return;
        if (b.clear) {
            int most = Math.max(2, Math.min(desk.width, desk.height) / 2 & ~1), others = others();
            slider("Corners", 0, most, 2, Math.min(most, b.corners), " px", v -> b.corners = v);
            if (others > 0) buttons((b.corners == others ? ON : "") + "Like other widgets", (Runnable) () -> set(() -> b.corners = b.corners == others ? 0 : others));
        }
        if (b.kind.equals("gradient")) {
            buttons("From", (Runnable) () -> color("From", b.color1, c -> b.color1 = c), "To", (Runnable) () -> color("To", b.color2, c -> b.color2 = c));
            slider("Direction", 0, 355, 5, b.angle, "°", v -> b.angle = v);
        } else if (b.kind.equals("color")) {
            buttons("Choose the color", (Runnable) () -> color("Color", b.color, c -> b.color = c));
        } else {
            List<Object> l = new ArrayList<>();
            boolean folder = b.kind.equals("folder"), own = b.kind.equals("landscape");
            if (folder) {
                about = Ui.text(a, "", 13, Ui.FAINT);
                about.setPadding(Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 2));
                rows.addView(about);
                tell();
                l.add("Folder"); l.add((Runnable) this::folder);
                l.add("Next"); l.add((Runnable) b::next);
                l.add((b.mixed ? ON : "") + "Shuffle"); l.add((Runnable) () -> set(() -> b.mixed = !b.mixed));
            } else if (own) strip(Landscape.NAMES.length, b.scene);
            else {
                strip(b.pictures.size(), Math.min(b.at, b.pictures.size() - 1));
                l.add("Add"); l.add((Runnable) this::pick);
                l.add("Remove"); l.add((Runnable) () -> set(() -> { b.remove(Math.min(b.at, b.pictures.size() - 1)); if (b.pictures.isEmpty()) b.kind = b.clear ? "none" : "gradient"; }));
            }
            if (folder || own || b.pictures.size() > 1) { l.add("Change: " + every().toLowerCase(java.util.Locale.ROOT)); l.add((Runnable) () -> Ui.choose(a, "Next picture every", Arrays.asList(EVERY_NAMES), Arrays.asList(EVERY_NAMES).indexOf(every()), i -> set(() -> b.every = EVERY[i]))); }
            buttons(l.toArray());
            int fit = Math.max(0, Arrays.asList(FITS).indexOf(b.fit));
            buttons(FIT_NAMES[fit] + MORE, (Runnable) () -> Ui.choose(a, "Placement", Arrays.asList(FIT_NAMES), fit, i -> set(() -> b.fit = FITS[i])), "Turn", (Runnable) () -> set(() -> b.turn = (b.turn + 90) % 360),
                    (b.mirror ? ON : "") + "Mirror", (Runnable) () -> set(() -> b.mirror = !b.mirror), "Color behind", (Runnable) () -> color("Color behind the picture", b.color, c -> b.color = c),
                    "Reset", (Runnable) () -> set(() -> { b.fit = "fill"; b.x = b.y = 50; b.zoom = b.saturation = 100; b.turn = b.blur = b.dim = 0; b.mirror = false; b.color = 0xFF000000; }));
            slider("Size", 10, 400, 5, Math.min(400, b.zoom), "%", v -> b.zoom = v);
            slider("Left, right", 0, 100, 1, b.x, "%", v -> b.x = v);
            slider("Up, down", 0, 100, 1, b.y, "%", v -> b.y = v);
            slider("Dim", 0, 95, 1, b.dim, "%", v -> b.dim = v);
            slider("Blur", 0, 100, 2, b.blur, "%", v -> b.blur = v);
            slider("Colorful", 0, 200, 5, b.saturation, "%", v -> b.saturation = v);
        }
    }

    /** How round Android makes the corners of widgets, or 0 where it doesn't say. */
    private int others() {
        if (android.os.Build.VERSION.SDK_INT < 31) return 0;
        try { return Math.min(Math.min(desk.width, desk.height) / 2, a.getResources().getDimensionPixelSize(android.R.dimen.system_app_widget_background_radius)); }
        catch (android.content.res.Resources.NotFoundException e) { return 0; }
    }

    /** The pictures to choose from, with a frame around the one that shows. */
    private void strip(int count, int now) {
        LinearLayout r = Ui.row(a);
        r.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 2));
        int size = Ui.dp(a, 64);
        boolean own = b.kind.equals("landscape");
        for (int i = 0; i < count; i++) {
            int k = i;
            ImageView v = new ImageView(a);
            v.setScaleType(ImageView.ScaleType.CENTER_CROP);
            v.setBackground(Ui.back(a, Ui.HIGH, 11));
            v.setClipToOutline(true);
            if (own) v.setImageBitmap(Landscape.picture(i, size, size)); else Thumbs.into(v, new File(b.dir, b.pictures.get(i)), size);
            FrameLayout f = new FrameLayout(a);
            f.setPadding(Ui.dp(a, 3), Ui.dp(a, 3), Ui.dp(a, 3), Ui.dp(a, 3));
            f.setBackground(Ui.back(a, i == now ? Ui.ACCENT : 0, 14));
            f.setFocusable(true);
            f.setContentDescription((own ? Landscape.NAMES[i] : "Picture " + (i + 1)) + (i == now ? ", shown" : ""));
            f.setOnClickListener(x -> set(() -> b.show(k)));
            f.addView(v, new FrameLayout.LayoutParams(size, size));
            r.addView(f);
        }
        HorizontalScrollView s = new HorizontalScrollView(a);
        s.setHorizontalScrollBarEnabled(false);
        s.addView(r);
        rows.addView(s);
        s.post(() -> { View v = r.getChildAt(now); if (v != null) s.scrollTo(v.getLeft() - s.getWidth() / 2 + v.getWidth() / 2, 0); });
    }

    /** The folder, and how many pictures are in it or what is wrong with it. */
    private void tell() {
        if (about == null) return;
        String wrong = !Storage.pictures(a) ? "Drizzle may not read your pictures now" : b.problem();
        int n = b.count();
        about.setText(Storage.shown(a, new File(b.folder)) + (wrong != null ? "\n" + wrong : n == 0 ? "" : ", " + (n == 1 ? "1 picture" : n + " pictures")));
        about.setTextColor(wrong != null ? Ui.WARN : Ui.FAINT);
    }

    /** In front of the name of what is chosen. */
    private static final String ON = "\u0001", MORE = "\u0002";
    private String mark(String name, String kind) { return b.kind.equals(kind) ? ON + name : name; }
    private String every() { for (int i = 0; i < EVERY.length; i++) if (EVERY[i] == b.every) return EVERY_NAMES[i]; return EVERY_NAMES[0]; }

    private void color(String title, int now, IntConsumer done) {
        LinearLayout l = Ui.column(a);
        l.setPadding(Ui.dp(a, 22), Ui.dp(a, 8), Ui.dp(a, 22), 0);
        View show = new View(a);
        int[] c = {now | 0xFF000000};
        show.setBackground(Ui.shape(a, c[0], 14));
        l.addView(show, new LinearLayout.LayoutParams(-1, Ui.dp(a, 48)));
        String[] names = {"Red", "Green", "Blue"};
        for (int i = 0; i < 3; i++) {
            int shift = 16 - 8 * i;
            l.addView(Ui.slider(a, names[i], 0, 255, 1, c[0] >> shift & 255, "", v -> { c[0] = c[0] & ~(255 << shift) | v << shift; show.setBackground(Ui.shape(a, c[0], 14)); }));
        }
        Ui.box(a, title).setView(l).setPositiveButton("OK", (d, w) -> set(() -> done.accept(c[0]))).setNegativeButton("Cancel", null)
                .setNeutralButton("RRGGBB", (d, w) -> Ui.ask(a, title, String.format("%06X", c[0] & 0xFFFFFF), s -> {
                    if (s.matches("#?[0-9a-fA-F]{6}")) set(() -> done.accept(0xFF000000 | Integer.parseInt(s.replace("#", ""), 16))); else Ui.say(a, "Six digits, like 1B2735");
                })).show();
    }

    // ---- files

    /** The gallery: Android's own, which needs no permission, else an app that has one, else files. A TV has none of them. */
    void pick() {
        List<Intent> ways = List.of(new Intent("android.provider.action.PICK_IMAGES").setType("image/*").putExtra("android.provider.extra.PICK_IMAGES_MAX", 50),
                new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true),
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true));
        if (!tv()) for (Intent i : ways) try { a.startActivityForResult(i, PICTURES); return; } catch (RuntimeException e) { /* the next way */ }
        if (may(ACCESS)) PictureBrowser.open(a, null, false, f -> took(List.of(Uri.fromFile(f))));
    }

    private boolean tv() { return a.getPackageManager().hasSystemFeature("android.software.leanback"); }

    void folder() {
        if (!may(FOLDER)) return;
        File now = b.folder.isEmpty() ? null : new File(b.folder);
        PictureBrowser.open(a, now, true, f -> { b.folder(f); desk.wake(); fill(); });
    }

    private boolean may(int code) {
        if (Storage.pictures(a)) return true;
        asked = SystemClock.elapsedRealtime();
        Storage.askPictures(a, code);
        return false;
    }

    /** The answer about the permission. */
    void answered(int code, String[] names, int[] results) {
        if (Storage.pictures(a)) { if (code == FOLDER) folder(); else if (code == ACCESS) pick(); return; }
        if (names.length == 0) return;
        for (int r : results) if (r == PackageManager.PERMISSION_GRANTED) { Ui.say(a, "Allow all pictures, or Drizzle can't see the folder"); return; }
        // refused before, so Android didn't ask
        if (SystemClock.elapsedRealtime() - asked < 400 && !desk.open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName())))) Ui.say(a, "This device has no setting for that");
    }

    void took(List<Uri> all) {
        coming++;
        new Thread(() -> {
            List<File> good = new ArrayList<>();
            for (Uri u : all) {
                File f = b.fresh();
                try (InputStream in = "file".equals(u.getScheme()) ? new FileInputStream(String.valueOf(u.getPath())) : a.getContentResolver().openInputStream(u)) {
                    if (in == null) continue;
                    Ini.save(f, Ini.bytes(in));
                    if (Background.isPicture(f)) good.add(f); else f.delete();
                } catch (IOException | RuntimeException | OutOfMemoryError e) { f.delete(); }
            }
            a.runOnUiThread(() -> {
                coming--;
                for (File f : good) b.add(f);
                if (good.size() < all.size()) Ui.say(a, "Not a picture Android can open");
                desk.planDraw();
                fill();
            });
        }).start();
    }
}
