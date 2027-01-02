package com.td.tappytv;

import static org.junit.Assert.assertEquals;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;

public class WordsTest {
    @Test public void countryGetsTheRightArticle() {
        assertEquals("a Canada VPN", Tuner.vpn("Canada"));
        assertEquals("an India VPN", Tuner.vpn("India"));
        assertEquals("a United States VPN", Tuner.vpn("United States"));
        assertEquals("a VPN", Tuner.vpn(""));
    }

    @Test public void onlyAddressesAreLinks() {
        List<String> found = new ArrayList<>();
        Matcher m = Speech.LINK.matcher("An M3U list. Leave out https://, or type http:// on/off. See iptv-org:\ngithub.com/iptv-org/iptv\n\niptv-org.github.io/iptv/index.m3u.");
        while (m.find()) found.add(m.group());
        assertEquals(List.of("https://", "http://", "github.com/iptv-org/iptv", "iptv-org.github.io/iptv/index.m3u"), found);
    }
}
