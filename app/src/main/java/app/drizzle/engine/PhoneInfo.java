// Drizzle, GPL v2.
package app.drizzle.engine;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Plugin=Android with an AndroidType: what a phone knows and Windows doesn't. Drizzle's own, so in Rainmeter such a measure is one whose
 * plugin is missing: it says so in its log, and the rest of the skin goes on.
 */
final class PhoneInfo extends Measure {
    /** Every AndroidType with the smallest and the largest number it usually has, for bars and the like, and the permission it needs. */
    private static final String ALL = ""
            + "BatteryTemperature 0 50|BatteryVoltage 3 5|BatteryCurrent 0 5000|BatteryPower 0 25|BatteryCharge 0 6000|BatteryCycles 0 1000|BatteryHealth 0 1|BatteryStatus 0 3|BatteryPlug 0 4|BatteryTechnology 0 1|TimeToFull 0 10800|TimeToEmpty 0 172800|PowerSave 0 1|"
            + "NextAlarm 0 1|NextAlarmIn 0 86400|"
            + "Ringer 0 2|DoNotDisturb 0 1|VolumeMedia 0 100|VolumeRing 0 100|VolumeNotification 0 100|VolumeAlarm 0 100|VolumeCall 0 100|Headphones 0 1|MicrophoneMuted 0 1|"
            + "Network 0 1|Metered 0 1|Vpn 0 1|AirplaneMode 0 1|WifiOn 0 1|WifiSpeed 0 1000|WifiBand 0 6|WifiSignal -100 -30|"
            + "MobileType 0 5|MobileSignal 0 100|MobileSignalDbm -120 -60|Operator 0 1|Roaming 0 1|MobileReceived 0 1|MobileSent 0 1|"
            + "BluetoothOn 0 1|BluetoothDevices 0 3 nearby|NfcOn 0 1|LocationOn 0 1|Flashlight 0 1|"
            + "ThermalStatus 0 6|ThermalHeadroom 0 1|"
            + "ScreenWidth 0 1|ScreenHeight 0 1|ScreenDpi 0 640|RefreshRate 0 120|Orientation 0 1|DarkMode 0 1|AutoBrightness 0 1|AutoRotate 0 1|ScreenTimeout 0 600|FontScale 0 2|"
            + "Light 0 1000|Pressure 950 1050|Temperature 0 50|Humidity 0 100|Compass 0 360|TiltX -90 90|TiltY -90 90|Near 0 1|Steps 0 10000 steps|StepsToday 0 10000 steps|"
            + "Manufacturer 0 1|Model 0 1|DeviceName 0 1|AndroidVersion 0 20|ApiLevel 0 40|SecurityPatch 0 1|Build 0 1|Chip 0 1|Cores 0 16|Kernel 0 1|Language 0 1|Country 0 1|"
            + "AppName 0 1|AppIcon 0 1";
    private static final Map<String, String[]> KNOWN = new LinkedHashMap<>();
    static { for (String s : ALL.split("\\|")) KNOWN.put(Text.low(s.substring(0, s.indexOf(' '))), s.split(" ")); }

    /** The names as they are written in the wiki. */
    static java.util.List<String> names() { java.util.List<String> l = new java.util.ArrayList<>(); for (String[] k : KNOWN.values()) l.add(k[0]); return l; }
    static boolean knows(String type) { return KNOWN.containsKey(Text.low(type.trim())); }

    private String type = "", app = "", text;
    PhoneInfo(Skin s, String n) { super(s, n); known = false; }

    @Override void read(Reader r) {
        String t = Text.low(r.text("AndroidType", "")).trim();
        String[] k = KNOWN.get(t);
        if (k != null) { min = Double.parseDouble(k[1]); max = Double.parseDouble(k[2]); }
        super.read(r);
        if (k == null && (!t.equals(type) || t.isEmpty())) skin.error(name, "Unknown AndroidType=" + r.text("AndroidType", ""));
        type = k == null ? "" : t;
        app = r.text("App", "").trim();
        if (k != null && k.length > 3) skin.asks(k[3]);
    }

    /** The same as !Android. */
    @Override void command(String c) { skin.host.android(skin, name, skin.words(c)); }

    @Override void measure() {
        Phone.Fact f = type.isEmpty() ? null : skin.phone().fact(type.startsWith("app") ? type + ":" + app : type);
        known = f != null;
        value = f == null || Double.isNaN(f.number) ? 0 : f.number;
        text = f == null ? null : f.text;
    }
    @Override public double value() { return known ? super.value() : 0; }
    @Override String ownString() { return text == null ? null : substitute(text); }
}
