package com.td.tappytv;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Asks a source for its small playlist file, never for video. Plain Java, so its rules run in a unit test. */
final class Probe {
    enum Verdict { ALIVE, DEAD, UNSURE }

    private static final int TIMEOUT_MS = 8_000, READ_MAX = 64 << 10, HOPS = 5;

    static Verdict check(Playlist.Channel c) {
        if (!c.url.startsWith("http")) return Verdict.UNSURE;
        try {
            Answer a = ask(c.url, c);
            Verdict v = judge(a.code, a.body);
            String next = v == Verdict.ALIVE ? firstStream(a.body) : null;
            if (next == null) return v;
            Answer b = ask(new URL(new URL(a.url), next).toString(), c);      // the list of qualities can outlive the channel itself
            return judge(b.code, b.body);
        } catch (IOException | RuntimeException e) {
            return Verdict.DEAD;
        }
    }

    /** A refusal can be a region lock, and a web page can be a "not in your country" page, so neither counts against a channel. */
    static Verdict judge(int code, String body) {
        if (code == 404 || code == 410 || code >= 500) return Verdict.DEAD;
        if (code < 200 || code >= 300) return Verdict.UNSURE;
        String start = body.trim().toLowerCase(java.util.Locale.ROOT);
        return start.startsWith("<!doctype") || start.startsWith("<html") ? Verdict.UNSURE : Verdict.ALIVE;
    }

    /** The first quality in a master playlist, or null when this is already the list of video pieces. */
    static String firstStream(String body) {
        if (!body.contains("#EXT-X-STREAM-INF")) return null;
        boolean next = false;
        for (String line : body.split("\n")) {
            line = line.trim();
            if (line.startsWith("#EXT-X-STREAM-INF")) next = true;
            else if (next && !line.isEmpty() && !line.startsWith("#")) return line;
        }
        return null;
    }

    private static final class Answer { int code; String url, body = ""; }

    private static Answer ask(String url, Playlist.Channel c) throws IOException {
        for (int hop = 0; hop < HOPS; hop++) {
            if (!isPublic(url)) return new Answer();      // code 0 is never counted against a channel
            HttpURLConnection http = (HttpURLConnection) new URL(url).openConnection();
            try {
                http.setConnectTimeout(TIMEOUT_MS);
                http.setReadTimeout(TIMEOUT_MS);
                http.setInstanceFollowRedirects(false);      // by hand, because Java will not follow http to https
                http.setRequestProperty("User-Agent", c.userAgent.isEmpty() ? Tuner.BROWSER : c.userAgent);
                if (!c.referer.isEmpty()) http.setRequestProperty("Referer", c.referer);
                Answer a = new Answer();
                a.code = http.getResponseCode();
                a.url = url;
                String to = http.getHeaderField("Location");
                if (a.code >= 300 && a.code < 400 && to != null) {
                    url = new URL(new URL(url), to).toString();
                    continue;
                }
                if (a.code / 100 == 2) a.body = read(http.getInputStream());
                return a;
            } finally {
                http.disconnect();
            }
        }
        throw new IOException("Too many redirects");
    }

    /** The check runs on its own, so a channel list must not be able to point it at a router or another device at home. */
    static boolean isPublic(String url) throws IOException {
        URL u = new URL(url);
        if (!u.getProtocol().equals("http") && !u.getProtocol().equals("https")) return false;
        for (InetAddress a : InetAddress.getAllByName(u.getHost())) {
            byte[] b = a.getAddress();
            boolean shared = b.length == 4 && (b[0] & 255) == 100 && (b[1] & 192) == 64;      // 100.64.0.0/10
            boolean local6 = b.length == 16 && (b[0] & 254) == 252;                           // fc00::/7
            if (shared || local6 || a.isSiteLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isAnyLocalAddress() || a.isMulticastAddress()) return false;
        }
        return true;
    }

    private static String read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        in = new Capped(in, 1 << 20, 20);
        for (int n; out.size() < READ_MAX && (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
