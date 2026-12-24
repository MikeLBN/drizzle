// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;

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
    static final int PICTURES = 11, ACCESS = 12;
    private static final String[] FITS = {"fill", "fit", "stretch", "center", "tile"}, FIT_NAMES = {"Fill", "Fit", "Stretch", "Center", "Tile"};
    private static final int[] EVERY = {0, 1, 10, 30, 60, 360, 1440};
    private static final String[] EVERY_NAMES = {"Never", "Minute", "10 minutes", "30 minutes", "Hour", "6 hours", "Day"};

    private final Activity a;
    private final Desktop desk;
    private final Background b;
    private final Runnable close;
    final LinearLayout view;
    private final LinearLayout rows;

    BackgroundPanel(Activity a, Desktop desk, Runnable close) {
        this.a = a;
        this.desk = desk;
        this.close = close;
        b = desk.background;
        view = Ui.column(a);
        view.setBackground(Ui.back(a, 0xF0161B24, 16));
        view.setClickable(true);
        view.setPadding(Ui.dp(a, 14), Ui.dp(a, 10), Ui.dp(a, 14), Ui.dp(a, 6));
        rows = Ui.column(a);
        ScrollView s = new ScrollView(a) {
            @Override protected void onMeasure(int w, int h) { super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(Math.round(Math.max(View.MeasureSpec.getSize(h) * 0.38f, Math.min(View.MeasureSpec.getSize(h) * 0.7f, Ui.dp(this, 240)))), View.MeasureSpec.AT_MOST)); }
        };
        s.addView(rows);
        view.addView(s);
        b.adjusting(true);
        fill();
    }

    void done() { b.adjusting(false); b.save(); close.run(); }

    private void changed() { desk.planDraw(); b.save(); }

    private void buttons(Object... namesAndWork) {
        LinearLayout r = Ui.row(a);
        r.setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 4));
        for (int i = 0; i < namesAndWork.length; i += 2) r.addView(Ui.button(a, (String) namesAndWork[i], (Runnable) namesAndWork[i + 1]), Ui.gap(a, -2, -2, 0, 2));
        HorizontalScrollView s = new HorizontalScrollView(a);
        s.setHorizontalScrollBarEnabled(false);
        s.addView(r);
        rows.addView(s);
    }

    private void slider(String name, int from, int to, int step, int now, String unit, IntConsumer c) { rows.addView(Ui.slider(a, name, from, to, step, now, unit, v -> { c.accept(v); changed(); })); }

    private void set(Runnable r) { r.run(); changed(); fill(); }

    void fill() {
        rows.removeAllViews();
        buttons(mark("Gradient", "gradient"), (Runnable) () -> set(() -> b.kind = "gradient"), mark("Color", "color"), (Runnable) () -> set(() -> b.kind = "color"),
                mark("Picture", "picture"), (Runnable) () -> { if (b.pictures.isEmpty()) pick(); else set(() -> b.kind = "picture"); }, "Done", (Runnable) this::done);
        if (b.kind.equals("gradient")) {
            buttons("From", (Runnable) () -> color("From", b.color1, c -> b.color1 = c), "To", (Runnable) () -> color("To", b.color2, c -> b.color2 = c));
            slider("Direction", 0, 355, 5, b.angle, "°", v -> b.angle = v);
        } else if (b.kind.equals("color")) {
            buttons("Choose the color", (Runnable) () -> color("Color", b.color, c -> b.color = c));
        } else {
            List<Object> l = new ArrayList<>(List.of("Add", (Runnable) this::pick));
            if (b.pictures.size() > 1) { l.add("Next (" + (b.at + 1) + "/" + b.pictures.size() + ")"); l.add((Runnable) () -> set(b::next)); }
            l.add("Remove"); l.add((Runnable) () -> set(() -> { b.remove(Math.min(b.at, b.pictures.size() - 1), desk.layouts.pictures()); if (b.pictures.isEmpty()) b.kind = "gradient"; }));
            if (b.pictures.size() > 1) { l.add("Change: " + every().toLowerCase(java.util.Locale.ROOT)); l.add((Runnable) () -> Ui.choose(a, "Next picture every", Arrays.asList(EVERY_NAMES), Arrays.asList(EVERY_NAMES).indexOf(every()), i -> set(() -> b.every = EVERY[i]))); }
            buttons(l.toArray());
            int fit = Math.max(0, Arrays.asList(FITS).indexOf(b.fit));
            buttons(FIT_NAMES[fit] + " ▾", (Runnable) () -> Ui.choose(a, "Placement", Arrays.asList(FIT_NAMES), fit, i -> set(() -> b.fit = FITS[i])), "Turn", (Runnable) () -> set(() -> b.turn = (b.turn + 90) % 360),
                    "Mirror", (Runnable) () -> set(() -> b.mirror = !b.mirror), "Color behind", (Runnable) () -> color("Color behind the picture", b.color, c -> b.color = c),
                    "Reset", (Runnable) () -> set(() -> { b.fit = "fill"; b.x = b.y = 50; b.zoom = b.saturation = 100; b.turn = b.blur = b.dim = 0; b.mirror = false; b.color = 0xFF000000; }));
            slider("Size", 10, 400, 5, Math.min(400, b.zoom), "%", v -> b.zoom = v);
            slider("Left, right", 0, 100, 1, b.x, "%", v -> b.x = v);
            slider("Up, down", 0, 100, 1, b.y, "%", v -> b.y = v);
            slider("Dim", 0, 95, 1, b.dim, "%", v -> b.dim = v);
            slider("Blur", 0, 100, 2, b.blur, "%", v -> b.blur = v);
            slider("Colorful", 0, 200, 5, b.saturation, "%", v -> b.saturation = v);
        }
    }

    private String mark(String name, String kind) { return b.kind.equals(kind) ? "● " + name : name; }
    private String every() { for (int i = 0; i < EVERY.length; i++) if (EVERY[i] == b.every) return EVERY_NAMES[i]; return EVERY_NAMES[0]; }

    private void color(String title, int now, IntConsumer done) {
        LinearLayout l = Ui.column(a);
        l.setPadding(Ui.dp(a, 22), Ui.dp(a, 8), Ui.dp(a, 22), 0);
        View show = new View(a);
        int[] c = {now | 0xFF000000};
        show.setBackground(new ColorDrawable(c[0]));
        l.addView(show, new LinearLayout.LayoutParams(-1, Ui.dp(a, 48)));
        String[] names = {"Red", "Green", "Blue"};
        for (int i = 0; i < 3; i++) {
            int shift = 16 - 8 * i;
            l.addView(Ui.slider(a, names[i], 0, 255, 1, c[0] >> shift & 255, "", v -> { c[0] = c[0] & ~(255 << shift) | v << shift; show.setBackground(new ColorDrawable(c[0])); }));
        }
        new AlertDialog.Builder(a).setTitle(title).setView(l).setPositiveButton("OK", (d, w) -> set(() -> done.accept(c[0]))).setNegativeButton("Cancel", null)
                .setNeutralButton("RRGGBB", (d, w) -> Ui.ask(a, title, String.format("%06X", c[0] & 0xFFFFFF), s -> {
                    if (s.matches("#?[0-9a-fA-F]{6}")) set(() -> done.accept(0xFF000000 | Integer.parseInt(s.replace("#", ""), 16))); else Ui.say(a, "Six digits, like 1B2735");
                })).show();
    }

    // ---- files

    void pick() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        boolean tv = a.getPackageManager().hasSystemFeature("android.software.leanback");
        if (!tv && i.resolveActivity(a.getPackageManager()) != null) try { a.startActivityForResult(i, PICTURES); return; } catch (RuntimeException e) { /* the other way */ }
        if (!Storage.allowed(a)) { Storage.ask(a, ACCESS); return; }
        Storage.browse(a, null, new String[]{".jpg", ".jpeg", ".png", ".webp", ".gif", ".bmp", ".heic", ".heif", ".avif"}, f -> took(List.of(Uri.fromFile(f))));
    }

    void took(List<Uri> all) {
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
                for (File f : good) b.add(f);
                if (good.size() < all.size()) Ui.say(a, "Not a picture Android can open");
                desk.planDraw();
                fill();
            });
        }).start();
    }
}
