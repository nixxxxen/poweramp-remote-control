package dev.powerampremote.server;

import org.junit.Test;
import static org.junit.Assert.*;

public class LyricsAccessVersionTest {
    @Test public void accessEventPreservesPlaybackAnchorAndVersionThroughOtherMutations() {
        PlaybackStateStore store = new PlaybackStateStore(1000);
        store.setPlaybackState(PowerampContract.STATE_PLAYING, 10, 1000);
        long revision = store.snapshot().revision;
        store.setLyricsAccessVersion(7);
        assertEquals(revision + 1, store.snapshot().revision);
        assertEquals(1000, store.snapshot().anchorRealtimeMilliseconds);
        assertEquals(15, store.snapshot().positionAt(6000));
        store.setLyricsAccessVersion(7);
        assertEquals(revision + 1, store.snapshot().revision);
        store.setVolume(4,20,true,6000);
        store.setPosition(18,9000);
        assertEquals(7, store.snapshot().lyricsAccessVersion);
        assertTrue(RemoteStateJson.toJson(store.snapshot(),9000).contains("\"lyricsAccessVersion\":7"));
    }
}
