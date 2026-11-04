package dev.powerampremote.server;

import android.os.SystemClock;
import android.util.Log;

import java.util.LinkedHashMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** One bounded service-owned reader, one pending job, short-lived in-memory text only. */
final class LyricsRepository implements AutoCloseable {
    static final long READ_TIMEOUT_MILLISECONDS = 5000;
    private static final long CACHE_TTL_MILLISECONDS = 60_000;
    private static final int MAX_CACHE_ENTRIES = 8;
    interface Loader { LyricsResult read(long id, LibraryCancellation cancellation); }
    private final Loader reader;
    private final java.util.function.LongSupplier clock;
    private final java.util.function.Consumer<String> diagnostics;
    private final long timeout;
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1), runnable -> {
                Thread thread = new Thread(runnable, "poweramp-local-lyrics");
                thread.setDaemon(true);
                return thread;
            });
    private final LinkedHashMap<Long, Cached> cache = new LinkedHashMap<>(8, .75f, true);
    private long currentId;
    private long generation;
    private boolean closed;
    private Job active;

    LyricsRepository(LocalLyricsReader reader) {
        this(reader::read, SystemClock::elapsedRealtime,
                message -> Log.i("LocalLyrics", message), READ_TIMEOUT_MILLISECONDS);
    }

    LyricsRepository(Loader reader, java.util.function.LongSupplier clock,
                     java.util.function.Consumer<String> diagnostics, long timeout) {
        this.reader = reader;
        this.clock = clock;
        this.diagnostics = diagnostics;
        this.timeout = timeout;
    }

    synchronized void trackChanged(long id) {
        if (id == currentId) return;
        currentId = id;
        invalidateJob();
    }

    synchronized void accessChanged() {
        cache.clear();
        invalidateJob();
    }

    private void invalidateJob() {
        generation++;
        if (active != null) {
            active.cancellation.cancel();
            if (active.future != null) active.future.cancel(true);
            active = null;
            worker.purge();
        }
    }

    LyricsResult request(long id, LibraryCancellation callerCancellation) {
        final Job job;
        synchronized (this) {
            if (closed) return LyricsResult.status(id, LyricsResult.Status.CANCELLED);
            if (callerCancellation.isCancelled()) return LyricsResult.status(id, LyricsResult.Status.CANCELLED);
            if (id <= 0) return LyricsResult.status(id, LyricsResult.Status.NO_TRACK);
            if (currentId != id) return LyricsResult.status(id, LyricsResult.Status.STALE_TRACK);
            Cached cached = cache.get(id);
            if (cached != null && clock.getAsLong() - cached.createdAt < CACHE_TTL_MILLISECONDS) {
                return cached.result;
            }
            if (active == null) {
                Job next = new Job(generation);
                active = next;
                try {
                    next.future = worker.submit(() -> {
                        long start = clock.getAsLong();
                        LyricsResult result = reader.read(id, next.cancellation);
                        diagnostics.accept("read trackRealId=" + id + " status=" + result.status.name()
                                + " source=" + result.source + " lines=" + result.lines.size()
                                + " durationMs=" + (clock.getAsLong() - start));
                        return result;
                    });
                } catch (java.util.concurrent.RejectedExecutionException exception) {
                    active = null;
                    return LyricsResult.status(id, LyricsResult.Status.PROVIDER_UNAVAILABLE);
                }
            }
            job = active;
        }
        callerCancellation.attach(job::cancel);
        try {
            LyricsResult result = job.future.get(timeout, TimeUnit.MILLISECONDS);
            synchronized (this) {
                if (closed || job.generation != generation || id != currentId) {
                    return LyricsResult.status(id, LyricsResult.Status.STALE_TRACK);
                }
                if (callerCancellation.isCancelled()) return LyricsResult.status(id, LyricsResult.Status.CANCELLED);
                if (result.status == LyricsResult.Status.READY) {
                    cache.put(id, new Cached(result, clock.getAsLong()));
                    while (cache.size() > MAX_CACHE_ENTRIES) cache.remove(cache.keySet().iterator().next());
                }
                if (active == job) active = null;
            }
            return result;
        } catch (InterruptedException exception) {
            job.cancel();
            Thread.currentThread().interrupt();
            return LyricsResult.status(id, LyricsResult.Status.CANCELLED);
        } catch (java.util.concurrent.TimeoutException exception) {
            job.cancel();
            diagnostics.accept("read status=TIMEOUT durationMs=" + timeout);
            return LyricsResult.status(id, LyricsResult.Status.READ_ERROR);
        } catch (java.util.concurrent.CancellationException exception) {
            return LyricsResult.status(id, LyricsResult.Status.CANCELLED);
        } catch (java.util.concurrent.ExecutionException exception) {
            return LyricsResult.status(id, LyricsResult.Status.READ_ERROR);
        } finally {
            callerCancellation.detach();
            synchronized (this) {
                if (active == job && job.future.isDone()) active = null;
                worker.purge();
            }
        }
    }

    @Override public synchronized void close() {
        closed = true;
        invalidateJob();
        cache.clear();
        worker.shutdownNow();
    }

    private static final class Job {
        final long generation;
        final LibraryCancellation cancellation = new LibraryCancellation();
        Future<LyricsResult> future;
        Job(long generation) { this.generation = generation; }
        void cancel() { cancellation.cancel(); future.cancel(true); }
    }

    private static final class Cached {
        final LyricsResult result;
        final long createdAt;
        Cached(LyricsResult result, long createdAt) { this.result = result; this.createdAt = createdAt; }
    }
}
