// Drizzle, GPL v2.
package app.drizzle.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;

/** The wallpaper or a widget with its skins going on, as big as the card or in its real size. */
final class DeskPicture extends View implements Desktop.Screen {
    final Desktop desk;
    /** How high it is, or 0 for as high as it needs. */
    private final int tall;
    private final Paint back = new Paint(Paint.DITHER_FLAG);

    DeskPicture(Context c, Desktop d, int tall) {
        super(c);
        desk = d;
        this.tall = tall;
        setBackground(Ui.shape(c, Ui.BACK, Ui.SMALL));
        setClipToOutline(true);
    }
    private int edge() { return tall > 0 ? Ui.dp(this, 10) : Ui.dp(this, 14); }
    private float scale(int w) { return Math.min(1, Math.min((w - 2f * edge()) / desk.width, (tall > 0 ? tall - 2f * edge() : Ui.dp(this, 300)) / desk.height)); }

    @Override protected void onMeasure(int w, int h) { int wide = MeasureSpec.getSize(w); setMeasuredDimension(wide, tall > 0 ? tall : Math.round(desk.height * scale(wide)) + 2 * edge()); }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { back.setShader(new LinearGradient(0, 0, w * 0.4f, h, 0xFF2A3B52, 0xFF131A26, Shader.TileMode.CLAMP)); }
    @Override public void redraw() { invalidate(); }

    @Override protected void onDraw(Canvas c) {
        c.drawPaint(back);
        float s = scale(getWidth());
        c.translate((getWidth() - desk.width * s) / 2, (getHeight() - desk.height * s) / 2);
        c.scale(s, s);
        if (desk.isWidget()) c.clipRect(0, 0, desk.width, desk.height);
        else {
            // the screen has round corners
            android.graphics.Path p = new android.graphics.Path();
            float r = Ui.dp(this, 7) / s;
            p.addRoundRect(0, 0, desk.width, desk.height, r, r, android.graphics.Path.Direction.CW);
            c.clipPath(p);
        }
        desk.draw(c);
        if (!desk.shown().isEmpty()) return;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x80FFFFFF);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(Ui.dp(this, tall > 0 ? 13 : 15) / s);
        c.drawText("No skins yet", desk.width / 2f, desk.height / 2f, p);
    }
}
