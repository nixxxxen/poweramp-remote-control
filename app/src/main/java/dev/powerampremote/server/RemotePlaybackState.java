package dev.powerampremote.server;

/** Immutable state shared by the bound UI and the foreground service's network API. */
final class RemotePlaybackState {
    final long revision;
    final boolean powerampAvailable;
    final TrackInfo track;
    final int playbackState;
    final int anchorPositionSeconds;
    final long anchorRealtimeMilliseconds;
    final boolean positionAvailable;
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
        this(revision, powerampAvailable, track, playbackState, anchorPositionSeconds,
                anchorRealtimeMilliseconds, shuffleMode, artworkId, artworkAvailable,
                positionAvailable, volume, volumeMax, volumeControlAvailable, 1L);
    }

    RemotePlaybackState(long revision, boolean powerampAvailable, TrackInfo track, int playbackState,
            int anchorPositionSeconds, long anchorRealtimeMilliseconds, int shuffleMode, long artworkId,
            boolean artworkAvailable, boolean positionAvailable, int volume, int volumeMax,
            boolean volumeControlAvailable, long lyricsAccessVersion) {
        this.lyricsAccessVersion = lyricsAccessVersion;
        this.revision = revision;
        this.powerampAvailable = powerampAvailable;
        this.track = track;
        this.playbackState = playbackState;
        this.anchorPositionSeconds = Math.max(anchorPositionSeconds, 0);
        this.anchorRealtimeMilliseconds = anchorRealtimeMilliseconds;
        this.positionAvailable = positionAvailable;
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

    int positionAt(long nowMilliseconds) {
        long position = anchorPositionSeconds;
        if (playbackState == PowerampContract.STATE_PLAYING) {
            position += Math.max(0L, nowMilliseconds - anchorRealtimeMilliseconds) / 1_000L;
        }
        if (track != null && track.durationSeconds > 0) {
            position = Math.min(position, track.durationSeconds);
        }
        return position > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) position;
    }
}
