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
 * A widget shows in its real size on the home screen's wallpaper, with what is outside of it faint.
 */
final class DeskView extends View implements Desktop.Screen {
    interface Menu { void open(Desktop.Placed p); void moving(boolean on); /** Down from the lowest skin, to the buttons. */ default void below() {} }

    private final Desktop desk;
    private final Menu menu;
    private final ScaleGestureDetector pinch;
    private Desktop.Placed held;
    private float downX, downY, startX, startY;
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
                if (one != null) zoom = one.zoom;
                return one != null;
            }
            @Override public boolean onScale(ScaleGestureDetector d) { desk.setZoom(one, zoom = Desktop.limit(zoom * d.getScaleFactor())); return true; }
            @Override public void onScaleEnd(ScaleGestureDetector d) { desk.setZoom(one, Math.round(zoom)); desk.save(); }
        });
        setFocusable(true);
        setDefaultFocusHighlightEnabled(false);
    }

    @Override public void redraw() { invalidate(); }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { size(); }

    /** In split screen the whole screen shows smaller, as the wallpaper will have it. */
    private final Matrix shown = new Matrix(), back = new Matrix();

    void size() {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        if (desk.isWidget()) { widget(w, h); return; }
        Point all = new Point(w, h);
        if (getContext() instanceof Activity && ((Activity) getContext()).isInMultiWindowMode()) {
            WindowManager m = getContext().getSystemService(WindowManager.class);
            if (Build.VERSION.SDK_INT >= 30) { Rect r = m.getMaximumWindowMetrics().getBounds(); all.set(r.width(), r.height()); } else m.getDefaultDisplay().getRealSize(all);
        }
        float s = Math.min(1, Math.min(w / (float) all.x, h / (float) all.y));
        shown.setScale(s, s);
        shown.postTranslate((w - all.x * s) / 2, (h - all.y * s) / 2);
        shown.invert(back);
        desk.size(all.x, all.y);
    }

    /** Above and below the widget: the status bar with some room, and the buttons. */
    int above, below;

    private void widget(int w, int h) {
        int side = Ui.dp(this, 12);
        float s = Math.min(1, Math.min((w - 2 * side) / (float) desk.width, Math.max(1, h - above - below) / (float) desk.height));
        // as wide as the screen is fine, only not wider
        if (desk.width <= w && desk.height <= h - above - below) s = 1;
        shown.setScale(s, s);
        shown.postTranslate(Math.round((w - desk.width * s) / 2), above);
        shown.invert(back);
        invalidate();
    }

    private void drawWidget(Canvas c) {
        boolean out = false;
        for (Desktop.Placed p : desk.shown()) { float x = p.x * desk.width, y = p.y * desk.height; out |= x < 0 || y < 0 || x + p.shownWidth() > desk.width + 1 || y + p.shownHeight() > desk.height + 1; }
        c.save();
        c.clipOutRect(0, 0, desk.width, desk.height);
        c.drawColor(0xB0000000);
        if (out) { int k = c.saveLayerAlpha(null, 90); desk.skins(c); c.restoreToCount(k); }
        c.restore();
        c.save();
        c.clipRect(0, 0, desk.width, desk.height);
        desk.draw(c);
        c.restore();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xB0FFFFFF);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Ui.dp(this, 1));
        c.drawRect(0, 0, desk.width, desk.height, p);
        if (!desk.placed.isEmpty()) return;
        p.setStyle(Paint.Style.FILL);
        p.setTextSize(Ui.dp(this, 15));
        p.setTextAlign(Paint.Align.CENTER);
        p.setShadowLayer(Ui.dp(this, 3), 0, 0, 0xFF000000);
        c.drawText("No skins yet", desk.width / 2f, desk.height / 2f, p);
    }

    @Override protected void onDraw(Canvas c) {
        c.concat(shown);
        if (desk.isWidget()) drawWidget(c); else desk.draw(c);
        if (marked != null && !desk.shown().contains(marked)) marked = null;
        if (marked != null) frame(c, marked, moving ? 0xFFF2B84B : Ui.ACCENT);
        if (held == null || !moved) return;
        Paint p = new Paint();
        p.setColor(0x80FFFFFF);
        p.setStrokeWidth(2);
        if (lineX != null) c.drawLine(lineX, 0, lineX, desk.height, p);
        if (lineY != null) c.drawLine(0, lineY, desk.width, lineY, p);
        frame(c, held, 0x80FFFFFF);
    }

    private void frame(Canvas c, Desktop.Placed d, int color) {
        Paint p = new Paint();
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Ui.dp(this, 1.5f));
        float x = d.x * desk.width, y = d.y * desk.height, m = Ui.dp(this, 4);
        c.drawRect(x - m, y - m, x + d.shownWidth() + m, y + d.shownHeight() + m, p);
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

    @Override public boolean performClick() { return super.performClick(); }

    @Override public boolean onTouchEvent(MotionEvent real) {
        MotionEvent e = MotionEvent.obtain(real);
        e.transform(back);
        try { return touch(e); } finally { e.recycle(); }
    }

    private boolean touch(MotionEvent e) {
        keys = false;
        if (marked != null) { back(); marked = null; }
        pinch.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pinched = longDone = moved = false;
                downX = e.getX();
                downY = e.getY();
                held = desk.at(downX, downY);
                if (held != null) { startX = held.x * desk.width; startY = held.y * desk.height; postDelayed(hold, ViewConfiguration.getLongPressTimeout()); }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (pinched || held == null) return true;
                if (!moved && Math.hypot(e.getX() - downX, e.getY() - downY) < slop) return true;
                if (!moved) { moved = true; removeCallbacks(hold); menu.moving(true); }
                drag(startX + e.getX() - downX, startY + e.getY() - downY);
                return true;
            case MotionEvent.ACTION_UP:
                if (moved) desk.save();
                else if (!pinched && !longDone) { performClick(); desk.tap(downX, downY); }
                stop();
                return true;
            case MotionEvent.ACTION_CANCEL: stop(); return true;
        }
        return true;
    }

    /** Skins stick to the edges of the others, to the usual gap between them, and to the middle of the screen. */
    private void drag(float x, float y) {
        float w = held.shownWidth(), h = held.shownHeight(), near = slop * 1.2f, bestX = near, bestY = near, toX = x, toY = y;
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
