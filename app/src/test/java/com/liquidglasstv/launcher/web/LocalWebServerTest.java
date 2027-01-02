package com.liquidglasstv.launcher.web;

import org.junit.Test;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public class LocalWebServerTest {
    private static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    private static class Host implements LocalWebServer.Host {
        final AtomicInteger updates = new AtomicInteger(), frames = new AtomicInteger(), cards = new AtomicInteger(), backups = new AtomicInteger(), adb = new AtomicInteger(), diagnostics = new AtomicInteger();
        final CountDownLatch ended = new CountDownLatch(1);
        public byte[] settings() { return bytes("{}"); }
        public byte[] update(String body) {
            if (!"allowed".equals(body)) throw new IllegalArgumentException();
            updates.incrementAndGet(); return bytes("{}");
        }
        public byte[] frame() { frames.incrementAndGet(); return bytes("test-frame"); }
        public byte[] wallpaper(int i) { return i == 0 ? bytes("thumb") : null; }
        public byte[] backups() { return bytes("{}"); }
        public byte[] applyBackup(String body) {
            if (!"confirmed-backup".equals(body) && body.length()!=5000) throw new IllegalArgumentException();
            backups.incrementAndGet(); return bytes("{}");
        }
        public byte[] optimization() { return bytes("{}"); }
        public byte[] openOptimizationCard(String body) {
            if (!"confirmed-card".equals(body)) throw new IllegalArgumentException();
            cards.incrementAndGet(); return bytes("{}");
        }
        public byte[] adbStatus() { return bytes("{}"); }
        public byte[] adbRequest(String body) {
            if (!"confirmed-adb".equals(body)) throw new IllegalArgumentException();
            adb.incrementAndGet(); return bytes("{}");
        }
        public byte[] mediaDiagnostics() { diagnostics.incrementAndGet(); return bytes("{\"report\":\"flags only\"}"); }
        public void closed() { ended.countDown(); }
    }
    private static LocalWebServer server(Host host, long ms) throws Exception {
        return new LocalWebServer((Inet4Address) InetAddress.getByName("127.0.0.1"), 8, bytes("<html>test"), host, ms);
    }
    private static String request(LocalWebServer server, String method, String path, String token,
                                  String origin, String hostOverride, String body) throws Exception {
        URI uri = URI.create(server.addressUrl());
        StringBuilder headers = new StringBuilder(method).append(" ").append(path).append(" HTTP/1.1\r\nHost: ")
                .append(hostOverride == null ? uri.getAuthority() : hostOverride).append("\r\n");
        if (origin != null) headers.append("Origin: ").append(origin).append("\r\n");
        if (token != null) headers.append("Authorization: Bearer ").append(token).append("\r\n");
        if (body != null) headers.append("Content-Type: application/json\r\nContent-Length: ")
                .append(bytes(body).length).append("\r\n");
        headers.append("\r\n");
        try (Socket socket = new Socket(uri.getHost(), uri.getPort())) {
            socket.setSoTimeout(2000);
            socket.getOutputStream().write(bytes(headers.toString()));
            if (body != null) socket.getOutputStream().write(bytes(body));
            socket.getOutputStream().flush();
            ByteArrayOutputStream response = new ByteArrayOutputStream();
            InputStream in = socket.getInputStream();
            byte[] buf = new byte[2048];
            int n; while ((n = in.read(buf)) != -1) response.write(buf, 0, n);
            return new String(response.toByteArray(), StandardCharsets.UTF_8);
        }
    }
    private static void status(int code, String response) {
        assertTrue(response, response.startsWith("HTTP/1.1 " + code + " "));
    }

    @Test public void actualSocketPairingAndWriteRestrictions() throws Exception {
        Host host = new Host();
        try (LocalWebServer server = server(host, 60_000)) {
            String origin = server.addressUrl(), token = URI.create(server.pairingUrl()).getFragment();
            assertEquals(32, token.length());
            assertFalse(server.addressUrl().contains(token));
            String html = request(server, "GET", "/", null, null, null, null);
            status(200, html); assertFalse(html.contains(token));
            assertTrue(html.contains("Cache-Control: no-store"));
            status(401, request(server, "GET", "/api/frame", null, null, null, null));
            status(401, request(server, "GET", "/api/settings", "wrong", null, null, null));
            status(401, request(server, "POST", "/api/settings", null, origin, null, "allowed"));
            status(401, request(server, "POST", "/api/stop", null, origin, null, ""));
            status(403, request(server, "GET", "/", null, null, "evil.example", null));
            status(403, request(server, "POST", "/api/settings", token, "http://evil.example", null, "allowed"));
            status(403, request(server, "POST", "/api/settings", token, null, null, "allowed"));
            assertEquals(0, host.frames.get()); assertEquals(0, host.updates.get());
            status(200, request(server, "GET", "/api/settings", token, null, null, null));
            status(200, request(server, "GET", "/api/frame", token, null, null, null));
            assertEquals(1, host.frames.get());
            status(200, request(server, "GET", "/api/wallpaper/0", token, null, null, null));
            status(404, request(server, "GET", "/api/wallpaper/99", token, null, null, null));
            status(404, request(server, "POST", "/api/shell", token, origin, null, "allowed"));
            status(400, request(server, "POST", "/api/settings", token, origin, null, "arbitrary"));
            status(200, request(server, "POST", "/api/settings", token, origin, null, "allowed"));
            assertEquals(1, host.updates.get());
            status(200, request(server, "POST", "/api/stop", token, origin, null, ""));
            assertTrue(host.ended.await(2, TimeUnit.SECONDS));
            assertFalse(server.isOpen());
        }
    }

    @Test public void optimizationUsesSamePairingOriginAndExactPostEndpoint() throws Exception {
        Host host = new Host();
        try (LocalWebServer server = server(host, 60_000)) {
            String origin = server.addressUrl(), token = URI.create(server.pairingUrl()).getFragment();
            status(401, request(server, "GET", "/api/optimization", null, null, null, null));
            status(401, request(server, "POST", "/api/optimization", null, origin, null, "confirmed-card"));
            status(403, request(server, "POST", "/api/optimization", token, null, null, "confirmed-card"));
            status(403, request(server, "POST", "/api/optimization", token, "http://evil.example", null, "confirmed-card"));
            status(403, request(server, "POST", "/api/optimization", token, origin, "evil.example", "confirmed-card"));
            assertEquals(0, host.cards.get());
            status(200, request(server, "GET", "/api/optimization", token, null, null, null));
            status(400, request(server, "POST", "/api/optimization", token, origin, null, "arbitrary"));
            status(404, request(server, "POST", "/api/optimization/shell", token, origin, null, "confirmed-card"));
            status(200, request(server, "POST", "/api/optimization", token, origin, null, "confirmed-card"));
            assertEquals(1, host.cards.get());
        }
    }

    @Test public void backupsShareAuthenticationAndOnlyBackupEndpointHasLargerBound() throws Exception {
        Host host = new Host();
        try (LocalWebServer server = server(host, 60_000)) {
            String origin = server.addressUrl(), token = URI.create(server.pairingUrl()).getFragment();
            status(401, request(server,"GET","/api/backup",null,null,null,null));
            status(401, request(server,"POST","/api/backup",null,origin,null,"confirmed-backup"));
            status(403, request(server,"POST","/api/backup",token,null,null,"confirmed-backup"));
            status(403, request(server,"POST","/api/backup",token,"http://evil.example",null,"confirmed-backup"));
            status(200, request(server,"GET","/api/backup",token,null,null,null));
            status(400, request(server,"POST","/api/backup",token,origin,null,"arbitrary"));
            char[] chars = new char[5000]; java.util.Arrays.fill(chars,'x');
            String body = new String(chars);
            status(400, request(server,"POST","/api/settings",token,origin,null,body));
            status(200, request(server,"POST","/api/backup",token,origin,null,body));
            status(200, request(server,"POST","/api/backup",token,origin,null,"confirmed-backup"));
            assertEquals(2,host.backups.get());
        }
    }

    @Test public void adbNeverBypassesPairingOriginOrExactEndpoint() throws Exception {
        Host host = new Host();
        try(LocalWebServer server=server(host,60_000)){
            String origin=server.addressUrl(),token=URI.create(server.pairingUrl()).getFragment();
            status(401,request(server,"GET","/api/adb",null,null,null,null));
            status(401,request(server,"POST","/api/adb",null,origin,null,"confirmed-adb"));
            status(403,request(server,"POST","/api/adb",token,null,null,"confirmed-adb"));
            status(403,request(server,"POST","/api/adb",token,"http://evil.example",null,"confirmed-adb"));
            status(404,request(server,"POST","/api/adb/shell",token,origin,null,"confirmed-adb"));
            status(400,request(server,"POST","/api/adb",token,origin,null,"raw shell"));
            assertEquals(0,host.adb.get());
            status(200,request(server,"GET","/api/adb",token,null,null,null));
            status(200,request(server,"POST","/api/adb",token,origin,null,"confirmed-adb"));
            assertEquals(1,host.adb.get());
        }
    }

    @Test public void diagnosticsIsExplicitReadOnlyAuthenticatedNoStore() throws Exception {
        Host host = new Host();
        try (LocalWebServer server = server(host, 60_000)) {
            String origin=server.addressUrl(),token=URI.create(server.pairingUrl()).getFragment();
            String route="/api/media-diagnostics";
            status(401,request(server,"POST",route,null,origin,null,"{}"));
            status(403,request(server,"POST",route,token,null,null,"{}"));
            status(403,request(server,"POST",route,token,"http://evil.example",null,"{}"));
            status(403,request(server,"POST",route,token,origin,"evil.example","{}"));
            status(404,request(server,"GET",route,token,null,null,null));
            status(400,request(server,"POST",route,token,origin,null,"{\"action\":\"start\"}"));
            status(400,request(server,"POST",route,token,origin,null,"{\"action\":\"clear\"}"));
            assertEquals(0,host.diagnostics.get());
            String report=request(server,"POST",route,token,origin,null,"{}");
            status(200,report);assertTrue(report.contains("Cache-Control: no-store"));
            assertTrue(report.contains("flags only"));assertEquals(1,host.diagnostics.get());
            status(200,request(server,"POST","/api/stop",token,origin,null,""));
            assertTrue(host.ended.await(2, TimeUnit.SECONDS));assertFalse(server.isOpen());
            assertEquals(1,host.diagnostics.get());
        }
    }

    @Test public void sessionExpiresWithoutClientAndPairingTokenChanges() throws Exception {
        Host host = new Host();
        try (LocalWebServer first = server(host, 50); LocalWebServer second = server(new Host(), 60000)) {
            assertNotEquals(URI.create(first.pairingUrl()).getFragment(), URI.create(second.pairingUrl()).getFragment());
            assertTrue(host.ended.await(3, TimeUnit.SECONDS));
            assertFalse(first.isOpen()); assertTrue(second.isOpen());
        }
    }

    @Test public void subnetRestrictionIncludesOnlyLocalPeers() throws Exception {
        InetAddress tv = InetAddress.getByName("192.168.10.22");
        assertTrue(LocalWebServer.sameSubnet(tv, InetAddress.getByName("192.168.10.96"), 24));
        assertFalse(LocalWebServer.sameSubnet(tv, InetAddress.getByName("192.168.11.96"), 24));
        assertTrue(LocalWebServer.sameSubnet(tv, InetAddress.getByName("192.168.10.31"), 28));
        assertFalse(LocalWebServer.sameSubnet(tv, InetAddress.getByName("192.168.10.32"), 28));
        assertFalse(LocalWebServer.sameSubnet(tv, InetAddress.getByName("2001:db8::1"), 24));
    }
}
