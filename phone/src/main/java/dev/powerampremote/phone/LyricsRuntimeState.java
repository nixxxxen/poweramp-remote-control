package dev.powerampremote.phone;

import java.util.LinkedHashMap;
import java.util.Objects;

/** Main-looper service state. Cache identity is the audio, never a Queue/Playlist occurrence. */
final class LyricsRuntimeState {
    static final int MAX_ENTRIES = 8;
    static final long TTL_MILLISECONDS = 5 * 60_000;
    private static final long[] RECOVERY_DELAYS_MILLISECONDS = {350L, 1_200L};
    private final LinkedHashMap<Key, Cached> cache = new LinkedHashMap<>(8, .75f, true);
    private Key key;
    private String selectedServer;
    private Long accessVersion;
    private long generation;
    private boolean attempted;
    private boolean loading;
    private int recoveries;
    private long recoveryDelay = -1L;
    private RemoteLyrics result = RemoteLyrics.status(0, "no_track");

    boolean select(String server, long realId, Long version, long now) {
        Key next = server == null || realId <= 0 ? null : new Key(server, realId);
        boolean serverChanged = !Objects.equals(selectedServer, server);
        boolean accessChanged = !Objects.equals(accessVersion, version);
        if (Objects.equals(key, next) && !accessChanged && !serverChanged) return false;
        if (serverChanged || accessChanged) cache.clear();
        key = next;
        selectedServer = server;
        accessVersion = version;
        invalidateAttempt();
        Cached cached = next == null ? null : cache.get(next);
        result = cached != null && now - cached.time < TTL_MILLISECONDS ? cached.value
                : RemoteLyrics.status(realId, next == null ? "no_track" : "loading");
        return true;
    }

    boolean needsRequest() { return key != null && !loading && !attempted && !ready(); }
    boolean isLoading() { return loading; }

    long begin() {
        loading = true;
        attempted = true;
        result = RemoteLyrics.status(key.id, "loading");
        return ++generation;
    }

    boolean complete(long request, RemoteLyrics value, long now) {
        if (request != generation || !loading || key == null || value.realId != key.id) return false;
        loading = false;
        if (value.canRecover() && recoveries < RECOVERY_DELAYS_MILLISECONDS.length) {
            recoveryDelay = RECOVERY_DELAYS_MILLISECONDS[recoveries];
            return true;
        }
        result = value;
        if (ready()) {
            cache.put(key, new Cached(value, now));
            while (cache.size() > MAX_ENTRIES) cache.remove(cache.keySet().iterator().next());
        } else if ("access_required".equals(value.status) || "auth_required".equals(value.status)) {
            cache.clear();
        }
        return true;
    }

    long recoveryDelayMilliseconds(long request) {
        return request == generation ? recoveryDelay : -1L;
    }

    boolean allowRecovery(long request) {
        if (request != generation || recoveryDelay < 0L) return false;
        recoveryDelay = -1L;
        recoveries++;
        attempted = false;
        return true;
    }

    void disconnected() {
        invalidateAttempt();
        if (!ready()) result = RemoteLyrics.status(key == null ? 0 : key.id, "disconnected");
    }

    void retry() {
        invalidateAttempt();
        if (key != null) cache.remove(key);
        result = RemoteLyrics.status(key == null ? 0 : key.id, key == null ? "no_track" : "loading");
    }

    void clear() {
        cache.clear();
        key = null;
        selectedServer = null;
        accessVersion = null;
        invalidateAttempt();
        result = RemoteLyrics.status(0, "no_track");
    }

    private void invalidateAttempt() {
        generation++;
        loading = false;
        attempted = false;
        recoveries = 0;
        recoveryDelay = -1L;
    }

    boolean matches(String server, long id) { return key != null && key.id == id && key.server.equals(server); }
    boolean ready() { return "ready".equals(result.status); }
    RemoteLyrics snapshot() { return result; }
    String server() { return selectedServer; }

    private static final class Cached {
        final RemoteLyrics value; final long time;
        Cached(RemoteLyrics value, long time) { this.value = value; this.time = time; }
    }
    private static final class Key {
        final String server; final long id;
        Key(String server, long id) { this.server = server; this.id = id; }
        @Override public int hashCode() { return 31 * server.hashCode() + Long.hashCode(id); }
        @Override public boolean equals(Object value) {
            return value instanceof Key && id == ((Key) value).id && server.equals(((Key) value).server);
        }
    }
}
