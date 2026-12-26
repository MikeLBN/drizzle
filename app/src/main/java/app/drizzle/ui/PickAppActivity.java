// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.List;
import java.util.function.Consumer;

import app.drizzle.App;
import app.drizzle.phone.Apps;

/** A small window over the home screen with the phone's apps, for a skin that lets the user choose one. */
public final class PickAppActivity extends Activity {
    private String answer;

    @SuppressWarnings("unchecked")
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Desktop desk = ((App) getApplication()).desktop();
        int number = getIntent().getIntExtra("question", 0);
        Object[] o = desk.questions.get(number);
        if (o == null) { finish(); return; }        // Android ended the app meanwhile
        List<Apps.One> all = Apps.all(this);
        ListView v = new ListView(this);
        v.setId(android.R.id.list);
        v.setDivider(null);
        v.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return all.size() + 1; }
            @Override public Object getItem(int i) { return i == 0 ? "" : all.get(i - 1).id; }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View was, ViewGroup in) {
                LinearLayout l = (LinearLayout) was;
                if (l == null) {
                    l = Ui.row(PickAppActivity.this);
                    l.setPadding(Ui.dp(l, 24), Ui.dp(l, 8), Ui.dp(l, 24), Ui.dp(l, 8));
                    l.addView(new ImageView(PickAppActivity.this), new LinearLayout.LayoutParams(Ui.dp(l, 40), Ui.dp(l, 40)));
                    TextView t = Ui.text(PickAppActivity.this, "", 16, Ui.TEXT);
                    t.setPadding(Ui.dp(l, 16), 0, 0, 0);
                    l.addView(t);
                }
                ((ImageView) l.getChildAt(0)).setImageDrawable(i == 0 ? null : all.get(i - 1).icon(PickAppActivity.this));
                ((TextView) l.getChildAt(1)).setText(i == 0 ? "No app" : all.get(i - 1).name);
                return l;
            }
        });
        AlertDialog d = Ui.box(this, "Choose an app").setView(v).setNegativeButton("Cancel", null).setOnDismissListener(x -> {
            if (isChangingConfigurations()) return;
            desk.questions.remove(number);
            if (answer != null) ((Consumer<String>) o[1]).accept(answer);
            finish();
            overridePendingTransition(0, 0);
        }).create();
        v.setOnItemClickListener((p, w, i, id) -> { answer = (String) p.getItemAtPosition(i); d.dismiss(); });
        d.show();
    }
}
