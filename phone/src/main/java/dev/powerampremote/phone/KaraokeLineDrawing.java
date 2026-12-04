package dev.powerampremote.phone;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;

import java.util.ArrayList;
import java.util.List;

/** Text layout and selection-path painting for one Compose lyric row. */
final class KaraokeLineDrawing {
    private static final Typeface TYPEFACE = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final StaticLayout layout;
    private final Path elapsed = new Path();
    private final Path clip = new Path();
    private final Path partial = new Path();
    private final Path extent = new Path();
    private final List<Slice> slices = new ArrayList<>();
    private RemoteLyrics.Segment measuredSegment;
    private float segmentWidth;

    private record Slice(Path path, RectF bounds, boolean rtl) { }

    KaraokeLineDrawing(String text, int width, float textSize, boolean rtl) {
        paint.setTypeface(TYPEFACE);
        paint.setTextSize(textSize);
        layout = StaticLayout.Builder.obtain(text, 0, text.length(), paint, Math.max(1, width))
                .setTextDirection(rtl ? TextDirectionHeuristics.FIRSTSTRONG_RTL
                        : TextDirectionHeuristics.FIRSTSTRONG_LTR)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                .build();
    }

    int height() {
        return layout.getHeight();
    }

    void draw(Canvas canvas, int baseColor, int activeColor, RemoteLyrics.Segment segment,
              float fraction) {
        paint.setColor(baseColor);
        layout.draw(canvas);
        if (segment == null) return;
        if (measuredSegment != segment) measureSegment(segment);

        clip.rewind();
        clip.addPath(elapsed);
        float remaining = segmentWidth * fraction;
        for (Slice slice : slices) {
            if (remaining <= 0f) break;
            RectF rect = slice.bounds();
            float take = Math.min(rect.width(), remaining);
            remaining -= take;
            if (take >= rect.width()) {
                clip.addPath(slice.path());
            } else {
                extent.rewind();
                extent.addRect(slice.rtl() ? rect.right - take : rect.left, rect.top,
                        slice.rtl() ? rect.right : rect.left + take, rect.bottom, Path.Direction.CW);
                partial.op(slice.path(), extent, Path.Op.INTERSECT);
                clip.addPath(partial);
            }
        }
        if (clip.isEmpty()) return;
        int previous = canvas.save();
        canvas.clipPath(clip);
        paint.setColor(activeColor);
        layout.draw(canvas);
        canvas.restoreToCount(previous);
    }

    private void measureSegment(RemoteLyrics.Segment segment) {
        measuredSegment = segment;
        elapsed.rewind();
        if (segment.start > 0) layout.getSelectionPath(0, segment.start, elapsed);
        slices.clear();
        segmentWidth = 0f;
        int first = layout.getLineForOffset(segment.start);
        int last = layout.getLineForOffset(segment.end - 1);
        for (int line = first; line <= last; line++) {
            int from = Math.max(segment.start, layout.getLineStart(line));
            int to = Math.min(segment.end, layout.getLineEnd(line));
            if (from >= to) continue;
            Path path = new Path();
            layout.getSelectionPath(from, to, path);
            RectF bounds = new RectF();
            path.computeBounds(bounds, true);
            bounds.left = Math.max(bounds.left, layout.getLineLeft(line));
            bounds.right = Math.min(bounds.right, layout.getLineRight(line));
            if (bounds.width() <= 0f) continue;
            bounds.top = layout.getLineTop(line);
            bounds.bottom = layout.getLineBottom(line);
            segmentWidth += bounds.width();
            slices.add(new Slice(path, bounds, layout.isRtlCharAt(from)));
        }
    }
}
