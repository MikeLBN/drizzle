package app.drizzle.phone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import app.drizzle.engine.TinyServer;

/** Updates before and after the repository can be seen by everyone. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class UpdaterTest {
    private final List<String> asked = Collections.synchronizedList(new ArrayList<>());
    private TinyServer server;

    private void github(boolean open, String more) throws IOException {
        server = new TinyServer((p, h, a) -> {
            String key = h.get("Authorization");
            asked.add(p + " " + key);
            String at = "http://" + h.get("Host");
            if (more != null) { a.send(403, new byte[0], more); return; }
            if (!open && !"Bearer good".equals(key)) { a.send(key == null ? 404 : 401, "{}".getBytes()); return; }
            a.send(200, ("{\"tag_name\":\"v1.0.99\",\"assets\":[{\"name\":\"drizzle-1.0.99.apk\",\"url\":\"" + at + "/repos/MikeLBN/drizzle/releases/assets/1\",\"digest\":\"sha256:" + "ab".repeat(32) + "\"}]}").getBytes());
        });
        Updater.api = server.at;
    }
    @After public void back() throws IOException { Updater.api = "https://api.github.com"; server.close(); }

    @Test public void whilePrivate() throws Exception {
        github(false, null);
        assertThrows(Updater.NeedsToken.class, () -> Updater.latest(""));
        Updater.Release r = Updater.latest("good");
        assertEquals(99, r.number);
        assertFalse(r.open);
        assertTrue(assertThrows(IOException.class, () -> Updater.latest("old")).getMessage().contains("refused the token"));
    }

    @Test public void oncePublic() throws Exception {
        github(true, null);
        assertTrue(Updater.latest("").open);
        assertTrue(Updater.latest("good").open);
        for (String s : asked) assertEquals("the token stays on the phone", "/repos/MikeLBN/drizzle/releases/latest null", s);
    }

    @Test public void tooManyQuestions() throws Exception {
        github(true, "X-RateLimit-Remaining: 0");
        assertTrue(assertThrows(IOException.class, () -> Updater.latest("")).getMessage().contains("too many questions"));
    }
}
