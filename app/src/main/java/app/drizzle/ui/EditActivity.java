// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.content.Intent;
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

/** An editor for skin files, colored by RainLexer's rules, in Drizzle's colors or RainLexer's. The file keeps its encoding and line ends. */
public final class EditActivity extends Activity {
    static final String[] SCHEMES = {"Drizzle", "Zenburn", "Default"}, SHOWN = {"Drizzle", "RainLexer, dark", "RainLexer, light"};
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
        LinearLayout bar = Ui.bar(this, file.getName(), "", true, Ui.button(this, "Colors", () -> Ui.choose(this, "Colors", List.of(SHOWN), scheme(desk), i -> { desk.prefs.edit().putString("scheme", SCHEMES[i]).apply(); paint(); })), Ui.button(this, "Font", this::font), Ui.primary(this, "Save", this::save));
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

    /** The one chosen here, the app's own if none was. */
    static int scheme(Desktop desk) { return Math.max(0, List.of(SCHEMES).indexOf(desk.prefs.getString("scheme", SCHEMES[0]))); }

    private void paint() {
        Lexer.Scheme s;
        try { s = new Lexer.Scheme(asset("LexerStyles-" + SCHEMES[scheme(desk)] + ".xml")); } catch (IOException e) { return; }
        text.scheme(s);
        all.setBackgroundColor(Ui.BACK);
        text.setBackgroundColor(s.back);
    }

    // ---- fonts

    /** The folder with the fonts of the suite that this file is in, or null. */
    private String suite() {
        for (app.drizzle.engine.Files f : desk.folders()) {
            String r = f.dir.getPath() + File.separator, p = file.getPath();
            if (!p.startsWith(r) || p.indexOf(File.separatorChar, r.length()) < 0) continue;
            File d = f.find(app.drizzle.engine.Files.ROOT + p.substring(r.length(), p.indexOf(File.separatorChar, r.length())) + "\\@Resources\\Fonts");
            return d == null ? null : d.getPath();
        }
        return null;
    }

    /**
     * Where the name goes: start and end in the text, and 1 for a new FontFace line below. Where the line at the caret names
     * no font, that is the FontFace of its meter, a new one if the meter shows text and has none, or just the caret.
     */
    static int[] place(String s, int caret) {
        int from = s.lastIndexOf('\n', caret - 1) + 1, to = s.indexOf('\n', caret);
        if (to < 0) to = s.length();
        int[] at = app.drizzle.engine.Fonts.named(s.substring(from, to), true);
        if (at == null) {
            int head = s.lastIndexOf("\n[", from) + 1, end = s.indexOf("\n[", from);
            String part = s.substring(head, end < head ? s.length() : end);
            boolean text = s.startsWith("[", head) && java.util.regex.Pattern.compile("(?im)^[ \\t]*Meter[ \\t]*=[ \\t]*String[ \\t]*$").matcher(part).find();
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?im)^[ \\t]*FontFace[ \\t]*=").matcher(part);
            return !text ? new int[]{caret, caret, 0} : m.find() ? place(s, head + m.end()) : new int[]{to, to, 1};
        }
        String name = s.substring(from + at[0], from + at[1]);
        // FontFace=#Font# gets it where the variable is set, if that is in this file
        java.util.regex.Matcher v = VARIABLE.matcher(name);
        if (v.matches()) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?im)^[ \\t]*" + java.util.regex.Pattern.quote(v.group(1) != null ? v.group(1) : v.group(2)) + "[ \\t]*=[ \\t]*(.*?)[ \\t]*$").matcher(s);
            if (m.find()) return new int[]{m.start(1), m.end(1), 0};
        }
        return new int[]{from + at[0], from + at[1], 0};
    }

    private static final java.util.regex.Pattern VARIABLE = java.util.regex.Pattern.compile("#([^#]+)#|\\[#([^\\[\\]#]+)]");

    private void font() {
        String s = text.getText().toString();
        int[] at = place(s, Math.max(0, text.getSelectionStart()));
        startActivityForResult(new Intent(this, FontsActivity.class).putExtra("pick", s.substring(at[0], at[1])).putExtra("suite", suite()), 1);
    }

    @Override protected void onActivityResult(int what, int result, Intent data) {
        if (result != RESULT_OK || data == null || text == null) return;
        String s = text.getText().toString(), name = data.getStringExtra("name");
        int[] at = place(s, Math.max(0, text.getSelectionStart()));
        String put = at[2] == 0 ? name : (at[0] == 0 || s.charAt(at[0] - 1) == '\n' ? "" : "\n") + "FontFace=" + name;
        String was = s.substring(at[0], at[1]);
        text.getText().replace(at[0], at[1], put);
        if (VARIABLE.matcher(was).matches()) Ui.say(this, was + " is set in another file, so only this line has the new font");
        text.setSelection(at[0] + put.length());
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
