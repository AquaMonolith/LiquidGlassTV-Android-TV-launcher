package com.liquidglasstv.launcher.web;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** A deliberately narrow HTTP server: only one explicit, time-limited local settings session. */
public final class LocalWebServer implements AutoCloseable {
    public static final long SESSION_MS = 10 * 60 * 1000L;
    private static final int MAX_HEADER = 8192, MAX_BODY = 4096, MAX_BACKUP_BODY = 64 * 1024;
    public interface Host {
        byte[] settings() throws Exception;
        byte[] update(String body) throws Exception;
        byte[] frame() throws Exception;
        byte[] wallpaper(int index) throws Exception;
        default byte[] backups() throws Exception { throw new IllegalArgumentException("Backup unavailable"); }
        default byte[] applyBackup(String body) throws Exception { throw new IllegalArgumentException("Backup unavailable"); }
        default byte[] optimization() throws Exception { throw new IllegalArgumentException("Optimization unavailable"); }
        default byte[] openOptimizationCard(String body) throws Exception { throw new IllegalArgumentException("Optimization unavailable"); }
        default byte[] adbStatus() throws Exception { throw new IllegalArgumentException("ADB unavailable"); }
        default byte[] adbRequest(String body) throws Exception { throw new IllegalArgumentException("ADB unavailable"); }
        default byte[] mediaDiagnostics() throws Exception { throw new IllegalArgumentException("Diagnostics unavailable"); }
        void closed();
    }
    private final Inet4Address address;
    private final int prefix;
    private final byte[] page;
    private final Host host;
    private final ServerSocket listener;
    private final String origin;
    private final String token;
    private final long deadlineNanos;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicReference<InetAddress> pairedClient = new AtomicReference<>();
    private final Set<Socket> clients = ConcurrentHashMap.newKeySet();
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(2, 2, 0,
            TimeUnit.SECONDS, new ArrayBlockingQueue<>(4), r -> {
        Thread t = new Thread(r, "web-settings-request"); t.setDaemon(true); return t;
    });

    public LocalWebServer(Inet4Address address, int prefix, byte[] page, Host host) throws IOException {
        this(address, prefix, page, host, SESSION_MS);
    }

    LocalWebServer(Inet4Address address, int prefix, byte[] page, Host host, long durationMs) throws IOException {
        if (prefix < 1 || prefix > 32 || address.isAnyLocalAddress() || address.isMulticastAddress())
            throw new IllegalArgumentException("Invalid local network address");
        this.address = address;
        this.prefix = prefix;
        this.page = page;
        this.host = host;
        byte[] random = new byte[24];
        new SecureRandom().nextBytes(random);
        token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        listener = new ServerSocket();
        try {
            listener.bind(new InetSocketAddress(address, 0), 8);
            listener.setSoTimeout(1000);
        } catch (IOException e) {
            listener.close();
            throw e;
        }
        origin = "http://" + address.getHostAddress() + ":" + listener.getLocalPort();
        deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(durationMs);
        Thread accept = new Thread(this::acceptLoop, "web-settings-listener");
        accept.setDaemon(true);
        accept.start();
    }

    public String pairingUrl() { return origin + "/#" + token; }
    public String addressUrl() { return origin; }
    public boolean isOpen() { return !closed.get() && System.nanoTime() < deadlineNanos; }

    private void acceptLoop() {
        try {
            while (isOpen()) {
                try {
                    Socket socket = listener.accept();
                    socket.setSoTimeout(2500);
                    // Do not accept routed clients outside the exact local interface subnet.
                    if (!sameSubnet(address, socket.getInetAddress(), prefix)) { socket.close(); continue; }
                    clients.add(socket);
                    try { workers.execute(() -> serve(socket)); }
                    catch (RuntimeException full) { clients.remove(socket); socket.close(); }
                } catch (SocketTimeoutException ignored) { }
            }
        } catch (IOException ignored) { }
        finally { close(); }
    }

    static boolean sameSubnet(InetAddress a, InetAddress b, int prefix) {
        byte[] aa = a.getAddress(), bb = b.getAddress();
        if (aa.length != 4 || bb.length != 4 || prefix < 1 || prefix > 32) return false;
        int n = prefix;
        for (int i = 0; i < 4 && n > 0; i++, n -= 8) {
            int mask = n >= 8 ? 255 : (255 << (8 - n)) & 255;
            if (((aa[i] ^ bb[i]) & mask) != 0) return false;
        }
        return true;
    }

    private void serve(Socket socket) {
        try (Socket client = socket) {
            OutputStream out = client.getOutputStream();
            try {
            if (!isOpen()) { respond(out, 410, "text/plain", bytes("Session ended")); return; }
            Request req;
            try { req = Request.read(client.getInputStream()); }
            catch (Exception malformed) { respond(out, 400, "text/plain", bytes("Bad request")); return; }
            if (!isOpen()) { respond(out, 410, "text/plain", bytes("Session ended")); return; }
            if (!origin.substring(7).equalsIgnoreCase(req.headers.get("host"))) {
                respond(out, 403, "text/plain", bytes("Invalid host")); return;
            }
            String from = req.headers.get("origin");
            if (from != null && !origin.equals(from)) { respond(out, 403, "text/plain", bytes("Invalid origin")); return; }
            if ("GET".equals(req.method) && "/".equals(req.path)) {
                respond(out, 200, "text/html; charset=utf-8", page); return;
            }
            String authorization = req.headers.get("authorization");
            if (authorization == null || !MessageDigest.isEqual(bytes("Bearer " + token), bytes(authorization))) {
                respond(out, 401, "text/plain", bytes("Pairing required")); return;
            }
            pairedClient.compareAndSet(null, client.getInetAddress());
            if (!client.getInetAddress().equals(pairedClient.get())) {
                respond(out, 403, "text/plain", bytes("Another device is paired")); return;
            }
            if ("POST".equals(req.method) && !origin.equals(from)) {
                respond(out, 403, "text/plain", bytes("Missing origin")); return;
            }
            if ("GET".equals(req.method) && "/api/settings".equals(req.path)) {
                respond(out, 200, "application/json; charset=utf-8", host.settings());
            } else if ("POST".equals(req.method) && "/api/settings".equals(req.path)) {
                if (!"application/json".equals(req.headers.get("content-type"))) {
                    respond(out, 415, "text/plain", bytes("JSON required")); return;
                }
                respond(out, 200, "application/json; charset=utf-8", host.update(new String(req.body, StandardCharsets.UTF_8)));
            } else if ("GET".equals(req.method) && "/api/backup".equals(req.path)) {
                respond(out, 200, "application/json; charset=utf-8", host.backups());
            } else if ("POST".equals(req.method) && "/api/backup".equals(req.path)) {
                if (!"application/json".equals(req.headers.get("content-type"))) {
                    respond(out, 415, "text/plain", bytes("JSON required")); return;
                }
                respond(out, 200, "application/json; charset=utf-8", host.applyBackup(new String(req.body, StandardCharsets.UTF_8)));
            } else if ("GET".equals(req.method) && "/api/optimization".equals(req.path)) {
                respond(out, 200, "application/json; charset=utf-8", host.optimization());
            } else if ("POST".equals(req.method) && "/api/optimization".equals(req.path)) {
                if (!"application/json".equals(req.headers.get("content-type"))) {
                    respond(out, 415, "text/plain", bytes("JSON required")); return;
                }
                respond(out, 200, "application/json; charset=utf-8", host.openOptimizationCard(new String(req.body, StandardCharsets.UTF_8)));
            } else if ("GET".equals(req.method) && "/api/adb".equals(req.path)) {
                respond(out, 200, "application/json; charset=utf-8", host.adbStatus());
            } else if ("POST".equals(req.method) && "/api/adb".equals(req.path)) {
                if (!"application/json".equals(req.headers.get("content-type"))) {
                    respond(out, 415, "text/plain", bytes("JSON required")); return;
                }
                respond(out, 200, "application/json; charset=utf-8", host.adbRequest(new String(req.body, StandardCharsets.UTF_8)));
            } else if ("POST".equals(req.method) && "/api/media-diagnostics".equals(req.path)) {
                if (!"application/json".equals(req.headers.get("content-type")) || !"{}".equals(new String(req.body, StandardCharsets.UTF_8))) {
                    respond(out, 400, "text/plain", bytes("Invalid report request")); return;
                }
                respond(out, 200, "application/json; charset=utf-8", host.mediaDiagnostics());
            } else if ("GET".equals(req.method) && "/api/frame".equals(req.path)) {
                byte[] frame = host.frame();
                respond(out, frame == null ? 204 : 200, "image/jpeg", frame == null ? new byte[0] : frame);
            } else if ("GET".equals(req.method) && req.path.matches("/api/wallpaper/[0-9]{1,3}")) {
                byte[] thumb = host.wallpaper(Integer.parseInt(req.path.substring(15)));
                respond(out, thumb == null ? 404 : 200, "image/jpeg", thumb == null ? new byte[0] : thumb);
            } else if ("POST".equals(req.method) && "/api/stop".equals(req.path)) {
                respond(out, 200, "text/plain", bytes("Stopped")); close();
            } else { respond(out, 404, "text/plain", bytes("Not found")); }
        } catch (IllegalArgumentException invalid) {
                respond(out, 400, "text/plain", bytes("Invalid setting"));
            } catch (Exception failed) {
                respond(out, 503, "text/plain", bytes("Unavailable"));
            }
        } catch (IOException ignored) { }
        finally { clients.remove(socket); }
    }

    private static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    private static void respond(OutputStream out, int status, String type, byte[] data) throws IOException {
        String reason;
        switch (status) {
            case 200: reason = "OK"; break; case 204: reason = "No Content"; break;
            case 400: reason = "Bad Request"; break; case 401: reason = "Unauthorized"; break;
            case 403: reason = "Forbidden"; break; case 404: reason = "Not Found"; break;
            case 410: reason = "Gone"; break; case 415: reason = "Unsupported Media Type"; break;
            default: reason = "Service Unavailable";
        }
        out.write(bytes("HTTP/1.1 " + status + " " + reason + "\r\n"
                + "Content-Type: " + type + "\r\nContent-Length: " + data.length + "\r\n"
                + "Connection: close\r\nCache-Control: no-store\r\n"
                + "X-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\n"
                + "X-Frame-Options: DENY\r\n"
                + "Content-Security-Policy: default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; "
                + "img-src blob: 'self'; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'\r\n\r\n"));
        out.write(data);
        out.flush();
    }

    @Override public void close() {
        if (!closed.compareAndSet(false, true)) return;
        try { listener.close(); } catch (IOException ignored) {}
        workers.shutdownNow();
        for (Socket client : clients) try { client.close(); } catch (IOException ignored) { }
        clients.clear();
        host.closed();
    }

    static final class Request {
        String method, path;
        Map<String, String> headers = new HashMap<>();
        byte[] body;
        static Request read(InputStream raw) throws IOException {
            BufferedInputStream in = new BufferedInputStream(raw);
            int[] remaining = {MAX_HEADER};
            String[] start = line(in, remaining).split(" ", -1);
            if (start.length != 3 || (!"GET".equals(start[0]) && !"POST".equals(start[0]))
                    || !("HTTP/1.1".equals(start[2]) || "HTTP/1.0".equals(start[2]))
                    || !start[1].startsWith("/") || start[1].length() > 128) throw new IOException();
            Request r = new Request();
            r.method = start[0]; r.path = start[1];
            while (true) {
                String s = line(in, remaining);
                if (s.isEmpty()) break;
                int colon = s.indexOf(':');
                if (colon < 1) throw new IOException();
                String key = s.substring(0, colon).toLowerCase(Locale.US);
                if (!key.matches("[a-z0-9-]+") || r.headers.containsKey(key)) throw new IOException();
                r.headers.put(key, s.substring(colon + 1).trim());
            }
            if (r.headers.containsKey("transfer-encoding")) throw new IOException();
            String length = r.headers.get("content-length");
            if ("POST".equals(r.method) && length == null) throw new IOException();
            int len = length == null ? 0 : Integer.parseInt(length);
            if (len < 0 || len > ("/api/backup".equals(r.path) ? MAX_BACKUP_BODY : MAX_BODY)
                    || ("GET".equals(r.method) && len != 0)) throw new IOException();
            r.body = new byte[len];
            int pos = 0;
            while (pos < len) {
                int n = in.read(r.body, pos, len - pos);
                if (n < 0) throw new EOFException();
                pos += n;
            }
            return r;
        }
        private static String line(InputStream in, int[] remaining) throws IOException {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            while (remaining[0]-- > 0) {
                int b = in.read();
                if (b < 0) throw new EOFException();
                if (b == '\r') {
                    if (remaining[0]-- <= 0 || in.read() != '\n') throw new IOException();
                    return new String(out.toByteArray(), StandardCharsets.US_ASCII);
                }
                if (b == '\n' || b < 32 && b != '\t' || b >= 127) throw new IOException();
                out.write(b);
            }
            throw new IOException("Header limit");
        }
    }
}
