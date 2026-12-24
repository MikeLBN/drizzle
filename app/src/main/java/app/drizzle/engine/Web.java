// Drizzle, GPL v2. Follows Rainmeter's WebParser (Copyright Rainmeter Team, GNU GPL v2).
package app.drizzle.engine;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Measure=WebParser: gets a page and picks text out of it. Pages are strangers' text: there are limits on their size, on the time
 * a page and its expressions may take, and nothing in them ever runs. Fetching and searching happen behind the scenes.
 */
final class Web extends Measure {
    static final int MOST_TEXT = 8_000_000, MOST_FILE = 32_000_000;
    /** Steps for the expressions of one page: some seconds on a slow phone. */
    private static final long STEPS = 60_000_000;
    /** Seconds a skin has to leave between two fetches by itself: on the internet, and in the home network. */
    static final int GAP = 15, HOME_GAP = 1;

    private String url = "", expression = "", finish = "", onExpression = "", onConnect = "", onDownload = "", errorString = "", downloadFile = "", dump = "";
    private boolean json, points, logSubstrings, download, reload;
    private int index, index2, decode, rate = 600, codePage, debug;
    private final Map<String, String> headers = new LinkedHashMap<>();

    private String result = "", file = "";
    private int count;
    private long last = -1;
    /** What is being fetched right now; an older answer is dropped. */
    private Object task;

    Web(Skin s, String n) { super(s, n); }

    @Override void read(Reader r) {
        super.read(r);
        url = r.text("Url", "", false);
        if (url.matches("(?s).*\\[[&#$].*")) url = r.p.nestedOnly(url, this);
        headers.clear();
        String agent = r.text("UserAgent", "");
        headers.put("User-Agent", agent.isEmpty() ? "Rainmeter WebParser plugin" : agent);
        for (int i = 1; ; i++) {
            String h = r.text(i == 1 ? "Header" : "Header" + i, "");
            if (h.isEmpty()) break;
            int c = h.indexOf(':');
            if (c > 0) headers.put(h.substring(0, c).trim(), h.substring(c + 1).trim());
        }
        expression = r.text("RegExp", "");
        json = !r.present && !r.text("JsonPointer", "").isEmpty();
        if (json) { expression = r.text("JsonPointer", ""); if (expression.equals("1")) expression = ""; }
        finish = r.action("FinishAction");
        onExpression = r.action("OnRegExpErrorAction");
        onConnect = r.action("OnConnectErrorAction");
        onDownload = r.action("OnDownloadErrorAction");
        errorString = r.text("ErrorString", "");
        logSubstrings = r.flag("LogSubstringErrors", true);
        index = Math.max(0, r.whole("StringIndex", 0));
        index2 = Math.max(0, r.whole("StringIndex2", 0));
        decode = r.whole("DecodeCharacterReference", 0);
        points = r.flag("DecodeCodePoints", false);
        rate = Math.max(1, r.whole("UpdateRate", 600));
        codePage = r.whole("CodePage", 0);
        download = r.flag("Download", false);
        downloadFile = download ? r.text("DownloadFile", "") : "";
        debug = r.whole("Debug", 0);
        dump = debug == 2 ? skin.absolute(r.text("Debug2File", "WebParserDump.txt")) : "";
        String flags = Text.low(r.text("Flags", ""));
        reload = flags.contains("forcereload") || flags.contains("pragmanocache") || r.flag("ForceReload", false);
        for (String f : flags.split("\\|")) if (!f.trim().isEmpty() && !FLAGS.contains(" " + f.trim() + " ")) skin.error(name, "Invalid flag: " + f.trim());
    }
    private static final String FLAGS = " forcereload resync nocookies hyperlink tempfile noauth nocachewrite pragmanocache secure ignorecertname ignorecertdate ignorehttpredirect ignorehttpsredirect ";

    private boolean child() { return url.indexOf('[') >= 0; }

    @Override void measure() {
        boolean plain = download && !json && expression.isEmpty() && !child();
        value = plain || result.isEmpty() ? 0 : Text.number(result, 0);
        if (task != null || url.isEmpty() || child()) return;
        // Rainmeter counts updates. Those the skin missed while the screen was off count as well.
        long now = skin.host.millis(), every = (long) rate * Math.max(1, divider) * Math.max(16, skin.updateEvery);
        boolean due = count == 0 || skin.updateEvery > 0 && now - last >= every;
        if (due && last >= 0 && now - last < 1000L * (atHome(url) ? HOME_GAP : GAP)) return;       // it stays due
        if (due) { count = 0; last = now; if (plain) { result = ""; download(); } else fetch(); }
        if (++count >= rate) count = 0;
    }

    @Override String ownString() { return substitute(download ? file : result); }

    @Override void command(String c) {
        switch (Text.low(c.trim())) {
            case "update": case "refetch": task = null; count = 0; last = -1; return;
            case "reset": case "clearresults":
                result = file = "";
                for (Web w : children()) w.result = w.file = "";
                return;
        }
        skin.warning(name, "!CommandMeasure: Unknown command: " + c);
    }

    @Override void close() { task = null; if (downloadFile.isEmpty()) forget(); }

    /** Deletes a picture that was only kept for as long as it shows. */
    private void forget() { if (file.startsWith(Files.CACHE)) { File f = skin.host.files().find(file); if (f != null) f.delete(); } file = ""; }

    private List<Web> children() {
        List<Web> l = new ArrayList<>();
        for (Measure m : skin.measures()) if (m != this && m instanceof Web && Text.low(((Web) m).url).contains("[" + Text.low(name) + "]")) l.add((Web) m);
        return l;
    }

    static boolean atHome(String url) {
        String h = Text.low(host(url));
        return h.equals("localhost") || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home") || h.indexOf('.') < 0 && h.indexOf(':') < 0 || h.matches("127\\..*|10\\..*|192\\.168\\..*|172\\.(1[6-9]|2\\d|3[01])\\..*");
    }
    private static String host(String url) { try { return new URL(url).getHost(); } catch (IOException e) { return ""; } }

    // ---- getting a page

    private void fetch() {
        Object mine = task = new Object();
        String from = url;
        if (debug != 0) skin.debug(name, "Fetching: " + from);
        Map<String, String> h = new LinkedHashMap<>(headers);
        Node plan = new Node(this, new ArrayList<>());
        boolean again = reload;
        skin.host.work(() -> {
            byte[] data = null;
            String error = null;
            List<Runnable> done = new ArrayList<>();
            boolean[] bad = {false};
            try { data = get(from, h, again); }
            catch (IOException | RuntimeException e) { error = e.getMessage() == null ? e.toString() : e.getMessage(); }
            if (data != null) try { plan.parse(text(data), done, bad, new long[]{STEPS}); } catch (StackOverflowError | OutOfMemoryError e) { done.clear(); bad[0] = true; done.add(() -> skin.error(name, "The page is too big")); }
            byte[] all = data;
            String why = error;
            skin.host.later(() -> { if (task == mine && skin.alive()) { task = null; arrived(all, why, done, bad[0]); } }, 0);
        });
    }

    private void arrived(byte[] data, String error, List<Runnable> done, boolean bad) {
        if (data == null) {
            skin.error(name, "(Fetch error) " + error);
            if (!onConnect.isEmpty()) skin.run(onConnect, this);
            return;
        }
        if (debug == 2) {
            File f = skin.host.files().find(dump);
            try { if (f == null) throw new IOException(dump); Ini.save(f, data); } catch (IOException e) { skin.error(name, "Failed to dump debug data"); }
        }
        for (Runnable r : done) r.run();
        if (download) download();
        if (bad && !onExpression.isEmpty()) skin.run(onExpression, this);
        else if (!download && !finish.isEmpty()) skin.run(finish, this);
    }

    private String text(byte[] data) {
        if (codePage == 1200) return new String(data, StandardCharsets.UTF_16LE);
        if (Text.starts(url, 0, "file://") && (codePage == 0 || codePage == 65001)) return Ini.decode(data).text;
        return new String(data, charset(codePage));
    }

    static Charset charset(int page) {
        String n;
        switch (page) {
            case 0: case 65001: return StandardCharsets.UTF_8;
            case 1201: return StandardCharsets.UTF_16BE;
            case 20127: return StandardCharsets.US_ASCII;
            case 20866: n = "KOI8-R"; break;
            case 21866: n = "KOI8-U"; break;
            case 932: n = "Shift_JIS"; break;
            case 936: n = "GBK"; break;
            case 949: n = "EUC-KR"; break;
            case 950: n = "Big5"; break;
            case 51932: n = "EUC-JP"; break;
            case 54936: n = "GB18030"; break;
            default: n = page > 28590 && page < 28606 ? "ISO-8859-" + (page - 28590) : page >= 1250 && page <= 1258 ? "windows-" + page : "IBM" + page;
        }
        try { return Charset.forName(n); } catch (IllegalArgumentException e) { return StandardCharsets.UTF_8; }
    }

    private byte[] get(String from, Map<String, String> h, boolean again) throws IOException {
        if (Text.starts(from, 0, "file://")) {
            String p = from.substring(7);
            while (p.startsWith("/")) p = p.substring(1);
            File f = skin.host.files().find(p);
            if (f == null || !f.isFile()) throw new IOException("File not found: " + p);
            if (f.length() > MOST_TEXT) throw new IOException("The file is too big");
            return Ini.bytes(f);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        load(from, h, again, false, out, MOST_TEXT);
        return out.toByteArray();
    }

    /** Only http and https, a limited number of bytes, and no more than a minute. */
    static void load(String from, Map<String, String> headers, boolean again, boolean onlyGood, OutputStream out, int most) throws IOException {
        long start = System.nanoTime();
        URL u = new URL(from.trim().replace(" ", "%20"));
        String host = u.getHost();
        for (int hop = 0; ; hop++) {
            if (!u.getProtocol().equals("http") && !u.getProtocol().equals("https")) throw new IOException("Not a web address: " + u);
            HttpURLConnection c = (HttpURLConnection) u.openConnection();
            try {
                c.setConnectTimeout(15000);
                c.setReadTimeout(20000);
                c.setInstanceFollowRedirects(false);
                c.setUseCaches(false);
                // a header may hold a key, which is only for the site the skin names
                for (Map.Entry<String, String> h : headers.entrySet()) if (u.getHost().equalsIgnoreCase(host) || h.getKey().equalsIgnoreCase("User-Agent")) c.setRequestProperty(h.getKey(), h.getValue());
                if (u.getUserInfo() != null && u.getHost().equalsIgnoreCase(host)) c.setRequestProperty("Authorization", "Basic " + java.util.Base64.getEncoder().encodeToString(android.net.Uri.decode(u.getUserInfo()).getBytes(StandardCharsets.UTF_8)));
                if (again) { c.setRequestProperty("Cache-Control", "no-cache"); c.setRequestProperty("Pragma", "no-cache"); }
                int code = c.getResponseCode();
                String to = c.getHeaderField("Location");
                if (code >= 300 && code < 400 && code != 304 && to != null) {
                    if (hop >= 10) throw new IOException("Too many redirects");
                    u = new URL(u, to);
                    continue;
                }
                if (onlyGood && code != 200) throw new IOException("The server answered " + code);
                InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
                if (in == null) { if (code >= 400) throw new IOException("The server answered " + code); return; }
                try (InputStream i = in) {
                    byte[] b = new byte[16384];
                    int all = 0;
                    for (int n; (n = i.read(b)) >= 0; ) {
                        if ((all += n) > most) throw new IOException("More than " + most / 1_000_000 + " MB");
                        if (System.nanoTime() - start > 60_000_000_000L) throw new IOException("It took too long");
                        out.write(b, 0, n);
                    }
                }
                return;
            } finally { c.disconnect(); }
        }
    }

    // ---- downloads

    private void download() {
        String from = result;
        if (from.isEmpty()) from = !json && expression.isEmpty() && !child() ? url : "";
        else if (from.indexOf(':') < 0) {
            // only a path, on the site of the page
            Web w = this;
            for (int i = 0; i < 10 && w.child(); i++) { Web p = null; for (Measure m : skin.measures()) if (m instanceof Web && m != w && ((Web) m).children().contains(w)) { p = (Web) m; break; } if (p == null) break; w = p; }
            try { from = new URL(new URL(w.url), from).toString(); } catch (IOException e) { /* says so below */ }
        }
        if (from.isEmpty()) { skin.error(name, "Url is empty"); if (downloadFile.isEmpty()) forget(); file = ""; return; }
        String path = from.replaceFirst("[?#].*", ""), end = path.substring(path.lastIndexOf('/') + 1).replaceAll("[\\\\/:*?\"<>|]", "_");
        if (end.isEmpty() || end.equals("..") || end.equals(".")) end = "index";
        String to;
        if (downloadFile.isEmpty()) to = Files.CACHE + skin.host.files().fresh(end);
        else {
            String f = downloadFile.replace('/', '\\').replaceFirst("^\\\\+", "");
            to = skin.absolute("DownloadFile\\" + f + (f.endsWith("\\") ? end : ""));
        }
        File place = skin.host.files().find(to);
        Object mine = task = new Object();
        Map<String, String> h = new LinkedHashMap<>(headers);
        boolean again = reload;
        String source = from;
        skin.debug(name, "Downloading url '" + from + "' to: " + to);
        skin.host.work(() -> {
            String error = null;
            try {
                if (place == null) throw new IOException("Not in the skins folder: " + to);
                File dir = place.getParentFile(), part = new File(dir, place.getName() + ".part");
                if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Directory does not exist: " + dir.getName());
                try {
                    try (OutputStream out = new FileOutputStream(part)) { load(source, h, again, true, out, MOST_FILE); }
                    if (!part.renameTo(place)) throw new IOException("Can't write " + place.getName());
                } finally { part.delete(); }
            } catch (IOException | RuntimeException e) { error = e.getMessage() == null ? e.toString() : e.getMessage(); }
            String why = error;
            skin.host.later(() -> {
                if (task != mine || !skin.alive()) { if (to.startsWith(Files.CACHE)) place.delete(); return; }
                task = null;
                if (downloadFile.isEmpty()) forget();
                file = why == null ? to : downloadFile.isEmpty() ? "" : file;
                if (why != null) skin.error(name, "Download failed: " + why);
                String then = why == null ? finish : onDownload;
                if (!then.isEmpty()) skin.run(then, this);
            }, 0);
        });
    }

    // ---- picking text out

    /** One measure and those that take their text from it, as they were when the page was asked for. */
    private static final class Node {
        final Web w;
        final String url, expression, error;
        final boolean json, points, logs, saves;
        final int index, index2, decode;
        final List<Node> children = new ArrayList<>();

        Node(Web w, List<Web> above) {
            this.w = w;
            url = w.url; expression = w.expression; error = w.errorString; json = w.json; points = w.points; logs = w.logSubstrings; saves = w.download; index = w.index; index2 = w.index2; decode = w.decode;
            List<Web> now = new ArrayList<>(above);
            now.add(w);
            if (now.size() < 20) for (Web c : w.children()) if (!now.contains(c)) children.add(new Node(c, now));
        }

        private void set(List<Runnable> done, String text) { done.add(() -> w.result = text); }

        /** Fills done with what to change, and says in bad whether the first one went wrong. */
        void parse(String s, List<Runnable> done, boolean[] bad, long[] steps) { if (json) bad[0] = json(s, done); else bad[0] = search(s, index, done, steps); }

        private boolean search(String s, int index, List<Runnable> done, long[] steps) {
            Regex.Match m;
            Regex e;
            try { e = Regex.of(expression); } catch (Regex.Bad x) { done.add(() -> w.skin.error(w.name, "RegExp error at offset " + x.at + ": " + x.getMessage())); return true; }
            try { m = e.find(s, 0, steps); }
            catch (Regex.TooMuch x) { m = null; done.add(() -> w.skin.error(w.name, "The expression takes too long on this page")); }
            if (m == null) {
                done.add(() -> w.skin.error(w.name, "RegExp matching error (-1)"));
                set(done, error);
                for (Node c : children) c.set(done, c.error);
                return true;
            }
            int n = m.count();
            if (w.debug != 0) for (int i = 0; i < n; i++) { String line = "Index " + (i < 10 ? " " : "") + i + ": " + (m.group(i).length() > 256 ? m.group(i).substring(0, 256) : m.group(i)); done.add(() -> w.skin.debug(w.name, line)); }
            if (index < n) set(done, Entities.decode(m.group(index), decode, points)); else none(done, logs);
            for (Node c : children) {
                if (c.index >= n) { c.none(done, logs); continue; }
                String part = m.group(c.index);
                if (c.json) { boolean wrong = c.json(part, done); c.after(done, wrong); }
                else if (!c.expression.isEmpty()) { boolean wrong = c.search(part, c.index2, done, steps); c.after(done, wrong); }
                else {
                    int at = Text.low(c.url).indexOf("[" + Text.low(w.name) + "]");
                    c.set(done, Entities.decode(c.url.substring(0, at) + part + c.url.substring(at + w.name.length() + 2), c.decode, c.points));
                    if (c.saves) done.add(c.w::download);
                }
            }
            return false;
        }

        /** What a measure does with its own actions when its text came from another one. */
        private void after(List<Runnable> done, boolean wrong) {
            if (saves) done.add(w::download);
            done.add(() -> { String a = wrong ? w.onExpression : saves ? "" : w.finish; if (!a.isEmpty()) w.skin.run(a, w); });
        }

        private void none(List<Runnable> done, boolean say) {
            done.add(() -> { if (say) w.skin.warning(w.name, "Not enough substrings"); w.result = ""; if (w.download) { if (w.downloadFile.isEmpty()) w.forget(); w.file = ""; } });
        }

        private boolean json(String s, List<Runnable> done) {
            Object root;
            try { root = new JSONTokener(s).nextValue(); if (root instanceof String && !s.trim().startsWith("\"")) throw new JSONException("Invalid value"); }
            catch (JSONException e) {
                done.add(() -> w.skin.error(w.name, "JSON parse error: " + e.getMessage()));
                set(done, error);
                for (Node c : children) c.set(done, c.error);
                return true;
            }
            if (!expression.isEmpty() && (root = point(root, done)) == null) return true;
            down(root, done);
            return false;
        }

        private void down(Object root, List<Runnable> done) {
            for (Node c : children) {
                if (!c.json && c.expression.isEmpty()) continue;
                Object v = c.expression.isEmpty() ? root : c.point(root, done);
                if (v == null) continue;
                if (!c.expression.isEmpty() && c.saves) done.add(c.w::download);
                c.down(v, done);
            }
        }

        /** Follows "/list/0/name". Null when there is nothing. */
        private Object point(Object root, List<Runnable> done) {
            if (expression.charAt(0) != '/') { done.add(() -> w.skin.error(w.name, "JsonPointer error: A token must begin with a '/'")); set(done, error); return null; }
            Object v = root;
            for (String part : expression.substring(1).split("/", -1)) {
                String key = part.replace("~1", "/").replace("~0", "~");
                if (v instanceof JSONObject) v = ((JSONObject) v).opt(key);
                else if (v instanceof JSONArray && key.matches("0|[1-9]\\d{0,8}")) v = ((JSONArray) v).opt(Integer.parseInt(key));
                else v = null;
                if (v == null) { set(done, error); return null; }
            }
            Object found = v;
            String text = found instanceof Double ? number((Double) found) : String.valueOf(found);
            set(done, text);
            return v;
        }
    }

    private static String number(double d) { return Double.isNaN(d) || Double.isInfinite(d) ? "0" : Math.abs(d) >= 1e21 ? Double.toString(d) : new java.math.BigDecimal(Double.toString(d)).toPlainString(); }
}
