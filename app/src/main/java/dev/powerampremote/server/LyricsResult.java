package dev.powerampremote.server;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Paths and document URIs deliberately never enter the remote lyrics contract. */
final class LyricsResult {
    static final int MAX_TEXT_BYTES = 128 * 1024;
    static final int MAX_LINES = 1000;
    static final int MAX_LINE_CHARACTERS = 2048;
    static final int MAX_SEGMENTS_PER_LINE = 256;
    static final int MAX_SEGMENTS = 4096;
    static final long MAX_TIMESTAMP_MILLISECONDS = 24L * 60 * 60 * 1000;

    enum Status {
        READY, NO_TRACK, NOT_FOUND, ACCESS_REQUIRED, UNSUPPORTED, READ_ERROR,
        TOO_LARGE, STALE_TRACK, PROVIDER_UNAVAILABLE, CANCELLED, ENCODING_REQUIRED
    }

    static final class Segment {
        final long time;
        final long until;
        final int start;
        final int end;

        Segment(long time, long until, int start, int end) {
            this.time = time;
            this.until = until;
            this.start = start;
            this.end = end;
        }
    }

    static final class Line {
        final Long timeMilliseconds;
        final String text;
        final String backing;
        final List<Segment> segments;

        Line(Long timeMilliseconds, String text) {
            this(timeMilliseconds, text, Collections.emptyList());
        }

        Line(Long timeMilliseconds, String text, List<Segment> segments) {
            this(timeMilliseconds, text, segments, "");
        }

        Line(Long timeMilliseconds, String text, List<Segment> segments, String backing) {
            this.timeMilliseconds = timeMilliseconds;
            this.text = text;
            this.backing = backing;
            this.segments = Collections.unmodifiableList(new ArrayList<>(segments));
        }
    }

    final long trackRealId;
    final Status status;
    final String source;
    final List<Line> lines;
    final boolean synchronizedText;
    private final boolean retryable;

    LyricsResult(long id, Status status, String source, List<Line> lines) {
        this(id, status, source, lines, false);
    }

    private LyricsResult(long id, Status status, String source, List<Line> lines, boolean retryable) {
        if (lines.size() > MAX_LINES) throw new LrcParser.TooLargeException();
        int bytes = 0;
        for (Line line : lines) {
            bytes += line.text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length
                    + line.backing.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
            if (line.text.length() > MAX_LINE_CHARACTERS || line.backing.length() > MAX_LINE_CHARACTERS || bytes > MAX_TEXT_BYTES) throw new LrcParser.TooLargeException();
        }
        this.trackRealId = id;
        this.status = status;
        this.retryable = retryable;
        this.source = source;
        this.lines = Collections.unmodifiableList(new ArrayList<>(lines));
        boolean timed = false;
        for (Line line : lines) timed |= line.timeMilliseconds != null;
        synchronizedText = timed;
    }

    static LyricsResult status(long id, Status status) {
        return new LyricsResult(id, status, null, Collections.emptyList());
    }

    static LyricsResult timedOut(long id) {
        return new LyricsResult(id, Status.READ_ERROR, null, Collections.emptyList(), true);
    }

    String toJson() {
        try {
            JSONObject root = new JSONObject();
            root.put("trackRealId", trackRealId > 0 ? trackRealId : JSONObject.NULL);
            root.put("status", status.name().toLowerCase(java.util.Locale.ROOT));
            if (retryable) root.put("retryable", true);
            root.put("source", source == null ? JSONObject.NULL : source);
            root.put("kind", status != Status.READY ? JSONObject.NULL
                    : synchronizedText ? "synced" : "plain");
            // API v1 playback positions remain second-granularity anchors.
            root.put("positionPrecisionMilliseconds", 1000);
            JSONArray content = new JSONArray();
            for (Line line : lines) {
                JSONObject item = new JSONObject();
                item.put("timeMilliseconds", line.timeMilliseconds == null
                        ? JSONObject.NULL : line.timeMilliseconds);
                item.put("text", line.text);
                if (!line.backing.isEmpty()) item.put("backingText", line.backing);
                if (!line.segments.isEmpty()) {
                    JSONArray segments = new JSONArray();
                    JSONArray ends = new JSONArray();
                    for (Segment segment : line.segments) {
                        segments.put(new JSONArray().put(segment.time).put(segment.start).put(segment.end));
                        ends.put(segment.until);
                    }
                    item.put("segments", segments);
                    item.put("segmentEndsMilliseconds", ends);
                }
                content.put(item);
            }
            root.put("lines", content);
            return root.toString();
        } catch (JSONException impossible) {
            throw new IllegalStateException("Unable to serialize lyrics");
        }
    }
}
