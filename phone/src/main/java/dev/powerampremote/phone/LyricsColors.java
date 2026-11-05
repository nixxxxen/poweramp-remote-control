package dev.powerampremote.phone;

/** Reuses the cached artwork family, mixed toward a light neutral for muted readable type. */
final class LyricsColors {
    static int active(ArtworkPalette palette) {
        if (palette == null) return 0xffc8cbd0;
        int color = palette.colorAt(0);
        return 0xff000000 | (mix(ArtworkPalette.red(color)) << 16)
                | (mix(ArtworkPalette.green(color)) << 8) | mix(ArtworkPalette.blue(color));
    }
    private static int mix(int value) { return Math.round(205 * .84f + value * .16f); }
    private LyricsColors() { }
}
