package dev.powerampremote.phone

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposePresentationTest {
    @Test
    fun backClearsActiveSelectionBeforeClosingQueueAndPlayer() {
        assertEquals(BackLayer.DIALOG, backLayer(true, true, true, true, false, true))
        assertEquals(BackLayer.SELECTION, backLayer(false, true, true, true, false, true))
        assertEquals(BackLayer.QUEUE, backLayer(false, false, true, true, false, true))
        assertEquals(BackLayer.PLAYER, backLayer(false, false, false, true, false, true))
        assertEquals(BackLayer.LIBRARY, backLayer(false, false, false, false, false, true))
        assertEquals(BackLayer.EXIT, backLayer(false, false, false, false, false, false))
    }

    @Test
    fun devicesOverPlayerReturnsToTheUnderlyingLayer() {
        assertEquals(BackLayer.SECONDARY, backLayer(false, false, false, true, true, true))
        assertEquals(BackLayer.PLAYER, backLayer(false, false, false, true, false, true))
    }

    @Test
    fun reversalWaitsForOutstandingOppositeSnapshot() {
        val target = ControlTarget(false)
        target.request(true)
        assertTrue(target.value)
        target.request(false)
        target.confirm(false)
        assertTrue(target.pending)
        target.confirm(true)
        assertFalse(target.value)
        target.confirm(false)
        assertFalse(target.pending)
        assertFalse(target.value)
    }

    @Test
    fun timeoutOrCommandFailureRestoresConfirmedValue() {
        val target = ControlTarget<Int?>(4)
        target.request(5)
        target.confirm(2)
        assertEquals(5, target.value)
        target.clear()
        assertEquals(2, target.value)
        target.request(null)
        assertEquals(null, target.value)
    }

    @Test
    fun portraitTransportFitsWithFullTouchTargetsAndEqualSides() {
        assertEquals(48.dp, ActionSize)
        assertEquals(64.dp, PrimaryPlayerActionSize)
        assertEquals(256.dp, PlayerTransportWidth)
        assertTrue(PlayerTransportWidth <= 320.dp - ScreenPadding * 2)
        assertTrue(PlayerTransportWidth > 270.dp - ScreenPadding * 2)
    }

    @Test
    fun expandedAndCollapsedPlayerUseOneSquareInSceneCoordinates() {
        val geometry = PlayerGeometry().apply {
            origin = Offset(0f, 24f)
            miniCard = Rect(12f, 598f, 308f, 662f)
            miniCover = Rect(20f, 606f, 68f, 654f)
            fullCover = Rect(40f, 100f, 280f, 340f)
        }
        assertEquals(Rect(20f, 582f, 68f, 630f), geometry.artwork(320, 700, 0f, 1f, true))
        assertEquals(Rect(40f, 76f, 280f, 316f), geometry.artwork(320, 700, 1f, 0f, true))
        val middle = geometry.artwork(320, 700, .5f, 0f, true)
        assertEquals(144f, middle.width, .001f)
        assertEquals(middle.width, middle.height, .001f)
        assertEquals(Rect(12f, 574f, 308f, 638f), geometry.sheet(320f, 700f, 0f, true))
        assertEquals(Rect(0f, 0f, 320f, 700f), geometry.sheet(320f, 700f, 1f, true))
        assertEquals(0f, geometry.artwork(320, 700, 0f, 0f, false).width, .001f)
    }

    @Test
    fun metadataUsesMeasuredOverflowAndDpBasedSpeedOnlyWhileVisible() {
        val fits = MetadataScroll.overflow(246, 260)
        val cutoff = MetadataScroll.overflow(304, 260)
        assertEquals(0, fits)
        assertEquals(44, cutoff)
        assertEquals(0, MetadataScroll.durationMs(fits, 2f, true, true))
        assertEquals(1000, MetadataScroll.durationMs(cutoff, 2f, true, true))
        assertEquals(2000, MetadataScroll.durationMs(cutoff, 1f, true, true))
        assertEquals(0, MetadataScroll.durationMs(cutoff, 2f, false, true))
        assertEquals(0, MetadataScroll.durationMs(cutoff, 2f, true, false))
    }

    @Test
    fun metadataStartsAtItsReadingEdgeAndHasAContinuousRtlReturnPath() {
        assertEquals(0, MetadataScroll.initialX(304, 260, false))
        assertEquals(-44, MetadataScroll.initialX(304, 260, true))
        assertEquals(14, MetadataScroll.initialX(246, 260, true))
        assertEquals(-44f, MetadataScroll.translation(44f, false), 0f)
        assertEquals(44f, MetadataScroll.translation(44f, true), 0f)
        assertEquals(0f, MetadataScroll.translation(0f, true), 0f)
        assertEquals("a b c", "a\r\nb\nc".replace(MetadataScroll.lineBreaks, " "))
    }
}
