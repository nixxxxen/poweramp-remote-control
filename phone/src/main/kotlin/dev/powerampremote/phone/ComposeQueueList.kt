package dev.powerampremote.phone

import android.content.Context
import android.database.DataSetObserver
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/** Compose owns virtualization and scrolling. Existing rows keep menus, thumbnail gates and gestures. */
class ComposeQueueList @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null,
) : AbstractComposeView(context, attrs) {
    private data class Snapshot(val adapter: BaseAdapter?, val count: Int, val revision: Long)
    private data class Scroll(val index: Int, val offset: Int)
    private var snapshot by mutableStateOf(Snapshot(null, 0, 0))
    private var pendingScroll by mutableStateOf<Scroll?>(null)
    private var scrollState: LazyListState? = null
    private var onNearEnd = Runnable {}
    private val observer = object : DataSetObserver() {
        override fun onChanged() {
            snapshot = Snapshot(snapshot.adapter, snapshot.adapter?.count ?: 0, snapshot.revision + 1)
        }
        override fun onInvalidated() = onChanged()
    }

    init { setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed) }

    fun initialize(adapter: BaseAdapter, nearEnd: Runnable) {
        releaseAdapter()
        onNearEnd = nearEnd
        adapter.registerDataSetObserver(observer)
        snapshot = Snapshot(adapter, adapter.count, snapshot.revision + 1)
    }

    fun releaseAdapter() {
        snapshot.adapter?.unregisterDataSetObserver(observer)
        snapshot = Snapshot(null, 0, snapshot.revision + 1)
        onNearEnd = Runnable {}
    }

    fun restoreScroll(index: Int, topOffset: Int) {
        val target = Scroll(index.coerceAtLeast(0), (-topOffset).coerceAtLeast(0))
        pendingScroll = target
        if (snapshot.count > 0) scrollState?.requestScrollToItem(
            target.index.coerceAtMost(snapshot.count - 1), target.offset)
    }

    fun firstVisibleOrMissing(): Int =
        scrollState?.takeIf { it.layoutInfo.visibleItemsInfo.isNotEmpty() }?.firstVisibleItemIndex ?: -1

    fun topOffset(): Int = -(scrollState?.firstVisibleItemScrollOffset ?: 0)

    @Composable
    override fun Content() {
        val data = snapshot
        val adapter = data.adapter ?: return
        val state = rememberLazyListState()
        SideEffect { scrollState = state }
        val request = pendingScroll
        LaunchedEffect(state, request, data.count) {
            if (request != null && data.count > 0) {
                state.scrollToItem(request.index.coerceAtMost(data.count - 1), request.offset)
                if (pendingScroll == request) pendingScroll = null
            }
        }
        LaunchedEffect(state) {
            snapshotFlow {
                val layout = state.layoutInfo
                val count = layout.totalItemsCount
                val last = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
                if (count > 0 && last >= 0 && last >= count - 2) count else 0
            }.collect { if (it > 0) onNearEnd.run() }
        }
        LazyColumn(
            Modifier.fillMaxSize(), state = state,
            contentPadding = PaddingValues(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(data.count, key = { index ->
                val row = adapter.getItem(index) as? LibraryItem
                row?.entryId?.let { "entry:$it" } ?: "row:$index"
            }) { index ->
                QueueRow(adapter, index, data.revision)
            }
        }
    }

    @Composable
    private fun QueueRow(adapter: BaseAdapter, index: Int, revision: Long) {
        AndroidView(
            factory = { FrameLayout(it) },
            modifier = Modifier.fillMaxWidth(),
            onReset = { it.clearFocus() },
            onRelease = { it.removeAllViews() },
            update = { frame ->
                // Read the revision in the update scope, so a dataset refresh rebinds visible rows.
                if (revision >= 0 && index < adapter.count) {
                    val old: View? = frame.getChildAt(0)
                    val row = adapter.getView(index, old, frame)
                    if (row !== old) {
                        frame.removeAllViews()
                        frame.addView(row, FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                    }
                } else frame.removeAllViews()
            },
        )
    }
}
