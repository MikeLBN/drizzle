// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.WallpaperManager;
import android.graphics.Canvas;
import android.os.Bundle;
import android.service.wallpaper.WallpaperService;
import android.view.SurfaceHolder;

import app.drizzle.App;

/** The live wallpaper. It works only while the home screen shows. */
public final class Wallpaper extends WallpaperService {
    @Override public Engine onCreateEngine() { return new Skins(); }

    private final class Skins extends Engine implements Desktop.Screen {
        private final Desktop desk = ((App) getApplication()).desktop();
        private int w, h;

        @Override public void onCreate(SurfaceHolder s) { super.onCreate(s); setOffsetNotificationsEnabled(false); }
        @Override public void onVisibilityChanged(boolean on) { if (on) { desk.calm(); desk.show(this); redraw(); } else desk.gone(this); }
        @Override public void onSurfaceChanged(SurfaceHolder s, int format, int width, int height) { super.onSurfaceChanged(s, format, width, height); w = width; h = height; if (isVisible()) desk.show(this); redraw(); }
        @Override public void onSurfaceRedrawNeeded(SurfaceHolder s) { redraw(); }
        @Override public void onSurfaceDestroyed(SurfaceHolder s) { w = 0; desk.gone(this); super.onSurfaceDestroyed(s); }
        @Override public void onDestroy() { desk.gone(this); super.onDestroy(); }

        @Override public void redraw() {
            SurfaceHolder s = getSurfaceHolder();
            if (w == 0 || !s.getSurface().isValid()) return;
            Canvas c = null;
            try {
                c = s.lockHardwareCanvas();
                desk.size(w, h);
                desk.draw(c);
            } catch (IllegalStateException | IllegalArgumentException e) {
                desk.log.error("", "Can't draw the wallpaper: " + e.getMessage());
            } finally { if (c != null) s.unlockCanvasAndPost(c); }
        }

        /** The home screen tells about taps next to its icons, so opening an app never triggers a skin. */
        @Override public Bundle onCommand(String action, int x, int y, int z, Bundle extras, boolean result) {
            if (WallpaperManager.COMMAND_TAP.equals(action)) desk.tap(x, y);
            return null;
        }
    }
}
