package dev.powerampremote.server;

/** Immutable state shared by the bound UI and the foreground service's network API. */
final class RemotePlaybackState {
    final long revision;
    final boolean powerampAvailable;
    final TrackInfo track;
    final int playbackState;
    final PositionAnchor anchor;
    final boolean positionAvailable;

    record PositionAnchor(long milliseconds, long realtimeMilliseconds, long revision, boolean available) {
        PositionAnchor {
            milliseconds = Math.max(0L, milliseconds);
        }
    }
    final int shuffleMode;
    final long artworkId;
    final boolean artworkAvailable;
    final int volume;
    final int volumeMax;
    final boolean volumeControlAvailable;
    final long lyricsAccessVersion;

    RemotePlaybackState(
            long revision,
            boolean powerampAvailable,
            TrackInfo track,
            int playbackState,
            int anchorPositionSeconds,
            long anchorRealtimeMilliseconds,
            int shuffleMode,
            long artworkId,
            boolean artworkAvailable
    ) {
        this(
                revision,
                powerampAvailable,
                track,
                playbackState,
                anchorPositionSeconds,
                anchorRealtimeMilliseconds,
                shuffleMode,
                artworkId,
                artworkAvailable,
                track != null,
                -1,
                -1,
                false
        );
    }

    RemotePlaybackState(
            long revision,
            boolean powerampAvailable,
            TrackInfo track,
            int playbackState,
            int anchorPositionSeconds,
            long anchorRealtimeMilliseconds,
            int shuffleMode,
            long artworkId,
            boolean artworkAvailable,
            boolean positionAvailable
    ) {
        this(
                revision,
                powerampAvailable,
                track,
                playbackState,
                anchorPositionSeconds,
                anchorRealtimeMilliseconds,
                shuffleMode,
                artworkId,
                artworkAvailable,
                positionAvailable,
                -1,
                -1,
                false
        );
    }

    RemotePlaybackState(
            long revision,
            boolean powerampAvailable,
            TrackInfo track,
            int playbackState,
            int anchorPositionSeconds,
            long anchorRealtimeMilliseconds,
            int shuffleMode,
            long artworkId,
            boolean artworkAvailable,
            boolean positionAvailable,
            int volume,
            int volumeMax,
            boolean volumeControlAvailable
    ) {
        this(revision, powerampAvailable, track, playbackState,
                new PositionAnchor(anchorPositionSeconds * 1_000L, anchorRealtimeMilliseconds,
                        revision, positionAvailable),
                shuffleMode, artworkId, artworkAvailable, volume, volumeMax, volumeControlAvailable, 1L);
    }

    RemotePlaybackState(long revision, boolean powerampAvailable, TrackInfo track, int playbackState,
            PositionAnchor anchor, int shuffleMode, long artworkId,
            boolean artworkAvailable, int volume, int volumeMax,
            boolean volumeControlAvailable, long lyricsAccessVersion) {
        this.lyricsAccessVersion = lyricsAccessVersion;
        this.revision = revision;
        this.powerampAvailable = powerampAvailable;
        this.track = track;
        this.playbackState = playbackState;
        this.anchor = anchor;
        this.positionAvailable = anchor.available();
        this.shuffleMode = shuffleMode;
        this.artworkId = artworkId;
        this.artworkAvailable = artworkAvailable;
        this.volume = volume;
        this.volumeMax = volumeMax;
        this.volumeControlAvailable = volumeControlAvailable;
    }

    static RemotePlaybackState initial(long nowMilliseconds) {
        return new RemotePlaybackState(
                0L,
                false,
                null,
                PowerampContract.STATE_UNKNOWN,
                0,
                nowMilliseconds,
                -1,
                0L,
                false
        );
    }

    boolean hasTrack() {
        return track != null;
    }

    PositionAnchor reanchor(long positionMilliseconds, long nowMilliseconds, boolean available) {
        return new PositionAnchor(positionMilliseconds, nowMilliseconds, revision + 1, available);
    }

    long positionMillisecondsAt(long nowMilliseconds) {
        if (!positionAvailable) return 0L;
        long position = anchor.milliseconds();
        if (playbackState == PowerampContract.STATE_PLAYING) {
            position += Math.max(0L, nowMilliseconds - anchor.realtimeMilliseconds());
        }
        long maximum = track != null && track.durationSeconds > 0
                ? track.durationSeconds * 1_000L
                : Integer.MAX_VALUE * 1_000L + 999L;
        return Math.min(position, maximum);
    }

    int positionAt(long nowMilliseconds) {
        return (int) (positionMillisecondsAt(nowMilliseconds) / 1_000L);
    }
}
