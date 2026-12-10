package dev.powerampremote.phone;

import org.junit.Test;

import static org.junit.Assert.*;

public final class PhonePaletteColorsTest {
    @Test public void primaryTextAndArtAccentsStayReadableOnTheActualGradientAndSurfaces() {
        int[] samples = {0xff000000, 0xff060705, 0xff777777, 0xffeeeeee, 0xffffffff,
                0xffff0d25, 0xff3407f4, 0xff00ff40, 0xffff7510, 0xff27cadd, 0xfffa12de};
        for (int color : samples) {
            for (int other : samples) {
                ArtworkPalette art = new ArtworkPalette(2, color, other, other);
                int accent = PhonePaletteColors.accent(art);
                for (int surface : new int[]{PhonePaletteColors.BACKGROUND, PhonePaletteColors.CARD,
                        PhonePaletteColors.PANEL, PhonePaletteColors.backdropTop(art),
                        PhonePaletteColors.backdropCenter(art), PhonePaletteColors.BACKDROP_ENVELOPE}) {
                    assertTrue(LyricsColors.contrast(PhonePaletteColors.TEXT, surface) >= 4.5);
                    assertTrue(LyricsColors.contrast(PhonePaletteColors.SECONDARY_TEXT, surface) >= 4.5);
                    assertTrue(LyricsColors.contrast(accent, surface) >= 4.5);
                }
                assertTrue(LyricsColors.contrast(PhonePaletteColors.BACKGROUND, accent) >= 4.5);
            }
        }
        assertEquals(PhonePaletteColors.BACKDROP_ENVELOPE, PhonePaletteColors.boundBackdrop(0xffffffff));
    }

    @Test public void noArtworkAndMonochromeHaveReadableNeutralContentRoles() {
        int fallback = PhonePaletteColors.NEUTRAL_ACCENT;
        assertEquals(fallback, PhonePaletteColors.accent(null));
        assertEquals(fallback, PhonePaletteColors.accent(ArtworkPalette.FALLBACK));
        assertEquals(fallback, PhonePaletteColors.accent(new ArtworkPalette(2, 0xff777777, 0xffbbbbbb, 0)));
        assertNotEquals(fallback, PhonePaletteColors.accent(new ArtworkPalette(2, 0xff4b1924, 0xff211111, 0)));
        assertTrue(LyricsColors.contrast(PhonePaletteColors.DISABLED_CONTENT, PhonePaletteColors.BACKDROP_ENVELOPE) >= 3);
        assertTrue(LyricsColors.contrast(PhonePaletteColors.metadataText(0xff747382),
                PhonePaletteColors.METADATA_BACKGROUND) >= 4.5);
    }
}
