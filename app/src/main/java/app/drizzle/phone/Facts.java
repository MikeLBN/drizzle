// Drizzle, GPL v2.
package app.drizzle.phone;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Point;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraManager;
import android.hardware.display.DisplayManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.TrafficStats;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.telephony.CellSignalStrength;
import android.telephony.SignalStrength;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.text.format.DateFormat;
import android.view.Display;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import app.drizzle.engine.Phone;
import app.drizzle.engine.Phone.Fact;

/**
 * What Plugin=Android shows. Nothing here runs before a skin asks for it, and what has to listen, like a sensor, stops again some seconds
 * after the last skin asked.
 */
@android.annotation.SuppressLint("MissingPermission")       // asked for first, or nothing the user is asked for
final class Facts {
    private final Context c;
    private final SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());

    Facts(Context c, SharedPreferences prefs) { this.c = c; this.prefs = prefs; }

    private static Fact of(double n) { return Double.isNaN(n) ? null : new Fact(n, null); }
    private static Fact of(double n, String s) { return new Fact(n, s); }
    private static Fact text(String s) { return s == null || s.isEmpty() || s.equals(Build.UNKNOWN) ? null : new Fact(0, s); }
    private static Fact on(boolean b) { return new Fact(b ? 1 : 0, b ? "On" : "Off"); }
    private static Fact yes(boolean b) { return new Fact(b ? 1 : 0, b ? "Yes" : "No"); }

    /** Null when this phone doesn't tell, or may not. */
    Fact get(String type) {
        try {
            if (type.startsWith("appname:") || type.startsWith("appicon:")) return Apps.fact(c, type.startsWith("appicon:"), type.substring(8));
            if (type.startsWith("battery") || type.startsWith("timeto") || type.equals("powersave")) return battery(type);
            if (type.startsWith("volume") || type.equals("ringer") || type.equals("headphones") || type.equals("microphonemuted")) return sound(type);
            if (type.startsWith("mobile") || type.equals("operator") || type.equals("roaming")) return mobile(type);
            if (type.startsWith("wifi") || type.equals("network") || type.equals("metered") || type.equals("vpn")) return network(type);
            return other(type);
        } catch (RuntimeException e) { return null; }        // some makers change what Android has
    }

    // ---- the battery

    /** Some phones count what goes in as less than 0. */
    private boolean turned;

    private Fact battery(String type) {
        Intent i = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        BatteryManager m = c.getSystemService(BatteryManager.class);
        PowerManager p = c.getSystemService(PowerManager.class);
        if (type.equals("powersave")) return on(p.isPowerSaveMode());
        if (i == null || !i.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true)) return null;
        int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, 0), plug = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        double volts = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
        if (volts > 100) volts /= 1000;
        switch (type) {
            case "batterytemperature": { int t = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0); return t == 0 ? null : of(t / 10.0); }
            case "batteryvoltage": return volts <= 0 ? null : of(volts);
            case "batterycurrent": case "batterypower": {
                double a = m.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
                if (a == Long.MIN_VALUE || a == Integer.MIN_VALUE || a == 0 && plug == 0) return null;
                if (Math.abs(a) > 10000) a /= 1000;        // millionths as Android wants it, but some phones have thousandths
                if (plug == 0) turned = a > 0;
                if (turned) a = -a;
                return type.equals("batterycurrent") ? of(Math.round(a)) : volts <= 0 ? null : of(a / 1000 * volts);
            }
            case "batterycharge": { long q = m.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER); return q <= 0 ? null : of(q > 100000 ? q / 1000 : q); }
            case "batterycycles": { int n = Build.VERSION.SDK_INT < 34 ? -1 : i.getIntExtra("android.os.extra.CYCLE_COUNT", -1); return n < 0 ? null : of(n); }
            case "batteryhealth": switch (i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
                case BatteryManager.BATTERY_HEALTH_GOOD: return of(1, "Good");
                case BatteryManager.BATTERY_HEALTH_OVERHEAT: return of(0, "Too hot");
                case BatteryManager.BATTERY_HEALTH_COLD: return of(0, "Too cold");
                case BatteryManager.BATTERY_HEALTH_DEAD: return of(0, "Dead");
                case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE: return of(0, "Too much voltage");
                case BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE: return of(0, "Failure");
                default: return null;
            }
            case "batterystatus": switch (status) {
                case BatteryManager.BATTERY_STATUS_DISCHARGING: return of(0, "Discharging");
                case BatteryManager.BATTERY_STATUS_NOT_CHARGING: return of(1, "Not charging");
                case BatteryManager.BATTERY_STATUS_CHARGING: return of(2, "Charging");
                case BatteryManager.BATTERY_STATUS_FULL: return of(3, "Full");
                default: return null;
            }
            case "batteryplug": return plug == 0 ? of(0, "None") : plug == BatteryManager.BATTERY_PLUGGED_AC ? of(1, "Charger") : plug == BatteryManager.BATTERY_PLUGGED_USB ? of(2, "USB") : plug == BatteryManager.BATTERY_PLUGGED_WIRELESS ? of(3, "Wireless") : of(4, "Dock");
            case "batterytechnology": return text(i.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY));
            // nothing to wait for is an empty text, not a missing one
            case "timetofull": { long ms = status == BatteryManager.BATTERY_STATUS_CHARGING ? m.computeChargeTimeRemaining() : -2; return ms == -1 ? null : ms < 0 ? of(0, "") : span(ms / 1000); }
            case "timetoempty": {
                if (plug != 0) return of(0, "");
                java.time.Duration d = Build.VERSION.SDK_INT < 31 ? null : p.getBatteryDischargePrediction();
                return d == null || d.getSeconds() <= 0 ? null : span(d.getSeconds());
            }
        }
        return null;
    }

    /** "7:05", in hours and minutes. */
    private static Fact span(long seconds) { return of(seconds, seconds / 3600 + String.format(Locale.ROOT, ":%02d", seconds / 60 % 60)); }

    // ---- sound

    private Fact volume(AudioManager a, int stream) { int low = a.getStreamMinVolume(stream), high = a.getStreamMaxVolume(stream); return of(a.isStreamMute(stream) ? 0 : Math.round(100.0 * (a.getStreamVolume(stream) - low) / Math.max(1, high - low))); }

    private Fact sound(String type) {
        AudioManager a = c.getSystemService(AudioManager.class);
        switch (type) {
            case "volumemedia": return volume(a, AudioManager.STREAM_MUSIC);
            case "volumering": return volume(a, AudioManager.STREAM_RING);
            case "volumenotification": return volume(a, AudioManager.STREAM_NOTIFICATION);
            case "volumealarm": return volume(a, AudioManager.STREAM_ALARM);
            case "volumecall": return volume(a, AudioManager.STREAM_VOICE_CALL);
            case "ringer": { int r = a.getRingerMode(); return of(r, r == AudioManager.RINGER_MODE_NORMAL ? "Ring" : r == AudioManager.RINGER_MODE_VIBRATE ? "Vibrate" : "Silent"); }
            case "microphonemuted": return yes(a.isMicrophoneMute());
            case "headphones":
                for (AudioDeviceInfo d : a.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) switch (d.getType()) {
                    case AudioDeviceInfo.TYPE_WIRED_HEADPHONES: case AudioDeviceInfo.TYPE_WIRED_HEADSET: return of(1, "Headphones");
                    case AudioDeviceInfo.TYPE_USB_HEADSET: case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: case AudioDeviceInfo.TYPE_HEARING_AID: case 26: case 30:      // Bluetooth LE
                        return of(1, String.valueOf(d.getProductName()));
                }
                return of(0, "");
        }
        return null;
    }

    // ---- networks

    private Fact network(String type) {
        ConnectivityManager m = c.getSystemService(ConnectivityManager.class);
        Network n = m.getActiveNetwork();
        NetworkCapabilities k = n == null ? null : m.getNetworkCapabilities(n);
        switch (type) {
            case "network": return k == null ? of(0, "Offline") : of(1, k.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "Wi-Fi" : k.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "Mobile data" : k.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ? "Ethernet" : k.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) ? "Bluetooth" : "Online");
            case "metered": return yes(k != null && !k.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED));
            case "vpn": return on(k != null && k.hasTransport(NetworkCapabilities.TRANSPORT_VPN));
        }
        WifiManager w = c.getSystemService(WifiManager.class);
        if (type.equals("wifion")) return on(w.isWifiEnabled());
        WifiInfo i = w.getConnectionInfo();
        if (i == null || i.getNetworkId() == -1 && i.getRssi() <= -127) return of(0, "");
        switch (type) {
            case "wifispeed": return i.getLinkSpeed() <= 0 ? null : of(i.getLinkSpeed());
            case "wifisignal": return i.getRssi() <= -127 ? null : of(i.getRssi());
            case "wifiband": { int f = i.getFrequency(); return f <= 0 ? null : f < 3000 ? of(2.4, "2.4 GHz") : f < 5925 ? of(5, "5 GHz") : of(6, "6 GHz"); }
        }
        return null;
    }

    private Fact mobile(String type) {
        if (!c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) return null;
        if (type.equals("mobilereceived") || type.equals("mobilesent")) { long v = type.equals("mobilesent") ? TrafficStats.getMobileTxBytes() : TrafficStats.getMobileRxBytes(); return v == TrafficStats.UNSUPPORTED ? null : of(v); }
        TelephonyManager t = c.getSystemService(TelephonyManager.class);
        int sim = SubscriptionManager.getDefaultDataSubscriptionId();
        if (sim != SubscriptionManager.INVALID_SUBSCRIPTION_ID) t = t.createForSubscriptionId(sim);
        switch (type) {
            case "operator": { String s = t.getNetworkOperatorName(); return of(s == null || s.isEmpty() ? 0 : 1, s == null ? "" : s); }
            case "roaming": return yes(t.isNetworkRoaming());
            case "mobiletype": {
                // before Android 13 this takes a permission that also shows phone numbers and calls
                if (Build.VERSION.SDK_INT < 33) return null;
                switch (t.getDataNetworkType()) {
                    case TelephonyManager.NETWORK_TYPE_NR: return of(5, "5G");
                    case TelephonyManager.NETWORK_TYPE_LTE: case TelephonyManager.NETWORK_TYPE_IWLAN: return of(4, "4G");
                    case TelephonyManager.NETWORK_TYPE_GPRS: case TelephonyManager.NETWORK_TYPE_EDGE: case TelephonyManager.NETWORK_TYPE_GSM: case TelephonyManager.NETWORK_TYPE_CDMA: case TelephonyManager.NETWORK_TYPE_1xRTT: case TelephonyManager.NETWORK_TYPE_IDEN: return of(2, "2G");
                    case TelephonyManager.NETWORK_TYPE_UNKNOWN: return of(0, "");
                    default: return of(3, "3G");
                }
            }
        }
        SignalStrength s = t.getSignalStrength();
        if (s == null) return null;
        if (type.equals("mobilesignal")) return of(25 * s.getLevel());
        if (Build.VERSION.SDK_INT < 29) return null;
        for (CellSignalStrength k : s.getCellSignalStrengths()) if (k.getDbm() < 0 && k.getDbm() > -200) return of(k.getDbm());
        return null;
    }

    // ---- everything else

    private int setting(String key, int none) { return Settings.System.getInt(c.getContentResolver(), key, none); }

    private Fact other(String type) {
        PowerManager p = c.getSystemService(PowerManager.class);
        Configuration k = c.getResources().getConfiguration();
        switch (type) {
            case "nextalarm": case "nextalarmin": {
                AlarmManager.AlarmClockInfo a = c.getSystemService(AlarmManager.class).getNextAlarmClock();
                long in = a == null ? -1 : (a.getTriggerTime() - System.currentTimeMillis()) / 1000;
                if (in < 0) return of(0, "");
                if (type.equals("nextalarmin")) return span(in);
                ZonedDateTime t = Instant.ofEpochMilli(a.getTriggerTime()).atZone(ZoneId.systemDefault());
                String s = t.format(DateTimeFormatter.ofPattern(DateFormat.is24HourFormat(c) ? "HH:mm" : "h:mm a", Locale.getDefault()));
                if (!t.toLocalDate().equals(LocalDate.now())) s = t.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault())) + " " + s;
                return of(t.toLocalDateTime().toEpochSecond(ZoneOffset.UTC) + 11644473600.0, s);        // as the measure Time counts
            }
            case "donotdisturb": { int f = c.getSystemService(NotificationManager.class).getCurrentInterruptionFilter(); return f == NotificationManager.INTERRUPTION_FILTER_UNKNOWN ? null : on(f != NotificationManager.INTERRUPTION_FILTER_ALL); }
            case "airplanemode": return on(Settings.Global.getInt(c.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) == 1);
            case "nfcon": { android.nfc.NfcAdapter a = android.nfc.NfcAdapter.getDefaultAdapter(c); return a == null ? null : on(a.isEnabled()); }
            case "locationon": return on(c.getSystemService(android.location.LocationManager.class).isLocationEnabled());
            case "bluetoothon": { BluetoothAdapter a = bluetooth(); return a == null ? null : on(a.isEnabled()); }
            case "bluetoothdevices": return devices();
            case "flashlight": return flashlight();

            case "thermalstatus": {
                if (Build.VERSION.SDK_INT < 29) return null;
                int t = p.getCurrentThermalStatus();
                return t < 0 || t > 6 ? null : of(t, new String[]{"Normal", "Light", "Moderate", "Severe", "Critical", "Emergency", "Shutdown"}[t]);
            }
            case "thermalheadroom": {
                if (Build.VERSION.SDK_INT < 30) return null;
                long now = SystemClock.elapsedRealtime();
                if (heatAt == 0 || now - heatAt > 11000) { heatAt = now; heat = p.getThermalHeadroom(0); }        // Android answers every 10 seconds at most
                return Double.isNaN(heat) ? null : of(Math.round(heat * 100) / 100.0);
            }

            case "screenwidth": case "screenheight": case "refreshrate": {
                Display d = c.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
                if (type.equals("refreshrate")) return of(Math.round(d.getRefreshRate()));
                Point size = new Point();
                d.getRealSize(size);
                return of(type.equals("screenwidth") ? size.x : size.y);
            }
            case "screendpi": return of(c.getResources().getDisplayMetrics().densityDpi);
            case "orientation": return k.orientation == Configuration.ORIENTATION_LANDSCAPE ? of(1, "Horizontal") : of(0, "Vertical");
            case "darkmode": return on((k.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES);
            case "autobrightness": return on(setting(Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == 1);
            case "autorotate": return on(setting(Settings.System.ACCELEROMETER_ROTATION, 0) == 1);
            case "screentimeout": { int ms = setting(Settings.System.SCREEN_OFF_TIMEOUT, -1); return ms < 0 ? null : of(ms / 1000); }
            case "fontscale": return of(Math.round(k.fontScale * 100) / 100.0);

            case "light": return sensor(Sensor.TYPE_LIGHT, 0);
            case "pressure": return sensor(Sensor.TYPE_PRESSURE, 0);
            case "temperature": return sensor(Sensor.TYPE_AMBIENT_TEMPERATURE, 0);
            case "humidity": return sensor(Sensor.TYPE_RELATIVE_HUMIDITY, 0);
            case "near": { float[] v = values(Sensor.TYPE_PROXIMITY); return v == null ? null : yes(v[0] < Math.min(5, sensors().getDefaultSensor(Sensor.TYPE_PROXIMITY).getMaximumRange())); }
            case "compass": {
                float[] v = values(Sensor.TYPE_ROTATION_VECTOR), m = new float[9], o = new float[3];
                if (v == null) return null;
                SensorManager.getRotationMatrixFromVector(m, v.length > 4 ? java.util.Arrays.copyOf(v, 4) : v);
                SensorManager.getOrientation(m, o);
                double d = (Math.toDegrees(o[0]) + 360) % 360;
                return of(Math.round(d) % 360, new String[]{"N", "NE", "E", "SE", "S", "SW", "W", "NW"}[(int) Math.round(d / 45) % 8]);
            }
            case "tiltx": case "tilty": {
                float[] v = values(sensors().getDefaultSensor(Sensor.TYPE_GRAVITY) == null ? Sensor.TYPE_ACCELEROMETER : Sensor.TYPE_GRAVITY);
                return v == null ? null : of(Math.round(10 * Math.toDegrees(type.equals("tiltx") ? Math.atan2(-v[0], Math.hypot(v[1], v[2])) : Math.atan2(v[1], Math.hypot(v[0], v[2])))) / 10.0);
            }
            case "steps": case "stepstoday": return steps(type.equals("stepstoday"));

            case "manufacturer": return text(Build.MANUFACTURER);
            case "model": return text(Build.MODEL);
            case "devicename": { String s = Settings.Global.getString(c.getContentResolver(), Settings.Global.DEVICE_NAME); return text(s == null || s.isEmpty() ? Build.MODEL : s); }
            case "androidversion": return of(app.drizzle.engine.Text.number(Build.VERSION.RELEASE, 0), Build.VERSION.RELEASE);
            case "apilevel": return of(Build.VERSION.SDK_INT);
            case "securitypatch": return text(Build.VERSION.SECURITY_PATCH);
            case "build": return text(Build.DISPLAY);
            case "chip": return text(Build.VERSION.SDK_INT >= 31 && !Build.SOC_MODEL.equals(Build.UNKNOWN) ? Build.SOC_MANUFACTURER + " " + Build.SOC_MODEL : Build.HARDWARE);
            case "cores": return of(Runtime.getRuntime().availableProcessors());
            case "kernel": return text(System.getProperty("os.version"));
            case "language": return text(Locale.getDefault().getDisplayLanguage());
            case "country": return text(Locale.getDefault().getDisplayCountry());
        }
        return null;
    }
    private double heat = Double.NaN;
    private long heatAt;

    // ---- what has to listen: only while a skin asks

    /** How to stop each of them, and when a skin asked for it last. */
    private final Map<String, Runnable> stops = new LinkedHashMap<>();
    private final Map<String, Long> asked = new HashMap<>();

    /** Runs when what started to listen has its first values, for widgets that only update once a minute. */
    Runnable news = () -> { };

    /** True when it is on already. */
    private boolean wanted(String what, Runnable stop) {
        asked.put(what, SystemClock.elapsedRealtime());
        if (stops.containsKey(what)) return true;
        if (stops.isEmpty()) main.postDelayed(this::rest, 10000);
        stops.put(what, stop);
        main.postDelayed(() -> news.run(), 700);
        return false;
    }
    private void rest() {
        long now = SystemClock.elapsedRealtime();
        stops.entrySet().removeIf(e -> { if (now - asked.get(e.getKey()) < 10000) return false; e.getValue().run(); return true; });
        if (!stops.isEmpty()) main.postDelayed(this::rest, 10000);
    }

    private SensorManager sensors() { return c.getSystemService(SensorManager.class); }
    private final Map<Integer, float[]> last = new HashMap<>();

    private float[] values(int type) {
        Sensor s = sensors().getDefaultSensor(type);
        if (s == null) return null;
        SensorEventListener l = new SensorEventListener() {
            @Override public void onSensorChanged(SensorEvent e) { last.put(type, e.values.clone()); }
            @Override public void onAccuracyChanged(Sensor x, int a) { }
        };
        if (!wanted("sensor " + type, () -> sensors().unregisterListener(l))) sensors().registerListener(l, s, type == Sensor.TYPE_STEP_COUNTER ? SensorManager.SENSOR_DELAY_NORMAL : 100_000, main);
        return last.get(type);
    }
    private Fact sensor(int type, int at) { float[] v = values(type); return v == null || !(Math.abs(v[at]) < 1e6) ? null : of(Math.round(10.0 * v[at]) / 10.0); }

    private boolean may(String permission) { return c.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED; }
    /** What a device doesn't have, like a TV that counts no steps, needs no permission. */
    boolean has(String what) { return what.equals("sound") || what.equals("steps") ? sensors().getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null : c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH); }
    boolean allowed(String what) {
        if (what.equals("sound")) return may(Manifest.permission.RECORD_AUDIO);
        if (what.equals("notify")) return c.getSystemService(android.app.NotificationManager.class).areNotificationsEnabled();
        if (what.equals("steps")) return Build.VERSION.SDK_INT < 29 || !has("steps") || may(Manifest.permission.ACTIVITY_RECOGNITION);
        return Build.VERSION.SDK_INT < 31 || !has("nearby") || may(Manifest.permission.BLUETOOTH_CONNECT);
    }

    private Listener listener;
    Phone.Sound sound() {
        if (!allowed("sound")) return null;
        if (listener == null) listener = new Listener(c.getSystemService(android.media.AudioManager.class));
        wanted("sound", listener::stop);
        return listener.get();
    }

    /** The phone counts since it started. For today, the count is kept that the first skin saw on this day. */
    private Fact steps(boolean today) {
        if (!allowed("steps")) return null;
        float[] v = values(Sensor.TYPE_STEP_COUNTER);
        if (v == null) return null;
        long all = (long) v[0];
        if (!today) return of(all);
        long day = LocalDate.now().toEpochDay(), from = prefs.getLong("stepsFrom", 0);
        if (prefs.getLong("stepsDay", 0) != day) {
            // it went on from the last count that was seen, if that was yesterday
            from = prefs.getLong("stepsDay", 0) == day - 1 && prefs.getLong("stepsSeen", 0) <= all ? prefs.getLong("stepsSeen", 0) : all;
            prefs.edit().putLong("stepsDay", day).putLong("stepsFrom", from).putLong("stepsSeen", all).apply();
        } else if (all < from) prefs.edit().putLong("stepsFrom", from = all - Math.max(0, prefs.getLong("stepsSeen", 0) - from)).putLong("stepsSeen", all).apply();        // the phone started again
        else if (all - prefs.getLong("stepsSeen", 0) >= 20) prefs.edit().putLong("stepsSeen", all).apply();
        return of(all - from);
    }

    private BluetoothAdapter bluetooth() { BluetoothManager m = c.getSystemService(BluetoothManager.class); return m == null ? null : m.getAdapter(); }
    private final Map<Integer, BluetoothProfile> profiles = new HashMap<>();

    /** What is connected: headphones, headsets, hearing aids. */
    private Fact devices() {
        BluetoothAdapter a = bluetooth();
        if (a == null || !allowed("nearby")) return null;
        if (!wanted("bluetooth", () -> {
            // Android 14 says at once that each is gone
            Map<Integer, BluetoothProfile> all = new HashMap<>(profiles);
            profiles.clear();
            all.forEach(a::closeProfileProxy);
        }))
            for (int k : new int[]{BluetoothProfile.A2DP, BluetoothProfile.HEADSET, 21, 22}) try {        // hearing aids and Bluetooth LE
                a.getProfileProxy(c, new BluetoothProfile.ServiceListener() {
                    @Override public void onServiceConnected(int w, BluetoothProfile p) { profiles.put(w, p); }
                    @Override public void onServiceDisconnected(int w) { profiles.remove(w); }
                }, k);
            } catch (RuntimeException e) { /* this phone doesn't have that kind */ }
        Map<String, String> names = new LinkedHashMap<>();
        for (BluetoothProfile p : profiles.values()) { List<BluetoothDevice> l = p.getConnectedDevices(); for (BluetoothDevice d : l) names.put(d.getAddress(), String.valueOf(d.getName())); }
        return of(names.size(), String.join(", ", names.values()));
    }

    private Boolean torch;
    private Fact flashlight() {
        if (!c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) return null;
        CameraManager m = c.getSystemService(CameraManager.class);
        CameraManager.TorchCallback t = new CameraManager.TorchCallback() { @Override public void onTorchModeChanged(String id, boolean on) { torch = on; } };
        if (!wanted("flashlight", () -> m.unregisterTorchCallback(t))) m.registerTorchCallback(t, main);
        return torch == null ? null : on(torch);
    }
}
