package dev.powerampremote.server;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Metadata-only FLAC Vorbis-comment reader; never decodes or changes audio. */
final class FlacLyricsReader {
    static final int MAX_METADATA_BYTES = 4 * 1024 * 1024;

    static String read(InputStream input) throws IOException {
        byte[] magic = exact(input, 4);
        if (magic[0] != 'f' || magic[1] != 'L' || magic[2] != 'a' || magic[3] != 'C') {
            throw new UnsupportedFormatException();
        }
        int consumed = 4;
        for (int blocks = 0; blocks < 128; blocks++) {
            byte[] header = exact(input, 4);
            int size = ((header[1] & 255) << 16) | ((header[2] & 255) << 8) | (header[3] & 255);
            consumed += 4;
            if (size > MAX_METADATA_BYTES - consumed) throw new LrcParser.TooLargeException();
            consumed += size;
            if ((header[0] & 127) == 4) return comments(exact(input, size));
            skip(input, size);
            if ((header[0] & 128) != 0) return null;
        }
        throw new LrcParser.TooLargeException();
    }

    private static String comments(byte[] bytes) throws IOException {
        int vendor = integer(bytes, 0);
        if (vendor > bytes.length - 8) throw new IOException("Invalid FLAC metadata");
        int position = 4 + vendor;
        int count = integer(bytes, position);
        position += 4;
        if (count > 65536) throw new LrcParser.TooLargeException();
        for (int i = 0; i < count; i++) {
            int size = integer(bytes, position);
            position += 4;
            if (size > bytes.length - position) throw new IOException("Invalid FLAC metadata");
            int separator = position;
            while (separator < position + size && bytes[separator] != '=') separator++;
            if (separator < position + size && separator - position == 6
                    && "LYRICS".equalsIgnoreCase(new String(bytes, position, 6,
                    StandardCharsets.US_ASCII))) {
                int textSize = position + size - separator - 1;
                if (textSize > LyricsResult.MAX_TEXT_BYTES) throw new LrcParser.TooLargeException();
                // Use the same strict UTF-8 decoder as a sidecar, without parsing it twice here.
                try {
                    return StandardCharsets.UTF_8.newDecoder().decode(
                            java.nio.ByteBuffer.wrap(bytes, separator + 1, textSize)).toString();
                } catch (java.nio.charset.CharacterCodingException exception) {
                    throw new IOException("Invalid FLAC text encoding");
                }
            }
            position += size;
        }
        return null;
    }

    private static int integer(byte[] bytes, int position) throws IOException {
        if (position < 0 || position > bytes.length - 4 || (bytes[position + 3] & 128) != 0) {
            throw new IOException("Invalid FLAC metadata");
        }
        return (bytes[position] & 255) | ((bytes[position + 1] & 255) << 8)
                | ((bytes[position + 2] & 255) << 16) | ((bytes[position + 3] & 255) << 24);
    }

    private static byte[] exact(InputStream input, int count) throws IOException {
        byte[] bytes = new byte[count];
        int position = 0;
        while (position < count) {
            int read = input.read(bytes, position, count - position);
            if (read < 0) throw new EOFException();
            if (read == 0) throw new IOException("No read progress");
            position += read;
        }
        return bytes;
    }

    private static void skip(InputStream input, int count) throws IOException {
        byte[] buffer = new byte[8192];
        int remaining = count;
        while (remaining > 0) {
            int read = input.read(buffer, 0, Math.min(buffer.length, remaining));
            if (read <= 0) throw new EOFException();
            remaining -= read;
        }
    }

    static final class UnsupportedFormatException extends IOException {
        private static final long serialVersionUID = 1L;
    }

    private FlacLyricsReader() { }
}
