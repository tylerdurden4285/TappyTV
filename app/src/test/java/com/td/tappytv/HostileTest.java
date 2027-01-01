package com.td.tappytv;

import static org.junit.Assert.*;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.Writer;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.zip.GZIPOutputStream;
import org.junit.Test;

/** What a broken or hostile channel list, guide or server may send. */
public class HostileTest {
    private static String guide(byte[] xml, String wanted) throws IOException {
        StringWriter out = new StringWriter();
        Guide.keep(new ByteArrayInputStream(xml), new HashSet<>(Collections.singletonList(wanted)), 0, out, () -> {}, new int[1]);
        return out.toString();
    }

    private static String show(String channel, String title) {
        return "<programme start=\"20270101100000 +0000\" stop=\"20270101110000 +0000\" channel=\"" + channel + "\"><title>" + title + "</title></programme>";
    }

    @Test public void aTabInAChannelIdIsNotSaved() throws Exception {
        assertEquals("", guide(("<tv>" + show("A&#9;B", "x") + "</tv>").getBytes("UTF-8"), "A\tB"));
    }

    @Test public void aBadSavedLineIsSkipped() throws Exception {
        File f = File.createTempFile("guide", ".txt");
        try (Writer w = new FileWriter(f)) { w.write("A\tx\ty\tbad\n\nA\t0\t10\tgood\n"); }
        Playlist.Channel c = new Playlist.Channel();
        c.id = "A";
        assertEquals("good", Guide.load(f).on(c, 5).title);
        assertTrue(f.delete());
    }

    @Test public void aLongTitleIsCut() throws Exception {
        String line = guide(("<tv>" + show("A", String.join("", Collections.nCopies(100_000, "ab"))) + "</tv>").getBytes("UTF-8"), "A");
        assertTrue(line.length() < 260);
    }

    @Test(expected = IOException.class) public void brokenXmlIsAnError() throws Exception {
        guide("<tv><programme".getBytes("UTF-8"), "A");
    }

    @Test(expected = IOException.class) public void aGuideThatUnpacksForeverIsStopped() throws Exception {
        ByteArrayOutputStream small = new ByteArrayOutputStream();
        try (GZIPOutputStream z = new GZIPOutputStream(small)) {
            z.write("<tv>".getBytes("UTF-8"));
            byte[] spaces = new byte[1 << 20];
            java.util.Arrays.fill(spaces, (byte) ' ');
            for (int i = 0; i < 401; i++) z.write(spaces);
        }
        guide(small.toByteArray(), "A");
    }

    @Test public void theCheckNeverVisitsHomeDevices() throws Exception {
        for (String home : new String[]{"http://192.168.1.1/reboot", "http://10.0.0.5/", "http://127.0.0.1:8080/", "http://169.254.1.1/", "http://172.16.0.1/",
            "http://100.64.0.1/", "http://[::1]/", "http://[fd00::1]/", "http://0.0.0.0/", "file:///etc/hosts", "ftp://8.8.8.8/"}) assertFalse(home, Probe.isPublic(home));
        assertTrue(Probe.isPublic("https://8.8.8.8/a.m3u8"));
        Playlist.Channel c = new Playlist.Channel();
        c.url = "http://192.168.1.1/reboot";
        assertEquals(Probe.Verdict.UNSURE, Probe.check(c));
    }

    @Test public void randomListsNeverCrashTheReader() throws Exception {
        String[] bits = {"#EXTM3U", "#EXTINF:-1 ", "tvg-id=\"", "\"", ",", "\n", "http://a/b", ":", "(99999p)", "(1080p)", "[Geo-blocked]", "@", ".", "us", " group-title=\";\"", " tvg-logo=\"file:///x\"", "#EXTVLCOPT:http-user-agent=", "\u0000", "é"};
        Random random = new Random(7);
        for (int i = 0; i < 20_000; i++) {
            StringBuilder s = new StringBuilder("#EXTINF:-1");
            for (int n = random.nextInt(25); n > 0; n--) s.append(bits[random.nextInt(bits.length)]);
            List<Playlist.Channel> all = Playlist.parse(new BufferedReader(new StringReader(s.toString())));
            for (Playlist.Channel c : all) {
                assertNotNull(c.name);
                assertTrue(c.logo.isEmpty() || c.logo.startsWith("http"));
                Cards.describe(c);
            }
        }
    }

    @Test public void aListFromTheInternetCannotReachTheHome() throws Exception {
        for (String url : new String[]{"http://192.168.1.1/", "http://127.0.0.1/", "http://10.0.0.5/x.png", "http://[::1]/", "file:///data/x"}) {
            try {
                Web.open(url, false, 100);
                fail(url);
            } catch (java.io.IOException e) {
                assertEquals("This address is not allowed", e.getMessage());
            }
        }
    }

    @Test(timeout = 5000) public void aListMadeToBeSlowIsQuick() throws Exception {
        StringBuilder s = new StringBuilder("#EXTM3U\n");
        for (int i = 0; i < 300; i++) s.append("#EXTINF:-1,").append(new String(new char[8000]).replace('\0', i % 2 == 0 ? ' ' : '[')).append("x\nhttp://h/").append(i).append('\n');
        s.append("#EXTINF:-1,").append(new String(new char[5_000_000]).replace('\0', ' ')).append("\nhttp://h/last\n");
        assertTrue(Playlist.parse(new java.io.BufferedReader(new java.io.StringReader(s.toString()))).size() >= 300);
    }
}
