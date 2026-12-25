// Drizzle, GPL v2.
package app.drizzle.phone;

import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.Rating;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.KeyEvent;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

import app.drizzle.engine.Files;
import app.drizzle.engine.Music;

/** What is playing, from the player Android has as the current one. Nothing here runs before a skin asks. */
public final class AndroidMusic implements Music {
    private final Context c;
    private final ComponentName access;
    private final File covers;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<MediaController> players = new ArrayList<>();
    private MediaController now;
    private MediaMetadata data;
    private PlaybackState state;
    private String cover = "", track = "";
    private int tracks, coverNumber;
    private boolean listening, shuffle, repeat, allowed;
    private long asked = -1;

    AndroidMusic(Context c, File covers) { this.c = c; this.covers = covers; access = new ComponentName(c, MusicAccess.class); MusicAccess.given = () -> { asked = -1; news.run(); }; }

    /** Runs when another song plays, or when it stops or goes on. */
    Runnable news = () -> { };
    private boolean played;

    @Override public boolean allowed() {
        long t = SystemClock.uptimeMillis();
        if (asked < 0 || t - asked > 2000) { asked = t; allowed = c.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(access); }
        if (allowed && !listening) listen();
        if (!allowed) listening = false;
        return allowed;
    }

    private final MediaSessionManager.OnActiveSessionsChangedListener changed = this::sessions;

    private void listen() {
        MediaSessionManager m = c.getSystemService(MediaSessionManager.class);
        try {
            m.removeOnActiveSessionsChangedListener(changed);
            m.addOnActiveSessionsChangedListener(changed, access, main);
            sessions(m.getActiveSessions(access));
            listening = true;
        } catch (SecurityException e) { allowed = false; }
    }

    private final MediaController.Callback events = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState s) { pick(); }
        @Override public void onMetadataChanged(MediaMetadata m) { pick(); }
        @Override public void onSessionDestroyed() { pick(); }
    };

    private void sessions(List<MediaController> l) {
        for (MediaController p : players) p.unregisterCallback(events);
        players.clear();
        if (l != null) players.addAll(l);
        for (MediaController p : players) p.registerCallback(events, main);
        pick();
    }

    private static boolean plays(MediaController p) { PlaybackState s = p.getPlaybackState(); return s != null && (s.getState() == PlaybackState.STATE_PLAYING || s.getState() == PlaybackState.STATE_BUFFERING); }

    /** The one that plays, else the one Android has first. */
    private void pick() {
        MediaController best = null;
        for (MediaController p : players) if (plays(p)) { best = p; break; }
        if (best == null && now != null) for (MediaController p : players) if (p.getSessionToken().equals(now.getSessionToken())) best = p;
        if (best == null && !players.isEmpty()) best = players.get(0);
        now = best;
        data = now == null ? null : now.getMetadata();
        state = now == null ? null : now.getPlaybackState();
        String t = data == null ? "" : text(MediaMetadata.METADATA_KEY_TITLE) + "\n" + artist() + "\n" + album() + "\n" + duration();
        boolean plays = now != null && plays(now), other = !t.equals(track) || plays != played;
        played = plays;
        if (!t.equals(track)) { track = t; tracks++; }
        if (other) news.run();
        makeCover();
    }

    @Override public boolean sounding() { return c.getSystemService(AudioManager.class).isMusicActive(); }

    private String text(String key) { CharSequence s = data == null ? null : data.getText(key); return s == null ? "" : s.toString(); }
    private String first(String... keys) { for (String k : keys) { String s = text(k); if (!s.isEmpty()) return s; } return ""; }

    /** Some players are there all day with nothing in them. */
    @Override public boolean active() { return now != null && (plays(now) || !title().isEmpty() || !artist().isEmpty()); }
    @Override public String player() {
        if (now == null) return "";
        try { return c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(now.getPackageName(), 0)).toString(); }
        catch (android.content.pm.PackageManager.NameNotFoundException e) { return now.getPackageName(); }
    }
    @Override public String file() { return first("android.media.metadata.MEDIA_URI"); }
    @Override public boolean can(String what) {
        long a = state == null ? 0 : state.getActions();
        switch (what) {
            case "play": return (a & (PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE)) != 0;
            case "next": return (a & PlaybackState.ACTION_SKIP_TO_NEXT) != 0;
            case "previous": return (a & PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0;
            case "seek": return (a & PlaybackState.ACTION_SEEK_TO) != 0;
            default: return (a & PlaybackState.ACTION_SET_RATING) != 0;
        }
    }
    @Override public String title() { return first(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE); }
    @Override public String artist() { return first(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_AUTHOR, MediaMetadata.METADATA_KEY_WRITER, MediaMetadata.METADATA_KEY_COMPOSER, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE); }
    @Override public String album() { return first(MediaMetadata.METADATA_KEY_ALBUM); }
    @Override public String genre() { return first(MediaMetadata.METADATA_KEY_GENRE); }
    @Override public int duration() { return data == null ? 0 : (int) Math.max(0, data.getLong(MediaMetadata.METADATA_KEY_DURATION) / 1000); }
    @Override public int number() { return data == null ? 0 : (int) data.getLong(MediaMetadata.METADATA_KEY_TRACK_NUMBER); }
    @Override public int year() {
        if (data == null) return 0;
        long y = data.getLong(MediaMetadata.METADATA_KEY_YEAR);
        if (y > 0) return (int) y;
        String d = text(MediaMetadata.METADATA_KEY_DATE);
        return d.matches("\\d{4}.*") ? Integer.parseInt(d.substring(0, 4)) : 0;
    }
    @Override public int position() {
        if (state == null) return 0;
        long p = state.getPosition();
        if (state.getState() == PlaybackState.STATE_PLAYING && state.getLastPositionUpdateTime() > 0) p += (long) ((SystemClock.elapsedRealtime() - state.getLastPositionUpdateTime()) * state.getPlaybackSpeed());
        int s = (int) Math.max(0, p / 1000);
        return duration() > 0 ? Math.min(s, duration()) : s;
    }
    @Override public int state() {
        if (state == null || !active()) return 0;
        switch (state.getState()) {
            case PlaybackState.STATE_PAUSED: return 2;
            case PlaybackState.STATE_NONE: case PlaybackState.STATE_STOPPED: case PlaybackState.STATE_ERROR: return 0;
            default: return 1;
        }
    }
    @Override public int rating() {
        Rating r = data == null ? null : data.getRating(MediaMetadata.METADATA_KEY_USER_RATING);
        if (r == null && data != null) r = data.getRating(MediaMetadata.METADATA_KEY_RATING);
        if (r == null || !r.isRated()) return 0;
        switch (r.getRatingStyle()) {
            case Rating.RATING_HEART: return r.hasHeart() ? 5 : 0;
            case Rating.RATING_THUMB_UP_DOWN: return r.isThumbUp() ? 5 : 1;
            case Rating.RATING_PERCENTAGE: return Math.round(r.getPercentRating() / 20);
            default: return Math.round(r.getStarRating());
        }
    }
    @Override public boolean shuffle() { return shuffle; }
    @Override public boolean repeat() { return repeat; }
    @Override public int tracks() { return tracks; }

    // ---- the cover

    private Object coverOf;
    @Override public String cover() { return cover; }

    private void makeCover() {
        Bitmap b = null;
        String uri = "";
        if (data != null) {
            for (String k : new String[]{MediaMetadata.METADATA_KEY_ALBUM_ART, MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_DISPLAY_ICON}) if (b == null) b = data.getBitmap(k);
            uri = first(MediaMetadata.METADATA_KEY_ALBUM_ART_URI, MediaMetadata.METADATA_KEY_ART_URI, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI);
        }
        Object key = track + "\n" + (b == null ? uri : b.getWidth() + "x" + b.getHeight() + " " + b.getGenerationId());
        if (key.equals(coverOf)) return;
        coverOf = key;
        if (b == null && !uri.matches("(content|android\\.resource|https)://.*")) { keep("", key); return; }
        Bitmap picture = b;
        String from = uri, name = "cover" + ++coverNumber + ".png";
        new Thread(() -> {
            File f = new File(covers, name);
            covers.mkdirs();
            boolean ok = false;
            try (OutputStream out = new FileOutputStream(f)) {
                if (picture != null) ok = picture.compress(Bitmap.CompressFormat.PNG, 100, out);
                else try (InputStream in = from.startsWith("https:") ? web(from) : c.getContentResolver().openInputStream(Uri.parse(from))) {
                    byte[] buffer = new byte[16384];
                    int all = 0;
                    for (int n; in != null && (n = in.read(buffer)) > 0 && (all += n) < 20_000_000; ) out.write(buffer, 0, n);
                    ok = all > 0;
                }
            } catch (IOException | RuntimeException e) { ok = false; }
            boolean good = ok;
            main.post(() -> { if (good) keep(Files.CACHE + name, key); else { f.delete(); keep("", key); } });
        }, "cover").start();
    }

    /** Some players only say where the cover is on the web. */
    private static InputStream web(String from) throws IOException {
        java.net.URLConnection k = new java.net.URL(from).openConnection();
        k.setConnectTimeout(10_000);
        k.setReadTimeout(10_000);
        return k.getInputStream();
    }

    private void keep(String path, Object key) {
        String old = key.equals(coverOf) ? cover : path;
        if (key.equals(coverOf)) cover = path;
        // the skins may still draw the old one for a moment
        if (old.startsWith(Files.CACHE)) main.postDelayed(() -> new File(covers, old.substring(Files.CACHE.length())).delete(), 5000);
    }

    // ---- commands

    private interface Use { void it(MediaController.TransportControls t); }
    private String to = "";
    @Override public String to() { return to; }
    private void tell(Use u) {
        to = now == null ? "there is no player" : "sent to " + player();
        if (now != null) u.it(now.getTransportControls());
    }

    @Override public void play() { tell(MediaController.TransportControls::play); }
    @Override public void pause() { tell(MediaController.TransportControls::pause); }
    @Override public void stop() { tell(MediaController.TransportControls::stop); silence(); }
    @Override public void next() { tell(MediaController.TransportControls::skipToNext); }
    @Override public void previous() { tell(MediaController.TransportControls::skipToPrevious); }
    @Override public void seek(int seconds) { tell(t -> t.seekTo(seconds * 1000L)); }
    @Override public void rate(int stars) { if (now != null) tell(t -> t.setRating(now.getRatingType() == Rating.RATING_HEART ? Rating.newHeartRating(stars > 2) : now.getRatingType() == Rating.RATING_THUMB_UP_DOWN ? Rating.newThumbRating(stars > 2) : Rating.newStarRating(Rating.RATING_5_STARS, stars))); }
    // Android has no names of its own for these two; players made with its support library know these
    @Override public void shuffle(boolean on) { shuffle = on; mode("SHUFFLE", on ? 1 : 0); }
    @Override public void repeat(boolean on) { repeat = on; mode("REPEAT", on ? 2 : 0); }
    private void mode(String what, int value) {
        Bundle b = new Bundle();
        b.putInt("android.support.v4.media.session.action.ARGUMENT_" + what + "_MODE", value);
        tell(t -> t.sendCustomAction("android.support.v4.media.session.action.SET_" + what + "_MODE", b));
    }

    @Override public void open() {
        if (!allowed()) { ask(c); return; }
        PendingIntent p = now == null ? null : now.getSessionActivity();
        try { if (p != null) { p.send(); return; } } catch (PendingIntent.CanceledException e) { /* the app itself then */ }
        Intent i = now == null ? new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC) : c.getPackageManager().getLaunchIntentForPackage(now.getPackageName());
        if (i != null) try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (RuntimeException e) { /* there is no player */ }
    }

    /** The page of the settings where the user allows it. */
    public static void ask(Context c) {
        ComponentName a = new ComponentName(c, MusicAccess.class);
        Intent all = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            if (Build.VERSION.SDK_INT >= 30) { c.startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, a.flattenToString()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; }
        } catch (RuntimeException e) { /* the list then */ }
        try { c.startActivity(all); } catch (RuntimeException e) { /* some TVs have neither */ }
    }

    /** Many players on Android don't know Stop. They get Pause then. */
    private void silence() { main.postDelayed(() -> { if (sounding()) press("pause"); }, 700); }

    /** What of these the player says it can do now. Some say nothing at all. */
    private boolean does(long what) { return state != null && (state.getActions() & what) != 0; }

    /** The keys of a headset, which any app may press. Android gives them to the player it thinks is right, and some phones to none. So a player that Drizzle sees is told itself. */
    @Override public void key(String name) {
        if (allowed() && now != null) {
            boolean plays = plays(now);
            String what = name.equals("playpause") ? plays ? "pause" : "play" : name;
            long both = PlaybackState.ACTION_PLAY_PAUSE;
            if (what.equals("play") && does(PlaybackState.ACTION_PLAY | both)) { play(); return; }
            if (what.equals("pause") && does(PlaybackState.ACTION_PAUSE | both)) { pause(); return; }
            if (what.equals("nexttrack") && does(PlaybackState.ACTION_SKIP_TO_NEXT)) { next(); return; }
            if (what.equals("prevtrack") && does(PlaybackState.ACTION_SKIP_TO_PREVIOUS)) { previous(); return; }
            if (what.equals("stop")) { stop(); return; }
        }
        press(name);
        to = "sent as a media key" + (!allowed() ? ", because Music info is off in Settings" : now == null ? ", because no player is there" : ", because " + player() + " doesn't say it can do that");
    }

    private void press(String name) {
        int k = name.equals("play") ? KeyEvent.KEYCODE_MEDIA_PLAY : name.equals("pause") ? KeyEvent.KEYCODE_MEDIA_PAUSE : name.equals("nexttrack") ? KeyEvent.KEYCODE_MEDIA_NEXT : name.equals("prevtrack") ? KeyEvent.KEYCODE_MEDIA_PREVIOUS : name.equals("stop") ? KeyEvent.KEYCODE_MEDIA_STOP : KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
        AudioManager a = c.getSystemService(AudioManager.class);
        long t = SystemClock.uptimeMillis();
        for (int on : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) a.dispatchMediaKeyEvent(new KeyEvent(t, t, on, k, 0));
        if (name.equals("stop")) silence();
    }
}
