// Drizzle, GPL v2.
package app.drizzle.phone;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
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
import android.os.StatFs;
import android.os.SystemClock;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.Settings;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.time.ZonedDateTime;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

import app.drizzle.engine.Music;
import app.drizzle.engine.Phone;

/** The phone's readings. sample() is called once before the skins update, so all of them see the same moment. */
public final class AndroidPhone implements Phone {
    private final Context c;
    private final SharedPreferences prefs;
    private final AudioManager audio;
    private final AndroidMusic music;
    private final Facts facts;
    @Override public Sound sound() { return facts.sound(); }
    @Override public Fact fact(String type) { return facts.get(type); }
    /** Whether the device can do it, and whether Android lets Drizzle: "steps", "nearby", "sound" or "notify". */
    public boolean has(String what) { return facts.has(what); }
    public boolean allows(String what) { return facts.allowed(what); }
    private final CpuMeter cpu = new CpuMeter();
    private final ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
    private Intent battery;
    private long lastNet, rx, tx, lastDisk;
    private double in = Double.NaN, out = Double.NaN;
    private final Map<String, double[]> disks = new LinkedHashMap<>(), rates = new LinkedHashMap<>();
    private boolean diskWorks = true;
    /** Every drive letter a skin has asked about, for the Drives list. */
    public final TreeSet<Character> asked = new TreeSet<>();

    public AndroidPhone(Context c, SharedPreferences prefs) {
        this.c = c;
        this.prefs = prefs;
        audio = c.getSystemService(AudioManager.class);
        music = new AndroidMusic(c, cache(c));
        facts = new Facts(c, prefs);
        asked.add('C');
        asked.add('D');
        sample();
    }

    /** Covers and pictures from the web, gone when the app starts again. */
    public static File cache(Context c) { return new File(c.getCacheDir(), "Skins"); }

    public void sample() {
        long now = SystemClock.elapsedRealtimeNanos();
        cpu.sample(now);
        c.getSystemService(ActivityManager.class).getMemoryInfo(memory);
        battery = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));

        double net = (now - lastNet) / 1e9;
        if (lastNet == 0 || net >= 0.2) {
            long r = TrafficStats.getTotalRxBytes(), t = TrafficStats.getTotalTxBytes();
            boolean ok = r != TrafficStats.UNSUPPORTED && t != TrafficStats.UNSUPPORTED;
            if (!ok || lastNet == 0) in = out = Double.NaN;
            else { in = Math.max(0, r - rx) / net; out = Math.max(0, t - tx) / net; }
            rx = r;
            tx = t;
            lastNet = now;
        }
        if (diskWorks && (lastDisk == 0 || now - lastDisk > 200_000_000L)) sampleDisks((now - lastDisk) / 1e9, lastDisk != 0, now);
    }

    /** Most phones refuse this. The ones that don't give real drive speeds. */
    private void sampleDisks(double seconds, boolean second, long now) {
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/diskstats"))) {
            for (String line; (line = r.readLine()) != null; ) {
                String[] f = line.trim().split("\\s+");
                if (f.length < 11 || !f[2].matches("sd[a-z]|mmcblk\\d|nvme\\dn\\d|vd[a-z]")) continue;
                double[] was = disks.get(f[2]), is = {Double.parseDouble(f[5]) * 512, Double.parseDouble(f[9]) * 512};
                if (second && was != null) rates.put(f[2], new double[]{(is[0] - was[0]) / seconds, (is[1] - was[1]) / seconds});
                disks.put(f[2], is);
            }
            lastDisk = now;
        } catch (IOException | RuntimeException e) { diskWorks = false; }
    }

    @Override public double cpu() { return cpu.load(); }
    @Override public boolean cpuEstimated() { return cpu.estimated(); }
    @Override public double cpuMhz() { return cpu.mhz(); }
    @Override public double memoryUsed() { return memory.totalMem - memory.availMem; }
    @Override public double memoryTotal() { return memory.totalMem; }
    @Override public double cpu(int core) { return cpu.load(core); }

    private final double[] swap = {0, 0};
    private long lastSwap = Long.MIN_VALUE;
    private double swap(int i) {
        if (SystemClock.elapsedRealtime() - 500 > lastSwap) {
            lastSwap = SystemClock.elapsedRealtime();
            double total = 0, free = 0;
            try (BufferedReader r = new BufferedReader(new FileReader("/proc/meminfo"))) {
                for (String line; (line = r.readLine()) != null; ) {
                    if (line.startsWith("SwapTotal:")) total = 1024 * Double.parseDouble(line.replaceAll("\\D+", ""));
                    if (line.startsWith("SwapFree:")) free = 1024 * Double.parseDouble(line.replaceAll("\\D+", ""));
                }
            } catch (IOException | RuntimeException e) { total = Double.NaN; }
            swap[0] = total - free;
            swap[1] = total;
        }
        return swap[i];
    }
    @Override public double swapUsed() { return swap(0); }
    @Override public double swapTotal() { return swap(1); }
    @Override public double netAll(boolean sent) { long v = sent ? TrafficStats.getTotalTxBytes() : TrafficStats.getTotalRxBytes(); return v == TrafficStats.UNSUPPORTED ? Double.NaN : v; }
    @Override public Music music() { return music; }
    /** What to do when another song plays, when it stops or goes on, and when a sensor has its first value. */
    public void onNews(Runnable r) { music.news = r; facts.news = r; }
    @Override public double netIn() { return in; }
    @Override public double netOut() { return out; }

    private int battery(String key, int def) { return battery == null ? def : battery.getIntExtra(key, def); }
    @Override public double batteryPercent() { int s = battery(BatteryManager.EXTRA_SCALE, 0); return s <= 0 ? Double.NaN : 100.0 * battery(BatteryManager.EXTRA_LEVEL, 0) / s; }
    @Override public boolean pluggedIn() { return battery(BatteryManager.EXTRA_PLUGGED, 0) != 0; }
    @Override public boolean charging() { return battery(BatteryManager.EXTRA_STATUS, 0) == BatteryManager.BATTERY_STATUS_CHARGING; }
    @Override public boolean hasBattery() { return battery != null && battery.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true); }
    @Override public double uptimeSeconds() { return SystemClock.elapsedRealtime() / 1000.0; }

    // ---- drives

    /** What a letter can stand for: "internal", then the cards and sticks that are plugged in. */
    public Map<String, String> places() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("internal", "Internal storage");
        StorageManager sm = c.getSystemService(StorageManager.class);
        for (File f : c.getExternalFilesDirs(null)) {
            StorageVolume v = f == null ? null : sm.getStorageVolume(f);
            if (v != null && !v.isPrimary() && v.getUuid() != null) m.put(v.getUuid(), v.getDescription(c));
        }
        return m;
    }

    public String place(char letter) {
        String p = prefs.getString("drive." + letter, null);
        if (p != null) return p;
        if (letter == 'C') return "internal";
        if (letter == 'D') for (String k : places().keySet()) if (!k.equals("internal")) return k;
        return "none";
    }

    public void assign(char letter, String place) { prefs.edit().putString("drive." + letter, place).apply(); }

    @Override public Drive drive(char letter) {
        asked.add(letter);
        String p = place(letter);
        try {
            if (p.equals("none")) return null;
            if (p.equals("internal")) {
                android.app.usage.StorageStatsManager s = c.getSystemService(android.app.usage.StorageStatsManager.class);
                return new Drive(s.getTotalBytes(StorageManager.UUID_DEFAULT), s.getFreeBytes(StorageManager.UUID_DEFAULT), "Internal storage");
            }
            StorageManager sm = c.getSystemService(StorageManager.class);
            for (File f : c.getExternalFilesDirs(null)) {
                StorageVolume v = f == null ? null : sm.getStorageVolume(f);
                if (v == null || !p.equals(v.getUuid())) continue;
                StatFs s = new StatFs(f.getPath());
                return new Drive(s.getTotalBytes(), s.getAvailableBytes(), v.getDescription(c));
            }
        } catch (IOException | RuntimeException e) { return null; }
        return null;
    }

    @Override public boolean tellsDiskRates() { return diskWorks && !disks.isEmpty(); }

    @Override public double diskRate(char letter, boolean write) {
        asked.add(letter);
        if (rates.isEmpty() || !place(letter).equals("internal")) return Double.NaN;
        double sum = 0;
        for (Map.Entry<String, double[]> e : rates.entrySet()) if (!e.getKey().matches("mmcblk[1-9]")) sum += e.getValue()[write ? 1 : 0];
        return sum;
    }

    @Override public File folder(String path) {
        if (!path.matches("(?s)[A-Za-z]:([\\\\/].*)?")) return null;
        String p = place(Character.toUpperCase(path.charAt(0)));
        File root = null;
        if (p.equals("internal")) root = android.os.Environment.getExternalStorageDirectory();
        else for (StorageVolume v : c.getSystemService(StorageManager.class).getStorageVolumes()) if (p.equals(v.getUuid())) root = new File("/storage/" + p);
        if (root == null) return null;
        java.util.List<String> parts = new java.util.ArrayList<>();
        for (String part : path.substring(2).split("[\\\\/]+")) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (!part.equals("..")) parts.add(part); else if (parts.isEmpty()) return null; else parts.remove(parts.size() - 1);
        }
        // C:\Users\Name is the phone's storage
        if (parts.size() > 1 && parts.get(0).equalsIgnoreCase("Users")) parts = parts.subList(2, parts.size());
        for (int i = 0; i < parts.size(); i++) {
            String part = parts.get(i);
            if (i == 0) switch (part.toLowerCase(Locale.ROOT)) {
                case "downloads": part = "Download"; break;
                case "videos": case "my videos": part = "Movies"; break;
                case "my pictures": part = "Pictures"; break;
                case "my music": part = "Music"; break;
                case "my documents": part = "Documents"; break;
            }
            File next = new File(root, part);
            if (!next.exists()) { String[] all = root.list(); if (all != null) for (String n : all) if (n.equalsIgnoreCase(part)) { next = new File(root, n); break; } }
            root = next;
        }
        return root.canRead() ? root : null;
    }

    // ---- the network

    @Override public double ping(String address, int timeout) {
        try {
            java.net.InetAddress a = java.net.InetAddress.getByName(address);
            long t = System.nanoTime();
            return a.isReachable(timeout) ? Math.max(1, Math.round((System.nanoTime() - t) / 1e6)) : Double.NaN;
        } catch (IOException | RuntimeException e) { return Double.NaN; }
    }

    /** When the screen last went off and on. */
    public final long[] screen = new long[2];
    @Override public long screen(boolean on) { return screen[on ? 1 : 0]; }

    /** What WiFiStatus asks, in Windows' words. */
    private Object wifi(String type) {
        WifiInfo i = wifi();
        if (i == null) return type.endsWith("rate") ? (Object) 0.0 : "-1";
        int v = Build.VERSION.SDK_INT;
        switch (type) {
            case "txrate": { int s = v >= 29 ? i.getTxLinkSpeedMbps() : i.getLinkSpeed(); return s <= 0 ? null : s * 1e6; }
            case "rxrate": { int s = v >= 29 ? i.getRxLinkSpeedMbps() : i.getLinkSpeed(); return s <= 0 ? null : s * 1e6; }
            case "phy": switch (v >= 30 ? i.getWifiStandard() : 0) { case 1: return i.getFrequency() > 4000 ? "802.11a" : "802.11g"; case 4: return "802.11n"; case 5: return "802.11ac"; case 6: return "802.11ax"; case 7: return "802.11ad"; case 8: return "802.11be"; default: return null; }
        }
        int kind = v >= 31 ? i.getCurrentSecurityType() : -1;
        boolean auth = type.equals("auth");
        switch (kind) {
            case 0: case 6: return auth ? "Open" : kind == 0 ? "NONE" : "AES";
            case 1: return auth ? "Open" : "WEP";
            case 2: return auth ? "WPA2-Personal" : "AES";
            case 3: return auth ? "WPA2-Enterprise" : "AES";
            case 4: return auth ? "WPA3-Personal" : "AES";
            case 5: case 9: return auth ? "WPA3-Enterprise" : "GCMP";
        }
        return null;
    }

    @Override public Object about(String type) {
        if (type.startsWith("wifi_")) return wifi(type.substring(5));
        switch (type) {
            case "os_product_name": return "Android " + Build.VERSION.RELEASE + ", " + Build.MANUFACTURER + " " + Build.MODEL;
            case "os_bits": return Build.SUPPORTED_64_BIT_ABIS.length > 0 ? 64.0 : 32.0;
            case "pagesize": return (double) android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE);
        }
        ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
        Network n = cm.getActiveNetwork();
        NetworkCapabilities k = n == null ? null : cm.getNetworkCapabilities(n);
        android.net.LinkProperties l = n == null ? null : cm.getLinkProperties(n);
        boolean on = k != null && k.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        java.net.InetAddress four = null, six = null;
        String mask = "";
        if (l != null) for (android.net.LinkAddress a : l.getLinkAddresses()) {
            java.net.InetAddress i = a.getAddress();
            if (i instanceof java.net.Inet4Address) { if (four == null) { four = i; int m = a.getPrefixLength() == 0 ? 0 : -1 << 32 - a.getPrefixLength(); mask = (m >>> 24) + "." + (m >> 16 & 255) + "." + (m >> 8 & 255) + "." + (m & 255); } }
            else if (six == null && !i.isLinkLocalAddress()) six = i;
        }
        switch (type) {
            case "internet_connectivity": return on ? 1.0 : -1.0;
            case "internet_connectivity_v4": return on && four != null ? 1.0 : -1.0;
            case "internet_connectivity_v6": return on && six != null ? 1.0 : -1.0;
            case "lan_connectivity": case "adapter_state": case "adapter_status": return n != null ? 1.0 : -1.0;
            case "lan_connectivity_v4": return four != null ? 1.0 : -1.0;
            case "lan_connectivity_v6": return six != null ? 1.0 : -1.0;
            case "ip_address": return four != null ? four.getHostAddress() : six != null ? six.getHostAddress() : "";
            case "net_mask": return mask;
            case "adapter_transmit_speed": return k == null ? 0.0 : k.getLinkUpstreamBandwidthKbps() * 1000.0;
            case "adapter_receive_speed": return k == null ? 0.0 : k.getLinkDownstreamBandwidthKbps() * 1000.0;
            // Windows' numbers for the kinds of network
            case "adapter_type": return k == null ? 0.0 : k.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? 71.0 : k.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? 243.0 : 6.0;
            case "adapter_description": case "adapter_alias": return k == null ? "" : k.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "Wi-Fi" : k.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "Mobile data" : k.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ? "Ethernet" : "Network";
            case "dns_server": return l == null || l.getDnsServers().isEmpty() ? "" : l.getDnsServers().get(0).getHostAddress();
            case "gateway_address": case "gateway_address_v4": case "gateway_address_v6":
                if (l != null) for (android.net.RouteInfo r : l.getRoutes()) if (r.isDefaultRoute() && r.getGateway() != null && (type.length() < 16 || r.getGateway() instanceof java.net.Inet4Address == type.endsWith("4"))) return r.getGateway().getHostAddress();
                return "";
        }
        return null;
    }

    // ---- Wi-Fi

    private WifiInfo wifi() {
        ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
        boolean on = false;
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities k = cm.getNetworkCapabilities(n);
            if (k != null && k.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) on = true;
        }
        return on ? c.getSystemService(WifiManager.class).getConnectionInfo() : null;
    }

    @Override public String wifiName() {
        WifiInfo i = wifi();
        if (i == null) return null;
        String s = i.getSSID();
        return s == null || s.equals("<unknown ssid>") || s.startsWith("0x") ? "" : s.replaceAll("^\"|\"$", "");
    }

    /** Windows' scale: -100 dBm is 0% and -50 dBm is 100%. */
    @Override public double wifiQuality() { WifiInfo i = wifi(); return i == null ? 0 : i.getRssi() <= -127 ? Double.NaN : Math.max(0, Math.min(100, 2 * (i.getRssi() + 100))); }

    // ---- sound and light

    @Override public double volume() { return Math.round(100.0 * audio.getStreamVolume(AudioManager.STREAM_MUSIC) / Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))); }
    @Override public boolean muted() { return audio.isStreamMute(AudioManager.STREAM_MUSIC); }

    @Override public void setVolume(double percent) {
        int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC), now = audio.getStreamVolume(AudioManager.STREAM_MUSIC), want = (int) Math.round(percent * max / 100);
        // phones have few steps: a small change still moves by one
        if (want == now && Math.abs(percent - volume()) >= 1) want += percent > volume() ? 1 : -1;
        try { audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(0, Math.min(max, want)), 0); } catch (SecurityException e) { /* Do Not Disturb is on */ }
    }

    @Override public void setMuted(boolean on) {
        if (on != muted()) try { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, on ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE, 0); } catch (SecurityException e) { /* Do Not Disturb is on */ }
    }

    @Override public String audioDevice() {
        String best = "Speaker";
        int rank = 0;
        for (AudioDeviceInfo d : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            int r = 0;
            String name = String.valueOf(d.getProductName());
            switch (d.getType()) {
                case AudioDeviceInfo.TYPE_HDMI: r = 1; name = "HDMI"; break;
                case AudioDeviceInfo.TYPE_USB_DEVICE: case AudioDeviceInfo.TYPE_USB_HEADSET: r = 2; break;
                case AudioDeviceInfo.TYPE_WIRED_HEADSET: case AudioDeviceInfo.TYPE_WIRED_HEADPHONES: r = 3; name = "Headphones"; break;
                case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: case 26 /* BLE headset */: case 27 /* BLE speaker */: r = 4; break;
            }
            if (r > rank) { rank = r; best = name; }
        }
        return best;
    }

    @Override public double backlight() {
        int v = Settings.System.getInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, -1);
        return v < 0 ? Double.NaN : Math.min(100, Math.round(v / 2.55));
    }

    @Override public boolean setBacklight(double percent) {
        if (!Settings.System.canWrite(c)) return false;
        Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
        return Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, (int) Math.max(1, Math.min(255, Math.round(percent * 2.55))));
    }

    // ---- names

    @Override public String userName() { return prefs.getString("user", "User"); }
    @Override public String deviceName() { String n = Settings.Global.getString(c.getContentResolver(), Settings.Global.DEVICE_NAME); return n == null || n.isEmpty() ? Build.MODEL : n; }
    @Override public String osVersion() { return "Android " + Build.VERSION.RELEASE; }
    @Override public ZonedDateTime now() { return ZonedDateTime.now(); }
}
