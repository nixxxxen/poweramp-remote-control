package dev.powerampremote.phone;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Bounded text and timing contract; no filesystem location is consumed by Phone. */
final class RemoteLyrics {
    static final class Line {
        final Long time;
        final String text;
        Line(Long time, String text) { this.time = time; this.text = text; }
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
            int bytes = 0;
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
                lines.add(new Line(time, text));
            }
            if (synced && previous < 0) throw new IllegalArgumentException("Missing lyrics timestamps");
            return new RemoteLyrics(expectedId, status, source, synced, lines);
        } catch (JSONException exception) {
            throw new IllegalArgumentException("Invalid lyrics response");
        }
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
