package dev.powerampremote.phone;

/** Four text strokes continuously become the four sides of an artwork frame (24-unit viewport). */
final class LyricsMorphGeometry {
    private static final float[][] TEXT = {{4, 5, 20, 5}, {4, 10, 16, 10}, {4, 15, 20, 15}, {4, 20, 14, 20}};
    private static final float[][] ARTWORK = {{3, 3, 21, 3}, {21, 3, 21, 21}, {21, 21, 3, 21}, {3, 21, 3, 3}};

    static float coordinate(int stroke, int coordinate, float progress) {
        float amount = Math.max(0, Math.min(1, progress));
        return TEXT[stroke][coordinate] + (ARTWORK[stroke][coordinate] - TEXT[stroke][coordinate]) * amount;
    }

    private LyricsMorphGeometry() { }
}
