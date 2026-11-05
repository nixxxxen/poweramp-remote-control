package dev.powerampremote.phone;

import java.util.Objects;

/** API v1 seek uses integral seconds: floor to include the phrase start, then clamp to duration. */
final class LyricsSeekPolicy {
    static Integer seconds(Long milliseconds, Integer durationSeconds, boolean connected,
                           String displayedIdentity, String currentIdentity) {
        if (!connected || displayedIdentity == null || !Objects.equals(displayedIdentity, currentIdentity)
                || milliseconds == null || milliseconds < 0 || milliseconds > 24L * 60 * 60 * 1000
                || durationSeconds == null || durationSeconds <= 0
                || milliseconds > durationSeconds * 1000L) return null;
        return (int) Math.min(milliseconds / 1000L, durationSeconds);
    }
    private LyricsSeekPolicy() { }
}
