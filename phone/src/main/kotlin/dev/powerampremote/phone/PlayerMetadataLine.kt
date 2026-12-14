package dev.powerampremote.phone

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainWidth
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.roundToInt

internal object MetadataScroll {
    const val PAUSE_MS = 1100L
    private const val SPEED_DP_PER_SECOND = 22f
    val lineBreaks = Regex("\\r\\n|[\\r\\n\\u0085\\u2028\\u2029]")

    fun overflow(textWidth: Int, viewportWidth: Int) = (textWidth - viewportWidth).coerceAtLeast(0)

    fun durationMs(overflow: Int, density: Float, visible: Boolean, motionEnabled: Boolean): Int =
        if (overflow == 0 || !visible || !motionEnabled) 0
        else (1000f * overflow / (density * SPEED_DP_PER_SECOND)).roundToInt().coerceAtLeast(1)

    fun initialX(textWidth: Int, viewportWidth: Int, rtl: Boolean) = if (rtl) viewportWidth - textWidth else 0

    fun translation(distance: Float, rtl: Boolean) = if (rtl) distance else -distance
}

@Composable
internal fun PlayerMetadataLine(
    text: String,
    style: TextStyle,
    color: Color,
    visible: Boolean,
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
    marqueePaused: Boolean = false
) {
    val line = remember(text) { text.replace(MetadataScroll.lineBreaks, " ") }
    val semanticText = remember(line) { AnnotatedString(line) }
    val viewport = modifier.fillMaxWidth().clearAndSetSemantics { this.text = semanticText }
    if (!motionEnabled) {
        Text(line, viewport, color = color, style = style, softWrap = false, maxLines = 1,
            textAlign = TextAlign.Start, overflow = TextOverflow.Ellipsis)
        return
    }

    var overflow by remember(line) { mutableIntStateOf(0) }
    var distance by remember(line) { mutableFloatStateOf(0f) }
    var towardEnd by remember(line) { mutableStateOf(true) }
    var rtl by remember(line) { mutableStateOf(false) }
    val duration = MetadataScroll.durationMs(overflow, LocalDensity.current.density, visible, motionEnabled)
    LaunchedEffect(line, overflow, duration, marqueePaused) {
        if (duration == 0 || marqueePaused) return@LaunchedEffect
        val end = overflow.toFloat()
        while (isActive) {
            delay(MetadataScroll.PAUSE_MS)
            val start = distance.coerceIn(0f, end)
            val target = if (towardEnd) end else 0f
            val remaining = (duration * abs(target - start) / end).roundToInt()
            animate(start, target, animationSpec = tween(remaining, easing = LinearEasing)) { value, _ ->
                distance = value
            }
            towardEnd = !towardEnd
        }
    }
    Layout(
        modifier = viewport.clipToBounds(),
        content = {
            Text(line, style = style, color = color, softWrap = false, maxLines = 1,
                textAlign = TextAlign.Start,
                onTextLayout = {
                    if (line.isNotEmpty()) rtl = it.getParagraphDirection(0) == ResolvedTextDirection.Rtl
                })
        }
    ) { measurables, constraints ->
        val textPlaceable = measurables.single().measure(
            constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity)
        )
        val width = constraints.constrainWidth(textPlaceable.width)
        val excess = MetadataScroll.overflow(textPlaceable.width, width)
        overflow = excess
        layout(width, textPlaceable.height) {
            val rightToLeft = rtl
            val start = MetadataScroll.initialX(textPlaceable.width, width, rightToLeft)
            textPlaceable.placeWithLayer(start, 0) {
                translationX = MetadataScroll.translation(distance.coerceIn(0f, excess.toFloat()), rightToLeft)
            }
        }
    }
}
