// Drizzle, GPL v2.
package app.drizzle.ui;

import java.io.File;
import java.util.List;
import java.util.function.Consumer;

import app.drizzle.engine.Fonts;
import app.drizzle.engine.Host;
import app.drizzle.engine.Log;
import app.drizzle.engine.Phone;
import app.drizzle.engine.Skin;

/** What is around a skin that is only shown to choose it: it reads the phone, and nothing it does goes anywhere. */
final class Still implements Host {
    final Desktop desk;
    /** Whether it goes on, for the PC's page: then it may load what it shows. */
    private final boolean live;
    Still(Desktop desk) { this(desk, false); }
    Still(Desktop desk, boolean live) { this.desk = desk; this.live = live; }

    @Override public Phone phone() { return desk.phone(); }
    @Override public Fonts fonts() { return desk.fonts(); }
    @Override public Log log() { return desk.log; }
    @Override public int screenWidth(Skin s) { return desk.width; }
    @Override public int screenHeight(Skin s) { return desk.height; }
    @Override public long millis() { return desk.millis(); }
    @Override public Skin skin(Skin from, String config) { return null; }
    @Override public Iterable<Skin> skins() { return List.of(); }

    @Override public void about(String page, Skin s) {}
    @Override public void redraw(Skin s) {}
    @Override public void later(Runnable r, long millis) { if (live) desk.main.postDelayed(r, millis); }
    @Override public void work(Runnable r) { if (live) desk.work(r); }
    @Override public void refresh(Skin s) {}
    @Override public void refreshAll() {}
    @Override public void run(Skin s, String command, String args) {}
    @Override public void show(Skin from, String config, String file) {}
    @Override public void hide(Skin from, String config) {}
    @Override public void zoom(Skin s, double percent) {}
    @Override public void move(Skin s, int x, int y) {}
    @Override public void front(Skin s, boolean on) {}
    @Override public void loadLayout(String name) {}
    @Override public void wallpaper(File picture, String position) {}
    @Override public void ask(Skin s, Question q, Consumer<String> answer) {}
    @Override public void copy(String text) {}
    @Override public void edit(Skin from, String config, String file) {}
    @Override public void manage() {}
    @Override public void play(File sound, boolean loop) {}
    @Override public void asksMusic(Skin s) {}
}
