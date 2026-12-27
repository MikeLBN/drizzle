// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

import app.drizzle.App;
import app.drizzle.engine.Fonts;

/**
 * Every font that skins can use, each in its own letters. Opened from the editor (extra "pick", with the name that is there now) a tap gives
 * the name back; extra "suite" is the folder with a suite's own fonts.
 */
public final class FontsActivity extends Activity {
    private static final int FONTS = 1, ACCESS = 2;
    static final String LETTERS = "The quick brown fox jumps over the lazy dog", DIGITS = "0123456789 : % ° , .";

    private Desktop desk;
    private String pick;
    private File suite;
    private List<Fonts.Named> all = new ArrayList<>();
    /** The line above a part of the list. A tap folds what is below it. */
    static final class Head {
        final String name;
        final boolean open;
        int count;
        /** The font that is there now, when it is folded away. */
        String now = "";
        Head(String name, boolean open) { this.name = name; this.open = open; }
        @Override public String toString() { return name; }
    }

    /** What the list shows: fonts, and the lines above each part. */
    private final List<Object> rows = new ArrayList<>();
    private EditText find;
    private ListView list;
    private TextView none;
    private boolean placed;

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int i) { return rows.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int i) { return rows.get(i) instanceof Head ? 0 : 1; }
        @Override public View getView(int i, View was, ViewGroup in) {
            FontsActivity a = FontsActivity.this;
            if (rows.get(i) instanceof Head) {
                Head h = (Head) rows.get(i);
                LinearLayout l = Ui.head(a, (LinearLayout) was, h.name, 0, false, h.open, (h.now.isEmpty() ? "" : h.now + ", chosen now    ") + h.count, null);
                l.setContentDescription(h.name + ", " + (h.count == 1 ? "1 font" : h.count + " fonts") + (h.open ? ", open" : ", folded") + (h.now.isEmpty() ? "" : ", has " + h.now + ", chosen now"));
                return l;
            }
            LinearLayout l = (LinearLayout) was;
            if (l == null) {
                l = Ui.column(a);
                l.setPadding(Ui.dp(a, 20), Ui.dp(a, 9), Ui.dp(a, 20), Ui.dp(a, 9));
                TextView big = Ui.text(a, "", 23, Ui.TEXT);
                big.setSingleLine();
                l.addView(big);
                l.addView(Ui.text(a, "", 13, Ui.FAINT));
            }
            Fonts.Named f = (Fonts.Named) rows.get(i);
            TextView big = (TextView) l.getChildAt(0), small = (TextView) l.getChildAt(1);
            boolean now = f.name.equalsIgnoreCase(pick);
            big.setTypeface(f.latin ? f.face(false, false) : android.graphics.Typeface.DEFAULT);
            big.setTextColor(now ? Ui.ACCENT : Ui.TEXT);
            big.setText(f.name);
            small.setText(f.name + (f.latin ? "" : ", has no Latin letters") + (now ? ", chosen now" : ""));
            return l;
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        desk = ((App) getApplication()).desktop();
        pick = getIntent().getStringExtra("pick");
        String s = getIntent().getStringExtra("suite");
        suite = s == null ? null : new File(s);
        LinearLayout page = Ui.column(this);
        page.addView(Ui.bar(this, pick == null ? "Fonts" : "Choose a font", "", true, pick == null ? new View[]{Ui.primary(this, "Install", this::pickFonts)} : new View[0]));
        find = Ui.field(this, "Find a font");
        find.setSingleLine();
        find.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence x, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence x, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable e) { fill(); }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 4));
        page.addView(find, p);
        none = Ui.text(this, "One moment", 15, Ui.FAINT);
        none.setPadding(Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 20), 0);
        page.addView(none);
        list = new ListView(this);
        list.setId(android.R.id.list);
        list.setDivider(null);
        list.setClipToPadding(false);
        list.setPadding(0, 0, 0, Ui.dp(this, 16));
        list.setAdapter(adapter);
        list.setOnItemClickListener((v, w, i, id) -> { if (rows.get(i) instanceof Head) fold((Head) rows.get(i)); else tapped((Fonts.Named) rows.get(i)); });
        page.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        Ui.whole(this);
        Ui.clear(page);
        setContentView(page);
        read();
        if (b == null && getIntent().getBooleanExtra("install", false)) pickFonts();
    }

    /** What is on the page below stays. */
    private Runnable leave;
    @Override protected void onStart() { super.onStart(); leave = desk.join(); }
    @Override protected void onStop() { leave.run(); super.onStop(); }

    /** The phone alone has a few hundred files. */
    private void read() {
        Fonts f = desk.fonts();
        new Thread(() -> {
            List<Fonts.Named> l = f.list(suite, desk.ownFontsDir());
            runOnUiThread(() -> { if (isDestroyed()) return; all = l; fill(); });
        }).start();
    }

    private void fill() {
        String want = find.getText().toString().trim().toLowerCase(Locale.ROOT);
        Head head = null;
        rows.clear();
        int now = -1;
        for (Fonts.Named f : all) {
            if (!f.name.toLowerCase(Locale.ROOT).contains(want)) continue;
            // Android's own are many and much alike, so they start folded
            if (head == null || !f.where.equals(head.name)) rows.add(head = new Head(f.where, !want.isEmpty() || getSharedPreferences("fonts", MODE_PRIVATE).getBoolean(f.where, !f.where.equals(Fonts.PHONE))));
            head.count++;
            if (!head.open) { if (f.name.equalsIgnoreCase(pick)) head.now = f.name; continue; }
            if (f.name.equalsIgnoreCase(pick)) now = rows.size();
            rows.add(f);
        }
        none.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        if (!all.isEmpty()) none.setText("No font has this in its name");
        adapter.notifyDataSetChanged();
        // the one that is there now is in view at first
        if (!placed && !all.isEmpty()) { placed = true; if (now > 2) list.setSelection(now - 2); }
    }

    /** Kept, for this list and the editor's. */
    private void fold(Head h) {
        if (!find.getText().toString().trim().isEmpty()) return;      // what was looked for is never hidden
        getSharedPreferences("fonts", MODE_PRIVATE).edit().putBoolean(h.name, !h.open).apply();
        fill();
    }

    private void tapped(Fonts.Named f) {
        if (pick != null) { setResult(RESULT_OK, new Intent().putExtra("name", f.name)); finish(); return; }
        LinearLayout l = Ui.column(this);
        l.setPadding(Ui.dp(this, 22), Ui.dp(this, 10), Ui.dp(this, 22), 0);
        String[] names = {"", "Bold", "Italic"};
        for (int i = 0; i < 3; i++) {
            TextView t = Ui.text(this, (i == 0 ? LETTERS + "\n" + DIGITS : names[i]), i == 0 ? 26 : 20, Ui.TEXT);
            t.setTypeface(f.face(i == 1, i == 2));
            t.setPadding(0, 0, 0, Ui.dp(this, 10));
            l.addView(t);
        }
        boolean yours = f.where.equals(Fonts.YOURS);
        l.addView(Ui.text(this, "FontFace=" + f.name, 14, Ui.ACCENT));
        l.addView(Ui.text(this, f.where + ", " + f.file.getName(), 13, Ui.FAINT));
        AlertDialog.Builder d = Ui.box(this, f.name).setView(l).setNegativeButton("Close", null)
                .setPositiveButton("Copy the name", (x, w) -> { desk.copy(f.name); Ui.say(this, "Copied " + f.name); });
        if (yours) d.setNeutralButton("Remove", (x, w) -> Ui.sure(this, "Remove " + f.file.getName() + "?", "Remove", () -> { if (!f.file.delete()) Ui.say(this, "Can't delete it"); desk.fontsChanged(); read(); }));
        d.show();
    }

    // ---- installing more

    private static final String[] ENDINGS = {".ttf", ".otf", ".ttc", ".zip"};

    private void pickFonts() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        if (!Ui.tv(this)) try { startActivityForResult(i, FONTS); return; } catch (RuntimeException e) { /* the other way */ }
        if (!Storage.allowed(this)) { Storage.ask(this, ACCESS); return; }
        Storage.browse(this, null, ENDINGS, f -> install(List.of(Uri.fromFile(f))));
    }

    @Override protected void onActivityResult(int what, int result, Intent data) {
        if (what == ACCESS) { if (Storage.allowed(this)) pickFonts(); return; }
        if (what != FONTS || result != RESULT_OK || data == null) return;
        List<Uri> l = new ArrayList<>();
        if (data.getClipData() != null) for (int i = 0; i < data.getClipData().getItemCount(); i++) l.add(data.getClipData().getItemAt(i).getUri());
        else if (data.getData() != null) l.add(data.getData());
        install(l);
    }
    @Override public void onRequestPermissionsResult(int what, String[] names, int[] results) { if (what == ACCESS && Storage.allowed(this)) pickFonts(); }

    void install(List<Uri> from) {
        android.app.AlertDialog wait = Ui.box(this, "One moment").setCancelable(false).show();
        new Thread(() -> {
            TreeSet<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            String error = null;
            for (Uri u : from) try (java.io.InputStream in = Ui.stream(this, u)) { names.addAll(desk.installFonts(in)); } catch (IOException | RuntimeException e) { error = Ui.why(e); }
            String why = error;
            runOnUiThread(() -> {
                if (!names.isEmpty()) desk.fontsChanged();
                if (isDestroyed()) return;
                wait.dismiss();
                read();
                Ui.say(this, names.isEmpty() ? why == null ? "There are no fonts in it" : why : "Installed " + (names.size() > 3 ? names.size() + " fonts" : String.join(", ", names)) + (why == null ? "" : ". Not all of it: " + why));
            });
        }).start();
    }
}
