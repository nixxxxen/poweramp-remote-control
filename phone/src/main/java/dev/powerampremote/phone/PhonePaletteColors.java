package dev.powerampremote.phone;

/** Color pairs shared by the theme and the actual player backdrop. */
final class PhonePaletteColors {
    static final int BACKGROUND = 0xff111318;
    static final int CARD = 0xff1d2027;
    static final int PANEL = 0xff262a33;
    static final int TEXT = 0xfff0f1f5;
    static final int SECONDARY_TEXT = 0xffb7beca;
    static final int DISABLED_CONTENT = 0xff959daa;
    static final int NEUTRAL_ACCENT = 0xffd5e0e2;
    static final int METADATA_BACKGROUND = 0xff20242c;
    static final int BACKDROP_ENVELOPE = 0xff41434b;

    static int backdropTop(ArtworkPalette palette) {
        return palette == null || ArtworkPalette.FALLBACK.equals(palette) ? 0xff262a32
                : boundBackdrop(mix(BACKGROUND, palette.colorAt(0), .66f));
    }

    static int backdropCenter(ArtworkPalette palette) {
        return palette == null || ArtworkPalette.FALLBACK.equals(palette) ? 0xff1d2027
                : boundBackdrop(mix(BACKGROUND, palette.colorAt(1), .36f));
    }

    static int boundBackdrop(int color) {
        return rgb(
                Math.min(ArtworkPalette.red(color), ArtworkPalette.red(BACKDROP_ENVELOPE)),
                Math.min(ArtworkPalette.green(color), ArtworkPalette.green(BACKDROP_ENVELOPE)),
                Math.min(ArtworkPalette.blue(color), ArtworkPalette.blue(BACKDROP_ENVELOPE))
        );
    }

    static int accent(ArtworkPalette palette) {
        if (palette == null || ArtworkPalette.FALLBACK.equals(palette)) return NEUTRAL_ACCENT;
        int color = palette.colorAt(0);
        int red = ArtworkPalette.red(color);
        int green = ArtworkPalette.green(color);
        int blue = ArtworkPalette.blue(color);
        int min = Math.min(red, Math.min(green, blue));
        int max = Math.max(red, Math.max(green, blue));
        if (max - min < 8) return NEUTRAL_ACCENT;

        // Increase chroma without letting the least favorable backdrop reduce readability.
        int span = 116;
        int candidate = rgb(250 - span + (red - min) * span / (max - min),
                250 - span + (green - min) * span / (max - min),
                250 - span + (blue - min) * span / (max - min));
        return readableOn(candidate, BACKDROP_ENVELOPE);
    }

    static int metadataText(int familyColor) {
        return readableOn(familyColor, METADATA_BACKGROUND);
    }

    private static int readableOn(int color, int background) {
        for (int lift = 0; lift < 100; lift += 2) {
            int candidate = mix(color, 0xffffffff, lift / 100f);
            if (LyricsColors.contrast(candidate, background) >= 4.5) return candidate;
        }
        return 0xffffffff;
    }

    private static int mix(int from, int to, float weight) {
        return rgb(mixChannel(ArtworkPalette.red(from), ArtworkPalette.red(to), weight),
                mixChannel(ArtworkPalette.green(from), ArtworkPalette.green(to), weight),
                mixChannel(ArtworkPalette.blue(from), ArtworkPalette.blue(to), weight));
    }

    private static int mixChannel(int from, int to, float weight) {
        return Math.round(from + (to - from) * weight);
    }

    private static int rgb(int red, int green, int blue) {
        return 0xff000000 | red << 16 | green << 8 | blue;
    }

    private PhonePaletteColors() { }
}
