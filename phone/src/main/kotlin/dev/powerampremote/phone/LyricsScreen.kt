package dev.powerampremote.phone

import android.animation.ValueAnimator
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun LyricsScreen(player: PlayerModel, connection: ConnectionUi, active: Boolean, modifier: Modifier) {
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
            val scrolling = remember(reading, result.synced) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (result.synced && source == NestedScrollSource.UserInput && available.y != 0f) {
                            reading.following = false
                        }
                        return Offset.Zero
                    }
                }
            }
            if (active && result.synced) {
                LaunchedEffect(reading, result) {
                    var lastAnchor: PlaybackUiSnapshot? = null
                    var returningToFollow = true
                    snapshotFlow {
                        if (reading.following) current.value.coerceAtLeast(0) to player.confirmedPlayback else null
                    }.collectLatest { target ->
                        if (target == null) {
                            returningToFollow = true
                            return@collectLatest
                        }
                        val (line, anchor) = target
                        val ahead = -reading.list.layoutInfo.viewportSize.height / 5
                        val nearby = kotlin.math.abs(reading.list.firstVisibleItemIndex - line) <= 8
                        val snap = returningToFollow || lastAnchor !== anchor ||
                            !nearby || !ValueAnimator.areAnimatorsEnabled()
                        lastAnchor = anchor
                        returningToFollow = false
                        if (snap) reading.list.scrollToItem(line, ahead)
                        else reading.list.animateScrollToItem(line, ahead)
                    }
                }
            }
            val accent = MaterialTheme.colorScheme.primary
            val seekLabel = stringResource(R.string.lyrics_seek_description)
            val canSeek = active && connection.connected && player.controls.available &&
                player.controls.duration > 0
            LazyColumn(
                state = reading.list,
                modifier = Modifier.weight(1f).fillMaxWidth().nestedScroll(scrolling),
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
                        modifier = if (seekable) Modifier.clickable(role = Role.Button, onClickLabel = seekLabel) {
                            player.seekLyric(identity, row.time)
                        } else Modifier
                    )
                }
            }
            if (result.synced && !reading.following && active) {
                val description = stringResource(R.string.lyrics_follow_description)
                TextButton(onClick = { reading.following = true },
                    modifier = Modifier.semantics { contentDescription = description }
                ) { Text(stringResource(R.string.lyrics_current_line)) }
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
private fun LyricsRow(
    row: RemoteLyrics.Line,
    timed: Boolean,
    phase: Int,
    accent: Color,
    nextTime: Long,
    position: () -> Long,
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
    val scale = animateFloatAsState(if (!timed || active) 1f else .86f, PhoneMotion.control(),
        label = "lyric emphasis")
    Column(
        modifier.fillMaxWidth().heightIn(min = if (row.time != null) 48.dp else 24.dp)
            .padding(vertical = 5.dp, horizontal = 4.dp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                transformOrigin = TransformOrigin(0f, .5f)
            }
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            val width = with(density) { maxWidth.roundToPx() }
            val textPx = with(density) { (if (timed) 28.sp else 22.sp).toPx() }
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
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
                    ms, nextTime, ValueAnimator.areAnimatorsEnabled())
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
