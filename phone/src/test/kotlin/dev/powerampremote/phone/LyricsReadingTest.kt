package dev.powerampremote.phone

import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt

class LyricsReadingTest {
    @Test
    fun idleReturnWaitsForReleaseAndFlingThenThreeSeconds() = runBlocking {
        val reading = LyricsFollowState(true)
        assertNull(reading.idleTicket(false))
        reading.touchStarted()
        reading.manualScroll()
        assertNull(reading.idleTicket(false))
        reading.touchEnded()
        assertNull(reading.idleTicket(true))

        val deadline = CompletableDeferred<Unit>()
        val ticket = checkNotNull(reading.idleTicket(false))
        val pending = launch(start = CoroutineStart.UNDISPATCHED) {
            reading.followAfterIdle(ticket, scrolling = { false }, visible = { true }) {
                assertEquals(3000L, it)
                deadline.await()
            }
        }
        assertFalse(reading.following)
        repeat(5) { assertEquals(ticket, reading.idleTicket(false)) }
        deadline.complete(Unit)
        pending.join()
        assertTrue(reading.following)
        assertNull(reading.idleTicket(false))
        assertNull(reading.idleTicket(true)) // return scroll does not start a new reading session
    }

    @Test
    fun newTouchOrManualInputInvalidatesAnOlderDeadline() = runBlocking {
        val reading = LyricsFollowState(true)
        reading.manualScroll()
        val oldTicket = checkNotNull(reading.idleTicket(false))
        val deadline = CompletableDeferred<Unit>()
        val pending = launch(start = CoroutineStart.UNDISPATCHED) {
            reading.followAfterIdle(oldTicket, scrolling = { false }, visible = { true }) { deadline.await() }
        }
        reading.touchStarted()
        assertNull(reading.idleTicket(false))
        reading.touchEnded()
        assertNotEquals(oldTicket, reading.idleTicket(false))
        deadline.complete(Unit)
        pending.join()
        assertFalse(reading.following)
        val afterTap = reading.idleTicket(false)
        reading.manualScroll()
        assertNotEquals(afterTap, reading.idleTicket(false))
        reading.follow()
        assertTrue(reading.following)
    }

    @Test
    fun hiddenOrObsoleteReadingCannotResumeWhileANewSessionCan() = runBlocking {
        val reading = LyricsFollowState(false)
        val ticket = checkNotNull(reading.idleTicket(false))
        reading.followAfterIdle(ticket, scrolling = { false }, visible = { false }) { }
        assertFalse(reading.following)
        reading.followAfterIdle(ticket, scrolling = { true }, visible = { true }) { }
        assertFalse(reading.following)

        val deadline = CompletableDeferred<Unit>()
        val pending = launch(start = CoroutineStart.UNDISPATCHED) {
            reading.followAfterIdle(ticket, scrolling = { false }, visible = { true }) { deadline.await() }
        }
        pending.cancelAndJoin()
        deadline.complete(Unit)
        assertFalse(reading.following)
        val replacement = LyricsFollowState(false)
        replacement.followAfterIdle(checkNotNull(replacement.idleTicket(false)), { false }, { true }) { }
        assertTrue(replacement.following)
        assertFalse(reading.following)
    }

    @Test
    fun onlyVisibleInactiveRowsUseProximityFocusWhileFollowing() {
        fun focus(index: Int, top: Int, active: Int = 3, following: Boolean = true): Float =
            LyricRowFocus.weight(index, active, following, top, anchor = 100, range = 180f)

        assertEquals(0f, focus(3, 380), 0f)
        assertEquals(0f, focus(4, 101, following = false), 0f)
        assertEquals(0f, focus(4, 220, active = -1), 0f)
        assertEquals(0f, focus(4, 100), 0f)
        assertEquals(1f, focus(4, 350), 0f)
        assertTrue(focus(4, 130) < focus(4, 220))
        assertTrue(focus(2, 0) < focus(4, 200))
        assertEquals(0, LyricRowFocus.blurLevel(focus(3, 400)))
        assertEquals(LyricRowFocus.BLUR_LEVELS, LyricRowFocus.blurLevel(focus(4, 500)))
    }

    @Test
    fun eachPausedReopeningUsesTheNewLayoutWithoutAChangeToTheActiveLine() = runBlocking {
        val follow = LyricsFollowState(true)
        val pausedLine = 20
        repeat(6) { opening ->
            var measuredHeight by mutableIntStateOf(0)
            var layout by mutableStateOf(Viewport(300, listOf(Row(20, 60), Row(21, 143))))
            val observed = Channel<Float>(Channel.UNLIMITED)
            val drawing = launch(start = CoroutineStart.UNDISPATCHED) {
                snapshotFlow {
                    LyricRowFocus.inViewport(measuredHeight, 21, pausedLine, follow.following, 180f) { layout }
                }.collect { observed.send(it) }
            }
            assertEquals(0f, observed.receive(), 0f)
            measuredHeight = 400 + opening
            assertEquals(0f, LyricRowFocus.inViewport(measuredHeight, 21, pausedLine, true, 180f) { layout }, 0f)
            Snapshot.withMutableSnapshot {
                layout = Viewport(measuredHeight, listOf(Row(20, measuredHeight / 5), Row(21, 190)))
            }
            assertTrue(withTimeout(1_000) { observed.receive() } > 0f)
            assertEquals(0f,
                LyricRowFocus.inViewport(measuredHeight, pausedLine, pausedLine, follow.following, 180f) { layout }, 0f)
            assertTrue(follow.following)
            drawing.cancelAndJoin()
        }
        follow.manualScroll()
        val layout = Viewport(400, listOf(Row(21, 190)))
        assertEquals(0f, LyricRowFocus.inViewport(400, 21, pausedLine, follow.following, 180f) { layout }, 0f)
        assertEquals(0f, LyricRowFocus.inViewport(400, 22, pausedLine, true, 180f) { layout }, 0f)
    }

    @Test
    fun buttonAndIdleReturnRequestTheSameAnimationEvenAfterAnAnchorChangeWhileReading() = runBlocking {
        val follow = LyricsFollowState(true)
        for (tap in listOf(true, false)) {
            follow.manualScroll()
            if (tap) follow.follow()
            else {
                val ticket = checkNotNull(follow.idleTicket(false))
                follow.followAfterIdle(ticket, scrolling = { false }, visible = { true }) {
                    assertEquals(3_000L, it)
                }
            }
            val request = checkNotNull(follow.returnRequest)
            assertEquals(LyricsScroll.RETURN, lyricsScroll(true, true, true, false))
            assertEquals(LyricsScroll.RETURN, lyricsScroll(true, true, false, true))
            assertEquals(LyricsScroll.POSITION, lyricsScroll(false, true, false, true))
            follow.finishReturn(request)
            assertNull(follow.returnRequest)
        }
        assertEquals(LyricsScroll.POSITION, lyricsScroll(true, false, true, true)) // init or seek
        assertEquals(LyricsScroll.FOLLOW, lyricsScroll(true, false, false, true)) // natural line change
    }

    @Test
    fun newManualMovementCancelsAStartedReturn() {
        val follow = LyricsFollowState(true)
        follow.manualScroll()
        follow.follow()
        val previous = checkNotNull(follow.returnRequest)
        follow.manualScroll()
        assertFalse(follow.following)
        assertNull(follow.returnRequest)
        follow.follow()
        val new = checkNotNull(follow.returnRequest)
        assertNotEquals(previous, new)
        follow.finishReturn(previous)
        assertEquals(new, follow.returnRequest)
    }

    @Test
    fun longReturnScrollsThroughUnevenRowsInEitherDirection() {
        val height = 400
        val anchor = height / 5
        val sizes = List(180) { 24 + it % 9 * 7 }
        val offsets = sizes.runningFold(0, Int::plus)
        val layoutAt = { scroll: Float ->
            Viewport(height, sizes.mapIndexedNotNull { index, size ->
                val offset = (offsets[index] - scroll).roundToInt()
                if (offset >= height || offset + size <= 0) null else Row(index, offset, size)
            })
        }
        for ((origin, line) in listOf(8 to 150, 150 to 8)) {
            var scroll = (offsets[origin] - anchor).toFloat()
            val destination = (offsets[line] - anchor).toFloat()
            val direction = if (line > origin) 1 else -1
            val motion = LyricsReturnMotion()
            var frames = 0
            while (abs(scroll - destination) > 0.5f && frames < 1_000) {
                val distance = checkNotNull(layoutAt(scroll).distanceToLyric(line, anchor))
                val step = motion.step(distance, .016f, height)
                assertTrue(step * direction > 0f)
                assertTrue(abs(step) < height / 4f)
                if (frames == 0) assertTrue(abs(step) < 3f)
                scroll += step
                frames++
            }
            assertTrue(frames > 100)
            assertEquals(destination, scroll, 0.5f)
        }
    }

    private data class Row(
        override val index: Int, override val offset: Int, override val size: Int = 48
    ) : LazyListItemInfo {
        override val key: Any get() = index
    }

    private data class Viewport(val height: Int, override val visibleItemsInfo: List<LazyListItemInfo>) :
        LazyListLayoutInfo {
        override val viewportStartOffset = 0
        override val viewportEndOffset = height
        override val viewportSize = IntSize(320, height)
        override val totalItemsCount = 180
    }
}
