package com.td.tappytv;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads an M3U channel list. Plain Java, so it runs in a unit test. */
final class Playlist {
    static final class Channel {
        String id = "", name, title, url, logo = "", country = "", userAgent = "", referer = "";
        String[] groups = {};
        int height;              // 1080 for "(1080p)", 0 when the feed does not say
        boolean geoBlocked;
        String key = "";         // how favorites remember it: the name, and for a second channel of that name the address too
        boolean home;            // its list is on the home network
        boolean checkable;       // the weekly check may ask for it

        String quality() { return height == 0 ? "" : height >= 2160 ? "4K" : height + "p"; }

        /** The feed writes 2160 for 4K. */
        boolean atLeast(int min) { return min == 0 || height >= min; }

        boolean in(String group) {
            for (String g : groups) if (g.equals(group)) return true;
            return false;
        }
    }

    private static final Pattern HEIGHT = Pattern.compile("\\s*\\((\\d{3,4})[pi]\\)");
    private static final Pattern TAG = Pattern.compile("\\s*\\[[^\\]]*\\]");

    private static final int LINE_MAX = 8192, NAME_MAX = 300, GUIDES_MAX = 5;
    static final int MOST = 50_000;      // a TV has little memory

    static List<Channel> parse(BufferedReader in) throws IOException {
        List<Channel> out = new ArrayList<>(12000);
        Channel c = null;
        for (String line; (line = in.readLine()) != null && out.size() < MOST; ) {
            if (line.length() > LINE_MAX) continue;
            line = line.trim();
            if (line.startsWith("#EXTINF")) c = info(line);
            else if (c == null || line.isEmpty()) continue;
            else if (line.startsWith("#EXTVLCOPT:http-user-agent=")) c.userAgent = line.substring(27);
            else if (line.startsWith("#EXTVLCOPT:http-referrer=")) c.referer = line.substring(25);
            else if (!line.startsWith("#")) {
                c.url = line;
                if (c.name.isEmpty()) c.name = c.title = lastPart(line);
                out.add(c);
                c = null;
            }
        }
        return out;
    }

    /** A channel without a name shows the end of its address. The rest can hold a password. */
    private static String lastPart(String url) {
        String path = url.split("[?#|]", 2)[0].replaceAll("/+$", "");
        String end = path.substring(path.lastIndexOf('/') + 1);
        return end.isEmpty() ? "No name" : end;
    }

    /** Gives every channel its key. The first one of a name keeps the plain name. */
    static void key(List<Channel> all) {
        java.util.Set<String> names = new java.util.HashSet<>();
        for (Channel c : all) c.key = names.add(c.name) ? c.name : c.name + "\t" + c.url;
    }

    private static Channel info(String line) {
        int comma = -1;
        boolean quoted = false;
        for (int i = 0; i < line.length() && comma < 0; i++) {
            char ch = line.charAt(i);
            if (ch == '"') quoted = !quoted;
            else if (ch == ',' && !quoted) comma = i;
        }
        if (comma < 0) comma = line.lastIndexOf(',');
        Channel c = new Channel();
        c.name = line.substring(comma + 1).trim();
        Matcher m = HEIGHT.matcher(c.name);
        if (c.name.isEmpty()) c.name = attribute(line, "tvg-name").trim();
        c.name = c.name.replaceAll("\\s+", " ");
        if (c.name.length() > NAME_MAX) c.name = c.name.substring(0, NAME_MAX);
        m.reset(c.name);
        if (m.find()) c.height = Integer.parseInt(m.group(1));
        c.title = TAG.matcher(HEIGHT.matcher(c.name).replaceAll("")).replaceAll("").trim();
        if (c.title.isEmpty()) c.title = c.name;
        c.geoBlocked = c.name.contains("[Geo-blocked]");
        c.logo = attribute(line, "tvg-logo");
        if (!c.logo.startsWith("http")) c.logo = "";
        c.userAgent = attribute(line, "http-user-agent");
        c.referer = attribute(line, "http-referrer");
        String group = attribute(line, "group-title");
        c.groups = group.isEmpty() ? new String[]{"Undefined"} : group.split(";");
        // "CNN.us@SD" means the United States
        String id = c.id = attribute(line, "tvg-id");
        int at = id.indexOf('@');
        if (at >= 0) id = id.substring(0, at);
        int dot = id.lastIndexOf('.');
        if (dot >= 0 && id.length() - dot == 3) {
            String code = id.substring(dot + 1).toUpperCase(Locale.ROOT);
            c.country = code.equals("UK") ? "GB" : code;
        }
        return c;
    }

    /** The first line of a list can name its own TV guides. */
    static List<String> guides(String firstLine) {
        List<String> out = new ArrayList<>();
        if (firstLine == null || firstLine.length() > LINE_MAX) return out;
        for (String key : new String[]{"x-tvg-url", "url-tvg"})
            for (String url : attribute(firstLine, key).split(",")) if (url.trim().startsWith("http") && out.size() < GUIDES_MAX) out.add(url.trim());
        return out;
    }

    private static String attribute(String line, String key) {
        int from = line.indexOf(" " + key + "=\"");
        if (from < 0) return "";
        from += key.length() + 3;
        int to = line.indexOf('"', from);
        return to < 0 ? "" : line.substring(from, to);
    }
}
