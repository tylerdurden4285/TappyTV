package com.td.tappytv;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class SourceTest {
    @Test public void readsAnAddressAsPeopleTypeIt() {
        assertEquals("https://example.com/a.m3u", Source.address(" example.com/a.m3u "));
        assertEquals("http://192.168.1.5:8080/list?u=a&p=b", Source.address("http://192.168.1.5:8080/list?u=a&p=b"));
        for (String bad : new String[]{"", "two words", "file:///data/x", "content://x/y", "javascript://x", "https://", "a\tb", "a\nb"}) assertEquals(bad, "", Source.address(bad));
    }

    @Test public void remembersEveryList() {
        List<Source> all = new ArrayList<>(Arrays.asList(new Source(1, "News", "https://a/b"), new Source(7, "My own\tlist", "http://c/d")));
        all.get(1).on = false;
        List<Source> back = Source.parse(Source.format(all) + "broken line\nx\t1\tu\tn\n");
        assertEquals(2, back.size());
        assertEquals(7, back.get(1).id);
        assertEquals("http://c/d", back.get(1).url);
        assertEquals("My own\tlist", back.get(1).name);
        assertTrue(back.get(0).on && !back.get(1).on);
        assertTrue(Source.parse("").isEmpty());
    }

    @Test public void namesAListAfterItsSiteWhenLeftEmpty() {
        assertEquals("example.com", Source.name("  ", "https://example.com/a.m3u"));
        assertEquals("Two words", Source.name(" Two \n words ", "https://example.com/a.m3u"));
    }

    @Test public void findsTheGuidesAListNames() {
        assertEquals(Arrays.asList("https://g/1.xml", "http://g/2.gz"), Playlist.guides("#EXTM3U x-tvg-url=\"https://g/1.xml, http://g/2.gz,file:///x\""));
        assertEquals(Arrays.asList("https://g/3"), Playlist.guides("#EXTM3U url-tvg=\"https://g/3\""));
        assertTrue(Playlist.guides(null).isEmpty());
    }

    @Test public void acceptsUnusualButRealAddresses() {
        assertEquals("http://my_server.lan:8080/a.m3u", Source.address("http://my_server.lan:8080/a.m3u"));
        assertEquals("http://h.tv/get.php?username=a&password=p%7C%7Bx%7D%25", Source.address("http://h.tv/get.php?username=a&password=p|{x}%"));
        assertEquals("https://xn--bcher-kva.example/l%C3%A4.m3u", Source.address("bücher.example/lä.m3u"));
        assertEquals("https://e.com/a%20b.m3u", Source.address("https://e.com/a%20b.m3u"));
        assertEquals("my_server.lan", Source.name("", "http://my_server.lan:8080/a.m3u"));
    }

    @Test public void knowsAnAddressWithAnAccount() {
        for (String s : new String[]{"http://h/get.php?username=a&password=b", "https://a:b@h/x.m3u", "https://h/x.m3u?type=1&TOKEN=z"}) assertTrue(s, Source.isPersonal(s));
        for (String s : new String[]{"https://iptv-org.github.io/iptv/index.m3u", "https://h/a@b.m3u", "https://h/x?q=username"}) assertFalse(s, Source.isPersonal(s));
    }
}
