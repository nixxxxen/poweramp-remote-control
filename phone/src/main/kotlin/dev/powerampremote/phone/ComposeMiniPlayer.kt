package dev.powerampremote.phone

import android.content.Context
import android.graphics.Bitmap
import android.util.AttributeSet
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Displays confirmed controller state. It has no service, timing, artwork request, or state machine. */
class ComposeMiniPlayer @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null,
) : AbstractComposeView(context, attrs) {
    private data class Labels(val title: String, val artist: String)
    private data class Model(val labels: Labels, val artwork: Bitmap?, val playing: Boolean, val enabled: Boolean)
    private var model by mutableStateOf<Model?>(null)
    private var open = Runnable {}
    private var toggle = Runnable {}

    init { setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed) }

    fun initialize(openPlayer: Runnable, togglePlayback: Runnable) {
        open = openPlayer
        toggle = togglePlayback
    }

    fun render(title: String?, artist: String?, artwork: Bitmap?, playing: Boolean, controlsEnabled: Boolean) {
        model = if (title == null || artist == null) null
                else Model(Labels(title, artist), artwork, playing, controlsEnabled)
    }

    @Composable
    override fun Content() {
        val state = model ?: return
        val surface = colorResource(R.color.surface_high)
        val primary = colorResource(R.color.text_primary)
        val secondary = colorResource(R.color.text_secondary)
        val accent = colorResource(R.color.accent)
        MaterialTheme(colorScheme = darkColorScheme(primary = accent, surface = surface)) {
            Row(Modifier.fillMaxSize().background(surface), verticalAlignment = Alignment.CenterVertically) {
                val description = stringResource(R.string.mini_player_open_description,
                    state.labels.title, state.labels.artist)
                Row(
                    Modifier.weight(1f).fillMaxHeight()
                        .clickable(role = Role.Button, onClick = { open.run() })
                        .semantics { contentDescription = description }
                        .padding(start = 10.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
                            .background(colorResource(R.color.surface)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val image = remember(state.artwork) { state.artwork?.asImageBitmap() }
                        if (image == null) Icon(painterResource(R.drawable.ic_album_placeholder), null,
                            Modifier.size(30.dp), tint = secondary)
                        else Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    AnimatedContent(
                        targetState = state.labels,
                        modifier = Modifier.weight(1f).padding(start = 11.dp).clearAndSetSemantics {},
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "mini-player-track",
                    ) { labels ->
                        Column(Modifier.fillMaxWidth()) {
                            Text(labels.title, color = primary, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(labels.artist, Modifier.padding(top = 2.dp), color = secondary, fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                val action = stringResource(if (state.playing) R.string.pause else R.string.play)
                val playbackState = stringResource(when {
                    !state.enabled -> R.string.mini_player_controls_unavailable
                    state.playing -> R.string.playback_state_playing
                    else -> R.string.playback_state_paused
                })
                IconButton(
                    onClick = { toggle.run() },
                    enabled = state.enabled,
                    modifier = Modifier.width(58.dp).fillMaxHeight().semantics {
                        contentDescription = action
                        stateDescription = playbackState
                    },
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = primary, disabledContentColor = primary.copy(alpha = .45f)),
                ) {
                    Crossfade(state.playing, label = "mini-player-play-pause") { playing ->
                        Icon(painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
                            null, Modifier.size(26.dp))
                    }
                }
            }
        }
    }
}
