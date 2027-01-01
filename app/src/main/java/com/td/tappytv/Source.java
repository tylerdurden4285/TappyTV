package com.td.tappytv;

import java.net.IDN;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One channel list the viewer added: a name, an address, and whether it is on. Plain Java, so it runs in a unit test. */
final class Source {
    final int id;
    String name, url;
    boolean on = true;

    Source(int id, String name, String url) { this.id = id; this.name = name; this.url = url; }

    static List<Source> parse(String saved) {
        List<Source> out = new ArrayList<>();
        for (String line : saved.split("\n")) {
            String[] p = line.split("\t", 4);
            if (p.length < 4) continue;
            try {
                Source s = new Source(Integer.parseInt(p[0]), p[3], p[2]);
                s.on = p[1].equals("1");
                out.add(s);
            } catch (NumberFormatException e) {
                continue;      // one bad line must not cost the other lists
            }
        }
        return out;
    }

    static String format(List<Source> all) {
        StringBuilder out = new StringBuilder();
        for (Source s : all) out.append(s.id).append('\t').append(s.on ? 1 : 0).append('\t').append(s.url).append('\t').append(s.name).append('\n');
        return out.toString();
    }

    /** Returns the full web address, or "" when it cannot be one. "https://" may be left out, because typing with a remote is slow. */
    static String address(String typed) {
        String s = typed.trim();
        if (s.isEmpty() || s.matches("(?s).*[\\s\\p{Cntrl}].*")) return "";
        if (!s.contains("://")) s = "https://" + s;
        try {
            URL u = new URL(s);
            String scheme = u.getProtocol(), host = u.getHost();
            if (!scheme.equals("http") && !scheme.equals("https") || host.isEmpty() || u.getPort() > 65535) return "";
            if (!host.startsWith("[")) host = IDN.toASCII(host);
            if (!host.matches("[A-Za-z0-9._-]+|\\[[0-9A-Fa-f:.%]+\\]")) return "";
            String login = u.getUserInfo() == null ? "" : encode(u.getUserInfo()) + "@";
            return scheme + "://" + login + host + (u.getPort() < 0 ? "" : ":" + u.getPort()) + encode(u.getFile());
        } catch (MalformedURLException | IllegalArgumentException e) {
            return "";
        }
    }

    /** Passwords often hold characters that an address may not. */
    private static String encode(String s) {
        StringBuilder out = new StringBuilder();
        for (byte b : s.getBytes(StandardCharsets.UTF_8)) {
            int c = b & 255;
            if (c <= 32 || c >= 127 || "\"<>\\^`{|}".indexOf(c) >= 0) out.append(String.format(Locale.ROOT, "%%%02X", c));
            else out.append((char) c);
        }
        return out.toString().replaceAll("%(?![0-9A-Fa-f]{2})", "%25");
    }

    /** True when the address holds an account. The weekly check leaves such a list alone: the provider could see it as abuse. */
    static boolean isPersonal(String url) {
        return url.matches("(?i)https?://[^/]*@.*|.*[?&;](user(name)?|login|pass(word)?|pwd|token|auth|key|api_?key|mac)=.*");
    }

    /** The name as typed, or the site's own name when it was left empty. */
    static String name(String typed, String url) {
        String s = typed.trim().replaceAll("\\s+", " ");
        return s.isEmpty() ? host(url) : s;
    }

    private static String host(String url) {
        try {
            return new URL(url).getHost();
        } catch (MalformedURLException e) {
            return "My list";
        }
    }
}
