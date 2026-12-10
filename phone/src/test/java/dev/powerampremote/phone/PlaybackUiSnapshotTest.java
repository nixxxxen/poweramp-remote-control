package dev.powerampremote.phone;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;

public final class PlaybackUiSnapshotTest {
    @Test
    public void reboundUiReceivesExtrapolatedServicePosition() {
        PlaybackUiSnapshot anchor = PlaybackUiSnapshot.anchor(
                state("playing", 0, 180),
                1_000L
        );

        PlaybackUiSnapshot rebound = anchor.capturedAt(38_900L);

        assertEquals(37, rebound.positionSeconds);
        assertEquals(38_900L, rebound.capturedRealtimeMilliseconds);
    }

    @Test
    public void pauseFreezeAndDurationClampDoNotAdvance() {
        PlaybackUiSnapshot playing = PlaybackUiSnapshot.anchor(
                state("playing", 175, 180),
                1_000L
        );
        assertEquals(180, playing.capturedAt(20_000L).positionSeconds);

        PlaybackUiSnapshot frozen = playing.frozenAt(3_900L);
        assertEquals(177, frozen.capturedAt(90_000L).positionSeconds);

        PlaybackUiSnapshot paused = PlaybackUiSnapshot.anchor(
                state("paused", 42, 180),
                5_000L
        );
        assertEquals(42, paused.capturedAt(90_000L).positionSeconds);
    }

    @Test
    public void repeatedActivityRebindCapturesDoNotResetTheServiceAnchor() {
        PlaybackUiSnapshot serviceSnapshot = PlaybackUiSnapshot.anchor(
                state("playing", 12, 180),
                1_000L
        );

        PlaybackUiSnapshot firstActivity = serviceSnapshot.capturedAt(11_900L);
        PlaybackUiSnapshot secondActivity = serviceSnapshot.capturedAt(31_900L);

        assertEquals(22, firstActivity.positionSeconds);
        assertEquals(42, secondActivity.positionSeconds);
        assertEquals(31_900L, secondActivity.capturedRealtimeMilliseconds);
    }

    @Test
    public void delayedMainThreadDeliveryKeepsOriginalSocketReceiptAnchor() {
        PlaybackUiSnapshot received = PlaybackUiSnapshot.anchor(
                state("playing", 50, 180),
                10_000L
        );

        // The main looper handles the callback 2.75 seconds after the socket thread received it.
        PlaybackUiSnapshot delivered = received.capturedAt(12_750L);

        assertEquals(52, delivered.positionSeconds);
        assertEquals(52_750L, received.positionMillisecondsAt(12_750L));
        assertEquals(10_000L, received.confirmedRealtimeMilliseconds());

        PlaybackUiSnapshot frozen = received.frozenAt(12_750L);
        assertEquals(52_750L, frozen.positionMillisecondsAt(60_000L));
    }

    @Test
    public void pauseSeekTrackChangeAndReconnectCreateFreshConfirmedAnchors() {
        PlaybackUiSnapshot beforePause = PlaybackUiSnapshot.anchor(
                state("playing", 20, 180),
                1_000L
        );
        assertEquals(24, beforePause.capturedAt(5_900L).positionSeconds);

        PlaybackUiSnapshot paused = PlaybackUiSnapshot.anchor(
                state("paused", 25, 180),
                6_000L
        );
        assertEquals(25, paused.capturedAt(60_000L).positionSeconds);

        PlaybackUiSnapshot confirmedSeek = PlaybackUiSnapshot.anchor(
                state("playing", 90, 180),
                61_000L
        );
        assertEquals(93, confirmedSeek.capturedAt(64_800L).positionSeconds);

        PlaybackUiSnapshot changedTrack = PlaybackUiSnapshot.anchor(
                state("playing", 0, 240),
                65_000L
        );
        assertEquals(2, changedTrack.capturedAt(67_400L).positionSeconds);

        PlaybackUiSnapshot disconnected = changedTrack.frozenAt(68_000L);
        assertEquals(3, disconnected.capturedAt(90_000L).positionSeconds);
        PlaybackUiSnapshot reconnected = PlaybackUiSnapshot.anchor(
                state("playing", 27, 240),
                91_000L
        );
        assertEquals(29, reconnected.capturedAt(93_200L).positionSeconds);
    }

    @Test
    public void metadataUsesTheOriginalReceiptEvenWithDifferentNetworkLatency() {
        RemoteState first = timed(5, 5, "playing", 11_350L, 7L);
        PlaybackUiSnapshot snapshot = PlaybackUiSnapshot.anchor(first, 1_000L);
        RemoteState metadata = timed(9, 5, "playing", 12_000L, 7L);
        PlaybackUiSnapshot unchanged = PlaybackUiSnapshot.reconcile(
                snapshot, first, metadata, 1_825L, true);
        assertSame(snapshot, unchanged);
        assertEquals(12_175L, unchanged.confirmedPositionMillisecondsAt(1_825L));
        assertEquals(1_000L, unchanged.capturedAt(2_500L).confirmedRealtimeMilliseconds());
        assertEquals(12_850L, unchanged.capturedAt(2_500L).confirmedPositionMillisecondsAt(2_500L));
    }

    @Test
    public void timingChangesAndReconnectCannotReuseThePreviousAnchor() {
        RemoteState first = timed(5, 5, "playing", 11_350L, 7L);
        PlaybackUiSnapshot initial = PlaybackUiSnapshot.anchor(first, 1_000L);
        RemoteState paused = timed(6, 6, "paused", 12_930L, 7L);
        PlaybackUiSnapshot snapshot = PlaybackUiSnapshot.reconcile(initial, first, paused, 2_000L, true);
        assertNotSame(initial, snapshot);
        assertEquals(12_930L, snapshot.confirmedPositionMillisecondsAt(10_000L));
        RemoteState resumed = timed(7, 7, "playing", 12_930L, 7L);
        snapshot = PlaybackUiSnapshot.reconcile(snapshot, paused, resumed, 11_000L, true);
        assertEquals(13_030L, snapshot.confirmedPositionMillisecondsAt(11_100L));
        RemoteState backwards = timed(8, 8, "playing", 1_250L, 7L);
        snapshot = PlaybackUiSnapshot.reconcile(snapshot, resumed, backwards, 12_000L, true);
        assertEquals(1_250L, snapshot.confirmedPositionMillisecondsAt(12_000L));
        RemoteState forwards = timed(9, 9, "playing", 32_095L, 7L);
        snapshot = PlaybackUiSnapshot.reconcile(snapshot, backwards, forwards, 13_000L, true);
        assertEquals(32_095L, snapshot.confirmedPositionMillisecondsAt(13_000L));
        RemoteState nextOccurrence = timed(10, 10, "playing", 200L, 8L);
        snapshot = PlaybackUiSnapshot.reconcile(snapshot, forwards, nextOccurrence, 14_000L, true);
        assertEquals(200L, snapshot.confirmedPositionMillisecondsAt(14_000L));
        RemoteState reconnected = timed(11, 10, "playing", 5_475L, 8L);
        snapshot = PlaybackUiSnapshot.reconcile(snapshot, nextOccurrence, reconnected, 20_000L, false);
        assertEquals(5_580L, snapshot.confirmedPositionMillisecondsAt(20_105L));
    }

    @Test
    public void lyricsRowAndWordIgnoreSliderCorrectionDragAndUnconfirmedSeek() {
        RemoteLyrics lyrics = RemoteLyrics.parse("""
                {"trackRealId":4,"status":"ready","source":"sidecar_lrc","kind":"synced","lines":[
                  {"timeMilliseconds":1000,"text":"First"},
                  {"timeMilliseconds":1500,"text":"Second","segments":[[1500,0,6]],
                   "segmentEndsMilliseconds":[2000]}
                ]}
                """, 4L);
        PlaybackProgressCoordinator slider = new PlaybackProgressCoordinator();
        PlaybackUiSnapshot old = PlaybackUiSnapshot.anchor(timed(5, 5, "playing", 1_000, 7), 1_000L);
        slider.onSnapshot(old, 1_000, 60_000, true, true);
        PlaybackUiSnapshot anchor = PlaybackUiSnapshot.anchor(timed(6, 6, "playing", 1_750, 7), 1_300L);
        slider.onSnapshot(anchor, 1_300, 60_000, false, true);
        assertEquals(0, lyrics.lineAt(slider.positionMillisecondsAt(1_300L)));

        slider.startDragging(500L);
        assertEquals(-1, lyrics.lineAt(slider.positionMillisecondsAt(1_300L)));
        slider.commitSeek(0L, 1_300L, true);
        assertEquals(-1, lyrics.lineAt(slider.positionMillisecondsAt(1_300L)));
        long confirmed = anchor.confirmedPositionMillisecondsAt(1_300L);
        int currentLine = lyrics.lineAt(confirmed);
        assertEquals(1, currentLine);
        RemoteLyrics.Line row = lyrics.lines.get(currentLine);
        assertEquals(0, row.segmentAt(confirmed));
        assertEquals(.5f, row.segmentProgress(0, confirmed, Long.MAX_VALUE, true), .0001f);
    }

    @Test
    public void oldOrInconsistentSamplingFieldsKeepTheSecondsFallback() {
        String legacy = """
                {"apiVersion":1,"revision":7,"powerampAvailable":true,"hasTrack":true,
                "playbackState":"playing","positionSeconds":14}
                """;
        RemoteState absent = RemoteStateParser.parse(legacy);
        assertNull(absent.positionMilliseconds);
        assertEquals(14_375L, PlaybackUiSnapshot.anchor(absent, 1000).confirmedPositionMillisecondsAt(1375));
        String bad = legacy.strip().replace("}", ",\"positionMilliseconds\":15001,\"positionAnchorRevision\":7}");
        RemoteState ignored = RemoteStateParser.parse(bad);
        assertNull(ignored.positionMilliseconds);
        assertNull(ignored.positionAnchorRevision);
    }

    private static RemoteState timed(long revision, long anchor, String state, long milliseconds, long entry) {
        return RemoteStateParser.parse(String.format(java.util.Locale.ROOT, """
                {"apiVersion":1,"revision":%d,"powerampAvailable":true,"hasTrack":true,
                 "trackId":%d,"trackRealId":4,"playbackState":"%s","durationSeconds":60,
                 "positionSeconds":%d,"positionMilliseconds":%d,"positionAnchorRevision":%d}
                """, revision, entry, state, milliseconds / 1000L, milliseconds, anchor));
    }

    private static RemoteState state(String playbackState, int position, int duration) {
        return new RemoteState(
                1L, true, true,
                "Track", "Artist", "Album", null,
                1, "FLAC", "flac",
                24, 96_000, 1_411_200,
                800, "Queue", "content://queue",
                0, 10, duration, position,
                playbackState, 5, true, false, true, 2
        );
    }
}
