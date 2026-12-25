// Drizzle, GPL v2.
package app.drizzle.engine;

/** What is playing on the phone, for NowPlaying. */
public interface Music {
    /** Whether Android lets the app see it. */
    boolean allowed();
    /** Whether the phone plays something now. Android tells that to every app. */
    boolean sounding();
    /** Whether there is a player with something in it. */
    boolean active();
    /** The player's name, "" when there is none. */
    String player();
    /** The address of what is playing, or "". */
    String file();
    /** What the player can do now: "play", "next", "previous", "seek", "rate". */
    boolean can(String what);
    /** "" when the player doesn't tell. */
    String title();
    String artist();
    String album();
    String genre();
    /** The cover as a picture file, or "". */
    String cover();
    /** Seconds. */
    int duration();
    int position();
    /** 0 stopped, 1 playing, 2 paused. */
    int state();
    /** 0 to 5. */
    int rating();
    int number();
    int year();
    boolean shuffle();
    boolean repeat();
    /** Goes up with each new track. */
    int tracks();

    void play();
    void pause();
    void stop();
    void next();
    void previous();
    void seek(int seconds);
    void rate(int stars);
    void shuffle(boolean on);
    void repeat(boolean on);
    /** Opens the player, or the page where the user can allow all of this. */
    void open();
    /** Works without being allowed anything: "playpause", "nexttrack", "prevtrack", "stop", "play", "pause". */
    void key(String name);
    /** Where the last of these went, for the log. */
    String to();
}
