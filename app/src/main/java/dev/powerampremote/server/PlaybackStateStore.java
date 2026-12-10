package dev.powerampremote.server;

import java.util.concurrent.CopyOnWriteArrayList;

/** Thread-safe owner of the latest Poweramp state consumed by UI and network clients. */
final class PlaybackStateStore {
    interface Listener {
        void onStateChanged(RemotePlaybackState state);
    }

    private interface Mutation {
        RemotePlaybackState apply(RemotePlaybackState current);
    }

    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private RemotePlaybackState state;

    PlaybackStateStore(long nowMilliseconds) {
        state = RemotePlaybackState.initial(nowMilliseconds);
    }

    synchronized RemotePlaybackState snapshot() {
        return state;
    }

    void addListener(Listener listener) {
        listeners.addIfAbsent(listener);
    }

    void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    void setPowerampAvailable(boolean available, long nowMilliseconds) {
        update(current -> available
                ? copy(current, true, current.track, current.playbackState, current.anchor,
                        current.shuffleMode, current.artworkId, current.artworkAvailable)
                : copy(current, false, null, PowerampContract.STATE_UNKNOWN,
                        current.reanchor(0, nowMilliseconds, false), -1, 0L, false));
    }

    void setTrack(TrackInfo track, long nowMilliseconds) {
        update(current -> {
            boolean sameItem = current.track != null
                    && current.track.id == track.id
                    && current.track.realId == track.realId;
            TrackInfo nextTrack = track;
            if (sameItem && track.durationSeconds <= 0 && current.track.durationSeconds > 0) {
                nextTrack = new TrackInfo(
                        track.id, track.realId, track.title, track.album, track.artist,
                        current.track.durationSeconds, track.positionSeconds, track.rating,
                        track.audio, track.source);
            }
            long nextArtworkId = track.albumArtId();
            RemotePlaybackState.PositionAnchor anchor = sameItem && current.positionAvailable
                    ? current.anchor
                    : current.reanchor(track.positionSeconds * 1_000L, nowMilliseconds,
                            track.positionSeconds >= 0);
            return copy(current, true, nextTrack, current.playbackState, anchor,
                    current.shuffleMode, nextArtworkId,
                    nextArtworkId == current.artworkId && current.artworkAvailable);
        });
    }

    void setPlaybackState(int playbackState, int positionSeconds, long nowMilliseconds) {
        update(current -> {
            if (playbackState == PowerampContract.STATE_STOPPED && positionSeconds < 0) {
                if (current.playbackState == playbackState && !current.positionAvailable) return current;
                return withTiming(current, playbackState, current.reanchor(0L, nowMilliseconds, false));
            }
            // A repeated status in the same reported second has no new fractional information.
            boolean newSample = positionSeconds >= 0 && (!current.positionAvailable
                    || positionSeconds != current.positionAt(nowMilliseconds));
            if (!newSample && playbackState == current.playbackState) return current;
            long position = newSample ? positionSeconds * 1_000L
                    : current.positionMillisecondsAt(nowMilliseconds);
            return withTiming(current, playbackState, current.reanchor(position, nowMilliseconds,
                    newSample || current.positionAvailable));
        });
    }

    void setPosition(int positionSeconds, long nowMilliseconds) {
        // An explicit POS_SYNC reply can confirm seek even within the previously displayed second.
        update(current -> withTiming(current, current.playbackState,
                current.reanchor(positionSeconds * 1_000L, nowMilliseconds, positionSeconds >= 0)));
    }

    void setShuffleMode(int shuffleMode) {
        update(current -> copy(current, current.powerampAvailable, current.track, current.playbackState,
                current.anchor, shuffleMode, current.artworkId, current.artworkAvailable));
    }

    void setRating(int rating) {
        update(current -> {
            TrackInfo track = current.track;
            if (track == null) return current;
            TrackInfo rated = new TrackInfo(
                    track.id, track.realId, track.title, track.album, track.artist,
                    track.durationSeconds, track.positionSeconds, rating, track.audio, track.source);
            return copy(current, current.powerampAvailable, rated, current.playbackState,
                    current.anchor, current.shuffleMode, current.artworkId, current.artworkAvailable);
        });
    }

    void setArtworkAvailable(long artworkId, boolean available) {
        update(current -> artworkId != current.artworkId ? current
                : copy(current, current.powerampAvailable, current.track, current.playbackState,
                        current.anchor, current.shuffleMode, current.artworkId, available));
    }

    void setVolume(int volume, int volumeMax, boolean volumeControlAvailable) {
        update(current -> {
            if (current.volume == volume && current.volumeMax == volumeMax
                    && current.volumeControlAvailable == volumeControlAvailable) {
                return current;
            }
            return new RemotePlaybackState(
                    current.revision + 1L, current.powerampAvailable, current.track, current.playbackState,
                    current.anchor, current.shuffleMode, current.artworkId, current.artworkAvailable,
                    volume, volumeMax, volumeControlAvailable, current.lyricsAccessVersion);
        });
    }

    private void update(Mutation mutation) {
        synchronized (this) {
            RemotePlaybackState current = state;
            RemotePlaybackState next = mutation.apply(current);
            if (next == current) {
                return;
            }
            state = next;
            // Notifications stay serialized with revisions. Listeners must only enqueue work.
            for (Listener listener : listeners) {
                listener.onStateChanged(next);
            }
        }
    }

    void setLyricsAccessVersion(long version) {
        update(current -> current.lyricsAccessVersion == version ? current : new RemotePlaybackState(
                current.revision + 1, current.powerampAvailable, current.track, current.playbackState,
                current.anchor, current.shuffleMode, current.artworkId, current.artworkAvailable,
                current.volume, current.volumeMax, current.volumeControlAvailable, version));
    }

    private static RemotePlaybackState withTiming(RemotePlaybackState current, int playbackState,
                                                   RemotePlaybackState.PositionAnchor anchor) {
        return copy(current, current.powerampAvailable, current.track, playbackState, anchor,
                current.shuffleMode, current.artworkId, current.artworkAvailable);
    }

    private static RemotePlaybackState copy(
            RemotePlaybackState current,
            boolean powerampAvailable,
            TrackInfo track,
            int playbackState,
            RemotePlaybackState.PositionAnchor anchor,
            int shuffleMode,
            long artworkId,
            boolean artworkAvailable
    ) {
        return new RemotePlaybackState(
                current.revision + 1L, powerampAvailable, track, playbackState, anchor,
                shuffleMode, artworkId, artworkAvailable,
                current.volume, current.volumeMax, current.volumeControlAvailable,
                current.lyricsAccessVersion);
    }
}
