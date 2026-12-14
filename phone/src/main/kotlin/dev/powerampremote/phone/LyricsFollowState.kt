package dev.powerampremote.phone

import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal class LyricsFollowState(initiallyFollowing: Boolean) {
    var following by mutableStateOf(initiallyFollowing)
        private set
    private var touching by mutableStateOf(false)
    private var revision by mutableIntStateOf(0)
    var returnRequest by mutableStateOf<Int?>(null)
        private set

    fun touchStarted() {
        touching = true
        if (!following) revision++
    }

    fun touchEnded() {
        touching = false
    }

    fun manualScroll() {
        if (following || !touching) revision++
        following = false
        returnRequest = null
    }

    fun follow() {
        if (following) return
        returnRequest = revision
        following = true
    }

    fun finishReturn(ticket: Int) {
        if (returnRequest == ticket) returnRequest = null
    }

    fun idleTicket(scrolling: Boolean): Int? =
        if (following || touching || scrolling) null else revision

    suspend fun followAfterIdle(
        ticket: Int,
        scrolling: () -> Boolean,
        visible: () -> Boolean,
        wait: suspend (Long) -> Unit = { delay(it) }
    ) {
        wait(3_000L)
        if (visible() && idleTicket(scrolling()) == ticket) follow()
    }
}

internal object LyricRowFocus {
    const val BLUR_LEVELS = 8
    const val MAX_BLUR_DP = 2.2f

    inline fun inViewport(
        measuredHeight: Int, index: Int, active: Int, following: Boolean, range: Float,
        layoutInfo: () -> LazyListLayoutInfo
    ): Float {
        if (!following || active < 0 || index == active || measuredHeight <= 0) return 0f
        val layout = layoutInfo()
        if (layout.viewportSize.height != measuredHeight) return 0f
        val item = layout.visibleItemsInfo.firstOrNull { it.index == index } ?: return 0f
        return weight(index, active, following, item.offset, measuredHeight / 5, range)
    }

    fun weight(index: Int, active: Int, following: Boolean, offset: Int, anchor: Int, range: Float): Float {
        if (!following || active < 0 || index == active) return 0f
        val distance = if (index < active) anchor - offset else offset - anchor
        val falloff = (distance / range.coerceAtLeast(1f)).coerceIn(0f, 1f)
        return if (index < active) falloff * .55f else falloff
    }

    fun blurLevel(weight: Float) = (weight * BLUR_LEVELS).roundToInt()
}
