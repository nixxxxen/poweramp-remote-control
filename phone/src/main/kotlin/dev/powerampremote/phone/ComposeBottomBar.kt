package dev.powerampremote.phone

import android.content.Context
import android.util.AttributeSet
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.util.function.IntConsumer

/** Fixed presentation-only tab chrome; BottomNavigation remains the router and transition gate. */
class ComposeBottomBar @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null,
) : AbstractComposeView(context, attrs) {
    private var selected by mutableIntStateOf(0)
    private var onTab = IntConsumer {}

    init { setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed) }

    fun bind(selectedIndex: Int, onTabSelected: IntConsumer) {
        onTab = onTabSelected
        selected = selectedIndex
    }

    @Composable
    override fun Content() {
        val surface = colorResource(R.color.surface)
        val accent = colorResource(R.color.accent)
        MaterialTheme(colorScheme = darkColorScheme(primary = accent, surface = surface)) {
            Row(
                Modifier.fillMaxSize().background(surface).padding(horizontal = 4.dp)
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (i in Icons.indices) {
                    val active = i == selected
                    val tint by animateColorAsState(
                        if (active) accent else colorResource(R.color.text_secondary),
                        label = "tab-tint",
                    )
                    val scale by animateFloatAsState(
                        if (active) 1f else .88f,
                        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                        label = "tab-indicator-scale",
                    )
                    val plate by animateColorAsState(
                        if (active) accent.copy(alpha = .14f) else Color.Transparent,
                        label = "tab-indicator",
                    )
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp))
                            .selectable(selected = active, role = Role.Tab, onClick = { onTab.accept(i) }),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(54.dp, 32.dp).graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }.background(plate, RoundedCornerShape(14.dp)))
                        Icon(
                            painterResource(Icons[i]), stringResource(Labels[i]),
                            Modifier.size(24.dp), tint = tint,
                        )
                    }
                }
            }
        }
    }

    private companion object {
        val Icons = intArrayOf(R.drawable.ic_nav_player, R.drawable.ic_nav_library,
            R.drawable.ic_nav_search, R.drawable.ic_nav_settings)
        val Labels = intArrayOf(R.string.nav_player, R.string.nav_library,
            R.string.nav_search, R.string.nav_settings)
    }
}
