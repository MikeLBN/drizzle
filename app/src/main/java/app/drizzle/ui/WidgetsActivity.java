// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import app.drizzle.App;
import app.drizzle.R;

/** Every widget on the home screen as it looks now. A tap opens its page. */
public final class WidgetsActivity extends Activity {
    private Desktop desk;
    private LinearLayout list;
    private final List<Picture> pictures = new ArrayList<>();
    private boolean front;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        desk = ((App) getApplication()).desktop();
        build();
    }

    private void build() {
        LinearLayout page = Ui.column(this);
        page.addView(Ui.bar(this, "Widgets", "", false, Ui.withIcon(Ui.primary(this, "Add", this::add), R.drawable.i_add)));
        list = Ui.column(this);
        page.addView(Ui.scroll(this, list), new LinearLayout.LayoutParams(-1, 0, 1));
        Nav.with(this, page);
    }

    @Override public void onConfigurationChanged(Configuration k) { super.onConfigurationChanged(k); rest(); build(); if (front) show(); }
    @Override protected void onResume() { super.onResume(); front = true; show(); }
    @Override protected void onPause() { front = false; rest(); super.onPause(); }

    private void add() { if (!WidgetActivity.add(this)) Ui.box(this, "Add a widget").setView(Ui.pad(this, Ui.words(this, "Hold the home screen, tap Widgets, then Drizzle."))).setPositiveButton("OK", null).show(); }

    private void rest() { for (Picture p : pictures) p.widget.gone(p); pictures.clear(); }

    private void show() {
        rest();
        list.removeAllViews();
        desk.widgets.start();
        for (Widget w : desk.widgets.all()) card(w);
        if (pictures.isEmpty()) list.addView(Ui.empty(this, R.drawable.i_widgets, "No widgets on the home screen"));
    }

    private void card(Widget w) {
        w.fit();
        LinearLayout c = Ui.column(this), r = Ui.row(this), t = Ui.column(this);
        c.setBackground(Ui.back(this, Ui.CARD, Ui.ROUND));
        c.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        c.setFocusable(true);
        c.setContentDescription("Widget: " + w.name());
        c.setOnClickListener(v -> startActivity(w.page(WidgetActivity.class)));
        Picture p = new Picture(this, w);
        pictures.add(p);
        c.addView(p, new LinearLayout.LayoutParams(-1, -2));
        TextView n = Ui.medium(Ui.text(this, w.name(), 16, Ui.TEXT));
        n.setMaxLines(2);
        n.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(n);
        if (w.draft()) t.addView(Ui.text(this, "Has changes that aren't saved", 13, Ui.FAINT));
        t.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 8), 0);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        View layouts = Ui.withIcon(Ui.button(this, "Layouts", () -> startActivity(w.page(WidgetActivity.class).putExtra("layouts", true))), R.drawable.i_layouts);
        LinearLayout.LayoutParams o = new LinearLayout.LayoutParams(-2, -2);
        o.rightMargin = Ui.dp(this, 8);
        r.addView(layouts, o);
        r.addView(Ui.withIcon(Ui.button(this, w.live ? "Live" : "Once a minute", () -> WidgetActivity.pace(this, w, this::show)), R.drawable.i_clock));
        r.setPadding(0, Ui.dp(this, 10), 0, 0);
        c.addView(r);
        LinearLayout.LayoutParams g = new LinearLayout.LayoutParams(-1, -2);
        g.topMargin = Ui.dp(this, 12);
        list.addView(c, g);
        w.show(p);
    }

    /** A widget with its skins going on, as big as the card or in its real size. */
    private static final class Picture extends View implements Desktop.Screen {
        final Widget widget;
        private final Paint back = new Paint(Paint.DITHER_FLAG);

        Picture(Context c, Widget w) {
            super(c);
            widget = w;
            setBackground(Ui.shape(c, Ui.BACK, Ui.SMALL));
            setClipToOutline(true);
        }
        private int edge() { return Ui.dp(this, 14); }
        private float scale(int w) { return Math.min(1, Math.min((w - 2f * edge()) / widget.width, Ui.dp(this, 300) / (float) widget.height)); }

        @Override protected void onMeasure(int w, int h) { int wide = MeasureSpec.getSize(w); setMeasuredDimension(wide, Math.round(widget.height * scale(wide)) + 2 * edge()); }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) { back.setShader(new LinearGradient(0, 0, w * 0.4f, h, 0xFF2A3B52, 0xFF131A26, Shader.TileMode.CLAMP)); }
        @Override public void redraw() { invalidate(); }

        @Override protected void onDraw(Canvas c) {
            c.drawPaint(back);
            float s = scale(getWidth());
            c.translate((getWidth() - widget.width * s) / 2, edge());
            c.scale(s, s);
            c.clipRect(0, 0, widget.width, widget.height);
            widget.draw(c);
            if (!widget.shown().isEmpty()) return;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0x80FFFFFF);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(Ui.dp(this, 15) / s);
            c.drawText("No skins yet", widget.width / 2f, widget.height / 2f, p);
        }
    }
}
