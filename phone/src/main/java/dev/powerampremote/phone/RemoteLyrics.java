package dev.powerampremote.phone;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Bounded text and timing contract; no filesystem location is consumed by Phone. */
final class RemoteLyrics {
    static final class Segment {
        final long time;
        final int start;
        final int end;

        Segment(long time, int start, int end) { this.time = time; this.start = start; this.end = end; }
    }

    static final class Line {
        final Long time;
        final String text;
        final List<Segment> segments;

        Line(Long time, String text) { this(time, text, Collections.emptyList()); }

        Line(Long time, String text, List<Segment> segments) {
            this.time = time;
            this.text = text;
            this.segments = Collections.unmodifiableList(segments);
        }

        int segmentAt(long position) {
            int low = 0, high = segments.size() - 1;
            while (low <= high) {
                int middle = (low + high) >>> 1;
                if (segments.get(middle).time <= position) low = middle + 1;
                else high = middle - 1;
            }
            return high;
        }
    }
    final long realId;
    final String status;
    final String source;
    final boolean synced;
    final List<Line> lines;

    private RemoteLyrics(long realId, String status, String source, boolean synced, List<Line> lines) {
        this.realId = realId;
        this.status = status;
        this.source = source;
        this.synced = synced;
        this.lines = Collections.unmodifiableList(lines);
    }

    static RemoteLyrics status(long id, String status) {
        return new RemoteLyrics(id, status, null, false, Collections.emptyList());
    }

    static RemoteLyrics parse(String json, long expectedId) {
        try {
            JSONObject root = new JSONObject(json);
            Object identity = root.opt("trackRealId");
            if (!(identity instanceof Long || identity instanceof Integer)
                    || ((Number) identity).longValue() != expectedId || expectedId <= 0) {
                throw new IllegalArgumentException("Unexpected lyrics identity");
            }
            String status = root.getString("status");
            if (!"ready".equals(status)) return status(expectedId, status);
            String source = root.getString("source");
            if (!java.util.Arrays.asList("sidecar_lrc", "embedded_flac", "embedded_id3", "embedded_mp4",
                    "embedded_vorbis", "embedded_opus").contains(source)) {
                throw new IllegalArgumentException("Unsupported lyrics source");
            }
            String kind = root.getString("kind");
            boolean synced = "synced".equals(kind);
            if (!synced && !"plain".equals(kind)) throw new IllegalArgumentException("Invalid lyrics kind");
            JSONArray content = root.getJSONArray("lines");
            if (content.length() == 0 || content.length() > 1000) throw new IllegalArgumentException("Invalid lyrics size");
            List<Line> lines = new ArrayList<>();
            long previous = -1;
            int bytes = 0, segmentCount = 0;
            for (int i = 0; i < content.length(); i++) {
                JSONObject item = content.getJSONObject(i);
                String text = item.getString("text");
                if (text.length() > 2048) throw new IllegalArgumentException("Invalid lyrics line");
                bytes += text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                if (bytes > 128 * 1024) throw new IllegalArgumentException("Invalid lyrics size");
                Long time = null;
                if (!item.isNull("timeMilliseconds")) {
                    Object value = item.get("timeMilliseconds");
                    if (!(value instanceof Long || value instanceof Integer)) throw new IllegalArgumentException("Invalid lyrics time");
                    time = ((Number) value).longValue();
                    if (!synced || time < 0 || time > 24L * 60 * 60 * 1000 || time < previous) {
                        throw new IllegalArgumentException("Invalid lyrics time");
                    }
                    previous = time;
                } else if (previous >= 0) throw new IllegalArgumentException("Invalid lyrics order");
                List<Segment> segments = parseSegments(item.optJSONArray("segments"), time, text,
                        Math.min(256, 4096 - segmentCount));
                segmentCount += segments.size();
                lines.add(new Line(time, text, segments));
            }
            if (synced && previous < 0) throw new IllegalArgumentException("Missing lyrics timestamps");
            return new RemoteLyrics(expectedId, status, source, synced, lines);
        } catch (JSONException exception) {
            throw new IllegalArgumentException("Invalid lyrics response");
        }
    }

    // Word timing is optional in v1. A bad optional field must not discard readable line lyrics.
    private static List<Segment> parseSegments(JSONArray values, Long lineTime, String text, int limit) {
        if (lineTime == null || values == null || values.length() == 0 || values.length() > limit) {
            return Collections.emptyList();
        }
        List<Segment> result = new ArrayList<>(values.length());
        long previousTime = lineTime;
        int previousEnd = 0;
        for (int i = 0; i < values.length(); i++) {
            JSONArray entry = values.optJSONArray(i);
            if (entry == null || entry.length() != 3) return Collections.emptyList();
            long time = exactInteger(entry.opt(0)), start = exactInteger(entry.opt(1)), end = exactInteger(entry.opt(2));
            if (time < previousTime || time > 86_400_000 || start < previousEnd || end <= start
                    || end > text.length() || !textBoundary(text, (int) start) || !textBoundary(text, (int) end)) {
                return Collections.emptyList();
            }
            result.add(new Segment(time, (int) start, (int) end));
            previousTime = time;
            previousEnd = (int) end;
        }
        return result;
    }

    private static boolean textBoundary(String text, int i) {
        return i == 0 || i == text.length() || !Character.isSurrogatePair(text.charAt(i - 1), text.charAt(i));
    }

    private static long exactInteger(Object value) {
        return value instanceof Integer || value instanceof Long ? ((Number) value).longValue() : -1;
    }

    int lineAt(long positionMilliseconds) {
        if (!synced || positionMilliseconds < 0) return -1;
        int low = 0, high = lines.size() - 1, found = -1;
        while (low <= high) {
            int middle = (low + high) >>> 1;
            Long time = lines.get(middle).time;
            if (time == null || time <= positionMilliseconds) {
                if (time != null) found = middle;
                low = middle + 1;
            } else high = middle - 1;
        }
        return found;
    }
}
