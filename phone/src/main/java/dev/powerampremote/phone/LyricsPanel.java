package dev.powerampremote.phone;

import android.content.Context;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ListView;
import android.widget.TextView;

/** Artwork-area presentation only. Position and fetching remain owned by the existing runtime. */
public final class LyricsPanel extends FrameLayout {
    private final TextView caption;
    private final TextView message;
    private final ListView list;
    private final Button followButton;
    private final Button retryButton;
    private final LinesAdapter adapter = new LinesAdapter();
    private RemoteLyrics lyrics;
    private int currentLine = -1;
    private boolean following = true;
    private long position = -1;

    public LyricsPanel(Context context, AttributeSet attributes) {
        super(context, attributes);
        setBackgroundColor(context.getColor(R.color.surface));
        setClickable(true);
        caption = text(11);
        caption.setPadding(dp(14), dp(8), dp(56), 0);
        addView(caption, new LayoutParams(-1, dp(40), Gravity.TOP));
        list = new ListView(context);
        list.setDivider(null);
        list.setClipToPadding(false);
        list.setPadding(0, dp(8), 0, dp(24));
        list.setAdapter(adapter);
        LayoutParams content = new LayoutParams(-1, -1);
        content.topMargin = dp(40);
        content.bottomMargin = dp(48);
        addView(list, content);
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView view, int state) {
                if (state == SCROLL_STATE_TOUCH_SCROLL && lyrics != null) {
                    following = false;
                    followButton.setVisibility(lyrics.synced ? VISIBLE : INVISIBLE);
                }
            }
            @Override public void onScroll(AbsListView view, int first, int count, int total) { }
        });
        message = text(15);
        message.setGravity(Gravity.CENTER);
        message.setPadding(dp(20), dp(42), dp(20), dp(48));
        addView(message, new LayoutParams(-1, -1));
        followButton = new Button(context);
        followButton.setText(R.string.lyrics_current_line);
        followButton.setContentDescription(context.getString(R.string.lyrics_follow_description));
        followButton.setMinHeight(dp(48));
        followButton.setTextSize(12);
        followButton.setAllCaps(false);
        addView(followButton, new LayoutParams(-2, dp(48), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        followButton.setOnClickListener(view -> {
            following = true;
            followButton.setVisibility(INVISIBLE);
            scrollToCurrent();
        });
        retryButton = new Button(context);
        retryButton.setText(R.string.library_retry);
        retryButton.setMinHeight(dp(48));
        retryButton.setAllCaps(false);
        addView(retryButton, new LayoutParams(-2, dp(48), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        showStatus("loading");
    }

    void setRetryAction(Runnable action) { retryButton.setOnClickListener(view -> action.run()); }

    Bundle readingState(String identity) {
        if (lyrics == null || identity == null) return null;
        Bundle saved = new Bundle();
        saved.putString("identity", identity);
        saved.putBoolean("follow", following);
        saved.putInt("first", list.getFirstVisiblePosition());
        saved.putInt("top", list.getChildCount() == 0 ? 0 : list.getChildAt(0).getTop());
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
    }

    void showStatus(String status) {
        lyrics = null;
        currentLine = -1;
        adapter.notifyDataSetChanged();
        caption.setText("");
        message.setText(statusText(status));
        message.setVisibility(VISIBLE);
        list.setVisibility(GONE);
        followButton.setVisibility(INVISIBLE);
        retryButton.setVisibility("loading".equals(status) || "no_track".equals(status)
                || "disconnected".equals(status) ? GONE : VISIBLE);
    }

    void show(RemoteLyrics value) {
        if (!"ready".equals(value.status)) { showStatus(value.status); return; }
        lyrics = value;
        following = true;
        currentLine = -1;
        caption.setText(getContext().getString(value.synced ? R.string.lyrics_synced_caption
                        : R.string.lyrics_plain_caption,
                getContext().getString("sidecar_lrc".equals(value.source)
                        ? R.string.lyrics_source_lrc : R.string.lyrics_source_flac)));
        message.setVisibility(GONE);
        list.setVisibility(VISIBLE);
        followButton.setVisibility(INVISIBLE);
        retryButton.setVisibility(GONE);
        adapter.notifyDataSetChanged();
        list.setSelection(0);
        list.post(() -> position(position));
    }

    void position(long milliseconds) {
        position = milliseconds;
        if (lyrics == null) return;
        int next = lyrics.lineAt(milliseconds);
        if (next == currentLine) return;
        int previous = currentLine;
        currentLine = next;
        styleVisible(previous);
        styleVisible(next);
        if (following) scrollToCurrent();
    }

    private void scrollToCurrent() {
        if (currentLine < 0) return;
        int top = Math.max(0, list.getHeight() / 3);
        if (ArtworkTransitionFrameLayout.animationsEnabled()) {
            list.smoothScrollToPositionFromTop(currentLine, top, 220);
        } else list.setSelectionFromTop(currentLine, top);
    }

    private void styleVisible(int index) {
        View child = list.getChildAt(index - list.getFirstVisiblePosition());
        if (child instanceof TextView && index >= 0) style((TextView) child, index, true);
    }

    private void style(TextView view, int index, boolean animate) {
        view.animate().cancel();
        boolean active = index == currentLine;
        view.setTextColor(getContext().getColor(active ? R.color.accent : R.color.text_primary));
        view.setSelected(active);
        float alpha = lyrics != null && lyrics.synced && !active ? .65f : 1f;
        if (animate && ArtworkTransitionFrameLayout.animationsEnabled()) view.animate().alpha(alpha).setDuration(160);
        else view.setAlpha(alpha);
    }

    private TextView text(int size) {
        TextView view = new TextView(getContext());
        view.setTextSize(size);
        view.setTextColor(getContext().getColor(R.color.text_secondary));
        return view;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private int statusText(String status) {
        switch (status) {
            case "loading": return R.string.lyrics_loading;
            case "not_found": return R.string.lyrics_not_found;
            case "no_track": return R.string.lyrics_no_track;
            case "access_required": return R.string.lyrics_access_required;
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
        @Override public boolean isEnabled(int position) { return false; }
        @Override public View getView(int position, View recycled, ViewGroup parent) {
            TextView row = recycled instanceof TextView ? (TextView) recycled : text(17);
            row.setText(getItem(position).text);
            row.setPadding(dp(18), dp(9), dp(18), dp(9));
            row.setGravity(Gravity.CENTER);
            row.setMinHeight(dp(40));
            style(row, position, false);
            return row;
        }
    }
}
