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
            assertEquals(LyricsResult.Status.READ_ERROR, repository.request(41, new LibraryCancellation()).status);
            assertTrue(closed.get());
        } finally { repository.close(); }
    }
}
