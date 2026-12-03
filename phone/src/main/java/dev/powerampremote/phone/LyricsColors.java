package dev.powerampremote.phone;

/** Light artwork-hued type; never re-reads artwork or changes the cached dark palette. */
final class LyricsColors {
    static final int NEUTRAL = 0xfff0f2f5;

    static int active(ArtworkPalette palette) {
        if (palette == null || ArtworkPalette.FALLBACK.equals(palette)) return NEUTRAL;
        int color = palette.colorAt(0);
        int r = ArtworkPalette.red(color), g = ArtworkPalette.green(color), b = ArtworkPalette.blue(color);
        int min = Math.min(r, Math.min(g, b)), max = Math.max(r, Math.max(g, b));
        if (max - min < 8) return NEUTRAL;
        // Preserve hue ratios but lift the DARK background family into a luminous pastel.
        // The old 84% gray mix erased almost all of its chroma.
        int span = 88;
        int result = rgb(250 - span + (r - min) * span / (max - min),
                250 - span + (g - min) * span / (max - min),
                250 - span + (b - min) * span / (max - min));
        int background = backgroundEnvelope(palette);
        for (int lift = 1; contrast(result, background) < 4.5 && lift <= 100; lift++) {
            float amount = lift / 100f;
            result = rgb(Math.round(ArtworkPalette.red(result) + (255 - ArtworkPalette.red(result)) * amount),
                    Math.round(ArtworkPalette.green(result) + (255 - ArtworkPalette.green(result)) * amount),
                    Math.round(ArtworkPalette.blue(result) + (255 - ArtworkPalette.blue(result)) * amount));
        }
        return result;
    }

    /** Conservative brightest envelope: gradient + all three blob centers + top contrast veil. */
    static int backgroundEnvelope(ArtworkPalette palette) {
        int r = 8, g = 12, b = 17;
        for (int i = 0; i < palette.colorCount(); i++) {
            r = Math.max(r, ArtworkPalette.red(palette.colorAt(i)));
            g = Math.max(g, ArtworkPalette.green(palette.colorAt(i)));
            b = Math.max(b, ArtworkPalette.blue(palette.colorAt(i)));
        }
        double coverage = 1 - (1 - 132 / 255d) * Math.pow(1 - 106 / 255d, 3);
        return rgb(envelope(8, r, 7, coverage), envelope(12, g, 10, coverage), envelope(17, b, 14, coverage));
    }

    private static int envelope(int base, int maximum, int veil, double coverage) {
        return (int) Math.ceil((base + (maximum - base) * coverage) * (1 - 82 / 255d) + veil * 82 / 255d);
    }

    static double contrast(int first, int second) {
        double a = luminance(first), b = luminance(second);
        return (Math.max(a, b) + .05) / (Math.min(a, b) + .05);
    }

    private static double luminance(int color) {
        return .2126 * linear(ArtworkPalette.red(color)) + .7152 * linear(ArtworkPalette.green(color))
                + .0722 * linear(ArtworkPalette.blue(color));
    }

    private static double linear(int channel) {
        double value = channel / 255d;
        return value <= .04045 ? value / 12.92 : Math.pow((value + .055) / 1.055, 2.4);
    }

    private static int rgb(int r, int g, int b) { return 0xff000000 | r << 16 | g << 8 | b; }
    private LyricsColors() { }
}
