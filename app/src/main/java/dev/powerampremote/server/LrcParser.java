package dev.powerampremote.server;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small line-LRC/plain-text reader. Positive LRC offset advances lyrics. */
final class LrcParser {
    private static final Pattern TIME = Pattern.compile("(\\d{1,4}):([0-5]\\d)(?:[.:](\\d{1,3}))?");
    private static final Pattern INFO = Pattern.compile("(?:ar|al|ti|au|by|re|ve|length|offset):.*",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern OFFSET = Pattern.compile("\\[offset:([+-]?\\d{1,8})\\]",
            Pattern.CASE_INSENSITIVE);

    static List<LyricsResult.Line> parse(byte[] bytes) {
        if (bytes.length > LyricsResult.MAX_TEXT_BYTES) throw new TooLargeException();
        final String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException exception) {
            throw new IllegalArgumentException("Unsupported text encoding");
        }
        return parse(text);
    }

    static List<LyricsResult.Line> parse(String input) {
        if (input.length() > LyricsResult.MAX_TEXT_BYTES
                || input.getBytes(StandardCharsets.UTF_8).length > LyricsResult.MAX_TEXT_BYTES) {
            throw new TooLargeException();
        }
        String text = input.startsWith("\uFEFF") ? input.substring(1) : input;
        String[] rawLines = text.split("\\r\\n|\\n|\\r", -1);
        if (rawLines.length > LyricsResult.MAX_LINES) throw new TooLargeException();
        long offset = 0;
        for (String line : rawLines) {
            Matcher value = OFFSET.matcher(line.trim());
            if (value.matches()) {
                long candidate = Long.parseLong(value.group(1));
                if (Math.abs(candidate) <= 60 * 60 * 1000L) offset = candidate;
            }
        }
        List<LyricsResult.Line> untimed = new ArrayList<>();
        TreeMap<Long, LyricsResult.Line> timed = new TreeMap<>();
        int generated = 0;
        for (String raw : rawLines) {
            if (raw.length() > LyricsResult.MAX_LINE_CHARACTERS) throw new TooLargeException();
            List<Long> stamps = new ArrayList<>();
            String body = raw;
            while (body.startsWith("[")) {
                int end = body.indexOf(']');
                if (end < 0) break;
                String tag = body.substring(1, end);
                Matcher stamp = TIME.matcher(tag);
                if (stamp.matches()) {
                    String fraction = stamp.group(3);
                    long milliseconds = (Long.parseLong(stamp.group(1)) * 60
                            + Integer.parseInt(stamp.group(2))) * 1000;
                    if (fraction != null) milliseconds += Integer.parseInt(
                            (fraction + "000").substring(0, 3));
                    if (milliseconds > LyricsResult.MAX_TIMESTAMP_MILLISECONDS) break;
                    long adjusted = Math.max(0, milliseconds - offset);
                    if (adjusted > LyricsResult.MAX_TIMESTAMP_MILLISECONDS) {
                        throw new IllegalArgumentException("Invalid adjusted timestamp");
                    }
                    stamps.add(milliseconds);
                    if (++generated > LyricsResult.MAX_LINES) throw new TooLargeException();
                } else if (!INFO.matcher(tag).matches()) {
                    break;
                }
                body = body.substring(end + 1);
            }
            if (stamps.isEmpty()) {
                if (!body.isEmpty() || raw.isEmpty()) untimed.add(new LyricsResult.Line(null, body));
            } else {
                EnhancedLrcLine inline = EnhancedLrcLine.parse(body, stamps.get(0));
                for (Long stamp : stamps) {
                    long adjusted = Math.max(0, stamp - offset);
                    LyricsResult.Line previous = timed.get(adjusted);
                    String combined = previous == null ? inline.text() : previous.text + '\n' + inline.text();
                    if (combined.length() > LyricsResult.MAX_LINE_CHARACTERS) throw new TooLargeException();
                    timed.put(adjusted, new LyricsResult.Line(adjusted, combined, previous == null
                            ? inline.shiftedSegments(stamp - stamps.get(0) - offset, adjusted)
                            : java.util.Collections.emptyList()));
                }
            }
        }
        // Unanchored text is kept as a non-highlighted preamble; no timing is invented.
        while (!untimed.isEmpty() && untimed.get(0).text.trim().isEmpty()) untimed.remove(0);
        while (!untimed.isEmpty() && untimed.get(untimed.size() - 1).text.trim().isEmpty()) {
            untimed.remove(untimed.size() - 1);
        }
        List<LyricsResult.Line> result = new ArrayList<>(untimed);
        int segmentCount = 0;
        for (LyricsResult.Line line : timed.values()) {
            if (segmentCount + line.segments.size() <= LyricsResult.MAX_SEGMENTS) {
                result.add(line);
                segmentCount += line.segments.size();
            } else {
                result.add(new LyricsResult.Line(line.timeMilliseconds, line.text));
            }
        }
        if (result.size() > LyricsResult.MAX_LINES) throw new TooLargeException();
        int outputBytes = 0;
        for (LyricsResult.Line line : result) {
            outputBytes += line.text.getBytes(StandardCharsets.UTF_8).length;
            if (outputBytes > LyricsResult.MAX_TEXT_BYTES) throw new TooLargeException();
        }
        return result;
    }

    static final class TooLargeException extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;
    }

    private LrcParser() { }
}
