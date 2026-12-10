package dev.powerampremote.phone;

import java.util.Objects;

/** Service-owned position anchored to the phone's monotonic receipt of a server sample. */
final class PlaybackUiSnapshot {
    final int positionSeconds;
    final long capturedRealtimeMilliseconds;

    private final long anchorPositionMilliseconds;
    private final long anchorRealtimeMilliseconds;
    private final long durationMilliseconds;
    private final boolean playing;
    private final boolean positionAvailable;

    private PlaybackUiSnapshot(
            long anchorPositionMilliseconds,
            long anchorRealtimeMilliseconds,
            long durationMilliseconds,
            boolean playing,
            boolean positionAvailable,
            int positionSeconds,
            long capturedRealtimeMilliseconds
    ) {
        this.anchorPositionMilliseconds = Math.max(anchorPositionMilliseconds, 0L);
        this.anchorRealtimeMilliseconds = anchorRealtimeMilliseconds;
        this.durationMilliseconds = durationMilliseconds;
        this.playing = playing;
        this.positionAvailable = positionAvailable;
        this.positionSeconds = positionSeconds;
        this.capturedRealtimeMilliseconds = capturedRealtimeMilliseconds;
    }

    static PlaybackUiSnapshot anchor(RemoteState state, long nowMilliseconds) {
        boolean available = state != null && state.hasTrack && state.positionSeconds != null;
        long position = !available ? 0L : state.positionMilliseconds != null
                ? state.positionMilliseconds : state.positionSeconds * 1_000L;
        long duration = durationOf(state);
        if (duration > 0) position = Math.min(position, duration);
        return new PlaybackUiSnapshot(
                position, nowMilliseconds, duration,
                available && "playing".equals(state.playbackState),
                available, seconds(position), nowMilliseconds
        );
    }

    static PlaybackUiSnapshot reconcile(
            PlaybackUiSnapshot previous, RemoteState previousState, RemoteState next,
            long receiptMilliseconds, boolean sameConnection
    ) {
        Long revision = next.positionAnchorRevision;
        if (sameConnection && previous != null && previousState != null
                && previous.positionAvailable && next.hasTrack && revision != null
                && revision.equals(previousState.positionAnchorRevision)
                && Objects.equals(previousState.trackId, next.trackId)
                && Objects.equals(previousState.trackRealId, next.trackRealId)
                && Objects.equals(previousState.playbackState, next.playbackState)
                && previous.playing == "playing".equals(next.playbackState)) {
            long duration = durationOf(next);
            if (previous.durationMilliseconds == duration) return previous;
            return new PlaybackUiSnapshot(
                    previous.anchorPositionMilliseconds, previous.anchorRealtimeMilliseconds,
                    duration, previous.playing, true, previous.positionSeconds,
                    previous.capturedRealtimeMilliseconds
            );
        }
        return anchor(next, receiptMilliseconds);
    }

    PlaybackUiSnapshot capturedAt(long nowMilliseconds) {
        return new PlaybackUiSnapshot(
                anchorPositionMilliseconds, anchorRealtimeMilliseconds,
                durationMilliseconds, playing, positionAvailable,
                seconds(positionMillisecondsAt(nowMilliseconds)), nowMilliseconds
        );
    }

    PlaybackUiSnapshot frozenAt(long nowMilliseconds) {
        long position = positionMillisecondsAt(nowMilliseconds);
        return new PlaybackUiSnapshot(
                position, nowMilliseconds, durationMilliseconds,
                false, positionAvailable, seconds(position), nowMilliseconds
        );
    }

    long positionMillisecondsAt(long nowMilliseconds) {
        long position = anchorPositionMilliseconds;
        if (playing) position += Math.max(0L, nowMilliseconds - anchorRealtimeMilliseconds);
        return durationMilliseconds > 0L ? Math.min(position, durationMilliseconds) : position;
    }

    long confirmedPositionMillisecondsAt(long nowMilliseconds) {
        return positionAvailable ? positionMillisecondsAt(nowMilliseconds) : -1L;
    }

    long confirmedRealtimeMilliseconds() {
        return anchorRealtimeMilliseconds;
    }

    boolean isAdvancing() {
        return playing;
    }

    private static long durationOf(RemoteState state) {
        return state == null || state.durationSeconds == null ? 0L : Math.max(0, state.durationSeconds) * 1_000L;
    }

    private static int seconds(long milliseconds) {
        return (int) Math.min(Integer.MAX_VALUE, milliseconds / 1_000L);
    }
}
