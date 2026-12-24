package app.drizzle.engine;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class IniTest {
    @Test public void everyFileOfTheSuiteSurvives() throws Exception {
        int files = 0;
        try (ZipInputStream z = new ZipInputStream(new FileInputStream(Desk.suite()))) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                if (e.isDirectory()) continue;
                if (!e.getName().endsWith(".ini") && !e.getName().endsWith(".inc")) continue;
                byte[] b = Ini.bytes(z);
                assertArrayEquals(e.getName(), b, Ini.encode(Ini.decode(b)));
                assertTrue(e.getName(), Ini.decode(b).text.contains("["));
                files++;
            }
        }
        assertEquals(26, files);
    }

    @Test public void encodings() {
        assertEquals("•", Ini.decode("•".getBytes(StandardCharsets.UTF_8)).text);
        assertEquals("•", Ini.decode(new byte[]{(byte) 0x95}).text);
        assertEquals("•", Ini.decode(new byte[]{(byte) 0xFF, (byte) 0xFE, 0x22, 0x20}).text);
    }

    @Test public void parts() {
        List<String> got = new ArrayList<>();
        Ini.parse("mode:config;\r\n[A]\r\nX = 1 \n;c=2\nT=\" hi \"\n [ B ]\nk='v'\nS=\"a\":\"b\"", new Ini.Visitor() {
            @Override public void section(String n) { got.add("[" + n + "]"); }
            @Override public void option(String k, String v) { got.add(k + "=" + v); }
        });
        assertEquals("[[A], X=1, T= hi , [B], k=v, S=a\":\"b]", got.toString());
    }

    @Test public void writing() {
        String s = "[Rainmeter]\r\nA=1\r\n\r\n[Variables]\r\n;AS=9\r\nAS=0\r\n\r\n[m1]\r\nX=1";
        assertEquals(s.replace("AS=0", "AS=1"), Ini.set(s, "variables", "as", "1"));
        assertEquals(s.replace("A=1\r\n", "A=1\r\nB=2\r\n"), Ini.set(s, "Rainmeter", "B", "2"));
        assertEquals(s + "\r\nY=2\r\n", Ini.set(s, "m1", "Y", "2"));
        assertEquals(s + "\r\n[New]\r\nY=2\r\n", Ini.set(s, "New", "Y", "2"));
    }
}
