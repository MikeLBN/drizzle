// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.net.InetAddress;

import app.drizzle.App;

/** Turns the page for the PC on and off, and shows its address and code. */
public final class PcActivity extends Activity {
    private Desktop desk;
    private LinearLayout list;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable look = this::look;
    private TextView state;
    private String why = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        desk = ((App) getApplication()).desktop();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        build();
        // the button on the start page turns it on too
        if (b == null && PcServer.on == null && getIntent().getBooleanExtra("on", false)) on();
    }

    private void build() {
        LinearLayout page = Ui.column(this);
        page.addView(Ui.bar(this, "PC editor", "", true));
        list = Ui.column(this);
        page.addView(Ui.scroll(this, list), new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration k) { super.onConfigurationChanged(k); build(); show(); }
    @Override protected void onResume() { super.onResume(); show(); }
    @Override protected void onPause() { super.onPause(); main.removeCallbacks(look); if (PcServer.on != null) PcServer.on.changed = () -> { }; }

    private void show() {
        list.removeAllViews();
        PcServer s = PcServer.on;
        LinearLayout card = Ui.card(this, list, "");
        int p = Ui.dp(this, 18);
        LinearLayout in = Ui.column(this);
        in.setPadding(p, p, p, p);
        card.addView(in);
        state = null;
        if (s == null) {
            String said = why.isEmpty() ? PcServer.ended : why;
            if (!said.isEmpty()) in.addView(words(said, Ui.WARN));
            in.addView(words("Turn it on, and a browser on a PC in the same network can open, edit and save your skins, with a picture of the skin and its log next to the text.", Ui.TEXT));
            in.addView(words("Only with the code that shows here. It isn't encrypted, so use it in a network you trust, like the one at home.", Ui.FAINT));
            TextView b = Ui.primary(this, "Turn on", this::on);
            in.addView(b, wide(16));
            if (Ui.tv(this)) b.requestFocus();
            return;
        }
        s.changed = this::show;
        in.addView(words("Open this on the PC", Ui.FAINT));
        in.addView(large("http://" + s.address, 22));
        in.addView(words("And type this code there", Ui.FAINT));
        in.addView(large(s.code.substring(0, 3) + " " + s.code.substring(3), 40));
        state = words("", Ui.FAINT);
        in.addView(state);
        TextView b = Ui.button(this, "Turn off", () -> { PcServer.ended = ""; s.stop(""); });
        in.addView(b, wide(16));
        if (Ui.tv(this)) b.requestFocus();
        look();
    }

    private void look() {
        main.removeCallbacks(look);
        PcServer s = PcServer.on;
        if (s == null || state == null) return;
        state.setText(s.connected() ? "A PC is editing now." : "No PC is there now.");
        state.setTextColor(s.connected() ? Ui.ACCENT : Ui.FAINT);
        main.postDelayed(look, 2000);
    }

    private void on() {
        InetAddress at = PcServer.here();
        if (at == null) { why = "Connect to Wi-Fi first."; show(); return; }
        try { PcServer.on = new PcServer(desk, at, PcServer.PORT); } catch (IOException e) { why = Ui.why(e); show(); return; }
        PcServer.ended = why = "";
        startForegroundService(new Intent(this, PcService.class));
        show();
    }

    private LinearLayout.LayoutParams wide(int above) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.topMargin = Ui.dp(this, above); return l; }
    private TextView words(String s, int color) { TextView t = Ui.words(this, s); t.setTextColor(color); t.setPadding(0, Ui.dp(this, 5), 0, Ui.dp(this, 5)); return t; }
    private TextView large(String s, float size) { TextView t = Ui.medium(Ui.text(this, s, size, Ui.TEXT)); t.setTextIsSelectable(true); t.setGravity(Gravity.START); t.setPadding(0, 0, 0, Ui.dp(this, 12)); return t; }
}
