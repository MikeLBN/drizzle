// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;

/**
 * The same skins as on the wallpaper, which can be moved here: drag one, pinch one to change its size, hold one for its menu.
 * With a remote, the arrows go from skin to skin and OK opens the menu.
 * The one touched last has a dot at its corner to change its size.
 * A widget shows in its real size on the home screen's wallpaper, with what is outside of it faint, and where it really is if that is known.
 */
final class DeskView extends View implements Desktop.Screen {
    interface Menu { void open(Desktop.Placed p); void moving(boolean on); /** Down from the lowest skin, to the buttons. */ default void below() {} /** A tap where no skin is. */ default void empty() {} /** Something is drawn again, so it may have changed. */ default void changed() {} }

    private final Desktop desk;
    private final Menu menu;
    private final ScaleGestureDetector pinch;
    private Desktop.Placed held;
    /** Where the last touch was, in the screen's pixels. */
    float touchX() { return downX; }
    float touchY() { return downY; }
    private float downX, downY, startX, startY, startZoom;
    private boolean moved, pinched, longDone;
    private Float lineX, lineY;
    private final int slop;
    private final Runnable hold = this::held;

    DeskView(Context c, Desktop desk, Menu menu) {
        super(c);
        this.desk = desk;
        this.menu = menu;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        pinch = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            private Desktop.Placed one;
            private float zoom;
            @Override public boolean onScaleBegin(ScaleGestureDetector d) {
                one = held != null ? held : desk.at(d.getFocusX(), d.getFocusY());
                pinched = true;
                stop();
                if (one != null) { zoom = one.zoom; chosen = one; }
                return one != null;
            }
            @Override public boolean onScale(ScaleGestureDetector d) { desk.setZoom(one, zoom = Desktop.limit(zoom * d.getScaleFactor())); return true; }
            @Override public void onScaleEnd(ScaleGestureDetector d) { desk.setZoom(one, Math.round(zoom)); desk.save(); }
        });
        // a tap and then the dot isn't a double tap that zooms
        pinch.setQuickScaleEnabled(false);
        setFocusable(true);
        setDefaultFocusHighlightEnabled(false);
        setContentDescription(desk.isWidget() ? "The widget" : "The screen");
    }

    @Override public void redraw() { invalidate(); menu.changed(); }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { size(); }

    /** The whole screen or widget, as much smaller as it has to be to fit into this view. */
    private final Matrix shown = new Matrix(), back = new Matrix();
    private float scale = 1;

    /** Where on the screen the widget's corner is and its scale there, or null to have it in the middle. The wallpaper behind this page is then the same as behind the widget. */
    private float[] place;
    void place(float[] p) { place = p; size(); }

    /** The screen as the wallpaper has it. */
    private Point screen() { return getContext() instanceof Activity ? screen(getContext()) : new Point(getWidth(), getHeight()); }      // the screensaver has all of it
    static Point screen(Context c) {
        Point all = new Point();
        WindowManager m = c.getSystemService(WindowManager.class);
        if (Build.VERSION.SDK_INT >= 30) { Rect r = m.getMaximumWindowMetrics().getBounds(); all.set(r.width(), r.height()); } 
        if (all.x < 1) m.getDefaultDisplay().getRealSize(all);
        return all;
    }

    void size() {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        Point all = desk.isWidget() ? new Point(desk.width, desk.height) : screen();
        int side = desk.isWidget() ? Ui.dp(this, 14) : 0;
        scale = Math.min(1, Math.min((w - 2 * side) / (float) all.x, (h - 2 * side) / (float) all.y));
        // a widget as wide as the screen shows in its real size, without a margin
        if (desk.isWidget() && all.x <= w && all.y <= h) scale = 1;
        float left = Math.round((w - all.x * scale) / 2), top = Math.round((h - all.y * scale) / 2);
        if (place != null) {
            int[] at = new int[2];
            getLocationOnScreen(at);
            scale = place[2];
            left = place[0] - at[0];
            top = place[1] - at[1];
        }
        shown.setScale(scale, scale);
        shown.postTranslate(left, top);
        shown.invert(back);
        if (!desk.isWidget()) {
            Rect r = new Rect((int) left, (int) top, Math.round(left + all.x * scale), Math.round(top + all.y * scale));
            float round = scale < 1 ? Ui.dp(this, 22) : 0;
            setOutlineProvider(new android.view.ViewOutlineProvider() { @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(r, round); } });
            setClipToOutline(round > 0);
            desk.size(all.x, all.y);
        }
        invalidate();
    }

    /** So many of the view's dps on the canvas, which may be smaller. */
    private float dp(float v) { return Ui.dp(this, 100) * v / 100 / scale; }

    private void drawWidget(Canvas c) {
        boolean out = false;
        for (Desktop.Placed p : desk.shown()) { float x = p.x * desk.width, y = p.y * desk.height; out |= x < 0 || y < 0 || x + p.shownWidth() > desk.width + 1 || y + p.shownHeight() > desk.height + 1; }
        c.save();
        c.clipOutRect(0, 0, desk.width, desk.height);
        c.drawColor(0xA0000000);
        if (out) { int k = c.saveLayerAlpha(null, 90); desk.skins(c); c.restoreToCount(k); }
        c.restore();
        c.save();
        c.clipRect(0, 0, desk.width, desk.height);
        desk.draw(c);
        c.restore();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xB0FFFFFF);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1));
        c.drawRect(0, 0, desk.width, desk.height, p);
        if (!desk.placed.isEmpty()) return;
        p.setStyle(Paint.Style.FILL);
        p.setTextSize(dp(15));
        p.setTextAlign(Paint.Align.CENTER);
        p.setShadowLayer(dp(3), 0, 0, 0xFF000000);
        c.drawText("No skins yet", desk.width / 2f, desk.height / 2f, p);
    }

    @Override protected void onDraw(Canvas c) {
        c.concat(shown);
        if (desk.isWidget()) drawWidget(c); else {
            c.save();
            c.clipRect(0, 0, desk.width, desk.height);
            desk.draw(c);
            c.restore();
            if (scale < 1) edge(c);
        }
        if (marked != null && !desk.shown().contains(marked)) marked = null;
        if (marked != null) frame(c, marked, moving ? 0xFFF2B84B : Ui.ACCENT);
        if (chosen != null && !desk.shown().contains(chosen)) chosen = null;
        if (held != null && moved) {
            Paint p = new Paint();
            p.setColor(0x90FFFFFF);
            p.setStrokeWidth(dp(1));
            if (lineX != null) c.drawLine(lineX, 0, lineX, desk.height, p);
            if (lineY != null) c.drawLine(0, lineY, desk.width, lineY, p);
        }
        mine();
        if (chosen == null || marked != null) return;
        frame(c, chosen, Ui.ACCENT);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float[] at = corner(chosen);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(at[0], at[1], dp(10), p);
        p.setColor(Ui.ACCENT);
        c.drawCircle(at[0], at[1], dp(8), p);
        if (!sizing && !pinched) return;
        String s = Math.round(chosen.zoom) + "%";
        p.setTextSize(dp(14));
        p.setTextAlign(Paint.Align.CENTER);
        float w = p.measureText(s) + dp(20), x = Math.max(w / 2, Math.min(desk.width - w / 2, chosen.x * desk.width + chosen.shownWidth() / 2)), y = Math.max(dp(4), chosen.y * desk.height - dp(36));
        p.setColor(0xE00D1015);
        c.drawRoundRect(x - w / 2, y, x + w / 2, y + dp(28), dp(14), dp(14), p);
        p.setColor(0xFFFFFFFF);
        c.drawText(s, x, y + dp(19), p);
    }

    /** A line around the screen, which may be as dark as the page behind it. */
    private void edge(Canvas c) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x26FFFFFF);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(2));
        c.drawRoundRect(0, 0, desk.width, desk.height, dp(22), dp(22), p);
    }

    /** Near the side of the screen a swipe is Android's way back, but not on the dot. */
    private Rect dot;
    private void mine() {
        if (Build.VERSION.SDK_INT < 29) return;
        Rect r = null;
        if (chosen != null && marked == null) {
            float[] at = corner(chosen);
            shown.mapPoints(at);
            int m = Ui.dp(this, 26);
            r = new Rect((int) at[0] - m, (int) at[1] - m, (int) at[0] + m, (int) at[1] + m);
        }
        if (java.util.Objects.equals(r, dot)) return;
        dot = r;
        setSystemGestureExclusionRects(r == null ? java.util.Collections.emptyList() : java.util.Collections.singletonList(r));
    }

    /** The one that was touched last. The dot at its corner changes its size. */
    private Desktop.Placed chosen;
    void choose(Desktop.Placed p) { chosen = p; invalidate(); }
    Desktop.Placed chosen() { return chosen != null && desk.shown().contains(chosen) ? chosen : null; }
    private boolean sizing;

    /** Where the dot is: at the lower right corner, but always on the screen. */
    private float[] corner(Desktop.Placed d) {
        float m = dp(desk.isWidget() ? 0 : 12);
        return new float[]{Math.max(m, Math.min(desk.width - m, d.x * desk.width + d.shownWidth() + dp(3))), Math.max(m, Math.min(desk.height - m, d.y * desk.height + d.shownHeight() + dp(3)))};
    }

    private void frame(Canvas c, Desktop.Placed d, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1.5f));
        float x = d.x * desk.width, y = d.y * desk.height, m = dp(3);
        c.drawRoundRect(x - m, y - m, x + d.shownWidth() + m, y + d.shownHeight() + m, dp(4), dp(4), p);
    }

    // ---- remote and keyboard

    private Desktop.Placed marked;
    private boolean moving, keys;
    private int steps;

    /** Whether the menu was opened with a key, so that it needs entries for what fingers do. */
    boolean byKeys() { return keys; }
    boolean quiet() { return !moving && hasWindowFocus(); }
    void unmark() { marked = null; invalidate(); }
    void startMove(Desktop.Placed p) { marked = p; moving = true; requestFocus(); menu.moving(true); invalidate(); }
    /** Ends a move. False when there was none. */
    boolean back() { if (!moving) return false; moving = false; menu.moving(false); desk.save(); invalidate(); return true; }

    @Override protected void onFocusChanged(boolean on, int direction, android.graphics.Rect from) { super.onFocusChanged(on, direction, from); if (!on) { back(); marked = null; } else if (direction == FOCUS_UP && !desk.shown().isEmpty()) marked = lowest(); invalidate(); }

    private Desktop.Placed lowest() { Desktop.Placed l = desk.shown().get(0); for (Desktop.Placed p : desk.shown()) if (centerY(p) > centerY(l)) l = p; return l; }

    /** The nearest skin in a direction: what is straight ahead comes before what is off to the side. */
    private Desktop.Placed next(int dx, int dy) {
        Desktop.Placed best = null;
        double least = Double.MAX_VALUE;
        float cx = centerX(marked), cy = centerY(marked);
        for (Desktop.Placed p : desk.shown()) {
            float ax = centerX(p) - cx, ay = centerY(p) - cy, ahead = ax * dx + ay * dy, aside = Math.abs(ax * dy) + Math.abs(ay * dx);
            if (p == marked || ahead <= 1) continue;
            double far = ahead + 3.0 * aside;
            if (far < least) { least = far; best = p; }
        }
        return best;
    }
    private float centerX(Desktop.Placed p) { return p.x * desk.width + p.shownWidth() / 2; }
    private float centerY(Desktop.Placed p) { return p.y * desk.height + p.shownHeight() / 2; }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        int dx = code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : 0, dy = code == KeyEvent.KEYCODE_DPAD_UP ? -1 : code == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : 0;
        boolean ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER;
        if (dx == 0 && dy == 0 && !ok || desk.shown().isEmpty()) return super.onKeyDown(code, e);
        if (moving && marked != null) {
            if (ok) { back(); return true; }
            steps = e.getRepeatCount() == 0 ? 1 : Math.min(12, steps + 1);       // faster while held
            marked.x = Math.max(0, Math.min(desk.width - marked.shownWidth() * 0.2f, marked.x * desk.width + dx * 4 * steps)) / desk.width;
            marked.y = Math.max(0, Math.min(desk.height - marked.shownHeight() * 0.5f, marked.y * desk.height + dy * 4 * steps)) / desk.height;
            invalidate();
            return true;
        }
        if (marked == null) {       // from the buttons: the lowest skin; else the first
            marked = dy < 0 ? lowest() : desk.shown().get(0);
            invalidate();
            return true;
        }
        if (ok) { if (e.getRepeatCount() == 0) { keys = true; menu.open(marked); } return true; }
        Desktop.Placed p = next(dx, dy);
        if (p == null) {
            // Android doesn't find what is on top of this view by itself
            if (dy > 0) { marked = null; menu.below(); invalidate(); return true; }
            return super.onKeyDown(code, e);
        }
        marked = p;
        invalidate();
        return true;
    }

    private void stop() { removeCallbacks(hold); if (moved) menu.moving(false); held = null; moved = false; lineX = lineY = null; invalidate(); }

    private void held() {
        longDone = true;
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        Desktop.Placed p = held;
        stop();
        if (p != null) menu.open(p);
    }


    @Override public boolean onTouchEvent(MotionEvent real) {
        MotionEvent e = MotionEvent.obtain(real);
        e.transform(back);
        try { return touch(e); } finally { e.recycle(); }
    }

    private boolean touch(MotionEvent e) {
        keys = false;
        if (marked != null) { back(); marked = null; }
        if (!sizing || e.getActionMasked() == MotionEvent.ACTION_DOWN) pinch.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pinched = longDone = moved = sizing = false;
                downX = e.getX();
                downY = e.getY();
                if (chosen != null) {
                    float[] at = corner(chosen);
                    if (Math.hypot(downX - at[0], downY - at[1]) < dp(26)) { sizing = true; menu.moving(true); startZoom = chosen.zoom; invalidate(); return true; }
                }
                held = desk.at(downX, downY);
                if (held != null) { startX = held.x * desk.width; startY = held.y * desk.height; postDelayed(hold, ViewConfiguration.getLongPressTimeout()); }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (sizing) {
                    // along the way from the upper left corner to the lower right one
                    float w = chosen.width() * startZoom / 100, h = chosen.height() * startZoom / 100;
                    desk.setZoom(chosen, startZoom * Math.max(0.05f, 1 + ((e.getX() - downX) * w + (e.getY() - downY) * h) / Math.max(1, w * w + h * h)));
                    return true;
                }
                if (pinched || held == null) return true;
                if (!moved && Math.hypot(e.getX() - downX, e.getY() - downY) < slop / scale) return true;
                if (!moved) { moved = true; chosen = held; removeCallbacks(hold); menu.moving(true); }
                drag(startX + e.getX() - downX, startY + e.getY() - downY);
                return true;
            case MotionEvent.ACTION_UP:
                if (sizing) { sizing = false; menu.moving(false); desk.setZoom(chosen, Math.round(chosen.zoom)); desk.save(); }
                else if (moved) desk.save();
                else if (!pinched && !longDone) { performClick(); chosen = held; if (held == null) menu.empty(); desk.tap(downX, downY); }
                pinched = false;
                stop();
                return true;
            case MotionEvent.ACTION_CANCEL: if (sizing) { sizing = false; menu.moving(false); desk.save(); } stop(); return true;
        }
        return true;
    }

    /** Skins stick to the edges of the others, to the usual gap between them, and to the middle of the screen. */
    private void drag(float x, float y) {
        float w = held.shownWidth(), h = held.shownHeight(), near = slop * 1.2f / scale, bestX = near, bestY = near, toX = x, toY = y;
        lineX = lineY = null;
        float mid = desk.width / 2f;
        if (Math.abs(x + w / 2 - mid) < bestX) { bestX = Math.abs(x + w / 2 - mid); toX = mid - w / 2; lineX = mid; }
        if (desk.isWidget()) {
            float midY = desk.height / 2f;
            for (float[] k : new float[][]{{0, 0}, {desk.width - w, desk.width}}) if (Math.abs(x - k[0]) < bestX) { bestX = Math.abs(x - k[0]); toX = k[0]; lineX = k[1]; }
            for (float[] k : new float[][]{{0, 0}, {midY - h / 2, midY}, {desk.height - h, desk.height}}) if (Math.abs(y - k[0]) < bestY) { bestY = Math.abs(y - k[0]); toY = k[0]; lineY = k[1]; }
        }
        for (Desktop.Placed p : desk.shown()) {
            if (p == held) continue;
            float px = p.x * desk.width, py = p.y * desk.height, pw = p.shownWidth(), ph = p.shownHeight(), gap = Desktop.GAP * p.scale();
            for (float[] k : new float[][]{{px, px}, {px + pw - w, px + pw}}) if (Math.abs(x - k[0]) < bestX) { bestX = Math.abs(x - k[0]); toX = k[0]; lineX = k[1]; }
            for (float[] k : new float[][]{{py, py}, {py + ph + gap, py + ph + gap}, {py - gap - h, py - gap}}) if (Math.abs(y - k[0]) < bestY) { bestY = Math.abs(y - k[0]); toY = k[0]; lineY = k[1]; }
        }
        // some of it always stays on the screen
        held.x = Math.max(-w * 0.8f, Math.min(desk.width - w * 0.2f, toX)) / desk.width;
        held.y = Math.max(0, Math.min(desk.height - h * 0.5f, toY)) / desk.height;
        invalidate();
    }
}
