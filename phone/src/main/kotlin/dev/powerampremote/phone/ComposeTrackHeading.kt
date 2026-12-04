package dev.powerampremote.phone

import android.content.Context
import android.util.AttributeSet
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Stable track labels; playback progress, art loading, and route state never drive this animation. */
class ComposeTrackHeading @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null,
) : AbstractComposeView(context, attrs) {
    private data class Labels(val title: String, val artist: String, val album: String)
    private var labels by mutableStateOf(Labels(
        context.getString(R.string.waiting_title), context.getString(R.string.waiting_artist),
        context.getString(R.string.waiting_album),
    ))

    init { setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed) }

    fun render(title: CharSequence, artist: CharSequence, album: CharSequence) {
        labels = Labels(title.toString(), artist.toString(), album.toString())
    }

    @Composable
    override fun Content() {
        AnimatedContent(
            targetState = labels,
            modifier = Modifier.fillMaxWidth(),
            transitionSpec = {
                (fadeIn(tween(190)) + slideInVertically(tween(210)) { it / 6 }) togetherWith
                    (fadeOut(tween(135)) + slideOutVertically(tween(180)) { -it / 8 })
            },
            label = "player-track-labels",
        ) { value ->
            Column(Modifier.fillMaxWidth()) {
                Text(value.title, Modifier.fillMaxWidth(), colorResource(R.color.text_primary), fontSize = 19.sp,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 24.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(value.artist, Modifier.fillMaxWidth().padding(top = 2.dp),
                    colorResource(R.color.text_secondary), fontSize = 14.sp, textAlign = TextAlign.Center,
                    lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(value.album, Modifier.fillMaxWidth(), colorResource(R.color.text_secondary), fontSize = 12.sp,
                    textAlign = TextAlign.Center, lineHeight = 15.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
