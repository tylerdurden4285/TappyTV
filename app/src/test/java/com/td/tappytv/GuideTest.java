package com.td.tappytv;

import static org.junit.Assert.*;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileWriter;
import java.io.Writer;
import java.util.Arrays;
import java.util.HashSet;
import org.junit.Test;

public class GuideTest {
    private static final String XML = "<tv><channel id=\"A.us@HD\"><display-name>A</display-name></channel>"
        + "<programme start=\"20270101100000 +0000\" stop=\"20270101110000 +0000\" channel=\"A.us@HD\"><title>Tom &amp; Jerry</title><desc>x</desc></programme>"
        + "<programme start=\"20270101190000 +0800\" stop=\"20270101200000 +0800\" channel=\"A.us@HD\"><title lang=\"en\">Next</title><title lang=\"es\">Luego</title></programme>"
        + "<programme start=\"20270101080000 +0000\" stop=\"20270101090000 +0000\" channel=\"A.us@HD\"><title>Over</title></programme>"
        + "<programme start=\"20270101100000 +0000\" stop=\"20270101110000 +0000\" channel=\"B.us@West\"><title>Not in the feed</title></programme></tv>";

    @Test public void knowsWhatIsOnNow() throws Exception {
        long ten = 1798797600000L;       // 1 January 2027, 10:00 UTC
        File saved = File.createTempFile("guide", ".txt");
        try (Writer out = new FileWriter(saved)) {
            Guide.keep(new ByteArrayInputStream(XML.getBytes("UTF-8")), new HashSet<>(Arrays.asList("A.us", "B.us@East")), ten, out, () -> {}, new int[1]);
        }
        Guide g = Guide.load(saved);
        assertTrue(saved.delete());
        Playlist.Channel a = new Playlist.Channel(), b = new Playlist.Channel();
        a.id = "A.us@SD";
        b.id = "B.us@East";
        assertEquals("Tom & Jerry", g.on(a, ten).title);
        assertEquals("Next", g.on(a, ten + 3600_000).title);      // 19:00 +0800 is 11:00 UTC
        assertNull(g.on(a, ten - 1));
        assertNull(g.on(a, ten + 2 * 3600_000));
        assertNull(g.on(b, ten));
    }

    @Test public void oneBrokenGuideDoesNotCostTheOthers() throws Exception {
        java.text.SimpleDateFormat time = new java.text.SimpleDateFormat("yyyyMMddHHmmss Z", java.util.Locale.ROOT);
        long now = System.currentTimeMillis();
        byte[] xml = ("<tv><programme start=\"" + time.format(now - 60_000) + "\" stop=\"" + time.format(now + 3600_000) + "\" channel=\"A.us\"><title>On air</title></programme></tv>").getBytes("UTF-8");
        File saved = new File(File.createTempFile("guide", ".d").getPath() + ".txt");
        try (java.net.ServerSocket server = new java.net.ServerSocket(0)) {
            Thread answer = new Thread(() -> {
                try (java.net.Socket one = server.accept()) {
                    java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(one.getInputStream()));
                    while (!in.readLine().isEmpty()) continue;
                    one.getOutputStream().write(("HTTP/1.1 200 OK\r\nConnection: close\r\nContent-Length: " + xml.length + "\r\n\r\n").getBytes());
                    one.getOutputStream().write(xml);
                } catch (java.io.IOException e) {
                    throw new RuntimeException(e);
                }
            });
            answer.start();
            Playlist.Channel a = new Playlist.Channel();
            a.id = "A.us";
            java.util.Map<String, Boolean> urls = new java.util.LinkedHashMap<>();
            for (String url : new String[]{"httpx:nonsense", "http//x", "http://127.0.0.1:1/none.xml", "http://127.0.0.1:" + server.getLocalPort() + "/g.xml"}) urls.put(url, true);
            Guide.download(urls, Arrays.asList(a), saved, () -> {});
            assertEquals("On air", Guide.load(saved).on(a, now).title);
        } finally {
            saved.delete();
        }
    }
}
