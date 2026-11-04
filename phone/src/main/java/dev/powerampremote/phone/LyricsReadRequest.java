package dev.powerampremote.phone;

import java.net.HttpURLConnection;
import java.util.concurrent.Future;

/** Closing a lyrics view cancels queued work and its read-only HTTP connection. */
final class LyricsReadRequest {
    private boolean cancelled;
    private HttpURLConnection connection;
    private Future<?> future;

    void attach(HttpURLConnection value) {
        boolean cancel;
        synchronized (this) { connection = value; cancel = cancelled; }
        if (cancel) value.disconnect();
    }
    synchronized void queued(Future<?> value) {
        future = value;
        if (cancelled) value.cancel(true);
    }
    synchronized boolean isCancelled() { return cancelled; }
    synchronized void finished() { connection = null; future = null; }
    void cancel() {
        HttpURLConnection current;
        Future<?> pending;
        synchronized (this) {
            cancelled = true;
            current = connection;
            pending = future;
            connection = null;
            future = null;
        }
        if (pending != null) pending.cancel(true);
        if (current != null) current.disconnect();
    }
}
