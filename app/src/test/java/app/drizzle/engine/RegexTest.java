package app.drizzle.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Random;

/** The expressions of WebParser, IfMatch and Substitute, which Rainmeter leaves to PCRE. */
public class RegexTest {
    /** Expression, text, and what it finds: the whole match and its groups. */
    private static final String[][] CASES = {
            {"abc", "xxabcx", "abc"},
            {"a|b|cd", "xcd", "cd"},
            {"(a|ab)(c|bcd)(d*)", "abcd", "abcd|a|bcd|"},
            {"a*?b", "aaab", "aaab"},
            {"(?U)a.*b", "axbxb", "axb"},
            {"(?U)a.*?b", "axbxb", "axbxb"},
            {"a.*b", "axbxb", "axbxb"},
            {"(?siU)<title>(.*)</title>.*<b>(.*)</b>", "x<TITLE>Hi\nyou</title> zz <b>1</b><b>2</b>", "<TITLE>Hi\nyou</title> zz <b>1</b>|Hi\nyou|1"},
            {"(\\w+) \\1", "say say it", "say say|say"},
            {"(?:ab){2,3}", "abababab", "ababab"},
            {"(?:ab){2,3}?", "abababab", "abab"},
            {"x{2", "ax{2", "x{2"},
            {"[a[b]+", "[ab", "[ab"},
            {"[^]]+", "ab]", "ab"},
            {"[]a]+", "]a", "]a"},
            {"[[:digit:]]+", "a12", "12"},
            {"(?<=\\$)\\d+", "a1 $25", "25"},
            {"(?<!\\$)\\b\\d+", "$25 13", "13"},
            {"foo(?=bar)", "foobaz foobar", "foo"},
            {"foo(?!bar)", "foobar foobaz", "foo"},
            {"(?>a+)ab", "aaab", "no"},
            {"a++b", "aaab", "aaab"},
            {"(a)|(b)", "b", "b||b"},
            {"(a*)*", "aaa", "aaa|"},
            {"(a*)+b", "aaac", "no"},
            {"^$", "", ""},
            {"^b", "a\nb", "no"},
            {"(?m)^b$", "a\nb\nc", "b"},
            {"a$", "a\n", "a"},
            {"(?P<n>x)(?P=n)", "xx", "xx|x"},
            {"(?<n>x)\\k<n>", "xx", "xx|x"},
            {"(?i)straße|ÄB", "äb", "äb"},
            {"\\x41\\x{42}", "AB", "AB"},
            {"a\\Q.*\\Eb", "a.*b", "a.*b"},
            {"(?x) a b # c\n c", "abc", "abc"},
            {"[a-c\\]x]+", "]abcx-", "]abcx"},
            {"(a(b)?)+", "aba", "aba|a|b"},
            {"(?:(a)|b)*", "ab", "ab|a"},
            {"\\d{1,3}(?:,\\d{3})*", "1,234,567", "1,234,567"},
            {"(x)(?(1)y|z)", "xy", "xy|x"},
            {"a\\Kb", "ab", "b"},
            {".", "\n", "no"},
            {"[^\\d\\s]+", "12 ab", "ab"},
            {"(", "x", "bad missing ) at 0"},
            {"*a", "x", "bad nothing to repeat at 0"},
            {"[b-a]", "x", "bad range out of order in character class at 4"},
            {"(?s)^.*(\\d)", "a1b2c", "a1b2|2"},
            {".*?(\\d+)", "ab\ncd12", "cd12|12"},
            {"a??b", "ab", "ab"},
            {"(?:a|b)+?c", "ababc", "ababc"},
            {"\\bfoo\\b", "a foo.", "foo"},
            {"(\\d+)(px|em)?", "12", "12|12"},
            {"(?i)[a-z]+", "ABC", "ABC"},
            {"(?i)k", "\u212a", "no"},
            {"()|x", "x", "|"},
            {"(?:(?:a{2}){2}){2}", "aaaaaaaaa", "aaaaaaaa"},
            {"(a+)+$", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaab", "slow"},
            {"(?=(a+))a*b\\1", "baaabac", "aba|a"},
            {"^(?:(.)c)?a", "xcab", "xca|x"},
            {"(foo|fooba)r", "foobar", "foobar|fooba"},
    };

    private static String found(String p, String s) {
        try {
            Regex.Match m = Regex.of(p).find(s, 0);
            if (m == null) return "no";
            StringBuilder b = new StringBuilder(m.group(0));
            for (int i = 1; i < m.count(); i++) b.append('|').append(m.group(i));
            return b.toString();
        } catch (Regex.Bad e) { return "bad " + e.getMessage(); } catch (Regex.TooMuch e) { return "slow"; }
    }

    @Test public void asPcreDoes() { for (String[] c : CASES) assertEquals(c[0], c[2], found(c[0], c[1])); }

    /** Random expressions that Java understands the same way. */
    @Test public void asJavaDoes() throws Exception {
        Random r = new Random(5);
        String[] at = {"a", "b", "c", ".", "[ab]", "[^a]", "(a)", "(b|c)", "(?:ab|a)", "(a|b)c", "(?=b)", "(?!a)", "\\b", "(?:a?b)", "(c*)a"}, many = {"", "", "", "*", "+", "?", "*?", "+?", "{1,2}", "{2}", "??"};
        for (int i = 0; i < 50_000; i++) {
            StringBuilder p = new StringBuilder(), s = new StringBuilder();
            for (int k = 1 + r.nextInt(5); k > 0; k--) {
                String x = at[r.nextInt(at.length)];
                p.append(x);
                if (!x.startsWith("(?=") && !x.startsWith("(?!") && !x.equals("\\b")) p.append(many[r.nextInt(many.length)]);
                if (r.nextInt(9) == 0) p.append('|');
            }
            for (int k = r.nextInt(9); k > 0; k--) s.append("abc \n".charAt(r.nextInt(10) < 9 ? r.nextInt(3) : 3));
            java.util.regex.Matcher m = java.util.regex.Pattern.compile(p.toString()).matcher(s);
            boolean is = m.find();
            Regex.Match x = Regex.of(p.toString()).find(s.toString(), 0);
            String what = "/" + p + "/ on '" + s + "'";
            assertEquals(what, is, x != null);
            for (int g = 0; is && g <= m.groupCount(); g++) assertEquals(what + " group " + g, m.start(g) + "-" + m.end(g), x.start(g) + "-" + x.end(g));
        }
    }

    @Test(timeout = 20_000) public void bigPages() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 40_000; i++) b.append("<div class=\"row\"><span>").append(i).append("</span></div>\n");
        String page = b + "<temp>21</temp><hum>40</hum>";
        assertEquals("<temp>21</temp><hum>40</hum>|21|40", found("(?siU)<temp>(.*)</temp>.*<hum>(.*)</hum>", page));
        assertTrue(found("(?siU).*<temp>(.*)</temp>.*<hum>(.*)</hum>", page).endsWith("|21|40"));
        assertEquals("no", found("(?siU)<nothere>(.*)</x>", page));
        assertEquals("gives up instead of hanging", "slow", found("(a+)+$", "a".repeat(200) + "b"));
    }
}
