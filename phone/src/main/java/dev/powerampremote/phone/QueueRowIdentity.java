package dev.powerampremote.phone;

import java.util.Objects;

/** Playback position updates do not change a queue row's current-track indicator. */
final class QueueRowIdentity {
    static boolean sameIndicator(RemoteState previous, RemoteState next) {
        boolean a = isQueueTrack(previous);
        boolean b = isQueueTrack(next);
        if (!a || !b) return a == b;
        return Objects.equals(previous.trackId, next.trackId)
                && Objects.equals(previous.trackRealId, next.trackRealId);
    }

    private static boolean isQueueTrack(RemoteState state) {
        return state != null && state.hasTrack && state.sourceCategory == RemoteSourceCategory.QUEUE
                && state.trackId != null && state.trackRealId != null;
    }

    private QueueRowIdentity() { }
}
