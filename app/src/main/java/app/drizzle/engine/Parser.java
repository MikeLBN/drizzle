// Drizzle, GPL v2. Follows Rainmeter's ConfigParser (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A skin's options: the ini file with its includes, and the variables in them. */
public final class Parser {
    public final Skin skin;
    /** Sections in the order Rainmeter creates and draws them. */
    public final List<String> sections = new ArrayList<>();
    private final Map<String, Map<String, String>> values = new HashMap<>();
    private final Map<String, String> variables = new HashMap<>();
    private final Set<String> found = new HashSet<>();
    private final List<String> listed = new ArrayList<>();
    private int insertAt;
    /** Which file each option counts from, by section and key, for who wants to know. */
    Map<String, File> from;
    /** Name, author, version, license and information, as the skin's author wrote them. */
    final Map<String, String> metadata = new HashMap<>();
    String currentPath = "";

    Parser(Skin skin) { this.skin = skin; }

    void load(String file) throws IOException {
        currentPath = Files.folder(file);
        insertAt = 0;
        readFile(file, 0);
        readVariables();
        leaveOut();
    }

    // ---- DrizzleIgnore

    /** Sections that aren't for Drizzle, by the option DrizzleIgnore in [Rainmeter]: the skin runs as if they weren't there. */
    final Set<String> ignored = new HashSet<>();
    private static final Set<String> VITAL = Set.of("rainmeter", "variables", "metadata");

    /** "One | Two", as in Group and MeterStyle. Commas do as well, and brackets around a name. */
    private List<String> wanted() {
        List<String> l = new ArrayList<>();
        String s = get("Rainmeter", "DrizzleIgnore");
        if (s == null) return l;
        s = replaceVariables(s, null, true);
        for (String n : s.split(s.indexOf('|') >= 0 ? "\\|" : ",")) {
            n = n.trim();
            if (n.startsWith("[") && n.endsWith("]")) n = n.substring(1, n.length() - 1).trim();
            if (!n.isEmpty()) l.add(n);
        }
        return l;
    }

    private void leaveOut() {
        List<String> out = new ArrayList<>(), no = new ArrayList<>(), vital = new ArrayList<>();
        for (String n : wanted()) {
            if (VITAL.contains(Text.low(n))) { vital.add(n); continue; }
            ignored.add(Text.low(n));
            values.remove(Text.low(n));
            (sections.removeIf(n::equalsIgnoreCase) ? out : no).add(n);
        }
        if (!out.isEmpty()) skin.notice(null, "DrizzleIgnore: left out " + String.join(", ", out));
        if (!no.isEmpty()) skin.notice(null, "DrizzleIgnore: there is no section " + String.join(", ", no));
        if (!vital.isEmpty()) skin.notice(null, "DrizzleIgnore: a skin needs " + String.join(", ", vital));
    }

    /** Whether a message is only about something that was left out on purpose. */
    boolean aboutIgnored(String message) {
        String m = Text.low(message);
        for (String n : ignored) for (int i = m.indexOf(n); i >= 0; i = m.indexOf(n, i + 1))
            if ((i == 0 || !Character.isLetterOrDigit(m.charAt(i - 1))) && (i + n.length() == m.length() || !Character.isLetterOrDigit(m.charAt(i + n.length())))) return true;
        return false;
    }

    private void readVariables() {
        Reader r = new Reader(this, "Variables", null, false);
        for (String v : listed) variables.put(Text.low(v), r.text(v, "", false));
    }

    // ---- files

    private void readFile(String path, int depth) throws IOException {
        if (depth > 100) throw new IOException("The @Include lines go around in a circle");
        File f = skin.files.find(path);
        if (f == null || !f.isFile()) {
            if (depth == 0) throw new IOException("Can't find " + path);
            skin.error(null, "Unable to read file: " + path);
            return;
        }
        skin.debug(null, "Reading file: " + path);
        if (depth > 0) skin.includes.add(f);
        String text = Ini.decode(Ini.bytes(f)).text;

        // All sections are known before any option is read, and an @Include is an option. That puts an
        // included file's sections between the one that holds the @Include and the next one.
        List<String> own = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Ini.parse(text, new Ini.Visitor() {
            @Override public void section(String name) {
                if (name.isEmpty() || !seen.add(Text.low(name))) return;
                own.add(name);
                if (found.add(Text.low(name))) sections.add(insertAt++, name);
            }
            @Override public void option(String key, String value) {}
        });

        Set<String> again = new HashSet<>(), options = new HashSet<>();
        String[] now = {null};
        boolean[] move = {true};
        int[] index = {-1};
        IOException[] error = {null};
        Ini.parse(text, new Ini.Visitor() {
            @Override public void section(String name) {
                now[0] = null;
                options.clear();
                if (name.isEmpty() || !again.add(Text.low(name))) return;     // only the first of two equal sections counts
                now[0] = name;
                index[0]++;
                move[0] = true;
            }

            @Override public void option(String key, String value) {
                if (now[0] == null || key.isEmpty() || error[0] != null || !options.add(Text.low(key))) return;
                if (Text.starts(key, 0, "@include")) {
                    if (value.isEmpty()) return;
                    readVariables();
                    if (!VITAL.contains(Text.low(now[0])) && wanted().stream().anyMatch(now[0]::equalsIgnoreCase)) return;
                    String inc = replaceVariables(value, null, true);
                    if (!Files.absolute(inc)) inc = Files.folder(path) + inc;
                    if (move[0]) {
                        move[0] = false;
                        insertAt = sections.size();
                        if (index[0] + 1 < own.size())
                            for (int i = 0; i < sections.size(); i++) if (sections.get(i).equalsIgnoreCase(now[0])) { insertAt = i + 1; break; }
                    }
                    // the next @Include goes on where this one was, whatever the included file added elsewhere
                    String next = insertAt < sections.size() ? sections.get(insertAt) : null;
                    try { readFile(inc, depth + 1); } catch (IOException e) { error[0] = e; }
                    insertAt = next == null ? sections.size() : sections.indexOf(next);
                    return;
                }
                if (now[0].equalsIgnoreCase("Metadata")) { if (depth == 0) metadata.put(Text.low(key), value); return; }
                set(now[0], key, value);
                if (from != null) from.put(Text.low(now[0]) + "\n" + Text.low(key), f);
                if (spelled != null) spelled.put(Text.low(now[0]) + "\n" + Text.low(key), key);
                if (now[0].equalsIgnoreCase("Variables")) listed.add(key);
            }
        });
        if (error[0] != null) throw error[0];
    }

    // ---- values

    String get(String section, String key) {
        Map<String, String> m = values.get(Text.low(section));
        return m == null ? null : m.get(Text.low(key));
    }

    /** In debug mode: which options were asked for, and how the skin spells them. */
    private Set<String> used;
    private Map<String, String> spelled;
    void watchOptions() { used = new HashSet<>(); spelled = new java.util.LinkedHashMap<>(); }
    void use(String section, String key) { if (used != null) used.add(Text.low(section) + "\n" + Text.low(key)); }

    /** The options of a section nobody asked for. */
    List<String> unused(String section) {
        List<String> out = new ArrayList<>();
        String s = Text.low(section) + "\n";
        for (Map.Entry<String, String> e : spelled.entrySet()) if (e.getKey().startsWith(s) && !used.contains(e.getKey())) out.add(e.getValue());
        return out;
    }

    /** All variables of the skin by the names it gives them, sorted. */
    java.util.TreeMap<String, String> variables() {
        java.util.TreeMap<String, String> m = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String v : listed) m.put(v, variables.get(Text.low(v)));
        for (Map.Entry<String, String> e : variables.entrySet()) m.putIfAbsent(e.getKey(), e.getValue());
        return m;
    }

    void set(String section, String key, String value) {
        values.computeIfAbsent(Text.low(section), k -> new HashMap<>()).put(Text.low(key), value);
    }

    void remove(String section, String key) {
        Map<String, String> m = values.get(Text.low(section));
        if (m != null) m.remove(Text.low(key));
    }

    // ---- variables

    void setVariable(String name, String value) { if (!variables.containsKey(Text.low(name))) listed.add(name); variables.put(Text.low(name), value); }

    public String variable(String name) { return variables.get(Text.low(name)); }

    private String builtIn(String name, Section at) {
        switch (Text.low(name)) {
            case "@": return skin.resources();
            case "currentpath": return currentPath;
            case "currentfile": return skin.file;
            case "currentconfig": return skin.config;
            case "currentsection": return at == null ? "" : at.name;
            case "rootconfig": return skin.root();
            case "rootconfigpath": return Files.ROOT + skin.root() + "\\";
            case "skinspath": return Files.ROOT;
            case "settingspath": case "programpath": case "pluginspath": case "addonspath": return "S:\\";
            case "programdrive": return "S:";
            case "configeditor": return "edit";
            case "crlf": return "\n";
            case "currentconfigx": return Integer.toString(skin.x);
            case "currentconfigy": return Integer.toString(skin.y);
            case "currentconfigwidth": return Integer.toString(skin.width);
            case "currentconfigheight": return Integer.toString(skin.height);
            case "currentconfigzpos": return "0";
        }
        String n = Text.low(name);
        int cut = n.indexOf('@', 1);
        if (cut > 0) n = n.substring(0, cut);
        if (n.startsWith("p")) n = n.substring(1);
        if (n.startsWith("v")) n = n.substring(1);
        if (n.startsWith("workarea")) n = n.substring(8);
        else if (n.startsWith("screenarea")) n = n.substring(10);
        else return null;
        switch (n) {
            case "x": case "y": return "0";
            case "width": return Integer.toString(skin.screenWide());
            case "height": return Integer.toString(skin.screenHigh());
        }
        return null;
    }

    /** Windows' own variables, like %USERPROFILE%. The user's folder is the phone's storage, with Pictures, Music and so on in it. */
    String environment(String s) {
        for (int i = s.indexOf('%'), end; i >= 0 && (end = s.indexOf('%', i + 1)) > 0; ) {
            String v = end - i < 3 ? null : fromWindows(Text.low(s.substring(i + 1, end)));
            if (v == null) { i = end; continue; }
            s = s.substring(0, i) + v + s.substring(end + 1);
            i = s.indexOf('%', i + v.length());
        }
        return s;
    }
    private String fromWindows(String name) {
        switch (name) {
            case "userprofile": case "public": case "homedrive": case "systemdrive": case "onedrive": return "C:";
            case "homepath": return "\\";
            case "username": return skin.phone().userName();
            case "computername": case "userdomain": return skin.phone().deviceName();
            case "temp": case "tmp": return "S:\\Cache";
            case "appdata": return "C:\\AppData\\Roaming";
            case "localappdata": return "C:\\AppData\\Local";
            case "programdata": case "allusersprofile": return "C:\\ProgramData";
            case "windir": case "systemroot": return "C:\\Windows";
            case "programfiles": case "programw6432": return "C:\\Program Files";
            case "programfiles(x86)": return "C:\\Program Files (x86)";
            case "number_of_processors": return Integer.toString(Runtime.getRuntime().availableProcessors());
            case "os": return "Android";
        }
        return null;
    }

    private String lookUp(String name, Section at) {
        String v = builtIn(name, at);
        return v != null ? v : variables.get(Text.low(name));
    }

    /** #Name#, and [#Name] when newStyle. #*Name*# stands for the text #Name#. */
    String replaceVariables(String s, Section at, boolean newStyle) {
        if (newStyle && s.indexOf('[') >= 0) s = nested(s, at, true, 0);
        StringBuilder b = new StringBuilder(s);
        int start = 0;
        while ((start = b.indexOf("#", start)) >= 0) {
            int end = b.indexOf("#", start + 1);
            if (end < 0) break;
            if (end - start > 3 && b.charAt(start + 1) == '*' && b.charAt(end - 1) == '*') {
                b.deleteCharAt(end - 1).deleteCharAt(start + 1);
                start = end - 1;
                continue;
            }
            String v = lookUp(b.substring(start + 1, end), at);
            if (v != null) {
                b.replace(start, end + 1, v);
                start += v.length();
            } else start = end;
        }
        return b.toString();
    }

    /** [Measure], [Measure:selector], [Meter:X], and the nesting forms [&Measure], [#Var], [\8364]. */
    String replaceMeasures(String s, Section at) {
        if (s.indexOf('[') < 0) return s;
        StringBuilder b = new StringBuilder(nested(s, at, false, 0));
        int start = 0;
        while ((start = b.indexOf("[", start)) >= 0) {
            int si = start + 1, end = b.indexOf("]", si);
            if (end < 0) break;
            int next = b.indexOf("[", si);
            if (next >= 0 && next < end) { start = next; continue; }
            if (end - si > 2 && b.charAt(si) == '*' && b.charAt(end - 1) == '*') {
                b.deleteCharAt(end - 1).deleteCharAt(si);
                start = end - 1;
                continue;
            }
            String v = measureOrSelector(b.substring(si, end));
            if (v != null) {
                b.replace(start, end + 1, v);
                start += v.length();
            } else start = end;
        }
        return b.toString();
    }

    private String measureOrSelector(String name) {
        Measure m = skin.measure(name);
        if (m != null) return m.string(Measure.NO_SCALE, 1, -1, false);
        String v = selector(name);
        return v != null ? v : aboutSkin(Text.low(name));
    }

    /** [SkinX], [DisplayWorkAreaW] and their like. A phone has one screen, and all of it is for skins. */
    private String aboutSkin(String n) {
        if (n.startsWith("skin")) {
            switch (n.substring(4).replaceFirst("^(physical|zoomed)", "")) {
                case "x": return Integer.toString(skin.x);
                case "y": return Integer.toString(skin.y);
                case "w": return Integer.toString(skin.width);
                case "h": return Integer.toString(skin.height);
                case "zpos": return "0";
                case "dpifactor": case "zoomfactor": return "1";
                case "visible": return skin.hidden ? "0" : "1";
            }
        } else if (n.startsWith("display")) {
            switch (n.substring(7).replaceFirst("^\\d+", "").replaceFirst("^(device)?(virtualscreen|workarea)?(physical)?", "")) {
                case "count": case "number": case "dpifactor": return "1";
                case "name": return skin.phone().deviceName();
                case "x": case "y": return "0";
                case "w": return Integer.toString(skin.screenWide());
                case "h": return Integer.toString(skin.screenHigh());
            }
        }
        return null;
    }

    private String nested(String s, Section at, boolean hashOnly, int depth) {
        if (depth > 10) return s;
        StringBuilder b = new StringBuilder(s);
        int end = 0;
        while ((end = b.indexOf("]", end)) >= 0) {
            int start = end;
            while (start > 0 && (start = b.lastIndexOf("[", start - 1)) >= 0) {
                int si = start + 2, ei = end - 1;
                if (si < ei && b.charAt(si) == '*' && b.charAt(ei) == '*' && "&#$\\%".indexOf(b.charAt(start + 1)) >= 0) {
                    b.deleteCharAt(ei).deleteCharAt(si);
                    break;
                }
                si = start + 1;
                if (si >= end) break;
                char key = b.charAt(si);
                String name = b.substring(si + 1, end), v = null;
                if (name.isEmpty()) break;
                if (key == '#') v = lookUp(name, at);
                else if (key == '&' && !hashOnly) v = measureOrSelector(name);
                else if (key == '\\') v = character(name);
                else if (key == '$' && !hashOnly) v = typed(name, at);
                else if (key != '$') continue;
                if (v != null) {
                    if (key != '\\') v = nested(v, at, hashOnly, depth + 1);
                    b.replace(start, end + 1, v);
                    end = start + v.length() - 1;
                }
                break;
            }
            end++;
        }
        return b.toString();
    }

    /** Only the forms that name their kind, like [&Measure]. */
    String nestedOnly(String s, Section at) { return nested(s, at, false, 0); }

    /** [$Input] in an action of the field that was typed into. */
    private static String typed(String name, Section at) {
        if (!(at instanceof Input.TextEdit) || !Text.starts(name, 0, "Input")) return null;
        String rest = name.substring(5);
        if (rest.isEmpty()) return ((Input.TextEdit) at).input(0);
        return Text.starts(rest, 0, ":Match") ? ((Input.TextEdit) at).input(Math.max(0, Text.whole(rest.substring(6), 0))) : null;
    }

    private static String character(String code) {
        try {
            int c = code.charAt(0) == 'x' || code.charAt(0) == 'X' ? Integer.parseInt(code.substring(1), 16) : Integer.parseInt(code);
            return c > 0 && c < 0xFFFE ? String.valueOf((char) c) : null;
        } catch (NumberFormatException e) { return null; }
    }

    /** [Measure:%, 0], [Measure:/1024, 2], [Measure:MaxValue], [Meter:X] and so on. */
    private String selector(String s) {
        int paren = s.indexOf('(');
        int colon = (paren < 0 ? s : s.substring(0, paren)).lastIndexOf(':');
        if (colon <= 0) return null;
        String name = s.substring(0, colon), sel = s.substring(colon + 1);
        boolean word = !sel.isEmpty() && Character.isLetter(sel.charAt(0));
        int kind = 0;      // 0 value, 1 percent, 2 max, 3 min
        if (word) {
            Meter t = skin.meter(name);
            if (t != null) {
                switch (Text.low(sel)) {
                    case "x": return Integer.toString(t.x(false));
                    case "y": return Integer.toString(t.y(false));
                    case "w": return Integer.toString(t.w);
                    case "h": return Integer.toString(t.h);
                    case "xw": return Integer.toString(t.x(false) + t.w);
                    case "yh": return Integer.toString(t.y(false) + t.h);
                }
                return null;
            }
            Measure m = skin.measure(name);
            if (m == null) return null;
            String str = m.ownString();
            switch (Text.low(sel)) {
                case "maxvalue": kind = 2; break;
                case "minvalue": kind = 3; break;
                case "escaperegexp": return (str == null ? "" : str).replaceAll("([\\\\^$|()\\[{.*+?])", "\\\\$1");
                case "encodeurl": return android.net.Uri.encode(str == null ? "" : str);
                case "timestamp": return m instanceof Measures.Time ? Text.fixed(((Measures.Time) m).stamp(), 0) : null;
                default: return null;
            }
        } else {
            int c2 = name.lastIndexOf(':');
            if (c2 > 0) {
                String k = name.substring(c2 + 1);
                if (k.equalsIgnoreCase("MaxValue")) { kind = 2; name = name.substring(0, c2); }
                else if (k.equalsIgnoreCase("MinValue")) { kind = 3; name = name.substring(0, c2); }
            }
        }
        Measure m = skin.measure(name);
        if (m == null) return null;
        int scale = 1, comma = sel.indexOf(',');
        String rest = sel;
        if (word) { rest = ""; comma = -1; }
        else if (sel.startsWith("%")) { if (kind != 0) return null; kind = 1; }
        else if (sel.startsWith("/")) { scale = Text.whole(sel.substring(1), 0); if (scale == 0) return null; }
        else if (comma >= 0) return null;
        if (!m.known) return Measure.NO_DATA;
        double v = kind == 1 ? m.relative() * 100 : (kind == 2 ? m.max : kind == 3 ? m.min : m.value()) / scale;
        String digits = comma >= 0 ? rest.substring(comma + 1).trim() : rest.startsWith("%") || rest.startsWith("/") ? "" : rest.trim();
        String out = digits.isEmpty() ? Text.dropZeros(Text.fixed(v, 10)) : Text.fixed(v, Math.min(32, Math.max(0, Text.whole(digits, 0))));
        return m.estimated && kind < 2 ? Measure.ABOUT + out : out;
    }

    // ---- numbers

    /** Names a formula in an option may use. */
    Double nameInFormula(String name) {
        Measure m = skin.measure(name);
        return m == null || !m.known ? null : m.value();
    }

    /** Whether a condition is about a measure the phone gives no value for right now, which is no mistake in the skin. */
    boolean notTold(String test) {
        for (String w : test.split("[^\\p{L}\\p{N}_]+")) { Measure m = w.isEmpty() ? null : skin.measure(w); if (m != null && !m.known) return true; }
        return false;
    }

    /** The same in the options of meters, where nothing to tell counts as 0, so that they draw something. */
    private Double nameInOption(String name) {
        Measure m = skin.measure(name);
        return name.equals(Measure.NO_DATA) || m != null && !m.known ? Double.valueOf(0) : nameInFormula(name);
    }

    /** A formula in brackets, or null when it isn't one. */
    Double formula(String s) {
        if (s.isEmpty() || s.charAt(0) != '(') return null;
        try { return Formula.checked(s, this::nameInOption); } catch (Formula.Bad e) { skin.error(null, "Formula: " + e.getMessage() + ": " + s); return null; }
    }

    double toDouble(String s, double def) {
        s = s.trim();
        if (s.startsWith("(")) { Double v = formula(s); return v == null ? def : v; }
        return Text.number(s, def);
    }

    int toInt(String s, int def) {
        s = s.trim();
        if (s.startsWith("(")) { Double v = formula(s); return v == null ? def : (int) (double) v; }
        return Text.whole(s, def);
    }

    /** Splits at a character that isn't inside brackets. */
    static List<String> split(String s, char at) {
        List<String> out = new ArrayList<>();
        int depth = 0, from = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '(') depth++;
            else if (c == ')') depth--;
            else if (c == at && depth <= 0) { out.add(s.substring(from, i).trim()); from = i + 1; }
        }
        out.add(s.substring(from).trim());
        return out;
    }

    /** "R,G,B[,A]" with formulas, or RRGGBB[AA]. */
    int toColor(String s) {
        int[] c = {255, 255, 255, 255};
        if (s.indexOf(',') >= 0) {
            List<String> parts = split(s, ',');
            for (int i = 0; i < 4 && i < parts.size(); i++) {
                if (parts.get(i).isEmpty() && i == parts.size() - 1) break;
                c[i] = toInt(parts.get(i), 0);
            }
        } else {
            if (s.startsWith("0x")) s = s.substring(2);
            boolean alpha = s.length() >= 8 && !Character.isWhitespace(s.charAt(6));
            if (s.length() >= 6) for (int i = 0; i < (alpha ? 4 : 3); i++) {
                int hi = Character.digit(s.charAt(2 * i), 16), lo = Character.digit(s.charAt(2 * i + 1), 16);
                if (hi < 0) break;
                c[i] = lo < 0 ? hi : hi * 16 + lo;
            }
        }
        return clip(c[3]) << 24 | clip(c[0]) << 16 | clip(c[1]) << 8 | clip(c[2]);
    }

    private static int clip(int v) { return Math.min(255, Math.max(0, v)); }

    /** x, y, width, height as four numbers. */
    int[] toRect(String s) {
        int[] r = new int[4];
        if (s.indexOf(',') < 0) return r;
        List<String> parts = split(s, ',');
        for (int i = 0; i < 4 && i < parts.size(); i++) r[i] = toInt(parts.get(i), 0);
        return r;
    }
}
