// Drizzle, GPL v2.
package app.drizzle.phone;

import android.service.notification.NotificationListenerService;

/**
 * Android shows an app what is playing only when it may listen to notifications. This does nothing with them; from Android 12 on
 * the manifest asks for none to be sent at all.
 */
public final class MusicAccess extends NotificationListenerService {
    /** What to do once the user allowed it, when Drizzle's skins run already. */
    static Runnable given;
    @Override public void onListenerConnected() { if (given != null) given.run(); }
}
