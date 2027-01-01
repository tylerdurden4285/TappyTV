package com.td.tappytv;

import static org.junit.Assert.*;

import java.io.BufferedReader;
import java.io.StringReader;
import java.util.List;
import org.junit.Test;

public class PlaylistTest {
    @Test public void readsWhatTheFeedWrites() throws Exception {
        List<Playlist.Channel> all = Playlist.parse(new BufferedReader(new StringReader(String.join("\n",
            "#EXTM3U x-tvg-url=\"https://x/guide.xml.gz\"",
            "#EXTINF:-1 tvg-id=\"BBCOne.uk@HD\" tvg-logo=\"https://i/a.png\" http-referrer=\"http://r/\" http-user-agent=\"Mozilla/5.0 (KHTML, like Gecko)\" group-title=\"News;Public\",News, Weather (1080p) [Geo-blocked]",
            "#EXTVLCOPT:http-referrer=http://r/",
            "https://s/one.m3u8",
            "#EXTINF:-1 tvg-id=\"\" group-title=\"\",Plain",
            "http://s/two"))));
        assertEquals(2, all.size());
        Playlist.Channel a = all.get(0), b = all.get(1);
        assertEquals("News, Weather", a.title);
        assertEquals("News, Weather (1080p) [Geo-blocked]", a.name);
        assertEquals("1080p", a.quality());
        assertEquals("GB", a.country);
        assertEquals("http://r/", a.referer);
        assertEquals("Mozilla/5.0 (KHTML, like Gecko)", a.userAgent);
        assertTrue(a.geoBlocked && a.in("Public") && a.atLeast(1080) && !a.atLeast(2160));
        assertEquals("https://s/one.m3u8", a.url);
        assertEquals("", b.country);
        assertTrue(b.in("Undefined") && b.atLeast(0) && !b.atLeast(720));
    }

    @Test public void tellsNamelessAndTwinChannelsApart() throws Exception {
        java.util.List<Playlist.Channel> all = Playlist.parse(new java.io.BufferedReader(new java.io.StringReader(
            "#EXTM3U\n#EXTINF:-1,\nhttp://h/live/user/secret/1.ts?k=v\n#EXTINF:-1 tvg-name=\"Two (720p)\",\nhttp://h/2\n#EXTINF:-1,Same\nhttp://h/3\n#EXTINF:-1,Same\nhttp://h/4\n")));
        Playlist.key(all);
        assertEquals("1.ts", all.get(0).name);
        assertEquals("Two", all.get(1).title);
        assertEquals(720, all.get(1).height);
        assertEquals("Same", all.get(2).key);
        assertEquals("Same\thttp://h/4", all.get(3).key);
    }
}
