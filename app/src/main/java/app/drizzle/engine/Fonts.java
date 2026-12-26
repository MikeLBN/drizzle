// Drizzle, GPL v2. Follows how Rainmeter finds fonts: TextFormat, FontCollection and DWriteHelpers (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import android.graphics.Typeface;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import app.drizzle.engine.FontFile.Face;

/**
 * Finds the font a skin names. As in Rainmeter, FontFace looks in the installed fonts first and then in the suite's
 * @Resources\Fonts, and an inline Face the other way around. Installed are the fonts of the folder the person chose, and then the phone's.
 * A name that is nowhere gets the font Windows falls back on, Segoe UI. Android doesn't have that one, so without one in the
 * folder Selawik, Microsoft's open font with the same widths, stands in.
 */
public final class Fonts {
    /** Weights to ask for when the skin gives none: the font's own, or a bolder one. */
    static final int OWN = 0, BOLD = -1;

    /** Names Android gives its own fonts, and the usual Windows ones it maps to them. */
    private static final Set<String> ANDROID = new HashSet<>(Arrays.asList("sans-serif", "sans-serif-thin", "sans-serif-light", "sans-serif-medium", "sans-serif-black", "sans-serif-condensed",
            "sans-serif-condensed-light", "sans-serif-condensed-medium", "sans-serif-smallcaps", "sans-serif-monospace", "serif", "serif-monospace", "monospace", "casual", "cursive",
            "arial", "helvetica", "tahoma", "verdana", "times", "times new roman", "palatino", "georgia", "baskerville", "goudy", "fantasy", "itc stone serif", "monaco", "courier", "courier new"));

    /** Names Windows gives to other fonts, in its registry under FontSubstitutes. */
    private static final Map<String, String> WINDOWS = Map.of("helvetica", "arial", "helv", "microsoft sans serif", "ms sans serif", "microsoft sans serif", "ms shell dlg", "microsoft sans serif",
            "ms shell dlg 2", "tahoma", "times", "times new roman", "tms rmn", "times new roman", "courier", "courier new");

    private final Fonts system;
    private final Map<String, List<Face>> byName = new HashMap<>();
    private final Map<String, Typeface> styled = new HashMap<>();
    private final Map<String, Fonts> suites = new java.util.concurrent.ConcurrentHashMap<>();
    private List<File> later = new ArrayList<>();
    private Fonts standIns, folder;

    /** The installed fonts: the phone's folders, then the ones that stand in for Windows' own. */
    public Fonts(List<File> phone, File standIns) {
        system = null;
        later.addAll(phone);
        if (standIns != null) { this.standIns = new Fonts((Fonts) null); this.standIns.add(standIns); }
    }

    private Fonts(Fonts system) { this.system = system; }

    /** The fonts that count as installed in Windows, or null for none. */
    public void folder(FontFolder f) {
        folder = f == null ? null : new Fonts((Fonts) null);
        if (f != null) for (Face x : f.faces()) folder.add(x);
        forget();
    }

    /** Suites are read again when they are asked for. */
    public void forget() { suites.clear(); styled.clear(); }

    /** The fonts of a suite, read once. */
    Fonts suite(File dir) { return suites.computeIfAbsent(String.valueOf(dir), k -> { Fonts f = new Fonts(this); f.add(dir); return f; }); }

    /** The same with a skin's LocalFont files. */
    Fonts with(File dir, List<File> more) {
        Fonts f = new Fonts(this);
        f.add(dir);
        for (File x : more) f.addFile(x);
        return f;
    }

    public void add(File dir) {
        File[] all = dir == null ? null : dir.listFiles();
        if (all == null) return;
        Arrays.sort(all);
        for (File f : all) if (f.isFile()) addFile(f);
    }

    void addFile(File f) { for (Face x : FontFile.read(f)) add(x); }

    private void add(Face x) {
        for (String n : x.names) byName.computeIfAbsent(n, k -> new ArrayList<>()).add(x);
        if (x.at == null && !x.names.contains(Text.low(x.group))) byName.computeIfAbsent(Text.low(x.group), k -> new ArrayList<>()).add(x);
        styled.clear();
    }

    /** For the log. */
    String names() { java.util.TreeSet<String> s = new java.util.TreeSet<>(); for (List<Face> l : byName.values()) for (Face f : l) s.add(f.family); return s.isEmpty() ? "none" : String.join(", ", s); }

    private synchronized List<Face> own(String name) {
        if (!later.isEmpty()) { List<File> l = later; later = new ArrayList<>(); for (File d : l) add(d); }
        return byName.get(name);
    }

    // ---- all of them, to choose one

    /** Where a font is, in the order in which they are listed. */
    public static final String SUITE = "In this suite", YOURS = "Installed by you", FOLDER = "In your fonts folder", WINDOWS_OWN = "In Windows, here with Selawik", PHONE = "On the phone";

    /** A font by the name a skin has to give for it. */
    public static final class Named {
        public final String name, where;
        public final File file;
        /** Whether it can write its own name. */
        public final boolean latin;
        private final Fonts in;
        Named(Fonts in, String name, Face f, String where) { this.in = in; this.name = name; this.where = where; file = f.file; latin = FontFile.latin(f); }
        /** As a skin shows it, also bold or italic. */
        public Typeface face(boolean bold, boolean italic) { return in.get(name, bold ? BOLD : OWN, italic, false); }
    }

    /** A font by its name, as the skins of a suite show it. suite: as in list. */
    public Typeface face(File suite, String name) { return (suite == null ? this : suite(suite)).get(name, OWN, false, false); }

    /** The fonts skins can name, each once. suite: a folder with fonts of its own, or null. yours: the folder of the fonts the user installed. */
    public List<Named> list(File suite, File yours) {
        Fonts as = suite == null ? this : suite(suite);
        Map<String, Named> all = new java.util.TreeMap<>();
        Set<String> had = new HashSet<>();
        for (int i = 0; i < 5; i++) {
            Fonts in = i == 0 ? suite == null ? null : as : i == 2 ? folder : i == 3 ? standIns : this;
            if (in == null) continue;
            in.own("");
            String where = i == 0 ? SUITE : i == 1 ? YOURS : i == 2 ? FOLDER : i == 3 ? WINDOWS_OWN : PHONE;
            Set<Face> faces = new LinkedHashSet<>();
            for (List<Face> l : new ArrayList<>(in.byName.values())) faces.addAll(l);
            for (Face f : faces) {
                if (f.at != null || f.family.isEmpty() || f.family.startsWith(".") || in == this && (i == 1) != (yours != null && yours.equals(f.file.getParentFile()))) continue;
                // the font of most skins, by the name it has in Windows
                String name = i == 3 ? f.family.replace("Selawik", "Segoe UI") : f.family;
                if (!had.add(Text.low(name))) continue;
                Named n = new Named(as, name, f, where);
                // the phone has more than a hundred for other scripts, those come last
                all.put(i + (i == 4 && !n.latin ? "1" : "0") + Text.low(name), n);
            }
        }
        return new ArrayList<>(all.values());
    }

    // ---- where a skin names one

    private static final java.util.regex.Pattern NAMES = java.util.regex.Pattern.compile("(?i)^(\\s*(?:FontFace\\d*\\s*=|InlineSetting\\d*\\s*=\\s*Face\\s*\\|)\\s*)(.*?)\\s*$"),
            KEEPS = java.util.regex.Pattern.compile("(?i)^(\\s*(?!Font(?:Size|Color|Weight|Effect)|LocalFont)[^=;\\[\\]]*(?:font|face)[^=;]*=\\s*)((?!\\d)[^\\[(]*?)\\s*$");

    /** The part of a line that is a font's name, as start and end, or null. variable: also what a variable for a font has, like Font=Arial. */
    public static int[] named(String line, boolean variable) {
        java.util.regex.Matcher m = NAMES.matcher(line);
        if (!m.matches()) { if (!variable) return null; m = KEEPS.matcher(line); if (!m.matches()) return null; }
        return new int[]{m.end(1), m.end(1) + m.group(2).length()};
    }

    // ---- finding one

    /** Fonts of one name, and where they are; or one of Android's names. standsIn: what the font is called when it isn't the one asked for. */
    private static final class Found {
        final Fonts in;
        final List<Face> faces;
        final String where, android;
        String standsIn;
        Found(Fonts in, List<Face> faces, String where) { this.in = in; this.faces = faces; this.where = where; android = null; }
        Found(String android) { this.android = android; in = null; faces = null; where = null; }
        Found as(String s) { standsIn = s; return this; }
    }

    private static Found look(Fonts in, String n, String where) { List<Face> l = in == null ? null : in.own(n); return l == null ? null : new Found(in, l, where); }

    private Found installed(String n) {
        Found r = look(folder, n, "the fonts folder");
        if (r == null && WINDOWS.containsKey(n)) r = look(folder, WINDOWS.get(n), "the fonts folder");
        if (r == null) r = look(this, n, "the phone");
        return r != null || !ANDROID.contains(n) ? r : new Found(n);
    }

    private Found find(String face, boolean inline) {
        String n = Text.low(face.trim());
        Fonts sys = system == null ? this : system;
        Found mine = system == null ? null : look(this, n, "the suite");
        if (inline && mine != null) return mine;
        Found r = sys.installed(n);
        if (r != null) return r;
        if (mine != null) return mine;

        switch (n) {
            case "consolas": case "lucida console": case "cascadia mono": case "cascadia code": case "lucida sans typewriter": return new Found("monospace").as("Android's monospace");
            case "cambria": case "constantia": case "book antiqua": case "garamond": case "palatino linotype": return new Found("serif").as("Android's serif");
        }
        // a real Segoe UI is better than its stand-in
        r = look(sys.folder, "segoe ui", "the fonts folder");
        if (r == null) r = look(sys, "segoe ui", "the phone");
        if (r == null && system != null) r = look(this, "segoe ui", "the suite");
        if (r != null) return r.as("Segoe UI");
        String light = n.replace("segoe ui variable", "segoe ui").replaceFirst(" (display|text|small)\\b", "");
        if (light.startsWith("segoe ui")) r = look(sys.standIns, light.replace("segoe ui", "selawik"), "Drizzle");
        if (r == null) r = look(sys.standIns, "selawik", "Drizzle");
        return r == null ? new Found("sans-serif").as("Android's own font") : r.as("Selawik");
    }

    /** What stands in for a font that isn't there, or null when it is. */
    String standIn(String face, boolean inline) { return find(face, inline).standsIn; }

    /** The file a font comes from, for the log. */
    String source(String face, boolean inline) {
        Found f = find(face, inline);
        return f.faces == null ? "Android's " + f.android : pick(f, Text.low(face.trim()), OWN, false).face.file.getName() + " in " + f.where;
    }

    // ---- weights and styles

    Typeface get(String face, int weight, boolean italic, boolean inline) {
        String key = Text.low(face) + "/" + weight + "/" + italic + "/" + inline;
        Typeface t = styled.get(key);
        if (t != null) return t;
        Found f = find(face, inline);
        t = f.faces == null ? Typeface.create(Typeface.create(f.android, Typeface.NORMAL), weight == OWN ? 400 : weight == BOLD ? 700 : weight, italic) : make(pick(f, Text.low(face.trim()), weight, italic), italic);
        styled.put(key, t);
        return t;
    }

    static final class Pick { Face face; int weight; }

    /**
     * The name picks a font as GDI does, so "Segoe UI Light" is a light one and bold makes it a little bolder. Its family as DirectWrite sees it
     * then gives the font for a weight and a style.
     */
    private static Pick pick(Found f, String name, int weight, boolean italic) {
        Face base = null;
        int least = Integer.MAX_VALUE;
        for (Face x : f.faces) {
            int off = off(x, 400, false, 5) + (x.names.contains(name) || f.standsIn != null ? 0 : 1);
            if (off < least) { least = off; base = x; }
        }
        Pick p = new Pick();
        p.weight = weight > 0 ? weight : weight == OWN ? base.weight : base.weight == 400 ? 700 : base.weight < 800 ? base.weight + 100 : base.weight;
        p.face = base;
        if (base.at != null) return p;
        List<Face> family = f.in.byName.get(Text.low(base.group));
        least = Integer.MAX_VALUE;
        if (family != null) for (Face x : family) { int off = off(x, p.weight, italic, base.width) + (x == base ? 0 : 1); if (off < least) { least = off; p.face = x; } }
        return p;
    }

    /** How far a font is from what is wanted: its width counts most, then its style, then its weight. */
    static int off(Face f, int weight, boolean italic, int width) {
        int w = Math.max(f.lightest(), Math.min(f.boldest(), weight)), off;
        if (f.at != null && f.axes.get("wght") == null) w = f.weight;
        if (w == weight) off = 0;
        else if (weight < 400) off = w < weight ? weight - w : 1000 + w - weight;
        else if (weight <= 500) off = w > weight && w <= 500 ? w - weight : w < weight ? 500 + weight - w : 1000 + w - weight;
        else off = w > weight ? w - weight : 1000 + weight - w;
        return 2 * off + (f.italic == italic ? 0 : 5000) + 20000 * Math.abs(f.width - width);
    }

    private static Typeface make(Pick p, boolean italic) {
        Face f = p.face;
        boolean leans = f.italic;
        Typeface t = null;
        try {
            Typeface.Builder b = new Typeface.Builder(f.file).setTtcIndex(f.index);
            if (!f.axes.isEmpty()) {
                Map<String, Float> at = f.at == null ? new LinkedHashMap<>() : new LinkedHashMap<>(f.at);
                if (f.axes.containsKey("wght")) at.put("wght", (float) Math.max(f.lightest(), Math.min(f.boldest(), p.weight)));
                float[] i = f.axes.get("ital"), s = f.axes.get("slnt");
                if (italic && !leans && i != null && i[2] >= 1) { at.put("ital", 1f); leans = true; }
                else if (italic && !leans && s != null && s[0] < 0) { at.put("slnt", s[0]); leans = true; }
                List<String> l = new ArrayList<>();
                for (Map.Entry<String, Float> e : at.entrySet()) if (e.getKey().matches("[ -~&&[^'\"]]{4}")) l.add("'" + e.getKey() + "' " + e.getValue());
                if (!l.isEmpty()) b.setFontVariationSettings(String.join(", ", l));
                if (f.axes.containsKey("wght")) b.setWeight(Math.max(1, Math.min(1000, p.weight)));
                if (leans) b.setItalic(true);
            }
            t = b.build();
        } catch (RuntimeException e) { /* broken file */ }
        if (t == null) return Typeface.create(Typeface.SANS_SERIF, Math.max(1, p.weight), italic);
        boolean bolder = p.weight >= 600 && f.boldest() < 600, lean = italic && !leans;
        return bolder || lean ? Typeface.create(t, bolder ? p.weight : Math.max(f.lightest(), Math.min(f.boldest(), p.weight)), lean || leans) : t;
    }

    // ---- font files

    /** A font file's family name, or null. */
    public static String family(File file) { List<Face> l = FontFile.read(file); return l.isEmpty() ? null : l.get(0).family; }

    /** A name for a font's file, from its longest name. */
    public static String fileName(File file) {
        String n = "font";
        for (Face f : FontFile.read(file)) if (f.at == null) for (String x : f.names) if (x.length() > n.length() || n.equals("font")) n = x;
        return n.replaceAll("[^\\p{L}\\p{N} _-]", "_") + (FontFile.isCollection(file) ? ".ttc" : FontFile.isCff(file) ? ".otf" : ".ttf");
    }
}
