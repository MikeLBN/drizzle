// Drizzle, GPL v2.
package app.drizzle.ui;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import app.drizzle.BuildConfig;
import app.drizzle.engine.Ini;

/** If the app stops, the next start finds the reason and puts it in the log. */
public final class Crash {
    private Crash() {}

    private static File file(Context c) { return new File(c.getFilesDir(), "crash.txt"); }

    public static void watch(Context c) {
        Thread.UncaughtExceptionHandler android = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try { write(c, e); } catch (Throwable x) { /* Android's own handling matters more */ }
            if (android != null) android.uncaughtException(t, e);
        });
    }

    static void write(Context c, Throwable e) throws IOException {
        String s = "Drizzle " + BuildConfig.VERSION_NAME + " stopped on " + new SimpleDateFormat("MMM d, HH:mm:ss", Locale.US).format(new Date()) + "\n" + trace(e, 30);
        try (FileOutputStream o = new FileOutputStream(file(c))) { o.write(s.getBytes(StandardCharsets.UTF_8)); }
    }

    static String last(Context c) {
        if (!file(c).isFile()) return null;
        try { return new String(Ini.bytes(file(c)), StandardCharsets.UTF_8); } catch (IOException e) { return null; }
    }

    static void forget(Context c) { file(c).delete(); }

    /** The error, its causes, and the first places of each. */
    static String trace(Throwable e, int most) {
        StringBuilder b = new StringBuilder(e.toString());
        for (int depth = 0; e != null && depth < 5; depth++, e = e.getCause()) {
            if (depth > 0) b.append("\nbecause of ").append(e);
            StackTraceElement[] s = e.getStackTrace();
            for (int i = 0; i < s.length && i < most; i++) b.append("\n  at ").append(s[i]);
        }
        return b.toString();
    }
}
