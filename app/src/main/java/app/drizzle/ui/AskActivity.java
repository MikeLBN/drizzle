// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;

import java.util.function.Consumer;

import app.drizzle.App;
import app.drizzle.engine.Host;

/** A small window over the home screen for what a skin lets the user type. */
public final class AskActivity extends Activity {
    private String answer;

    @SuppressWarnings("unchecked")
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Desktop desk = ((App) getApplication()).desktop();
        int number = getIntent().getIntExtra("question", 0);
        Object[] o = desk.questions.get(number);
        if (o == null) { finish(); return; }        // Android ended the app meanwhile, and the skin started anew
        Host.Question q = (Host.Question) o[0];
        EditText e = new EditText(this);
        int type = q.numbers ? InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED | InputType.TYPE_NUMBER_FLAG_DECIMAL | (q.password ? InputType.TYPE_NUMBER_VARIATION_PASSWORD : 0)
                : InputType.TYPE_CLASS_TEXT | (q.password ? InputType.TYPE_TEXT_VARIATION_PASSWORD : q.lines ? InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0);
        e.setInputType(type);
        if (q.most > 0) e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(q.most)});
        e.setText(b == null ? q.text : b.getString("text", q.text));
        e.setHint(q.hint);
        e.setId(android.R.id.edit);
        e.selectAll();
        FrameLayout f = new FrameLayout(this);
        f.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        f.addView(e);
        String config = (String) o[2];
        AlertDialog d = new AlertDialog.Builder(this).setTitle(config.substring(config.lastIndexOf('\\') + 1)).setView(f)
                .setPositiveButton("OK", (x, w) -> answer = e.getText().toString()).setNegativeButton("Cancel", null)
                .setOnDismissListener(x -> {
                    if (isChangingConfigurations()) return;
                    desk.questions.remove(number);
                    ((Consumer<String>) o[1]).accept(answer);
                    finish();
                    overridePendingTransition(0, 0);
                }).create();
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        e.setOnEditorActionListener((v, action, k) -> { if (q.lines) return false; answer = e.getText().toString(); d.dismiss(); return true; });
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
        e.requestFocus();
    }
}
