package dev.powerampremote.phone

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
internal fun FullPlayer(
    model: PhoneViewModel,
    connection: ConnectionUi,
    geometry: PlayerGeometry,
    lyricsProgress: State<Float>,
    exposed: Boolean,
    motionEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val player = model.player
    val reducedHeight = LocalDensity.current.fontScale > 1.25f
    val collapse = stringResource(R.string.player_collapse)
    val needsPairing = player.metadata == null && connection.device?.saved != true && connection.bound

    DisposableEffect(player) { onDispose { player.saveReading(); player.cancelSeekDrag() } }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth >= 540.dp && (maxWidth > maxHeight || maxWidth >= 700.dp)
        val short = maxHeight < 630.dp || reducedHeight
        val compactDeckHeight = maxHeight * .62f
        Column(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxWidth().height(ActionSize)
                    .onGloballyPositioned { geometry.playerTop = it.sceneRect() },
                contentAlignment = Alignment.Center
            ) {
                PhoneIconButton(R.drawable.ic_collapse, collapse, model::collapsePlayer, enabled = exposed)
            }
            if (wide) {
                Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = ScreenPadding),
                    verticalAlignment = Alignment.CenterVertically) {
                    PlayerStage(model, geometry, connection, lyricsProgress, exposed, motionEnabled,
                        Modifier.weight(1f).fillMaxHeight())
                    Column(
                        Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 4.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (needsPairing) {
                            IntroCard(stringResource(R.string.no_player_devices), R.string.pair_new_player, model::openDevice)
                        }
                        TrackDetails(player.metadata, exposed, motionEnabled)
                        PlayerDeck(model, connection)
                    }
                }
            } else {
                PlayerStage(model, geometry, connection, lyricsProgress, exposed, motionEnabled, Modifier.weight(1f))
                if (needsPairing) {
                    Box(Modifier.padding(horizontal = ScreenPadding)) {
                        IntroCard(stringResource(R.string.no_player_devices), R.string.pair_new_player, model::openDevice)
                    }
                }
                val deck = Modifier.widthIn(max = 520.dp).fillMaxWidth()
                val space = if (short) {
                    deck.heightIn(max = compactDeckHeight).verticalScroll(rememberScrollState())
                } else deck
                Column(
                    space.align(Alignment.CenterHorizontally)
                        .padding(start = ScreenPadding, end = ScreenPadding, bottom = 8.dp)
                ) {
                    if (short) {
                        TrackDetails(player.metadata, exposed, motionEnabled, compact = true)
                        PlayerDeck(model, connection)
                        TrackFacts(player.metadata)
                    } else {
                        TrackDetails(player.metadata, exposed, motionEnabled)
                        PlayerDeck(model, connection)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerStage(
    model: PhoneViewModel,
    geometry: PlayerGeometry,
    connection: ConnectionUi,
    lyricsProgress: State<Float>,
    exposed: Boolean,
    motionEnabled: Boolean,
    modifier: Modifier
) {
    val player = model.player
    val textMode = player.lyricsVisible
    val showPanel by remember(lyricsProgress) { derivedStateOf { lyricsProgress.value > .005f } }
    BoxWithConstraints(
        modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 6.dp)
            .clipToBounds(),
        contentAlignment = Alignment.Center
    ) {
        val side = minOf(maxWidth, maxHeight, 460.dp)
        Box(Modifier.size(side).onGloballyPositioned { geometry.fullCover = it.sceneRect() })
        if (textMode || showPanel) {
            LyricsScreen(
                model, connection, exposed = exposed, active = exposed && textMode,
                motionEnabled = motionEnabled,
                modifier = Modifier.fillMaxHeight().widthIn(max = 540.dp).fillMaxWidth()
                    .graphicsLayer { alpha = lyricsProgress.value.coerceIn(0f, 1f) }
                    .then(if (exposed && textMode) Modifier else Modifier.semantics { hideFromAccessibility() })
            )
        }
    }
}

private data class TrackHeading(val title: String, val artist: String?, val album: String?, val hasTrack: Boolean)

@Composable
private fun TrackDetails(state: RemoteState?, visible: Boolean, motionEnabled: Boolean, compact: Boolean = false) {
    val header = if (state == null) {
        TrackHeading(stringResource(R.string.waiting_title), null, null, false)
    } else TrackHeading(
        state.title?.takeIf(String::isNotBlank) ?: stringResource(R.string.unknown_title),
        state.artist?.takeIf(String::isNotBlank) ?: stringResource(R.string.unknown_artist),
        state.album?.takeIf(String::isNotBlank) ?: stringResource(R.string.unknown_album),
        true
    )
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
        AnimatedContent(
            targetState = header,
            transitionSpec = {
                (fadeIn(tween(PhoneMotion.contentMs)) + slideInVertically(tween(PhoneMotion.contentMs)) { it / 7 })
                    .togetherWith(fadeOut(tween(100)) + slideOutVertically(tween(140)) { -it / 8 })
            },
            label = "confirmed track heading"
        ) { target ->
            val scroll = visible && target == header
            Column(Modifier.fillMaxWidth()) {
                PlayerMetadataLine(
                    target.title,
                    if (compact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge,
                    if (target.hasTrack) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    scroll, motionEnabled
                )
                target.artist?.let {
                    PlayerMetadataLine(it, MaterialTheme.typography.titleMedium,
                        MaterialTheme.colorScheme.onSurface, scroll, motionEnabled, Modifier.padding(top = 2.dp))
                }
                target.album?.let {
                    PlayerMetadataLine(it, MaterialTheme.typography.bodyMedium,
                        MaterialTheme.colorScheme.onSurfaceVariant, scroll, motionEnabled, Modifier.padding(top = 1.dp))
                }
            }
        }
        if (!compact) TrackFacts(state)
    }
}

@Composable
private fun TrackFacts(state: RemoteState?) {
    if (state == null) return
    val context = LocalContext.current
    val formatter = remember(context) { RemoteMetadataFormatter.from(context) }
    val facts = remember(state, formatter) {
        listOf(
            formatter.codec(state) to MetadataChipStylePolicy.codec(state.fileTypeName, state.codec),
            formatter.bitDepth(state) to MetadataChipStylePolicy.bitDepth(state.bitsPerSample),
            formatter.sampleRate(state) to MetadataChipStylePolicy.sampleRate(state.sampleRate),
            formatter.bitrate(state) to MetadataChipStylePolicy.bitrate(state.bitRate)
        ).mapNotNull { (text, style) -> text?.let { it to Color(PhonePaletteColors.metadataText(context.getColor(MetadataChipColors.resource(style)))) } }
    }
    if (facts.isNotEmpty()) {
        FlowRow(
            Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            facts.forEach { (text, color) ->
                Text(text, Modifier.background(Color(PhonePaletteColors.METADATA_BACKGROUND), CardShape).padding(horizontal = 8.dp, vertical = 4.dp),
                    color = color, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    formatter.source(state)?.let {
        Text(it, Modifier.padding(top = 5.dp), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PlayerDeck(model: PhoneViewModel, connection: ConnectionUi) {
    val player = model.player
    val controls = player.controls
    val ready = connection.connected && controls.available && controls.hasTrack
    key(player.trackIdentity, ready) {
        SeekControl(player, ready && controls.duration > 0, controls.duration, player.trackIdentity)
    }
    TransportButtons(model, connection, ready)
    Row(
        Modifier.fillMaxWidth().padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        ReactionButton(
            R.drawable.ic_thumb_down, stringResource(if (controls.rating == 1) R.string.remove_dislike else R.string.dislike),
            controls.rating == 1, ready
        ) { player.toggleRating(1) }
        val rating = controls.rating?.let { stringResource(R.string.rating_value, it) }
            ?: stringResource(R.string.rating_unknown)
        RatingButton(rating, ready) { model.showDialog(PhoneDialog.RATING) }
        ReactionButton(
            R.drawable.ic_thumb_up, stringResource(if (controls.rating == 5) R.string.remove_like else R.string.like),
            controls.rating == 5, ready
        ) { player.toggleRating(5) }
        ActionTarget(
            stringResource(if (controls.shuffle) R.string.shuffle_disable else R.string.shuffle_enable),
            player::toggleShuffle,
            enabled = ready,
            active = controls.shuffle,
            stateLabel = stringResource(if (controls.shuffle) R.string.shuffle_state_on else R.string.shuffle_state_off)
        ) {
            BinaryGlyph(MorphGlyph.SHUFFLE, controls.shuffle, actionColor(ready, controls.shuffle))
        }
    }
    VolumeControl(player, connection.connected && controls.volumeAvailable)
}

@Composable
private fun TransportButtons(model: PhoneViewModel, connection: ConnectionUi, ready: Boolean) {
    val player = model.player
    val queue: @Composable () -> Unit = {
        PhoneIconButton(R.drawable.ic_queue, stringResource(R.string.queue_open_description), model::openQueue)
    }
    val lyrics: @Composable () -> Unit = {
        val visible = player.lyricsVisible
        ActionTarget(
            stringResource(if (visible) R.string.lyrics_show_artwork else R.string.lyrics_show),
            { player.setLyricsMode(!player.lyricsVisible) },
            active = visible,
            stateLabel = stringResource(if (visible) R.string.lyrics_mode_text else R.string.lyrics_mode_artwork)
        ) {
            BinaryGlyph(MorphGlyph.LYRICS, visible, actionColor(true, visible))
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val split = maxWidth < PlayerTransportWidth
        Column {
            Row(
                Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (!split) queue()
                TrackButton(player, CoverDirection.PREVIOUS, ready)
                PlayButton(player, connection, large = true)
                TrackButton(player, CoverDirection.NEXT, ready)
                if (!split) lyrics()
            }
            if (split) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    queue()
                    lyrics()
                }
            }
        }
    }
}

@Composable
private fun TrackButton(player: PlayerModel, direction: CoverDirection, enabled: Boolean) {
    val previous = direction == CoverDirection.PREVIOUS
    var taps by remember { mutableIntStateOf(0) }
    var nudge by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(taps) {
        if (taps > 0) {
            // A new impulse starts with the glyph's live position.
            androidx.compose.animation.core.animate(nudge, if (previous) -1f else 1f,
                animationSpec = tween(70)) { value, _ -> nudge = value }
            androidx.compose.animation.core.animate(nudge, 0f, animationSpec = PhoneMotion.control()) {
                    value, _ -> nudge = value
            }
        }
    }
    ActionTarget(
        stringResource(if (previous) R.string.previous_track else R.string.next_track),
        { taps++; player.navigateTrack(direction, NavigationSource.BUTTON) },
        enabled = enabled
    ) {
        PhoneIcon(if (previous) R.drawable.ic_previous else R.drawable.ic_next,
            modifier = Modifier.graphicsLayer { translationX = 2.dp.toPx() * nudge },
            tint = actionColor(enabled))
    }
}

@Composable
internal fun PlayButton(player: PlayerModel, connection: ConnectionUi, large: Boolean) {
    val controls = player.controls
    val enabled = connection.connected && controls.available
    val playing = controls.playing
    val accent = MaterialTheme.colorScheme.primary
    val size = if (large) PrimaryPlayerActionSize else ActionSize
    ActionTarget(
        stringResource(if (playing) R.string.pause else R.string.play),
        player::togglePlayback,
        enabled = enabled,
        stateLabel = stringResource(when {
            !enabled -> R.string.mini_player_controls_unavailable
            playing -> R.string.playback_state_playing
            else -> R.string.playback_state_paused
        }),
        background = if (large) {
            if (enabled) accent else PhonePanel
        } else Color.Transparent,
        size = size
    ) {
        BinaryGlyph(MorphGlyph.PLAY, playing,
            if (large && enabled) PhoneBackground else actionColor(enabled), big = large)
    }
}

@Composable
private fun ReactionButton(icon: Int, label: String, active: Boolean, enabled: Boolean, action: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var tapped by remember { mutableIntStateOf(0) }
    LaunchedEffect(tapped) {
        if (tapped > 0) {
            androidx.compose.animation.core.animate(scale, 1.13f, animationSpec = tween(90)) { value, _ -> scale = value }
            androidx.compose.animation.core.animate(scale, 1f, animationSpec = PhoneMotion.control()) { value, _ -> scale = value }
        }
    }
    ActionTarget(label, { tapped++; action() }, enabled = enabled, active = active) {
        PhoneIcon(icon, modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
            tint = actionColor(enabled, active))
    }
}

@Composable
private fun RatingButton(value: String, enabled: Boolean, action: () -> Unit) {
    val label = stringResource(R.string.rating_change)
    androidx.compose.material3.TextButton(
        onClick = action, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)
            .semantics { contentDescription = label; stateDescription = value }
    ) {
        PhoneIcon(R.drawable.ic_star, modifier = Modifier.size(15.dp), tint = actionColor(enabled, true))
        Text(value, Modifier.padding(start = 5.dp), maxLines = 1, style = MaterialTheme.typography.labelMedium)
    }
}

internal enum class MorphGlyph { PLAY, SHUFFLE, LYRICS }

@Composable
private fun BinaryGlyph(kind: MorphGlyph, target: Boolean, tint: Color, big: Boolean = false) {
    val progress = animateFloatAsState(if (target) 1f else 0f, PhoneMotion.control(), label = "binary control")
    val drawing = remember(kind) {
        when (kind) {
            MorphGlyph.PLAY -> ControlGlyphs.PlayPause()
            MorphGlyph.SHUFFLE -> ControlGlyphs.Shuffle()
            MorphGlyph.LYRICS -> ControlGlyphs.LyricsToggle()
        }
    }
    val tintArgb = tint.toArgb()
    Canvas(Modifier.size(if (big) 32.dp else 25.dp)) {
        drawIntoCanvas {
            drawing.draw(it.nativeCanvas, size.width.roundToInt(), size.height.roundToInt(), progress.value, tintArgb)
        }
    }
}

@Composable
private fun SeekControl(player: PlayerModel, enabled: Boolean, duration: Int, identity: String?) {
    val total = TimeFormatter.formatSeconds(duration)
    val description = stringResource(R.string.playback_position)
    Column {
        SeekSlider(player, enabled, duration, identity, description, total)
        val second by remember(player) { derivedStateOf { PlaybackProgressCoordinator.secondsFloor(player.position) } }
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(TimeFormatter.formatSeconds(second), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(total, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SeekSlider(player: PlayerModel, enabled: Boolean, duration: Int, identity: String?,
                       description: String, total: String) {
    val max = (duration.coerceAtLeast(1) * 1000L).toFloat()
    // Only the slider leaf observes the frame-rate position. The elapsed label updates by second.
    val position = player.position
    val state = stringResource(R.string.playback_position_value,
        TimeFormatter.formatSeconds(PlaybackProgressCoordinator.secondsFloor(position)), total)
    Slider(
        value = position.toFloat().coerceIn(0f, max),
        onValueChange = { player.dragSeek(it.roundToLong()) },
        onValueChangeFinished = { player.finishSeek(identity) },
        enabled = enabled,
        valueRange = 0f..max,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = description; stateDescription = state }
    )
}

@Composable
private fun VolumeControl(player: PlayerModel, enabled: Boolean) {
    val max = player.controls.volumeMax?.takeIf { it > 0 }
    var drag by remember(max, enabled) { mutableStateOf<Float?>(null) }
    val value = drag ?: (player.controls.volume ?: 0).toFloat()
    val label = stringResource(R.string.remote_volume_description)
    val spokenValue = if (max == null) stringResource(R.string.volume_value_placeholder)
        else stringResource(R.string.volume_value, value.roundToInt().coerceIn(0, max), max)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PhoneIcon(R.drawable.ic_volume, tint = actionColor(enabled))
        Slider(
            value.coerceIn(0f, (max ?: 1).toFloat()),
            onValueChange = { drag = it },
            onValueChangeFinished = {
                drag?.let { player.setVolume(it.roundToInt()) }
                drag = null
            },
            enabled = enabled,
            valueRange = 0f..(max ?: 1).toFloat(),
            modifier = Modifier.weight(1f).semantics { contentDescription = label; stateDescription = spokenValue }
        )
        Text(spokenValue, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun PlayerFrameSampling(player: PlayerModel) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(player, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            snapshotFlow { player.clockVersion }.collectLatest {
                player.samplePosition()
                while (player.canTick()) {
                    if (player.needsLyricSamples() || android.animation.ValueAnimator.areAnimatorsEnabled()) {
                        withFrameNanos { }
                    } else delay(PlaybackProgressCoordinator.REDUCED_MOTION_TICK_MILLISECONDS)
                    player.samplePosition()
                }
                val timeout = player.pausedSeekTimeout()
                if (timeout >= 0L) {
                    delay(timeout.coerceAtLeast(1L))
                    player.samplePosition()
                }
            }
        }
    }
}

internal fun LayoutCoordinates.sceneRect(): Rect {
    val point = positionInRoot()
    return Rect(point.x, point.y, point.x + size.width, point.y + size.height)
}
