package dev.powerampremote.server;

import android.os.SystemClock;
import android.util.Log;

import java.util.LinkedHashMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/** One bounded service-owned reader, one pending job, short-lived in-memory text only. */
final class LyricsRepository implements AutoCloseable {
    static final long READ_TIMEOUT_MILLISECONDS = 5_000L;
    private static final long CACHE_TTL_MILLISECONDS = 60_000L;
    private static final int MAX_CACHE_ENTRIES = 8;

    interface Loader {
        LyricsResult read(long id, LibraryCancellation cancellation);
    }

    private final Loader reader;
    private final LongSupplier clock;
    private final Consumer<String> diagnostics;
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

    LyricsRepository(Loader reader, LongSupplier clock, Consumer<String> diagnostics, long timeout) {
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
        Job obsolete = active;
        active = null;
        if (obsolete != null) {
            obsolete.cancel();
            worker.purge();
        }
    }

    LyricsResult request(long id, LibraryCancellation callerCancellation) {
        final Job job;
        synchronized (this) {
            if (closed || callerCancellation.isCancelled()) {
                return LyricsResult.status(id, LyricsResult.Status.CANCELLED);
            }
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
                    next.task = worker.submit(() -> read(id, next));
                } catch (RejectedExecutionException exception) {
                    active = null;
                    return LyricsResult.status(id, LyricsResult.Status.PROVIDER_UNAVAILABLE);
                }
            }
            job = active;
            job.waiters++;
        }

        // Every caller can leave immediately. The read is shared with any remaining waiters.
        CompletableFuture<LyricsResult> response = new CompletableFuture<>();
        job.result.whenComplete((value, error) -> {
            if (error == null) response.complete(value);
            else response.cancel(false);
        });
        callerCancellation.attach(() -> response.cancel(false));
        try {
            LyricsResult result = response.get(timeout, TimeUnit.MILLISECONDS);
            synchronized (this) {
                if (closed || job.generation != generation || id != currentId) {
                    return LyricsResult.status(id, LyricsResult.Status.STALE_TRACK);
                }
                return callerCancellation.isCancelled()
                        ? LyricsResult.status(id, LyricsResult.Status.CANCELLED) : result;
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return LyricsResult.status(id, LyricsResult.Status.CANCELLED);
        } catch (TimeoutException exception) {
            diagnostics.accept("read trackRealId=" + id + " generation=" + job.generation
                    + " status=TIMEOUT durationMs=" + timeout);
            return LyricsResult.timedOut(id);
        } catch (CancellationException exception) {
            return LyricsResult.status(id, LyricsResult.Status.CANCELLED);
        } catch (ExecutionException exception) {
            return LyricsResult.status(id, LyricsResult.Status.READ_ERROR);
        } finally {
            callerCancellation.detach();
            synchronized (this) {
                if (--job.waiters == 0 && active == job) invalidateJob();
            }
        }
    }

    private void read(long id, Job job) {
        long start = clock.getAsLong();
        LyricsResult result;
        try {
            result = reader.read(id, job.cancellation);
        } catch (RuntimeException exception) {
            result = LyricsResult.status(id, LyricsResult.Status.READ_ERROR);
        }
        diagnostics.accept("read trackRealId=" + id + " generation=" + job.generation
                + " status=" + result.status.name() + " durationMs=" + (clock.getAsLong() - start));
        synchronized (this) {
            if (active != job || closed || job.generation != generation || currentId != id) return;
            if (result.status == LyricsResult.Status.READY) {
                cache.put(id, new Cached(result, clock.getAsLong()));
                while (cache.size() > MAX_CACHE_ENTRIES) cache.remove(cache.keySet().iterator().next());
            }
            active = null;
            job.result.complete(result);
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
        final CompletableFuture<LyricsResult> result = new CompletableFuture<>();
        Future<?> task;
        int waiters;

        Job(long generation) {
            this.generation = generation;
        }

        void cancel() {
            result.cancel(false);
            if (task != null) task.cancel(true);
            cancellation.cancel();
        }
    }

    private record Cached(LyricsResult result, long createdAt) { }
}
