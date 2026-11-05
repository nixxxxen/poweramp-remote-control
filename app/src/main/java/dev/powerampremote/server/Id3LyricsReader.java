package dev.powerampremote.server;

import androidx.annotation.OptIn;
import androidx.media3.common.Metadata;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.extractor.metadata.id3.BinaryFrame;
import androidx.media3.extractor.metadata.id3.Id3Decoder;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/** Media3 handles v2.2/3/4 framing/unsynchronisation. Only USLT/ULT and SYLT/SLT payloads enter here. */
@OptIn(markerClass = UnstableApi.class)
final class Id3LyricsReader {
    static List<LyricsResult.Line> read(InputStream input) throws IOException {
        byte[] header = exact(input, 10);
        int version = header[3] & 255;
        int size = 0;
        for (int i = 6; i < 10; i++) {
            if (header[i] < 0) throw new IOException("Invalid ID3 size");
            size = (size << 7) | header[i];
        }
        if (size > LyricsReadBudget.MAX_METADATA_BYTES - 10) throw new LrcParser.TooLargeException();
        byte[] data = new byte[10 + size];
        System.arraycopy(header, 0, data, 0, 10);
        byte[] body = exact(input, size); System.arraycopy(body, 0, data, 10, size);
        boolean[] seenLyricFrame = {false};
        int[] frames = {0};
        Id3Decoder decoder = new Id3Decoder((v, a, b, c, d) -> {
            if (++frames[0] > 4096) throw new LrcParser.TooLargeException();
            boolean match = a == 'U' && (v == 2 ? b == 'L' && c == 'T' : b == 'S' && c == 'L' && d == 'T')
                    || a == 'S' && (v == 2 ? b == 'L' && c == 'T' : b == 'Y' && c == 'L' && d == 'T');
            seenLyricFrame[0] |= match;
            return match;
        });
        Metadata metadata = decoder.decode(data, data.length);
        if (metadata == null) throw new FlacLyricsReader.UnsupportedFormatException();
        List<LyricsResult.Line> plain = null;
        for (int i = 0; i < metadata.length(); i++) {
            if (!(metadata.get(i) instanceof BinaryFrame)) continue;
            BinaryFrame frame = (BinaryFrame) metadata.get(i);
            if (frame.data.length > LyricsResult.MAX_TEXT_BYTES) throw new LrcParser.TooLargeException();
            if ("SYLT".equals(frame.id) || "SLT".equals(frame.id)) {
                List<LyricsResult.Line> candidate = synced(frame.data, version);
                if (candidate.stream().anyMatch(line -> line.timeMilliseconds != null)) return candidate;
                if (plain == null && !candidate.isEmpty()) plain = candidate;
            } else {
                TextCursor cursor = new TextCursor(frame.data, version, 4);
                cursor.terminated(); // content descriptor, not lyrics
                List<LyricsResult.Line> candidate = LrcParser.parse(cursor.remaining());
                if (candidate.stream().anyMatch(line -> line.timeMilliseconds != null)) return candidate;
                if (!candidate.isEmpty() && plain == null) plain = candidate;
            }
        }
        if (plain == null && seenLyricFrame[0] && metadata.length() == 0) throw new FlacLyricsReader.UnsupportedFormatException();
        return plain == null ? java.util.Collections.emptyList() : plain;
    }

    static List<LyricsResult.Line> synced(byte[] data, int version) throws IOException {
        if (data.length < 6) throw new IOException("Invalid SYLT");
        int units = data[4] & 255;
        if (units != 1 && units != 2) throw new FlacLyricsReader.UnsupportedFormatException();
        if (data[5] != 1 && data[5] != 2) return java.util.Collections.emptyList();
        TextCursor cursor = new TextCursor(data, version, 6);
        cursor.terminated();
        TreeMap<Long, String> phrases = new TreeMap<>();
        StringBuilder phrase = new StringBuilder();
        Long phraseTime = null;
        long last = -1;
        int entries = 0;
        while (cursor.position < data.length) {
            if (++entries > LyricsResult.MAX_LINES) throw new LrcParser.TooLargeException();
            String segment = cursor.terminated();
            if (data.length - cursor.position < 4) throw new IOException("Incomplete SYLT timestamp");
            long time = 0;
            for (int i = 0; i < 4; i++) time = (time << 8) | (data[cursor.position++] & 255);
            if (time < last || units == 2 && time > LyricsResult.MAX_TIMESTAMP_MILLISECONDS) {
                throw new IOException("Invalid SYLT timestamp");
            }
            last = time;
            // SYLT can encode syllables. Group at real newlines, never claim word karaoke.
            String[] chunks = segment.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
            for (int i = 0; i < chunks.length; i++) {
                if (i > 0) {
                    put(phrases, phraseTime, phrase.toString());
                    phrase.setLength(0); phraseTime = null;
                }
                if (!chunks[i].isEmpty()) {
                    if (phraseTime == null) phraseTime = time;
                    phrase.append(chunks[i]);
                }
                if (phrase.length() > LyricsResult.MAX_LINE_CHARACTERS) throw new LrcParser.TooLargeException();
            }
        }
        put(phrases, phraseTime, phrase.toString());
        List<LyricsResult.Line> result = new ArrayList<>();
        for (java.util.Map.Entry<Long, String> row : phrases.entrySet()) {
            result.add(new LyricsResult.Line(units == 2 ? row.getKey() : null, row.getValue()));
        }
        return result;
    }

    private static void put(TreeMap<Long, String> rows, Long time, String text) {
        if (time == null) return;
        String previous = rows.get(time);
        String combined = previous == null ? text : previous + '\n' + text;
        if (combined.length() > LyricsResult.MAX_LINE_CHARACTERS) throw new LrcParser.TooLargeException();
        rows.put(time, combined);
    }

    private static final class TextCursor {
        final byte[] bytes;
        final int encoding;
        int position;
        String utf16Order;
        TextCursor(byte[] bytes, int version, int start) throws IOException {
            if (bytes.length < start) throw new IOException("Invalid ID3 lyric frame");
            this.bytes = bytes; position = start; encoding = bytes[0] & 255;
            if (encoding > 3 || version < 4 && encoding > 1) throw new LyricsTextDecoder.EncodingException();
        }
        String terminated() throws IOException {
            int start = position;
            int step = encoding == 1 || encoding == 2 ? 2 : 1;
            while (position + step <= bytes.length) {
                if (bytes[position] == 0 && (step == 1 || bytes[position + 1] == 0)) {
                    String value = decode(start, position - start); position += step; return value;
                }
                position += step;
            }
            throw new IOException("Unterminated ID3 text");
        }
        String remaining() {
            int end = bytes.length;
            int step = encoding == 1 || encoding == 2 ? 2 : 1;
            while (end - position >= step && bytes[end - 1] == 0
                    && (step == 1 || bytes[end - 2] == 0)) end -= step;
            return decode(position, end - position);
        }
        String decode(int start, int length) {
            if (length == 0) return "";
            String charset;
            if (encoding == 1) {
                if (length >= 2 && bytes[start] == (byte) 0xff && bytes[start + 1] == (byte) 0xfe) {
                    utf16Order = "UTF-16LE"; start += 2; length -= 2;
                } else if (length >= 2 && bytes[start] == (byte) 0xfe && bytes[start + 1] == (byte) 0xff) {
                    utf16Order = "UTF-16BE"; start += 2; length -= 2;
                }
                if (utf16Order == null) throw new LyricsTextDecoder.EncodingException();
                charset = utf16Order;
            } else charset = encoding == 0 ? "ISO-8859-1" : encoding == 2 ? "UTF-16BE" : "UTF-8";
            return LyricsTextDecoder.strict(bytes, start, length, charset);
        }
    }

    private static byte[] exact(InputStream input, int size) throws IOException {
        byte[] bytes = new byte[size]; int offset = 0;
        while (offset < size) {
            int n = input.read(bytes, offset, size - offset);
            if (n <= 0) throw new IOException("Incomplete ID3 data");
            offset += n;
        }
        return bytes;
    }
    private Id3LyricsReader() { }
}
