package dev.powerampremote.phone;

/** A missing current line before the first timestamp does not make timed lyrics plain. */
final class LyricsPresentationPolicy {
    static boolean showUnsynchronizedNotice(RemoteLyrics lyrics) {
        return lyrics != null && "ready".equals(lyrics.status) && !lyrics.synced && !lyrics.lines.isEmpty();
    }

    private LyricsPresentationPolicy() { }
}
