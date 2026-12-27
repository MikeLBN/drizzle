// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

/**
 * A text for a moment, over the home screen. Android drops the usual kind there when an app may not show notifications,
 * which Drizzle asks for only when a skin sends some. Taps go past it to what is below.
 */
public final class MessageActivity extends Activity {
    /** Drizzle's pages that are in front. */
    public static int pages;

    /** Whether it could be shown. */
    static boolean show(Desktop d, String s) {
        if (pages > 0 || d.c.getSystemService(NotificationManager.class).areNotificationsEnabled()) { Toast.makeText(d.c, s, Toast.LENGTH_LONG).show(); return true; }
        return d.open(new Intent(d.c, MessageActivity.class).putExtra("text", s).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION));
    }

    private TextView text;
    private final Runnable end = () -> { finish(); overridePendingTransition(0, 0); };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        text = Ui.text(this, "", 15, Ui.TEXT);
        text.setBackground(Ui.shape(this, Ui.HIGH, 24));
        text.setPadding(Ui.dp(this, 20), Ui.dp(this, 13), Ui.dp(this, 20), Ui.dp(this, 13));
        text.setMaxWidth(Math.min(Ui.dp(this, 420), getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 48)));
        text.setMaxLines(6);
        text.setAccessibilityLiveRegion(TextView.ACCESSIBILITY_LIVE_REGION_POLITE);
        setContentView(text);
        WindowManager.LayoutParams p = getWindow().getAttributes();
        p.width = p.height = WindowManager.LayoutParams.WRAP_CONTENT;
        p.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        p.y = Ui.dp(this, 96);
        p.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        getWindow().setAttributes(p);
        say(getIntent());
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); say(i); }
    private void say(Intent i) { text.setText(i.getStringExtra("text")); text.removeCallbacks(end); text.postDelayed(end, 3500); }
    @Override protected void onDestroy() { text.removeCallbacks(end); super.onDestroy(); }
    /** Another app came in front. */
    @Override protected void onStop() { super.onStop(); if (!isFinishing() && !isChangingConfigurations()) finish(); }
}
