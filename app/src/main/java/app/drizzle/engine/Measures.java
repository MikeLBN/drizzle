// Drizzle, GPL v2. Follows Rainmeter's measures (Copyright Rainmeter Team, GNU GPL v2), with the phone in place of Windows.
package app.drizzle.engine;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.time.temporal.ChronoField;
import java.time.temporal.IsoFields;
import java.util.Arrays;
import java.util.Locale;
import java.util.Random;

/** The kinds of measure Drizzle knows. */
final class Measures {
    private Measures() {}

    private static String kind(String type, String plugin) {
        String t = Text.low(type.trim());
        if (!t.equals("plugin")) return t;
        t = Text.low(plugin.trim());
        t = t.substring(Math.max(t.lastIndexOf('\\'), t.lastIndexOf('/')) + 1);
        return t.endsWith(".dll") ? t.substring(0, t.length() - 4) : t;
    }

    /** What the phone can't answer in this measure, or null. */
    static String missing(String type, String plugin, Reader r, Phone p) {
        String t = kind(type, plugin), shown = type.trim().equalsIgnoreCase("Plugin") ? plugin.trim() : type.trim();
        switch (t) {
            case "cpu": case "physicalmemory": case "memory": case "freediskspace": case "time": case "uptime": case "calc": case "string": case "netin": case "netout": case "nettotal":
            case "audio": case "win7audioplugin": case "backlight": case "swapmemory": case "virtualmemory": case "webparser": case "nowplaying": case "webnowplaying": case "mediaplayer": case "actiontimer": case "loop": case "quote": case "quoteplugin":
            case "folderinfo": case "ping": case "pingplugin": case "inputtext": case "mediakey": case "fileview": return null;
            case "audiolevel": return r.text("Port", "").equalsIgnoreCase("Input") ? "AudioLevel for the microphone" : null;
            case "android": { String k = r.text("AndroidType", "").trim(); return PhoneInfo.knows(k) ? null : "Android " + k; }
            case "sysinfo": {
                String k = Text.low(r.text("SysInfoType", ""));
                return SysInfo.KNOWN.contains(" " + k + " ") ? null : "SysInfo " + k;
            }
            case "wifistatus": {
                String k = Text.low(r.text("WifiInfoType", ""));
                return Arrays.asList("quality", "ssid", "encryption", "auth", "phy", "txrate", "rxrate").contains(k) ? null : "WiFiStatus " + k;
            }
            case "power": case "powerplugin": {
                String k = Text.low(r.text("PowerState", ""));
                return Arrays.asList("acline", "percent", "status", "status2", "mhz", "hz").contains(k) ? null : "Power " + k;
            }
            case "advancedcpu": return r.whole("TopProcess", 0) == 0 && r.text("CPUInclude", "").isEmpty() ? null : "AdvancedCPU for single programs";
            case "perfmon": case "usagemonitor": {
                Usage u = new Usage(null, "", t.equals("perfmon"));
                u.names(r);
                String category = u.category, alias = r.text("Alias", "").trim(), counter = u.counter, known = category + "/" + counter;
                if (category.equals("process") && !u.all()) return shown + " for single programs";
                if (known.matches("(logicaldisk|physicaldisk)/disk (read |write |)bytes/sec")) return p.tellsDiskRates() ? null : shown + ": drive speeds";
                if (known.matches("network (interface|adapter)/bytes (received|sent|total)/sec|processor( information)?/(processor frequency|% processor (time|utility))|process/(% processor time|working set( - private)?)|memory/(available (bytes|kbytes|mbytes)|% committed bytes in use)|paging file/% usage|system/system up time")) return null;
                return shown + ": " + (category.isEmpty() ? alias : category + ", " + counter);
            }
        }
        return shown.isEmpty() ? "Plugin" : shown;
    }

    static Measure create(String type, String plugin, Skin s, String name) {
        String t = kind(type, plugin);
        switch (t) {
            case "cpu": return new Cpu(s, name);
            case "physicalmemory": case "memory": case "swapmemory": case "virtualmemory": return new Memory(s, name, t);
            case "webparser": return new Web(s, name);
            case "nowplaying": case "webnowplaying": case "mediaplayer": return new Extras.NowPlaying(s, name, t.equals("webnowplaying"));
            case "actiontimer": return new Extras.ActionTimer(s, name);
            case "loop": return new Extras.Loop(s, name);
            case "quote": case "quoteplugin": return new Extras.Quote(s, name);
            case "folderinfo": return new Extras.FolderInfo(s, name);
            case "fileview": return new FileView(s, name);
            case "audiolevel": return new AudioLevel(s, name);
            case "ping": case "pingplugin": return new Extras.Ping(s, name);
            case "mediakey": return new Extras.MediaKey(s, name);
            case "inputtext": return new Input.InputText(s, name);
            case "freediskspace": return new Disk(s, name);
            case "time": return new Time(s, name);
            case "uptime": return new Uptime(s, name);
            case "sysinfo": return new SysInfo(s, name);
            case "android": return new PhoneInfo(s, name);
            case "calc": return new Calc(s, name);
            case "string": return new Str(s, name);
            case "netin": case "netout": case "nettotal": return new Net(s, name, t);
            case "wifistatus": return new Wifi(s, name);
            case "usagemonitor": case "perfmon": return new Usage(s, name, t.equals("perfmon"));
            case "advancedcpu": return new AllCpu(s, name);
            case "power": case "powerplugin": return new Power(s, name);
            case "audio": case "win7audioplugin": return new Audio(s, name);
            case "backlight": return new Backlight(s, name);
        }
        s.error(name, "Measure=" + type.trim() + (plugin.isEmpty() ? "" : ", Plugin=" + plugin.trim()) + " isn't supported on Android");
        return new Missing(s, name);
    }

    /** A value that may be NaN when the phone doesn't tell. */
    abstract static class Reading extends Measure {
        Reading(Skin s, String n) { super(s, n); }
        abstract double get();
        @Override void measure() { double v = get(); known = !Double.isNaN(v); value = known ? v : 0; }
        @Override public double value() { return known ? super.value() : 0; }
    }

    static final class Missing extends Reading {
        Missing(Skin s, String n) { super(s, n); known = false; }
        @Override double get() { return Double.NaN; }
    }

    static final class Cpu extends Reading {
        private int core;
        Cpu(Skin s, String n) { super(s, n); max = 100; }
        @Override void read(Reader r) { super.read(r); core = r.whole("Processor", 0); }
        @Override double get() { estimated = skin.phone().cpuEstimated(); return core == 0 ? skin.phone().cpu() : skin.phone().cpu(core); }
    }

    /** Memory is physical and swap together in Rainmeter; Android counts what it squeezes into swap as a part of its memory, so here it is the physical one. */
    static final class Memory extends Reading {
        private final boolean swap;
        private boolean total;
        Memory(Skin s, String n, String type) { super(s, n); swap = type.startsWith("swap") || type.startsWith("virtual"); max = all(); }
        private double all() { double v = swap ? skin.phone().swapTotal() : skin.phone().memoryTotal(); return v > 0 ? v : 1; }
        @Override void read(Reader r) {
            super.read(r);
            max = all();
            total = r.flag("Total", false);
            if (total) value = max;
        }
        @Override double get() { return total ? swap ? skin.phone().swapTotal() : max : swap ? skin.phone().swapUsed() : skin.phone().memoryUsed(); }
    }

    static final class Disk extends Reading {
        private String drive = "";
        private boolean total, label, type;
        private Phone.Drive d;
        Disk(Skin s, String n) { super(s, n); }
        @Override void read(Reader r) {
            double keep = max;
            super.read(r);
            max = keep;
            drive = r.text("Drive", "C:");
            total = r.flag("Total", false);
            label = r.flag("Label", false);
            type = r.flag("Type", false);
            if (!started) look();
        }
        private void look() {
            d = drive.isEmpty() ? null : skin.phone().drive(Character.toUpperCase(drive.charAt(0)));
            max = d == null ? 0 : d.total;
        }
        @Override double get() { look(); return d == null ? Double.NaN : total ? d.total : d.free; }
        @Override String ownString() { return label ? substitute(d == null ? "Not assigned" : d.label) : type ? substitute(d == null ? "Removed" : "Fixed") : null; }
    }

    static final class Time extends Measure {
        private String format = "", locale = "";
        private double fixed = -1;
        private Double zone;
        private ZonedDateTime t;
        static final double SINCE_1601 = 11644473600.0;
        Time(Skin s, String n) { super(s, n); t = s.phone().now(); }
        private boolean summer;
        /** "DSTStart2026", or "DSTNextEnd". */
        private String change = "";
        @Override void read(Reader r) {
            super.read(r);
            format = r.text("Format", "");
            locale = r.text("FormatLocale", "");
            String z = r.text("TimeZone", "local"), stamp = r.text("TimeStamp", "-1"), how = r.text("TimeStampFormat", "");
            zone = z.equalsIgnoreCase("local") ? null : (Double) r.p.toDouble(z, 0);
            summer = r.flag("DaylightSavingTime", true);
            change = stamp.startsWith("DST") ? stamp : "";
            fixed = -1;
            if (!change.isEmpty()) return;
            if (how.isEmpty()) { fixed = r.p.toDouble(stamp, -1); return; }
            String l = r.text("TimeStampLocale", "C");
            try { fixed = Dates.parse(stamp, how, l.equalsIgnoreCase("C") ? Locale.US : locale(l)); }
            catch (Dates.Bad e) { skin.error(name, e.getMessage() + ": " + how + " for " + stamp); fixed = 0; }
        }
        private static Locale locale(String l) { return l.isEmpty() ? Locale.US : l.equalsIgnoreCase("local") ? Locale.getDefault() : Locale.forLanguageTag(l.replace('_', '-')); }
        /** Seconds since 1601 on the local clock, as Windows counts. */
        double stamp() { return t.toLocalDateTime().toEpochSecond(ZoneOffset.UTC) + SINCE_1601; }
        @Override void measure() {
            t = skin.phone().now();
            if (fixed >= 0) t = java.time.Instant.ofEpochSecond((long) (fixed - SINCE_1601)).atZone(ZoneOffset.UTC);
            else if (!change.isEmpty()) { java.time.ZonedDateTime d = Dates.change(t, change); if (d != null) t = d; }
            else if (zone != null) {
                boolean now = summer && t.getZone().getRules().isDaylightSavings(t.toInstant());
                t = t.withZoneSameInstant(ZoneOffset.ofTotalSeconds(Math.max(-64800, Math.min(64800, (int) (zone * 3600) + (now ? 3600 : 0)))));
            }
            value = format.isEmpty() ? stamp() : Text.number(text(), 0);
        }
        private String text() { return strftime(format.isEmpty() ? "%H:%M:%S" : format, t, locale(locale)); }
        @Override String ownString() { return substitute(text()); }
    }

    static String strftime(String f, ZonedDateTime t, Locale l) {
        if (f.equalsIgnoreCase("locale-time")) return t.format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT).withLocale(Locale.getDefault()));
        if (f.equalsIgnoreCase("locale-date")) return t.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.SHORT).withLocale(Locale.getDefault()));
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < f.length(); i++) {
            char c = f.charAt(i);
            if (c != '%' || i + 1 >= f.length()) { b.append(c); continue; }
            c = f.charAt(++i);
            boolean plain = c == '#' && i + 1 < f.length();       // %#d: no leading zero
            if (plain) c = f.charAt(++i);
            int w = t.getDayOfWeek().getValue() % 7;
            switch (c) {
                case 'a': b.append(t.getDayOfWeek().getDisplayName(TextStyle.SHORT, l)); break;
                case 'A': b.append(t.getDayOfWeek().getDisplayName(TextStyle.FULL, l)); break;
                case 'b': case 'h': b.append(t.getMonth().getDisplayName(TextStyle.SHORT, l)); break;
                case 'B': b.append(t.getMonth().getDisplayName(TextStyle.FULL, l)); break;
                case 'c': b.append(strftime(plain ? "%A, %B %d, %Y %H:%M:%S" : "%m/%d/%y %H:%M:%S", t, l)); break;
                case 'C': pad(b, t.getYear() / 100, 2, plain); break;
                case 'd': pad(b, t.getDayOfMonth(), 2, plain); break;
                case 'D': b.append(strftime("%m/%d/%y", t, l)); break;
                case 'e': b.append(String.format(Locale.US, "%2d", t.getDayOfMonth())); break;
                case 'F': b.append(strftime("%Y-%m-%d", t, l)); break;
                case 'G': b.append(t.get(IsoFields.WEEK_BASED_YEAR)); break;
                case 'H': pad(b, t.getHour(), 2, plain); break;
                case 'I': pad(b, (t.getHour() + 11) % 12 + 1, 2, plain); break;
                case 'j': pad(b, t.getDayOfYear(), 3, plain); break;
                case 'm': pad(b, t.getMonthValue(), 2, plain); break;
                case 'M': pad(b, t.getMinute(), 2, plain); break;
                case 'n': b.append('\n'); break;
                case 'p': b.append(t.getHour() < 12 ? "AM" : "PM"); break;
                case 'r': b.append(strftime("%I:%M:%S %p", t, l)); break;
                case 'R': b.append(strftime("%H:%M", t, l)); break;
                case 'S': pad(b, t.getSecond(), 2, plain); break;
                case 't': b.append('\t'); break;
                case 'T': case 'X': b.append(strftime("%H:%M:%S", t, l)); break;
                case 'u': b.append(w == 0 ? 7 : w); break;
                case 'U': pad(b, (t.getDayOfYear() + 6 - w) / 7, 2, plain); break;
                case 'V': pad(b, t.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR), 2, plain); break;
                case 'w': b.append(w); break;
                case 'W': pad(b, (t.getDayOfYear() + 6 - (w + 6) % 7) / 7, 2, plain); break;
                case 'x': b.append(strftime(plain ? "%A, %B %d, %Y" : "%m/%d/%y", t, l)); break;
                case 'y': pad(b, t.getYear() % 100, 2, plain); break;
                case 'Y': pad(b, t.getYear(), 4, plain); break;
                case 'z': b.append(t.getOffset().getId().equals("Z") ? "+0000" : t.getOffset().getId().replace(":", "").substring(0, 5)); break;
                case 'Z': b.append(t.getZone().getDisplayName(TextStyle.FULL, l)); break;
                case '%': b.append('%'); break;
                default: return "";      // Windows refuses the whole format
            }
        }
        return b.toString();
    }

    private static void pad(StringBuilder b, int v, int digits, boolean plain) { b.append(plain ? Integer.toString(v) : String.format(Locale.US, "%0" + digits + "d", v)); }

    static final class Uptime extends Measure {
        private String format = "";
        private boolean addDays;
        private double fixed = -1;
        Uptime(Skin s, String n) { super(s, n); }
        @Override void read(Reader r) {
            super.read(r);
            format = r.text("Format", "%4!i!d %3!i!:%2!02i!");
            addDays = !format.contains("%4") && r.flag("AddDaysToHours", true);
            fixed = r.text("SecondsValue", "").isEmpty() ? -1 : Math.abs(r.number("SecondsValue", 0));
        }
        @Override void measure() { value = fixed >= 0 ? fixed : Math.floor(skin.phone().uptimeSeconds()); }
        @Override String ownString() {
            long v = (long) value;
            long[] t = {v % 60, v / 60 % 60, addDays ? v / 3600 : v / 3600 % 24, v / 86400};
            return substitute(message(format, t));
        }
    }

    /** Windows' FormatMessage for numbers: %3!02i! is the third one, padded with zeros to two digits. */
    static String message(String f, long[] args) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < f.length(); i++) {
            char c = f.charAt(i);
            if (c != '%' || i + 1 >= f.length()) { b.append(c); continue; }
            char d = f.charAt(++i);
            if (d < '1' || d > '9') { if (d == 'n') b.append('\n'); else if (d != '0') b.append(d); else break; continue; }
            long v = d - '1' < args.length ? args[d - '1'] : 0;
            String spec = "";
            if (i + 1 < f.length() && f.charAt(i + 1) == '!') {
                int end = f.indexOf('!', i + 2);
                if (end > 0) { spec = f.substring(i + 2, end); i = end; }
            }
            String digits = spec.replaceAll("[^0-9]", "");
            if (digits.isEmpty()) b.append(v);
            else {
                int w = Math.min(40, Text.whole(digits, 1));
                b.append(String.format(Locale.US, (digits.startsWith("0") ? "%0" : "%") + Math.max(1, w) + "d", v));
            }
        }
        return b.toString();
    }

    static final class SysInfo extends Reading {
        static final String KNOWN = " computer_name host_name user_name os_version os_product_name os_bits pagesize num_monitors screen_size work_area screen_width screen_height work_area_left work_area_top work_area_width work_area_height "
                + "virtual_screen_left virtual_screen_top virtual_screen_width virtual_screen_height dns_server internet_connectivity internet_connectivity_v4 internet_connectivity_v6 lan_connectivity lan_connectivity_v4 lan_connectivity_v6 "
                + "adapter_description adapter_alias adapter_type adapter_state adapter_status adapter_transmit_speed adapter_receive_speed net_mask ip_address gateway_address gateway_address_v4 gateway_address_v6 "
                + "timezone_isdst timezone_bias timezone_standard_bias timezone_standard_name timezone_daylight_bias timezone_daylight_name user_logontime last_sleep_time last_wake_time domain_name domain_workgroup domainworkgroup ";
        private String type = "", text;
        SysInfo(Skin s, String n) { super(s, n); }
        @Override void read(Reader r) { super.read(r); type = Text.low(r.text("SysInfoType", "")).trim(); }
        @Override double get() {
            text = null;
            int w = skin.host.screenWidth(skin), h = skin.host.screenHeight(skin);
            switch (type) {
                case "computer_name": case "host_name": text = skin.phone().deviceName(); return 0;
                case "user_name": text = skin.phone().userName(); return 0;
                case "os_version": text = skin.phone().osVersion(); return 0;
                case "screen_size": case "work_area": text = w + " x " + h; return 0;
                case "screen_width": case "work_area_width": case "virtual_screen_width": return w;
                case "screen_height": case "work_area_height": case "virtual_screen_height": return h;
                case "work_area_left": case "work_area_top": case "virtual_screen_left": case "virtual_screen_top": return 0;
                case "num_monitors": return 1;
            }
            if (type.startsWith("domain")) { text = ""; return 0; }       // a phone is in none
            if (type.startsWith("last_")) {
                long at = skin.phone().screen(type.equals("last_wake_time"));
                if (at <= 0) return Double.NaN;
                return java.time.Instant.ofEpochMilli(at).atZone(skin.phone().now().getZone()).toLocalDateTime().toEpochSecond(ZoneOffset.UTC) + Time.SINCE_1601;
            }
            if (type.startsWith("timezone_") || type.equals("user_logontime")) {
                ZonedDateTime t = skin.phone().now();
                java.time.zone.ZoneRules r = t.getZone().getRules();
                java.util.TimeZone z = java.util.TimeZone.getTimeZone(t.getZone());
                switch (type) {
                    case "timezone_isdst": return r.nextTransition(t.toInstant()) == null ? -1 : r.isDaylightSavings(t.toInstant()) ? 1 : 0;
                    case "timezone_bias": return -r.getStandardOffset(t.toInstant()).getTotalSeconds() / 60.0;
                    case "timezone_standard_bias": return 0;
                    case "timezone_daylight_bias": return -60;
                    case "timezone_standard_name": text = z.getDisplayName(false, java.util.TimeZone.LONG, Locale.getDefault()); return 0;
                    case "timezone_daylight_name": text = z.getDisplayName(true, java.util.TimeZone.LONG, Locale.getDefault()); return 0;
                    default: return Math.floor(t.toInstant().getEpochSecond() - skin.phone().uptimeSeconds() + Time.SINCE_1601);
                }
            }
            Object o = KNOWN.contains(" " + type + " ") ? skin.phone().about(type) : null;
            if (o instanceof Double) return (Double) o;
            text = (String) o;
            return o == null ? Double.NaN : 0;
        }
        @Override String ownString() { return text == null ? null : substitute(text); }
    }

    static final class Calc extends Measure {
        private static final Random RANDOM = new Random();
        private String formula = "";
        private int low, high;
        private boolean randomEach, bad;
        private double randomValue;
        Calc(Skin s, String n) { super(s, n); }
        @Override void read(Reader r) {
            super.read(r);
            String f = r.text("Formula", "");
            low = r.whole("LowBound", 0);
            high = r.whole("HighBound", 100);
            randomEach = r.flag("UpdateRandom", false);
            unique = r.flag("UniqueRandom", false);
            if (!f.equals(formula) || !started) randomValue = random();
            formula = f;
        }
        private final java.util.ArrayList<Integer> left = new java.util.ArrayList<>();
        private int[] range = {0, 0};
        private boolean unique;
        private double random() {
            if (high <= low) return low;
            if (!unique || high - (long) low > 100_000) return low + (double) (long) (RANDOM.nextDouble() * (high - (double) low + 1));
            // each number comes once before any comes again
            if (left.isEmpty() || range[0] != low || range[1] != high) { left.clear(); for (int i = low; i <= high; i++) left.add(i); java.util.Collections.shuffle(left, RANDOM); range = new int[]{low, high}; }
            return left.remove(left.size() - 1);
        }
        @Override void measure() {
            try {
                value = Formula.eval(formula, n -> {
                    if (n.equalsIgnoreCase("counter")) return (double) skin.updates;
                    if (n.equalsIgnoreCase("random")) return randomEach ? random() : randomValue;
                    return skin.parser.nameInFormula(n);
                });
                known = true;
                bad = false;
            } catch (Formula.Bad e) {
                // a formula over something the phone doesn't tell has no value either
                if (formula.contains(NO_DATA) || skin.parser.notTold(formula)) { known = false; value = 0; }
                else if (!bad) skin.error(name, "Calc: " + e.getMessage() + ": " + formula);
                bad = true;
            }
        }
    }

    static final class Str extends Measure {
        private String text = "";
        Str(Skin s, String n) { super(s, n); }
        @Override void read(Reader r) { super.read(r); text = r.text("String", ""); }
        @Override void measure() { value = Text.number(text, 0); }
        @Override String ownString() { return substitute(text); }
    }

    static final class Net extends Reading {
        private final String type;
        private boolean bits, all;
        Net(Skin s, String n, String type) { super(s, n); this.type = type; }
        @Override void read(Reader r) {
            double keep = max;
            super.read(r);
            bits = r.flag("UseBits", false);
            all = r.flag("Cumulative", false);
            double m = r.number("MaxValue", r.number(type.equals("netin") ? "NetInSpeed" : type.equals("netout") ? "NetOutSpeed" : "NetTotalSpeed", -1));
            if (m > 0) { max = m / (bits ? 1 : 8); logMax = false; }
            else { max = logMax ? keep : 1; logMax = true; }
        }
        @Override double get() {
            Phone p = skin.phone();
            double in = all ? p.netAll(false) : p.netIn(), out = all ? p.netAll(true) : p.netOut(), v = type.equals("netin") ? in : type.equals("netout") ? out : in + out;
            return bits ? v * 8 : v;
        }
    }

    static final class Wifi extends Reading {
        private String type = "";
        private String name, text;
        Wifi(Skin s, String n) { super(s, n); }
        @Override void read(Reader r) {
            super.read(r);
            type = Text.low(r.text("WifiInfoType", ""));
            max = type.equals("quality") ? 100 : max;
        }
        @Override double get() {
            if (type.equals("quality")) return skin.phone().wifiQuality();
            if (type.equals("ssid")) { name = skin.phone().wifiName(); return 0; }
            Object o = skin.phone().about("wifi_" + type);
            text = o instanceof String ? (String) o : null;
            return o == null ? Double.NaN : o instanceof Double ? (Double) o : 0;
        }
        @Override String ownString() { return type.equals("ssid") ? substitute(name == null ? "No Wi-Fi" : name.isEmpty() ? "Wi-Fi" : name) : text == null ? null : substitute(text); }
    }

    /** Windows performance counters. The ones with a match on the phone are answered, the others have no data. */
    static final class Usage extends Reading {
        String category = "", counter = "", instance = "";
        /** PerfMon is the older plugin with other names for the same. */
        private final boolean perf;
        private boolean percent;
        private String text = "";
        private int index;
        Usage(Skin s, String n, boolean perf) { super(s, n); this.perf = perf; }
        void names(Reader r) {
            String alias = perf ? "" : Text.low(r.text("Alias", "")).trim(), c = r.text(perf ? "PerfMonObject" : "Category", "").trim(), k = r.text(perf ? "PerfMonCounter" : "Counter", "").trim();
            boolean cpu = alias.equals("cpu"), ram = alias.startsWith("ram");
            category = Text.low(!c.isEmpty() ? c : cpu || ram || alias.startsWith("io") ? "process" : alias.startsWith("net") ? "network interface" : "");
            counter = Text.low(!k.isEmpty() ? k : cpu ? "% processor time" : ram ? "working set" : alias.equals("netdown") ? "bytes received/sec" : alias.equals("netup") ? "bytes sent/sec" : alias);
            instance = r.text(perf ? "PerfMonInstance" : "Name", "");
            text = Text.low(r.text("Index", "0")).trim();
            index = Text.whole(text, 0);
            percent = r.flag("Percent", cpu);
        }
        /** Whether it is about everything that runs together. Android tells apps nothing about each other. */
        boolean all() { return instance.isEmpty() ? index == 0 : Text.low(instance).matches("_?total|sum"); }
        @Override void read(Reader r) {
            double keep = max;
            super.read(r);
            names(r);
            r.text("MaxValue", "");
            if (r.defined) logMax = false;
            else if (percent || counter.startsWith("%")) { max = 100; logMax = false; }
            else { max = logMax ? keep : 1; logMax = true; }
        }
        @Override double get() {
            Phone p = skin.phone();
            estimated = false;
            switch (category) {
                case "process":
                    if (!all()) break;
                    if (counter.equals("% processor time")) { estimated = p.cpuEstimated(); return p.cpu(); }
                    if (counter.startsWith("working set")) return percent ? 100 * p.memoryUsed() / p.memoryTotal() : p.memoryUsed();
                    break;
                case "memory":
                    double free = p.memoryTotal() - p.memoryUsed();
                    if (counter.equals("available bytes")) return free;
                    if (counter.equals("available kbytes")) return free / 1024;
                    if (counter.equals("available mbytes")) return free / 1048576;
                    if (counter.startsWith("% committed")) return 100 * p.memoryUsed() / p.memoryTotal();
                    break;
                case "paging file": return p.swapTotal() > 0 ? 100 * p.swapUsed() / p.swapTotal() : 0;
                case "system": return counter.equals("system up time") ? Math.floor(p.uptimeSeconds()) : Double.NaN;
                case "network interface": case "network adapter":
                    if (counter.equals("bytes received/sec")) return p.netIn();
                    if (counter.equals("bytes sent/sec")) return p.netOut();
                    if (counter.equals("bytes total/sec")) return p.netIn() + p.netOut();
                    break;
                case "processor information": case "processor":
                    if (counter.equals("processor frequency")) return p.cpuMhz();
                    if (counter.equals("% processor time") || counter.equals("% processor utility")) { estimated = p.cpuEstimated(); return p.cpu(); }
                    break;
                case "logicaldisk": case "physicaldisk":
                    char letter = instance.isEmpty() ? 'C' : Character.toUpperCase(instance.charAt(0));
                    if (counter.equals("disk read bytes/sec")) return p.diskRate(letter, false);
                    if (counter.equals("disk write bytes/sec")) return p.diskRate(letter, true);
                    if (counter.equals("disk bytes/sec")) return p.diskRate(letter, false) + p.diskRate(letter, true);
            }
            return Double.NaN;
        }
    }

    /** AdvancedCPU for all programs together, in its own unit: ten million are 100%. */
    static final class AllCpu extends Reading {
        private boolean all;
        AllCpu(Skin s, String n) { super(s, n); max = 1e7; }
        @Override void read(Reader r) { super.read(r); all = r.whole("TopProcess", 0) == 0 && r.text("CPUInclude", "").isEmpty(); }
        @Override double get() { estimated = skin.phone().cpuEstimated(); return all ? skin.phone().cpu() * 1e5 : Double.NaN; }
    }

    static final class Power extends Reading {
        private String state = "";
        Power(Skin s, String n) { super(s, n); }
        @Override void read(Reader r) {
            super.read(r);
            state = Text.low(r.text("PowerState", ""));
            max = state.equals("percent") ? 100 : state.equals("status") ? 4 : state.equals("status2") ? 255 : state.equals("acline") ? 1 : max;
        }
        @Override double get() {
            Phone p = skin.phone();
            double percent = p.batteryPercent();
            switch (state) {
                case "acline": return p.pluggedIn() ? 1 : 0;
                case "percent": return percent;
                // Windows calls it critical from 5% and low from 33%
                case "status": return !p.hasBattery() ? 0 : p.charging() ? 1 : percent < 5 ? 2 : percent < 33 ? 3 : 4;
                case "status2": return !p.hasBattery() ? 128 : (p.charging() ? 8 : 0) | (percent < 5 ? 4 : percent < 33 ? 2 : percent > 66 ? 1 : 0);
                case "mhz": return p.cpuMhz();
                case "hz": return p.cpuMhz() * 1e6;
            }
            return Double.NaN;
        }
    }

    static final class Audio extends Reading {
        Audio(Skin s, String n) { super(s, n); max = 100; }
        @Override double get() { return skin.phone().muted() ? -1 : skin.phone().volume(); }
        @Override String ownString() { return substitute(skin.phone().audioDevice()); }
        @Override void command(String c) {
            Phone p = skin.phone();
            String[] w = c.trim().split("\\s+", 2);
            int v = w.length > 1 ? Text.whole(w[1], 0) : 0;
            switch (Text.low(w[0])) {
                case "setvolume": p.setMuted(false); p.setVolume(v); break;
                case "changevolume": p.setMuted(false); p.setVolume(p.volume() + v); break;
                case "togglemute": p.setMuted(!p.muted()); break;
                case "mute": p.setMuted(true); break;
                case "unmute": p.setMuted(false); break;
                default: skin.warning(name, "!CommandMeasure: Unknown command: " + c);
            }
        }
    }

    /** The Backlight plugin by its commands: ChangeBacklight +/-n and SetBacklight n. */
    static final class Backlight extends Reading {
        Backlight(Skin s, String n) { super(s, n); max = 100; }
        @Override double get() { return skin.phone().backlight(); }
        @Override void command(String c) {
            Phone p = skin.phone();
            String[] w = c.trim().split("\\s+", 2);
            int v = w.length > 1 ? Text.whole(w[1], 0) : 0;
            if (w[0].equalsIgnoreCase("ChangeBacklight")) p.setBacklight(p.backlight() + v);
            else if (w[0].equalsIgnoreCase("SetBacklight")) p.setBacklight(v);
            else skin.warning(name, "!CommandMeasure: Unknown command: " + c);
        }
    }
}
