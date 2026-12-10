package dev.powerampremote.server;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.util.function.LongSupplier;

/** Counts actual metadata reads, not audio bytes skipped by a seek; no whole-file copy or map. */
final class LyricsReadBudget {
    static final int MAX_METADATA_BYTES = 4 * 1024 * 1024;

    static final class DeadlineExceeded extends IOException {
        DeadlineExceeded() { super("Lyrics read deadline reached"); }
    }
    private final LibraryCancellation cancellation;
    private final LongSupplier clock;
    private final long deadline;
    private int read;
    private int operations;

    LyricsReadBudget(LibraryCancellation cancellation, LongSupplier clock) {
        this.cancellation = cancellation;
        this.clock = clock;
        deadline = clock.getAsLong() + LyricsRepository.READ_TIMEOUT_MILLISECONDS;
    }

    void check() throws IOException {
        if (cancellation.isCancelled() || Thread.currentThread().isInterrupted()) {
            throw new IOException("Lyrics read cancelled");
        }
        if (clock.getAsLong() >= deadline) throw new DeadlineExceeded();
        if (++operations > 65_536) throw new LrcParser.TooLargeException();
    }

    void consumed(int count) {
        if (count > 0 && (read += count) > MAX_METADATA_BYTES) throw new LrcParser.TooLargeException();
    }

    InputStream stream(InputStream input) {
        return new FilterInputStream(input) {
            @Override public int read() throws IOException {
                check(); int value = in.read(); consumed(value < 0 ? 0 : 1); return value;
            }
            @Override public int read(byte[] bytes, int offset, int length) throws IOException {
                check(); int count = in.read(bytes, offset, length);
                if (count == 0 && length > 0) throw new IOException("No media read progress");
                consumed(count); return count;
            }
            @Override public long skip(long count) throws IOException {
                // Ogg skips still consume the bounded stream; MP4 has a separately checked seek.
                long remaining = count;
                byte[] buffer = new byte[4096];
                while (remaining > 0) {
                    int n = read(buffer, 0, (int) Math.min(remaining, buffer.length));
                    if (n < 0) break;
                    remaining -= n;
                }
                return count - remaining;
            }
        };
    }

    SeekableByteChannel channel(SeekableByteChannel channel) {
        return new SeekableByteChannel() {
            @Override public int read(ByteBuffer bytes) throws IOException {
                if (!bytes.hasRemaining()) return 0;
                int total = 0;
                while (bytes.hasRemaining()) {
                    check(); int count = channel.read(bytes);
                    if (count < 0) break;
                    if (count == 0) throw new IOException("No media read progress");
                    consumed(count); total += count;
                }
                return total == 0 ? -1 : total;
            }
            @Override public long position() throws IOException { check(); return channel.position(); }
            @Override public SeekableByteChannel position(long value) throws IOException {
                check(); if (value < 0 || value > channel.size()) throw new IOException("Invalid media seek");
                channel.position(value); return this;
            }
            @Override public long size() throws IOException { check(); return channel.size(); }
            @Override public boolean isOpen() { return channel.isOpen(); }
            @Override public void close() throws IOException { channel.close(); }
            @Override public int write(ByteBuffer bytes) { throw new UnsupportedOperationException("Read only"); }
            @Override public SeekableByteChannel truncate(long value) { throw new UnsupportedOperationException("Read only"); }
        };
    }
}
