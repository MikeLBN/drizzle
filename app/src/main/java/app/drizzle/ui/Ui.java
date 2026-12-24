// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** The few views the app is made of. All of them can be reached with a remote. */
final class Ui {
    static final int TEXT = 0xFFFFFFFF, FAINT = 0xFFA8B0BC, WARN = 0xFFF2B84B, PANEL = 0xFF161B24, BUTTON = 0xE0283040, ACCENT = 0xFF8FB4FF;
    private Ui() {}

    static int dp(View v, float d) { return Math.round(v.getResources().getDisplayMetrics().density * d); }
    static int dp(Activity a, float d) { return Math.round(a.getResources().getDisplayMetrics().density * d); }

    static void say(Activity a, String s) { Toast.makeText(a, s, Toast.LENGTH_LONG).show(); }
    static String why(Exception e) { return e.getMessage() == null ? e.toString() : e.getMessage(); }

    /** A rounded background with a frame around it while a remote's focus is on it. */
    static Drawable back(Activity a, int color, float corner) {
        StateListDrawable s = new StateListDrawable();
        for (int focus = 1; focus >= 0; focus--) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(color);
            g.setCornerRadius(dp(a, corner));
            if (focus == 1) g.setStroke(dp(a, 2), ACCENT);
            s.addState(focus == 1 ? new int[]{android.R.attr.state_focused} : new int[0], g);
        }
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(dp(a, corner));
        return new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), s, mask);
    }

    static TextView text(Activity a, String s, float size, int color) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    static TextView button(Activity a, String s, Runnable r) {
        TextView t = text(a, s, 14, TEXT);
        t.setSingleLine();
        t.setPadding(dp(a, 12), dp(a, 12), dp(a, 12), dp(a, 12));
        t.setBackground(back(a, BUTTON, 22));
        t.setFocusable(true);
        t.setOnClickListener(v -> r.run());
        return t;
    }

    static LinearLayout.LayoutParams gap(Activity a, int w, int h, float weight, int side) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h, weight);
        p.setMargins(dp(a, side), 0, dp(a, side), 0);
        return p;
    }

    static LinearLayout column(Activity a) { LinearLayout l = new LinearLayout(a); l.setOrientation(LinearLayout.VERTICAL); return l; }
    static LinearLayout row(Activity a) { LinearLayout l = new LinearLayout(a); l.setGravity(Gravity.CENTER_VERTICAL); return l; }

    /** Keeps a page clear of the bars, the camera and the keyboard. */
    static void clear(View all) {
        all.setOnApplyWindowInsetsListener((v, i) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets s = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime() | WindowInsets.Type.displayCutout());
                v.setPadding(s.left, s.top, s.right, s.bottom);
            } else v.setPadding(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(), i.getSystemWindowInsetRight(), i.getSystemWindowInsetBottom());
            return i;
        });
    }

    static void list(Activity a, String title, List<String> items, IntConsumer pick) {
        new AlertDialog.Builder(a).setTitle(title).setItems(items.toArray(new String[0]), (d, i) -> pick.accept(i)).show();
    }

    static void choose(Activity a, String title, List<String> items, int now, IntConsumer pick) {
        new AlertDialog.Builder(a).setTitle(title).setSingleChoiceItems(items.toArray(new String[0]), now, (d, i) -> { d.dismiss(); pick.accept(i); }).show();
    }

    static void sure(Activity a, String question, String yes, Runnable r) {
        new AlertDialog.Builder(a).setMessage(question).setPositiveButton(yes, (d, w) -> r.run()).setNegativeButton("Cancel", null).show();
    }

    static void ask(Activity a, String title, String text, Consumer<String> done) {
        EditText e = new EditText(a);
        e.setText(text);
        e.setSelection(e.length());
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        FrameLayout f = new FrameLayout(a);
        f.setPadding(dp(a, 20), dp(a, 8), dp(a, 20), 0);
        f.addView(e);
        new AlertDialog.Builder(a).setTitle(title).setView(f).setPositiveButton("OK", (d, w) -> done.accept(e.getText().toString().trim())).setNegativeButton("Cancel", null).show();
    }

    /** Text with rows to tap under it. */
    static AlertDialog sheet(Activity a, String title, CharSequence text, List<String> names, List<Runnable> what) {
        LinearLayout all = column(a);
        all.setPadding(dp(a, 12), dp(a, 6), dp(a, 12), dp(a, 6));
        AlertDialog[] d = {null};
        if (text.length() > 0) {
            TextView t = text(a, "", 14, FAINT);
            t.setText(text);
            t.setPadding(dp(a, 12), dp(a, 4), dp(a, 12), dp(a, 10));
            all.addView(t);
        }
        rows(a, all, names, what, d);
        return show(a, title, all, d);
    }

    /** One row for each name. A name of nothing but dashes is a line. */
    private static void rows(Activity a, LinearLayout to, List<String> names, List<Runnable> what, AlertDialog[] d) {
        for (int i = 0; i < names.size(); i++) {
            if (names.get(i).replace("-", "").isEmpty()) {
                View line = new View(a);
                line.setBackgroundColor(0x30FFFFFF);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(a, 1));
                p.setMargins(dp(a, 12), dp(a, 4), dp(a, 12), dp(a, 4));
                to.addView(line, p);
                continue;
            }
            Runnable r = what.get(i);
            TextView t = text(a, names.get(i), 16, TEXT);
            t.setPadding(dp(a, 12), dp(a, 12), dp(a, 12), dp(a, 12));
            t.setBackground(back(a, 0, 8));
            t.setFocusable(true);
            t.setOnClickListener(v -> { d[0].dismiss(); r.run(); });
            to.addView(t);
        }
    }

    /** A skin's menu: what the skin brings stands in a box of its own, above what the app does with every skin. */
    static AlertDialog menu(Activity a, String title, List<String> skins, List<Runnable> skinDoes, List<String> names, List<Runnable> what) {
        LinearLayout all = column(a);
        all.setPadding(dp(a, 12), dp(a, 6), dp(a, 12), dp(a, 6));
        AlertDialog[] d = {null};
        if (!skins.isEmpty()) {
            LinearLayout box = column(a);
            GradientDrawable g = new GradientDrawable();
            g.setColor(0x228FB4FF);
            g.setStroke(dp(a, 1), 0x668FB4FF);
            g.setCornerRadius(dp(a, 12));
            box.setBackground(g);
            box.setPadding(dp(a, 4), dp(a, 4), dp(a, 4), dp(a, 4));
            box.addView(label(a, "Skin", ACCENT));
            rows(a, box, skins, skinDoes, d);
            all.addView(box);
            TextView app = label(a, "App", FAINT);
            app.setPadding(dp(a, 12), dp(a, 14), dp(a, 12), dp(a, 2));
            all.addView(app);
        }
        rows(a, all, names, what, d);
        return show(a, title, all, d);
    }

    private static TextView label(Activity a, String s, int color) {
        TextView t = text(a, s, 12, color);
        t.setPadding(dp(a, 12), dp(a, 6), dp(a, 12), dp(a, 2));
        if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        return t;
    }

    private static AlertDialog show(Activity a, String title, View all, AlertDialog[] d) {
        ScrollView s = new ScrollView(a);
        s.addView(all);
        d[0] = new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(title).setView(s).create();
        d[0].show();
        return d[0];
    }

    /** A name, a slider and its value. step is one press on a remote. */
    static LinearLayout slider(Activity a, String name, int from, int to, int step, int now, String unit, IntConsumer change) {
        LinearLayout l = row(a);
        TextView n = text(a, name, 14, TEXT), v = text(a, now + unit, 14, FAINT);
        SeekBar b = new SeekBar(a);
        b.setMax((to - from) / step);
        b.setProgress((now - from) / step);
        b.setKeyProgressIncrement(1);
        b.setContentDescription(name);
        b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) { if (user) { v.setText(from + p * step + unit); change.accept(from + p * step); } }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        v.setGravity(Gravity.END);
        l.addView(n, new LinearLayout.LayoutParams(dp(a, 84), -2));
        l.addView(b, new LinearLayout.LayoutParams(0, dp(a, 40), 1));
        l.addView(v, new LinearLayout.LayoutParams(dp(a, 48), -2));
        return l;
    }
}
