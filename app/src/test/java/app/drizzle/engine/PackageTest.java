package app.drizzle.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class PackageTest {
    private final File skins = Files.createTempDirectory("s").toFile(), layouts = Files.createTempDirectory("l").toFile();
    public PackageTest() throws IOException {}

    /** name, text, name, text ... */
    public static File pack(boolean footer, String... files) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(b)) { for (int i = 0; i < files.length; i += 2) { z.putNextEntry(new ZipEntry(files[i])); z.write(files[i + 1].getBytes(StandardCharsets.UTF_8)); } }
        if (footer) { long n = b.size(); b.write(ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).putLong(n).put((byte) 0).put("RMSKIN\0".getBytes(StandardCharsets.US_ASCII)).array()); }
        File f = File.createTempFile("test", ".rmskin");
        Files.write(f.toPath(), b.toByteArray());
        return f;
    }

    static final String INI = "[rmskin]\nName=My Suite\nAuthor=Me\nVersion=1.2\nLoadType=Skin\nLoad=My\\A\\a.ini\nVariableFiles=My\\@Resources\\v.inc | My\\none.inc\n";
    private String read(String p) throws IOException { return new String(Files.readAllBytes(new File(skins, p).toPath()), StandardCharsets.UTF_8); }

    /** The skins written for the pictures. */
    public static void samples(File to) throws Exception { File f = new File("src/test/skins"); SamplesTest.copy(f.exists() ? f : new File("app/src/test/skins"), to); }

    @Test public void installsAndUpdates() throws Exception {
        for (int i = 1; i < 3; i++) try (Package p = new Package(pack(true, "RMSKIN.ini", INI, "RMSKIN.bmp", "x", "Skins/My/A/a.ini", "version " + i, "Skins\\My\\@Resources\\v.inc", "[Variables]\nX=1\nNew=" + i,
                "Layouts/L/Rainmeter.ini", "[My\\A]\nActive=1", "Plugins/64bit/Foo.dll", "MZ", "Addons/a.exe", "MZ", "Skins/@Vault/x.dll/y", "MZ"))) {
            assertEquals("My Suite", p.name);
            assertEquals("[My]", p.skins.toString());
            assertEquals("[L]", p.layouts.toString());
            assertEquals("[Foo]", p.plugins.toString());
            assertEquals("[My\\A\\a.ini]", p.loadSkins.toString());
            assertNotNull(p.header);
            p.install(skins, layouts);
            assertEquals("version " + i, read("My/A/a.ini"));
            if (i == 1) Files.write(new File(skins, "My/@Resources/v.inc").toPath(), "[Variables]\nX=mine".getBytes());
        }
        assertEquals("the person's value stays", "[Variables]\nX=mine\r\nNew=2", read("My/@Resources/v.inc"));
        assertEquals("version 1", read("@Backup/My/A/a.ini"));
        assertTrue(new File(layouts, "L/Rainmeter.ini").isFile());
        assertFalse("nothing that runs on Windows is written", new File(skins, "@Vault").exists() || new File(skins, "Foo.dll").exists());
    }

    @Test public void addsToASuite() throws Exception {
        for (String n : new String[]{"a", "b"}) try (Package p = new Package(pack(true, "RMSKIN.ini", "[rmskin]\nName=N\nMergeSkins=1", "Skins/My/" + n + "/x.ini", n))) { p.install(skins, layouts); }
        assertEquals("a", read("My/a/x.ini"));
        assertEquals("b", read("my/b/x.ini".replace("my", "My")));
        assertFalse(new File(skins, "@Backup").exists());
    }

    @Test public void oldPackages() throws Exception {
        try (Package p = new Package(pack(false, "Pack/Rainstaller.cfg", "[Rainstaller]\nName=Old\nLaunchType=Load\nLaunchCommand=Old\\a.ini | Old\\b.ini", "Pack/Skins/Old/a.ini", "1", "Pack/Fonts/f.ttf", "F", "Pack/Themes/T/Rainmeter.thm", "[Old]"))) {
            assertEquals(2, p.loadSkins.size());
            p.install(skins, layouts);
        }
        assertEquals("F", read("Old/@Resources/Fonts/f.ttf"));
        assertTrue(new File(layouts, "T/Rainmeter.ini").isFile());
    }

    @Test public void badPackages() throws Exception {
        for (String bad : new String[]{"Skins/My/../../evil.ini", "Skins/My/..\\..\\evil.ini", "Skins/My/C:/evil.ini", "Layouts/../../x/evil.ini"}) {
            assertThrows(bad, IOException.class, () -> { try (Package p = new Package(pack(true, "RMSKIN.ini", INI, "Skins/My/a.ini", "1", bad, "1"))) { p.install(skins, layouts); if (bad.startsWith("Layouts")) throw new IOException("taken for no layout"); } });
        }
        assertFalse(new File(skins.getParentFile(), "evil.ini").exists());
        assertThrows(IOException.class, () -> new Package(pack(false, "readme.txt", "no skins")));
        assertThrows(IOException.class, () -> new Package(pack(true, "Skins/My/a.ini", "no RMSKIN.ini")));
        File cut = pack(true, "RMSKIN.ini", INI, "Skins/My/a.ini", "1");
        byte[] b = Files.readAllBytes(cut.toPath());
        Files.write(cut.toPath(), java.util.Arrays.copyOfRange(b, 10, b.length));
        assertThrows(IOException.class, () -> new Package(cut));
        File junk = File.createTempFile("junk", ".rmskin");
        Files.write(junk.toPath(), new byte[500]);
        assertThrows(IOException.class, () -> new Package(junk));
    }

    @Test public void theSuitesZip() throws Exception {
        File copy = File.createTempFile("suite", ".zip");
        Files.write(copy.toPath(), Files.readAllBytes(Desk.suite().toPath()));
        try (Package p = new Package(copy)) { assertEquals("[HistogramW11]", p.skins.toString()); p.install(skins, layouts); }
        assertTrue(new File(skins, "HistogramW11/@RESOURCES/main.inc").isFile());
    }

    /** For the app's tests: a font under another name. */
    public static byte[] named(byte[] font, String family) throws Exception { return FontFolderTest.named(font, family); }
}
