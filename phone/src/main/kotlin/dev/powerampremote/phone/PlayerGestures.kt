@file:Suppress("EXPOSED_PACKAGE_PRIVATE_TYPE_FROM_INTERNAL_WARNING")

package dev.powerampremote.phone

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private const val AXIS_DOMINANCE = 1.25f

internal enum class PlayerSwipeMode { BLOCKED, MINI, ARTWORK, LYRICS }
internal enum class PlayerSwipeRegion { MINI, ARTWORK, TOP }

internal fun playerSwipeRegion(
    mode: PlayerSwipeMode, down: Offset, mini: Rect?, artwork: Rect?, top: Rect?
): PlayerSwipeRegion? = when (mode) {
    PlayerSwipeMode.BLOCKED -> null
    PlayerSwipeMode.MINI -> PlayerSwipeRegion.MINI.takeIf { mini?.contains(down) == true }
    PlayerSwipeMode.ARTWORK, PlayerSwipeMode.LYRICS -> when {
        top?.contains(down) == true -> PlayerSwipeRegion.TOP
        mode == PlayerSwipeMode.ARTWORK && artwork?.contains(down) == true -> PlayerSwipeRegion.ARTWORK
        else -> null
    }
}

internal sealed interface PlayerSwipeAction {
    data class Track(val direction: CoverDirection) : PlayerSwipeAction
    enum class Vertical : PlayerSwipeAction {
        SHOW_LYRICS, HIDE_LYRICS, COLLAPSE;

        fun distance(dy: Float) = if (this == SHOW_LYRICS) -dy else dy

        fun progress(start: Float, distance: Float, travel: Float): Float {
            val delta = if (this == SHOW_LYRICS) distance else -distance
            return (start + delta / travel.coerceAtLeast(1f)).coerceIn(0f, 1f)
        }
    }
}

internal class PlayerSwipeGesture(
    private val region: PlayerSwipeRegion,
    lyricsAtDown: Boolean,
    width: Float,
    private val slop: Float,
    private val verticalThreshold: Float
) {
    private val topAction = if (lyricsAtDown) PlayerSwipeAction.Vertical.HIDE_LYRICS
        else PlayerSwipeAction.Vertical.COLLAPSE
    private val horizontal = ArtworkSwipeGesture(0f, 0f, width, slop)
    private var horizontalLocked = false
    private var rejected = false
    private var finished = false
    private var dx = 0f
    private var dy = 0f
    private var horizontalSlop = 0f

    var suppressTap = false
        private set
    var vertical: PlayerSwipeAction.Vertical? = null
        private set
    var coverMove: ArtworkSwipeGesture.Move? = null
        private set
    val dragDistance get() = (vertical?.distance(dy) ?: slop) - slop
    val miniTitleDelta: Float?
        get() = if (region == PlayerSwipeRegion.MINI && coverMove?.trackingHorizontal == true) {
            dx - horizontalSlop
        } else null

    fun move(dx: Float, dy: Float, pointers: Int, allowed: Boolean = true) {
        if (finished || rejected) return
        if (pointers != 1 || !allowed) {
            suppressTap = suppressTap || pointers > 1
            reject()
            return
        }
        this.dx = dx
        this.dy = dy
        if (!suppressTap) {
            val x = abs(dx)
            val y = abs(dy)
            if (maxOf(x, y) <= slop) return
            suppressTap = true
            val verticalAxis = y >= x * AXIS_DOMINANCE
            horizontalLocked = region != PlayerSwipeRegion.TOP && x >= y * AXIS_DOMINANCE
            if (horizontalLocked) horizontalSlop = if (dx < 0f) -slop else slop
            vertical = when {
                verticalAxis && region == PlayerSwipeRegion.TOP && dy > 0f -> topAction
                verticalAxis && region == PlayerSwipeRegion.ARTWORK -> if (dy < 0f) {
                    PlayerSwipeAction.Vertical.SHOW_LYRICS
                } else PlayerSwipeAction.Vertical.COLLAPSE
                else -> null
            }
            if (!horizontalLocked && vertical == null) reject()
        }
        // Once owned, a change of direction can reverse the drag on the same axis.
        if (horizontalLocked) coverMove = horizontal.move(dx, 0f, 1, true)
    }

    fun finish(controlsReady: Boolean): PlayerSwipeAction? {
        if (finished || rejected) return null
        finished = true
        return if (horizontalLocked) {
            val result = horizontal.finish(dx, 0f, 1, controlsReady)
            if (result.committed) PlayerSwipeAction.Track(result.direction) else null
        } else {
            vertical?.takeIf { it.distance(dy) >= verticalThreshold }
        }
    }

    private fun reject() {
        rejected = true
        vertical = null
        coverMove = null
    }
}

/** Freezes at the displayed value when grabbed, then settles from the last drag sample. */
internal class PlayerDragPosition(initial: Float) : State<Float> {
    override var value by mutableFloatStateOf(initial)
        private set
    var revision by mutableIntStateOf(0)
        private set
    var isHeld by mutableStateOf(false)
        private set

    fun grab(): Float {
        isHeld = true
        revision++
        return value
    }

    fun dragTo(position: Float) {
        if (isHeld) value = position
    }

    fun release() {
        if (!isHeld) return
        isHeld = false
        revision++
    }

    fun place(position: Float) {
        if (!isHeld) value = position
    }

    suspend fun settle(target: Float, spec: AnimationSpec<Float>, animateMotion: Boolean): Boolean {
        if (isHeld) return false
        val settling = revision
        if (animateMotion && value != target) {
            animate(value, target, animationSpec = spec) { sample, _ ->
                if (settling == revision) value = sample
            }
        }
        if (settling != revision) return false
        value = target
        return true
    }
}

internal class ArtworkDrag {
    val offset = PlayerDragPosition(0f)
    var neighbor by mutableStateOf<ArtworkPresentationStore.Entry?>(null)
        private set
    var direction by mutableStateOf<CoverDirection?>(null)
        private set

    fun move(player: PlayerModel, translation: Float, width: Float) {
        val next = if (translation < 0f) CoverDirection.NEXT else CoverDirection.PREVIOUS
        if (next != direction) {
            direction = next
            neighbor = player.cachedNeighbor(next)
        }
        offset.dragTo(translation.coerceIn(-width, width))
    }

    fun displayedOffset(width: Float): Float =
        if (neighbor == null) ArtworkTransitionGeometry.rubberBandTranslation(offset.value, width)
        else offset.value

    fun clearNeighbor() {
        neighbor = null
        direction = null
    }
}

internal fun Modifier.playerSwipes(
    model: PhoneViewModel,
    geometry: PlayerGeometry,
    expansion: PlayerDragPosition,
    lyrics: PlayerDragPosition,
    artwork: ArtworkDrag,
    hasMini: () -> Boolean,
    mode: () -> PlayerSwipeMode,
    motionEnabled: () -> Boolean,
    haptic: HapticFeedback
): Modifier = pointerInput(model, geometry, expansion, lyrics, artwork, haptic) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val initialMode = mode()
        val miniPresent = hasMini()
        val sheet = geometry.sheet(size.width.toFloat(), size.height.toFloat(), expansion.value, miniPresent)
        val bounds = geometry.artwork(size.width, size.height, expansion.value, lyrics.value, miniPresent)
        val region = playerSwipeRegion(
            initialMode, down.position,
            geometry.miniCard?.translate(-geometry.origin),
            bounds.takeIf { sheet.contains(down.position) },
            geometry.playerTop?.translate(-geometry.origin)?.takeIf { sheet.contains(down.position) }
        ) ?: return@awaitEachGesture
        val slop = viewConfiguration.touchSlop
        val horizontalWidth = if (region == PlayerSwipeRegion.MINI) {
            minOf(geometry.miniCard?.width ?: size.width.toFloat(), 240.dp.toPx())
        } else bounds.width
        val gesture = PlayerSwipeGesture(region, initialMode == PlayerSwipeMode.LYRICS,
            horizontalWidth, slop, maxOf(56.dp.toPx(), 2.5f * slop))
        var navigationReady = model.player.trackReady
        var event = currentEvent
        var delta = Offset.Zero
        var held: PlayerDragPosition? = null
        var start = 0f
        try {
            while (true) {
                val pointer = event.changes.find { it.id == down.id }
                val count = event.changes.count { it.pressed || it.previousPressed }
                if (pointer != null) delta += pointer.position - pointer.previousPosition
                val allowed = mode() == initialMode && pointer?.isConsumed == false
                gesture.move(delta.x, delta.y, count, allowed)
                // Consume before child clickables see the event, including the final up.
                if (gesture.suppressTap) event.changes.forEach { it.consume() }
                navigationReady = navigationReady && model.player.trackReady
                val cover = gesture.coverMove
                if (region == PlayerSwipeRegion.ARTWORK && navigationReady && cover?.performHaptic == true) {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                }

                if (pointer?.pressed == true && motionEnabled()) {
                    val vertical = gesture.vertical
                    if (vertical != null) {
                        val transition = if (vertical == PlayerSwipeAction.Vertical.COLLAPSE) expansion else lyrics
                        if (held == null) {
                            held = transition
                            start = transition.grab()
                        }
                        val travel = if (transition === expansion) {
                            geometry.sheet(size.width.toFloat(), size.height.toFloat(), 0f, miniPresent).top
                        } else 200.dp.toPx()
                        transition.dragTo(vertical.progress(start, gesture.dragDistance, travel))
                    } else if (cover?.trackingHorizontal == true && navigationReady) {
                        val miniDelta = gesture.miniTitleDelta
                        val transition = if (miniDelta != null) {
                            model.player.miniMetadataMotion.offset
                        } else artwork.offset
                        if (held == null) {
                            held = transition
                            start = transition.grab()
                        }
                        if (miniDelta != null) transition.dragTo(start + miniDelta)
                        else artwork.move(model.player, start + cover.translationX, horizontalWidth)
                    } else {
                        held?.release()
                    }
                }

                if (event.changes.none { it.pressed }) {
                    when (val action = gesture.finish(navigationReady)) {
                        is PlayerSwipeAction.Track -> {
                            if (region == PlayerSwipeRegion.MINI) {
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                held?.release()
                            }
                            model.player.navigateTrack(action.direction, NavigationSource.SWIPE,
                                animateMiniTitle = region == PlayerSwipeRegion.MINI && motionEnabled())
                        }
                        PlayerSwipeAction.Vertical.SHOW_LYRICS -> model.player.setLyricsMode(true)
                        PlayerSwipeAction.Vertical.HIDE_LYRICS -> model.player.setLyricsMode(false)
                        PlayerSwipeAction.Vertical.COLLAPSE -> model.collapsePlayer()
                        null -> Unit
                    }
                    break
                }
                event = awaitPointerEvent(PointerEventPass.Initial)
            }
        } finally {
            held?.release()
        }
    }
}
