package app.drizzle.engine;

import android.graphics.Bitmap;
import android.graphics.Canvas;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Holds skins for tests: the default suite unpacked into a new folder, or nothing but what a test writes. */
class Desk implements Host {
    final FakePhone phone = new FakePhone();
    final app.drizzle.engine.Files files;
    Fonts fonts = fonts();
    final List<Skin> skins = new ArrayList<>();
    final Log log;
    { try { log = new Log(File.createTempFile("log", ".log")); } catch (IOException e) { throw new RuntimeException(e); } }
    final List<String> ran = new ArrayList<>();
    final List<Runnable> later = new ArrayList<>();
    int redraws, refreshes;

    static File suite() {
        for (String p : new String[]{"src/main/assets/Defaults/HistogramW11.zip", "app/src/main/assets/Defaults/HistogramW11.zip"}) if (new File(p).exists()) return new File(p);
        throw new IllegalStateException("HistogramW11.zip not found from " + new File(".").getAbsolutePath());
    }

    Desk() throws IOException { this(true); }

    Desk(boolean unpack) throws IOException {
        File dir = Files.createTempDirectory("skins").toFile();
        files = new app.drizzle.engine.Files(dir, Files.createTempDirectory("cache").toFile());
        if (unpack) try (ZipInputStream z = new ZipInputStream(new FileInputStream(suite()))) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                File f = new File(dir, e.getName());
                if (e.isDirectory()) { f.mkdirs(); continue; }
                f.getParentFile().mkdirs();
                Files.write(f.toPath(), Ini.bytes(z));
            }
        }
    }

    Skin open(String config, String file) throws IOException {
        Skin s = new Skin(this, files, config, file);
        skins.add(s);
        return s;
    }

    Skin w11(String config, String file) throws IOException { return open("HistogramW11\\" + config, file); }

    /** A one-file skin written for a test. */
    Skin write(String text) throws IOException {
        File d = new File(files.dir, "Test");
        d.mkdirs();
        Files.write(new File(d, "t.ini").toPath(), text.getBytes("UTF-8"));
        return open("Test", "t.ini");
    }

    /** A file next to it. */
    File put(String name, byte[] data) throws IOException {
        File f = new File(files.dir, "Test/" + name);
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), data);
        return f;
    }

    /** Runs what came back from behind the scenes, and what is due after so many milliseconds. */
    void settle(long ms) {
        for (int i = 0; i < 10_000; i++) {
            Later next = null;
            for (Later l : waiting) if (l.at <= now + ms && (next == null || l.at < next.at)) next = l;
            if (next == null) { now += ms; return; }
            waiting.remove(next);
            ms -= Math.max(0, next.at - now);
            now = Math.max(now, next.at);
            next.r.run();
        }
        throw new IllegalStateException("never settles");
    }
    static final class Later { Runnable r; long at; }
    final List<Later> waiting = new ArrayList<>();
    long now = 1000;
    /** What a skin asked the user, and where the answer goes. */
    Question question;
    java.util.function.Consumer<String> answer;

    static Bitmap picture(Skin s, float scale, int back) {
        Bitmap b = Bitmap.createBitmap((int) Math.ceil(s.width * scale), (int) Math.ceil(s.height * scale), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(back);
        c.scale(scale, scale);
        s.draw(c);
        return b;
    }

    static void save(Bitmap b, String name) throws IOException {
        File dir = new File("build/pictures");
        dir.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Override public Phone phone() { return phone; }
    static File assets() { return suite().getParentFile().getParentFile(); }
    @Override public Fonts fonts() { if (fonts == null) fonts = new Fonts(List.of(), new File(assets(), "fonts")); return fonts; }
    @Override public int screenWidth(Skin s) { return 1080; }
    @Override public int screenHeight(Skin s) { return 2400; }
    @Override public void zoom(Skin s, double percent) { ran.add("zoom " + percent); }
    @Override public void loadLayout(String name) { ran.add("layout " + name); }
    @Override public void wallpaper(File picture, String position) { ran.add("wallpaper " + picture.getName() + " " + position); }
    @Override public Log log() { return log; }
    @Override public void about(String page, Skin s) { ran.add("about " + page + (s == null ? "" : " " + s.config)); }
    @Override public void redraw(Skin s) { redraws++; }
    @Override public void later(Runnable r, long ms) { later.add(r); Later l = new Later(); l.r = r; l.at = now + ms; waiting.add(l); }
    @Override public void refresh(Skin s) { refreshes++; }
    @Override public void run(Skin s, String c, String a) { ran.add(a.isEmpty() ? c : c + " " + a); }
    @Override public Skin skin(Skin from, String c) { return skin(c); }
    Skin skin(String c) { for (Skin s : skins) if (s.config.equalsIgnoreCase(c)) return s; return null; }
    @Override public Iterable<Skin> skins() { return skins; }
    @Override public void show(Skin from, String c, String f) { ran.add("show " + c + " " + f); }
    @Override public void hide(Skin from, String c) { ran.add("hide " + c); }
    @Override public long millis() { return now; }
    @Override public void work(Runnable r) { r.run(); }
    @Override public void ask(Skin s, Question q, java.util.function.Consumer<String> a) { question = q; answer = a; }
    @Override public void move(Skin s, int x, int y) { s.x = x; s.y = y; ran.add("move " + x + " " + y); }
    @Override public void front(Skin s, boolean on) { ran.add("front " + on); }
    @Override public void copy(String t) { ran.add("copy " + t); }
    @Override public void edit(Skin from, String c, String f) { ran.add("edit " + c + " " + f); }
    @Override public void manage() { ran.add("manage"); }
    @Override public void refreshAll() { ran.add("refresh all"); }
    @Override public void play(File f, boolean loop) { ran.add(f == null ? "silence" : (loop ? "loop " : "play ") + f.getName()); }
    @Override public void asksMusic(Skin s) { ran.add("asks music"); }
    @Override public void android(Skin s, String section, List<String> words) { ran.add("!Android " + String.join(" ", words)); }
    @Override public void asks(Skin s, String what) { ran.add("asks " + what); }
}
