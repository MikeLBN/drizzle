// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import app.drizzle.R;

/** The few views the app is made of, so that every page looks the same. All of them can be reached with a remote. */
final class Ui {
    /** The page, a card on it, something to press on a card, and lines. */
    static final int BACK = 0xFF0D1015, CARD = 0xFF171B22, HIGH = 0xFF262D38, LINE = 0x14FFFFFF;
    /** The accents are the colors of the app's icon. ON is for text on them. */
    static final int TEXT = 0xFFE9EDF3, FAINT = 0xFF98A2B0, ACCENT = 0xFFA1C6EA, ON = 0xFF0E1A28, WARN = 0xFFF2C865, BAD = 0xFFF08A7E;
    /** Round corners of cards and of smaller things. */
    static final int ROUND = 20, SMALL = 14;
    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private Ui() {}

    static int dp(View v, float d) { return Math.round(v.getResources().getDisplayMetrics().density * d); }
    static int dp(Context a, float d) { return Math.round(a.getResources().getDisplayMetrics().density * d); }

    static void say(Activity a, String s) { Toast.makeText(a, s, Toast.LENGTH_LONG).show(); }
    static String why(Exception e) { return e.getMessage() == null ? e.toString() : e.getMessage(); }
    static boolean tv(Context c) { return c.getPackageManager().hasSystemFeature("android.software.leanback"); }
    /** Whether there is more room next to things than below them. */
    static boolean wide(Context c) { Configuration k = c.getResources().getConfiguration(); return k.screenWidthDp > k.screenHeightDp && k.screenWidthDp >= 560; }

    // ---- small things

    static GradientDrawable shape(Context a, int color, float corner) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(a, corner)); return g; }

    /** A rounded background with a frame around it while a remote's focus is on it. */
    static Drawable back(Context a, int color, float corner) {
        StateListDrawable s = new StateListDrawable();
        GradientDrawable on = shape(a, color, corner);
        on.setStroke(dp(a, 2), ACCENT);
        s.addState(new int[]{android.R.attr.state_focused}, on);
        s.addState(new int[0], shape(a, color, corner));
        return new RippleDrawable(ColorStateList.valueOf(0x30FFFFFF), s, shape(a, 0xFFFFFFFF, corner));
    }

    static java.io.InputStream stream(Context c, android.net.Uri u) throws java.io.IOException {
        java.io.InputStream in;
        try { in = "file".equals(u.getScheme()) ? new java.io.FileInputStream(String.valueOf(u.getPath())) : c.getContentResolver().openInputStream(u); } catch (SecurityException e) { throw new java.io.IOException("Android doesn't allow reading this file"); }
        if (in == null) throw new java.io.IOException("Can't read the file");
        return in;
    }

    static TextView text(Context a, String s, float size, int color) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0, 1.12f);
        return t;
    }
    static TextView medium(TextView t) { t.setTypeface(MEDIUM); return t; }

    static ImageView icon(Context a, int which, int color) {
        ImageView v = new ImageView(a);
        v.setImageResource(which);
        v.setImageTintList(ColorStateList.valueOf(color));
        v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        return v;
    }

    private static TextView pill(Context a, String s, int color, int fill, Runnable r) {
        TextView t = medium(text(a, s, 14, color));
        t.setSingleLine();
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(a, 40));
        t.setPadding(dp(a, 16), 0, dp(a, 16), 0);
        t.setBackground(back(a, fill, 20));
        t.setFocusable(true);
        t.setOnClickListener(v -> r.run());
        return t;
    }
    static TextView button(Context a, String s, Runnable r) { return pill(a, s, TEXT, HIGH, r); }
    /** The one thing a page is for. */
    static TextView primary(Context a, String s, Runnable r) { return pill(a, s, ON, ACCENT, r); }
    /** A button that has nothing to do just now stays, but steps back. */
    static void dim(TextView t, boolean on) { t.setBackground(back(t.getContext(), on ? HIGH : ACCENT, 21)); t.setTextColor(on ? FAINT : ON); }
    static TextView withIcon(TextView t, int which) {
        Drawable d = t.getContext().getDrawable(which).mutate();
        d.setTint(t.getCurrentTextColor());
        int s = dp(t, 18);
        d.setBounds(0, 0, s, s);
        t.setCompoundDrawablesRelative(d, null, null, null);
        t.setCompoundDrawablePadding(dp(t, 8));
        t.setPadding(dp(t, 13), 0, t.getPaddingEnd(), 0);
        return t;
    }
    /** One of several to choose from, or something that is on or off. */
    static TextView chip(Context a, String s, boolean on, Runnable r) {
        TextView t = pill(a, s, on ? ON : TEXT, on ? ACCENT : HIGH, r);
        t.setMinHeight(dp(a, 36));
        t.setSelected(on);
        return t;
    }

    static ImageView iconButton(Context a, int which, String about, Runnable r) {
        ImageView v = icon(a, which, TEXT);
        v.setBackground(back(a, 0, 22));
        v.setContentDescription(about);
        v.setFocusable(true);
        v.setOnClickListener(x -> r.run());
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(a, 44), dp(a, 44)));
        return v;
    }

    /** An icon over its name, for the few things a page does. */
    static LinearLayout tile(Context a, int which, String name, Runnable r) {
        LinearLayout l = column(a);
        l.setGravity(Gravity.CENTER);
        l.setBackground(back(a, CARD, 18));
        l.setMinimumHeight(dp(a, 64));
        l.setPadding(dp(a, 4), dp(a, 8), dp(a, 4), dp(a, 8));
        l.addView(icon(a, which, ACCENT), new LinearLayout.LayoutParams(dp(a, 24), dp(a, 24)));
        TextView t = medium(text(a, name, 12, TEXT));
        t.setSingleLine();
        t.setPadding(0, dp(a, 6), 0, 0);
        t.setGravity(Gravity.CENTER);
        l.addView(t);
        l.setFocusable(true);
        l.setContentDescription(name);
        l.setOnClickListener(v -> r.run());
        return l;
    }

    static LinearLayout.LayoutParams gap(Context a, int w, int h, float weight, int side) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h, weight);
        p.setMargins(dp(a, side), 0, dp(a, side), 0);
        return p;
    }

    static LinearLayout column(Context a) { LinearLayout l = new LinearLayout(a); l.setOrientation(LinearLayout.VERTICAL); return l; }
    static LinearLayout row(Context a) { LinearLayout l = new LinearLayout(a); l.setGravity(Gravity.CENTER_VERTICAL); return l; }

    // ---- lists that fold

    /** How far a folder's content is set in, for each folder it is in. */
    static int inset(Context a, int depth) { return dp(a, 16 * Math.min(depth, 5)); }

    /** The line above a part of a list, which folds it. was: one to fill again, or null. r: null where the list itself takes the tap. */
    static LinearLayout head(Activity a, LinearLayout was, String name, int depth, boolean folder, boolean open, String count, Runnable r) {
        LinearLayout out = was, l;
        if (out == null) {
            out = column(a);
            l = row(a);
            if (r != null) l.setBackground(back(a, 0, 16));
            l.setMinimumHeight(dp(a, 48));
            l.addView(icon(a, R.drawable.i_chevron, FAINT), new LinearLayout.LayoutParams(dp(a, 20), dp(a, 20)));
            LinearLayout.LayoutParams f = new LinearLayout.LayoutParams(dp(a, 20), dp(a, 20));
            f.leftMargin = dp(a, 8);
            l.addView(icon(a, R.drawable.i_folder, FAINT), f);
            TextView n = medium(text(a, "", 17, TEXT));
            n.setSingleLine();
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            n.setPadding(dp(a, 10), 0, dp(a, 10), 0);
            l.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
            l.addView(text(a, "", 14, FAINT));
            if (android.os.Build.VERSION.SDK_INT >= 28) l.setAccessibilityHeading(true);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.setMargins(dp(a, 10), 0, dp(a, 10), 0);
            out.addView(l, p);
        }
        l = (LinearLayout) out.getChildAt(0);
        l.setPadding(dp(a, 8) + inset(a, depth), 0, dp(a, 14), 0);
        l.getChildAt(0).setRotation(open ? 90 : 0);
        l.getChildAt(1).setVisibility(folder ? View.VISIBLE : View.GONE);
        TextView n = (TextView) l.getChildAt(2);
        n.setText(name);
        n.setTextSize(depth == 0 ? 17 : 15);
        ((TextView) l.getChildAt(3)).setText(count);
        if (r != null) l.setOnClickListener(v -> r.run());
        return out;
    }

    // ---- pages

    /** The top of a page: the way back if there is one, its name with a line under it, and what it can do. */
    static LinearLayout bar(Activity a, String title, String about, boolean back, View... does) {
        LinearLayout l = row(a), t = column(a);
        // a remote has its own
        boolean arrow = back && !tv(a);
        l.setMinimumHeight(dp(a, 64));
        l.setPadding(dp(a, arrow ? 6 : 20), dp(a, 8), dp(a, 12), dp(a, 8));
        if (arrow) l.addView(iconButton(a, R.drawable.i_back, "Back", a::onBackPressed));
        TextView n = medium(text(a, title, back ? 20 : 24, TEXT)), s = text(a, about, 13, FAINT);
        n.setSingleLine();
        n.setEllipsize(TextUtils.TruncateAt.END);
        n.setTag("title");
        if (Build.VERSION.SDK_INT >= 28) n.setAccessibilityHeading(true);
        s.setSingleLine();
        s.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        s.setPadding(0, dp(a, 3), 0, 0);
        s.setTag("about");
        s.setVisibility(about.isEmpty() ? View.GONE : View.VISIBLE);
        t.addView(n);
        t.addView(s);
        t.setPadding(dp(a, arrow ? 6 : 0), 0, dp(a, 8), 0);
        l.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        for (View v : does) l.addView(v, v.getLayoutParams() == null ? gap(a, -2, -2, 0, 3) : v.getLayoutParams());
        return l;
    }

    /** A page that scrolls, not wider than it's easy to read. */
    static ScrollView scroll(Activity a, LinearLayout list) {
        list.setPadding(dp(a, 14), dp(a, 2), dp(a, 14), dp(a, 24));
        FrameLayout middle = new FrameLayout(a) {
            @Override protected void onMeasure(int w, int h) { list.getLayoutParams().width = Math.min(View.MeasureSpec.getSize(w), dp(this, 960)); super.onMeasure(w, h); }
        };
        middle.addView(list, new FrameLayout.LayoutParams(-1, -2, Gravity.START));
        ScrollView s = new ScrollView(a);
        s.addView(middle);
        return s;
    }

    /** Things that belong together, with a name above them. */
    static LinearLayout card(Context a, LinearLayout to, String name) {
        if (!name.isEmpty()) {
            TextView t = medium(text(a, name, 13, FAINT));
            t.setPadding(dp(a, 16), dp(a, to.getChildCount() == 0 ? 6 : 20), dp(a, 14), dp(a, 8));
            if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
            to.addView(t);
        }
        LinearLayout c = column(a);
        c.setBackground(shape(a, CARD, ROUND));
        c.setClipToOutline(true);
        c.setPadding(dp(a, 4), dp(a, 4), dp(a, 4), dp(a, 4));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        if (name.isEmpty()) p.topMargin = dp(a, 10);
        to.addView(c, p);
        return c;
    }

    /** One line of a card: an icon or 0, a name, what it's set to, and room for a switch at the end. */
    static LinearLayout item(Context a, int which, String name, CharSequence about, Runnable r) {
        LinearLayout l = row(a), t = column(a);
        l.setPadding(dp(a, 12), dp(a, 10), dp(a, 12), dp(a, 10));
        l.setMinimumHeight(dp(a, 56));
        l.setBackground(back(a, 0, 16));
        l.setFocusable(true);
        l.setOnClickListener(v -> r.run());
        if (which != 0) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(a, 24), dp(a, 24)); p.setMarginEnd(dp(a, 16)); l.addView(icon(a, which, FAINT), p); }
        t.addView(text(a, name, 16, TEXT));
        if (about.length() > 0) { TextView s = text(a, "", 13, FAINT); s.setText(about); s.setPadding(0, dp(a, 4), 0, 0); t.addView(s); }
        l.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        return l;
    }

    /** What stands in place of a list with nothing in it. */
    static LinearLayout empty(Context a, int which, String text, View... does) {
        LinearLayout l = column(a);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        l.setPadding(dp(a, 24), dp(a, 72), dp(a, 24), dp(a, 24));
        FrameLayout f = new FrameLayout(a);
        f.setBackground(shape(a, CARD, 40));
        f.addView(icon(a, which, ACCENT), new FrameLayout.LayoutParams(dp(a, 34), dp(a, 34), Gravity.CENTER));
        l.addView(f, new LinearLayout.LayoutParams(dp(a, 80), dp(a, 80)));
        TextView t = text(a, text, 16, FAINT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(a, 18), 0, dp(a, 18));
        l.addView(t);
        for (View v : does) l.addView(v, new LinearLayout.LayoutParams(-2, -2));
        return l;
    }

    /** Buttons in as many lines as they need. */
    static final class Lines extends ViewGroup {
        private final int gap;
        Lines(Context a) { super(a); gap = dp(a, 6); }
        @Override protected void onMeasure(int w, int h) { setMeasuredDimension(View.MeasureSpec.getSize(w), place(View.MeasureSpec.getSize(w), true)); }
        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) { place(r - l, false); }
        private int place(int wide, boolean measure) {
            int x = getPaddingLeft(), y = getPaddingTop(), high = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (measure) v.measure(View.MeasureSpec.makeMeasureSpec(wide, View.MeasureSpec.AT_MOST), View.MeasureSpec.UNSPECIFIED);
                int w = v.getMeasuredWidth();
                if (x > getPaddingLeft() && x + w > wide - getPaddingRight()) { x = getPaddingLeft(); y += high + gap; high = 0; }
                if (!measure) v.layout(x, y, x + w, y + v.getMeasuredHeight());
                x += w + gap;
                high = Math.max(high, v.getMeasuredHeight());
            }
            return y + high + getPaddingBottom();
        }
    }

    /** Buttons that may need more room than there is. */
    static HorizontalScrollView strip(Context a, LinearLayout l) {
        HorizontalScrollView s = new HorizontalScrollView(a);
        s.setHorizontalScrollBarEnabled(false);
        s.setClipToPadding(false);
        s.addView(l);
        return s;
    }

    static void tint(CompoundButton b) {
        int[][] states = {{android.R.attr.state_checked}, {}};
        b.setButtonTintList(new ColorStateList(states, new int[]{ACCENT, FAINT}));
        if (!(b instanceof android.widget.Switch)) return;
        ((android.widget.Switch) b).setThumbTintList(new ColorStateList(states, new int[]{ACCENT, FAINT}));
        ((android.widget.Switch) b).setTrackTintList(new ColorStateList(states, new int[]{0x80A1C6EA, 0x50FFFFFF}));
    }

    static CheckBox check(Context a, String s, boolean on) {
        CheckBox b = new CheckBox(a);
        b.setText(s);
        b.setTextSize(15);
        b.setTextColor(TEXT);
        b.setPadding(dp(a, 8), dp(a, 8), 0, dp(a, 8));
        b.setChecked(on);
        tint(b);
        return b;
    }

    static EditText field(Context a, String hint) {
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setTextSize(16);
        e.setTextColor(TEXT);
        e.setHintTextColor(0xFF6D7785);
        e.setPadding(dp(a, 14), dp(a, 12), dp(a, 14), dp(a, 12));
        StateListDrawable s = new StateListDrawable();
        GradientDrawable on = shape(a, BACK, 12);
        on.setStroke(dp(a, 2), ACCENT);
        s.addState(new int[]{android.R.attr.state_focused}, on);
        s.addState(new int[0], shape(a, BACK, 12));
        e.setBackground(s);
        return e;
    }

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
    /** Lets a page draw behind the bars. clear() keeps its content out of there. */
    static void whole(Activity a) {
        if (Build.VERSION.SDK_INT >= 30) a.getWindow().setDecorFitsSystemWindows(false);
        else a.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    // ---- windows

    /** Every window the app opens. */
    static AlertDialog.Builder box(Activity a, String title) {
        AlertDialog.Builder b = new AlertDialog.Builder(a, R.style.Box);
        if (title.isEmpty()) return b;
        TextView t = medium(text(a, title, 20, TEXT));
        t.setPadding(dp(a, 24), dp(a, 22), dp(a, 24), dp(a, 10));
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return b.setCustomTitle(t);
    }

    /** Something to read, or a field, with the window's usual margins. */
    static View pad(Activity a, View v) {
        FrameLayout f = new FrameLayout(a);
        f.setPadding(dp(a, 24), dp(a, 6), dp(a, 24), dp(a, 6));
        f.addView(v);
        ScrollView s = new ScrollView(a);
        s.addView(f);
        return s;
    }
    static TextView words(Activity a, CharSequence s) { TextView t = text(a, "", 15, 0xFFC3CAD5); t.setText(s); t.setLineSpacing(0, 1.25f); return t; }

    static void list(Activity a, String title, List<String> items, IntConsumer pick) { choose(a, title, items, -1, pick); }

    static AlertDialog choose(Activity a, String title, List<String> items, int now, IntConsumer pick) {
        LinearLayout all = column(a);
        AlertDialog[] d = {null};
        View[] at = {null};
        for (int i = 0; i < items.size(); i++) {
            int k = i;
            String[] s = items.get(i).split("\n", 2);
            LinearLayout r = item(a, 0, s[0], s.length > 1 ? s[1] : "", () -> { d[0].dismiss(); pick.accept(k); });
            r.setMinimumHeight(dp(a, 52));
            if (i == now) { r.addView(icon(a, R.drawable.i_check, ACCENT), new LinearLayout.LayoutParams(dp(a, 24), dp(a, 24))); r.setSelected(true); at[0] = r; }
            all.addView(r);
        }
        sheet(a, title, all, d);
        if (at[0] != null) all.post(() -> { at[0].requestRectangleOnScreen(new android.graphics.Rect(0, 0, 1, at[0].getHeight())); at[0].requestFocus(); });
        return d[0];
    }

    static void sure(Activity a, String question, String yes, Runnable r) {
        box(a, "").setView(top(a, pad(a, words(a, question)))).setPositiveButton(yes, (d, w) -> r.run()).setNegativeButton("Cancel", null).show();
    }
    private static View top(Activity a, View v) { v.setPadding(0, dp(a, 18), 0, 0); return v; }

    static void ask(Activity a, String title, String text, Consumer<String> done) {
        EditText e = field(a, "");
        e.setText(text);
        e.setSelection(e.length());
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        AlertDialog d = box(a, title).setView(pad(a, e)).setPositiveButton("OK", (x, w) -> done.accept(e.getText().toString().trim())).setNegativeButton("Cancel", null).create();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
        e.requestFocus();
    }

    /** What can be done, each with its icon, under some words. */
    static final class Menu {
        private final Activity a;
        private final LinearLayout all;
        private final AlertDialog[] d = {null};
        private LinearLayout to;
        Menu(Activity a) { this.a = a; all = to = column(a); }

        Menu words(CharSequence s) {
            if (s.length() == 0) return this;
            TextView t = Ui.words(a, s);
            t.setTextSize(14);
            t.setPadding(dp(a, 12), dp(a, 2), dp(a, 12), dp(a, 12));
            to.addView(t);
            return this;
        }
        Menu view(View v, int high) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, high); p.setMargins(dp(a, 12), dp(a, 2), dp(a, 12), dp(a, 12)); to.addView(v, p); return this; }
        Menu add(int icon, String name, Runnable r) { return add(icon, name, "", r); }
        Menu add(int icon, String name, String about, Runnable r) {
            LinearLayout l = item(a, icon, name, about, () -> { d[0].dismiss(); r.run(); });
            l.setMinimumHeight(dp(a, 50));
            to.addView(l);
            return this;
        }
        /** Starts a group of its own, in a box of another color. */
        Menu box(String name) {
            to = column(a);
            to.setBackground(shape(a, 0x1CA1C6EA, 18));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.bottomMargin = dp(a, 8);
            all.addView(to, p);
            return name(name, ACCENT);
        }
        Menu unbox(String name) { to = all; return name(name, FAINT); }
        private Menu name(String s, int color) {
            TextView t = medium(text(a, s, 12, color));
            t.setPadding(dp(a, 12), dp(a, 12), dp(a, 12), dp(a, 4));
            if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
            to.addView(t);
            return this;
        }
        Menu line() {
            View v = new View(a);
            v.setBackgroundColor(0x20FFFFFF);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(a, 1));
            p.setMargins(dp(a, 12), dp(a, 4), dp(a, 12), dp(a, 4));
            to.addView(v, p);
            return this;
        }
        AlertDialog show(String title) { return sheet(a, title, all, d); }
    }

    /** Lists come up from the bottom, where the thumb is. On a wide screen they are in the middle. */
    private static AlertDialog sheet(Activity a, String title, LinearLayout all, AlertDialog[] d) {
        all.setPadding(dp(a, 12), dp(a, 0), dp(a, 12), dp(a, 12));
        ScrollView s = new ScrollView(a);
        s.addView(all);
        d[0] = box(a, title).setView(s).create();
        Window w = d[0].getWindow();
        if (!wide(a)) { w.setGravity(Gravity.BOTTOM); w.setWindowAnimations(R.style.Up); }
        d[0].show();
        if (!wide(a)) w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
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
        b.setProgressTintList(ColorStateList.valueOf(ACCENT));
        b.setThumbTintList(ColorStateList.valueOf(ACCENT));
        b.setProgressBackgroundTintList(ColorStateList.valueOf(0x60FFFFFF));
        b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) { if (user) { v.setText(from + p * step + unit); change.accept(from + p * step); } }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        v.setGravity(Gravity.END);
        l.addView(n, new LinearLayout.LayoutParams(dp(a, 96), -2));
        l.addView(b, new LinearLayout.LayoutParams(0, dp(a, 40), 1));
        l.addView(v, new LinearLayout.LayoutParams(dp(a, 48), -2));
        return l;
    }
}
