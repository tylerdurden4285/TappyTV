package com.td.tappytv;

import static com.td.tappytv.Probe.Verdict.*;
import static org.junit.Assert.*;

import org.junit.Test;

public class ProbeTest {
    @Test public void onlyAClearFailureCountsAgainstAChannel() {
        assertEquals(ALIVE, Probe.judge(200, "#EXTM3U\n#EXTINF:6,\na.ts"));
        assertEquals(DEAD, Probe.judge(404, ""));
        assertEquals(DEAD, Probe.judge(502, ""));
        for (int refused : new int[]{401, 403, 429, 451}) assertEquals(UNSURE, Probe.judge(refused, ""));
        assertEquals(UNSURE, Probe.judge(200, "\n<!DOCTYPE html><title>Not in your country</title>"));
    }

    @Test public void findsTheFirstQuality() {
        assertEquals("v/720.m3u8", Probe.firstStream("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\n\nv/720.m3u8\r\n#EXT-X-STREAM-INF:BANDWIDTH=2\nb"));
        assertNull(Probe.firstStream("#EXTM3U\n#EXTINF:6,\na.ts"));
    }
}
