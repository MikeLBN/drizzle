// Drizzle, GPL v2. Follows Rainmeter's Logger (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** What happens to the skins: the last entries in memory, and in a file while that's switched on. */
public final class Log {
    public enum Level {
        ERROR("Error", "ERRO"), WARNING("Warning", "WARN"), NOTICE("Notice", "NOTE"), DEBUG("Debug", "DBUG");
        public final String shown, inFile;
        Level(String shown, String inFile) { this.shown = shown; this.inFile = inFile; }
    }

    public static final class Entry {
        public final Level level;
        public final long time;
        /** "Suite\Skin\skin.ini - [Section]", or "" for the app itself. */
        public final String source, message;
        /** How often it came; the time is the last one's. */
        public final int times;
        Entry(Level level, long time, String source, String message, int times) { this.level = level; this.time = time; this.source = source; this.message = message; this.times = times; }
        /** A line of Rainmeter.log. */
        @Override public String toString() { return level.inFile + " (" + clock(time) + ") " + source + ": " + message + (times > 1 ? " (" + times + " times)" : ""); }
    }

    /** Entries kept in memory, and the size of the file at which its older half goes. */
    public static final int MOST = 500, LONGEST = 4000;
    static final int BIGGEST = 1 << 20;

    private final ArrayDeque<Entry> entries = new ArrayDeque<>();
    private final File file;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "log"); t.setDaemon(true); return t; });
    private volatile boolean toFile;
    /** Debug mode: skins say more about what they do. */
    public volatile boolean debug;
    /** Runs, on any thread, when there is a new entry. */
    public volatile Runnable changed;

    public Log(File file) { this.file = file; }

    public static String clock(long time) { return new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date(time)); }

    public void error(String source, String message) { add(Level.ERROR, source, message, false); }
    public void warning(String source, String message) { add(Level.WARNING, source, message, false); }
    public void notice(String source, String message) { add(Level.NOTICE, source, message, false); }
    /** Dropped unless debug mode is on. */
    public void debug(String source, String message) { if (debug) add(Level.DEBUG, source, message, false); }

    /** The same problem again moves up and is counted, so that one that comes every second doesn't push out the rest. each keeps every one, for !Log. */
    void add(Level level, String source, String message, boolean each) {
        if (message == null) message = "";
        if (message.length() > LONGEST) message = message.substring(0, LONGEST) + "…";
        Entry n;
        synchronized (entries) {
            int times = 1;
            if (!each && level != Level.NOTICE) for (Iterator<Entry> i = entries.iterator(); i.hasNext(); ) {
                Entry e = i.next();
                if (e.level == level && e.source.equals(source) && e.message.equals(message)) { times = e.times + 1; i.remove(); break; }
            }
            entries.addFirst(n = new Entry(level, System.currentTimeMillis(), source, message, times));
            while (entries.size() > MOST) entries.removeLast();
        }
        if (toFile) { String line = new Entry(level, n.time, source, message, 1) + "\n"; writer.execute(() -> write(line)); }
        Runnable r = changed;
        if (r != null) r.run();
    }

    /** Newest first. */
    public List<Entry> entries() { synchronized (entries) { return new ArrayList<>(entries); } }

    public void clear() { synchronized (entries) { entries.clear(); } }

    // ---- the file

    public boolean toFile() { return toFile; }
    public void toFile(boolean on) { toFile = on; }
    public boolean hasFile() { return file.length() > 0; }
    public void deleteFile() { toFile = false; writer.execute(file::delete); waitForFile(); }

    /** The end of the file, whole lines, oldest first. */
    public String fileText(int most) throws IOException {
        waitForFile();
        try (RandomAccessFile f = new RandomAccessFile(file, "r")) {
            long from = Math.max(0, f.length() - most);
            f.seek(from);
            byte[] b = new byte[(int) (f.length() - from)];
            f.readFully(b);
            String s = new String(b, StandardCharsets.UTF_8);
            return from == 0 ? s : s.substring(s.indexOf('\n') + 1);
        }
    }

    private void write(String line) {
        try {
            if (file.length() > BIGGEST) Ini.save(file, tail());
            try (FileOutputStream o = new FileOutputStream(file, true)) { o.write(line.getBytes(StandardCharsets.UTF_8)); }
        } catch (IOException e) { toFile = false; add(Level.ERROR, "", "Can't write the log file: " + e.getMessage(), false); }
    }

    private byte[] tail() throws IOException {
        try (RandomAccessFile f = new RandomAccessFile(file, "r")) {
            f.seek(f.length() - BIGGEST / 2);
            f.readLine();
            byte[] b = new byte[(int) (f.length() - f.getFilePointer())];
            f.readFully(b);
            return b;
        }
    }

    /** What was logged so far is in the file afterwards. */
    public void waitForFile() {
        CountDownLatch l = new CountDownLatch(1);
        writer.execute(l::countDown);
        try { l.await(2, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
