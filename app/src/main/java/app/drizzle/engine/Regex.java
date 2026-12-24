// Drizzle, GPL v2. Regular expressions as skins write them, for PCRE, which Rainmeter uses.
package app.drizzle.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Android's own expressions differ from PCRE's (the U option, unescaped brackets), and a bad one can run for hours.
 * This one counts its steps and gives up, so a page or a skin can't hang the wallpaper.
 */
public final class Regex {
    public static final class Bad extends Exception { public final int at; Bad(String m, int at) { super(m + " at " + at, null, false, false); this.at = at; } }
    /** The expression needs too much time or memory for this text. */
    public static final class TooMuch extends RuntimeException { TooMuch() { super("The expression takes too long", null, false, false); } }

    // the program: operator and up to three numbers each
    private static final int CHAR = 1, FOLD = 2, ANY = 3, DOT = 4, SET = 5, JUMP = 6, SPLIT = 7, SAVE = 8, LINE = 9, END = 10, LAST = 11, START = 12, WORD = 13, NOWORD = 14, BACK = 15,
            LOOK = 16, NOLOOK = 17, ONCE = 18, BEHIND = 19, NOBEHIND = 20, DONE = 21, MANY = 22, FEW = 23, ALL = 24, MARK = 25, MOVED = 26, NLINE = 27, NEND = 28, KEEP = 29, FROM = 30, IF = 31, MATCH = 32;
    private int[] code = new int[64];
    private int size;
    private final List<Set> sets = new ArrayList<>();
    private int groups = 1, marks;
    private final Map<String, Integer> names = new LinkedHashMap<>();
    /** 1: only the start of the text can match, 2: only starts of lines, 0: any place. */
    private int anchored;
    /** The first character of every match, or -1. */
    private int first = -1;

    private static final class Set {
        final long[] low = new long[4];      // the first 256 characters
        int[] ranges = new int[0];
        boolean not;
        void add(int from, int to) {
            for (int c = from; c <= to && c < 256; c++) low[c >> 6] |= 1L << (c & 63);
            if (to < 256) return;
            ranges = Arrays.copyOf(ranges, ranges.length + 2);
            ranges[ranges.length - 2] = Math.max(256, from);
            ranges[ranges.length - 1] = to;
        }
        void add(Set s) {
            for (int c = 0; c < 256; c++) if (s.has((char) c)) low[c >> 6] |= 1L << (c & 63);
            if (s.not) add(256, 0xFFFF); else for (int i = 0; i < s.ranges.length; i += 2) add(s.ranges[i], s.ranges[i + 1]);
        }
        void fold() {
            for (int c = 0; c < 256; c++) if ((low[c >> 6] >> (c & 63) & 1) != 0) { char a = Character.toLowerCase((char) c), b = Character.toUpperCase((char) c); add(a, a); add(b, b); }
            int n = ranges.length;
            for (int i = 0; i < n; i += 2) if (ranges[i + 1] - ranges[i] < 2000) for (int c = ranges[i]; c <= ranges[i + 1]; c++) { char a = Character.toLowerCase((char) c), b = Character.toUpperCase((char) c); if (a != c) add(a, a); if (b != c) add(b, b); }
        }
        boolean has(char c) {
            boolean in = false;
            if (c < 256) in = (low[c >> 6] >> (c & 63) & 1) != 0;
            else for (int i = 0; i < ranges.length && !in; i += 2) in = c >= ranges[i] && c <= ranges[i + 1];
            return in != not;
        }
    }

    // ---- reading the expression

    private String p;
    private int at;
    private boolean caseless, multi, dotAll, spaced, lazy;

    private static final Map<String, Regex> KNOWN = new LinkedHashMap<String, Regex>(32, 0.75f, true) { @Override protected boolean removeEldestEntry(Map.Entry<String, Regex> e) { return size() > 100; } };

    public static Regex of(String pattern) throws Bad {
        synchronized (KNOWN) { Regex r = KNOWN.get(pattern); if (r != null) return r; }
        Regex r = new Regex(pattern);
        synchronized (KNOWN) { KNOWN.put(pattern, r); }
        return r;
    }

    private Regex(String pattern) throws Bad {
        p = pattern;
        // backward references may come before their group is read, so the groups are counted first
        either(0);
        if (at < p.length()) throw new Bad("unmatched parentheses", at);
        emit(MATCH, 0, 0, 0);
        code = Arrays.copyOf(code, size);
        for (int i = 0; i < size; i += 4) if (code[i] == BACK && code[i + 1] >= groups) throw new Bad("reference to non-existent subpattern", 0);
        look();
        p = null;
    }

    /** What every match has to begin with, so that most places need no try. */
    private void look() {
        int i = 0;
        while (code[i] == SAVE) i += 4;
        if (code[i] == START || code[i] == LINE) anchored = code[i] == START ? 1 : 2;
        if (code[i] == CHAR) first = code[i + 1];
        if ((code[i] == MANY || code[i] == FEW) && code[i + 2] == 0 && code[i + 3] < 0) {
            // ".*" has tried everything after it already; not so when a group with it is used again
            boolean again = false;
            for (int k = 0; k < size; k += 4) if (code[k] == BACK || code[k] == ONCE || code[k] == IF) again = true;
            if (!again && code[i + 1] == ANY) anchored = 1; else if (!again && code[i + 1] == DOT) anchored = 2;
        }
    }

    private int emit(int op, int a, int b, int c) {
        if (size + 4 > code.length) code = Arrays.copyOf(code, code.length * 2);
        if (size > 200_000) throw new IllegalStateException("The expression is too long");
        code[size] = op; code[size + 1] = a; code[size + 2] = b; code[size + 3] = c;
        size += 4;
        return size - 4;
    }

    /** Makes room for one operator before what was written last. */
    private void insert(int where, int op, int a, int b, int c) {
        emit(0, 0, 0, 0);
        System.arraycopy(code, where, code, where + 4, size - 4 - where);
        for (int i = where + 4; i < size; i += 4) shift(i, where);
        code[where] = op; code[where + 1] = a; code[where + 2] = b; code[where + 3] = c;
    }
    private void shift(int i, int where) {
        int o = code[i];
        if (o == JUMP || o == SPLIT || o == LOOK || o == NOLOOK || o == ONCE || o == BEHIND || o == NOBEHIND || o == IF) {
            if (code[i + 1] >= where) code[i + 1] += 4;
            if (o == SPLIT && code[i + 2] >= where) code[i + 2] += 4;
            if (o == IF && code[i + 2] >= where) code[i + 2] += 4;
        }
    }

    private void either(int depth) throws Bad {
        if (depth > 200) throw new Bad("too many parentheses", at);
        boolean c = caseless, m = multi, d = dotAll, x = spaced, u = lazy;
        int start = size;
        List<Integer> ends = new ArrayList<>();
        while (true) {
            row(depth);
            if (at >= p.length() || p.charAt(at) != '|') break;
            at++;
            insert(start, SPLIT, start + 4, 0, 0);
            for (int i = 0; i < ends.size(); i++) if (ends.get(i) >= start) ends.set(i, ends.get(i) + 4);
            ends.add(emit(JUMP, 0, 0, 0));
            code[start + 2] = size;
            start = size;
        }
        for (int e : ends) code[e + 1] = size;
        caseless = c; multi = m; dotAll = d; spaced = x; lazy = u;
    }

    private void row(int depth) throws Bad {
        while (at < p.length()) {
            char c = p.charAt(at);
            if (c == '|' || c == ')') return;
            if (spaced && Character.isWhitespace(c)) { at++; continue; }
            if (spaced && c == '#') { while (at < p.length() && p.charAt(at) != '\n') at++; continue; }
            int start = size, before = groups;
            boolean can = one(depth);
            if (at < p.length()) times(start, can, before);
        }
    }

    /** One thing that can be repeated. Says whether it can. */
    private boolean one(int depth) throws Bad {
        char c = p.charAt(at++);
        switch (c) {
            case '(': return group(depth);
            case '[': set(); return true;
            case '.': emit(dotAll ? ANY : DOT, 0, 0, 0); return true;
            case '^': emit(multi ? LINE : START, 0, 0, 0); return false;
            case '$': emit(multi ? END : LAST, 0, 0, 0); return false;
            case '\\': return escape();
            case '*': case '+': case '?': throw new Bad("nothing to repeat", at - 1);
        }
        letter(c);
        return true;
    }

    private void letter(char c) {
        if (caseless && (Character.toLowerCase(c) != c || Character.toUpperCase(c) != c)) emit(FOLD, Character.toLowerCase(c), Character.toUpperCase(c), 0); else emit(CHAR, c, 0, 0);
    }

    private void emitSet(Set s) { if (caseless) s.fold(); sets.add(s); emit(SET, sets.size() - 1, 0, 0); }

    private static Set kind(char c) {
        Set s = new Set();
        switch (Character.toLowerCase(c)) {
            case 'd': s.add('0', '9'); break;
            case 'w': s.add('0', '9'); s.add('A', 'Z'); s.add('a', 'z'); s.add('_', '_'); break;
            case 's': s.add(9, 13); s.add(' ', ' '); break;
            case 'h': s.add(9, 9); s.add(' ', ' '); s.add(0xA0, 0xA0); s.add(0x1680, 0x1680); s.add(0x2000, 0x200A); s.add(0x202F, 0x202F); s.add(0x205F, 0x205F); s.add(0x3000, 0x3000); break;
            case 'v': s.add(10, 13); s.add(0x85, 0x85); s.add(0x2028, 0x2029); break;
            case 'n': s.add(10, 10); break;
            default: return null;
        }
        s.not = Character.isUpperCase(c);
        return s;
    }

    /** \p{L}, \pL and so on, by Java's own tables. */
    private Set property(boolean not) throws Bad {
        String n;
        if (at < p.length() && p.charAt(at) == '{') { int e = p.indexOf('}', at); if (e < 0) throw new Bad("malformed \\P or \\p sequence", at); n = p.substring(at + 1, e); at = e + 1; }
        else { if (at >= p.length()) throw new Bad("malformed \\P or \\p sequence", at); n = p.substring(at, ++at); }
        if (n.startsWith("^")) { not = !not; n = n.substring(1); }
        Set s = new Set();
        java.util.regex.Pattern j;
        try { j = java.util.regex.Pattern.compile("\\p{" + (n.length() > 2 && !n.startsWith("Is") ? "Is" + n : n) + "}"); } catch (RuntimeException e) { throw new Bad("unknown property name after \\P or \\p", at); }
        java.util.regex.Matcher m = j.matcher("");
        int from = -1;
        for (int c = 0; c <= 0x10000; c++) {
            boolean in = c < 0x10000 && !Character.isSurrogate((char) c) && m.reset(String.valueOf((char) c)).matches();
            if (in && from < 0) from = c;
            if (!in && from >= 0) { s.add(from, c - 1); from = -1; }
        }
        s.not = not;
        return s;
    }

    private boolean escape() throws Bad {
        if (at >= p.length()) throw new Bad("\\ at end of pattern", at);
        char c = p.charAt(at++);
        if ("dDwWsShHvVN".indexOf(c) >= 0) { Set s = kind(c); emitSet(s); return true; }
        switch (c) {
            case 'b': emit(WORD, 0, 0, 0); return false;
            case 'B': emit(NOWORD, 0, 0, 0); return false;
            case 'A': emit(START, 0, 0, 0); return false;
            case 'Z': emit(LAST, 0, 0, 0); return false;
            case 'z': emit(NEND, 0, 0, 0); return false;
            case 'G': emit(FROM, 0, 0, 0); return false;
            case 'K': emit(KEEP, 0, 0, 0); return false;
            case 'p': case 'P': emitSet(property(c == 'P')); return true;
            case 'R': {
                // \r\n, or one line end
                int s = emit(SPLIT, 0, 0, 0);
                code[s + 1] = size; emit(CHAR, 13, 0, 0); emit(CHAR, 10, 0, 0);
                int j = emit(JUMP, 0, 0, 0);
                code[s + 2] = size; emitSet(kind('v'));
                code[j + 1] = size;
                return true;
            }
            case 'X': emit(ANY, 0, 0, 0); return true;
            case 'Q': {
                int e = p.indexOf("\\E", at), to = e < 0 ? p.length() : e;
                while (at < to) letter(p.charAt(at++));
                if (e >= 0) at += 2;
                return size > 0 && to > 0;
            }
            case 'E': return false;
            case 'k': case 'g': {
                char o = at < p.length() ? p.charAt(at) : 0, close = o == '{' ? '}' : o == '<' ? '>' : o == '\'' ? '\'' : 0;
                String n;
                if (close != 0) { int e = p.indexOf(close, at + 1); if (e < 0) throw new Bad("bad reference", at); n = p.substring(at + 1, e); at = e + 1; }
                else { int s = at; if (o == '-') at++; while (at < p.length() && Text.isDigit(p.charAt(at))) at++; n = p.substring(s, at); }
                back(n);
                return true;
            }
        }
        if (c >= '1' && c <= '9') {
            int s = at - 1;
            while (at < p.length() && at < s + 3 && Text.isDigit(p.charAt(at))) at++;
            int n = Integer.parseInt(p.substring(s, at));
            if (n < 10 || n < groups) { emit(BACK, n, caseless ? 1 : 0, 0); return true; }
            at = s;
            if (c >= '8') { at++; letter(c); return true; }
            letter((char) octal(3));
            return true;
        }
        at--;
        letter((char) character());
        return true;
    }

    private void back(String n) throws Bad {
        Integer g = names.get(n);
        if (g == null) try { g = Integer.parseInt(n); if (g < 0) g += groups; } catch (NumberFormatException e) { throw new Bad("reference to non-existent subpattern", at); }
        emit(BACK, g, caseless ? 1 : 0, 0);
    }

    private int octal(int most) { int v = 0; for (int i = 0; i < most && at < p.length() && p.charAt(at) >= '0' && p.charAt(at) <= '7'; i++) v = v * 8 + p.charAt(at++) - '0'; return v; }

    /** \n, \x41, \x{41}, \cA and characters that only stand for themselves. */
    private int character() throws Bad {
        char c = p.charAt(at++);
        switch (c) {
            case 'n': return 10; case 'r': return 13; case 't': return 9; case 'f': return 12; case 'a': return 7; case 'e': return 27;
            case '0': return octal(2);
            case 'c': return at < p.length() ? Character.toUpperCase(p.charAt(at++)) ^ 64 : 'c';
            case 'x': {
                if (at < p.length() && p.charAt(at) == '{') {
                    int e = p.indexOf('}', at);
                    try { int v = e < 0 ? -1 : Integer.parseInt(p.substring(at + 1, e), 16); if (v >= 0) { at = e + 1; return v & 0xFFFF; } } catch (NumberFormatException x) { /* as it stands */ }
                }
                int v = 0;
                for (int i = 0; i < 2 && at < p.length() && Character.digit(p.charAt(at), 16) >= 0; i++) v = v * 16 + Character.digit(p.charAt(at++), 16);
                return v;
            }
        }
        return c;
    }

    private static final Map<String, String> CLASSES = new HashMap<>();
    static {
        String[] s = {"alpha", "AZaz", "digit", "09", "alnum", "09AZaz", "upper", "AZ", "lower", "az", "space", "\t\r  ", "blank", "\t\t  ", "punct", "!/:@[`{~", "xdigit", "09AFaf", "word", "09AZaz__", "cntrl", "\0\37\177\177", "print", " ~", "graph", "!~", "ascii", "\0\177"};
        for (int i = 0; i < s.length; i += 2) CLASSES.put(s[i], s[i + 1]);
    }

    private void set() throws Bad {
        int start = at - 1;
        Set s = new Set();
        boolean not = at < p.length() && p.charAt(at) == '^';
        if (not) at++;
        boolean any = false;
        while (true) {
            if (at >= p.length()) throw new Bad("missing terminating ] for character class", start);
            char c = p.charAt(at);
            if (c == ']' && any) { at++; break; }
            any = true;
            if (c == '[' && at + 1 < p.length() && p.charAt(at + 1) == ':') {
                int e = p.indexOf(":]", at + 2);
                String n = e < 0 ? "" : p.substring(at + 2, e);
                boolean no = n.startsWith("^");
                String r = CLASSES.get(no ? n.substring(1) : n);
                if (r != null) {
                    Set k = new Set();
                    for (int i = 0; i < r.length(); i += 2) k.add(r.charAt(i), r.charAt(i + 1));
                    k.not = no;
                    s.add(k);
                    at = e + 2;
                    continue;
                }
            }
            int from;
            if (c == '\\') {
                at++;
                if (at >= p.length()) throw new Bad("\\ at end of pattern", at);
                char d = p.charAt(at);
                if ("dDwWsShHvV".indexOf(d) >= 0) { at++; s.add(kind(d)); continue; }
                if (d == 'p' || d == 'P') { at++; s.add(property(d == 'P')); continue; }
                if (d == 'Q' || d == 'E') { at++; continue; }
                if (d == 'b') { at++; from = 8; } else if (d >= '0' && d <= '7') from = octal(3); else from = character();
            } else { from = c; at++; }
            int to = from;
            if (at + 1 < p.length() && p.charAt(at) == '-' && p.charAt(at + 1) != ']') {
                int back = at++;
                char d = p.charAt(at);
                if (d == '\\' && at + 1 < p.length()) {
                    if ("dDwWsShHvVpP".indexOf(p.charAt(at + 1)) >= 0) { at = back; s.add(from, from); s.add('-', '-'); at++; continue; }
                    at++;
                    to = p.charAt(at) == 'b' ? 8 : p.charAt(at) >= '0' && p.charAt(at) <= '7' ? octal(3) : character();
                    if (to == 8 && p.charAt(at) == 'b') at++;
                } else { to = d; at++; }
                if (to < from) throw new Bad("range out of order in character class", at);
            }
            s.add(from, to);
        }
        if (caseless) s.fold();
        s.not = not;
        sets.add(s);
        emit(SET, sets.size() - 1, 0, 0);
    }

    private boolean group(int depth) throws Bad {
        int start = at - 1;
        if (at < p.length() && p.charAt(at) == '*' && p.indexOf(')', at) > 0) { at = p.indexOf(')', at) + 1; return false; }      // (*UTF8) and so on
        if (at + 1 < p.length() && p.charAt(at) == '?') {
            at++;
            char c = p.charAt(at++);
            char d = at < p.length() ? p.charAt(at) : 0;
            switch (c) {
                case '#': { int e = p.indexOf(')', at); if (e < 0) throw new Bad("missing ) after comment", at); at = e + 1; return false; }
                case ':': either(depth + 1); close(start); return true;
                case '|': {     // every branch counts its groups from the same number; rare, so they just go on counting
                    either(depth + 1); close(start); return true;
                }
                case '=': case '!': case '>': {
                    int i = emit(c == '=' ? LOOK : c == '!' ? NOLOOK : ONCE, 0, 0, 0);
                    either(depth + 1); emit(DONE, 0, 0, 0); close(start);
                    code[i + 1] = size;
                    return true;
                }
                case '<':
                    if (d == '=' || d == '!') {
                        at++;
                        int i = emit(d == '=' ? BEHIND : NOBEHIND, 0, 0, 0);
                        either(depth + 1);
                        int[] w = widths(i + 4, size);
                        if (w[1] < 0 || w[1] > 1000) throw new Bad("lookbehind assertion is not fixed length", start);
                        emit(DONE, 1, 0, 0); close(start);
                        code[i + 1] = size; code[i + 2] = w[0]; code[i + 3] = w[1];
                        return true;
                    }
                    return named(depth, start, '>');
                case '\'': return named(depth, start, '\'');
                case 'P':
                    if (d == '<') { at++; return named(depth, start, '>'); }
                    if (d == '=') { int e = p.indexOf(')', at); if (e < 0) throw new Bad("missing )", at); back(p.substring(at + 1, e)); at = e + 1; return true; }
                    throw new Bad("unrecognized character after (?P", at);
                case '(': {
                    int e = p.indexOf(')', at);
                    String n = e < 0 ? "" : p.substring(at, e).replaceAll("^[<']|[>']$", "");
                    Integer g = names.get(n);
                    if (g == null) try { g = Integer.parseInt(n); } catch (NumberFormatException x) { throw new Bad("this condition isn't supported", at); }
                    at = e + 1;
                    int i = emit(IF, 0, 0, g);
                    row(depth + 1);
                    int j = emit(JUMP, 0, 0, 0);
                    code[i + 1] = i + 4; code[i + 2] = size;
                    if (at < p.length() && p.charAt(at) == '|') { at++; row(depth + 1); }
                    code[j + 1] = size;
                    close(start);
                    return true;
                }
            }
            // options: (?siU) for the rest of the group, (?i:...) for one of its own
            at--;
            boolean on = true;
            boolean i = caseless, m = multi, s = dotAll, x = spaced, u = lazy;
            while (at < p.length()) {
                char o = p.charAt(at++);
                if (o == '-') on = false; else if (o == 'i') caseless = on; else if (o == 'm') multi = on; else if (o == 's') dotAll = on; else if (o == 'x') spaced = on; else if (o == 'U') lazy = on;
                else if (o == 'J' || o == 'X') continue;
                else if (o == ')') return false;
                else if (o == ':') { either(depth + 1); close(start); caseless = i; multi = m; dotAll = s; spaced = x; lazy = u; return true; }
                else throw new Bad("unrecognized character after (? or (?-", at - 1);
            }
            throw new Bad("missing )", at);
        }
        capture(depth, start, groups++);
        return true;
    }

    private boolean named(int depth, int start, char close) throws Bad {
        int e = p.indexOf(close, at);
        if (e < 0) throw new Bad("syntax error in subpattern name", at);
        int g = groups++;
        names.put(p.substring(at, e), g);
        at = e + 1;
        capture(depth, start, g);
        return true;
    }

    private void capture(int depth, int start, int g) throws Bad { emit(SAVE, 2 * g, 0, 0); either(depth + 1); close(start); emit(SAVE, 2 * g + 1, 0, 0); }

    private void close(int start) throws Bad { if (at >= p.length()) throw new Bad("missing )", start); at++; }

    /** The least and most characters a piece takes; most is -1 when there is no end to it. */
    private int[] widths(int from, int to) {
        int least = 0, most = 0;
        for (int i = from; i < to; i += 4) {
            switch (code[i]) {
                case CHAR: case FOLD: case ANY: case DOT: case SET: least++; most++; break;
                case SPLIT: {
                    // two ways: this one up to its jump, and the other
                    int other = code[i + 2], j = other - 4;
                    if (code[i + 1] != i + 4 || other <= i || other > to) return new int[]{0, -1};
                    boolean jump = j > i && code[j] == JUMP && code[j + 1] >= other;
                    int end = jump ? code[j + 1] : other;
                    int[] a = widths(i + 4, jump ? j : other), b = jump ? widths(other, end) : new int[]{0, 0};
                    if (a[1] < 0 || b[1] < 0 || end > to) return new int[]{0, -1};
                    least += Math.min(a[0], b[0]); most += Math.max(a[1], b[1]);
                    i = end - 4;
                    break;
                }
                case MANY: case FEW: case ALL: if (code[i + 3] < 0) return new int[]{0, -1}; least += code[i + 2]; most += code[i + 3]; i += 4; break;
                case LOOK: case NOLOOK: case BEHIND: case NOBEHIND: i = code[i + 1] - 4; break;
                case JUMP: case BACK: case ONCE: case IF: return new int[]{0, -1};
            }
        }
        return new int[]{least, most};
    }

    private void times(int start, boolean can, int before) throws Bad {
        while (at < p.length()) {
            char c = p.charAt(at);
            if (spaced && Character.isWhitespace(c)) { at++; continue; }
            int least, most, from = at;
            if (c == '*') { least = 0; most = -1; at++; }
            else if (c == '+') { least = 1; most = -1; at++; }
            else if (c == '?') { least = 0; most = 1; at++; }
            else if (c == '{') {
                java.util.regex.Matcher m = COUNT.matcher(p).region(at, p.length());
                if (!m.lookingAt()) return;       // not a count, so just a bracket
                least = Integer.parseInt(m.group(1));
                most = m.group(2) == null ? least : m.group(3).isEmpty() ? -1 : Integer.parseInt(m.group(3));
                at = m.end();
                if (most >= 0 && most < least) throw new Bad("numbers out of order in {} quantifier", from);
            } else return;
            boolean few = lazy, all = false;
            if (at < p.length() && p.charAt(at) == '?') { few = !few; at++; } else if (at < p.length() && p.charAt(at) == '+') { all = true; few = false; at++; }
            if (!can && size == start) throw new Bad("nothing to repeat", from);
            repeat(start, least, most, few, all);
        }
    }
    private static final java.util.regex.Pattern COUNT = java.util.regex.Pattern.compile("\\{(\\d{1,5})(,(\\d{0,5}))?\\}");

    private void repeat(int start, int least, int most, boolean few, boolean all) throws Bad {
        int op = code[start];
        if (size == start + 4 && (op == CHAR || op == FOLD || op == ANY || op == DOT || op == SET)) {
            // one character many times needs no branches; the character follows the operator
            insert(start, all ? ALL : few ? FEW : MANY, op, least, most);
            return;
        }
        int[] body = Arrays.copyOfRange(code, start, size);
        int len = size - start;
        if ((long) (Math.max(least, 1) + Math.max(0, most - least)) * len > 150_000) throw new Bad("regular expression is too large", at);
        size = start;
        int once = all ? emit(ONCE, 0, 0, 0) : -1;
        for (int i = 0; i < least; i++) copy(body, start);
        if (most < 0) {
            int mark = 2 * 10_000 + marks++;
            int s = emit(SPLIT, 0, 0, 0), in = emit(MARK, mark, 0, 0);
            copy(body, start);
            emit(MOVED, mark, 0, 0);      // a round that took nothing isn't followed by another
            emit(JUMP, s, 0, 0);
            code[s + 1] = few ? size : in;
            code[s + 2] = few ? in : size;
        } else {
            List<Integer> splits = new ArrayList<>();
            for (int i = least; i < most; i++) { splits.add(emit(SPLIT, 0, 0, 0)); copy(body, start); }
            for (int s : splits) { code[s + 1] = few ? size : s + 4; code[s + 2] = few ? s + 4 : size; }
        }
        if (all) { emit(DONE, 0, 0, 0); code[once + 1] = size; }
    }

    private void copy(int[] body, int start) {
        int by = size - start;
        for (int i = 0; i < body.length; i += 4) {
            int o = body[i], a = body[i + 1], b = body[i + 2];
            if (o == JUMP || o == SPLIT || o == LOOK || o == NOLOOK || o == ONCE || o == BEHIND || o == NOBEHIND || o == IF) a += by;
            if (o == SPLIT || o == IF) b += by;
            emit(o, a, b, body[i + 3]);
        }
    }

    // ---- matching

    /** The place of a match and its groups. */
    public static final class Match {
        private final String s; private final int[] at;
        Match(String s, int[] at) { this.s = s; this.at = at; }
        /** Groups up to the last one that took part, as PCRE counts them. */
        public int count() { int n = at.length / 2; while (n > 1 && at[2 * n - 2] < 0) n--; return n; }
        public int start(int g) { return at[2 * g]; }
        public int end(int g) { return at[2 * g + 1]; }
        public String group(int g) { return 2 * g >= at.length || at[2 * g] < 0 ? "" : s.substring(at[2 * g], at[2 * g + 1]); }
    }

    private static final int SMALL = 3_000_000;
    public Match find(String s, int from) { return find(s, from, new long[]{SMALL}); }

    /** Takes the steps it needs from the first number; ten million of them take a phone some tenths of a second. */
    Match find(String s, int from, long[] steps) {
        Run r = new Run(s, from, steps[0]);
        try { return find(r, s, from); } finally { steps[0] = r.left; }
    }

    private Match find(Run r, String s, int from) {
        for (int i = from; i <= s.length(); i++) {
            if (anchored == 1 && i > 0) { if (i == from) { if (code[skip()] != MANY && code[skip()] != FEW) return null; } else return null; }
            if (anchored == 2 && i > from && s.charAt(i - 1) != '\n') { int k = s.indexOf('\n', i); if (k < 0) return null; i = k; continue; }
            if (first >= 0) { i = s.indexOf(first, i); if (i < 0) return null; }
            Arrays.fill(r.group, -1);
            r.keep = i;
            r.top = 0;
            int end = r.go(0, i, -1);
            if (end >= 0) { r.group[0] = r.keep; r.group[1] = end; return new Match(s, r.group); }
        }
        return null;
    }
    private int skip() { int i = 0; while (code[i] == SAVE) i += 4; return i; }

    private final class Run {
        final String s;
        final char[] t;
        final int from, n;
        final int[] group = new int[2 * groups], mark = new int[marks + 1];
        int[] stack = new int[256];
        int top, keep;
        long left;

        Run(String s, int from, long steps) { this.s = s; t = s.toCharArray(); n = t.length; this.from = from; left = steps; }

        private void push(int a, int b, int c, int d) {
            if (top + 4 > stack.length) { if (stack.length > 8_000_000) throw new TooMuch(); stack = Arrays.copyOf(stack, stack.length * 2); }
            stack[top] = a; stack[top + 1] = b; stack[top + 2] = c; stack[top + 3] = d;
            top += 4;
        }

        private boolean is(int i, char c) {
            switch (code[i]) {
                case CHAR: return c == code[i + 1];
                case FOLD: return c == code[i + 1] || c == code[i + 2];
                case ANY: return true;
                case DOT: return c != '\n';
                default: return sets.get(code[i + 1]).has(c);
            }
        }
        private boolean word(int i) { if (i < 0 || i >= n) return false; char c = t[i]; return c >= '0' && c <= '9' || c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' || c == '_'; }

        /** Takes back everything above base, but for old values of groups when they are to stay restorable. */
        private void cut(int base, boolean keepOld) {
            int to = base;
            if (keepOld) for (int i = base; i < top; i += 4) if (stack[i] < 0) { System.arraycopy(stack, i, stack, to, 4); to += 4; }
            top = to;
        }
        private void undo(int base) { while (top > base) { top -= 4; if (stack[top] == -1) group[stack[top + 1]] = stack[top + 2]; else if (stack[top] == -2) mark[stack[top + 1]] = stack[top + 2]; else if (stack[top] == -3) keep = stack[top + 2]; } }

        /** Runs from pc at place i. mustEnd: where a look back has to end, or -1. Gives the end of the match or -1. */
        int go(int pc, int i, int mustEnd) {
            int base = top;
            while (true) {
                if (--left < 0) throw new TooMuch();
                boolean ok = true;
                switch (code[pc]) {
                    case CHAR: if (i < n && t[i] == code[pc + 1]) { i++; pc += 4; } else ok = false; break;
                    case FOLD: if (i < n && (t[i] == code[pc + 1] || t[i] == code[pc + 2])) { i++; pc += 4; } else ok = false; break;
                    case ANY: if (i < n) { i++; pc += 4; } else ok = false; break;
                    case DOT: if (i < n && t[i] != '\n') { i++; pc += 4; } else ok = false; break;
                    case SET: if (i < n && sets.get(code[pc + 1]).has(t[i])) { i++; pc += 4; } else ok = false; break;
                    case JUMP: pc = code[pc + 1]; break;
                    case SPLIT: push(code[pc + 2], i, 0, 0); pc = code[pc + 1]; break;
                    case SAVE: push(-1, code[pc + 1], group[code[pc + 1]], 0); group[code[pc + 1]] = i; pc += 4; break;
                    case KEEP: push(-3, 0, keep, 0); keep = i; pc += 4; break;
                    case MARK: { int m = code[pc + 1] - 20_000; push(-2, m, mark[m], 0); mark[m] = i; pc += 4; break; }
                    case MOVED: if (mark[code[pc + 1] - 20_000] == i) pc += 8; else pc += 4; break;       // out of the loop
                    case START: ok = i == 0; pc += 4; break;
                    case FROM: ok = i == from; pc += 4; break;
                    case LINE: ok = i == 0 || t[i - 1] == '\n'; pc += 4; break;
                    case END: ok = i == n || t[i] == '\n'; pc += 4; break;
                    case LAST: ok = i == n || i == n - 1 && t[i] == '\n'; pc += 4; break;
                    case NEND: ok = i == n; pc += 4; break;
                    case WORD: ok = word(i - 1) != word(i); pc += 4; break;
                    case NOWORD: ok = word(i - 1) == word(i); pc += 4; break;
                    case BACK: {
                        int a = group[2 * code[pc + 1]], b = group[2 * code[pc + 1] + 1];
                        if (a < 0 || b < 0) { ok = false; break; }
                        left -= b - a;
                        ok = s.regionMatches(code[pc + 2] != 0, a, s, i, b - a);
                        i += b - a;
                        pc += 4;
                        break;
                    }
                    case IF: pc = group[2 * code[pc + 3] + 1] >= 0 ? code[pc + 1] : code[pc + 2]; break;
                    case MANY: case ALL: {
                        int one = pc + 4, least = code[pc + 2], most = code[pc + 3], k = i, stop = most < 0 ? n : (int) Math.min(n, (long) i + most);
                        if (code[one] == ANY) k = stop; else while (k < stop && is(one, t[k])) k++;
                        left -= (k - i) / 8;
                        if (k - i < least) { ok = false; break; }
                        if (code[pc] == MANY && k - i > least) push(pc, i + least, k, 1);
                        i = k;
                        pc += 8;
                        break;
                    }
                    case FEW: {
                        int one = pc + 4, least = code[pc + 2], k = 0;
                        while (k < least && i < n && is(one, t[i])) { i++; k++; }
                        if (k < least) { ok = false; break; }
                        if (code[pc + 3] != least) push(pc, i, code[pc + 3] < 0 ? -1 : code[pc + 3] - least, 1);
                        pc += 8;
                        break;
                    }
                    case LOOK: case NOLOOK: case ONCE: {
                        int was = top, e = go(pc + 4, i, -1);
                        if (code[pc] == NOLOOK) { if (e >= 0) { undo(was); ok = false; } }
                        else if (e < 0) ok = false;
                        else { cut(was, true); if (code[pc] == ONCE) i = e; }
                        pc = code[pc + 1];
                        break;
                    }
                    case BEHIND: case NOBEHIND: {
                        int was = top, e = -1;
                        for (int w = code[pc + 2]; w <= code[pc + 3] && e < 0 && w <= i; w++) e = go(pc + 4, i - w, i);
                        if (code[pc] == NOBEHIND) { if (e >= 0) { undo(was); ok = false; } }
                        else if (e < 0) ok = false; else cut(was, true);
                        pc = code[pc + 1];
                        break;
                    }
                    case DONE: if (mustEnd < 0 || i == mustEnd) return i; ok = false; break;
                    case MATCH: return i;
                    default: throw new IllegalStateException("operator " + code[pc]);
                }
                if (ok) continue;
                // the last choice that has another way
                while (true) {
                    if (top <= base) return -1;
                    top -= 4;
                    int a = stack[top], b = stack[top + 1], c = stack[top + 2];
                    if (a == -1) { group[b] = c; continue; }
                    if (a == -2) { mark[b] = c; continue; }
                    if (a == -3) { keep = c; continue; }
                    if (stack[top + 3] == 1 && code[a] == MANY) {      // b: the least, c: where it is now
                        int next = a + 8;
                        c--;
                        if (code[next] == CHAR) { int from = c; while (c >= b && (c >= n || t[c] != code[next + 1])) c--; left -= (from - c) / 8; if (c < b) continue; }
                        if (c > b) { stack[top + 2] = c; top += 4; }
                        i = c;
                        pc = next;
                        break;
                    }
                    if (stack[top + 3] == 1 && code[a] == FEW) {       // b: where it is, c: how many more it may take
                        int next = a + 8, one = a + 4;
                        if (c == 0 || b >= n || !is(one, t[b])) continue;
                        b++;
                        if (c > 0) c--;
                        if (code[next] == CHAR && c < 0) {
                            int want = code[next + 1], from = b;
                            if (code[one] == ANY) { while (b < n && t[b] != want) b++; } else while (b < n && t[b] != want && is(one, t[b])) b++;
                            left -= (b - from) / 8;
                            if (b >= n || t[b] != want) continue;
                        }
                        stack[top + 1] = b; stack[top + 2] = c; top += 4;
                        i = b;
                        pc = next;
                        break;
                    }
                    pc = a;
                    i = b;
                    break;
                }
            }
        }
    }
}
