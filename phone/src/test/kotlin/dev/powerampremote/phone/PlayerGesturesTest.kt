package dev.powerampremote.phone

import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerGesturesTest {
    private val mini = Rect(12f, 600f, 308f, 666f)
    private val artwork = Rect(40f, 80f, 280f, 320f)
    private val top = Rect(0f, 0f, 320f, 48f)

    @Test
    fun downLocationSelectsOneRegionAndCentralLyricsNeverDismiss() {
        fun hit(mode: PlayerSwipeMode, x: Float, y: Float) =
            playerSwipeRegion(mode, Offset(x, y), mini, artwork, top)

        assertEquals(PlayerSwipeRegion.TOP, hit(PlayerSwipeMode.LYRICS, 160f, 24f))
        assertNull(hit(PlayerSwipeMode.LYRICS, 160f, 50f))
        assertNull(hit(PlayerSwipeMode.LYRICS, 160f, 220f))
        assertNull(hit(PlayerSwipeMode.ARTWORK, 160f, 415f)) // deck and sliders
        assertEquals(PlayerSwipeRegion.ARTWORK, hit(PlayerSwipeMode.ARTWORK, 160f, 220f))
        assertEquals(PlayerSwipeRegion.MINI, hit(PlayerSwipeMode.MINI, 44f, 633f)) // shared cover
        assertEquals(PlayerSwipeRegion.MINI, hit(PlayerSwipeMode.MINI, 152f, 633f)) // title
        assertEquals(PlayerSwipeRegion.MINI, hit(PlayerSwipeMode.MINI, 284f, 633f)) // play
        assertNull(hit(PlayerSwipeMode.BLOCKED, 160f, 24f))
        assertNull(hit(PlayerSwipeMode.BLOCKED, 44f, 633f))
    }

    @Test
    fun eachDownSwipeClosesOnlyTheLayerPresentAtStart() {
        val lyrics = gesture(PlayerSwipeRegion.TOP, lyricsAtDown = true)
        lyrics.move(1f, 35f, 1)
        assertEquals(PlayerSwipeAction.Vertical.HIDE_LYRICS, lyrics.vertical)
        lyrics.move(2f, 310f, 1)
        assertEquals(PlayerSwipeAction.Vertical.HIDE_LYRICS, lyrics.finish(true))
        assertNull(lyrics.finish(true))

        val artwork = gesture(PlayerSwipeRegion.TOP)
        artwork.move(3f, 105f, 1)
        assertEquals(PlayerSwipeAction.Vertical.COLLAPSE, artwork.finish(true))
    }

    @Test
    fun artworkSwipeSelectsLyricsOrCollapseAndReversalCanCancel() {
        val open = gesture(PlayerSwipeRegion.ARTWORK)
        open.move(1f, -70f, 1)
        assertEquals(PlayerSwipeAction.Vertical.SHOW_LYRICS, open.finish(false))

        val down = gesture(PlayerSwipeRegion.ARTWORK)
        down.move(1f, 70f, 1)
        assertEquals(PlayerSwipeAction.Vertical.COLLAPSE, down.vertical)
        assertEquals(PlayerSwipeAction.Vertical.COLLAPSE, down.finish(true))
        assertNull(down.finish(true))

        val reversedCover = gesture(PlayerSwipeRegion.ARTWORK)
        reversedCover.move(1f, 70f, 1)
        assertEquals(PlayerSwipeAction.Vertical.COLLAPSE, reversedCover.vertical)
        reversedCover.move(1f, -70f, 1)
        assertNull(reversedCover.finish(true))
        assertTrue(reversedCover.suppressTap)

        val horizontalCover = gesture(PlayerSwipeRegion.ARTWORK)
        horizontalCover.move(-65f, 5f, 1)
        assertEquals(PlayerSwipeAction.Track(CoverDirection.NEXT), horizontalCover.finish(true))

        val reversed = gesture(PlayerSwipeRegion.TOP, lyricsAtDown = true)
        reversed.move(1f, 120f, 1)
        val action = checkNotNull(reversed.vertical)
        val forward = action.progress(.72f, reversed.dragDistance, 200f)
        reversed.move(1f, 26f, 1)
        val back = action.progress(.72f, reversed.dragDistance, 200f)
        assertTrue(forward < back)
        assertTrue(back < .72f)
        assertNull(reversed.finish(true))
        assertTrue(reversed.suppressTap)
    }

    @Test
    fun miniSwipeUsesOneExistingNavigationCommandAndCancelsTheChildClick() {
        val coordinator = ArtworkNavigationCoordinator()
        val expected = listOf(
            -60f to ArtworkNavigationCoordinator.Command.NEXT,
            60f to ArtworkNavigationCoordinator.Command.PREVIOUS
        )
        for ((distance, command) in expected) {
            val swipe = gesture(PlayerSwipeRegion.MINI)
            swipe.move(distance / 6f, 0f, 1)
            assertTrue(swipe.suppressTap) // same Initial-pass condition for cover, title and Play/Pause
            val title = MiniMetadataMotion()
            val resting = title.offset.grab()
            title.offset.dragTo(resting + checkNotNull(swipe.miniTitleDelta))
            assertTrue(title.offset.value * distance > 0)
            assertNull(title.pending) // still dragging, with no pending command or incoming title
            swipe.move(distance, 2f, 1)
            title.offset.dragTo(resting + checkNotNull(swipe.miniTitleDelta))
            title.offset.release()
            val action = swipe.finish(true) as PlayerSwipeAction.Track
            val request = coordinator.requestNavigation(action.direction, NavigationSource.SWIPE, true)
            assertEquals(command, request.command)
            title.submitted("first", request.generation, action.direction)
            val pending = checkNotNull(title.pending)
            assertTrue((pending.outgoingOffset("first", title.offset.revision, 160f) - title.offset.value) * distance > 0)
            assertNull(title.confirmed)
            title.trackConfirmed("second", request.generation)
            assertEquals(MiniMetadataMotion.Confirmed("first", "second", if (distance < 0f) -1 else 1),
                title.confirmed)
            assertNull(swipe.finish(true))
        }

        val tap = gesture(PlayerSwipeRegion.MINI)
        tap.move(3f, 4f, 1)
        assertFalse(tap.suppressTap)
        assertNull(tap.finish(true))
    }

    @Test
    fun miniTitleFollowsReversalAndSettlesWithoutNavigationOnShortRelease() = runBlocking {
        val swipe = gesture(PlayerSwipeRegion.MINI)
        val title = MiniMetadataMotion()
        swipe.move(-4f, 0f, 1)
        assertNull(swipe.miniTitleDelta)
        val start = title.offset.grab()
        swipe.move(-35f, 0f, 1)
        title.offset.dragTo(start + checkNotNull(swipe.miniTitleDelta))
        assertEquals(-27f, title.offset.value, 0f)
        swipe.move(-8f, 0f, 1)
        title.offset.dragTo(start + checkNotNull(swipe.miniTitleDelta))
        assertEquals(0f, title.offset.value, 0f)
        swipe.move(12f, 0f, 1)
        title.offset.dragTo(start + checkNotNull(swipe.miniTitleDelta))
        assertTrue(title.offset.value > 0f)
        assertNull(swipe.finish(true))
        assertTrue(swipe.suppressTap)
        title.offset.release()
        title.offset.settle(0f, tween(125), false)
        assertEquals(0f, title.offset.value, 0f)
        assertNull(title.pending)
    }

    @Test
    fun miniConfirmationUsesIdentityAndLatestIntentAndClearsOnExternalChangeOrFailure() {
        val title = MiniMetadataMotion()
        title.submitted("first", 10L, CoverDirection.NEXT)
        title.submitted("first", 11L, CoverDirection.PREVIOUS)
        title.cancel(10L)
        assertEquals(11L, checkNotNull(title.pending).generation)
        title.trackConfirmed("second-with-same-title", 11L)
        assertEquals(MiniMetadataMotion.Confirmed("first", "second-with-same-title", 1), title.confirmed)
        title.submitted("second-with-same-title", 12L, CoverDirection.NEXT)
        title.trackConfirmed("external", null)
        assertNull(title.pending)
        assertNull(title.confirmed)
        title.submitted("external", 13L, CoverDirection.NEXT)
        title.cancel()
        assertNull(title.pending)
        assertNull(title.confirmed)
    }

    @Test
    fun shortDiagonalBlockedCancelledAndMultitouchSwipesDoNotNavigateOrClick() {
        val short = gesture(PlayerSwipeRegion.MINI)
        short.move(-15f, 2f, 1)
        assertTrue(short.suppressTap)
        assertNull(short.finish(true))

        val diagonal = gesture(PlayerSwipeRegion.MINI)
        diagonal.move(18f, 17f, 1)
        assertTrue(diagonal.suppressTap)
        diagonal.move(70f, 17f, 1)
        assertNull(diagonal.finish(true))

        val unavailable = gesture(PlayerSwipeRegion.MINI)
        unavailable.move(-60f, 3f, 1)
        assertTrue(unavailable.suppressTap)
        assertNull(unavailable.finish(false))

        for ((pointers, allowed) in listOf(2 to true, 1 to false)) {
            val interrupted = gesture(PlayerSwipeRegion.MINI)
            interrupted.move(34f, 0f, 1)
            interrupted.move(50f, 0f, pointers, allowed)
            interrupted.move(70f, 0f, 1)
            assertTrue(interrupted.suppressTap)
            assertNull(interrupted.finish(true))
        }
    }

    @Test
    fun grabReusesDisplayedProgressAndReducedMotionSettlesImmediately() = runBlocking {
        val position = PlayerDragPosition(1f)
        assertEquals(1f, position.grab(), 0f)
        position.dragTo(.87f)
        position.release()
        assertEquals(.87f, position.grab(), 0f)
        assertFalse(position.settle(1f, tween(150), false))
        position.dragTo(.92f)
        position.release()
        assertTrue(position.settle(1f, tween(150), false))
        assertEquals(1f, position.value, 0f)
    }

    private fun gesture(region: PlayerSwipeRegion, lyricsAtDown: Boolean = false) =
        PlayerSwipeGesture(region, lyricsAtDown, 180f, 8f, 56f)
}
