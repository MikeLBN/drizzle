// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.os.Bundle;
import android.widget.LinearLayout;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import app.drizzle.App;
import app.drizzle.engine.Ini;
import app.drizzle.engine.Lexer;

/** An editor for skin files, colored by RainLexer's rules and schemes. The file keeps its encoding and line ends. */
public final class EditActivity extends Activity {
    private static final String[] SCHEMES = {"Zenburn", "Default"};
    private CodeView text;
    private String before = "";
    private File file;
    private Ini.Doc doc;
    private Desktop desk;
    private LinearLayout all;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        desk = ((App) getApplication()).desktop();
        file = new File(String.valueOf(getIntent().getStringExtra("path")));
        Lexer lexer;
        try {
            boolean skin = false;
            for (app.drizzle.engine.Files f : desk.folders()) skin |= file.getCanonicalPath().startsWith(f.dir.getCanonicalPath() + File.separator);
            if (!skin) throw new IOException("not a skin file");
            doc = Ini.decode(Ini.bytes(file));
            lexer = new Lexer(asset("Languages.xml"));
        } catch (IOException e) { Ui.say(this, "Can't open " + file.getName()); finish(); return; }

        all = Ui.column(this);
        LinearLayout bar = Ui.bar(this, file.getName(), "", true, Ui.button(this, "Colors", () -> Ui.choose(this, "RainLexer colors", List.of(SCHEMES), now(), i -> { desk.prefs.edit().putString("scheme", SCHEMES[i]).apply(); paint(); })), Ui.primary(this, "Save", this::save));
        bar.setBackgroundColor(Ui.BACK);
        text = new CodeView(this, lexer);
        text.setText(before = doc.text.replace("\r\n", "\n"));
        all.addView(bar);
        all.addView(text, new LinearLayout.LayoutParams(-1, 0, 1));
        Ui.whole(this);
        Ui.clear(all);
        paint();
        setContentView(all);
    }

    /** What is on the page below stays. */
    private Runnable leave;
    @Override protected void onStart() { super.onStart(); leave = desk.join(); }
    @Override protected void onStop() { leave.run(); super.onStop(); }

    private String asset(String n) throws IOException { try (InputStream in = getAssets().open("editor/" + n)) { return new String(Ini.bytes(in), StandardCharsets.UTF_8); } }

    private int now() { return Math.max(0, List.of(SCHEMES).indexOf(desk.prefs.getString("scheme", SCHEMES[0]))); }

    private void paint() {
        Lexer.Scheme s;
        try { s = new Lexer.Scheme(asset("LexerStyles-" + SCHEMES[now()] + ".xml")); } catch (IOException e) { return; }
        text.scheme(s);
        all.setBackgroundColor(Ui.BACK);
        text.setBackgroundColor(s.back);
    }

    private void save() {
        String s = text.getText().toString();
        doc.text = doc.text.contains("\r\n") ? s.replace("\n", "\r\n") : s;
        try { Ini.save(file, Ini.encode(doc)); } catch (IOException e) { Ui.say(this, Ui.why(e)); return; }
        desk.refreshAll();
        finish();
    }

    @Override public void onBackPressed() {
        if (text == null || text.getText().toString().equals(before)) { super.onBackPressed(); return; }
        Ui.sure(this, "Discard changes?", "Discard", this::finish);
    }
}
