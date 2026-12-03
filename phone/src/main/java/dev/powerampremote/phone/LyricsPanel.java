package dev.powerampremote.phone;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.util.AttributeSet;
import android.text.Spannable;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ListView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Transparent lyrics presentation; the service owns loading, caching and playback time. */
public final class LyricsPanel extends FrameLayout {
    interface LineAction { void seek(String identity, Long milliseconds); }
    private final TextView message;
    private final TextView unsynchronizedNotice;
    private final ListView list;
    private final Button followButton;
    private final Button retryButton;
    private final LinesAdapter adapter = new LinesAdapter();
    private RemoteLyrics lyrics;
    private String identity;
    private int currentLine = -1;
    private int currentSegment = -1;
    private int activeColor = LyricsColors.active(null);
    private boolean following = true;
    private boolean seekEnabled;
    private long position = -1;
    private LineAction lineAction;

    public LyricsPanel(Context context, AttributeSet attributes) {
        super(context, attributes);
        setClickable(true);
        list = new ListView(context);
        list.setDivider(null);
        list.setVerticalScrollBarEnabled(false);
        list.setHorizontalScrollBarEnabled(false);
        list.setFastScrollEnabled(false);
        list.setFastScrollAlwaysVisible(false);
        list.setCacheColorHint(Color.TRANSPARENT);
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setClipToPadding(false);
        list.setPadding(0, dp(16), 0, dp(18));
        list.setAdapter(adapter);
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        addView(column, new LayoutParams(-1, -1));
        column.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        FrameLayout footer = new FrameLayout(context);
        footer.setMinimumHeight(dp(48));
        column.addView(footer, new LinearLayout.LayoutParams(-1, -2));
        unsynchronizedNotice = new TextView(context);
        unsynchronizedNotice.setText(R.string.lyrics_unsynchronized);
        unsynchronizedNotice.setTextSize(12);
        unsynchronizedNotice.setTextColor(context.getColor(R.color.text_secondary));
        unsynchronizedNotice.setGravity(Gravity.CENTER);
        unsynchronizedNotice.setPadding(dp(12), dp(4), dp(12), dp(4));
        unsynchronizedNotice.setMinHeight(dp(48));
        footer.addView(unsynchronizedNotice, new LayoutParams(-1, -2, Gravity.CENTER));
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView view, int state) {
                if (state == SCROLL_STATE_TOUCH_SCROLL && lyrics != null) {
                    following = false;
                    followButton.setVisibility(lyrics.synced ? VISIBLE : INVISIBLE);
                }
            }
            @Override public void onScroll(AbsListView view, int first, int count, int total) { }
        });
        list.setOnItemClickListener((parent, row, index, id) -> {
            RemoteLyrics value = lyrics;
            String displayed = identity;
            if (seekEnabled && value != null && index >= 0 && index < value.lines.size()
                    && value.lines.get(index).time != null && lineAction != null) {
                lineAction.seek(displayed, value.lines.get(index).time);
            }
        });
        message = new TextView(context);
        message.setTextSize(17);
        message.setTextColor(context.getColor(R.color.text_secondary));
        message.setGravity(Gravity.CENTER);
        message.setPadding(dp(20), dp(48), dp(20), dp(48));
        addView(message, new LayoutParams(-1, -1));
        followButton = button(R.string.lyrics_current_line);
        followButton.setContentDescription(context.getString(R.string.lyrics_follow_description));
        footer.addView(followButton, new LayoutParams(-2, dp(48), Gravity.CENTER));
        followButton.setOnClickListener(view -> {
            following = true;
            followButton.setVisibility(INVISIBLE);
            scrollToCurrent();
        });
        retryButton = button(R.string.library_retry);
        footer.addView(retryButton, new LayoutParams(-2, dp(48), Gravity.CENTER));
        showStatus("waiting_for_service");
    }

    private Button button(int label) {
        Button button = new Button(getContext());
        button.setText(label); button.setMinHeight(dp(48)); button.setAllCaps(false);
        button.setTextSize(12); return button;
    }

    void setRetryAction(Runnable action) { retryButton.setOnClickListener(view -> action.run()); }
    void setLineAction(LineAction action) { lineAction = action; }
    void setSeekEnabled(boolean value) {
        if (seekEnabled == value) return;
        seekEnabled = value; restyle(false);
    }
    void setPalette(ArtworkPalette palette) { activeColor = LyricsColors.active(palette); restyle(false); }
    void onHostStop() { list.smoothScrollBy(0,0); restyle(false); }

    Bundle readingState(String identity) {
        if (lyrics == null || identity == null) return null;
        Bundle saved = new Bundle();
        saved.putString("identity", identity); saved.putBoolean("follow", following);
        saved.putInt("first", list.getFirstVisiblePosition());
        saved.putInt("top", list.getChildCount() == 0 ? 0 : list.getChildAt(0).getTop() - list.getPaddingTop());
        return saved;
    }

    void restoreReading(Bundle saved, String identity) {
        if (saved == null || lyrics == null || !java.util.Objects.equals(identity, saved.getString("identity"))) return;
        following = saved.getBoolean("follow", true);
        followButton.setVisibility(!following && lyrics.synced ? VISIBLE : INVISIBLE);
        RemoteLyrics restored = lyrics;
        if (!following || !restored.synced) list.post(() -> {
            if (lyrics == restored && (!following || !restored.synced)) list.setSelectionFromTop(
                    Math.max(0, Math.min(saved.getInt("first"), restored.lines.size() - 1)), saved.getInt("top"));
        });
        else list.post(() -> { if (lyrics == restored && following) scrollToCurrent(); });
    }

    void showStatus(String status) {
        lyrics = null; identity = null; currentLine = -1; currentSegment = -1;
        unsynchronizedNotice.setVisibility(GONE);
        adapter.notifyDataSetChanged();
        message.setText("waiting_for_service".equals(status) ? "" : getContext().getString(statusText(status)));
        message.setVisibility(VISIBLE); list.setVisibility(GONE); followButton.setVisibility(INVISIBLE);
        retryButton.setVisibility("loading".equals(status) || "no_track".equals(status)
                || "disconnected".equals(status) || "waiting_for_service".equals(status) ? GONE : VISIBLE);
    }

    void show(RemoteLyrics value, String displayedIdentity) {
        if (lyrics == value && java.util.Objects.equals(identity, displayedIdentity)) return;
        if (!"ready".equals(value.status)) { showStatus(value.status); return; }
        lyrics = value; identity = displayedIdentity; following = true; currentLine = -1; currentSegment = -1;
        unsynchronizedNotice.setVisibility(LyricsPresentationPolicy.showUnsynchronizedNotice(value) ? VISIBLE : GONE);
        message.setVisibility(GONE); list.setVisibility(VISIBLE);
        followButton.setVisibility(INVISIBLE); retryButton.setVisibility(GONE);
        adapter.notifyDataSetChanged(); list.setSelection(0);
        list.post(() -> { if (lyrics == value) position(position); });
    }

    void position(long milliseconds) {
        position = milliseconds;
        if (lyrics == null) return;
        int next = lyrics.lineAt(milliseconds);
        int segment = next < 0 ? -1 : lyrics.lines.get(next).segmentAt(milliseconds);
        if (next == currentLine) {
            if (segment != currentSegment) {
                currentSegment = segment;
                View row = list.getChildAt(next - list.getFirstVisiblePosition());
                if (row instanceof TextView text) updateWordColors(text, next);
            }
            return;
        }
        currentLine = next;
        currentSegment = segment;
        restyle(true);
        if (following) scrollToCurrent();
    }

    private void scrollToCurrent() {
        if (currentLine < 0) return;
        int top = Math.max(dp(8), list.getHeight() / 4);
        View active = list.getChildAt(currentLine - list.getFirstVisiblePosition());
        if (active != null && active.getHeight() > list.getHeight() - top) top = dp(4);
        top -= list.getPaddingTop();
        if (ArtworkTransitionFrameLayout.animationsEnabled()) list.smoothScrollToPositionFromTop(currentLine, top, 320);
        else list.setSelectionFromTop(currentLine, top);
    }

    private void restyle(boolean animate) {
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            if (child instanceof TextView) style((TextView) child, list.getFirstVisiblePosition() + i, animate);
        }
    }

    private void style(TextView view, int index, boolean animate) {
        view.animate().cancel();
        boolean timed = lyrics != null && lyrics.synced;
        boolean active = timed && index == currentLine;
        boolean past = timed && currentLine >= 0 && index < currentLine;
        view.setTextColor(active ? activeColor : timed ? past ? 0xff90969f : 0xffa7adb6 : 0xffc8cbd0);
        updateWordColors(view, index);
        view.setSelected(active); view.setActivated(active);
        boolean actionable = seekEnabled && lyrics != null && index >= 0
                && index < lyrics.lines.size() && lyrics.lines.get(index).time != null;
        view.setEnabled(true);
        view.setContentDescription(view.getText() + (actionable
                ? ". " + getContext().getString(R.string.lyrics_seek_description) : ""));
        float scale = timed && !active ? .76f : 1f;
        float alpha = past ? .80f : 1f;
        if (animate && ArtworkTransitionFrameLayout.animationsEnabled()) {
            view.animate().scaleX(scale).scaleY(scale).alpha(alpha).setDuration(260);
        } else { view.setScaleX(scale); view.setScaleY(scale); view.setAlpha(alpha); }
    }

    private void updateWordColors(TextView view, int index) {
        if (lyrics == null || index < 0 || index >= lyrics.lines.size()) return;
        RemoteLyrics.Line line = lyrics.lines.get(index);
        if (!TextUtils.equals(view.getText(), line.text)) return;
        if (index != currentLine || line.segments.isEmpty()) {
            if (view.getText() instanceof Spannable) view.setText(line.text);
            return;
        }
        if (!(view.getText() instanceof Spannable)) view.setText(line.text, TextView.BufferType.SPANNABLE);
        Spannable display = (Spannable) view.getText();
        for (ForegroundColorSpan span : display.getSpans(0, display.length(), ForegroundColorSpan.class)) {
            display.removeSpan(span);
        }
        int start = currentSegment < 0 ? 0 : line.segments.get(currentSegment).end;
        if (start < line.text.length()) {
            display.setSpan(new ForegroundColorSpan(0xffa7adb6), start, line.text.length(),
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private int statusText(String status) {
        switch (status) {
            case "loading": return R.string.lyrics_loading;
            case "not_found": return R.string.lyrics_not_found;
            case "no_track": return R.string.lyrics_no_track;
            case "access_required": return R.string.lyrics_access_required;
            case "encoding_required": return R.string.lyrics_encoding_required;
            case "unsupported": return R.string.lyrics_unsupported;
            case "server_unsupported": return R.string.lyrics_server_unsupported;
            case "disconnected": return R.string.lyrics_disconnected;
            case "auth_required": return R.string.status_auth_required;
            case "too_large": return R.string.lyrics_too_large;
            case "provider_unavailable": return R.string.lyrics_provider_unavailable;
            default: return R.string.lyrics_read_error;
        }
    }

    private final class LinesAdapter extends BaseAdapter {
        @Override public int getCount() { return lyrics == null ? 0 : lyrics.lines.size(); }
        @Override public RemoteLyrics.Line getItem(int position) { return lyrics.lines.get(position); }
        @Override public long getItemId(int position) { return position; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int position) { return seekEnabled && getItem(position).time != null; }
        @Override public View getView(int position, View recycled, ViewGroup parent) {
            TextView row = recycled instanceof TextView ? (TextView) recycled : new TextView(getContext());
            row.setText(getItem(position).text);
            row.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            row.setTextSize(lyrics.synced ? Math.max(24, Math.min(32, getResources().getConfiguration().screenWidthDp / 12f)) : 22);
            row.setPadding(dp(14), dp(12), dp(14), dp(16));
            row.setGravity(Gravity.CENTER); row.setMinHeight(dp(48));
            row.setSingleLine(false); row.setMaxLines(Integer.MAX_VALUE); row.setEllipsize(null);
            row.setOnClickListener(null); row.setOnLongClickListener(null);
            row.setClickable(false); row.setLongClickable(false); row.setFocusable(false);
            style(row, position, false); return row;
        }
    }
}
