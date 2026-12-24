// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.Layout;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.text.style.CharacterStyle;
import android.text.style.UpdateAppearance;
import android.view.Gravity;
import android.widget.EditText;

import app.drizzle.engine.Lexer;

/** Text with colors. Only the lines on the screen are colored, so long files stay quick. */
final class CodeView extends EditText {
    /** Changes how letters look but not their width, so nothing has to be laid out again. */
    private static final class Style extends CharacterStyle implements UpdateAppearance {
        private final int color;
        private final boolean bold, italic;
        Style(int color, boolean bold, boolean italic) { this.color = color; this.bold = bold; this.italic = italic; }
        @Override public void updateDrawState(TextPaint p) { p.setColor(color); p.setFakeBoldText(bold); p.setTextSkewX(italic ? -0.2f : 0); }
    }

    private final Lexer lexer;
    private Lexer.Scheme scheme;
    private final Runnable color = this::color;

    CodeView(Activity a, Lexer lexer) {
        super(a);
        this.lexer = lexer;
        setTypeface(Typeface.MONOSPACE);
        setTextSize(13);
        setGravity(Gravity.TOP | Gravity.START);
        setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        setTypeface(Typeface.MONOSPACE);
        setHorizontallyScrolling(true);
        addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable e) { later(); }
        });
    }

    void scheme(Lexer.Scheme s) {
        scheme = s;
        setBackgroundColor(s.back);
        setTextColor(s.color[Lexer.DEFAULT]);
        for (Style x : getText().getSpans(0, length(), Style.class)) getText().removeSpan(x);
        later();
    }

    private void later() { if (color == null) return; removeCallbacks(color); post(color); }

    @Override protected void onScrollChanged(int l, int t, int ol, int ot) { super.onScrollChanged(l, t, ol, ot); if (t != ot) later(); }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { super.onSizeChanged(w, h, ow, oh); later(); }

    void color() {
        Layout l = getLayout();
        Editable e = getText();
        if (l == null || scheme == null || e == null) return;
        int first = Math.max(0, l.getLineForVertical(getScrollY()) - 5), last = Math.min(l.getLineCount() - 1, l.getLineForVertical(getScrollY() + getHeight()) + 5);
        int from = l.getLineStart(first), to = l.getLineEnd(last);
        while (from > 0 && e.charAt(from - 1) != '\n') from--;
        while (to < e.length() && e.charAt(to) != '\n') to++;
        for (Style x : e.getSpans(0, e.length(), Style.class)) e.removeSpan(x);
        String s = e.subSequence(from, to).toString();
        for (int start = 0; start < s.length(); ) {
            int end = s.indexOf('\n', start);
            if (end < 0) end = s.length();
            byte[] b = lexer.line(s.substring(start, end));
            for (int i = 0; i < b.length; ) {
                int j = i;
                while (j < b.length && b[j] == b[i]) j++;
                if (b[i] != Lexer.DEFAULT) e.setSpan(new Style(scheme.color[b[i]], scheme.bold[b[i]], scheme.italic[b[i]]), from + start + i, from + start + j, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                i = j;
            }
            start = end + 1;
        }
    }
}
