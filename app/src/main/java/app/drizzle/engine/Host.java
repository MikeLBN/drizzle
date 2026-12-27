// Drizzle, GPL v2.
package app.drizzle.engine;

/** The app around the skins. */
public interface Host {
    Phone phone();
    Fonts fonts();
    /** The screen in the skin's own pixels, which are bigger than the screen's when it's zoomed. */
    int screenWidth(Skin s);
    int screenHeight(Skin s);
    Log log();
    /** Opens the log, or the values of a skin. */
    void about(String page, Skin s);
    /** The skin has to be drawn again. */
    void redraw(Skin s);
    void later(Runnable r, long millis);
    void refresh(Skin s);
    /** A program, drive, address or file a skin wants to open. */
    void run(Skin s, String command, String args);
    /** For bangs that name another skin, which is looked for in the same skins folder first; null when it isn't on the screen. */
    Skin skin(Skin from, String config);
    Iterable<Skin> skins();
    void show(Skin from, String config, String file);
    void hide(Skin from, String config);
    void zoom(Skin s, double percent);
    void loadLayout(String name);
    /** A picture file of the skin, or "" for none, and how it fills the screen. */
    void wallpaper(java.io.File picture, String position);

    // ---- what the rest of Rainmeter needs

    /** Milliseconds that never go back. */
    long millis();
    /** Does something slow away from the screen. */
    void work(Runnable r);

    /** What a skin wants to know from the user. */
    final class Question {
        public String text = "", hint = "";
        public boolean password, numbers, lines;
        /** The most characters, or 0. */
        public int most;
    }
    /** The answer comes later; null when the user closed the window. */
    void ask(Skin s, Question q, java.util.function.Consumer<String> answer);

    /** Moves a skin, in the screen's pixels. */
    void move(Skin s, int x, int y);
    void front(Skin s, boolean on);
    /** Puts a text on the clipboard. */
    void copy(String text);
    /** Opens a skin's file in the editor. */
    void edit(Skin from, String config, String file);
    /** Opens the app. */
    void manage();
    /** Opens the menu of a skin, as holding it does. */
    default void menu(Skin s) { manage(); }
    /** Loads every skin again. */
    void refreshAll();
    /** Plays a sound file, once or until it's stopped with null. */
    void play(java.io.File sound, boolean loop);
    /** A skin shows what is playing, which the user has to allow once. */
    void asksMusic(Skin s);
    /** A skin shows something that needs a permission: "steps", "nearby", "sound" or "notify". */
    default void asks(Skin s, String what) {}
    /** !Android with its words: something the phone does. */
    default void android(Skin s, String section, java.util.List<String> words) {}
}
