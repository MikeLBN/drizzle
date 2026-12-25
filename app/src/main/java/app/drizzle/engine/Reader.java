// Drizzle, GPL v2. Follows Rainmeter's ConfigParser::OptionReader (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import java.util.ArrayList;
import java.util.List;

/** Reads one section's options, falling back on its @Inherit or MeterStyle sections. */
public final class Reader {
    final Parser p;
    private final String section;
    private final Section at;
    private final List<String> chain = new ArrayList<>();
    /** Whether the option last read is in the skin at all, and has text. */
    boolean defined;
    /** Whether it is there, even when empty. */
    boolean present;

    Reader(Parser p, String section, Section at, boolean inherit) {
        this.p = p;
        this.section = section;
        this.at = at;
        if (!inherit) return;
        String from = text("@Inherit", "");
        if (from.isEmpty() && (at == null || at instanceof Meter)) from = text("MeterStyle", "");
        for (String s : from.split("\\|")) if (!s.trim().isEmpty()) chain.add(s.trim());
    }

    String text(String key, String def) { return text(key, def, true); }

    String text(String key, String def, boolean measures) {
        String v = raw(key);
        present = v != null;
        defined = present && !v.isEmpty();
        if (v == null) return def;
        if (v.length() < 3) return v;
        v = p.replaceVariables(v, at, section.equalsIgnoreCase("Variables"));
        if (v.indexOf('%') >= 0) v = p.environment(v);
        return measures ? p.replaceMeasures(v, at) : v;
    }

    /** An action keeps its [bangs]; its section variables are replaced when it runs. */
    String action(String key) { return text(key, "", false); }

    private String raw(String key) {
        p.use(section, key);
        String v = p.get(section, key);
        for (int i = chain.size() - 1; v == null && i >= 0; i--) { p.use(chain.get(i), key); v = p.get(chain.get(i), key); }
        return v;
    }

    int whole(String key, int def) {
        String s = text(key, "");
        return s.isEmpty() ? def : p.toInt(s, def);
    }

    double number(String key, double def) {
        String s = text(key, "");
        return s.isEmpty() ? def : p.toDouble(s, def);
    }

    boolean flag(String key, boolean def) { return whole(key, def ? 1 : 0) != 0; }

    int color(String key, int def) {
        String s = text(key, "");
        return s.isEmpty() ? def : p.toColor(s);
    }
}
