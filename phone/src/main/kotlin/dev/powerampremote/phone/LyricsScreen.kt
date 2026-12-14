package dev.powerampremote.phone

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private data class LyricsScrollTarget(
    val line: Int?,
    val anchor: PlaybackUiSnapshot?,
    val request: Int?,
    val height: Int
)

@Composable
internal fun LyricsScreen(
    model: PhoneViewModel, connection: ConnectionUi, exposed: Boolean, active: Boolean, motionEnabled: Boolean,
    modifier: Modifier
) {
    val player = model.player
    val result = player.lyrics
    val reading = player.lyricsReading
    val identity = player.lyricsIdentity
    val label = stringResource(R.string.lyrics_region_description)
    Column(modifier.semantics { paneTitle = label }, horizontalAlignment = Alignment.CenterHorizontally) {
        if (result?.status != "ready" || reading == null || identity == null) {
            val status = result?.status ?: "loading"
            val retry = active && connection.connected && identity != null &&
                status !in setOf("loading", "no_track", "disconnected")
            PanelMessage(status.lyricLabel(), loading = status == "loading",
                actionLabel = R.string.library_retry.takeIf { retry }, onAction = player::retryLyrics)
        } else {
            val current = remember(player, result) {
                derivedStateOf { result.lineAt(player.lyricsPosition) }
            }
            val scrolling = remember(reading) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (source == NestedScrollSource.UserInput && available.y != 0f) {
                            reading.follow.manualScroll()
                        }
                        return Offset.Zero
                    }
                }
            }
            var measuredHeight by remember(reading) { mutableIntStateOf(0) }
            if (active && result.synced) {
                LyricsIdleReturn(model, reading, result)
            }
            if (exposed && result.synced) {
                LaunchedEffect(reading, result, motionEnabled) {
                    var previous: LyricsScrollTarget? = null
                    try {
                        snapshotFlow {
                            val request = reading.follow.returnRequest
                            if (reading.follow.following && measuredHeight > 0) {
                                LyricsScrollTarget(
                                    if (request == null) current.value.coerceAtLeast(0) else null,
                                    if (request == null) player.confirmedPlayback else null,
                                    request, measuredHeight
                                )
                            } else null
                        }.collectLatest { target ->
                            if (target == null) return@collectLatest
                            val anchorChanged = previous?.anchor !== target.anchor
                            val needsPositioning = previous?.height != target.height || anchorChanged
                            previous = target
                            val line = target.line ?: current.value.coerceAtLeast(0)
                            val focusPosition = target.height / 5
                            val distance = reading.list.layoutInfo.distanceToLyric(line, focusPosition)
                            if (!needsPositioning && target.request == null && distance != null &&
                                (distance == 0f || (distance > 0f && !reading.list.canScrollForward) ||
                                    (distance < 0f && !reading.list.canScrollBackward))
                            ) return@collectLatest
                            val nearby = kotlin.math.abs(reading.list.firstVisibleItemIndex - line) <= 8
                            when (lyricsScroll(motionEnabled, target.request != null, needsPositioning, nearby)) {
                                LyricsScroll.POSITION -> reading.list.scrollToItem(line, -focusPosition)
                                LyricsScroll.FOLLOW -> {
                                    if (reading.list.layoutInfo.distanceToLyric(line, focusPosition) != 0f) {
                                        reading.list.animateScrollToItem(line, -focusPosition)
                                    }
                                }
                                LyricsScroll.RETURN -> {
                                    // A user-priority scroll can cancel the child without
                                    // leaving an obsolete return request in the collector.
                                    val completed = coroutineScope {
                                        val scroll = launch {
                                            reading.list.scrollToCurrentLyric(focusPosition) {
                                                current.value.coerceAtLeast(0)
                                            }
                                        }
                                        scroll.join()
                                        !scroll.isCancelled
                                    }
                                    if (!completed && reading.follow.returnRequest == target.request) {
                                        reading.follow.manualScroll()
                                        return@collectLatest
                                    }
                                }
                            }
                            target.request?.let {
                                previous = LyricsScrollTarget(
                                    current.value.coerceAtLeast(0), player.confirmedPlayback,
                                    null, target.height
                                )
                                reading.follow.finishReturn(it)
                            }
                        }
                    } finally {
                        previous?.request?.let(reading.follow::finishReturn)
                    }
                }
            }
            val accent = MaterialTheme.colorScheme.primary
            val seekLabel = stringResource(R.string.lyrics_seek_description)
            val canSeek = active && connection.connected && player.controls.available &&
                player.controls.duration > 0
            val manualReading = active && result.synced
            val contact = if (manualReading) Modifier.trackLyricTouches(reading.follow) else Modifier
            val density = LocalDensity.current
            val fadeRange = with(density) { 180.dp.toPx() }
            val blur = remember(result.synced, density.density) {
                if (result.synced && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    List(LyricRowFocus.BLUR_LEVELS) { step ->
                        val radius = with(density) {
                            (LyricRowFocus.MAX_BLUR_DP * (step + 1) / LyricRowFocus.BLUR_LEVELS).dp.toPx()
                        }
                        BlurEffect(radius, radius, TileMode.Decal)
                    }
                } else emptyList()
            }
            Box(Modifier.weight(1f).fillMaxWidth().then(contact)) {
                LazyColumn(
                    state = reading.list,
                    modifier = Modifier.fillMaxSize()
                        .onSizeChanged { measuredHeight = it.height }
                        .then(if (manualReading) Modifier.nestedScroll(scrolling) else Modifier),
                    userScrollEnabled = active,
                    contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 14.dp, bottom = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    itemsIndexed(result.lines, key = { index, _ -> index }, contentType = { _, _ -> "lyric" }) { index, row ->
                        val phase by remember(current, index) {
                            derivedStateOf { index.compareTo(current.value) }
                        }
                        val seekable = canSeek && row.time != null &&
                            row.time <= player.controls.duration * 1000L
                        val nextTime = result.lines.getOrNull(index + 1)?.time ?: Long.MAX_VALUE
                        LyricsRow(
                            row, result.synced, phase, accent, nextTime, { player.lyricsPosition },
                            motionEnabled, blur, focus = {
                                LyricRowFocus.inViewport(
                                    measuredHeight, index, current.value, reading.follow.following, fadeRange
                                ) { reading.list.layoutInfo }
                            },
                            modifier = if (seekable) Modifier.clickable(role = Role.Button, onClickLabel = seekLabel) {
                                player.seekLyric(identity, row.time)
                            } else Modifier
                        )
                    }
                }
                if (result.synced && !reading.follow.following && active) {
                    val description = stringResource(R.string.lyrics_follow_description)
                    Surface(
                        onClick = reading.follow::follow,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)
                            .semantics { contentDescription = description; role = Role.Button },
                        shape = CircleShape,
                        color = accent,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shadowElevation = 2.dp
                    ) {
                        Text(stringResource(R.string.lyrics_current_line),
                            Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (LyricsPresentationPolicy.showUnsynchronizedNotice(result)) {
                Text(
                    stringResource(R.string.lyrics_unsynchronized),
                    Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun LyricsIdleReturn(model: PhoneViewModel, reading: LyricsReadingState, result: RemoteLyrics) {
    val player = model.player
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(model, reading, result, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            snapshotFlow { reading.follow.idleTicket(reading.list.isScrollInProgress) }.collectLatest { ticket ->
                if (ticket != null) {
                    reading.follow.followAfterIdle(
                        ticket,
                        scrolling = { reading.list.isScrollInProgress },
                        visible = {
                            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && model.backTarget == BackLayer.PLAYER &&
                                player.lyricsVisible && player.lyricsReading === reading && player.lyrics === result
                        }
                    )
                }
            }
        }
    }
}

private fun Modifier.trackLyricTouches(follow: LyricsFollowState): Modifier = pointerInput(follow) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        follow.touchStarted()
        try {
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
            } while (event.changes.any { it.pressed })
        } finally {
            follow.touchEnded()
        }
    }
}

@Composable
private fun LyricsRow(
    row: RemoteLyrics.Line,
    timed: Boolean,
    phase: Int,
    accent: Color,
    nextTime: Long,
    position: () -> Long,
    motionEnabled: Boolean,
    blur: List<RenderEffect>,
    focus: () -> Float,
    modifier: Modifier
) {
    val active = timed && phase == 0
    val karaoke = active && row.segments.isNotEmpty()
    val base = when {
        active && !karaoke -> accent
        active -> Color(0xffaeb6c4)
        timed && phase < 0 -> Color(0xff959eaf)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val scale = animateFloatAsState(if (active) 1f else if (phase < 0) .86f else .91f, PhoneMotion.control(),
        label = "lyric emphasis")
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val emphasis = if (timed) Modifier.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        transformOrigin = TransformOrigin(if (rtl) 1f else 0f, .5f)
        if (blur.isEmpty()) {
            compositingStrategy = CompositingStrategy.ModulateAlpha
            alpha = 1f - .09f * focus()
        }
    } else Modifier
    // Apply the effect from the current draw and viewport. Each mounted row owns its
    // blur layer, independently of the lazy item's reusable transform layer.
    val focusBlur = if (blur.isNotEmpty()) Modifier.drawWithCache {
        val blurLayer = obtainGraphicsLayer()
        onDrawWithContent {
            val effect = blur.getOrNull(LyricRowFocus.blurLevel(focus()) - 1)
            if (effect == null) drawContent()
            else {
                blurLayer.renderEffect = effect
                blurLayer.record { this@onDrawWithContent.drawContent() }
                drawLayer(blurLayer)
            }
        }
    } else Modifier
    Column(
        modifier.fillMaxWidth().heightIn(min = if (row.time != null) 48.dp else 24.dp)
            .padding(vertical = 5.dp, horizontal = 4.dp)
            .then(emphasis).then(focusBlur)
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            val width = with(density) { maxWidth.roundToPx() }
            val textPx = with(density) { (if (timed) 28.sp else 22.sp).toPx() }
            val layout = remember(row.text, width, textPx, rtl) {
                KaraokeLineDrawing(row.text, width, textPx, rtl)
            }
            val semanticLine = remember(row.text) { AnnotatedString(row.text) }
            Canvas(Modifier.fillMaxWidth().height(with(density) { layout.height().toDp() })
                .semantics { text = semanticLine }) {
                // Inactive and plain rows don't observe the frame-rate state.
                val ms = if (karaoke) position() else -1L
                val index = if (karaoke) row.segmentAt(ms) else -1
                val segment = row.segments.getOrNull(index)
                val fraction = if (segment == null) 0f else row.segmentProgress(index,
                    ms, nextTime, motionEnabled)
                drawIntoCanvas {
                    layout.draw(it.nativeCanvas, base.toArgb(), accent.toArgb(), segment, fraction)
                }
            }
        }
        if (row.backing.isNotBlank()) {
            Text(row.backing, Modifier.padding(top = 3.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge)
        }
    }
}

private fun String.lyricLabel(): Int = when (this) {
    "loading" -> R.string.lyrics_loading
    "not_found" -> R.string.lyrics_not_found
    "no_track" -> R.string.lyrics_no_track
    "access_required" -> R.string.lyrics_access_required
    "encoding_required" -> R.string.lyrics_encoding_required
    "unsupported" -> R.string.lyrics_unsupported
    "server_unsupported" -> R.string.lyrics_server_unsupported
    "disconnected" -> R.string.lyrics_disconnected
    "auth_required" -> R.string.status_auth_required
    "too_large" -> R.string.lyrics_too_large
    "provider_unavailable" -> R.string.lyrics_provider_unavailable
    else -> R.string.lyrics_read_error
}
