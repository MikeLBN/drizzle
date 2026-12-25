// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.content.res.Configuration;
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
    private final List<DeskPicture> pictures = new ArrayList<>();
    private boolean front;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        desk = ((App) getApplication()).desktop();
        build();
    }

    private void build() {
        LinearLayout page = Ui.column(this);
        page.addView(Ui.bar(this, "Widgets", "", false, Ui.withIcon(Ui.primary(this, "Add", () -> add(this)), R.drawable.i_add)));
        list = Ui.column(this);
        page.addView(Ui.scroll(this, list), new LinearLayout.LayoutParams(-1, 0, 1));
        Nav.with(this, page);
    }

    @Override public void onConfigurationChanged(Configuration k) { super.onConfigurationChanged(k); rest(); build(); if (front) show(); }
    @Override protected void onResume() { super.onResume(); front = true; show(); }
    @Override protected void onPause() { front = false; rest(); super.onPause(); }

    static void add(Activity a) { if (!WidgetActivity.add(a)) Ui.box(a, "Add a widget").setView(Ui.pad(a, Ui.words(a, "Hold the home screen, tap Widgets, then Drizzle."))).setPositiveButton("OK", null).show(); }

    private void rest() { for (DeskPicture p : pictures) p.desk.gone(p); pictures.clear(); }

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
        DeskPicture p = new DeskPicture(this, w, 0);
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
}
