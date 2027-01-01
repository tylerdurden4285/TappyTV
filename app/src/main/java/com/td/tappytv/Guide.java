package com.td.tappytv;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PushbackInputStream;
import java.io.Writer;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.Attributes;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/** What is on now. Reads the TV guide once a day and keeps only the shows of channels in the feed. Plain Java, so it runs in a unit test. */
final class Guide {
    static final class Show {
        final long start, stop;
        final String title;
        Show(long start, long stop, String title) { this.start = start; this.stop = stop; this.title = title; }
    }

    private static final long FRESH_MS = 20 * 3600_000L;
    private static final long XML_MAX = 400L << 20;      // one country unpacks to about 40 MB
    private static final long GUIDE_SECONDS = 6 * 3600;      // it waits while something plays
    private static final int TITLE_MAX = 200, SHOWS_MAX = 100_000;
    private final Map<String, List<Show>> shows = new HashMap<>();

    Show on(Playlist.Channel c, long now) {
        List<Show> list = c.id.isEmpty() ? null : shows.get(key(c.id));
        if (list != null) for (Show s : list) if (s.start <= now && now < s.stop) return s;
        return null;
    }

    /** "@East" and "@West" are different schedules, but "@SD" and "@HD" are the same channel. */
    static String key(String id) { return id.replaceAll("@(SD|HD|FHD|UHD|4K)$", ""); }

    static boolean isOld(File saved) { return System.currentTimeMillis() - saved.lastModified() > FRESH_MS; }

    static Guide load(File saved) throws IOException {
        Guide g = new Guide();
        if (!saved.exists()) return g;
        try (BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(saved), StandardCharsets.UTF_8), 1 << 16)) {
            for (String line; (line = in.readLine()) != null; ) {
                String[] p = line.split("\t", 4);
                if (p.length == 4) try {
                    g.shows.computeIfAbsent(p[0], k -> new ArrayList<>()).add(new Show(Long.parseLong(p[1]), Long.parseLong(p[2]), p[3]));
                } catch (NumberFormatException e) {
                    continue;      // one bad line must not cost the whole guide
                }
            }
        }
        return g;
    }

    /** Replaces the saved guide only when a whole new one has arrived. */
    static synchronized void download(Map<String, Boolean> urls, List<Playlist.Channel> feed, File saved, Runnable pause) throws IOException {
        if (!isOld(saved)) return;      // the screen and the weekly check can both ask
        Set<String> wanted = new HashSet<>();
        for (Playlist.Channel c : feed) if (!c.id.isEmpty()) wanted.add(key(c.id));
        File part = new File(saved.getPath() + ".part");
        int failed = 0;
        try (Writer out = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(part), StandardCharsets.UTF_8))) {
            int[] kept = {0};      // one limit for all the guides together
            for (Map.Entry<String, Boolean> url : urls.entrySet()) {
                HttpURLConnection http = null;
                try {
                    http = Web.open(url.getKey(), url.getValue(), 60_000);
                    try (InputStream in = http.getInputStream()) { keep(in, wanted, System.currentTimeMillis(), out, pause, kept); }
                } catch (IOException | RuntimeException e) {
                    if (++failed < urls.size()) continue;      // one list's broken guide must not cost the others
                    part.delete();
                    throw e;
                } finally {
                    if (http != null) http.disconnect();
                }
            }
        }
        if (!part.renameTo(saved)) throw new IOException("Could not save the guide");
    }

    /** Guides and lists are often packed with gzip, and the first two bytes tell. */
    static InputStream unpacked(InputStream raw) throws IOException {
        PushbackInputStream in = new PushbackInputStream(raw, 2);
        int a = in.read(), b = in.read();
        if (b >= 0) in.unread(b);
        if (a >= 0) in.unread(a);
        return a == 0x1f && b == 0x8b ? new GZIPInputStream(in, 1 << 16) : in;
    }

    static void keep(InputStream raw, Set<String> wanted, long now, Writer out, Runnable pause, int[] kept) throws IOException {
        InputStream in = unpacked(raw);
        try {
            SAXParserFactory.newInstance().newSAXParser().parse(new Capped(in, XML_MAX, GUIDE_SECONDS), new DefaultHandler() {
                final SimpleDateFormat time = new SimpleDateFormat("yyyyMMddHHmmss Z", Locale.ROOT);
                final StringBuilder title = new StringBuilder();
                String channel;
                long start, stop;
                boolean reading, done;
                int seen;

                @Override public void startElement(String uri, String local, String name, Attributes at) {
                    String tag = name.isEmpty() ? local : name;
                    if (tag.equals("programme")) {
                        if (++seen % 200 == 0) pause.run();
                        String id = at.getValue("channel");
                        channel = id == null ? "" : key(id);
                        if (!wanted.contains(channel) || channel.indexOf('\t') >= 0 || kept[0] >= SHOWS_MAX) channel = null;
                        else try {
                            start = time.parse(at.getValue("start")).getTime();
                            stop = time.parse(at.getValue("stop")).getTime();
                            if (stop <= now) channel = null;
                        } catch (ParseException | RuntimeException e) {
                            channel = null;      // a show without readable times cannot be placed
                        }
                        title.setLength(0);
                        done = false;
                    } else if (tag.equals("title") && channel != null && !done) reading = true;
                }

                @Override public void characters(char[] text, int from, int length) {
                    if (reading && title.length() < TITLE_MAX) title.append(text, from, Math.min(length, TITLE_MAX - title.length()));
                }

                @Override public void endElement(String uri, String local, String name) throws SAXException {
                    String tag = name.isEmpty() ? local : name;
                    if (tag.equals("title") && reading) {
                        reading = false;
                        done = true;             // only the first language
                    } else if (tag.equals("programme") && channel != null && title.length() > 0) {
                        kept[0]++;
                        try {
                            out.write(channel + "\t" + start + "\t" + stop + "\t" + title.toString().trim().replaceAll("\\s+", " ") + "\n");
                        } catch (IOException e) {
                            throw new SAXException(e);
                        }
                    }
                }
            });
        } catch (SAXException | javax.xml.parsers.ParserConfigurationException e) {
            throw new IOException("The guide could not be read", e);
        }
    }
}
