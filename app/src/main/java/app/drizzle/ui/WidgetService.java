// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import app.drizzle.App;
import app.drizzle.R;

/** Keeps the app running for live widgets while it isn't the wallpaper. From Android 13 on its notification shows only once notifications are allowed, which Drizzle asks for when a skin sends some. */
public final class WidgetService extends Service {
    private Widgets widgets;

    @Override public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("widgets", getString(R.string.widget_live), NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "widgets").setSmallIcon(R.drawable.ic_notice).setContentTitle(getString(R.string.widget_live)).setShowWhen(false).setOngoing(true)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, SettingsActivity.class), PendingIntent.FLAG_IMMUTABLE)).build();
        widgets = ((App) getApplication()).widgets();
        try { if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE); else startForeground(1, n); }
        catch (IllegalStateException | SecurityException e) { stopSelf(); return; }       // Android started it again at a time when it may not run
        widgets.service(this);
    }

    void stop() { widgets.service = null; stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); }

    @Override public int onStartCommand(Intent i, int flags, int id) { return START_STICKY; }
    @Override public void onDestroy() { if (widgets.service == this) { widgets.service = null; widgets.wake(); } super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
