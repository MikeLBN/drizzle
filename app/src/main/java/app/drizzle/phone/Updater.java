// Drizzle, GPL v2.
package app.drizzle.phone;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

import app.drizzle.BuildConfig;
import app.drizzle.engine.Ini;

/** Gets the newest release from GitHub. While the repository is private GitHub wants a read-only token, which is kept encrypted. */
public final class Updater {
    private Updater() {}

    public static final String REPO = "MikeLBN/drizzle";

    /** GitHub's address, another one only for the tests. */
    static String api = "https://api.github.com";

    /** open: anyone can get it, so no token is sent along. */
    public static final class Release { public int number; public long size; public String version, url, sha; public boolean open; }

    /** Hears how much has come, and stops the download with an exception. */
    public interface Progress { void at(long bytes) throws IOException; }
    /** Hears how Android's installing ended: "" when the user said no, else why it failed. */
    public static java.util.function.Consumer<String> ended;

    /** The repository can't be seen without a token, and there is none. */
    public static final class NeedsToken extends IOException { NeedsToken() { super("GitHub needs a token for this"); } }

    // ---- token

    private static SecretKey key() throws GeneralSecurityException, IOException {
        KeyStore k = KeyStore.getInstance("AndroidKeyStore");
        k.load(null);
        if (k.getKey("token", null) instanceof SecretKey) return (SecretKey) k.getKey("token", null);
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder("token", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }

    public static String token(SharedPreferences p) {
        try {
            String[] s = p.getString("token", "").split(" ");
            if (s.length != 2) return "";
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(s[0], Base64.NO_WRAP)));
            return new String(c.doFinal(Base64.decode(s[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IOException | RuntimeException e) { return ""; }
    }

    public static void setToken(SharedPreferences p, String token) throws IOException {
        if (token.isEmpty()) { p.edit().remove("token").apply(); return; }
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key());
            p.edit().putString("token", Base64.encodeToString(c.getIV(), Base64.NO_WRAP) + " " + Base64.encodeToString(c.doFinal(token.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP)).apply();
        } catch (GeneralSecurityException e) { throw new IOException("This phone can't store the token: " + e.getMessage()); }
    }

    // ---- GitHub

    private static HttpURLConnection ask(String url, String token, String accept) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(20000);
        h.setReadTimeout(60000);
        h.setInstanceFollowRedirects(false);
        h.setRequestProperty("User-Agent", "Drizzle/" + BuildConfig.VERSION_NAME);
        h.setRequestProperty("Accept", accept);
        if (token != null) h.setRequestProperty("Authorization", "Bearer " + token);
        return h;
    }

    /** Asks as anyone could first, and with the token only when that doesn't work. */
    public static Release latest(String token) throws IOException {
        try {
            Release r = latest(null, true);
            r.open = true;
            return r;
        } catch (NeedsToken e) { if (token.isEmpty()) throw e; return latest(token, false); }
    }

    private static Release latest(String token, boolean anyone) throws IOException {
        HttpURLConnection h = ask(api + "/repos/" + REPO + "/releases/latest", token, "application/vnd.github+json");
        try {
            int code = h.getResponseCode();
            if (anyone && code == 404) throw new NeedsToken();
            if (code == 403 && "0".equals(h.getHeaderField("X-RateLimit-Remaining")) || code == 429) throw new IOException("GitHub gets too many questions from this network. Try again in an hour.");
            if (code == 401 || code == 403 || code == 404) throw new IOException("GitHub refused the token (" + code + ")");
            if (code != 200) throw new IOException("GitHub answered " + code);
            try (InputStream in = h.getInputStream()) { return parse(new String(Ini.bytes(in), StandardCharsets.UTF_8)); }
        } finally { h.disconnect(); }
    }

    public static Release parse(String json) throws IOException {
        try {
            JSONObject o = new JSONObject(json);
            Matcher m = Pattern.compile("v(1\\.0\\.(\\d{1,8}))").matcher(o.getString("tag_name"));
            JSONArray a = o.getJSONArray("assets");
            if (m.matches()) for (int i = 0; i < a.length(); i++) {
                JSONObject f = a.getJSONObject(i);
                Release r = new Release();
                r.version = m.group(1);
                r.number = Integer.parseInt(m.group(2));
                r.url = f.getString("url");
                r.sha = f.optString("digest", "");
                r.size = f.optLong("size");
                if (f.getString("name").endsWith(".apk") && r.url.startsWith(api + "/repos/" + REPO + "/") && r.sha.matches("sha256:[0-9a-f]{64}")) return r;
            }
        } catch (JSONException e) { /* below */ }
        throw new IOException("The newest release isn't complete yet. Try again in a few minutes.");
    }

    /** Downloads, checks the file against GitHub's SHA-256 and hands it to Android, which asks before it installs. */
    public static void install(Context c, Release r, String token, Progress progress) throws IOException {
        File f = new File(c.getCacheDir(), "update.apk");
        try {
            HttpURLConnection h = ask(r.url, r.open ? null : token, "application/octet-stream");
            int code = h.getResponseCode();
            if (code >= 300 && code < 400) {
                // the file is on GitHub's storage, which must not get the token
                String next = h.getHeaderField("Location");
                h.disconnect();
                if (next == null || !next.startsWith("https://")) throw new IOException("GitHub sent no download address");
                h = ask(next, null, "application/octet-stream");
                code = h.getResponseCode();
            }
            if (code != 200) throw new IOException("GitHub answered " + code);
            MessageDigest d;
            try { d = MessageDigest.getInstance("SHA-256"); } catch (GeneralSecurityException e) { throw new IOException(e); }
            try (InputStream in = h.getInputStream(); OutputStream out = new FileOutputStream(f)) {
                byte[] b = new byte[65536];
                long all = 0;
                for (int n; (n = in.read(b)) > 0; ) { out.write(b, 0, n); d.update(b, 0, n); progress.at(all += n); }
            } finally { h.disconnect(); }
            StringBuilder s = new StringBuilder("sha256:");
            for (byte x : d.digest()) s.append(String.format(java.util.Locale.US, "%02x", x));
            if (!s.toString().equals(r.sha)) throw new IOException("The download was damaged. Try again.");

            PackageInstaller pi = c.getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            p.setAppPackageName(c.getPackageName());
            int id = pi.createSession(p);
            try (PackageInstaller.Session session = pi.openSession(id)) {
                try (InputStream in = new FileInputStream(f); OutputStream out = session.openWrite("drizzle", 0, f.length())) {
                    byte[] b = new byte[65536];
                    for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
                    session.fsync(out);
                }
                Intent i = new Intent(c, Installed.class);
                int flags = PendingIntent.FLAG_UPDATE_CURRENT | (android.os.Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                session.commit(PendingIntent.getBroadcast(c, id, i, flags).getIntentSender());
            }
        } finally { f.delete(); }
    }

    /** Android's answers while it installs: a question to pass on to the user, or an error. */
    public static final class Installed extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent ask = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (ask != null) c.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } else if (status != PackageInstaller.STATUS_SUCCESS) {
                String why = status == PackageInstaller.STATUS_FAILURE_ABORTED ? "" : status == PackageInstaller.STATUS_FAILURE_STORAGE ? "The phone has too little free space for it" : "Android didn't install it: " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                if (ended != null) ended.accept(why);
                else if (!why.isEmpty()) Toast.makeText(c, why, Toast.LENGTH_LONG).show();
            }
        }
    }
}
