package dev.powerampremote.phone

import android.content.Context
import android.util.AttributeSet
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class ComposeQueueHeader @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null,
) : AbstractComposeView(context, attrs) {
    private data class Header(val count: Int, val connected: Boolean, val adding: Boolean)

    private var header by mutableStateOf(Header(0, false, false))
    private var onBack = Runnable {}
    private var onReload = Runnable {}
    private var onAdd = Runnable {}
    private var onClear = Runnable {}

    init { setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed) }

    fun initialize(back: Runnable, reload: Runnable, add: Runnable, clear: Runnable) {
        onBack = back
        onReload = reload
        onAdd = add
        onClear = clear
    }

    fun render(count: Int, connected: Boolean, adding: Boolean) {
        header = Header(count, connected, adding)
    }

    @Composable
    override fun Content() {
        val accent = colorResource(R.color.accent)
        MaterialTheme(colorScheme = darkColorScheme(primary = accent)) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Action(R.drawable.ic_back, R.string.back, true, onBack)
                AnimatedContent(
                    targetState = header.count,
                    contentKey = { it > 0 },
                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "queue-mode",
                ) { count ->
                    Text(
                        text = if (count > 0) stringResource(R.string.selection_count, count)
                            else stringResource(R.string.queue_title),
                        color = colorResource(R.color.text_primary),
                        fontSize = if (count > 0) 18.sp else 23.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (header.count == 0) {
                    Action(R.drawable.ic_reload, R.string.queue_reload_description, header.connected, onReload)
                } else {
                    Action(R.drawable.ic_queue_add, R.string.selection_add_queue_description,
                        header.connected && !header.adding, onAdd)
                    Action(R.drawable.ic_close, R.string.selection_close_description, !header.adding, onClear)
                }
            }
        }
    }

    @Composable
    private fun Action(icon: Int, description: Int, enabled: Boolean, action: Runnable) {
        val tint = colorResource(R.color.text_primary)
        IconButton(
            onClick = { action.run() },
            modifier = Modifier.size(48.dp),
            enabled = enabled,
            colors = IconButtonDefaults.iconButtonColors(
                contentColor = tint,
                disabledContentColor = tint.copy(alpha = .38f),
            ),
        ) {
            Icon(painterResource(icon), stringResource(description), Modifier.size(24.dp))
        }
    }
}
