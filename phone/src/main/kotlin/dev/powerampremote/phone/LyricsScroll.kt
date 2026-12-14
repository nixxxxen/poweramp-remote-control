package dev.powerampremote.phone

import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.MotionDurationScale
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.sqrt

internal enum class LyricsScroll { POSITION, FOLLOW, RETURN }

internal fun lyricsScroll(
    motionEnabled: Boolean, manualReturn: Boolean, needsPositioning: Boolean, nearby: Boolean
): LyricsScroll = when {
    !motionEnabled -> LyricsScroll.POSITION
    manualReturn -> LyricsScroll.RETURN
    needsPositioning || !nearby -> LyricsScroll.POSITION
    else -> LyricsScroll.FOLLOW
}

internal fun LazyListLayoutInfo.distanceToLyric(line: Int, anchor: Int): Float? {
    val visible = visibleItemsInfo
    val first = visible.firstOrNull() ?: return null
    visible.firstOrNull { it.index == line }?.let { return (it.offset - anchor).toFloat() }
    // Outside the viewport, these bounds keep a frame from crossing an as-yet unmeasured row.
    return if (line < first.index) (viewportStartOffset - anchor).coerceAtMost(-1).toFloat()
    else (viewportEndOffset - anchor).coerceAtLeast(1).toFloat()
}

internal class LyricsReturnMotion {
    private var velocity = 0f

    fun step(distance: Float, seconds: Float, viewportHeight: Int): Float {
        val direction = sign(distance)
        val speed = if (sign(velocity) == direction) abs(velocity) else 0f
        val acceleration = 24f * viewportHeight
        val brakingSpeed = sqrt(2f * acceleration * abs(distance))
        velocity = direction * minOf(speed + acceleration * seconds, brakingSpeed, 6f * viewportHeight)
        return direction * minOf(abs(distance), abs(velocity) * seconds)
    }
}

internal suspend fun LazyListState.scrollToCurrentLyric(anchor: Int, currentLine: () -> Int) {
    val durationScale = coroutineContext[MotionDurationScale]
    // LazyListState's animateScrollToItem teleports for long distances. Scroll pixels here
    // so even a distant return goes through the intervening rows and remains interruptible.
    scroll {
        val motion = LyricsReturnMotion()
        var previousFrame = withFrameNanos { it }
        while (true) {
            val frame = withFrameNanos { it }
            val scale = durationScale?.scaleFactor ?: 1f
            if (scale <= 0f) break
            val layout = layoutInfo
            val distance = layout.distanceToLyric(currentLine(), anchor) ?: break
            if (distance == 0f || (distance > 0f && !canScrollForward) ||
                (distance < 0f && !canScrollBackward)) break
            val seconds = ((frame - previousFrame) / 1_000_000_000f).coerceIn(0f, .032f) / scale
            previousFrame = frame
            scrollBy(motion.step(distance, seconds, layout.viewportSize.height))
        }
    }
}
