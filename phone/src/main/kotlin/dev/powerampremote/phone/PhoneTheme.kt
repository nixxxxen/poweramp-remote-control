// This presentation stays in the same package as the existing Java service contracts.
@file:Suppress("EXPOSED_PACKAGE_PRIVATE_TYPE_FROM_INTERNAL_WARNING")

package dev.powerampremote.phone

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val PhoneBackground = Color(0xff111318)
internal val PhoneCard = Color(0xff1d2027)
internal val PhonePanel = Color(0xff262a33)
private val DefaultAccent = Color(0xffa4ded2)
internal val ScreenPadding = 18.dp
internal val ActionSize = 48.dp
internal val PrimaryPlayerActionSize = 64.dp
internal val PlayerTransportWidth = ActionSize * 4 + PrimaryPlayerActionSize
internal val CardShape = RoundedCornerShape(20.dp)

private val type = Typography().let { baseline ->
    baseline.copy(
        headlineLarge = baseline.headlineLarge.copy(fontSize = 34.sp, lineHeight = 38.sp,
            fontWeight = FontWeight.SemiBold, letterSpacing = (-0.9).sp),
        headlineSmall = baseline.headlineSmall.copy(fontSize = 24.sp, lineHeight = 29.sp,
            fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp),
        titleMedium = baseline.titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        bodyMedium = baseline.bodyMedium.copy(lineHeight = 20.sp, letterSpacing = 0.1.sp),
        labelMedium = baseline.labelMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp)
    )
}

internal object PhoneMotion {
    fun <T> sheet() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 460f)
    fun <T> control() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 720f)
    const val contentMs = 180
}

@Composable
internal fun PhoneTheme(palette: ArtworkPalette, content: @Composable () -> Unit) {
    val scheme = remember(palette) {
        darkColorScheme(
            primary = if (palette == ArtworkPalette.FALLBACK) DefaultAccent else Color(LyricsColors.active(palette)),
            onPrimary = PhoneBackground,
            primaryContainer = PhonePanel,
            onPrimaryContainer = Color(0xffe6f4f1),
            background = PhoneBackground,
            onBackground = Color(0xfff0f1f5),
            surface = PhoneCard,
            onSurface = Color(0xfff0f1f5),
            surfaceContainer = PhonePanel,
            onSurfaceVariant = Color(0xffb7beca),
            outline = Color(0xff555d6c),
            outlineVariant = Color(0xff373e49),
            error = Color(0xffffb4a9)
        )
    }
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}

@Composable
internal fun PhoneIcon(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    Icon(painterResource(icon), null, modifier.size(22.dp), tint)
}

@Composable
internal fun PhoneIconButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean? = null,
    stateLabel: String? = null,
    background: Color = Color.Transparent
) {
    ActionTarget(label, onClick, modifier, enabled, active, stateLabel, background) {
        PhoneIcon(icon, tint = actionColor(enabled, active == true))
    }
}

@Composable
internal fun ActionTarget(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean? = null,
    stateLabel: String? = null,
    background: Color = Color.Transparent,
    size: Dp = ActionSize,
    content: @Composable () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label) {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onClick()
            }
            .semantics {
                contentDescription = label
                active?.let { selected = it }
                stateLabel?.let { stateDescription = it }
            },
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
internal fun actionColor(enabled: Boolean, active: Boolean = false): Color = when {
    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = .38f)
    active -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.onSurface
}

@Composable
internal fun PhoneHeader(
    title: String,
    back: (() -> Unit)? = null,
    large: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (back != null) PhoneIconButton(R.drawable.ic_back, stringResource(R.string.back), back)
        Text(
            title,
            Modifier.weight(1f).padding(start = if (back == null) 8.dp else 2.dp)
                .semantics { heading() },
            style = if (large) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        trailing()
    }
}

@Composable
internal fun PanelMessage(
    label: Int?,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    actionLabel: Int? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        if (label != null) Text(
            stringResource(label),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) { Text(stringResource(actionLabel)) }
        }
    }
}
