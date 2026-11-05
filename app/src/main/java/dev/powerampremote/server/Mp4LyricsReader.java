package dev.powerampremote.server;

import org.mp4parser.AbstractBoxParser;
import org.mp4parser.BoxParser;
import org.mp4parser.IsoFile;
import org.mp4parser.ParsableBox;
import org.mp4parser.boxes.iso14496.part12.MetaBox;
import org.mp4parser.support.AbstractContainerBox;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.ReadableByteChannel;
import java.nio.channels.SeekableByteChannel;
import java.nio.channels.WritableByteChannel;
import java.util.ArrayDeque;
import java.util.Deque;

/** mp4parser owns atom framing. Only the metadata ancestry and ©lyr are materialized. */
final class Mp4LyricsReader {
    static String read(SeekableByteChannel input, LyricsReadBudget budget) throws IOException {
        if (input == null) throw new FlacLyricsReader.UnsupportedFormatException();
        SeekableByteChannel channel = budget.channel(input);
        channel.position(0);
        Parser parser = new Parser(channel, budget);
        // Caller owns the SAF stream/channel; no path, map, or second descriptor is opened.
        try { new IsoFile(channel, parser); }
        catch (Found ignored) { /* first valid lyric field, no need to parse the rest of the audio */ }
        return parser.text;
    }

    private static final class Parser extends AbstractBoxParser {
        private final SeekableByteChannel channel;
        private final LyricsReadBudget budget;
        private final Deque<Long> ends = new ArrayDeque<>();
        private int boxes;
        private String text;
        Parser(SeekableByteChannel channel, LyricsReadBudget budget) {
            this.channel = channel; this.budget = budget;
        }

        @Override public ParsableBox parseBox(ReadableByteChannel input, String parent) throws IOException {
            budget.check();
            if (++boxes > 4096 || ends.size() > 12) throw new LrcParser.TooLargeException();
            long start = channel.position();
            ByteBuffer prefix = ByteBuffer.allocate(8);
            if (input.read(prefix) < 8) throw new java.io.EOFException();
            if (prefix.getInt(0) == 0) {
                // Legal size-zero atoms extend to the enclosing boundary (commonly final mdat).
                byte[] code = new byte[4]; prefix.position(4); prefix.get(code);
                String type = new String(code, java.nio.charset.StandardCharsets.ISO_8859_1);
                if ("uuid".equals(type)) throw new IOException("Unsupported zero-sized user box");
                ParsableBox box = createBox(type, null, parent);
                prefix.rewind();
                box.parse(input, prefix, (ends.isEmpty() ? channel.size() : ends.peek()) - channel.position(), this);
                return box;
            }
            channel.position(start);
            ParsableBox result = super.parseBox(input, parent);
            if (result == null) throw new IOException("Invalid MP4 box");
            return result;
        }

        private long end(long size) throws IOException {
            long position = channel.position();
            long bound = ends.isEmpty() ? channel.size() : ends.peek();
            if (size < 0 || size > bound - position) throw new IOException("Invalid MP4 bounds");
            return position + size;
        }

        @Override public ParsableBox createBox(String type, byte[] userType, String parent) {
            boolean container = "moov".equals(type) && parent == null
                    || "udta".equals(type) && "moov".equals(parent)
                    || "ilst".equals(type) && "meta".equals(parent);
            if (container) return new AbstractContainerBox(type) {
                @Override public void parse(ReadableByteChannel data, ByteBuffer header, long size,
                                            BoxParser parser) throws IOException {
                    long end = end(size); ends.push(end);
                    try { super.parse(data, header, size, parser); }
                    finally { ends.pop(); }
                    if (channel.position() != end) throw new IOException("Invalid MP4 container");
                }
            };
            if ("meta".equals(type) && ("moov".equals(parent) || "udta".equals(parent))) {
                return new MetaBox() {
                    private long originalSize;
                    @Override public void parse(ReadableByteChannel data, ByteBuffer header, long size,
                                                BoxParser parser) throws IOException {
                        long end = end(size); originalSize = header.limit() + size;
                        ends.push(end);
                        try {
                            // MetaBox's generic lookahead hides physical position behind a rewind
                            // channel. Read only the optional FullBox word so all bounds remain
                            // tied to the SAF channel; mp4parser still owns every child atom.
                            if (size < 4) throw new IOException("Invalid MP4 metadata");
                            ByteBuffer flags = ByteBuffer.allocate(4);
                            while (flags.hasRemaining()) if (data.read(flags) <= 0) throw new IOException("Incomplete MP4 metadata");
                            boolean fullBox = flags.getInt(0) == 0;
                            if (!fullBox) channel.position(channel.position() - 4);
                            initContainer(data, size - (fullBox ? 4 : 0), parser);
                        }
                        finally { ends.pop(); }
                        if (channel.position() != end) throw new IOException("Invalid MP4 metadata");
                    }
                    @Override public long getSize() { return originalSize; }
                };
            }
            if ("©lyr".equals(type) && "ilst".equals(parent)) return new ParsableBox() {
                private long originalSize;
                @Override public void parse(ReadableByteChannel data, ByteBuffer header, long size,
                                            BoxParser parser) throws IOException {
                    end(size);
                    originalSize = header.limit() + size;
                    if (size > LyricsResult.MAX_TEXT_BYTES + 16) throw new LrcParser.TooLargeException();
                    if (size < 16) throw new IOException("Invalid lyric data");
                    ByteBuffer content = ByteBuffer.allocate((int) size);
                    while (content.hasRemaining()) if (data.read(content) <= 0) throw new IOException("Incomplete lyric data");
                    content.flip();
                    // The library frames the ©lyr atom; decode just its standard data payload.
                    // Do not invoke the generic tag writer/verification path (which may dump data).
                    if (content.getInt() != size || content.getInt() != 0x64617461) throw new IOException("Invalid lyric data header");
                    int type = content.getInt(); content.getInt(); // type; country/language
                    if (type != 1 && type != 2) throw new FlacLyricsReader.UnsupportedFormatException();
                    byte[] bytes = new byte[content.remaining()]; content.get(bytes);
                    String value = LyricsTextDecoder.strict(bytes, 0, bytes.length,
                            type == 1 ? "UTF-8" : "UTF-16BE");
                    if (text == null || text.trim().isEmpty()) text = value;
                    if (!text.trim().isEmpty()) throw new Found();
                }
                @Override public String getType() { return type; }
                @Override public long getSize() { return originalSize; }
                @Override public void getBox(WritableByteChannel output) { throw new UnsupportedOperationException("Read only"); }
            };
            return new ParsableBox() {
                private long length;
                @Override public void parse(ReadableByteChannel data, ByteBuffer header, long size,
                                            BoxParser parser) throws IOException {
                    long target = end(size);
                    length = header.limit() + size;
                    channel.position(target); // mdat, artwork, and unrelated metadata are never read.
                }
                @Override public String getType() { return type; }
                @Override public long getSize() { return length; }
                @Override public void getBox(WritableByteChannel output) { throw new UnsupportedOperationException("Read only"); }
            };
        }
    }
    private static final class Found extends IOException { private static final long serialVersionUID = 1L; }
    private Mp4LyricsReader() { }
}
