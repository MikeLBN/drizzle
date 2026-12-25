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
import android.os.PowerManager;

import app.drizzle.R;

/** Keeps the page for the PC going while Drizzle isn't in front or the screen is off, and goes when the page does. */
public final class PcService extends Service {
    private PowerManager.WakeLock awake;

    @Override public void onCreate() {
        super.onCreate();
        PcServer s = PcServer.on;
        if (s == null) { stopSelf(); return; }
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("pc", "Edit on a PC", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "pc").setSmallIcon(R.drawable.ic_notice).setContentTitle("Edit on a PC is on").setContentText(s.address).setShowWhen(false).setOngoing(true)
                .setContentIntent(PendingIntent.getActivity(this, 1, new Intent(this, PcActivity.class), PendingIntent.FLAG_IMMUTABLE)).build();
        try { if (Build.VERSION.SDK_INT >= 34) startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE); else startForeground(2, n); }
        catch (IllegalStateException | SecurityException e) { stopSelf(); return; }
        awake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "drizzle:pc");
        awake.acquire(6 * 3600_000L);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) { if (PcServer.on == null) stopSelf(); return START_NOT_STICKY; }
    @Override public void onDestroy() { if (awake != null && awake.isHeld()) awake.release(); super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
