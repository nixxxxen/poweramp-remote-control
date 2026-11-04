package dev.powerampremote.phone;

import java.util.Objects;

/** A response belongs to one Server, underlying track, occurrence, and visible request generation. */
final class LyricsRequestGate {
    private String server;
    private String occurrence;
    private long realId;
    private long generation;

    boolean select(String server, String occurrence, long realId) {
        if (Objects.equals(this.server, server) && Objects.equals(this.occurrence, occurrence)
                && this.realId == realId) return false;
        this.server = server;
        this.occurrence = occurrence;
        this.realId = realId;
        invalidate();
        return true;
    }

    long begin() { return ++generation; }
    void invalidate() { generation++; }
    boolean accepts(long request, long responseId) { return request == generation && responseId == realId; }
}
