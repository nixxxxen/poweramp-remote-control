package dev.powerampremote.phone;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;

/** Original control strokes rendered at the progress supplied by the Compose transition. */
final class ControlGlyphs {
    static final class LyricsToggle extends Glyph {
        private final Path mountain = new Path();

        LyricsToggle() {
            super(Paint.Style.STROKE);
        }

        @Override
        protected void drawGlyph(Canvas canvas, Rect bounds, Paint paint, float progress) {
            float left = bounds.left, top = bounds.top, width = bounds.width(), height = bounds.height();
            paint.setStrokeWidth(Math.max(1f, Math.min(width, height) / 13f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            for (int stroke = 0; stroke < 4; stroke++) {
                canvas.drawLine(x(left, width, LyricsMorphGeometry.coordinate(stroke, 0, progress)),
                        y(top, height, LyricsMorphGeometry.coordinate(stroke, 1, progress)),
                        x(left, width, LyricsMorphGeometry.coordinate(stroke, 2, progress)),
                        y(top, height, LyricsMorphGeometry.coordinate(stroke, 3, progress)), paint);
            }
            if (progress <= 0) return;
            // The image detail grows out of the strokes; neither glyph is an alpha cross-fade.
            paint.setStrokeWidth(paint.getStrokeWidth() * progress);
            mountain.reset();
            mountain.moveTo(x(left, width, lerp(12, 6, progress)), y(top, height, 17));
            mountain.lineTo(x(left, width, lerp(12, 10, progress)), y(top, height, lerp(17, 12, progress)));
            mountain.lineTo(x(left, width, lerp(12, 13, progress)), y(top, height, lerp(17, 15, progress)));
            mountain.lineTo(x(left, width, lerp(12, 15, progress)), y(top, height, lerp(17, 13, progress)));
            mountain.lineTo(x(left, width, lerp(12, 18, progress)), y(top, height, 17));
            canvas.drawPath(mountain, paint);
            canvas.drawCircle(x(left, width, 16), y(top, height, 8),
                    Math.min(width, height) * 1.4f / 24f * progress, paint);
        }
    }

    static final class PlayPause extends Glyph {
        private final Path morphPath = new Path();

        PlayPause() {
            super(Paint.Style.FILL);
        }

        @Override
        protected void drawGlyph(Canvas canvas, Rect bounds, Paint paint, float progress) {
            float left = bounds.left;
            float top = bounds.top;
            float width = bounds.width();
            float height = bounds.height();

            morphPath.reset();
            if (progress <= 0f) {
                morphPath.moveTo(x(left, width, 8f), y(top, height, 5f));
                morphPath.lineTo(x(left, width, 19f), y(top, height, 12f));
                morphPath.lineTo(x(left, width, 8f), y(top, height, 19f));
                morphPath.close();
                canvas.drawPath(morphPath, paint);
                return;
            }

            morphPath.moveTo(x(left, width, lerp(8f, 6f, progress)),
                    y(top, height, lerp(5f, 5f, progress)));
            morphPath.lineTo(x(left, width, lerp(12.7f, 10f, progress)),
                    y(top, height, lerp(8f, 5f, progress)));
            morphPath.lineTo(x(left, width, lerp(12.7f, 10f, progress)),
                    y(top, height, lerp(16f, 19f, progress)));
            morphPath.lineTo(x(left, width, lerp(8f, 6f, progress)),
                    y(top, height, lerp(19f, 19f, progress)));
            morphPath.close();

            morphPath.moveTo(x(left, width, lerp(12.7f, 14f, progress)),
                    y(top, height, lerp(8f, 5f, progress)));
            morphPath.lineTo(x(left, width, lerp(19f, 18f, progress)),
                    y(top, height, lerp(12f, 5f, progress)));
            morphPath.lineTo(x(left, width, lerp(19f, 18f, progress)),
                    y(top, height, lerp(12f, 19f, progress)));
            morphPath.lineTo(x(left, width, lerp(12.7f, 14f, progress)),
                    y(top, height, lerp(16f, 19f, progress)));
            morphPath.close();

            canvas.drawPath(morphPath, paint);
        }
    }

    static final class Shuffle extends Glyph {
        private final Path upperPath = new Path();
        private final Path lowerPath = new Path();

        Shuffle() {
            super(Paint.Style.STROKE);
        }

        @Override
        protected void drawGlyph(Canvas canvas, Rect bounds, Paint paint, float progress) {
            float left = bounds.left;
            float top = bounds.top;
            float width = bounds.width();
            float height = bounds.height();
            paint.setStrokeWidth(Math.max(1f, Math.min(width, height) / 12f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);

            float upperEndY = lerp(7.2f, 16.8f, progress);
            float lowerEndY = lerp(16.8f, 7.2f, progress);
            upperPath.reset();
            upperPath.moveTo(x(left, width, 4.2f), y(top, height, 7.2f));
            upperPath.cubicTo(
                    x(left, width, 8f), y(top, height, 7.2f),
                    x(left, width, 12.4f), y(top, height, upperEndY),
                    x(left, width, 16f), y(top, height, upperEndY)
            );
            addArrowHead(upperPath, left, top, width, height, upperEndY);

            lowerPath.reset();
            lowerPath.moveTo(x(left, width, 4.2f), y(top, height, 16.8f));
            lowerPath.cubicTo(
                    x(left, width, 8f), y(top, height, 16.8f),
                    x(left, width, 12.4f), y(top, height, lowerEndY),
                    x(left, width, 16f), y(top, height, lowerEndY)
            );
            addArrowHead(lowerPath, left, top, width, height, lowerEndY);

            canvas.drawPath(upperPath, paint);
            canvas.drawPath(lowerPath, paint);
        }

        private static void addArrowHead(
                Path path,
                float left,
                float top,
                float width,
                float height,
                float endY
        ) {
            path.moveTo(x(left, width, 16.7f), y(top, height, endY - 2.2f));
            path.lineTo(x(left, width, 19.6f), y(top, height, endY));
            path.lineTo(x(left, width, 16.7f), y(top, height, endY + 2.2f));
        }
    }

    abstract static class Glyph {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final Rect bounds = new Rect();

        Glyph(Paint.Style style) {
            paint.setStyle(style);
        }

        final void draw(Canvas canvas, int width, int height, float progress, int color) {
            bounds.set(0, 0, width, height);
            paint.setColor(color);
            drawGlyph(canvas, bounds, paint, Math.max(0f, Math.min(1f, progress)));
        }

        protected abstract void drawGlyph(Canvas canvas, Rect bounds, Paint paint, float progress);
    }

    private static float x(float left, float width, float viewportX) {
        return left + width * viewportX / 24f;
    }

    private static float y(float top, float height, float viewportY) {
        return top + height * viewportY / 24f;
    }

    private static float lerp(float start, float end, float progress) {
        return start + (end - start) * progress;
    }

    private ControlGlyphs() { }
}
