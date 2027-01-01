package com.td.tappytv;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;

/** Opens the addresses that a channel list names. A list from the internet must not be able to point the TV at a router or another device at home. */
final class Web {
    private static final int HOPS = 6;

    /** True for a list that is itself on the home network. Such a list may name other devices there. */
    static boolean isHome(String url) throws IOException { return !Probe.isPublic(url); }

    /** Follows a move from http to https too, which Android does not do by itself and short links often need. */
    static HttpURLConnection open(String url, boolean home, int readTimeoutMs) throws IOException {
        for (int hop = 0; hop < HOPS; hop++) {
            url = Source.address(url);
            if (url.isEmpty() || !home && !Probe.isPublic(url)) throw new IOException("This address is not allowed");
            HttpURLConnection http = (HttpURLConnection) new URL(url).openConnection();
            http.setConnectTimeout(15_000);
            http.setReadTimeout(readTimeoutMs);
            http.setInstanceFollowRedirects(false);
            int code;
            try {
                code = http.getResponseCode();
            } catch (IOException | RuntimeException e) {
                http.disconnect();
                throw e;
            }
            String next = http.getHeaderField("Location");
            if (code < 300 || code >= 400 || next == null) return http;
            http.disconnect();
            url = new URL(new URL(url), next.trim().replace(" ", "%20")).toString();
        }
        throw new IOException("The address keeps moving");
    }
}
