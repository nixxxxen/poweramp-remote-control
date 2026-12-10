package dev.powerampremote.phone

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
