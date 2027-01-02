package com.td.tappytv;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.Timeline;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.dash.DashMediaSource;
import androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter;
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy;
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Locale;

/** Plays one channel with a deep buffer, and reconnects by itself when a source drops. */
@UnstableApi
final class Tuner implements Player.Listener {
    interface Screen {
        /** A null message means the picture is playing. */
        void status(String message, boolean working);
        void notice(String message);
    }

    /** How far behind live to play. This is what fills the buffer; a source that keeps less gives less. */
    private static final int BEHIND_LIVE_MS = 30_000;
    private static final int SAFE_EDGE_MS = 12_000;
    private static final int BUFFER_MS = 45_000;
    private static final int START_MS = 3_000;
    private static final int RESTART_MS = 5_000;
    private static final int BLINK_MS = 600;               // a hiccup shorter than this is not shown or counted
    private static final long FIRST_GUESS_BPS = 12_000_000;  // so a channel opens at its best quality
    private static final int BUFFER_BYTES = 80 << 20;      // keeps 4K inside the memory of a 2 GB box
    private static final int STALL_MS = 25_000;
    private static final int RETRIES = 3;
    private static final int SLOW_STOPS = 3;
    private static final int SLOW_WINDOW_MS = 180_000;
    static final String BROWSER = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36";

    final ExoPlayer player;
    private final Screen screen;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayDeque<Long> stops = new ArrayDeque<>();
    private Playlist.Channel channel;
    private int retries;
    private boolean played, asFile, warned, placed;

    Tuner(Context context, Screen screen) {
        this.screen = screen;
        player = new ExoPlayer.Builder(context)
            .setRenderersFactory(new DefaultRenderersFactory(context)
                .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
                .setEnableDecoderFallback(true))
            .setLoadControl(new DefaultLoadControl.Builder()
                .setBufferDurationsMs(BUFFER_MS, BUFFER_MS, START_MS, RESTART_MS)
                .setTargetBufferBytes(BUFFER_BYTES)
                .build())
            .setBandwidthMeter(new DefaultBandwidthMeter.Builder(context).setInitialBitrateEstimate(FIRST_GUESS_BPS).build())
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .build();
        player.addListener(this);
        player.setPlayWhenReady(true);
    }

    void tune(Playlist.Channel next) {
        channel = next;
        retries = 0;
        played = asFile = warned = false;
        stops.clear();
        log("tune");
        player.setPlayWhenReady(true);      // a pause belongs to the channel before
        open();
    }

    void release() {
        handler.removeCallbacksAndMessages(null);
        player.release();
    }

    private void open() {
        handler.removeCallbacksAndMessages(null);
        screen.status(retries == 0 ? "" : "Reconnecting…", true);
        if (!channel.url.startsWith("http")) {
            screen.status("This app cannot play this kind of source (" + channel.url.split(":", 2)[0] + ").", false);
            return;
        }
        placed = false;
        player.setMediaSource(source(), true);
        player.prepare();
        handler.postDelayed(this::stalled, STALL_MS);
    }

    private MediaSource source() {
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
            .setUserAgent(channel.userAgent.isEmpty() ? BROWSER : channel.userAgent)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(12_000);
        if (!channel.referer.isEmpty()) http.setDefaultRequestProperties(Collections.singletonMap("Referer", channel.referer));
        DefaultLoadErrorHandlingPolicy patient = new DefaultLoadErrorHandlingPolicy(6);
        MediaItem.Builder item = new MediaItem.Builder().setUri(channel.url).setLiveConfiguration(new MediaItem.LiveConfiguration.Builder()
            .setMinPlaybackSpeed(1f).setMaxPlaybackSpeed(1f).build());
        String path = channel.url.toLowerCase(Locale.ROOT).split("\\?")[0];
        if (path.endsWith(".mpd"))
            return new DashMediaSource.Factory(http).setLoadErrorHandlingPolicy(patient).createMediaSource(item.setMimeType(MimeTypes.APPLICATION_MPD).build());
        if (asFile || path.endsWith(".ts") || path.endsWith(".mp4"))
            return new ProgressiveMediaSource.Factory(http).setLoadErrorHandlingPolicy(patient).createMediaSource(item.build());
        return new HlsMediaSource.Factory(http)
            .setExtractorFactory(new DefaultHlsExtractorFactory(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES, true))
            .setLoadErrorHandlingPolicy(patient)
            .createMediaSource(item.setMimeType(MimeTypes.APPLICATION_M3U8).build());
    }

    /** Starts further back when the source keeps enough video. A short feed keeps the player's own safe start, clear of pieces about to be deleted. */
    @Override public void onTimelineChanged(Timeline timeline, int reason) {
        if (placed || timeline.isEmpty()) return;
        Timeline.Window w = timeline.getWindow(0, new Timeline.Window());
        if (w.isPlaceholder || !w.isLive() || w.getDurationMs() == C.TIME_UNSET) return;
        placed = true;
        long back = Math.min(BEHIND_LIVE_MS, w.getDurationMs() - SAFE_EDGE_MS);
        if (w.getDurationMs() - w.getDefaultPositionMs() < back) player.seekTo(w.getDurationMs() - back);
    }

    @Override public void onPlaybackStateChanged(int state) {
        if (state == Player.STATE_READY) {
            handler.removeCallbacksAndMessages(null);
            handler.postDelayed(() -> retries = 0, 30_000);
            if (!played) log("playing");
            played = true;
            screen.status(null, false);
        } else if (state == Player.STATE_BUFFERING && played) {
            handler.removeCallbacksAndMessages(null);
            handler.postDelayed(this::stalled, STALL_MS);
            handler.postDelayed(() -> {
                screen.status("Filling the buffer…", true);
                countStop();
            }, BLINK_MS);
        } else if (state == Player.STATE_ENDED) {
            retry("This channel has stopped sending.");
        }
    }

    @Override public void onPlayerError(PlaybackException error) {
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            player.seekToDefaultPosition();
            player.prepare();
            return;
        }
        log(error.getErrorCodeName() + " " + error.getCause());
        boolean unreadable = error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED
            || error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED;
        if (unreadable && !asFile) {       // an address with no ".m3u8" can be a plain stream
            asFile = true;
            open();
            return;
        }
        if (unreadable && channel.geoBlocked && !played) {      // the source sends a "not in your country" page instead of video
            locked();
            return;
        }
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (!(t instanceof HttpDataSource.InvalidResponseCodeException)) continue;
            int code = ((HttpDataSource.InvalidResponseCodeException) t).responseCode;
            if (played) break;             // it worked a moment ago, so try again
            if (code == 401 || code == 403 || code == 451) {
                locked();
                return;
            }
            if (code == 404 || code == 410) {
                fail("This channel is gone from its source (" + code + ").");
                return;
            }
        }
        retry(unreadable ? "This app cannot read this source." : "This channel is not answering.");
    }

    private void stalled() { retry("This channel is not answering."); }

    private void retry(String reason) {
        if (++retries > RETRIES) {
            fail(reason);
            return;
        }
        handler.removeCallbacksAndMessages(null);
        screen.status("Reconnecting…", true);
        handler.postDelayed(this::open, (retries - 1) * 3_000L);
    }

    private void locked() {
        String land = channel.country.isEmpty() ? "" : Cards.country(channel.country);
        fail("This channel looks locked to " + (land.isEmpty() ? "its own country" : land) + ".\nPlease use " + vpn(land) + " or try another channel.");
    }

    /** "a Canada VPN", "an India VPN", but "a United States VPN". */
    static String vpn(String land) {
        if (land.isEmpty()) return "a VPN";
        boolean an = "AEIO".indexOf(land.charAt(0)) >= 0;
        return (an ? "an " : "a ") + land + " VPN";
    }

    private void fail(String reason) {
        handler.removeCallbacksAndMessages(null);
        log("failed: " + reason.replace('\n', ' '));
        player.stop();
        screen.status(reason + "\nPress OK to try again, or ▼ for the next channel.", false);
    }

    private void countStop() {
        log("stopped to fill the buffer");
        long now = SystemClock.elapsedRealtime();
        stops.add(now);
        while (now - stops.peek() > SLOW_WINDOW_MS) stops.remove();
        if (stops.size() < SLOW_STOPS || warned) return;
        warned = true;
        screen.notice("This source sends slower than it plays. Another channel will run better.");
    }

    /** Read with: adb logcat -s TappyTV */
    private void log(String what) { Log.i("TappyTV", channel.name + " | " + what + " | " + stats()); }

    String stats() {
        StringBuilder s = new StringBuilder();
        Format video = player.getVideoFormat();
        if (video != null && video.height > 0) s.append(video.height >= 2160 ? "4K" : video.height + "p").append("   ·   ");
        return s.append(player.getTotalBufferedDuration() / 1000).append(" s buffered").toString();
    }
}
