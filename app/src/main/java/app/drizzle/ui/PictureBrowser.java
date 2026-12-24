// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Folders and the pictures in them, to pick a folder, or a picture where there is no gallery. Works with a remote. */
final class PictureBrowser extends Dialog {
    private final Activity a;
    private final boolean folders;
    private final Consumer<File> done;
    private final Map<String, File> roots;
    private final TextView title, about, use;
    private final GridView grid;
    private final List<File> shown = new ArrayList<>();
    private File dir;
    private int count;

    static void open(Activity a, File from, boolean folders, Consumer<File> done) { new PictureBrowser(a, folders, done).start(from); }

    private PictureBrowser(Activity a, boolean folders, Consumer<File> done) {
        super(a, android.R.style.Theme_DeviceDefault_NoActionBar);
        this.a = a;
        this.folders = folders;
        this.done = done;
        roots = Storage.roots(a);
        LinearLayout all = Ui.column(a), bar = Ui.row(a), text = Ui.column(a);
        all.setBackgroundColor(Ui.PANEL);
        bar.setPadding(Ui.dp(a, 16), Ui.dp(a, 10), Ui.dp(a, 10), Ui.dp(a, 6));
        title = Ui.text(a, "", 20, Ui.TEXT);
        title.setSingleLine();
        title.setEllipsize(TextUtils.TruncateAt.START);
        about = Ui.text(a, "", 13, Ui.FAINT);
        text.addView(title);
        text.addView(about);
        bar.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        use = Ui.button(a, "Use this folder", this::use);
        bar.addView(use, Ui.gap(a, -2, -2, 0, 2));
        bar.addView(Ui.button(a, "Cancel", this::dismiss), Ui.gap(a, -2, -2, 0, 2));
        all.addView(bar);
        grid = new GridView(a);
        int cell = Ui.dp(a, 104), gap = Ui.dp(a, 6);
        grid.setColumnWidth(cell);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setHorizontalSpacing(gap);
        grid.setVerticalSpacing(gap);
        grid.setPadding(gap * 2, gap, gap * 2, gap * 2);
        grid.setClipToPadding(false);
        GradientDrawable mark = new GradientDrawable();
        mark.setStroke(Ui.dp(a, 3), Ui.ACCENT);
        mark.setCornerRadius(Ui.dp(a, 8));
        grid.setSelector(mark);
        grid.setDrawSelectorOnTop(true);
        grid.setAdapter(new Tiles());
        grid.setOnItemClickListener((g, v, i, id) -> {
            File f = shown.get(i);
            if (f.isDirectory()) go(f, null); else if (!folders) { dismiss(); done.accept(f); }
        });
        all.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        Ui.clear(all);
        setContentView(all);
    }

    private void start(File from) {
        go(from != null && from.isDirectory() ? from : roots.size() == 1 ? roots.values().iterator().next() : null, null);
        show();
        grid.requestFocus();
    }

    private void use() {
        if (count == 0) { Ui.say(a, "No pictures in this folder"); return; }
        dismiss();
        done.accept(dir);
    }

    /** Shows a folder, or the drives for null. from: what the mark goes on when coming back up. */
    private void go(File d, File from) {
        dir = d;
        count = 0;
        shown.clear();
        File[] in = d == null ? roots.values().toArray(new File[0]) : d.listFiles();
        if (in != null) {
            Arrays.sort(in, (x, y) -> x.isDirectory() != y.isDirectory() ? x.isDirectory() ? -1 : 1 : Slides.compare(x.getName(), y.getName()));
            boolean top = roots.containsValue(d);
            // Android's own folder has nothing for people in it
            for (File f : in) if (!f.getName().startsWith(".") && (f.isDirectory() ? !(top && f.getName().equals("Android")) : Slides.named(f))) shown.add(f);
        }
        title.setText(d == null ? "Storage" : name(d));
        about.setText(shown.isEmpty() ? "Empty" : "");
        use.setVisibility(folders && d != null ? View.VISIBLE : View.GONE);
        ((BaseAdapter) grid.getAdapter()).notifyDataSetChanged();
        grid.setSelection(Math.max(0, shown.indexOf(from)));
        if (d == null) return;
        Slides s = new Slides(d);
        new Thread(() -> { s.read(); a.runOnUiThread(() -> { if (d == dir) { count = s.count(); about.setText(count == 1 ? "1 picture" : count == 0 ? "No pictures" : count + " pictures"); } }); }).start();
    }

    private String name(File f) { for (Map.Entry<String, File> e : roots.entrySet()) if (e.getValue().equals(f)) return e.getKey(); return f.getName(); }

    @Override public void onBackPressed() {
        if (dir == null || roots.containsValue(dir) && roots.size() < 2) { super.onBackPressed(); return; }
        go(roots.containsValue(dir) ? null : dir.getParentFile(), dir);
    }

    private final class Tiles extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View old, ViewGroup g) {
            FrameLayout v = (FrameLayout) old;
            if (v == null) {
                v = new FrameLayout(a) { @Override protected void onMeasure(int w, int h) { super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(View.MeasureSpec.getSize(w), View.MeasureSpec.EXACTLY)); } };
                v.setBackground(Ui.back(a, Ui.BUTTON, 8));
                v.setClipToOutline(true);
                ImageView p = new ImageView(a);
                p.setScaleType(ImageView.ScaleType.CENTER_CROP);
                v.addView(p, new FrameLayout.LayoutParams(-1, -1));
                TextView t = Ui.text(a, "", 13, Ui.TEXT);
                t.setBackgroundColor(0xB0101620);
                t.setPadding(Ui.dp(a, 8), Ui.dp(a, 5), Ui.dp(a, 8), Ui.dp(a, 5));
                t.setSingleLine();
                t.setEllipsize(TextUtils.TruncateAt.END);
                v.addView(t, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
            }
            File f = shown.get(i);
            boolean folder = f.isDirectory();
            Thumbs.into((ImageView) v.getChildAt(0), f, Ui.dp(a, 120));
            TextView t = (TextView) v.getChildAt(1);
            t.setVisibility(folder ? View.VISIBLE : View.GONE);
            t.setText(name(f));
            v.setContentDescription(folder ? name(f) + ", folder" : f.getName());
            return v;
        }
    }
}
