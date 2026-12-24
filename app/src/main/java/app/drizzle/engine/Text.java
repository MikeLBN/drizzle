// Drizzle, GPL v2. Rules worked out from Rainmeter's source (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import java.util.Locale;

/** Small string helpers with the same rules as the C functions Rainmeter uses. */
public final class Text {
    private Text() {}

    public static String low(String s) { return s.toLowerCase(Locale.ROOT); }

    /** Trims every character at or below a space, as Windows does with ini files. */
    public static String trim(String s) { return s.trim(); }

    /** One surrounding pair of double or single quotes is not part of a value. */
    public static String unquote(String s) {
        if (s.length() > 1) {
            char a = s.charAt(0), b = s.charAt(s.length() - 1);
            if (a == b && (a == '"' || a == '\'')) return s.substring(1, s.length() - 1);
        }
        return s;
    }

    /** The number a string starts with (wcstod), or def when it starts with none. */
    public static double number(String s, double def) {
        int i = 0, n = s.length();
        while (i < n && Character.isWhitespace(s.charAt(i))) i++;
        int start = i;
        if (i < n && (s.charAt(i) == '+' || s.charAt(i) == '-')) i++;
        int digits = 0;
        while (i < n && isDigit(s.charAt(i))) { i++; digits++; }
        if (i < n && s.charAt(i) == '.') {
            i++;
            while (i < n && isDigit(s.charAt(i))) { i++; digits++; }
        }
        if (digits == 0) return def;
        if (i < n && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
            int j = i + 1;
            if (j < n && (s.charAt(j) == '+' || s.charAt(j) == '-')) j++;
            int k = j;
            while (k < n && isDigit(s.charAt(k))) k++;
            if (k > j) i = k;
        }
        return Double.parseDouble(s.substring(start, i));
    }

    /** The whole number a string starts with (wcstol), or def when it starts with none. */
    public static int whole(String s, int def) {
        int i = 0, n = s.length();
        while (i < n && Character.isWhitespace(s.charAt(i))) i++;
        boolean minus = false;
        if (i < n && (s.charAt(i) == '+' || s.charAt(i) == '-')) minus = s.charAt(i++) == '-';
        long v = 0;
        int start = i;
        while (i < n && isDigit(s.charAt(i))) {
            v = v * 10 + (s.charAt(i++) - '0');
            if (v > Integer.MAX_VALUE) return def;
        }
        return i == start ? def : (int) (minus ? -v : v);
    }

    static boolean isDigit(char c) { return c >= '0' && c <= '9'; }

    /** A number with a fixed count of decimals, always with a point. */
    public static String fixed(double v, int decimals) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return "0";
        return new java.math.BigDecimal(v).setScale(Math.max(0, decimals), java.math.RoundingMode.HALF_EVEN).toPlainString();
    }

    /** "1.500" to "1.5" and "2.000" to "2". */
    public static String dropZeros(String s) {
        int i = s.length() - 1;
        while (i >= 0 && s.charAt(i) == '0') i--;
        if (i >= 0 && s.charAt(i) == '.') i--;
        return s.substring(0, i + 1);
    }

    static boolean starts(String s, int at, String what) { return s.regionMatches(true, at, what, 0, what.length()); }
}
