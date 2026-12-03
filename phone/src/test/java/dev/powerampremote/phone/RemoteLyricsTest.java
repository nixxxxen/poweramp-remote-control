package dev.powerampremote.phone;

import org.junit.Test;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.FutureTask;
import static org.junit.Assert.*;

public class RemoteLyricsTest {
    private static final String SYNCED = "{\"trackRealId\":41,\"status\":\"ready\","
            + "\"source\":\"sidecar_lrc\",\"kind\":\"synced\",\"lines\":["
            + "{\"text\":\"Fixture preamble\",\"timeMilliseconds\":null},"
            + "{\"text\":\"First original line\",\"timeMilliseconds\":1000},"
            + "{\"text\":\"Second original line\",\"timeMilliseconds\":3500},"
            + "{\"text\":\"\",\"timeMilliseconds\":5000}]}";

    @Test public void selectsCurrentLineAcrossForwardBackwardSeekAndBeforeStart() {
        RemoteLyrics lyrics = RemoteLyrics.parse(SYNCED, 41);
        assertEquals(-1, lyrics.lineAt(-1));
        assertEquals(-1, lyrics.lineAt(999));
        assertEquals(1, lyrics.lineAt(1000));
        assertEquals(1, lyrics.lineAt(3499));
        assertEquals(2, lyrics.lineAt(3500));
        assertEquals(3, lyrics.lineAt(9000));
        assertEquals(1, lyrics.lineAt(1200));
    }

    @Test public void plainTextHasNoInventedCurrentLineAndOldServerIsRecoverable() {
        RemoteLyrics plain = RemoteLyrics.parse("{\"trackRealId\":41,\"status\":\"ready\","
                + "\"source\":\"embedded_flac\",\"kind\":\"plain\",\"lines\":["
                + "{\"text\":\"Original plain fixture\",\"timeMilliseconds\":null}]}", 41);
        assertFalse(plain.synced);
        assertEquals(-1, plain.lineAt(90000));
        assertEquals("server_unsupported", RemoteLyrics.status(41, "server_unsupported").status);
    }

    @Test public void currentLineUsesSharedReceiptAnchorPauseAndConfirmedSeek() {
        RemoteLyrics lyrics = RemoteLyrics.parse(SYNCED, 41);
        RemoteState playing = RemoteStateParser.parse("{\"apiVersion\":1,\"revision\":1,"
                + "\"powerampAvailable\":true,\"hasTrack\":true,\"positionSeconds\":1,"
                + "\"durationSeconds\":60,\"playbackState\":\"playing\"}");
        PlaybackUiSnapshot anchor = PlaybackUiSnapshot.anchor(playing, 10_000);
        assertEquals(1, lyrics.lineAt(anchor.positionMillisecondsAt(10_500)));
        assertEquals(2, lyrics.lineAt(anchor.capturedAt(12_500).positionMillisecondsAt(12_500)));
        PlaybackUiSnapshot paused = anchor.frozenAt(12_500);
        assertEquals(2, lyrics.lineAt(paused.positionMillisecondsAt(90_000)));
        RemoteState seekBack = RemoteStateParser.parse("{\"apiVersion\":1,\"revision\":2,"
                + "\"powerampAvailable\":true,\"hasTrack\":true,\"positionSeconds\":1,"
                + "\"durationSeconds\":60,\"playbackState\":\"paused\"}");
        assertEquals(1, lyrics.lineAt(PlaybackUiSnapshot.anchor(seekBack, 91_000)
                .positionMillisecondsAt(100_000)));
    }

    @Test public void optionalTimedSegmentsUseSharedClockAndSupportBackwardSeek() {
        RemoteLyrics.Line line = enhanced("[[1100,0,6],[1300,6,15],[1500,15,19]]");
        assertEquals("First original line", line.text);
        assertEquals(-1, line.segmentAt(1099));
        assertEquals(0, line.segmentAt(1100));
        assertEquals(1, line.segmentAt(1499));
        assertEquals(2, line.segmentAt(1500));
        assertEquals(0, line.segmentAt(1200));
    }

    @Test public void malformedOptionalSegmentsDoNotReplaceReadableLine() {
        for (String invalid : new String[]{"[[900,0,1]]", "[[1100,0,20]]", "[[1100,1,1]]",
                "[[1100,0,5],[1200,4,10]]", "[[1100.1,0,1]]", "[[1200,0,5],[1100,5,10]]", "{}"}) {
            RemoteLyrics.Line line = enhanced(invalid);
            assertTrue(invalid, line.segments.isEmpty());
            assertEquals("First original line", line.text);
        }
        String unicode = SYNCED.replace("First original line", "🌙 moon")
                .replace("1000}", "1000,\"segments\":[[1100,1,2]]}");
        assertTrue(RemoteLyrics.parse(unicode, 41).lines.get(1).segments.isEmpty());
    }

    private static RemoteLyrics.Line enhanced(String optional) {
        return RemoteLyrics.parse(SYNCED.replace("1000}", "1000,\"segments\":" + optional + "}"), 41)
                .lines.get(1);
    }

    @Test public void explicitEndControlsFractionAndOlderServerGetsBoundedFallback() {
        String rich = SYNCED.replace("1000}", "1000,\"segments\":[[1100,0,6],[1500,6,19]],"
                + "\"segmentEndsMilliseconds\":[1300,1900],\"backingText\":\"Echo\"}");
        RemoteLyrics.Line line = RemoteLyrics.parse(rich, 41).lines.get(1);
        assertEquals("Echo", line.backing);
        assertEquals(0.5f, line.segmentProgress(0, 1200, 3500, true), .001f);
        assertEquals(1f, line.segmentProgress(0, 1400, 3500, true), .001f);
        assertEquals(.5f, line.segmentProgress(1, 1700, 3500, true), .001f);
        assertEquals(1f, line.segmentProgress(1, 1500, 3500, false), .001f);
        assertEquals(0f, line.segmentProgress(-1, 1000, 3500, true), .001f);
        RemoteLyrics.Line old = enhanced("[[1100,0,6],[1500,6,19]]");
        assertEquals(.5f, old.segmentProgress(0, 1300, 3500, true), .001f);
        assertEquals(.5f, old.segmentProgress(1, 1675, 3500, true), .001f);
    }

    @Test public void rejectsWrongIdentityFractionalOrUnorderedTimestamps() {
        assertThrows(IllegalArgumentException.class, () -> RemoteLyrics.parse(SYNCED, 42));
        assertThrows(IllegalArgumentException.class, () -> RemoteLyrics.parse(SYNCED.replace("1000}", "1000.5}"), 41));
        assertThrows(IllegalArgumentException.class, () -> RemoteLyrics.parse(SYNCED.replace("3500}", "999}"), 41));
        assertThrows(IllegalArgumentException.class, () -> RemoteLyrics.parse(SYNCED.replace("sidecar_lrc", "file:///private"), 41));
    }

    @Test public void rejectsOldTrackServerConnectionAndOccurrenceActions() {
        LyricsRuntimeState runtime = new LyricsRuntimeState();
        runtime.select("server-a", 41, null, 0);
        long request = runtime.begin();
        assertFalse(runtime.complete(request, RemoteLyrics.status(42,"not_found"), 1));
        runtime.select("server-b", 41, null, 2);
        assertFalse(runtime.complete(request, RemoteLyrics.parse(SYNCED,41), 3));
        request = runtime.begin(); runtime.disconnected();
        assertFalse(runtime.complete(request, RemoteLyrics.parse(SYNCED,41), 4));
        assertNull(LyricsSeekPolicy.seconds(1000L,60,true,"server-a/queue-entry-1","server-a/queue-entry-2"));
        // Hiding the panel is intentionally NOT a runtime cancellation anymore.
    }

    @Test public void cancellationClosesActiveConnectionAndRejectsLateAttachment() throws Exception {
        FakeConnection first = new FakeConnection();
        LyricsReadRequest request = new LyricsReadRequest();
        request.attach(first);
        FutureTask<Void> pending = new FutureTask<>(() -> null);
        request.queued(pending);
        request.cancel();
        assertTrue(first.closed);
        assertTrue(pending.isCancelled());
        FakeConnection late = new FakeConnection();
        request.attach(late);
        assertTrue(late.closed);
        assertTrue(request.isCancelled());
    }

    private static final class FakeConnection extends HttpURLConnection {
        boolean closed;
        FakeConnection() throws Exception { super(new URL("http://localhost/")); }
        @Override public void disconnect() { closed = true; }
        @Override public boolean usingProxy() { return false; }
        @Override public void connect() { }
    }
}
