// Drizzle, GPL v2. Follows Rainmeter's Measure and IfActions (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import java.util.ArrayList;
import java.util.List;

/** One value a skin shows. */
public abstract class Measure extends Section {
    static final int NO_SCALE = 0;
    /** Shown in place of a number the phone doesn't give. */
    public static final String NO_DATA = "–", ABOUT = "~";

    double value, min = 0, max = 1;
    /** False when the phone doesn't give this value. */
    public boolean known = true;
    /** True for a stand-in, which is shown with "~". */
    public boolean estimated;
    boolean invert, disabled, paused, started, logMax;
    private boolean regexSubstitute;
    private final List<Object[]> substitutes = new ArrayList<>();
    private double[] average;
    private int averageAt;
    private String onChange = "";
    private Double oldValue;
    private String oldString;

    private String aboveAction = "", belowAction = "", equalAction = "";
    private double aboveValue, belowValue;
    private long equalValue;
    private boolean aboveDone, belowDone, equalDone;
    private final List<If> conditions = new ArrayList<>(), matches = new ArrayList<>();
    private boolean conditionMode, matchMode;

    private static final class If { String key, test = "", yes = "", no = ""; boolean yesDone, noDone, bad; }

    Measure(Skin skin, String name) { super(skin, name); }

    @Override Reader reader() { return new Reader(skin.parser, name, this, true); }

    @Override void read(Reader r) {
        super.read(r);
        invert = r.flag("InvertMeasure", false);
        disabled = r.flag("Disabled", false);
        paused = r.flag("Paused", false);
        min = r.number("MinValue", min);
        max = r.number("MaxValue", max);

        aboveAction = r.action("IfAboveAction");
        belowAction = r.action("IfBelowAction");
        equalAction = r.action("IfEqualAction");
        aboveValue = r.number("IfAboveValue", 0);
        belowValue = r.number("IfBelowValue", 0);
        equalValue = (long) r.number("IfEqualValue", 0);
        if (!started) readConditions(r);

        onChange = r.action("OnChangeAction");
        int size = r.whole("AverageSize", 0);
        if (size <= 0) average = null;
        else if (average == null || average.length != size) { average = new double[size]; java.util.Arrays.fill(average, value); averageAt = 0; }

        regexSubstitute = r.flag("RegExpSubstitute", false);
        substitutes.clear();
        String sub = r.text("Substitute", "");
        if (!sub.isEmpty() && !readSubstitutes(sub)) skin.error(name, "Measure: Invalid Substitute=" + sub);
    }

    void start() { started = true; }

    /** Gets the current value from the phone. */
    abstract void measure();

    boolean update(boolean reread) {
        if (reread) read(reader());
        if (paused) return false;
        if (disabled) { value = 0; return false; }
        if (!count()) return false;
        measure();
        if (average != null) {
            average[averageAt] = value;
            averageAt = (averageAt + 1) % average.length;
            double sum = 0;
            for (double v : average) sum += v;
            value = sum / average.length;
        }
        if (logMax) { max = Math.max(max, value); min = Math.min(min, value); }
        if (reread) readConditions(reader());
        actions();
        return true;
    }

    public double value() { return invert ? max - value + min : value; }

    /** 0 to 1, where the value stands between MinValue and MaxValue. */
    public double relative() {
        if (!known) return 0;
        double range = max - min;
        return range == 0 ? 1 : (Math.max(min, Math.min(max, value())) - min) / range;
    }

    /** The text of a measure that has one of its own; null for plain numbers. */
    String ownString() { return null; }

    /** scaling: 0 off, 1 by 1024, 2 by 1000; add 2 for at least k. */
    public String string(int scaling, double scale, int decimals, boolean percent) {
        String own = ownString();
        if (own != null) return own;
        if (!known) return NO_DATA;
        String s;
        if (percent) s = Text.fixed(100 * relative(), decimals);
        else if (scaling != NO_SCALE) s = scaled(scaling, decimals);
        else if (decimals == -1) s = Text.dropZeros(Text.fixed(value() / scale, 5));
        else s = Text.fixed(value() / scale, decimals);
        return (estimated ? ABOUT : "") + substitute(s);
    }

    private String scaled(int scaling, int decimals) {
        double k = scaling % 2 == 1 ? 1024 : 1000, v = value();
        if (v >= k * k * k * k) return Text.fixed(v / (k * k * k * k), decimals) + " T";
        if (v >= k * k * k) return Text.fixed(v / (k * k * k), decimals) + " G";
        if (v >= k * k) return Text.fixed(v / (k * k), decimals) + " M";
        if (scaling > 2 || v >= k) return Text.fixed(v / k, decimals) + " k";
        return Text.fixed(v, decimals) + " ";
    }

    // ---- Substitute="a":"b","c":"d"

    private boolean readSubstitutes(String s) {
        // the ini reader took away the outer quotes, unless they differ; put them back so that every part looks the same
        char a = s.charAt(0), z = s.charAt(s.length() - 1);
        if (!(a != z && (a == '"' || a == '\'') && (z == '"' || z == '\''))) s = "\"" + s + "\"";
        int i = 0, n = s.length();
        while (i < n) {
            String[] pair = new String[2];
            for (int part = 0; part < 2; part++) {
                while (i < n && Character.isWhitespace(s.charAt(i))) i++;
                if (i >= n) return false;
                char q = s.charAt(i);
                if (q != '"' && q != '\'') return false;
                int end = s.indexOf(q, i + 1);
                if (end < 0) return false;
                pair[part] = s.substring(i + 1, end);
                i = end + 1;
                while (i < n && Character.isWhitespace(s.charAt(i))) i++;
                if (part == 0) { if (i >= n || s.charAt(i) != ':') return false; i++; }
                else if (i < n) { if (s.charAt(i) != ',') return false; i++; }
            }
            if (pair[0].equals(pair[1])) continue;
            Regex re = null;
            if (regexSubstitute) {
                try { re = Regex.of(pair[0].isEmpty() ? "^$" : pair[0]); }
                catch (Regex.Bad e) { skin.notice(name, "Substitute: " + e.getMessage()); }
            }
            substitutes.add(new Object[]{pair[0], pair[1], re});
        }
        return true;
    }

    String substitute(String s) {
        for (Object[] sub : substitutes) {
            String from = (String) sub[0], to = (String) sub[1];
            if (sub[2] != null) {
                StringBuilder out = new StringBuilder();
                int at = 0;
                try {
                    for (Regex.Match m; at <= s.length() && (m = ((Regex) sub[2]).find(s, at)) != null; at = m.end(0)) {
                        if (m.end(0) == m.start(0) && !s.isEmpty()) break;
                        String r = to;
                        for (int g = Math.min(m.count() - 1, 99); g >= 0; g--) if (!m.group(g).isEmpty()) r = r.replace("\\" + g, m.group(g));
                        out.append(s, at, m.start(0)).append(r);
                        if (out.length() > 1_000_000) break;
                        if (s.isEmpty()) { at = m.end(0); break; }
                    }
                } catch (Regex.TooMuch e) { skin.notice(name, "Substitute: " + e.getMessage()); }
                s = out.append(s.substring(at)).toString();
            } else if (!from.isEmpty()) s = s.replace(from, to);
            else if (s.isEmpty()) s = to;
        }
        return s;
    }

    // ---- actions

    private void readConditions(Reader r) {
        conditionMode = r.flag("IfConditionMode", false);
        matchMode = r.flag("IfMatchMode", false);
        readIfs(r, conditions, "IfCondition", "IfTrueAction", "IfFalseAction");
        readIfs(r, matches, "IfMatch", "IfMatchAction", "IfNotMatchAction");
    }

    private void readIfs(Reader r, List<If> list, String test, String yes, String no) {
        int i = 0;
        for (; ; i++) {
            String num = i == 0 ? "" : Integer.toString(i + 1), t = r.text(test + num, "");
            if (t.isEmpty()) break;
            String y = r.action(yes + num), n = r.action(no + num);
            if (y.isEmpty() && n.isEmpty()) break;
            if (i == list.size()) list.add(new If());
            If c = list.get(i);
            if (!c.test.equals(t)) { c.test = t; c.bad = false; }
            c.key = test + num;
            c.yes = y;
            c.no = n;
        }
        while (list.size() > i) list.remove(list.size() - 1);
    }

    private void actions() {
        double v = value;
        if (!equalAction.isEmpty()) {
            boolean is = (long) v == equalValue, was = equalDone;
            equalDone = is;
            if (is && !was) skin.run(equalAction, this);
        }
        if (!aboveAction.isEmpty()) {
            boolean is = v > aboveValue, was = aboveDone;
            aboveDone = is;
            if (is && !was) skin.run(aboveAction, this);
        }
        if (!belowAction.isEmpty()) {
            boolean is = v < belowValue, was = belowDone;
            belowDone = is;
            if (is && !was) skin.run(belowAction, this);
        }
        for (If c : new ArrayList<>(conditions)) {
            double result;
            try { result = Formula.eval(c.test, skin.parser::nameInFormula); c.bad = false; }
            catch (Formula.Bad e) { if (!c.bad && !skin.parser.notTold(c.test)) skin.error(name, e.getMessage() + ": " + c.key + "=" + c.test); c.bad = true; continue; }
            if (result == 1) branch(c, true, conditionMode);
            else if (result == 0) branch(c, false, conditionMode);
        }
        for (If c : new ArrayList<>(matches)) {
            String s = ownString();
            try { branch(c, Regex.of(c.test).find(s == null ? "" : s, 0) != null, matchMode); }
            catch (Regex.Bad | Regex.TooMuch e) { if (!c.bad) skin.error(name, "Error: \"" + e.getMessage() + "\" in " + c.key + "=" + c.test); c.bad = true; }
        }
    }

    private void branch(If c, boolean yes, boolean always) {
        boolean was = yes ? c.yesDone : c.noDone;
        c.yesDone = yes;
        c.noDone = !yes;
        String action = yes ? c.yes : c.no;
        if ((always || !was) && !action.isEmpty()) skin.run(action, this);
    }

    void didChange() {
        if (onChange.isEmpty()) return;
        double v = value();
        String s = ownString() == null ? "" : ownString();
        boolean first = oldValue == null, changed = !first && (oldValue != v || !oldString.equals(s));
        oldValue = v;
        oldString = s;
        if (changed) skin.run(onChange, this);
    }

    /** The skin is unloaded. */
    void close() {}

    void command(String c) { skin.warning(name, "!CommandMeasure: Not supported"); }
}
