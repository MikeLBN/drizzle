package app.drizzle.engine;

import java.time.ZoneId;
import java.time.ZonedDateTime;

/** A phone with fixed readings, so tests and pictures always come out the same. */
class FakePhone implements Phone {
    double cpu = 23.4, mhz = 1804, used = 5.21 * GB, total = 7.42 * GB, in = 3.2 * MB, out = 0.41 * MB, battery = 76, up = 3 * 86400 + 7 * 3600 + 5 * 60 + 12;
    double read = Double.NaN, write = Double.NaN, volume = 60, light = 45, quality = 82;
    boolean estimated, plugged, charging, hasBattery = true, muted;
    String wifi = "Home";
    Drive c = new Drive(238.42 * GB, 91.3 * GB, "Internal storage"), d;
    ZonedDateTime now = ZonedDateTime.of(2026, 12, 24, 15, 4, 9, 0, ZoneId.of("Europe/Paris"));
    static final double MB = 1048576, GB = 1073741824;

    @Override public double cpu() { return cpu; }
    @Override public boolean cpuEstimated() { return estimated; }
    @Override public double cpuMhz() { return mhz; }
    @Override public double memoryUsed() { return used; }
    @Override public double memoryTotal() { return total; }
    @Override public double netIn() { return in; }
    @Override public double netOut() { return out; }
    @Override public double batteryPercent() { return battery; }
    @Override public boolean pluggedIn() { return plugged; }
    @Override public boolean charging() { return charging; }
    @Override public boolean hasBattery() { return hasBattery; }
    @Override public double uptimeSeconds() { return up; }
    @Override public Drive drive(char l) { return l == 'C' ? c : l == 'D' ? d : null; }
    @Override public double diskRate(char l, boolean w) { return w ? write : read; }
    @Override public boolean tellsDiskRates() { return !Double.isNaN(read); }
    @Override public String wifiName() { return wifi; }
    @Override public double wifiQuality() { return quality; }
    @Override public double volume() { return volume; }
    @Override public boolean muted() { return muted; }
    @Override public String audioDevice() { return "Speaker"; }
    @Override public void setVolume(double p) { volume = Math.max(0, Math.min(100, p)); }
    @Override public void setMuted(boolean on) { muted = on; }
    @Override public double backlight() { return light; }
    @Override public boolean setBacklight(double p) { light = Math.max(0, Math.min(100, p)); return true; }
    @Override public String userName() { return "Alex"; }
    @Override public String deviceName() { return "Phone"; }
    @Override public String osVersion() { return "Android 14"; }
    @Override public ZonedDateTime now() { return now; }
    @Override public double cpu(int core) { return 10 * core; }
    @Override public double swapUsed() { return GB; }
    @Override public double swapTotal() { return 4 * GB; }
    @Override public double netAll(boolean sent) { return sent ? 7 * MB : 70 * MB; }
    @Override public Music music() { return player; }
    @Override public double ping(String a, int t) { return a.equals("nowhere") ? Double.NaN : 12; }
    final java.util.Map<String, Fact> facts = new java.util.HashMap<>();
    @Override public Fact fact(String t) { return facts.get(t); }
    java.io.File music;
    java.util.function.Function<String, java.io.File> at = p -> null;
    @Override public java.io.File folder(String p) { return p.equals("D:\\Music") ? music : at.apply(p); }
    Sound sound;
    @Override public Sound sound() { return sound; }
    final java.util.Map<String, Object> about = new java.util.HashMap<>();
    @Override public Object about(String t) { return about.containsKey(t) ? about.get(t) : t.equals("ip_address") ? "192.168.1.20" : null; }

    final Player player = new Player();
    /** A player with one song in it. */
    static class Player implements Music {
        boolean allowed = true, active = true, mixed, over;
        String title = "Song", artist = "Band", album = "Album", cover = "";
        int state = 1, position = 65, tracks = 1, rating = 4;
        final java.util.List<String> done = new java.util.ArrayList<>();
        @Override public boolean allowed() { return allowed; }
        @Override public boolean sounding() { return state == 1; }
        @Override public String player() { return "Player"; }
        @Override public String file() { return ""; }
        @Override public boolean can(String what) { return !what.equals("rate"); }
        @Override public boolean active() { return active; }
        @Override public String title() { return title; }
        @Override public String artist() { return artist; }
        @Override public String album() { return album; }
        @Override public String genre() { return ""; }
        @Override public String cover() { return cover; }
        @Override public int duration() { return 260; }
        @Override public int position() { return position; }
        @Override public int state() { return state; }
        @Override public int rating() { return rating; }
        @Override public int number() { return 3; }
        @Override public int year() { return 1999; }
        @Override public boolean shuffle() { return mixed; }
        @Override public boolean repeat() { return over; }
        @Override public int tracks() { return tracks; }
        @Override public void play() { state = 1; done.add("play"); }
        @Override public void pause() { state = 2; done.add("pause"); }
        @Override public void stop() { state = 0; done.add("stop"); }
        @Override public void next() { done.add("next"); }
        @Override public void previous() { done.add("previous"); }
        @Override public void seek(int s) { position = s; done.add("seek " + s); }
        @Override public void rate(int s) { rating = s; }
        @Override public void shuffle(boolean on) { mixed = on; }
        @Override public void repeat(boolean on) { over = on; }
        @Override public void open() { done.add("open"); }
        @Override public void key(String n) { done.add("key " + n); }
        @Override public String to() { return "done"; }
    }
}
