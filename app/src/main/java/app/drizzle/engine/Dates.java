// Drizzle, GPL v2. Follows Rainmeter's DateTimeParser and MeasureTime (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.time.zone.ZoneOffsetTransition;
import java.util.Locale;

/** Reads dates that a skin gives as text, by formats like "%Y-%m-%dT%H:%M:%SZ". */
final class Dates {
    private Dates() {}
    static final class Bad extends Exception { Bad(String m) { super(m, null, false, false); } }

    private static final class Read {
        final String s; int i, year = 1900, month = 1, day = 1, hour, minute, second, dayOfYear, century = -1;
        Boolean pm; Integer offset; Long epoch;
        final Locale l;
        Read(String s, Locale l) { this.s = s; this.l = l; }
        void space() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
        int number(int most, int low, int high) throws Bad {
            space();
            int from = i, v = 0;
            while (i < s.length() && i - from < most && Text.isDigit(s.charAt(i))) v = v * 10 + s.charAt(i++) - '0';
            if (i == from || v < low || v > high) throw new Bad("Parsing error");
            return v;
        }
        int name(int count, java.util.function.IntFunction<String[]> names) throws Bad {
            space();
            int best = -1, len = 0;
            for (int k = 0; k < count; k++) for (String n : names.apply(k)) if (n.length() > len && s.regionMatches(true, i, n, 0, n.length())) { best = k; len = n.length(); }
            if (best < 0) throw new Bad("Parsing error");
            i += len;
            return best;
        }
        void format(String f) throws Bad {
            for (int k = 0; k < f.length(); k++) {
                char c = f.charAt(k);
                if (Character.isWhitespace(c)) { space(); continue; }
                if (c != '%' || k + 1 >= f.length()) { if (i >= s.length() || Character.toLowerCase(s.charAt(i)) != Character.toLowerCase(c)) throw new Bad("Parsing error"); i++; continue; }
                c = f.charAt(++k);
                if ((c == '#' || c == 'E' || c == 'O') && k + 1 < f.length()) c = f.charAt(++k);
                switch (c) {
                    case 'Y': { boolean minus = i < s.length() && s.charAt(i) == '-'; if (minus) i++; year = number(4, 0, 9999) * (minus ? -1 : 1); break; }
                    case 'y': { int y = number(2, 0, 99); year = y < 69 ? 2000 + y : 1900 + y; break; }
                    case 'C': century = number(2, 0, 99); break;
                    case 'm': month = number(2, 1, 12); break;
                    case 'd': case 'e': day = number(2, 1, 31); break;
                    case 'j': dayOfYear = number(3, 1, 366); break;
                    case 'H': hour = number(2, 0, 23); break;
                    case 'I': hour = number(2, 1, 12) % 12; if (pm == null) pm = false; break;
                    case 'M': minute = number(2, 0, 59); break;
                    case 'S': second = Math.min(59, number(2, 0, 60)); if (i < s.length() && (s.charAt(i) == '.' || s.charAt(i) == ',') && k + 1 < f.length() && f.charAt(k + 1) != s.charAt(i)) { i++; while (i < s.length() && Text.isDigit(s.charAt(i))) i++; } break;
                    case 'p': pm = name(2, n -> new String[]{n == 0 ? "AM" : "PM"}) == 1; break;
                    case 'b': case 'B': case 'h': month = 1 + name(12, n -> new String[]{Month.of(n + 1).getDisplayName(TextStyle.SHORT, l), Month.of(n + 1).getDisplayName(TextStyle.FULL, l), Month.of(n + 1).getDisplayName(TextStyle.FULL_STANDALONE, l)}); break;
                    case 'a': case 'A': name(7, n -> new String[]{java.time.DayOfWeek.of(n + 1).getDisplayName(TextStyle.SHORT, l), java.time.DayOfWeek.of(n + 1).getDisplayName(TextStyle.FULL, l)}); break;
                    case 'u': number(1, 1, 7); break;
                    case 'w': number(1, 0, 6); break;
                    case 'U': case 'W': case 'V': number(2, 0, 53); break;
                    case 'D': case 'x': format("%m/%d/%y"); break;
                    case 'F': format("%Y-%m-%d"); break;
                    case 'T': case 'X': format("%H:%M:%S"); break;
                    case 'R': format("%H:%M"); break;
                    case 'r': format("%I:%M:%S %p"); break;
                    case 'c': format("%a %b %e %H:%M:%S %Y"); break;
                    case 'n': case 't': space(); break;
                    case 's': { space(); int from = i; while (i < s.length() && Text.isDigit(s.charAt(i))) i++; if (from == i || i - from > 12) throw new Bad("Parsing error"); epoch = Long.parseLong(s.substring(from, i)); break; }
                    case 'z': case 'Z': zone(); break;
                    case '%': if (i >= s.length() || s.charAt(i++) != '%') throw new Bad("Parsing error"); break;
                    default: throw new Bad("Invalid TimeStampFormat");
                }
            }
        }
        void zone() throws Bad {
            space();
            if (i < s.length() && (s.charAt(i) == '+' || s.charAt(i) == '-')) {
                int sign = s.charAt(i++) == '-' ? -1 : 1, h = number(2, 0, 18);
                if (i < s.length() && s.charAt(i) == ':') i++;
                int m = i < s.length() && Text.isDigit(s.charAt(i)) ? number(2, 0, 59) : 0;
                offset = sign * (h * 60 + m);
                return;
            }
            int from = i;
            while (i < s.length() && Character.isLetter(s.charAt(i))) i++;
            String n = s.substring(from, i).toUpperCase(Locale.ROOT);
            String known = " Z:0 UT:0 UTC:0 GMT:0 EST:-300 EDT:-240 CST:-360 CDT:-300 MST:-420 MDT:-360 PST:-480 PDT:-420 CET:60 CEST:120 BST:60 WET:0 WEST:60 EET:120 EEST:180 MSK:180 ";
            int k = known.indexOf(" " + n + ":");
            if (n.isEmpty() || k < 0) throw new Bad("Invalid time zone in TimeStamp");
            offset = Text.whole(known.substring(k + n.length() + 2), 0);
        }
    }

    /** Seconds since 1601. A time zone in the text turns it into the phone's own time. */
    static double parse(String s, String format, Locale l) throws Bad {
        Read r = new Read(s.trim(), l);
        r.format(format.equalsIgnoreCase("locale-date") ? "%x" : format.equalsIgnoreCase("locale-time") ? "%X" : format);
        try {
            LocalDateTime t;
            if (r.epoch != null) t = LocalDateTime.ofEpochSecond(r.epoch, 0, ZoneOffset.UTC);
            else {
                if (r.century >= 0) r.year = r.century * 100 + Math.floorMod(r.year, 100);
                if (r.pm != null && r.pm && r.hour < 12) r.hour += 12;
                LocalDate d = r.dayOfYear > 0 ? LocalDate.ofYearDay(r.year, r.dayOfYear) : LocalDate.of(r.year, r.month, r.day);
                t = d.atTime(r.hour, r.minute, r.second);
                if (r.offset != null) t = t.atOffset(ZoneOffset.ofTotalSeconds(r.offset * 60)).atZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalDateTime();
            }
            return t.toEpochSecond(ZoneOffset.UTC) + Measures.Time.SINCE_1601;
        } catch (DateTimeException e) { throw new Bad("Parsing error"); }
    }

    /** When summer time begins or ends: "DSTStart2026", "DSTEnd2026", "DSTNextStart", "DSTNextEnd". Null where there is none. */
    static ZonedDateTime change(ZonedDateTime now, String which) {
        boolean start = which.toLowerCase(Locale.ROOT).contains("start"), next = Text.starts(which, 0, "DSTNext");
        int year = next ? now.getYear() : Text.whole(which.replaceAll("^\\D+", ""), now.getYear());
        java.time.zone.ZoneRules rules = now.getZone().getRules();
        java.time.Instant at = next ? now.toInstant() : LocalDate.of(year, 1, 1).atStartOfDay(now.getZone()).toInstant();
        for (int i = 0; i < 4; i++) {
            ZoneOffsetTransition t = rules.nextTransition(at);
            if (t == null || !next && t.getDateTimeBefore().getYear() > year) return null;
            if (t.isGap() == start) return t.getDateTimeBefore().atZone(ZoneOffset.UTC);
            at = t.getInstant();
        }
        return null;
    }
}
