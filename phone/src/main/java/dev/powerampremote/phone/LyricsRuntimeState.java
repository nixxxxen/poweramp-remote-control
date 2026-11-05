package dev.powerampremote.phone;

import java.util.LinkedHashMap;
import java.util.Objects;

/** Main-looper service state. Cache identity is the audio, never a Queue/Playlist occurrence. */
final class LyricsRuntimeState {
    static final int MAX_ENTRIES = 8;
    static final long TTL_MILLISECONDS = 5 * 60_000;
    private final LinkedHashMap<Key, Cached> cache = new LinkedHashMap<>(8, .75f, true);
    private Key key;
    private Long accessVersion;
    private long generation;
    private boolean attempted;
    private boolean loading;
    private RemoteLyrics result = RemoteLyrics.status(0, "no_track");

    boolean select(String server, long realId, Long version, long now) {
        Key next = server == null || realId <= 0 ? null : new Key(server, realId);
        boolean serverChanged = key != null && (next == null || !key.server.equals(next.server));
        boolean accessChanged = !Objects.equals(accessVersion, version);
        if (Objects.equals(key, next) && !accessChanged) return false;
        if (serverChanged || accessChanged) cache.clear();
        key = next;
        accessVersion = version;
        generation++; loading = false; attempted = false;
        Cached cached = next == null ? null : cache.get(next);
        result = cached != null && now - cached.time < TTL_MILLISECONDS ? cached.value
                : RemoteLyrics.status(realId, next == null ? "no_track" : "loading");
        return true;
    }

    boolean needsRequest() { return key != null && !loading && !attempted && !ready(); }
    long begin() { loading = true; attempted = true; result = RemoteLyrics.status(key.id, "loading"); return ++generation; }
    boolean complete(long request, RemoteLyrics value, long now) {
        if (request != generation || key == null || value.realId != key.id) return false;
        loading = false; result = value;
        if (ready()) {
            cache.put(key, new Cached(value, now));
            while (cache.size() > MAX_ENTRIES) cache.remove(cache.keySet().iterator().next());
        } else if ("access_required".equals(value.status) || "auth_required".equals(value.status)) {
            cache.clear();
        }
        return true;
    }

    void disconnected() {
        generation++; loading = false;
        if (!ready()) { attempted = false; result = RemoteLyrics.status(key == null ? 0 : key.id, "disconnected"); }
    }

    void retry() {
        generation++; loading = false; attempted = false;
        if (key != null) cache.remove(key);
        result = RemoteLyrics.status(key == null ? 0 : key.id, key == null ? "no_track" : "loading");
    }

    void clear() {
        cache.clear(); key = null; accessVersion = null; generation++;
        loading = false; attempted = false; result = RemoteLyrics.status(0, "no_track");
    }

    boolean matches(String server, long id) { return key != null && key.id == id && key.server.equals(server); }
    boolean ready() { return "ready".equals(result.status); }
    RemoteLyrics snapshot() { return result; }
    String server() { return key == null ? null : key.server; }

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
