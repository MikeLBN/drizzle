// Drizzle, GPL v2.
package app.drizzle.engine;

/** What skins ask of Windows, answered by the phone. NaN or null means the phone doesn't tell: skins then show "–", never a made-up number. */
public interface Phone {
    /** 0 to 100. */
    double cpu();
    /** True when cpu() is worked out from clock speeds and not from time spent working. Shown as "~". */
    boolean cpuEstimated();
    double cpuMhz();
    /** One core, counted from 1. */
    double cpu(int core);
    double memoryUsed();
    double memoryTotal();
    double swapUsed();
    double swapTotal();
    /** Bytes per second for the whole phone: Wi-Fi, mobile data and cable together. */
    double netIn();
    double netOut();
    /** Bytes since the phone started. */
    double netAll(boolean out);
    double batteryPercent();
    boolean pluggedIn();
    boolean charging();
    boolean hasBattery();
    double uptimeSeconds();

    /** What a drive letter stands for on this phone, or null when it isn't assigned. */
    Drive drive(char letter);
    final class Drive {
        public final double total, free; public final String label;
        public Drive(double total, double free, String label) { this.total = total; this.free = free; this.label = label; }
    }
    /** Bytes per second. */
    double diskRate(char letter, boolean write);
    /** Whether the phone tells them at all. */
    boolean tellsDiskRates();

    /** The network's name, "" when it's connected but the name is hidden, null when there's no Wi-Fi. */
    String wifiName();
    /** 0 to 100. */
    double wifiQuality();

    double volume();
    boolean muted();
    String audioDevice();
    void setVolume(double percent);
    void setMuted(boolean on);

    double backlight();
    /** False when the phone hasn't allowed it. */
    boolean setBacklight(double percent);

    String userName();
    String deviceName();
    String osVersion();
    java.time.ZonedDateTime now();

    /** When the screen last went on or off, in Java's milliseconds, or 0 when it didn't since the app started. */
    default long screen(boolean on) { return 0; }

    /** A short piece of what the phone plays right now, or null when it doesn't tell, or may not. */
    default Sound sound() { return null; }
    final class Sound {
        /** From -1 to 1. */
        public final float[] wave; public final int rate; public final boolean playing;
        public Sound(float[] wave, int rate, boolean playing) { this.wave = wave; this.rate = rate; this.playing = playing; }
    }

    Music music();
    /** Milliseconds to an address and back, or NaN. Takes its time. */
    double ping(String address, int timeout);
    /** A folder on one of the phone's drives as "D:\\Music", or null. */
    java.io.File folder(String windowsPath);
    /** What SysInfo asks about the network and the system: a Double, a String, or null when Android doesn't tell. */
    Object about(String type);
    /** What Plugin=Android shows for an AndroidType in small letters, "appname:" and "appicon:" with the app after it, or null when the phone doesn't tell, or may not. */
    default Fact fact(String type) { return null; }
    /** A number, and the text for it where that says more. */
    final class Fact {
        public final double number; public final String text;
        public Fact(double number, String text) { this.number = number; this.text = text; }
    }
}
