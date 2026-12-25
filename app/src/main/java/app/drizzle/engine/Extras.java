// Drizzle, GPL v2. Follows Rainmeter's ActionTimer, Loop, Quote, FolderInfo, Ping, MediaKey and NowPlaying (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** What Rainmeter added to its first measures over the years. */
final class Extras {
    private Extras() {}

    private static final Random RANDOM = new Random();

    /** Runs lists of actions with pauses between them. */
    static final class ActionTimer extends Measure {
        private final List<List<String>> lists = new ArrayList<>();
        /** The run of each list that is under way. */
        private final List<Object> runs = new ArrayList<>();
        private boolean quiet;
        ActionTimer(Skin s, String n) { super(s, n); }
        @Override void measure() {}

        @Override void read(Reader r) {
            super.read(r);
            lists.clear();
            for (int i = 1; ; i++) {
                String l = r.action("ActionList" + i);
                if (l.isEmpty()) break;
                List<String> steps = new ArrayList<>();
                for (String s : l.split("\\|")) {
                    s = s.trim();
                    if (s.isEmpty()) continue;
                    if (Text.starts(s, 0, "Repeat ")) {
                        String[] p = s.substring(7).split(",");
                        if (p.length != 3) { skin.error(name, "Invalid Repeat: " + s); continue; }
                        String action = r.text(p[0].trim(), "[]", false), wait = "Wait " + r.p.replaceMeasures(p[1].trim(), this);
                        int times = Math.min(100_000, r.p.toInt(r.p.replaceMeasures(p[2].trim(), this), 0));
                        for (int k = 0; k < times; k++) { if (k > 0) steps.add(wait); steps.add(action); }
                    } else if (Text.starts(s, 0, "Wait ")) steps.add(r.p.replaceMeasures(s, this));
                    else steps.add(r.text(s, "[]", false));
                }
                lists.add(steps);
                if (runs.size() < lists.size()) runs.add(null);
            }
            quiet = r.flag("IgnoreWarnings", false);
        }

        private void step(int list, Object run, int at) {
            // actions without a pause between them follow at once
            for (int i = at; skin.alive() && runs.get(list) == run && list < lists.size(); i++) {
                List<String> l = lists.get(list);
                if (i >= l.size()) { runs.set(list, null); return; }
                String s = l.get(i);
                if (!Text.starts(s, 0, "Wait ")) { skin.run(s, null); if (i - at < 200) continue; }
                int next = i + 1, wait = Text.starts(s, 0, "Wait ") ? Math.max(0, skin.parser.toInt(s.substring(5), 0)) : 0;
                skin.host.later(() -> step(list, run, next), wait);
                return;
            }
        }

        @Override void command(String c) {
            String l = Text.low(c.trim());
            int n = Text.whole(l.replaceAll("^\\D+", ""), 0) - 1;
            if (!l.startsWith("execute") && !l.startsWith("stop")) { skin.error(name, "Unknown command: " + c); return; }
            if (n < 0 || n >= lists.size()) { if (!quiet) skin.warning(name, "Invalid index '" + (n + 1) + "'"); return; }
            if (l.startsWith("stop")) { runs.set(n, null); return; }
            if (runs.get(n) != null) { if (!quiet) skin.warning(name, "'ActionList" + (n + 1) + "' is currently running"); return; }
            Object run = new Object();
            runs.set(n, run);
            step(n, run, 0);
        }
        @Override void close() { Collections.fill(runs, null); }
    }

    static final class Loop extends Measure {
        private int from = 1, to = 100, by = 1, times, done;
        private boolean skip = true, end, was;
        Loop(Skin s, String n) { super(s, n); }
        @Override void read(Reader r) {
            int a = from, b = to, c = by, d = times;
            super.read(r);
            from = r.whole("StartValue", 1);
            to = r.whole("EndValue", 100);
            by = r.whole("Increment", 1);
            times = r.whole("LoopCount", 0);
            if (!started || a != from || b != to || c != by || d != times || was != invert) reset();
            else limits();
            was = invert;
        }
        private void limits() { min = Math.min(from, to); max = Math.max(from, to); }
        private void reset() { value = from; done = 0; skip = true; end = false; limits(); }
        @Override void measure() {
            if (skip) { skip = false; return; }
            if (times > 0 && done >= times) return;
            value += by;
            if (by > 0 ? value < to : value > to) return;
            boolean back = invert ? end || times > 0 && done > times : end && (times <= 0 || done <= times);
            if (back) { value = from; end = false; } else { value = to; done++; end = true; }
        }
        @Override void command(String c) { if (c.trim().equalsIgnoreCase("Reset")) reset(); else super.command(c); }
    }

    /** A random line of a file, or a random file of a folder. */
    static final class Quote extends Measure {
        private String path = "", separator = "\n", shown = "", text;
        private List<String> files = new ArrayList<>();
        private long[] seen;
        Quote(Skin s, String n) { super(s, n); }
        @Override void read(Reader r) {
            super.read(r);
            String p = skin.absolute(r.text("PathName", ""));
            if (!p.equals(path)) text = null;
            path = p;
            separator = r.text("Separator", "\n");
            files = new ArrayList<>();
            File f = skin.files.find(path);
            if (f == null || !f.isDirectory()) return;
            List<Glob> filter = new ArrayList<>();
            for (String s : r.text("FileFilter", "").split(";")) if (!s.trim().isEmpty()) filter.add(new Glob(s.trim()));
            scan(f, path.endsWith("\\") || path.endsWith("/") ? path : path + "\\", filter, r.whole("Subfolders", 1) == 1, 0);
        }
        private void scan(File dir, String at, List<Glob> filter, boolean deep, int depth) {
            File[] l = dir.listFiles();
            if (l == null || depth > 12) return;
            for (File f : l) {
                if (files.size() >= 20_000) return;
                if (f.isDirectory()) { if (deep) scan(f, at + f.getName() + "\\", filter, true, depth + 1); continue; }
                boolean ok = filter.isEmpty();
                for (Glob g : filter) ok |= g.is(f.getName());
                if (ok) files.add(at + f.getName());
            }
        }
        @Override void measure() {
            value = 0;
            if (!files.isEmpty()) { shown = files.get(RANDOM.nextInt(files.size())); return; }
            File f = skin.files.find(path);
            if (f == null || !f.isFile()) { text = null; return; }
            long[] now = {f.lastModified(), f.length()};
            if (text == null || !java.util.Arrays.equals(now, seen)) {
                try { text = f.length() > Web.MOST_TEXT ? "" : Ini.decode(Ini.bytes(f)).text.replace("\r", ""); } catch (java.io.IOException e) { text = null; return; }
                seen = now;
            }
            if (text.isEmpty() || separator.isEmpty()) return;
            int i = text.indexOf(separator, RANDOM.nextInt(text.length())), from = i < 0 ? 0 : i + separator.length(), to = text.indexOf(separator, from);
            shown = text.substring(from, to < 0 ? text.length() : to);
        }
        @Override String ownString() { return substitute(shown); }
    }

    /** Windows' "*.jpg". */
    static final class Glob {
        private final String p;
        Glob(String p) { this.p = Text.low(p); }
        boolean is(String name) {
            String s = Text.low(name);
            int i = 0, k = 0, star = -1, back = 0;
            while (i < s.length()) {
                if (k < p.length() && (p.charAt(k) == '?' || p.charAt(k) == s.charAt(i)) && p.charAt(k) != '*') { i++; k++; }
                else if (k < p.length() && p.charAt(k) == '*') { star = k++; back = i; }
                else if (star >= 0) { k = star + 1; i = ++back; }
                else return p.equals("*.*");
            }
            while (k < p.length() && p.charAt(k) == '*') k++;
            return k == p.length() || p.equals("*.*");
        }
    }

    /** How many files a folder has and how big they are. Looked up behind the scenes, no more than every ten seconds. */
    static final class FolderInfo extends Measure {
        private String folder = "", path = "", type = "", filter = "";
        private boolean deep, hidden, looking;
        private long last = -1;
        private double files, folders, size;
        FolderInfo(Skin s, String n) { super(s, n); }
        @Override void read(Reader r) {
            super.read(r);
            folder = r.text("Folder", "", false);
            type = Text.low(r.text("InfoType", "FileCount"));
            if (folder.startsWith("[") && other() != null) return;
            String p = skin.absolute(r.text("Folder", ""));
            if (!p.equals(path)) last = -1;
            path = p;
            filter = r.text("RegExpFilter", "");
            deep = r.flag("IncludeSubFolders", false);
            hidden = r.flag("IncludeHiddenFiles", false);
        }
        private FolderInfo other() { Measure m = folder.length() < 3 || !folder.endsWith("]") ? null : skin.measure(folder.substring(1, folder.length() - 1)); return m instanceof FolderInfo && m != this ? (FolderInfo) m : null; }
        @Override void measure() {
            FolderInfo f = folder.startsWith("[") ? other() : null;
            if (f == null) { f = this; look(); }
            value = type.startsWith("foldersize") ? f.size : type.startsWith("foldercount") ? f.folders : f.files;
        }
        private void look() {
            long now = skin.host.millis();
            if (looking || last >= 0 && now - last < 10_000) return;
            last = now;
            File root = skin.files.find(path);
            if (root == null) root = skin.phone().folder(path);
            if (root == null) return;
            Regex only = null;
            if (!filter.isEmpty()) try { only = Regex.of(filter); } catch (Regex.Bad e) { /* none, as in Rainmeter */ }
            looking = true;
            File from = root;
            Regex re = only;
            boolean all = deep, dots = hidden;
            skin.host.work(() -> {
                double[] n = new double[3];
                ArrayDeque<File> todo = new ArrayDeque<>();
                todo.add(from);
                long until = System.nanoTime() + 20_000_000_000L;
                while (!todo.isEmpty() && System.nanoTime() < until) {
                    File[] l = todo.poll().listFiles();
                    if (l != null) for (File f : l) {
                        if (!dots && f.getName().startsWith(".")) continue;
                        if (f.isDirectory()) { n[1]++; if (all && !java.nio.file.Files.isSymbolicLink(f.toPath())) todo.add(f); continue; }
                        try { if (re != null && re.find(f.getName(), 0) == null) continue; } catch (Regex.TooMuch e) { continue; }
                        n[0]++;
                        n[2] += f.length();
                    }
                }
                skin.host.later(() -> { looking = false; files = n[0]; folders = n[1]; size = n[2]; }, 0);
            });
        }
    }

    static final class Ping extends Measure {
        private String address = "", finish = "";
        private int rate = 32, timeout = 30000, count;
        private double timeoutValue = 30000, result;
        private long last;
        private boolean busy;
        Ping(Skin s, String n) { super(s, n); }
        @Override void read(Reader r) {
            super.read(r);
            address = r.text("DestAddress", "").trim();
            rate = Math.max(1, r.whole("UpdateRate", 32));
            timeout = Math.max(100, Math.min(30000, r.whole("Timeout", 30000)));
            timeoutValue = r.number("TimeoutValue", 30000);
            finish = r.action("FinishAction");
        }
        @Override void measure() {
            value = result;
            if (busy || address.isEmpty()) return;
            long now = skin.host.millis(), every = (long) rate * Math.max(1, divider) * Math.max(16, skin.updateEvery);
            boolean due = count == 0 || skin.updateEvery > 0 && now - last >= every;
            if (due) {
                count = 0;
                last = now;
                busy = true;
                String to = address;
                int wait = timeout;
                double late = timeoutValue;
                skin.host.work(() -> {
                    double ms = skin.phone().ping(to, wait);
                    skin.host.later(() -> { busy = false; if (!skin.alive()) return; result = Double.isNaN(ms) ? late : ms; if (!finish.isEmpty()) skin.run(finish, this); }, 0);
                });
            }
            if (++count >= rate) count = 0;
        }
    }

    /** The keys of a keyboard for music and volume, by the names of MediaKey and of !SendKey. False when there is no such key. */
    static boolean key(Skin s, String at, String name) {
        Phone p = s.phone();
        String k = Text.low(name.trim());
        switch (k.startsWith("media") ? k.substring(5) : k) {
            case "nexttrack": said(s, at, name.trim(), () -> p.music().key("nexttrack")); return true;
            case "prevtrack": said(s, at, name.trim(), () -> p.music().key("prevtrack")); return true;
            case "stop": said(s, at, name.trim(), () -> p.music().key("stop")); return true;
            case "playpause": said(s, at, name.trim(), () -> p.music().key("playpause")); return true;
            case "volumemute": p.setMuted(!p.muted()); return true;
            case "volumeup": p.setVolume(Math.min(100, p.volume() + 7)); return true;
            case "volumedown": p.setVolume(Math.max(0, p.volume() - 7)); return true;
        }
        return false;
    }

    /** Runs a command for the player, and writes into the log where it went and whether anything came of it. */
    private static void said(Skin s, String at, String command, Runnable run) {
        Music m = s.phone().music();
        boolean on = m.allowed(), sounds = m.sounding();
        int state = m.state(), tracks = m.tracks(), position = m.position();
        run.run();
        String to = m.to();
        s.notice(at, command + ": " + to);
        s.host.later(() -> {
            if (!s.alive()) return;
            boolean same = on ? m.state() == state && m.tracks() == tracks && Math.abs(m.position() - position - (state == 1 ? 2 : 0)) <= 2 : m.sounding() == sounds;
            // without access only play and pause can be told apart
            if (same && (on || Text.low(command).matches(".*(play|pause|stop).*"))) s.notice(at, command + ": nothing changed after it");
        }, 2500);
    }

    static final class MediaKey extends Measure {
        MediaKey(Skin s, String n) { super(s, n); }
        @Override void measure() {}
        @Override void command(String c) { if (!key(skin, name, c)) skin.error(name, "Unknown command: " + c); }
    }

    /**
     * Whichever player Android says is playing, so PlayerName only matters for telling a measure's parent. The plugins WebNowPlaying
     * and MediaPlayer, which many skins use in its place, have the same options and some more.
     */
    static final class NowPlaying extends Measure {
        private String player = "", type = "", change = "", instead = "";
        private boolean short0;
        private final boolean web;
        private int tracks = -1;
        NowPlaying(Skin s, String n, boolean web) { super(s, n); this.web = web; }

        private NowPlaying parent() {
            if (!player.startsWith("[") || !player.endsWith("]")) return this;
            Measure m = skin.measure(player.substring(1, player.length() - 1));
            return m instanceof NowPlaying ? (NowPlaying) m : this;
        }

        @Override void read(Reader r) {
            super.read(r);
            player = r.text("PlayerName", "", false).trim();
            type = Text.low(r.text("PlayerType", "")).trim();
            change = r.action("TrackChangeAction");
            short0 = r.flag("DisableLeadingZero", false);
            instead = r.text("DefaultPath", r.text("CoverDefaultPath", ""));
            if (type.equals("progress") || type.equals("volume")) max = 100;
            else if (type.equals("rating")) max = 5;
            skin.asksMusic();
        }

        @Override void measure() {
            Music m = skin.phone().music();
            boolean on = m.allowed();
            known = on || type.equals("volume") || type.equals("status") || type.equals("state");
            if (!change.isEmpty() && on) {
                boolean first = tracks < 0, other = m.tracks() != tracks;
                tracks = m.tracks();
                if (other && (!first || m.active())) skin.host.later(() -> { if (skin.alive()) skin.run(change, this); }, 0);
            }
            value = 0;
            switch (type) {
                case "volume": value = skin.phone().volume(); return;
                case "status": value = on && m.active() ? 1 : 0; return;
                // whether something plays is known also when what plays isn't
                case "state": value = on ? m.state() : m.sounding() ? 1 : 0; return;
                case "supportssetvolume": case "isusingnativeapis": value = 1; return;
            }
            if (!on) return;
            switch (type) {
                case "duration": value = m.duration(); break;
                case "position": value = m.position(); break;
                case "remaining": value = Math.max(0, m.duration() - m.position()); break;
                case "progress": value = m.duration() > 0 ? 100.0 * m.position() / m.duration() : 0; break;
                case "rating": value = m.rating(); break;
                case "shuffle": value = m.shuffle() ? 1 : 0; break;
                case "repeat": value = m.repeat() ? web ? 2 : 1 : 0; break;
                case "number": value = m.number(); break;
                case "year": value = m.year(); break;
                case "ratingsystem": value = m.can("rate") ? 3 : 0; break;
                case "supportsplaypause": value = m.can("play") ? 1 : 0; break;
                case "supportsskipnext": value = m.can("next") ? 1 : 0; break;
                case "supportsskipprevious": value = m.can("previous") ? 1 : 0; break;
                case "supportssetposition": value = m.can("seek") ? 1 : 0; break;
                case "supportssetrating": value = m.can("rate") ? 1 : 0; break;
                case "supportstogglerepeatmode": case "supportstoggleshuffleactive": value = m.active() ? 1 : 0; break;
            }
        }

        private String time(int s) {
            boolean plain = parent().short0;
            int h = s / 3600, m = s / 60 % 60;
            s %= 60;
            java.util.Locale l = java.util.Locale.ROOT;
            return h > 0 ? String.format(l, plain ? "%d:%02d:%02d" : "%02d:%02d:%02d", h, m, s) : String.format(l, plain ? "%d:%02d" : "%02d:%02d", m, s);
        }

        @Override String ownString() {
            Music m = skin.phone().music();
            boolean on = m.allowed();
            switch (type) {
                case "artist": return substitute(on ? m.artist() : NO_DATA);
                case "title": return substitute(on ? m.title() : NO_DATA);
                case "album": return substitute(on ? m.album() : NO_DATA);
                case "genre": return substitute(on ? m.genre() : NO_DATA);
                case "cover": { String f = on ? m.cover() : ""; return substitute(f.isEmpty() ? instead : f); }
                case "player": return substitute(on ? m.player() : NO_DATA);
                case "file": return substitute(on ? m.file() : "");
                case "lyrics": case "coverwebaddress": return substitute("");
                case "remaining": return on ? substitute(time(Math.max(0, m.duration() - m.position()))) : NO_DATA;
                case "duration": return on ? substitute(time(m.duration())) : NO_DATA;
                case "position": return on ? substitute(time(m.position())) : NO_DATA;
            }
            return null;
        }

        @Override void command(String c) {
            Music m = skin.phone().music();
            String[] w = c.trim().split("\\s+", 2);
            String what = Text.low(w[0]), arg = w.length > 1 ? w[1].trim() : "";
            boolean more = arg.startsWith("+") || arg.startsWith("-");
            double n = Text.number(arg, 0);
            // without access the keys of a headset still work
            if (!m.allowed()) {
                String key = what.equals("play") || what.equals("pause") ? what : what.equals("playpause") || what.equals("toggleplay") ? "playpause" : what.equals("next") ? "nexttrack" : what.equals("previous") ? "prevtrack" : what.equals("stop") ? "stop" : null;
                if (key != null) { String k = key; said(skin, name, c.trim(), () -> m.key(k)); return; }
            }
            switch (what) {
                case "play": said(skin, name, c.trim(), m::play); return;
                case "pause": said(skin, name, c.trim(), m::pause); return;
                case "playpause": case "toggleplay": said(skin, name, c.trim(), () -> { if (m.state() == 1) m.pause(); else if (m.active()) m.play(); else m.key("playpause"); }); return;
                case "next": said(skin, name, c.trim(), m::next); return;
                case "previous": said(skin, name, c.trim(), m::previous); return;
                case "stop": said(skin, name, c.trim(), m::stop); return;
                case "openplayer": case "toggleplayer": m.open(); return;
                case "closeplayer": m.stop(); return;
                case "setposition": m.seek((int) Math.max(0, Math.min(m.duration(), (more ? m.position() : 0) + n * m.duration() / 100))); return;
                case "togglethumbsup": m.rate(m.rating() == 5 ? 0 : 5); return;
                case "togglethumbsdown": m.rate(m.rating() == 1 ? 0 : 1); return;
                case "setrating": if (n >= 0 && n <= 5) m.rate((int) n); return;
                case "setvolume": skin.phone().setVolume(Math.max(0, Math.min(100, (more ? skin.phone().volume() : 0) + n))); return;
                case "shuffle": case "toggleshuffleactive": m.shuffle(!m.shuffle()); return;
                case "repeat": case "togglerepeatmode": m.repeat(!m.repeat()); return;
                case "setshuffle": m.shuffle(n < 0 ? !m.shuffle() : n > 0); return;
                case "setrepeat": m.repeat(n < 0 ? !m.repeat() : n > 0); return;
            }
            skin.warning(name, "Invalid !CommandMeasure: " + c);
        }
    }
}
