// Drizzle, GPL v2.
package app.drizzle.ui;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.drizzle.engine.Ini;

/** Parts of Rainmeter's manual for the PC editor. Only pages that the index names are loaded, from docs.rainmeter.net alone, when someone asks for one, and kept for a while. */
final class Manual {
    static final String HOST = "docs.rainmeter.net", SITE = "https://" + HOST + "/";
    private static final int MOST = 3_000_000;
    private static final long FRESH = 30L * 24 * 3600_000;
    private final Context c;
    private JSONArray pages;
    Manual(Context c) { this.c = c; }

    /** The part about id on a page of the index, as an address and what is on it: words, and lists that begin with a tag's name. */
    synchronized JSONObject part(int page, String id) throws IOException, JSONException {
        if (pages == null) try (InputStream in = c.getAssets().open("editor/manual.json")) { pages = new JSONObject(new String(Ini.bytes(in), StandardCharsets.UTF_8)).getJSONArray("pages"); }
        if (page < 0 || page >= pages.length()) throw new IOException("There is no such page");
        String at = SITE + pages.getString(page), s = page(at);
        String part = cut(s, id);
        if (part == null) throw new IOException("The manual has changed here. The full page may still have it.");
        return new JSONObject().put("nodes", clean(part, at));
    }

    private String page(String at) throws IOException {
        File dir = new File(c.getCacheDir(), "manual"), f = new File(dir, at.substring(SITE.length()).replace('/', '_') + ".html");
        long age = System.currentTimeMillis() - f.lastModified();
        if (f.isFile() && age >= 0 && age < FRESH) return read(f);
        try {
            byte[] b = load(at);
            dir.mkdirs();
            Ini.save(f, b);
            return new String(b, StandardCharsets.UTF_8);
        } catch (IOException e) {
            if (f.isFile()) return read(f);
            throw new IOException("The phone can't reach " + HOST + " now.");
        }
    }
    private static String read(File f) throws IOException { return new String(Ini.bytes(f), StandardCharsets.UTF_8); }

    private static byte[] load(String at) throws IOException {
        URL u = new URL(at);
        for (int hop = 0; hop < 4; hop++) {
            if (!u.getProtocol().equals("https") || !u.getHost().equals(HOST) || u.getPort() != -1) throw new IOException("Another site");
            HttpURLConnection h = (HttpURLConnection) u.openConnection();
            try {
                h.setConnectTimeout(8000);
                h.setReadTimeout(10000);
                h.setInstanceFollowRedirects(false);
                int code = h.getResponseCode();
                if (code >= 300 && code < 400 && h.getHeaderField("Location") != null) { u = new URL(u, h.getHeaderField("Location")); continue; }
                if (code != 200) throw new IOException("It answered " + code);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try (InputStream in = h.getInputStream()) {
                    byte[] b = new byte[16384];
                    for (int n; (n = in.read(b)) >= 0; ) { out.write(b, 0, n); if (out.size() > MOST) throw new IOException("Too big"); }
                }
                return out.toByteArray();
            } finally { h.disconnect(); }
        }
        throw new IOException("Too many redirects");
    }

    // ---- the part

    private static final Pattern TAG = Pattern.compile("<!--.*?-->|<(/?)([A-Za-z][A-Za-z0-9]*)((?:\"[^\"]*\"|'[^']*'|[^>\"'])*)>", Pattern.DOTALL);

    /** A term with its text, a heading with what follows it, or with no id the page's beginning. "=Name" is a term without an id that has Name in it. */
    static String cut(String s, String id) {
        if (id.isEmpty()) {
            // after the page's own title, up to the first list or heading of its text
            Matcher h = Pattern.compile("</h1>", Pattern.CASE_INSENSITIVE).matcher(s);
            int from = h.find() ? h.end() : 0;
            Matcher end = Pattern.compile("<(?:h2(?![^>]*alert)|dl|/article|/main|footer)\\b", Pattern.CASE_INSENSITIVE).matcher(s);
            return s.substring(from, end.find(from) ? end.start() : s.length());
        }
        int at = -1, term = -1;
        if (id.startsWith("=")) {
            Matcher t = Pattern.compile("<dt\\b[^>]*>.*?</dt>", Pattern.DOTALL).matcher(s);
            while (at < 0 && t.find()) if (t.group().contains(">" + id.substring(1) + "<")) at = term = t.start();
        } else {
            String e = id.replace("&", "&amp;").replace("\"", "&quot;");
            for (String q : new String[]{"id=\"" + e + "\"", "id=" + e + ">", "id=" + e + " ", "id='" + e + "'"}) if (at < 0) at = s.indexOf(q);
            if (at >= 0) { int dt = s.lastIndexOf("<dt", at), close = s.lastIndexOf("</dt>", at); if (dt >= 0 && dt > close) term = dt; }
        }
        if (at < 0) return null;
        Matcher m = TAG.matcher(s);
        if (term >= 0) {
            int lists = 0;
            boolean told = false;
            for (int i = term; m.find(i); i = m.end()) {
                String n = m.group(2);
                if (n == null) continue;
                boolean close = !m.group(1).isEmpty();
                n = n.toLowerCase(Locale.ROOT);
                if (n.equals("dl")) { if (!close) lists++; else if (lists-- == 0) return s.substring(term, m.start()); }
                else if (lists == 0 && n.equals("dd") && close) told = true;
                else if (lists == 0 && told && n.equals("dt") && !close) return s.substring(term, m.start());
            }
            return s.substring(term);
        }
        int from = s.lastIndexOf('<', at);
        if (!m.find(from) || m.start() != from || m.group(2) == null) return null;
        String n = m.group(2).toLowerCase(Locale.ROOT);
        if (!n.matches("h[1-6]")) return null;
        Matcher end = Pattern.compile("<(?:h[1-" + n.charAt(1) + "](?![^>]*alert)|/article|/main|footer)\\b", Pattern.CASE_INSENSITIVE).matcher(s);
        return s.substring(from, end.find(m.end()) ? end.start() : s.length());
    }

    // ---- only plain formatting: the page makes elements of these names itself, never from the text

    private static final Set<String> KEPT = Set.of("p", "b", "strong", "i", "em", "code", "pre", "br", "ul", "ol", "li", "dl", "dt", "dd", "small", "h2", "h3", "h4", "table", "tbody", "thead", "tr", "td", "th", "blockquote", "a", "sub", "sup", "kbd", "div"),
            GONE = Set.of("script", "style", "svg", "noscript", "iframe", "object", "template", "button", "select", "textarea", "title", "video", "audio", "canvas", "math");

    static JSONArray clean(String s, String at) throws JSONException {
        JSONArray top = new JSONArray();
        Deque<JSONArray> open = new ArrayDeque<>();
        open.push(top);
        Matcher m = TAG.matcher(s);
        int i = 0, many = 0;
        String gone = null;
        while (i < s.length() && many < 20000) {
            boolean found = m.find(i);
            String words = s.substring(i, found ? m.start() : s.length());
            if (gone == null && !words.isEmpty()) { open.peek().put(plain(words)); many++; }
            if (!found) break;
            i = m.end();
            if (m.group(2) == null) continue;
            String n = m.group(2).toLowerCase(Locale.ROOT);
            boolean close = !m.group(1).isEmpty();
            if (gone != null) { if (close && n.equals(gone)) gone = null; continue; }
            if (GONE.contains(n)) { if (!close && !m.group(3).endsWith("/")) gone = n; continue; }
            if (!KEPT.contains(n)) continue;
            if (close) {
                boolean there = false;
                for (JSONArray o : open) if (o != top && o.getString(0).equals(n)) { there = true; break; }
                while (there && !open.pop().getString(0).equals(n)) { /* what wasn't closed inside it */ }
                continue;
            }
            JSONArray x = new JSONArray().put(n);
            if (n.equals("a")) x.put(link(m.group(3), at));
            many++;
            open.peek().put(x);
            if (!n.equals("br") && open.size() < 60) open.push(x);
        }
        return top;
    }

    /** A link's address on the web, or nothing. */
    private static String link(String attributes, String at) {
        Matcher h = Pattern.compile("\\bhref\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", Pattern.CASE_INSENSITIVE).matcher(attributes);
        if (!h.find()) return "";
        String to = plain(h.group(1) != null ? h.group(1) : h.group(2) != null ? h.group(2) : h.group(3)).trim();
        try {
            // as the manual's source writes its own pages
            URI u = to.startsWith("!") ? new URI(SITE + "manual/" + to.substring(1)) : new URI(at).resolve(to);
            return ("https".equals(u.getScheme()) || "http".equals(u.getScheme())) && u.getHost() != null && u.getUserInfo() == null ? u.toString() : "";
        } catch (java.net.URISyntaxException | IllegalArgumentException e) { return ""; }
    }

    private static final Pattern ENTITY = Pattern.compile("&(?:#\\d{1,7}|#[xX][0-9a-fA-F]{1,6}|[A-Za-z][A-Za-z0-9]{1,30});");
    private static String plain(String s) {
        if (s.indexOf('&') < 0) return s;
        Matcher m = ENTITY.matcher(s);
        StringBuilder b = new StringBuilder();
        int i = 0;
        while (m.find()) { b.append(s, i, m.start()).append(m.group().equals("&nbsp;") ? "\u00A0" : android.text.Html.fromHtml(m.group(), 0).toString()); i = m.end(); }
        return b.append(s.substring(i)).toString();
    }
}
