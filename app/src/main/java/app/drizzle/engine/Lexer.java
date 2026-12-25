// Drizzle, GPL v2. RainLexer, Rainmeter's highlighter for skin files, rewritten in Java (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Colors a line of a skin file. No line depends on the one before it. The word lists are RainLexer's Languages.xml. */
public final class Lexer {
    public static final int DEFAULT = 0, COMMENT = 1, SECTION = 2, OPTION = 3, EQUALS = 4, INVALID = 5, VALUE = 6, BANG = 7, VARIABLE = 8, USER_VARIABLE = 9, DIGITS = 10,
            OLD_OPTION = 11, OLD_VALUE = 12, OLD_BANG = 13, CHARACTER = 14, PIPE = 15, MEASURE = 16, MOUSE = 17;

    private enum State { DEFAULT, COMMENT, SECTION, KEYWORD, OPTION, NOT_KEYWORD, VALUE, DIGITS, BANG, VARIABLE, CHARACTER, MEASURE, MOUSE, LINE_END }

    private static Set<String> set(String s) { return new HashSet<>(Arrays.asList(s.split("\\|"))); }

    /** Options that use | between parts. */
    private static final Set<String> PIPES = set("@inherit|actionlist|blacklist|flags|group|information|inlinesetting|meterstyle|shape|update|whitelist");
    private static final Set<String> SETTERS = set("setoption|setoptiongroup|setvariable|setvariablegroup|setwindowposition|writekeyvalue");
    /** Options with values and more values on the same line, and those values. */
    private static final Set<String> LONG = set("inlinesetting|shape"), LONG_VALUES = set("inlinesetting=case|inlinesetting=color|inlinesetting=characterspacing|inlinesetting=face|inlinesetting=gradientcolor|inlinesetting=italic|"
            + "inlinesetting=none|inlinesetting=oblique|inlinesetting=shadow|inlinesetting=size|inlinesetting=stretch|inlinesetting=strikethrough|"
            + "inlinesetting=typography|inlinesetting=underline|inlinesetting=weight|shape=arc|shape=ellipse|shape=combine|shape=curve|shape=line|shape=path|"
            + "shape=path1|shape=rectangle");
    private static final Set<String> FORMATS = set("format|timestampformat");
    /** Options whose digits aren't numbers. */
    private static final Set<String> TEXTS = set("@include|@inherit|action|author|background|barimage|bitmapimage|blacklist|bothimage|bothimagepath|buttoncommand|buttonimage|captureoverlaycursorname|"
            + "category|configeditor|container|contextaction|contexttitle|counter|cpuexclude|cpuinclude|debug2file|defaultartwork|defaultvalue|description|"
            + "downloadfile|draggroup|drive|errorstring|excludeextensions|extensions|filefilter|finishaction|folder|fontface|formatlocale|group|header|iconpath|id|"
            + "ifaboveaction|ifbelowaction|ifequalaction|iffalseaction|ifmatch|ifmatchaction|ifnotmatchaction|iftrueaction|imagepath|information|initialtext|"
            + "inlinepattern|inputregexp|instructions|jsonpointer|leftmousedoubleclickaction|leftmousedownaction|leftmousedragaction|leftmouseupaction|localfont|"
            + "maskimagename|maskimagepath|measure|measurename|measurename2|meterstyle|middlemousedoubleclickaction|middlemousedownaction|middlemousedragaction|"
            + "middlemouseupaction|mouseactioncursorname|mouseleaveaction|mousemoveaction|mouseoveraction|mousescrolldownaction|mousescrollleftaction|"
            + "mousescrollrightaction|mousescrollupaction|name|numberconversionformat|onaudioendaction|onaudiostartaction|onchangeaction|oncloseaction|"
            + "onconnecterroraction|ondismissaction|ondisplaymetricschange|ondownloaderroraction|ondropaction|ondroppedaction|onenteraction|onfocusaction|"
            + "onleaveaction|onoveraction|onrefreshaction|onregexperroraction|onsubmitaction|onunfocusaction|onupdateaction|onvisibilitychange|onwakeaction|"
            + "outputfile|parameter|parent|path|pathname|perfmoncounter|perfmoninstance|perfmonobject|placeholderfontface|placeholdertext|playerpath|plugin|postfix|"
            + "prefix|primaryimage|primaryimagepath|processname|program|regexp|regexpfilter|regkey|regvalue|rightmousedoubleclickaction|rightmousedownaction|"
            + "rightmousedragaction|rightmouseupaction|scriptfile|secondaryimage|secondaryimagepath|secondarymeasurename|secondsvalue|separator|skinpath|"
            + "startinfolder|string|substitute|svgimage|sysinfodata|timestampformat|timestamplocale|tooltipicon|tooltiptitle|trackchangeaction|traybitmap|"
            + "trayexecutedm|trayexecutedr|trayexecutem|trayexecuter|url|whitelist|wifiinfotype|wildcardsearch|windowclass|windowmessage|windowname|"
            + "x1mousedoubleclickaction|x1mousedownaction|x1mousedragaction|x1mouseupaction|x2mousedoubleclickaction|x2mousedownaction|x2mousedragaction|"
            + "x2mouseupaction");

    private final Set<String> keywords, numbered, choices, values, bangs, variables, oldKeywords, oldValues, oldBangs;

    /** Takes the text of Languages.xml. */
    public Lexer(String xml) {
        Set<String>[] k = lists(xml);
        keywords = k[0]; numbered = k[1]; choices = k[2]; values = k[3]; bangs = k[4]; variables = k[5]; oldKeywords = k[6]; oldValues = k[7]; oldBangs = k[8];
        // Drizzle's own
        keywords.add("drizzleignore");
        choices.add("androidtype");
        for (String t : PhoneInfo.names()) values.add("androidtype=" + Text.low(t));
        values.add("measure=android");
    }

    @SuppressWarnings("unchecked")
    private static Set<String>[] lists(String xml) {
        Set<String>[] k = new Set[9];
        for (int i = 0; i < 9; i++) {
            String start = "<Keywords name=\"" + i + "\">";
            int at = xml.indexOf(start), end = xml.indexOf('<', at + start.length());
            k[i] = at < 0 || end < 0 ? new HashSet<>() : new HashSet<>(Arrays.asList(xml.substring(at + start.length(), end).trim().split("\\s+")));
        }
        return k;
    }

    // ---- one line

    private String s;
    private byte[] out;
    private int from;

    private void to(int i, int style) {
        i = Math.min(i, out.length - 1);
        if (i >= from) { Arrays.fill(out, from, i + 1, (byte) style); from = i + 1; }
    }

    private char at(int i) { return i >= 0 && i < s.length() ? s.charAt(i) : '\0'; }
    private static boolean letter(char c) { return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z'; }
    private static boolean digit(char c) { return c >= '0' && c <= '9'; }
    private static boolean blank(char c) { return c == ' ' || c == '\t'; }
    private static char low(char c) { return c >= 'A' && c <= 'Z' ? (char) (c + 32) : c; }

    /** One of the styles above for each character. */
    public byte[] line(String text) {
        s = text;
        out = new byte[text.length()];
        from = 0;
        State state = State.DEFAULT;
        StringBuilder word = new StringBuilder();
        int digits = 0, valueAt = 0, nestedAt = 0, brackets = 0;
        boolean nested = false, number = true, pipes = false, substitute = false, format = false, plain = false, isLong = false;

        for (int i = 0; i <= s.length(); i++) {
            char ch = i < s.length() ? s.charAt(i) : '\n';
            switch (state) {
                case DEFAULT:
                    if (ch == '\n') to(i, DEFAULT);
                    else if (ch == '[') state = State.SECTION;
                    else if (ch == ';') state = State.COMMENT;
                    else if (blank(ch)) break;
                    else if (letter(ch) || ch == '@') {
                        word.setLength(0);
                        word.append(low(ch));
                        digits = 0;
                        isLong = substitute = format = plain = pipes = false;
                        state = State.KEYWORD;
                    } else state = digit(ch) ? State.NOT_KEYWORD : State.LINE_END;
                    break;

                case COMMENT: to(i, COMMENT); break;

                case SECTION:
                    if (ch == '\n') to(i, DEFAULT);
                    else if (ch == ']') { to(i, SECTION); state = State.LINE_END; }
                    break;

                case KEYWORD:
                    if (ch == '\n') { to(i, DEFAULT); break; }
                    if (ch != '=') {
                        if (word.length() > 126) { state = State.LINE_END; break; }
                        if (digit(ch)) digits++;
                        word.append(low(ch));
                        break;
                    }
                    String key = word.toString().replaceAll("[ \t]+$", "");
                    pipes = PIPES.contains(key);
                    brackets = 0;
                    number = true;
                    if (keywords.contains(key) || key.startsWith("@include")) {
                        substitute = key.equals("substitute");
                        format = FORMATS.contains(key);
                        plain = TEXTS.contains(key);
                        state = State.VALUE;
                        to(i - 1, OPTION);
                        to(i, EQUALS);
                    } else if (choices.contains(key)) {
                        state = State.OPTION;
                        isLong = LONG.contains(key);
                        to(i - 1, oldKeywords.contains(key) ? OLD_OPTION : OPTION);
                        word.setLength(0);
                        word.append(key).append('=');
                        valueAt = word.length();
                        to(i, EQUALS);
                        while (blank(at(i + 1))) i++;
                    } else if (digits > 0) {
                        if (oldKeywords.contains(key)) {
                            plain = TEXTS.contains(key);
                            state = State.VALUE;
                            to(i - 1, OLD_OPTION);
                            to(i, EQUALS);
                            break;
                        }
                        // without its digits: ScaleN, MeasureName2
                        key = key.substring(0, Math.max(0, key.length() - digits));
                        digits = 0;
                        isLong = LONG.contains(key);
                        pipes = PIPES.contains(key);
                        state = isLong ? State.OPTION : State.VALUE;
                        int equals = i;
                        if (numbered.contains(key)) {
                            plain = TEXTS.contains(key);
                            to(i - 1, oldKeywords.contains(key) && !key.equals("command") ? OLD_OPTION : OPTION);
                            if (isLong) {
                                word.setLength(0);
                                word.append(key).append('=');
                                valueAt = word.length();
                                while (blank(at(i + 1))) i++;
                            }
                        } else {
                            pipes = true;
                            to(i - 1, DEFAULT);
                        }
                        to(equals, EQUALS);
                    } else {
                        if (oldKeywords.contains(key)) { to(i - 1, OLD_OPTION); plain = TEXTS.contains(key); }
                        else { to(i - 1, DEFAULT); pipes = true; }
                        to(i, EQUALS);
                        state = State.VALUE;
                    }
                    break;

                case OPTION:
                    if (ch == '#') { word.setLength(0); to(i - 1, DEFAULT); state = State.VARIABLE; break; }
                    if (ch == '[' && at(i + 1) == '#') {
                        nested = true;
                        word.setLength(0);
                        to(i - 1, DEFAULT);
                        nestedAt = i++;
                        state = State.VARIABLE;
                        break;
                    }
                    if (blank(ch) && isLong) pipes = true;
                    if (ch != '\n' && !(blank(ch) && isLong)) {
                        if (word.length() > 126) state = State.LINE_END; else word.append(low(ch));
                        break;
                    }
                    String value = isLong ? word.toString() : word.toString().replaceAll("[ \t]+$", "");
                    state = isLong ? State.VALUE : State.DEFAULT;
                    if (values.contains(value) || LONG_VALUES.contains(value)) to(i - 1, VALUE);
                    else if (oldValues.contains(value)) to(i - 1, OLD_VALUE);
                    else if (value.length() > valueAt && value.charAt(valueAt) == '[' && value.endsWith("]")) to(i - 1, DEFAULT);
                    else { to(i - 1, INVALID); state = State.LINE_END; }
                    to(i, DEFAULT);
                    valueAt = 0;
                    word.setLength(0);
                    break;

                case NOT_KEYWORD:
                    if (ch == '\n') to(i, DEFAULT);
                    else if (ch == '=') { number = true; state = State.VALUE; to(i - 1, DEFAULT); to(i, EQUALS); }
                    break;

                case VALUE:
                    nested = false;
                    switch (ch) {
                        case '#':
                            number = !plain;
                            if (format && at(i - 1) == '%') to(i, DEFAULT);
                            else { word.setLength(0); to(i - 1, DEFAULT); state = State.VARIABLE; }
                            break;
                        case '$': number = !plain; word.setLength(0); to(i - 1, DEFAULT); state = State.MOUSE; break;
                        case '[':
                            number = !plain;
                            switch (at(i + 1)) {
                                case '#': nested = true; word.setLength(0); to(i - 1, DEFAULT); nestedAt = i++; state = State.VARIABLE; break;
                                case '$': nested = true; word.setLength(0); to(i - 1, DEFAULT); nestedAt = i++; state = State.MOUSE; break;
                                case '&': word.setLength(0); to(i - 1, DEFAULT); i++; state = State.MEASURE; break;
                                case '\\':
                                    word.setLength(0);
                                    word.append(low(at(i + 2)) == 'x' ? '0' : ' ');     // what the digits are: hexadecimal or decimal
                                    to(i - 1, DEFAULT);
                                    state = State.CHARACTER;
                                    i++;
                            }
                            break;
                        case '!':
                            if (!letter(at(i + 1)) || format) to(i, DEFAULT);
                            else { word.setLength(0); to(i - 1, DEFAULT); state = State.BANG; }
                            break;
                        case '\n': to(i, DEFAULT); break;
                        case '|':
                            number = !plain;
                            if (pipes && brackets == 0) { to(i - 1, DEFAULT); to(i, PIPE); }
                            break;
                        case '(': brackets++; number = !plain; to(i, DEFAULT); break;
                        default:
                            if (ch == ')') brackets--;
                            if (plain) { to(i, DEFAULT); break; }
                            char before = at(i - 1);
                            if (number && digit(ch) && !letter(before) && before < 128) { to(i - 1, DEFAULT); to(i, DIGITS); state = State.DIGITS; break; }
                            if (letter(ch)) number = false;
                            else if (blank(ch) || "<>:\"/\\|?*]=%$(+-".indexOf(ch) >= 0) number = true;
                            to(i, DEFAULT);
                    }
                    break;

                case DIGITS:
                    if (ch == '\n') { to(i - 1, DIGITS); break; }
                    if ("#[|()".indexOf(ch) >= 0) { state = State.VALUE; to(i - 1, DIGITS); i--; break; }
                    if (ch == '.') { if (!digit(at(i + 1))) { to(i - 1, DIGITS); to(i, DEFAULT); state = State.VALUE; } break; }
                    if (digit(ch)) { to(i, DIGITS); break; }
                    if (letter(ch) || ch > 127) number = false;
                    to(i - 1, DIGITS);
                    state = State.VALUE;
                    break;

                case BANG:
                    if (ch == '#') { word.setLength(0); to(i - 1, DEFAULT); state = State.VARIABLE; break; }
                    if (ch != '\n' && !blank(ch) && ch != '[' && ch != ']') { if (word.length() > 126) state = State.VALUE; else word.append(low(ch)); break; }
                    String bang = word.toString();
                    word.setLength(0);
                    if (bang.startsWith("rainmeter")) bang = bang.substring(9);
                    if (!bangs.contains(bang) && !oldBangs.contains(bang) && bang.startsWith("skin:")) bang = bang.substring(5);
                    if (bangs.contains(bang)) to(i - 1, BANG); else if (oldBangs.contains(bang)) to(i - 1, OLD_BANG);
                    pipes = SETTERS.contains(bang);
                    plain = !pipes;
                    state = State.VALUE;
                    to(i, DEFAULT);
                    break;

                case VARIABLE: case MEASURE: case MOUSE: {
                    char close = state == State.VARIABLE ? '#' : state == State.MOUSE ? '$' : '\0';
                    boolean nestable = close != 0, bare = state == State.MOUSE;      // X=$SkinW needs no brackets
                    String stop = state == State.VARIABLE ? "$[" : bare ? "#[ \t()+-*/,;" : "#$[";
                    if (ch == '\n') {
                        if (bare && !nested && word.length() > 0) variable(state, word, i - 1);
                        to(i, DEFAULT);
                    } else if (nestable && ch == close || ch == ']') {
                        boolean start = nestable && ch == close && nested && at(i - 1) == '[';
                        if (start || ch == ']' && nestable && !nested) {
                            if (start) i--;
                            state = State.VALUE;
                        } else {
                            if (nestable && ch == close && nested) { to(nestedAt, DEFAULT); nested = false; }
                            if (word.length() > 0) variable(state, word, i);
                            state = State.VALUE;
                        }
                    } else if (stop.indexOf(ch) >= 0) {
                        if (bare && !nested && word.length() > 0) variable(state, word, i - 1);
                        i--;
                        state = State.VALUE;
                    } else if (ch == ' ' || (ch == '\'' || ch == '"') && substitute || word.length() > 126) state = State.VALUE;
                    else word.append(low(ch));
                    break;
                }

                case CHARACTER:
                    if (ch == '\n') to(i, DEFAULT);
                    else if (ch == ']') {
                        boolean hex = word.charAt(0) == '0';
                        if (word.length() > (hex ? 2 : 1)) {
                            int v;
                            try { v = Integer.parseInt(word.substring(hex ? 2 : 1), hex ? 16 : 10); } catch (NumberFormatException e) { v = 0xFFFF; }
                            to(i, v < 0xFFFF ? CHARACTER : DEFAULT);
                        }
                        state = State.VALUE;
                    } else if (ch == '[') { i--; state = State.VALUE; }
                    else if (word.length() == 1 && word.charAt(0) == '0') word.append('x');
                    else if (word.length() < 6 && Character.digit(ch, word.charAt(0) == '0' ? 16 : 10) >= 0) word.append(low(ch));
                    else state = State.VALUE;
                    break;

                default: to(i, DEFAULT);
            }
        }
        return out;
    }

    private void variable(State state, StringBuilder word, int end) {
        String v = word.toString();
        word.setLength(0);
        boolean escaped = v.startsWith("*") && v.endsWith("*");
        if (state == State.VARIABLE) to(end, variables.contains(v) ? VARIABLE : escaped ? DEFAULT : USER_VARIABLE);
        else if (state == State.MEASURE) to(end, escaped ? DEFAULT : MEASURE);
        else if (v.matches("mouse[xy](:%)?|input|skin((physical|)[xywh]|zoomed[wh]|zpos|dpifactor|zoomfactor|visible)"
                + "|display(count|virtualscreen(physical)?[xywh]|(device)?\\d*(name|number|dpifactor|(workarea)?(physical)?[xywh]))")) to(end, MOUSE);
    }

    // ---- colors

    /** One of RainLexer's color schemes, from its LexerStyles xml. */
    public static final class Scheme {
        public final int[] color = new int[18];
        public final boolean[] bold = new boolean[18], italic = new boolean[18];
        public int back = 0xFFFFFFFF;

        public Scheme(String xml) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("<WordsStyle [^>]*styleID=\"(\\d+)\" fgColor=\"([0-9A-Fa-f]{6})\" bgColor=\"([0-9A-Fa-f]{6})\"[^>]*fontStyle=\"(\\d)\"").matcher(xml);
            while (m.find()) {
                int i = Integer.parseInt(m.group(1)), style = Integer.parseInt(m.group(4));
                if (i >= color.length) continue;
                color[i] = 0xFF000000 | Integer.parseInt(m.group(2), 16);
                back = 0xFF000000 | Integer.parseInt(m.group(3), 16);
                bold[i] = (style & 1) != 0;
                italic[i] = (style & 2) != 0;
            }
        }
    }
}
