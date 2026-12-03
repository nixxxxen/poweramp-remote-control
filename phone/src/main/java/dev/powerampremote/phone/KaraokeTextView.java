package dev.powerampremote.phone;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.widget.TextView;

/** Repaints a clipped copy of the active text, without relayout or a second animation clock. */
final class KaraokeTextView extends TextView {
    private static final int MUTE = 0xffa7adb6;
    private final Path clip = new Path(), part = new Path(), extent = new Path();
    private final RectF rect = new RectF();
    private RemoteLyrics.Line line;
    private boolean karaoke;
    private int accent, index = -1;
    private float progress;

    KaraokeTextView(Context context) { super(context); }

    void bind(RemoteLyrics.Line value) {
        line = value;
        index = -1;
        progress = 0f;
        karaoke = false;
        if (value.backing.isEmpty()) {
            setText(value.text);
            return;
        }
        SpannableString display = new SpannableString(value.text + "\n" + value.backing);
        int start = value.text.length() + 1;
        display.setSpan(new RelativeSizeSpan(.68f), start, display.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        display.setSpan(new ForegroundColorSpan(MUTE), start, display.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        setText(display);
    }

    boolean matches(RemoteLyrics.Line value) { return line == value; }

    void karaoke(boolean active, int activeColor, int segment, float fraction) {
        if (karaoke == active && accent == activeColor && index == segment && progress == fraction) return;
        karaoke = active;
        accent = activeColor;
        index = segment;
        progress = fraction;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        Layout layout = getLayout();
        if (!karaoke || index < 0 || layout == null) return;
        RemoteLyrics.Segment segment = line.segments.get(index);
        clip.rewind();
        int completed = progress >= 1f ? segment.end : segment.start;
        if (completed > 0) layout.getSelectionPath(0, completed, clip);
        if (progress > 0f && progress < 1f) appendPartial(layout, segment);
        if (clip.isEmpty()) return;
        int save = canvas.save();
        int baseColor = layout.getPaint().getColor();
        try {
            canvas.translate(getTotalPaddingLeft(), getTotalPaddingTop());
            canvas.clipPath(clip);
            layout.getPaint().setColor(accent);
            layout.draw(canvas);
        } finally {
            layout.getPaint().setColor(baseColor);
            canvas.restoreToCount(save);
        }
    }

    private void appendPartial(Layout layout, RemoteLyrics.Segment segment) {
        int first = layout.getLineForOffset(segment.start);
        int last = layout.getLineForOffset(segment.end - 1);
        float total = 0f;
        for (int visual = first; visual <= last; visual++) {
            selectionSlice(layout, segment, visual);
            total += Math.max(0f, rect.width());
        }
        float remaining = total * progress;
        for (int visual = first; visual <= last && remaining > 0f; visual++) {
            int from = selectionSlice(layout, segment, visual);
            float width = Math.max(0f, rect.width());
            if (width <= 0f || rect.height() <= 0f) continue;
            float take = Math.min(width, remaining);
            remaining -= take;
            if (layout.isRtlCharAt(from)) rect.left = rect.right - take;
            else rect.right = rect.left + take;
            extent.rewind();
            extent.addRect(rect, Path.Direction.CW);
            part.op(extent, Path.Op.INTERSECT);
            clip.addPath(part);
        }
    }

    private int selectionSlice(Layout layout, RemoteLyrics.Segment segment, int visual) {
        int from = Math.max(segment.start, layout.getLineStart(visual));
        int to = Math.min(segment.end, layout.getLineEnd(visual));
        part.rewind();
        if (from >= to) { rect.setEmpty(); return from; }
        layout.getSelectionPath(from, to, part);
        part.computeBounds(rect, true);
        float left = Math.max(rect.left, layout.getLineLeft(visual));
        float right = Math.min(rect.right, layout.getLineRight(visual));
        if (right <= left) rect.setEmpty();
        else rect.set(left, layout.getLineTop(visual), right, layout.getLineBottom(visual));
        return from;
    }
}
