@file:Suppress("EXPOSED_PACKAGE_PRIVATE_TYPE_FROM_INTERNAL_WARNING")

package dev.powerampremote.phone

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged

internal class MiniMetadataMotion {
    val offset = PlayerDragPosition(0f)

    data class Pending(
        val origin: String, val generation: Long, val sign: Int,
        val releaseOffset: Float, val dragRevision: Int
    ) {
        fun outgoingOffset(identity: String?, revision: Int, width: Float): Float =
            if (identity == origin && revision == dragRevision) {
                (releaseOffset + sign * .18f * width).coerceIn(-width, width)
            } else 0f
    }

    data class Confirmed(val origin: String, val destination: String, val sign: Int)

    var pending by mutableStateOf<Pending?>(null)
        private set
    var confirmed by mutableStateOf<Confirmed?>(null)
        private set

    fun submitted(origin: String?, generation: Long, direction: CoverDirection) {
        confirmed = null
        val sign = if (direction == CoverDirection.NEXT) -1 else 1
        pending = origin?.let { Pending(it, generation, sign, offset.value, offset.revision) }
    }

    fun trackConfirmed(identity: String?, generation: Long?) {
        val command = pending
        pending = null
        confirmed = if (identity != null && command != null && identity != command.origin &&
            command.generation == generation) Confirmed(command.origin, identity, command.sign) else null
    }

    fun cancel(generation: Long? = null) {
        if (generation == null || pending?.generation == generation) pending = null
        if (generation == null) confirmed = null
    }
}

private data class MiniMetadataText(val identity: String?, val title: String, val artist: String?)

@Composable
internal fun MiniMetadata(
    identity: String?, title: String, artist: String?, motion: MiniMetadataMotion,
    active: Boolean, connected: Boolean, motionEnabled: Boolean, modifier: Modifier
) {
    val latest = MiniMetadataText(identity, title, artist)
    var displayed by remember { mutableStateOf(latest) }
    var width by remember { mutableFloatStateOf(0f) }
    val offset = motion.offset
    val pending = motion.pending
    val confirmed = motion.confirmed
    val stationary by remember(offset) { derivedStateOf { offset.value == 0f && !offset.isHeld } }

    LaunchedEffect(latest, width, pending, confirmed, offset.revision, active, motionEnabled) {
        if (!active || !motionEnabled || width <= 0f) {
            displayed = latest
            offset.release()
            offset.place(0f)
            return@LaunchedEffect
        }

        val handoff = confirmed?.takeIf {
            !offset.isHeld && it.origin == displayed.identity && it.destination == latest.identity
        }
        if (handoff != null) {
            val exit = width * handoff.sign
            if (!offset.settle(exit, tween(125, easing = FastOutLinearInEasing), true)) return@LaunchedEffect
            // Both labels are clipped at the handoff. Switch content and edge together.
            Snapshot.withMutableSnapshot {
                displayed = latest
                offset.place(-exit)
            }
        } else displayed = latest

        val waiting = pending?.outgoingOffset(latest.identity, offset.revision, width) ?: 0f
        offset.settle(waiting, PhoneMotion.control(), true)
    }

    Box(modifier.onSizeChanged { width = it.width.toFloat() }.clipToBounds()) {
        Column(Modifier.fillMaxWidth().graphicsLayer {
            translationX = offset.value.coerceIn(-size.width, size.width)
        }) {
            PlayerMetadataLine(displayed.title, MaterialTheme.typography.titleMedium,
                MaterialTheme.colorScheme.onSurface, active, motionEnabled, marqueePaused = !stationary)
            displayed.artist?.let {
                PlayerMetadataLine(it, MaterialTheme.typography.bodyMedium,
                    MaterialTheme.colorScheme.onSurfaceVariant, active && connected, motionEnabled,
                    marqueePaused = !stationary)
            }
        }
    }
}
