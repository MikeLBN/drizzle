// Drizzle, GPL v2.
package app.drizzle.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Inet4Address;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import app.drizzle.engine.Files;
import app.drizzle.engine.Ini;
import app.drizzle.engine.Lexer;
import app.drizzle.engine.Log;
import app.drizzle.engine.Package;
import app.drizzle.engine.Skin;

/**
 * The page on which a PC in the same network edits skins. It runs only while the user has it on, wants a code that stands on the phone, and
 * gives nothing but the files in the skins folders. What goes over the network isn't encrypted, and the phone's page says so.
 */
final class PcServer {
    /** The one that is on, or null. */
    static PcServer on;
    static final int PORT = 8480, TRIES = 5, MOST = 30_000_000, PACKAGE = 300_000_000;
    private static final long IDLE = 30 * 60_000;

    /** What the user types on the PC. */
    final String code, address;
    /** Why it went off by itself, for the phone's page. */
    static String ended = "";
    private final String token;
    private final Desktop desk;
    private final Context c;
    private final ServerSocket socket;
    private final ExecutorService work = Executors.newFixedThreadPool(4, r -> { Thread t = new Thread(r, "pc"); t.setDaemon(true); return t; });
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Lexer lexer;
    private int wrong;
    private volatile long used = SystemClock.elapsedRealtime(), entered;
    Runnable changed = () -> { };
    private final Manual manual;

    PcServer(Desktop desk, InetAddress at, int port) throws IOException {
        this.desk = desk;
        c = desk.c;
        manual = new Manual(c);
        SecureRandom r = new SecureRandom();
        code = String.format(Locale.ROOT, "%06d", r.nextInt(1_000_000));
        byte[] b = new byte[32];
        r.nextBytes(b);
        token = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
        lexer = new Lexer(asset("Languages.xml"));
        ServerSocket s = new ServerSocket();
        s.setReuseAddress(true);
        try { s.bind(new InetSocketAddress(at, port), 16); } catch (IOException e) { s.bind(new InetSocketAddress(at, 0), 16); }
        socket = s;
        address = at.getHostAddress() + ":" + s.getLocalPort();
        Thread t = new Thread(this::listen, "pc listens");
        t.setDaemon(true);
        t.start();
        main.postDelayed(this::rest, 60_000);
    }

    /** The phone's address in the network at home, or null without one. Never the one a mobile network gives. */
    static InetAddress here() {
        InetAddress found = null;
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                String name = n.getName().toLowerCase(Locale.ROOT);
                if (!n.isUp() || !name.matches("(wlan|eth|swlan|ap|softap|rndis|ncm|bt-pan)\\d*")) continue;
                for (InetAddress a : Collections.list(n.getInetAddresses())) if (a instanceof Inet4Address && a.isSiteLocalAddress() && (found == null || name.startsWith("wlan"))) found = a;
            }
        } catch (SocketException | NullPointerException e) { return null; }
        return found;
    }

    /** Whether a PC used it in the last seconds. */
    boolean connected() { return entered > 0 && SystemClock.elapsedRealtime() - used < 8000; }

    void stop(String why) {
        if (on == this) { on = null; ended = why; }
        try { socket.close(); } catch (IOException e) { /* it is gone */ }
        work.shutdown();
        main.post(() -> { drop(); forget(); c.stopService(new android.content.Intent(c, PcService.class)); changed.run(); });
    }
    private void rest() {
        if (on != this) return;
        if (SystemClock.elapsedRealtime() - used > IDLE) stop("It was off your PC for 30 minutes, so it's off now."); else main.postDelayed(this::rest, 60_000);
    }

    private String asset(String n) throws IOException { return new String(assetBytes(n), StandardCharsets.UTF_8); }
    private byte[] assetBytes(String n) throws IOException { try (InputStream in = c.getAssets().open("editor/" + n)) { return Ini.bytes(in); } }

    // ---- the network

    private void listen() {
        while (!socket.isClosed()) try {
            Socket s = socket.accept();
            work.execute(() -> { try (Socket k = s) { k.setSoTimeout(15_000); serve(k); } catch (IOException | RuntimeException e) { /* the PC asks again */ } });
        } catch (IOException | RuntimeException e) { if (socket.isClosed()) return; }
    }

    private static final class Refused extends Exception {
        final int status;
        Refused(int status, String why) { super(why); this.status = status; }
    }

    /** The first line and the headers, which end with an empty line. */
    private static String head(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        for (int ch, ends = 0; ends < 2 && (ch = in.read()) >= 0; ) {
            if (b.size() > 16_000) throw new IOException("too long");
            b.write(ch);
            if (ch == '\n') ends++; else if (ch != '\r') ends = 0;
        }
        return b.toString("ISO-8859-1");
    }

    private void serve(Socket s) throws IOException {
        InputStream in = new java.io.BufferedInputStream(s.getInputStream());
        String[] lines = head(in).split("\r?\n"), first = lines[0].split(" ");
        if (first.length < 3) return;
        Map<String, String> h = new HashMap<>();
        for (int i = 1; i < lines.length; i++) { int k = lines[i].indexOf(':'); if (k > 0) h.putIfAbsent(lines[i].substring(0, k).trim().toLowerCase(Locale.ROOT), lines[i].substring(k + 1).trim()); }
        OutputStream out = s.getOutputStream();
        String more = "";
        byte[] body = null;
        File sent = null;
        int status = 200;
        String type = "application/json; charset=utf-8";
        try {
            // another site's name that points here, or another page that calls this one, gets nothing
            if (!address.equals(h.get("host"))) throw new Refused(403, "Open the address that stands on the phone");
            String from = h.get("origin");
            if (from != null && !from.equals("http://" + address)) throw new Refused(403, "Not from another page");
            int cut = first[1].indexOf('?');
            String path = cut < 0 ? first[1] : first[1].substring(0, cut);
            Map<String, String> q = query(cut < 0 ? "" : first[1].substring(cut + 1));
            boolean post = first[0].equals("POST");
            if (!post && !first[0].equals("GET")) throw new Refused(405, "Only GET and POST");
            if (!post && (path.equals("/") || path.equals("/pc.js") || path.equals("/fold.js") || path.equals("/color.js") || path.equals("/refs.js") || path.equals("/manual.js") || path.equals("/manual.json") || path.equals("/pc.css"))) {
                body = assetBytes(path.equals("/") ? "pc.html" : path.substring(1));
                type = path.equals("/") ? "text/html; charset=utf-8" : path.endsWith("json") ? "application/json; charset=utf-8" : path.endsWith("js") ? "text/javascript; charset=utf-8" : "text/css; charset=utf-8";
            } else {
                if (!"1".equals(h.get("x-drizzle"))) throw new Refused(403, "Only from Drizzle's own page");
                if (!path.equals("/login") && !entered(h.get("cookie"))) throw new Refused(401, "The code first");
                boolean upload = post && path.equals("/upload");
                byte[] got = post && !upload ? body(in, h, path.equals("/login") ? 200 : MOST) : new byte[0];
                if (path.equals("/login")) {
                    login(new JSONObject(new String(got, StandardCharsets.UTF_8)).optString("code"));
                    more = "Set-Cookie: drizzle=" + token + "; Path=/; HttpOnly; SameSite=Strict\r\n";
                    body = "{}".getBytes();
                } else {
                    used = SystemClock.elapsedRealtime();
                    if (upload) body = upload(in, length(h, PACKAGE)).toString().getBytes(StandardCharsets.UTF_8);
                    else if (!post && path.equals("/download")) { sent = download(files(q.get("d")), file(q.get("d"), q.get("p"), true), q.get("p"), "1".equals(q.get("all"))); type = "application/octet-stream"; }
                    else body = answer(path, post, q, got).toString().getBytes(StandardCharsets.UTF_8);
                    used = SystemClock.elapsedRealtime();
                }
            }
        } catch (Refused | JSONException | IOException | RuntimeException e) {
            status = e instanceof Refused ? ((Refused) e).status : 400;
            body = JSONObject.wrap(Map.of("error", e instanceof Refused || e instanceof IOException ? String.valueOf(e.getMessage()) : "That didn't work")).toString().getBytes(StandardCharsets.UTF_8);
        }
        out.write(("HTTP/1.1 " + status + (status == 200 ? " OK" : " No") + "\r\nContent-Type: " + type + "\r\nContent-Length: " + (sent != null ? sent.length() : body.length) + "\r\n" + more
                + "Cache-Control: no-store\r\nConnection: close\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\nX-Frame-Options: DENY\r\nCross-Origin-Resource-Policy: same-origin\r\n"
                + "Content-Security-Policy: default-src 'none'; script-src 'self'; style-src 'self'; img-src data:; connect-src 'self'; form-action 'none'; base-uri 'none'; frame-ancestors 'none'\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
        if (sent == null) out.write(body); else try { java.nio.file.Files.copy(sent.toPath(), out); } finally { sent.delete(); }
        out.flush();
    }

    private static long length(Map<String, String> h, int most) throws Refused {
        long size = app.drizzle.engine.Text.whole(h.getOrDefault("content-length", "-1"), -1);
        if (size < 0) throw new Refused(411, "How long is it?");
        if (size > most) throw new Refused(413, "This is too big");
        return size;
    }

    private static byte[] body(InputStream in, Map<String, String> h, int most) throws IOException, Refused {
        byte[] b = new byte[(int) length(h, most)];
        for (int at = 0, n; at < b.length; at += n) if ((n = in.read(b, at, b.length - at)) < 0) throw new IOException("It broke off");
        return b;
    }

    private static Map<String, String> query(String s) {
        Map<String, String> q = new HashMap<>();
        for (String p : s.split("&")) { int i = p.indexOf('='); if (i > 0) q.put(p.substring(0, i), android.net.Uri.decode(p.substring(i + 1))); }
        return q;
    }

    private static boolean same(String a, String b) { return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8)); }

    private boolean entered(String cookies) {
        if (cookies != null) for (String k : cookies.split(";")) if (k.trim().startsWith("drizzle=") && same(k.trim().substring(8), token)) return true;
        return false;
    }

    private synchronized void login(String tried) throws Refused {
        if (on != this) throw new Refused(403, "It's off");
        if (same(tried, code)) { wrong = 0; entered = used = SystemClock.elapsedRealtime(); main.post(changed); return; }
        SystemClock.sleep(700);
        if (++wrong < TRIES) throw new Refused(403, "That isn't the code. " + (TRIES - wrong) + (TRIES - wrong == 1 ? " try left" : " tries left"));
        stop("Someone typed five wrong codes, so it's off now.");
        throw new Refused(403, "Too many wrong codes. Turn it on again on the phone");
    }

    // ---- what the page asks for

    private JSONObject answer(String path, boolean post, Map<String, String> q, byte[] body) throws IOException, JSONException, Refused {
        if (!post) switch (path) {
            case "/list": return list();
            case "/file": { File f = file(q.get("d"), q.get("p"), true); return new JSONObject().put("text", Ini.decode(Ini.bytes(f)).text.replace("\r\n", "\n")).put("stamp", f.lastModified()); }
            case "/fonts": return fonts(files(q.get("d")), q.get("p"));
            case "/active": return new JSONObject().put("active", onMain(this::active));
            case "/users": return new JSONObject().put("files", new JSONArray(users(files(q.get("d")), file(q.get("d"), q.get("p"), true), q.get("p"))));
            case "/texts": return texts(files(q.get("d")), file(q.get("d"), q.get("p"), true), q.get("p"));
            case "/look": return look(files(q.get("d")), file(q.get("d"), q.get("p"), true), q.get("p"), q.get("k"), "1".equals(q.get("anew")));
            case "/manual": return manual.part(app.drizzle.engine.Text.whole(q.getOrDefault("page", ""), -1), q.getOrDefault("id", ""));
            case "/folder": return folder(files(q.get("d")), q.get("p"));
            case "/picture": return picture(file(q.get("d"), q.get("p"), false), Math.max(16, Math.min(1600, app.drizzle.engine.Text.whole(q.getOrDefault("most", ""), 96))));
        } else switch (path) {
            case "/colors": return colors(new JSONObject(new String(body, StandardCharsets.UTF_8)).getJSONArray("lines"));
            case "/save": return save(new JSONObject(new String(body, StandardCharsets.UTF_8)));
            case "/letters": return letters(new JSONObject(new String(body, StandardCharsets.UTF_8)));
            case "/install": return install(new JSONObject(new String(body, StandardCharsets.UTF_8)));
            case "/there": return there(new JSONObject(new String(body, StandardCharsets.UTF_8)));
            case "/refresh": refresh(); return new JSONObject();
            case "/new": {
                JSONObject o = new JSONObject(new String(body, StandardCharsets.UTF_8));
                File f = file(o.optString("d"), o.optString("p"), true);
                if (f.exists()) throw new Refused(409, "There is such a file already.");
                String start = !f.getName().toLowerCase(Locale.ROOT).endsWith(".ini") ? "" : "[Rainmeter]\r\nUpdate=1000\r\n\r\n[Text]\r\nMeter=String\r\nFontSize=20\r\nFontColor=255,255,255\r\nAntiAlias=1\r\nText=Hello\r\n";
                put(f, ("\uFEFF" + start).getBytes(StandardCharsets.UTF_16LE));
                return new JSONObject();
            }
            case "/add": {
                File f = file(q.get("d"), q.get("p"), false);
                if (f.exists() && !"1".equals(q.get("force"))) throw new Refused(409, f.getName() + " is there already.");
                write(f, body);
                if (!"1".equals(q.get("more"))) refresh();
                return new JSONObject();
            }
        }
        throw new Refused(404, "There is nothing here");
    }

    private void put(File f, byte[] b) throws IOException { write(f, b); refresh(); }
    private static void write(File f, byte[] b) throws IOException {
        File dir = f.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Can't create " + dir.getName());
        Ini.save(f, b);
    }
    private void refresh() throws IOException { onMain(() -> { desk.refreshAll(); return null; }); }

    private static final String TEXTS = "ini inc txt cfg", PICTURES = "png jpg jpeg bmp gif webp ico tif tiff", FONTS = "ttf otf ttc", MEDIA = TEXTS + " " + PICTURES + " " + FONTS + " wav mp3 ogg flac";
    private static boolean kind(String name, String kinds) { return (" " + kinds + " ").contains(" " + name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) + " "); }

    private Files files(String d) throws Refused {
        List<Files> all = desk.folders();
        int i = app.drizzle.engine.Text.whole(d == null ? "" : d, -1);
        if (i < 0 || i >= all.size()) throw new Refused(404, "This folder isn't there");
        return all.get(i);
    }

    /** A file in a skins folder, by its path there. Nothing leads out of it: no "..", no link, and no other kind of file. */
    private File file(String d, String p, boolean text) throws IOException, Refused {
        String[] parts = parts(p);
        if (parts.length < 2) throw new Refused(400, "It needs a folder of its own, like Mine/" + p);
        if (!kind(parts[parts.length - 1], text ? TEXTS : MEDIA)) throw new Refused(400, "Only files that skins use");
        return inside(files(d), parts, p);
    }
    private static String[] parts(String p) throws Refused {
        if (p == null || p.isEmpty() || p.length() > 400) throw new Refused(400, "Which file?");
        String[] parts = p.split("/", -1);
        for (String s : parts) if (s.isEmpty() || s.startsWith(".") || s.endsWith(".") || s.endsWith(" ") || s.matches(".*[\\\\:*?\"<>|\\p{Cntrl}].*")) throw new Refused(400, "This name can't be used");
        return parts;
    }
    private static File inside(Files in, String[] parts, String p) throws IOException, Refused {
        if (in.only != null && !in.only.equalsIgnoreCase(parts[0])) throw new Refused(400, "Only in " + in.only);
        File f = in.find(Files.ROOT + p.replace('/', '\\'));
        if (f == null || !f.getCanonicalPath().startsWith(in.dir.getCanonicalPath() + File.separator)) throw new Refused(403, "Only in the skins folders");
        return f;
    }

    /** What is in one folder. p is empty for the skins folder itself, where files don't belong. */
    private JSONObject folder(Files in, String p) throws IOException, JSONException, Refused {
        boolean top = p == null || p.isEmpty();
        File[] all = top && in.only != null ? new File[]{in.find(Files.ROOT + in.only)} : (top ? in.dir : inside(in, parts(p), p)).listFiles();
        if (all == null) throw new Refused(404, "This folder isn't there");
        java.util.Arrays.sort(all, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        JSONArray dirs = new JSONArray(), files = new JSONArray();
        for (File f : all) {
            String n = f.getName();
            if (n.startsWith(".") || java.nio.file.Files.isSymbolicLink(f.toPath())) continue;
            if (f.isDirectory()) { if (!n.equals("@Backup")) dirs.put(n); }
            else if (f.isFile() && files.length() < 2000) files.put(new JSONObject().put("name", n).put("size", f.length()).put("time", f.lastModified()).put("kind", top ? "" : kind(n, TEXTS) ? "text" : kind(n, PICTURES) ? "picture" : kind(n, FONTS) ? "font" : ""));
        }
        return new JSONObject().put("dirs", dirs).put("files", files);
    }

    /** A picture from a skin's folder, or a font's name in its own letters, no wider or higher than that many pixels. */
    private static JSONObject picture(File f, int most) throws JSONException, Refused {
        if (kind(f.getName(), FONTS)) {
            String n = app.drizzle.engine.Fonts.family(f);
            android.graphics.Typeface t = null;
            try { t = android.graphics.Typeface.createFromFile(f); } catch (RuntimeException e) { /* said below */ }
            if (n == null || t == null) throw new Refused(400, "The phone can't read this font");
            return new JSONObject().put("name", n).put("png", png(letters(n, t)));
        }
        if (!kind(f.getName(), PICTURES)) throw new Refused(400, "This isn't a picture");
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeFile(f.getPath(), o);
        int w = o.outWidth, h = o.outHeight;
        o.inJustDecodeBounds = false;
        while (Math.max(w, h) / (o.inSampleSize = Math.max(1, o.inSampleSize)) >= most * 2) o.inSampleSize *= 2;
        Bitmap b = w <= 0 || h <= 0 ? null : android.graphics.BitmapFactory.decodeFile(f.getPath(), o);
        if (b == null) throw new Refused(400, "The phone can't show this picture");
        float k = Math.min(1, (float) most / Math.max(b.getWidth(), b.getHeight()));
        if (k < 1) b = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)), true);
        return new JSONObject().put("w", w).put("h", h).put("png", png(b));
    }
    private static String png(Bitmap b) {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, png);
        return Base64.getEncoder().encodeToString(png.toByteArray());
    }

    /** Which of the dropped files can go in, and which would replace one. */
    private JSONObject there(JSONObject o) throws IOException, JSONException {
        JSONArray all = o.getJSONArray("files"), out = new JSONArray();
        for (int i = 0; i < all.length() && i < 5000; i++) {
            JSONObject x = new JSONObject();
            try { x.put("there", file(o.optString("d"), all.getString(i), false).exists()); } catch (Refused e) { x.put("no", e.getMessage()); }
            out.put(x);
        }
        return new JSONObject().put("files", out);
    }

    // ---- packages, in and out

    /** What came last, until the page says what to take from it. */
    private Package waiting;
    private int number;

    private synchronized JSONObject upload(InputStream in, long size) throws IOException, JSONException {
        forget();
        File f = new File(c.getCacheDir(), "pc-in.rmskin");
        try (OutputStream out = new java.io.FileOutputStream(f)) {
            byte[] b = new byte[65536];
            for (long left = size; left > 0; ) { int n = in.read(b, 0, (int) Math.min(b.length, left)); if (n < 0) throw new IOException("It broke off"); out.write(b, 0, n); left -= n; }
        }
        waiting = new Package(f);
        Files home = desk.home(waiting.skins);
        JSONArray parts = new JSONArray();
        for (String n : waiting.skins) parts.put(new JSONObject().put("name", n).put("note", !home.find(Files.ROOT + n).isDirectory() ? "" : waiting.replaces() ? "takes the place of yours, which goes to @Backup" : "added to yours, files with the same name take the place of the old ones"));
        for (String n : waiting.layouts) parts.put(new JSONObject().put("name", n).put("layout", true).put("note", new File(desk.layoutsDir(), n).isDirectory() ? "takes the place of yours" : ""));
        return new JSONObject().put("id", ++number).put("name", waiting.name).put("author", waiting.author).put("version", waiting.version).put("parts", parts).put("plugins", new JSONArray(waiting.plugins));
    }
    private synchronized void forget() {
        if (waiting != null) try { waiting.close(); } catch (IOException e) { /* only a copy */ }
        waiting = null;
        new File(c.getCacheDir(), "pc-in.rmskin").delete();
    }

    /** With no part chosen it only forgets the package. */
    private synchronized JSONObject install(JSONObject o) throws IOException, JSONException, Refused {
        if (waiting == null || o.optInt("id") != number) throw new Refused(409, "Something else came meanwhile. Try it again");
        Package p = waiting;
        try {
            for (boolean layout : new boolean[]{false, true}) {
                java.util.Set<String> want = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                JSONArray a = o.optJSONArray(layout ? "layouts" : "skins");
                for (int i = 0; a != null && i < a.length(); i++) want.add(a.getString(i));
                (layout ? p.layouts : p.skins).retainAll(want);
            }
            if (p.skins.isEmpty() && p.layouts.isEmpty()) return new JSONObject();
            Files home = desk.home(p.skins);
            p.install(home.dir, desk.layoutsDir());
            refresh();
            JSONObject done = new JSONObject().put("d", desk.folders().indexOf(home)).put("skins", new JSONArray(p.skins));
            for (String s : p.loadSkins) if (p.skins.contains(s.replaceAll("\\\\.*", ""))) return done.put("open", s.replace('\\', '/'));
            return done;
        } finally { forget(); }
    }

    private File download(Files in, File f, String p, boolean all) throws IOException {
        Skin s = onMain(() -> { Skin x = show(in, f, p); if (x.width > 0 && x.height > 0) x.draw(new Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))); return x; });
        File to = File.createTempFile("pc-out", ".rmskin", c.getCacheDir());
        try { Package.write(to, s, all); } catch (IOException | RuntimeException e) { to.delete(); throw e; }
        return to;
    }

    // ---- the files that belong together

    private static String at(Files in, File f) {
        String r = in.dir.getPath() + File.separator;
        return f.getPath().startsWith(r) && kind(f.getName(), TEXTS) ? f.getPath().substring(r.length()).replace(File.separatorChar, '/') : null;
    }

    /** A skin's file and what it includes, with their texts, and which of them each option counts from. */
    private JSONObject texts(Files in, File f, String p) throws IOException, JSONException {
        int cut = p.lastIndexOf('/');
        String config = p.substring(0, cut).replace('/', '\\'), name = p.substring(cut + 1);
        Still still = new Still(desk, true);
        JSONArray files = new JSONArray();
        JSONObject from = new JSONObject();
        Map<String, String> known = new HashMap<>();
        List<File> all = new ArrayList<>(List.of(f));
        all.addAll(Skin.includes(still, in, config, name));
        for (File x : all) {
            String at = x == f ? p : at(in, x);
            if (at == null || known.putIfAbsent(x.getPath(), at) != null) continue;
            files.put(new JSONObject().put("p", at).put("text", Ini.decode(Ini.bytes(x)).text.replace("\r\n", "\n")));
        }
        for (Map.Entry<String, File> e : Skin.origins(still, in, config, name).entrySet()) if (known.get(e.getValue().getPath()) != null) from.put(e.getKey(), known.get(e.getValue().getPath()));
        return new JSONObject().put("files", files).put("from", from);
    }

    /** The skins of a suite that include a file, also through another one. */
    private List<String> users(Files in, File f, String p) throws IOException {
        String suite = p.substring(0, p.indexOf('/'));
        List<String> all = new ArrayList<>(), found = new ArrayList<>();
        walk(in.find(Files.ROOT + suite), suite + "/", all, 0, true);
        Still still = new Still(desk, true);
        for (String s : all) if (s.toLowerCase(Locale.ROOT).endsWith(".ini") && !s.equalsIgnoreCase(p) && found.size() < 100) {
            int cut = s.lastIndexOf('/');
            if (Skin.includes(still, in, s.substring(0, cut).replace('/', '\\'), s.substring(cut + 1)).stream().anyMatch(i -> i.getPath().equalsIgnoreCase(f.getPath()))) found.add(s);
        }
        return found;
    }

    // ---- fonts, whose letters the phone draws, because the PC doesn't have them

    private static File fontsOf(Files in, String p) throws Refused {
        if (p == null || p.indexOf('/') <= 0 || p.startsWith(".")) throw new Refused(400, "Which file?");
        return in.find(Files.ROOT + p.substring(0, p.indexOf('/')) + "\\@Resources\\Fonts");
    }

    private JSONObject fonts(Files in, String p) throws JSONException, Refused {
        JSONArray all = new JSONArray();
        for (app.drizzle.engine.Fonts.Named f : desk.fonts().list(fontsOf(in, p), desk.ownFontsDir())) all.put(new JSONObject().put("name", f.name).put("where", f.where).put("latin", f.latin));
        return new JSONObject().put("fonts", all);
    }

    private JSONObject letters(JSONObject o) throws IOException, JSONException, Refused {
        JSONArray names = o.getJSONArray("names"), out = new JSONArray();
        app.drizzle.engine.Fonts all = desk.fonts();
        File suite = fontsOf(files(o.optString("d")), o.optString("p"));
        for (int i = 0; i < names.length() && i < 40; i++) {
            String n = names.getString(i);
            out.put(png(onMain(() -> letters(n, all.face(suite, n)))));
        }
        return new JSONObject().put("letters", out);
    }

    private static Bitmap letters(String n, android.graphics.Typeface face) {
        android.graphics.Paint t = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.SUBPIXEL_TEXT_FLAG);
        t.setTypeface(face);
        t.setTextSize(44);
        t.setColor(0xFFE9EDF3);
        android.graphics.Rect r = new android.graphics.Rect();
        t.getTextBounds(n, 0, n.length(), r);
        Bitmap x = Bitmap.createBitmap(Math.max(1, Math.min(1000, r.right + 4)), 72, Bitmap.Config.ARGB_8888);
        // letters that reach far up or down stay in the picture
        float k = Math.min(1, 68f / Math.max(1, r.height())), y = 50;
        if (r.top + y < 2) y = 2 - r.top * k; else if (r.bottom + y > 70) y = 70 - r.bottom * k;
        Canvas c = new Canvas(x);
        c.translate(2, y);
        c.scale(k, k);
        c.drawText(n, 0, 0, t);
        return x;
    }

    /** The files of the skins in use, as the list has them, and where each one is. */
    private JSONObject active() throws JSONException {
        JSONObject o = new JSONObject();
        List<String> folders = new ArrayList<>();
        for (Files f : desk.folders()) folders.add(f.id);
        for (Desktop d : desk.everywhere()) for (Desktop.Placed p : d.placed) {
            int in = folders.indexOf(Desktop.folder(p.id()));
            if (in >= 0) o.put(in + "/" + p.config.replace('\\', '/') + "/" + p.file, String.join("\n", desk.places(p.id(), p.file, null)));
        }
        return o;
    }

    private JSONObject list() throws IOException, JSONException {
        JSONArray folders = new JSONArray(), schemes = new JSONArray();
        for (Files f : desk.folders()) {
            List<String> l = new ArrayList<>();
            File top = f.only == null ? f.dir : f.find(Files.ROOT + f.only);
            if (top != null) walk(top, f.only == null ? "" : top.getName() + "/", l, 0);
            folders.put(new JSONObject().put("name", f.id.isEmpty() ? "Drizzle's own folder" : f.id).put("files", new JSONArray(l)));
        }
        for (String n : EditActivity.SCHEMES) {
            Lexer.Scheme s = new Lexer.Scheme(asset("LexerStyles-" + n + ".xml"));
            JSONArray color = new JSONArray(), bold = new JSONArray(), italic = new JSONArray();
            for (int i = 0; i < s.color.length; i++) { color.put(hex(s.color[i])); bold.put(s.bold[i]); italic.put(s.italic[i]); }
            schemes.put(new JSONObject().put("back", hex(s.back)).put("color", color).put("bold", bold).put("italic", italic));
        }
        JSONObject active = onMain(() -> { desk.widgets.start(); return active(); });
        return new JSONObject().put("active", active).put("folders", folders).put("schemes", schemes).put("scheme", EditActivity.scheme(desk));
    }
    private static String hex(int c) { return String.format(Locale.ROOT, "#%06x", c & 0xFFFFFF); }

    private static void walk(File dir, String at, List<String> to, int depth) { walk(dir, at, to, depth, depth > 0); }
    private static void walk(File dir, String at, List<String> to, int depth, boolean own) {
        File[] all = dir.listFiles();
        if (all == null || depth > 12) return;
        java.util.Arrays.sort(all, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        for (File f : all) if (f.isDirectory() && !f.getName().equals("@Backup") && !f.getName().startsWith(".") && !java.nio.file.Files.isSymbolicLink(f.toPath())) walk(f, at + f.getName() + "/", to, depth + 1);
        for (File f : all) if (f.isFile() && own && kind(f.getName(), TEXTS) && to.size() < 5000) to.add(at + f.getName());
    }

    private JSONObject colors(JSONArray lines) throws JSONException {
        JSONArray out = new JSONArray();
        synchronized (lexer) {
            for (int i = 0; i < lines.length() && i < 5000; i++) {
                byte[] b = lexer.line(lines.getString(i));
                char[] s = new char[b.length];
                for (int k = 0; k < s.length; k++) s[k] = (char) ('a' + b[k]);
                out.put(new String(s));
            }
        }
        return new JSONObject().put("styles", out);
    }

    private synchronized JSONObject save(JSONObject o) throws IOException, JSONException, Refused {
        File f = file(o.optString("d"), o.optString("p"), true);
        if (!o.optBoolean("force") && f.lastModified() != o.optLong("stamp")) throw new Refused(409, "The file was changed on the phone.");
        Ini.Doc d = Ini.decode(f.isFile() ? Ini.bytes(f) : "\uFEFF\r\n".getBytes(StandardCharsets.UTF_16LE));
        String s = o.getString("text").replace("\r\n", "\n");
        // the file keeps its encoding and line ends
        d.text = d.text.contains("\r\n") || !d.text.contains("\n") ? s.replace("\n", "\r\n") : s;
        put(f, Ini.encode(d));
        return new JSONObject().put("stamp", f.lastModified());
    }

    // ---- how the skin looks: one of its own for the PC, so that it needn't be on the phone's screen

    private Skin shown;
    private String shownFor = "";
    private long lastUpdate;
    void drop() { if (shown != null) shown.close(); shown = null; shownFor = ""; }

    private <T> T onMain(Callable<T> r) throws IOException {
        FutureTask<T> t = new FutureTask<>(r);
        if (Looper.myLooper() == Looper.getMainLooper()) t.run(); else main.post(t);
        try { return t.get(15, TimeUnit.SECONDS); }
        catch (java.util.concurrent.ExecutionException e) { throw e.getCause() instanceof IOException ? (IOException) e.getCause() : new IOException(String.valueOf(e.getCause().getMessage())); }
        catch (InterruptedException | java.util.concurrent.TimeoutException e) { throw new IOException("The phone is busy"); }
    }

    private Skin show(Files in, File f, String p) throws IOException {
        if (on != this) throw new IOException("It's off");
        int cut = p.lastIndexOf('/');
        String now = f.getPath() + f.lastModified();
        if (!now.equals(shownFor)) { drop(); shown = Skin.preview(new Still(desk, true), in, p.substring(0, cut).replace('/', '\\'), p.substring(cut + 1)); shownFor = now; }
        return shown;
    }

    private JSONObject look(Files in, File f, String p, String zoom, boolean anew) throws IOException, JSONException {
        String config = p.substring(0, p.lastIndexOf('/')).replace('/', '\\');
        JSONArray includes = new JSONArray();
        JSONObject o = new JSONObject();
        JSONArray told = new JSONArray(), log = told;
        float asked = 1;
        try { if (zoom != null) asked = Math.max(1, Math.min(16, Float.parseFloat(zoom))); } catch (NumberFormatException e) { /* as it is */ }
        float bigger = asked;
        Bitmap b = null;
        try {
            b = onMain(() -> {
                if (anew) drop();
                show(in, f, p);
                for (File i : shown.includes()) if (at(in, i) != null) includes.put(at(in, i));
                // as many updates as were due since the last look
                if (shown.updateEvery > 0) for (long t = Math.min(20, Math.max(1, 1000 / shown.updateEvery)), i = 0; i < t && SystemClock.elapsedRealtime() - lastUpdate >= shown.updateEvery; i++) shown.update();
                lastUpdate = SystemClock.elapsedRealtime();
                o.put("active", active());
                // for the colors that the text names by a variable, and their transparencies
                JSONObject colors = new JSONObject();
                for (Map.Entry<String, String> v : shown.variables().entrySet()) if (v.getValue() != null && colors.length() < 500 && v.getValue().trim().matches("\\d{1,3}((\\s*,\\s*\\d{1,3}){2,3})?|[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?")) colors.put(v.getKey().toLowerCase(Locale.ROOT), v.getValue().trim());
                o.put("colors", colors);
                List<String> where = new ArrayList<>();
                for (Desktop d : desk.everywhere()) for (Desktop.Placed k : d.placed) if (k.config.equalsIgnoreCase(config) && !k.waiting) { String n = d.isWidget() ? "a widget" : "the " + d.place(); if (!where.contains(n)) where.add(n); }
                if (!where.isEmpty()) o.put("on", String.join(" and ", where));
                for (String[] s : shown.told()) told.put(new JSONObject().put("level", s[0]).put("section", s[1]).put("message", s[2]));
                if (shown.width <= 0 || shown.height <= 0) return null;
                // zoomed in on the page it is drawn bigger, so that it stays sharp, but not without end
                float most = 2000f / Math.max(shown.width, shown.height), k = Math.min(most, Math.max(1, Math.min(bigger, (float) Math.sqrt(2.5e6 / ((double) shown.width * shown.height)))));
                Bitmap x = Bitmap.createBitmap(Math.max(1, Math.round(shown.width * k)), Math.max(1, Math.round(shown.height * k)), Bitmap.Config.ARGB_8888);
                Canvas v = new Canvas(x);
                v.scale(k, k);
                shown.draw(v);
                o.put("w", shown.width).put("h", shown.height);
                return x;
            });
        } catch (IOException e) { o.put("error", e.getMessage()); log = new JSONArray().put(new JSONObject().put("level", Log.Level.ERROR.shown).put("message", e.getMessage())); }
        if (b != null) o.put("png", png(b));
        return o.put("includes", includes).put("log", log);
    }
}
