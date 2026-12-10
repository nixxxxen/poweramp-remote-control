package dev.powerampremote.phone;

import org.junit.Test;
import static org.junit.Assert.*;

public class LyricsRuntimeStateTest {
    private static RemoteLyrics ready(long id) {
        return RemoteLyrics.parse("{\"trackRealId\":"+id+",\"status\":\"ready\",\"source\":\"embedded_id3\","
                + "\"kind\":\"synced\",\"lines\":[{\"text\":\"Original test\",\"timeMilliseconds\":1250}]}",id);
    }

    @Test public void prefetchDeduplicatesSnapshotsUiRebindAndQueueOccurrences() {
        LyricsRuntimeState state = new LyricsRuntimeState();
        state.select("a",41,1L,0); assertTrue(state.needsRequest());
        long request = state.begin(); assertFalse(state.needsRequest());
        assertFalse(state.select("a",41,1L,100)); assertFalse(state.needsRequest());
        RemoteLyrics value = ready(41); assertTrue(state.complete(request,value,101));
        assertSame(value,state.snapshot());
        state.disconnected(); assertSame(value,state.snapshot());
        assertFalse(state.select("a",41,1L,LyricsRuntimeState.TTL_MILLISECONDS * 3));
        assertFalse(state.needsRequest()); // a visible/current ready result never expires on unlock
        assertSame(value,state.snapshot()); // Queue occurrence is intentionally not a cache key
    }

    @Test public void rejectsOldTrackServerConnectionAndAccessVersionCompletions() {
        LyricsRuntimeState state = new LyricsRuntimeState();
        state.select("a",41,1L,0); long request = state.begin();
        state.select("a",42,1L,1); assertFalse(state.complete(request,ready(41),2));
        request = state.begin(); state.disconnected(); assertFalse(state.complete(request,ready(42),3));
        state.select("b",42,1L,4); request = state.begin();
        state.select("b",42,2L,5); assertFalse(state.complete(request,ready(42),6));
        assertTrue(state.needsRequest());
        state.complete(state.begin(),RemoteLyrics.status(42,"access_required"),7);
        assertFalse(state.needsRequest()); // failures are not polled on every playback snapshot
        state.retry(); assertTrue(state.needsRequest());
    }

    @Test public void cacheIsBoundedExpiresOnRevisitAndClearsForForgetOrServerChange() {
        LyricsRuntimeState state = new LyricsRuntimeState();
        for (int id=1;id<=9;id++) {
            state.select("a",id,1L,id); state.complete(state.begin(),ready(id),id);
        }
        state.select("a",1,1L,11); assertTrue(state.needsRequest()); // evicted
        state.select("a",9,1L,12); assertFalse(state.needsRequest());
        state.select("a",8,1L,LyricsRuntimeState.TTL_MILLISECONDS+20); assertTrue(state.needsRequest());
        state.select("b",9,1L,22); assertTrue(state.needsRequest());
        state.clear(); assertEquals("no_track",state.snapshot().status);
        state.select("a",9,1L,23); assertTrue(state.needsRequest());
    }

    @Test public void transientFailureRecoversOnceFromItsScheduledGenerationAndBecomesReady() {
        LyricsRuntimeState state = new LyricsRuntimeState();
        assertTrue(state.select("a", 41, 1L, 0));
        long first = state.begin();
        assertTrue(state.complete(first, RemoteLyrics.status(41, "stale_track"), 5));
        assertEquals("loading", state.snapshot().status);
        assertEquals(350L, state.recoveryDelayMilliseconds(first));
        for (int tick = 0; tick < 100; tick++) {
            assertFalse(state.select("a", 41, 1L, tick));
            assertFalse(state.needsRequest());
        }
        assertTrue(state.allowRecovery(first));
        assertFalse(state.allowRecovery(first));
        assertTrue(state.needsRequest());
        long second = state.begin();
        assertFalse(state.complete(first, ready(41), 355));
        assertTrue(state.complete(second, ready(41), 365));
        assertTrue(state.ready());
        assertFalse(state.needsRequest());
        assertEquals(-1L, state.recoveryDelayMilliseconds(second));
    }

    @Test public void rapidSelectionCancelsOldTimersAndBoundsRecovery() {
        LyricsRuntimeState state = new LyricsRuntimeState();
        state.select("a", 41, 1L, 0);
        long first = state.begin();
        state.complete(first, RemoteLyrics.status(41, "cancelled"), 1);
        state.select("a", 42, 1L, 2);
        long middle = state.begin();
        state.select("a", 43, 1L, 3);
        assertFalse(state.allowRecovery(first));
        assertFalse(state.complete(middle, ready(42), 4));
        for (long expectedDelay : new long[]{350, 1_200, -1}) {
            long active = state.begin();
            state.complete(active, RemoteLyrics.retryableReadError(43), 20);
            assertEquals(expectedDelay, state.recoveryDelayMilliseconds(active));
            assertFalse(state.needsRequest());
            assertEquals(expectedDelay >= 0, state.allowRecovery(active));
        }
        assertEquals("read_error", state.snapshot().status);
        state.retry();
        assertTrue(state.needsRequest());
    }

    @Test public void terminalFailuresAndDuplicateCompletionsLeaveNoRecovery() {
        for (String status : new String[]{"not_found", "server_unsupported", "access_required", "auth_required", "read_error"}) {
            LyricsRuntimeState state = new LyricsRuntimeState();
            state.select("a", 41, 1L, 0);
            long request = state.begin();
            assertTrue(state.complete(request, RemoteLyrics.status(41, status), 1));
            assertEquals(status, state.snapshot().status);
            assertEquals(-1L, state.recoveryDelayMilliseconds(request));
            assertFalse(state.complete(request, ready(41), 2));
            assertFalse(state.needsRequest());
        }
    }

    @Test public void anEmptySnapshotDoesNotDiscardReadyAudioForTheSameServer() {
        LyricsRuntimeState state = new LyricsRuntimeState();
        state.select("a", 41, 1L, 0);
        RemoteLyrics value = ready(41);
        assertTrue(state.complete(state.begin(), value, 1));
        state.select("a", 0, 1L, 2);
        state.select("a", 41, 1L, 3);
        assertSame(value, state.snapshot());
    }

    @Test public void lineSeekFloorsMillisecondsAndRequiresExactLiveViewIdentity() {
        assertEquals(Integer.valueOf(1),LyricsSeekPolicy.seconds(1250L,180,true,"a/entry1","a/entry1"));
        assertEquals(Integer.valueOf(0),LyricsSeekPolicy.seconds(999L,180,true,"a/entry1","a/entry1"));
        assertEquals(Integer.valueOf(180),LyricsSeekPolicy.seconds(180000L,180,true,"a/entry1","a/entry1"));
        for (Long bad:new Long[]{null,-1L,180001L,Long.MAX_VALUE}) {
            assertNull(LyricsSeekPolicy.seconds(bad,180,true,"a/entry1","a/entry1"));
        }
        assertNull(LyricsSeekPolicy.seconds(1250L,180,true,"a/entry1","a/entry2"));
        assertNull(LyricsSeekPolicy.seconds(1250L,180,false,"a/entry1","a/entry1"));
        assertNull(LyricsSeekPolicy.seconds(1250L,null,true,"a/entry1","a/entry1"));
    }

    @Test public void paletteColorIsMutedBrightAndNeutralWithoutArtwork() {
        assertEquals(LyricsColors.NEUTRAL,LyricsColors.active(null));
        for (int color:new int[]{0xff000000,0xffffffff,0xffff0000,0xff0000ff,0xff00ff00}) {
            int active=LyricsColors.active(new ArtworkPalette(2,color,color,color));
            int r=ArtworkPalette.red(active),g=ArtworkPalette.green(active),b=ArtworkPalette.blue(active);
            assertTrue(Math.min(r,Math.min(g,b))>=162);
            assertTrue(Math.max(r,Math.max(g,b))>=240);
        }
    }

    @Test public void optionalAccessVersionIsBackwardCompatibleButStrictWhenPresent() {
        String old = "{\"apiVersion\":1,\"revision\":1,\"powerampAvailable\":true,\"hasTrack\":false}";
        assertNull(RemoteStateParser.parse(old).lyricsAccessVersion);
        String prefix = old.substring(0,old.length()-1)+",\"lyricsAccessVersion\":";
        assertEquals(Long.valueOf(7),RemoteStateParser.parse(prefix+"7}").lyricsAccessVersion);
        assertThrows(IllegalArgumentException.class,() -> RemoteStateParser.parse(prefix+"-1}"));
        assertThrows(IllegalArgumentException.class,() -> RemoteStateParser.parse(prefix+"1.5}"));
    }

    @Test public void pausedLineSeekUsesTheExistingPendingSeekWithoutStartingPlayback() {
        PlaybackProgressCoordinator progress = new PlaybackProgressCoordinator();
        RemoteState paused = RemoteStateParser.parse("{\"apiVersion\":1,\"revision\":1,\"powerampAvailable\":true,"
                + "\"hasTrack\":true,\"playbackState\":\"paused\",\"durationSeconds\":60,\"positionSeconds\":10}");
        progress.onSnapshot(PlaybackUiSnapshot.anchor(paused,1000),1000,60000,true,false);
        int seconds = LyricsSeekPolicy.seconds(1250L,60,true,"same","same");
        assertEquals(1,progress.commitSeek(seconds*1000L,1100,false));
        assertEquals(1000,progress.positionMillisecondsAt(1500));
        assertEquals("{\"action\":\"seek\",\"value\":1}",RemoteCommandJson.seek(seconds));
        RemoteState confirmed = RemoteStateParser.parse("{\"apiVersion\":1,\"revision\":2,\"powerampAvailable\":true,"
                + "\"hasTrack\":true,\"playbackState\":\"paused\",\"durationSeconds\":60,\"positionSeconds\":1}");
        progress.onSnapshot(PlaybackUiSnapshot.anchor(confirmed,1600),1600,60000,true,false);
        assertEquals(1000,progress.positionMillisecondsAt(10000));
    }
}
