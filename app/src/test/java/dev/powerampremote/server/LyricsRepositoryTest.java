package dev.powerampremote.server;

import org.junit.Test;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.Assert.*;

public class LyricsRepositoryTest {
    private static LyricsResult fixture(long id) {
        return new LyricsResult(id, LyricsResult.Status.READY, "sidecar_lrc",
                LrcParser.parse("[00:01]Original test fixture"));
    }

    @Test public void cacheIsBoundedExpiresAndClearsOnGrantChangeOrShutdown() {
        AtomicInteger reads = new AtomicInteger();
        AtomicLong clock = new AtomicLong(100);
        LyricsRepository repository = new LyricsRepository((id, cancellation) -> {
            reads.incrementAndGet(); return fixture(id);
        }, clock::get, event -> { }, 1000);
        try {
            repository.trackChanged(41);
            assertEquals(LyricsResult.Status.READY, repository.request(41, new LibraryCancellation()).status);
            repository.request(41, new LibraryCancellation());
            assertEquals(1, reads.get());
            clock.addAndGet(60_001);
            repository.request(41, new LibraryCancellation());
            assertEquals(2, reads.get());
            repository.accessChanged();
            repository.request(41, new LibraryCancellation());
            assertEquals(3, reads.get());
            for (long id = 42; id <= 50; id++) {
                repository.trackChanged(id); repository.request(id, new LibraryCancellation());
            }
            repository.trackChanged(41);
            repository.request(41, new LibraryCancellation());
            assertEquals(13, reads.get());
        } finally { repository.close(); }
        assertEquals(LyricsResult.Status.CANCELLED, repository.request(41, new LibraryCancellation()).status);
    }

    @Test public void trackChangeClosesActiveReadAndRejectsItsResult() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean closed = new AtomicBoolean();
        LyricsRepository repository = new LyricsRepository((id, cancellation) -> {
            cancellation.attach(() -> { closed.set(true); release.countDown(); });
            started.countDown();
            try { release.await(1, TimeUnit.SECONDS); }
            catch (InterruptedException exception) { Thread.currentThread().interrupt(); }
            return fixture(id);
        }, () -> 0, event -> { }, 1000);
        java.util.concurrent.ExecutorService caller = Executors.newSingleThreadExecutor();
        try {
            repository.trackChanged(41);
            java.util.concurrent.Future<LyricsResult> result = caller.submit(
                    () -> repository.request(41, new LibraryCancellation()));
            assertTrue(started.await(1, TimeUnit.SECONDS));
            repository.trackChanged(42);
            assertTrue(closed.get());
            assertNotEquals(LyricsResult.Status.READY, result.get(1, TimeUnit.SECONDS).status);
            assertEquals(LyricsResult.Status.STALE_TRACK,
                    repository.request(41, new LibraryCancellation()).status);
        } finally { release.countDown(); repository.close(); caller.shutdownNow(); }
    }

    @Test public void oneCancelledWaiterDoesNotCancelAnotherReadOfTheSameAudio() throws Exception {
        CountDownLatch reading = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger reads = new AtomicInteger();
        LibraryCancellation first = new LibraryCancellation();
        java.util.concurrent.FutureTask<LyricsResult> a;
        java.util.concurrent.FutureTask<LyricsResult> b;
        try (LyricsRepository repository = new LyricsRepository((id, cancellation) -> {
            reads.incrementAndGet();
            reading.countDown();
            try { release.await(); }
            catch (InterruptedException exception) { Thread.currentThread().interrupt(); }
            return fixture(id);
        }, () -> 100L, event -> { }, 2_000L)) {
            repository.trackChanged(41);
            a = new java.util.concurrent.FutureTask<>(() -> repository.request(41, first));
            new Thread(a).start();
            assertTrue(reading.await(1, TimeUnit.SECONDS));
            b = new java.util.concurrent.FutureTask<>(() -> repository.request(41, new LibraryCancellation()));
            Thread other = new Thread(b);
            other.start();
            awaitResponse(other);
            first.cancel();
            assertEquals(LyricsResult.Status.CANCELLED, a.get(1, TimeUnit.SECONDS).status);
            release.countDown();
            assertEquals(LyricsResult.Status.READY, b.get(1, TimeUnit.SECONDS).status);
            assertEquals(1, reads.get());
        } finally {
            release.countDown();
        }
    }

    @Test public void rapidTrackChangesRemoveTheObsoleteQueuedRead() throws Exception {
        CountDownLatch reading = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        java.util.List<Long> reads = new java.util.concurrent.CopyOnWriteArrayList<>();
        try (LyricsRepository repository = new LyricsRepository((id, cancellation) -> {
            reads.add(id);
            if (id == 41) {
                reading.countDown();
                while (release.getCount() > 0) {
                    try { release.await(); }
                    catch (InterruptedException ignored) {
                        // Model a provider operation that has not returned yet after cancellation.
                    }
                }
            }
            return fixture(id);
        }, () -> 100L, event -> { }, 2_000L)) {
            repository.trackChanged(41);
            var first = new java.util.concurrent.FutureTask<>(
                    () -> repository.request(41, new LibraryCancellation()));
            new Thread(first).start();
            assertTrue(reading.await(1, TimeUnit.SECONDS));

            repository.trackChanged(42);
            var middle = new java.util.concurrent.FutureTask<>(
                    () -> repository.request(42, new LibraryCancellation()));
            Thread queued = new Thread(middle);
            queued.start();
            awaitResponse(queued);

            repository.trackChanged(43);
            var latest = new java.util.concurrent.FutureTask<>(
                    () -> repository.request(43, new LibraryCancellation()));
            Thread current = new Thread(latest);
            current.start();
            awaitResponse(current);

            release.countDown();
            assertEquals(LyricsResult.Status.READY, latest.get(1, TimeUnit.SECONDS).status);
            assertNotEquals(LyricsResult.Status.READY, first.get(1, TimeUnit.SECONDS).status);
            assertNotEquals(LyricsResult.Status.READY, middle.get(1, TimeUnit.SECONDS).status);
            assertEquals(java.util.List.of(41L, 43L), reads);
        } finally {
            release.countDown();
        }
    }

    private static void awaitResponse(Thread requester) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
        while (requester.getState() != Thread.State.TIMED_WAITING && System.nanoTime() < deadline) {
            Thread.sleep(1L);
        }
        assertEquals(Thread.State.TIMED_WAITING, requester.getState());
    }

    @Test public void timeoutCancelsAndClosesTheRead() {
        AtomicBoolean closed = new AtomicBoolean();
        LyricsRepository repository = new LyricsRepository((id, cancellation) -> {
            cancellation.attach(() -> closed.set(true));
            try { Thread.sleep(1500); }
            catch (InterruptedException exception) { Thread.currentThread().interrupt(); }
            return fixture(id);
        }, () -> 0, event -> { }, 500);
        try {
            repository.trackChanged(41);
            LyricsResult result = repository.request(41, new LibraryCancellation());
            assertEquals(LyricsResult.Status.READ_ERROR, result.status);
            assertTrue(result.toJson().contains("\"retryable\":true"));
            assertTrue(closed.get());
        } finally { repository.close(); }
    }
}
