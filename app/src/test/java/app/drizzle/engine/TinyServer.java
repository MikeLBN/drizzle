package app.drizzle.engine;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;

/** A web server for tests, one connection after the other. */
public final class TinyServer implements AutoCloseable {
    public interface Site { void answer(String path, Map<String, String> headers, Answer a) throws IOException; }

    public static final class Answer {
        private final OutputStream out;
        Answer(OutputStream out) { this.out = out; }
        public void send(int code, byte[] body, String... headers) throws IOException {
            start(code, headers);
            out.write(body);
        }
        public OutputStream start(int code, String... headers) throws IOException {
            StringBuilder b = new StringBuilder("HTTP/1.1 " + code + " Test\r\nConnection: close\r\n");
            for (String h : headers) b.append(h).append("\r\n");
            out.write(b.append("\r\n").toString().getBytes(StandardCharsets.ISO_8859_1));
            return out;
        }
    }

    private final ServerSocket socket = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
    public final String at = "http://127.0.0.1:" + socket.getLocalPort();

    public TinyServer(Site site) throws IOException {
        Thread t = new Thread(() -> {
            while (!socket.isClosed()) try (Socket s = socket.accept()) {
                StringBuilder b = new StringBuilder();
                for (int c; b.indexOf("\r\n\r\n") < 0 && (c = s.getInputStream().read()) >= 0; ) b.append((char) c);
                String[] l = b.toString().split("\r\n");
                Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                for (int i = 1; i < l.length; i++) { int c = l[i].indexOf(':'); if (c > 0) headers.put(l[i].substring(0, c), l[i].substring(c + 1).trim()); }
                if (l[0].indexOf(' ') > 0) site.answer(l[0].split(" ")[1], headers, new Answer(s.getOutputStream()));
                s.getOutputStream().flush();
            } catch (IOException e) { /* closed, or the other side hung up */ }
        });
        t.setDaemon(true);
        t.start();
    }

    @Override public void close() throws IOException { socket.close(); }
}
