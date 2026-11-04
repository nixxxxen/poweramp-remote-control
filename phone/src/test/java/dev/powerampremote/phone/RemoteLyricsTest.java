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

    @Test public void rejectsWrongIdentityFractionalOrUnorderedTimestamps() {
        assertThrows(IllegalArgumentException.class, () -> RemoteLyrics.parse(SYNCED, 42));
        assertThrows(IllegalArgumentException.class, () -> RemoteLyrics.parse(SYNCED.replace("1000}", "1000.5}"), 41));
        assertThrows(IllegalArgumentException.class, () -> RemoteLyrics.parse(SYNCED.replace("3500}", "999}"), 41));
        assertThrows(IllegalArgumentException.class, () -> RemoteLyrics.parse(SYNCED.replace("sidecar_lrc", "file:///private"), 41));
    }

    @Test public void rejectsOldTrackServerOccurrenceAndHiddenViewResponses() {
        LyricsRequestGate gate = new LyricsRequestGate();
        gate.select("server-a", "queue-entry-1", 41);
        long request = gate.begin();
        assertTrue(gate.accepts(request, 41));
        assertFalse(gate.accepts(request, 42));
        assertFalse(gate.select("server-a", "queue-entry-1", 41));
        assertTrue(gate.accepts(request, 41));
        gate.select("server-a", "queue-entry-2", 41);
        assertFalse(gate.accepts(request, 41));
        request = gate.begin();
        gate.select("server-b", "queue-entry-2", 41);
        assertFalse(gate.accepts(request, 41));
        request = gate.begin();
        gate.invalidate();
        assertFalse(gate.accepts(request, 41));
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
