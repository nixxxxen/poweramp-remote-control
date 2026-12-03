package dev.powerampremote.phone;

/** Three separable box passes on a tiny presentation snapshot; no native/GPU/OEM blur dependency. */
final class QueueBackdropBlur {
    static final int MAX_EDGE = 320;
    private static final int RADIUS = 10;

    static void blur(int[] pixels, int width, int height) {
        if (width <= 0 || height <= 0 || width > MAX_EDGE || height > MAX_EDGE
                || pixels.length != width * height) throw new IllegalArgumentException("Invalid backdrop size");
        int[] temporary = new int[pixels.length];
        for (int pass = 0; pass < 3; pass++) {
            if (Thread.currentThread().isInterrupted()) return;
            horizontal(pixels, temporary, width, height);
            horizontal(temporary, pixels, height, width);
        }
    }

    /** Write transposed, so the same bounded sliding window implements the vertical pass too. */
    private static void horizontal(int[] input, int[] output, int width, int height) {
        int divisor = RADIUS * 2 + 1;
        for (int y = 0; y < height; y++) {
            if (Thread.currentThread().isInterrupted()) return;
            int red = 0, green = 0, blue = 0;
            for (int dx = -RADIUS; dx <= RADIUS; dx++) {
                int color = input[y * width + Math.max(0, Math.min(width - 1, dx))];
                red += (color >> 16) & 255; green += (color >> 8) & 255; blue += color & 255;
            }
            for (int x = 0; x < width; x++) {
                output[x * height + y] = 0xff000000 | (red / divisor) << 16 | (green / divisor) << 8 | blue / divisor;
                int remove = input[y * width + Math.max(0, x - RADIUS)];
                int add = input[y * width + Math.min(width - 1, x + RADIUS + 1)];
                red += ((add >> 16) & 255) - ((remove >> 16) & 255);
                green += ((add >> 8) & 255) - ((remove >> 8) & 255);
                blue += (add & 255) - (remove & 255);
            }
        }
    }

    private QueueBackdropBlur() { }
}
