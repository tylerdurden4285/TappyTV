package com.td.tappytv;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** What the app remembers: favorites, recent channels, the filters, the channel lists, and the last copy of each. */
final class Store {
    private static final long FRESH_MS = 12 * 3600_000L;
    private static final int RECENT_MAX = 24;
    private static final long FEED_MAX = 24L << 20;      // the iptv-org list is about 3 MB

    private final Context context;
    private final SharedPreferences prefs;
    final File guide;
    final LinkedHashSet<String> favorites;
    final ArrayList<String> recent;
    final List<Source> sources;
    private static final Map<Integer, Object> LOCKS = new ConcurrentHashMap<>();
    private static final long LIST_SECONDS = 180;      // the longest one list may take

    Store(Context context) {
        this.context = context;
        prefs = context.getSharedPreferences("tappytv", Context.MODE_PRIVATE);
        guide = new File(context.getNoBackupFilesDir(), "guide.txt");
        favorites = new LinkedHashSet<>(lines("favorites"));
        recent = new ArrayList<>(lines("recent"));
        sources = Source.parse(get("lists"));
        if (!prefs.contains("lists")) {      // the first start, or the first after version 1.4
            for (String old : new String[]{"feed.m3u", "guide.txt"}) new File(context.getFilesDir(), old).delete();
            if (BuildConfig.STARTER_URL.isEmpty()) put("lists", "");
            else add(BuildConfig.STARTER_NAME, BuildConfig.STARTER_URL);
        }
    }

    String get(String key) { return prefs.getString(key, ""); }
    int number(String key) { return prefs.getInt(key, 0); }
    void put(String key, String value) { prefs.edit().putString(key, value).apply(); }
    void put(String key, int value) { prefs.edit().putInt(key, value).apply(); }

    /** Returns true when the channel is now a favorite. */
    boolean toggleFavorite(String name) {
        boolean added = favorites.add(name);
        if (!added) favorites.remove(name);
        put("favorites", TextUtils.join("\n", favorites));
        return added;
    }

    void watched(String name) {
        recent.remove(name);
        recent.add(0, name);
        while (recent.size() > RECENT_MAX) recent.remove(recent.size() - 1);
        put("recent", TextUtils.join("\n", recent));
    }

    // ---- The channel lists

    /** A copy of the lists that are on, safe to hand to another thread. */
    List<Source> active() {
        List<Source> out = new ArrayList<>();
        for (Source s : sources) if (s.on) out.add(s);
        return out;
    }

    Source add(String name, String url) {
        int id = number("lastList") + 1;
        put("lastList", id);
        Source s = new Source(id, name, url);
        sources.add(s);
        saveSources();
        return s;
    }

    void remove(Source s) {
        sources.remove(s);
        saveSources();
        forget(s);
    }

    void saveSources() {
        put("lists", Source.format(sources));
        guide.setLastModified(0);      // another set of channels needs another guide
    }

    private File file(Source s) { return new File(context.getNoBackupFilesDir(), "list-" + s.id + ".m3u"); }
    boolean has(Source s) { return file(s).length() > 0; }
    boolean isOld(Source s) { return System.currentTimeMillis() - file(s).lastModified() > FRESH_MS; }
    void forget(Source s) { synchronized (Store.class) { file(s).delete(); } }
    private boolean isHome(Source s) { return number("home-" + s.id) == 1; }
    int count(Source s) { return number("count-" + s.id); }

    /** All the channels of these lists, in order. A stream that is in two lists is shown once. */
    List<Playlist.Channel> read(List<Source> from) throws IOException {
        List<Playlist.Channel> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Source s : from) {
            if (!has(s)) continue;
            List<Playlist.Channel> channels;
            try (BufferedReader in = open(file(s))) { channels = Playlist.parse(in); }
            if (channels.isEmpty()) file(s).delete();      // a damaged copy is fetched again
            put("count-" + s.id, channels.size());
            boolean personal = Source.isPersonal(s.url), home = isHome(s);
            for (Playlist.Channel c : channels) {
                if (out.size() >= Playlist.MOST || from.size() > 1 && !seen.add(c.url)) continue;
                c.home = home;
                c.checkable = !personal && !Source.isPersonal(c.url) && c.url.split("[?#|]", 2)[0].toLowerCase(java.util.Locale.ROOT).endsWith(".m3u8");
                out.add(c);
            }
        }
        Playlist.key(out);
        return out;
    }

    private static BufferedReader open(File f) throws IOException {
        return new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8), 1 << 16);
    }

    /** Fetches today's guide when the saved one is old. Waits while something plays, so a show never competes with it. */
    void refreshGuide(List<Source> from, List<Playlist.Channel> channels) throws IOException {
        synchronized (Guide.class) {
            if (!Guide.isOld(guide)) return;
            String before = addresses(from);
            Map<String, Boolean> urls = new LinkedHashMap<>();      // address -> may it be at home
            for (Source s : from) if (has(s)) try (BufferedReader in = open(file(s))) {
                for (String url : Playlist.guides(in.readLine())) urls.merge(url, isHome(s), (a, b) -> a || b);
            }
            if (!urls.isEmpty()) Guide.download(urls, channels, guide, () -> {
                while (Checker.watching) android.os.SystemClock.sleep(1000);
            });
            List<Source> now = new ArrayList<>();
            for (Source s : Source.parse(get("lists"))) if (s.on) now.add(s);
            if (!before.equals(addresses(now))) guide.setLastModified(0);      // the lists changed meanwhile
        }
    }

    private static String addresses(List<Source> from) {
        StringBuilder out = new StringBuilder();
        for (Source s : from) out.append(s.id).append(' ').append(s.url).append('\n');
        return out.toString();
    }

    /** Replaces the saved list only when a whole new one has arrived. */
    void download(Source s) throws IOException {
        synchronized (LOCKS.computeIfAbsent(s.id, k -> new Object())) {      // the screen and the weekly check can both ask
            if (!has(s) || isOld(s)) fetch(s);
        }
    }

    private void fetch(Source s) throws IOException {
        String from = s.url;
        boolean home = Web.isHome(from);
        HttpURLConnection http = Web.open(from, home, 20_000);
        File part = new File(file(s).getPath() + ".part");
        try (InputStream in = new Capped(Guide.unpacked(http.getInputStream()), FEED_MAX, LIST_SECONDS); OutputStream out = new FileOutputStream(part)) {
            byte[] buffer = new byte[1 << 16];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
        } catch (IOException e) {
            part.delete();
            throw e;
        } finally {
            http.disconnect();
        }
        int found;
        try (BufferedReader in = open(part)) { found = Playlist.parse(in).size(); }
        synchronized (Store.class) {
            boolean current = false;      // the list can be changed or removed while this runs
            for (Source now : Source.parse(get("lists"))) current |= now.id == s.id && now.url.equals(from);
            if (found == 0 || !current) {
                part.delete();
                throw new IOException(found == 0 ? "The list holds no channels" : "The list was changed");
            }
            put("count-" + s.id, found);
            put("home-" + s.id, home ? 1 : 0);
            if (!part.renameTo(file(s))) throw new IOException("Could not save the list");
        }
    }

    private List<String> lines(String key) {
        String all = get(key);
        return all.isEmpty() ? new ArrayList<>() : Arrays.asList(all.split("\n"));
    }
}
