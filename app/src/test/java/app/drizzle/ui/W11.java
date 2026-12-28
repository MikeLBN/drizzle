package app.drizzle.ui;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** The suite HistogramW11, which came with the app up to 1.0.180: many tests go on from what an update finds. */
final class W11 {
    static final String[] FIRST = {"Time|skin.ini", "UpTime|username.ini", "Battery|skin.ini", "CPU|skin.ini", "RAM|skin.ini", "NET|WiFi.ini", "Drive|skin.ini", "Volume|skin.ini", "Backlight|skin.ini"};

    static void unpack(File to) throws IOException {
        try (InputStream in = W11.class.getResourceAsStream("/HistogramW11.zip"); ZipInputStream z = new ZipInputStream(in)) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                File f = new File(to, e.getName());
                if (e.isDirectory()) { f.mkdirs(); continue; }
                f.getParentFile().mkdirs();
                Files.write(f.toPath(), app.drizzle.engine.Ini.bytes(z));
            }
        }
    }

    /** As it was after the first start then. Before anything asks the app for its desktop. */
    static void onScreen(Context app) throws IOException {
        SharedPreferences p = app.getSharedPreferences("drizzle", Context.MODE_PRIVATE);
        p.edit().putString("layout", "[]").commit();
        Desktop d = new Desktop(app);
        unpack(d.skinsDir());
        for (String s : FIRST) d.add("HistogramW11\\" + s.substring(0, s.indexOf('|')), s.substring(s.indexOf('|') + 1));
        d.save();
    }

    private W11() { }
}
