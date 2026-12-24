// Drizzle, GPL v2.
package app.drizzle.ui;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The pictures in a folder and below it, one after the other. It is read again and again, so new ones join in. */
final class Slides {
    private static final int MOST = 20_000, DEEP = 8;
    private static final Set<String> ENDINGS = Set.of("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif");

    final File dir;
    private List<File> all = List.of();
    private Set<File> known = Set.of();
    /** In mixed order: what is still to come. */
    private final ArrayDeque<File> waiting = new ArrayDeque<>();
    /** Files that turned out to be no pictures, with their size: one that is still being copied gets another chance. */
    private final Map<File, Long> bad = new HashMap<>();

    Slides(File dir) { this.dir = dir; }

    static boolean named(File f) {
        String n = f.getName();
        return !n.startsWith(".") && ENDINGS.contains(n.substring(n.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT));
    }

    synchronized int count() { return all.size(); }
    synchronized void bad(File f) { bad.put(f, f.length()); all.remove(f); }

    /** Looks what is there now. */
    void read() {
        List<File> l = new ArrayList<>();
        collect(dir, l, 0);
        l.sort((a, b) -> compare(a.getPath(), b.getPath()));
        synchronized (this) {
            if (!bad.isEmpty()) l.removeIf(f -> { Long was = bad.get(f); return was != null && was == f.length(); });
            Set<File> now = new HashSet<>(l);
            if (!known.isEmpty()) for (File f : l) if (!known.contains(f)) waiting.addFirst(f);     // new ones are next
            known = now;
            all = l;
        }
    }

    private static void collect(File d, List<File> to, int deep) {
        File[] in = d.listFiles();
        if (in == null) return;
        for (File f : in) {
            if (to.size() >= MOST) return;
            if (f.getName().startsWith(".")) continue;
            if (named(f) && f.isFile()) to.add(f); else if (deep < DEEP && f.isDirectory()) collect(f, to, deep + 1);
        }
    }

    /** What comes after a picture, which may be gone by now; null when there is none. */
    synchronized File next(File now, boolean mixed) {
        if (all.isEmpty()) return null;
        if (!mixed) {
            if (now != null) for (File f : all) if (compare(f.getPath(), now.getPath()) > 0) return f;
            return all.get(0);
        }
        Set<File> here = new HashSet<>(all);
        for (int round = 0; round < 2; round++) {
            for (File f; (f = waiting.poll()) != null; ) if (here.contains(f) && (!f.equals(now) || all.size() == 1)) return f;
            List<File> l = new ArrayList<>(all);
            Collections.shuffle(l);
            waiting.addAll(l);
        }
        return all.get(0);
    }

    /** By name, with numbers as numbers: 2 comes before 10. */
    static int compare(String a, String b) {
        int i = 0, k = 0;
        while (i < a.length() && k < b.length()) {
            char x = Character.toLowerCase(a.charAt(i)), y = Character.toLowerCase(b.charAt(k));
            if (digit(x) && digit(y)) {
                while (i < a.length() - 1 && a.charAt(i) == '0' && digit(a.charAt(i + 1))) i++;
                while (k < b.length() - 1 && b.charAt(k) == '0' && digit(b.charAt(k + 1))) k++;
                int m = i, n = k;
                while (m < a.length() && digit(a.charAt(m))) m++;
                while (n < b.length() && digit(b.charAt(n))) n++;
                int c = m - i != n - k ? m - i - (n - k) : a.substring(i, m).compareTo(b.substring(k, n));
                if (c != 0) return c;
                i = m;
                k = n;
                continue;
            }
            if (x != y) return x == '/' ? -1 : y == '/' ? 1 : x - y;
            i++;
            k++;
        }
        int c = a.length() - i - (b.length() - k);
        return c != 0 ? c : a.compareTo(b);
    }
    private static boolean digit(char c) { return c >= '0' && c <= '9'; }
}
