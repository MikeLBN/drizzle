package app.drizzle.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Each letter stands for a style, a for the first. */
public class LexerTest {
    private final Lexer l;
    public LexerTest() throws Exception { l = new Lexer(text("Languages.xml")); }
    private static String text(String n) throws Exception { return new String(Files.readAllBytes(new File(Desk.assets(), "editor/" + n).toPath()), StandardCharsets.UTF_8); }

    private void is(String line, String styles) { StringBuilder b = new StringBuilder(); for (byte x : l.line(line)) b.append((char) ('a' + x)); assertEquals(line, styles, b.toString()); }

    @Test public void lines() {
        is("[Rainmeter]", "ccccccccccc");
        is("; a comment", "bbbbbbbbbbb");
        is("Update=1000", "ddddddekkkk");
        is("StringAlign=RIGHT", "dddddddddddeggggg");
        is("StringAlign=Wrong", "dddddddddddefffff");
        is("DrizzleIgnore=A", "dddddddddddddea");
        is("AndroidType=Light", "dddddddddddeggggg");
        is("AndroidType=Wrong", "dddddddddddefffff");
        is("InlineSetting2=Size | #FontSize#", "ddddddddddddddeggggapajjjjjjjjjj");
        is("X=(#Width#-10)", "deajjjjjjjakka");
        is("W=[&Measure:%]", "deqqqqqqqqqqqq");
        is("Text=[\\8364] $MouseX$", "ddddeoooooooarrrrrrrr");
        is("A=[!Refresh][", "aeahhhhhhhhaa".replaceFirst("ae", "ae"));
        is("", "");
        is("[", "a");
    }

    /** No file of the suite may stop it, whatever is in it. */
    @Test public void theSuite() throws Exception {
        for (File d : new Desk().files.dir.listFiles()[0].listFiles()) for (File f : d.listFiles()) for (String s : Ini.decode(Ini.bytes(f)).text.split("\r?\n")) assertEquals(s.length(), l.line(s).length);
    }

    @Test public void schemes() throws Exception {
        Lexer.Scheme s = new Lexer.Scheme(text("LexerStyles-Zenburn.xml")), d = new Lexer.Scheme(text("LexerStyles-Default.xml"));
        assertEquals(0xFF3F3F3F, s.back);
        assertEquals(0xFF8CD0D3, s.color[Lexer.SECTION]);
        assertTrue(s.bold[Lexer.SECTION] && s.italic[Lexer.COMMENT]);
        assertEquals(0xFFFFFFFF, d.back);
        for (int i = 0; i < 18; i++) assertTrue("style " + i, s.color[i] != 0 && d.color[i] != 0);
        Lexer.Scheme own = new Lexer.Scheme(text("LexerStyles-Drizzle.xml"));
        for (int i = 0; i < 18; i++) assertTrue("readable, style " + i, (light(own.color[i]) + .05) / (light(own.back) + .05) >= 5);
    }
    private static double light(int c) {
        double l = 0, by[] = {.2126, .7152, .0722};
        for (int i = 0; i < 3; i++) { double x = (c >> 16 - 8 * i & 255) / 255.0; l += by[i] * (x <= .03928 ? x / 12.92 : Math.pow((x + .055) / 1.055, 2.4)); }
        return l;
    }
}
