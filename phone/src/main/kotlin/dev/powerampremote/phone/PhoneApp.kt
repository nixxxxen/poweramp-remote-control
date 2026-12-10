package dev.powerampremote.phone

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.min
import kotlin.math.roundToInt

internal class PlayerGeometry {
    var origin by mutableStateOf(Offset.Zero)
    var miniCard by mutableStateOf<Rect?>(null)
    var miniCover by mutableStateOf<Rect?>(null)
    var fullCover by mutableStateOf<Rect?>(null)

    fun sheet(width: Float, height: Float, progress: Float, miniVisible: Boolean): Rect {
        val start = if (miniVisible) miniCard?.translate(-origin) else null
        return mixRect(start ?: Rect(0f, height, width, height), Rect(0f, 0f, width, height), progress)
    }

    fun artwork(width: Int, height: Int, progress: Float, textMode: Float, miniVisible: Boolean): Rect {
        val collapsed = if (miniVisible) miniCover?.translate(-origin) else null
        val expanded = fullCover?.translate(-origin)
        val start = collapsed ?: Rect(width / 2f, height.toFloat(), width / 2f, height.toFloat())
        val end = expanded ?: start
        val center = Offset(mix(start.center.x, end.center.x, progress), mix(start.center.y, end.center.y, progress))
        val side = mix(start.width, end.width, progress) * (1f - textMode * progress * .08f)
        val radius = side.coerceIn(0f, min(width, height).toFloat()) / 2
        return Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius)
    }

    private fun mixRect(start: Rect, end: Rect, fraction: Float) = Rect(
        mix(start.left, end.left, fraction), mix(start.top, end.top, fraction),
        mix(start.right, end.right, fraction), mix(start.bottom, end.bottom, fraction)
    )
}

@Composable
internal fun PhoneApp(model: PhoneViewModel, activity: MainActivity) {
    val connection by model.runtime.connection.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val message = model.message
    val currentMessage = message?.let { stringResource(it.label, *it.args.toTypedArray()) }
    LaunchedEffect(message) {
        if (message != null && currentMessage != null) {
            snackbar.showSnackbar(currentMessage)
            model.consumeMessage(message)
        }
    }

    BackHandler(enabled = model.backTarget != BackLayer.EXIT, onBack = model::back)
    PhoneTheme(model.player.palette) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground
        ) {
            Box(
                Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                    .imePadding()
            ) {
                PhoneScene(model, activity, connection)
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)
                    .padding(start = ScreenPadding, end = ScreenPadding, bottom = 12.dp))
            }
        }
        PhoneDialogs(model, activity)
    }
}

@Composable
private fun PhoneScene(model: PhoneViewModel, activity: MainActivity, connection: ConnectionUi) {
    val player = model.player
    val geometry = remember { PlayerGeometry() }
    val miniVisible = player.controls.hasTrack || connection.device?.saved == true
    val expansion = animateFloatAsState(if (model.playerOpen) 1f else 0f, PhoneMotion.sheet(),
        label = "player expansion")
    val presentFull by remember(expansion) { derivedStateOf { expansion.value > .001f } }
    val fullyOpen by remember(expansion) { derivedStateOf { expansion.value > .999f } }
    val coverMode = animateFloatAsState(if (player.lyricsVisible) 0f else 1f, PhoneMotion.control(),
        label = "artwork lyrics handoff")
    val coverVisible by remember(expansion, coverMode) {
        derivedStateOf { expansion.value < .999f || coverMode.value > .005f }
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val defocus: () -> Unit = { keyboard?.hide(); focus.clearFocus() }
    val secondary = model.secondary
    val fullActive = model.playerOpen && !model.queueOpen && secondary == null && model.dialog == null

    LaunchedEffect(model.playerOpen, secondary) {
        if (model.playerOpen || secondary != null) defocus()
    }
    LaunchedEffect(secondary, connection.status) {
        if (secondary == SecondaryScreen.DEVICES &&
            connection.status == RemoteClientController.Status.DIRECT_PERMISSION_REQUIRED) {
            activity.offerDirectPermission()
        }
    }
    LaunchedEffect(fullActive) { if (!fullActive) player.cancelSeekDrag() }

    Box(Modifier.fillMaxSize().clipToBounds().onGloballyPositioned { geometry.origin = it.positionInRoot() }) {
        val browseHidden = model.playerOpen || secondary != null
        val baseA11y = if (browseHidden) Modifier.semantics { hideFromAccessibility() } else Modifier
        val savedTabs = rememberSaveableStateHolder()
        Column(Modifier.fillMaxSize().then(baseA11y)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (!fullyOpen && secondary == null) {
                    AnimatedContent(
                        targetState = model.tab,
                        transitionSpec = {
                            val direction = TabTransitionPolicy.direction(initialState.ordinal, targetState.ordinal)
                            (fadeIn(tween(PhoneMotion.contentMs)) +
                                slideInHorizontally(tween(PhoneMotion.contentMs)) {
                                    TabTransitionPolicy.incomingOffset(direction, it / 12).roundToInt()
                                }).togetherWith(fadeOut(tween(110)) +
                                    slideOutHorizontally(tween(PhoneMotion.contentMs)) {
                                        TabTransitionPolicy.outgoingOffset(direction, it / 14).roundToInt()
                                    })
                        },
                        label = "browsing destination"
                    ) { tab ->
                        savedTabs.SaveableStateProvider(tab.name) {
                            when (tab) {
                                PhoneTab.LIBRARY -> LibraryScreen(model, connection)
                                PhoneTab.SEARCH -> SearchScreen(model, connection)
                                PhoneTab.SETTINGS -> SettingsScreen(model)
                            }
                        }
                    }
                }
            }

            if (miniVisible) {
                MiniDock(player, connection, geometry, expansion, {
                    defocus()
                    model.openPlayer()
                })
            }
            NavigationBar(model.tab) {
                defocus()
                model.selectTab(it)
            }
        }

        if (presentFull || model.playerOpen) {
            PlayerBackdrop(player.palette, geometry, expansion, miniVisible, Modifier.matchParentSize())
            Box(
                Modifier.matchParentSize().pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
            )
            FullPlayer(model, connection, geometry, fullActive, Modifier.matchParentSize()
                .drawWithContent {
                    val frame = geometry.sheet(size.width, size.height, expansion.value.coerceIn(0f, 1f), miniVisible)
                    clipRect(frame.left, frame.top, frame.right, frame.bottom) { this@drawWithContent.drawContent() }
                }
                .graphicsLayer { alpha = ((expansion.value - .27f) / .64f).coerceIn(0f, 1f) }
                .then(if (fullActive) Modifier else Modifier.semantics { hideFromAccessibility() })
            )
        }

        if (coverVisible && (miniVisible || presentFull || model.playerOpen)) {
            SharedArtwork(
                player, geometry, expansion, coverMode, miniVisible,
                swipeEnabled = fullActive && fullyOpen && !player.lyricsVisible && player.trackReady,
                describeArtwork = fullActive && !player.lyricsVisible,
                modifier = Modifier.matchParentSize()
            )
        }

        QueueOverlay(model, connection, Modifier.matchParentSize())
        if (secondary != null) {
            Surface(Modifier.fillMaxSize(), color = PhoneBackground) {
                when (secondary) {
                    SecondaryScreen.DEVICES -> PlayerDevicesScreen(model, activity, connection)
                    SecondaryScreen.ABOUT -> AboutScreen(model, activity)
                }
            }
        }

        if ((model.playerOpen || presentFull) && secondary == null && !model.queueOpen) {
            PlayerFrameSampling(player)
        }
    }
}

@Composable
private fun NavigationBar(selected: PhoneTab, select: (PhoneTab) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(PhoneBackground).padding(horizontal = 10.dp, vertical = 4.dp)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PhoneTab.entries.forEach { tab ->
            val active = tab == selected
            val color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            val capsule = animateColorAsState(
                if (active) color.copy(alpha = .14f) else Color.Transparent, label = "tab selection"
            )
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                    .selectable(selected = active, role = Role.Tab) { select(tab) }
                    .heightIn(min = 60.dp).padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(Modifier.width(54.dp).height(29.dp).background(capsule.value, CircleShape),
                    contentAlignment = Alignment.Center) {
                    PhoneIcon(tab.icon, tint = color)
                }
                Text(stringResource(tab.label), color = color, style = MaterialTheme.typography.labelMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun MiniDock(player: PlayerModel, connection: ConnectionUi, geometry: PlayerGeometry,
                     expansion: State<Float>, open: () -> Unit) {
    val metadata = player.metadata
    val title = if (metadata != null) metadata.title?.takeIf(String::isNotBlank)
        ?: stringResource(R.string.unknown_title) else stringResource(R.string.waiting_title)
    val artist = metadata?.artist?.takeIf(String::isNotBlank)
    val description = stringResource(R.string.mini_player_open_description)
    val tint = MaterialTheme.colorScheme.primary
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp)) {
        Row(
            Modifier.fillMaxWidth().onGloballyPositioned { geometry.miniCard = it.sceneRect() }
                .clip(CardShape).background(lerp(PhoneCard, tint, .08f)).heightIn(min = 66.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier.weight(1f).align(Alignment.CenterVertically)
                    .clickable(role = Role.Button, onClickLabel = description, onClick = open)
                    .padding(start = 9.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(48.dp).onGloballyPositioned { geometry.miniCover = it.sceneRect() })
                Column(
                    Modifier.weight(1f).padding(horizontal = 12.dp)
                        .graphicsLayer { alpha = (1f - 3.2f * expansion.value).coerceIn(0f, 1f) }
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    val subtitle = if (connection.connected) artist else stringResource(R.string.connection_indicator_disconnected)
                    if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(Modifier.padding(end = 4.dp)
                .graphicsLayer { alpha = (1f - 3.2f * expansion.value).coerceIn(0f, 1f) }) {
                PlayButton(player, connection, large = false)
            }
        }
    }
}

@Composable
private fun PlayerBackdrop(palette: ArtworkPalette, geometry: PlayerGeometry, progress: State<Float>,
                           hasMini: Boolean, modifier: Modifier) {
    val top = animateColorAsState(Color(PhonePaletteColors.backdropTop(palette)),
        tween(380), label = "artwork background")
    val center = animateColorAsState(Color(PhonePaletteColors.backdropCenter(palette)),
        tween(380), label = "artwork secondary color")
    Canvas(modifier) {
        val value = progress.value.coerceIn(0f, 1f)
        if (value > .001f) {
            val rect = geometry.sheet(size.width, size.height, value, hasMini)
            val brush = Brush.verticalGradient(
                0f to Color(PhonePaletteColors.boundBackdrop(top.value.toArgb())),
                .65f to Color(PhonePaletteColors.boundBackdrop(center.value.toArgb())),
                1f to PhoneBackground,
                startY = rect.top, endY = rect.bottom
            )
            drawRoundRect(brush, rect.topLeft, rect.size, CornerRadius(mix(20.dp.toPx(), 0f, value)))
        }
    }
}

@Composable
private fun SharedArtwork(
    player: PlayerModel,
    geometry: PlayerGeometry,
    expansion: State<Float>,
    artworkMode: State<Float>,
    miniVisible: Boolean,
    swipeEnabled: Boolean,
    describeArtwork: Boolean,
    modifier: Modifier
) {
    val description = stringResource(R.string.album_art_description)
    Layout(modifier = modifier, content = {
        CoverGesture(
            player, swipeEnabled, alpha = {
                mix(1f, artworkMode.value.coerceIn(0f, 1f), expansion.value.coerceIn(0f, 1f))
            },
            modifier = Modifier.graphicsLayer {
                val value = expansion.value.coerceIn(0f, 1f)
                clip = true
                shape = RoundedCornerShape(mix(13f, 24f, value).dp)
            }.then(if (describeArtwork) Modifier.semantics { contentDescription = description } else Modifier)
        )
    }) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val rect = geometry.artwork(width, height, expansion.value.coerceIn(0f, 1f),
            1f - artworkMode.value.coerceIn(0f, 1f), miniVisible)
        val square = rect.width.roundToInt()
        val cover = measurables.single().measure(Constraints.fixed(square, square))
        layout(width, height) { cover.place(rect.left.roundToInt(), rect.top.roundToInt()) }
    }
}

@Composable
private fun CoverGesture(player: PlayerModel, enabled: Boolean, alpha: () -> Float, modifier: Modifier) {
    val haptic = LocalHapticFeedback.current
    val allowed by rememberUpdatedState(enabled)
    var dragging by remember { mutableStateOf(false) }
    var dx by remember { mutableFloatStateOf(0f) }
    var neighbor by remember { mutableStateOf<ArtworkPresentationStore.Entry?>(null) }
    var resolveDirection by remember { mutableStateOf<CoverDirection?>(null) }
    LaunchedEffect(dragging) {
        if (!dragging && dx != 0f) {
            animate(dx, 0f, animationSpec = PhoneMotion.sheet()) { value, _ -> dx = value }
            neighbor = null
            resolveDirection = null
        }
    }
    val dragArea = if (!enabled) Modifier else Modifier.pointerInput(player) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val gesture = ArtworkSwipeGesture(down.position.x, down.position.y, size.width.toFloat(),
                viewConfiguration.touchSlop)
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val pointer = event.changes.find { it.id == down.id } ?: break
                    val count = event.changes.count { it.pressed || it.previousPressed }
                    if (pointer.isConsumed || count != 1 || !allowed) break
                    if (!pointer.pressed) {
                        val finish = gesture.finish(pointer.position.x, pointer.position.y, count, allowed)
                        if (finish.performHaptic) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        if (finish.committed) player.navigateTrack(finish.direction, NavigationSource.SWIPE)
                        break
                    }
                    val move = gesture.move(pointer.position.x, pointer.position.y, count, allowed)
                    if (move.cancelled) break
                    if (move.trackingHorizontal) {
                        pointer.consume()
                        dragging = true
                        val direction = if (move.translationX < 0f) CoverDirection.NEXT else CoverDirection.PREVIOUS
                        if (direction != resolveDirection) {
                            resolveDirection = direction
                            neighbor = player.cachedNeighbor(direction)
                        }
                        dx = if (neighbor == null) {
                            ArtworkTransitionGeometry.rubberBandTranslation(move.translationX, size.width.toFloat())
                        } else move.translationX
                        if (move.performHaptic) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    }
                }
            } finally {
                dragging = false
            }
        }
    }
    Box(modifier.fillMaxSize().then(dragArea).clipToBounds().graphicsLayer { this.alpha = alpha() }) {
        if (neighbor != null) {
            val bitmap = neighbor?.artwork
            val ahead = resolveDirection == CoverDirection.NEXT
            Box(Modifier.fillMaxSize().graphicsLayer {
                translationX = dx + if (ahead) size.width else -size.width
            }) { CoverBitmap(bitmap) }
        }
        Box(Modifier.fillMaxSize().graphicsLayer { translationX = dx }) {
            AnimatedContent(
                targetState = player.cover,
                contentKey = { it.identity },
                transitionSpec = {
                    val next = targetState
                    val direction = when (next.direction) {
                        CoverDirection.NEXT -> 1
                        CoverDirection.PREVIOUS -> -1
                        CoverDirection.NEUTRAL -> 0
                    }
                    if (!next.animate) fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                    else (fadeIn(tween(PhoneMotion.contentMs)) +
                        slideInHorizontally(PhoneMotion.control()) { direction * it / 5 })
                        .togetherWith(fadeOut(tween(150)) +
                            slideOutHorizontally(PhoneMotion.control()) { -direction * it / 6 })
                },
                label = "cover change"
            ) { frame -> CoverBitmap(frame.bitmap) }
        }
    }
}

@Composable
private fun CoverBitmap(bitmap: android.graphics.Bitmap?) {
    Box(Modifier.fillMaxSize().background(PhonePanel), contentAlignment = Alignment.Center) {
        if (bitmap == null) PhoneIcon(R.drawable.ic_artwork, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        else Image(remember(bitmap) { bitmap.asImageBitmap() }, null, Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop)
    }
}

@Composable
private fun QueueOverlay(model: PhoneViewModel, connection: ConnectionUi, modifier: Modifier) {
    val visible = model.queueOpen
    val scrim = animateFloatAsState(if (visible) .56f else 0f, PhoneMotion.sheet(), label = "queue scrim")
    val title = stringResource(R.string.queue_title)
    val panelShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    var dragging by remember { mutableStateOf(false) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(dragging, visible) {
        if (!dragging && dragOffset > 0f) {
            animate(dragOffset, 0f, animationSpec = PhoneMotion.sheet()) { value, _ -> dragOffset = value }
        }
    }
    BoxWithConstraints(modifier) {
        Canvas(Modifier.matchParentSize()) { drawRect(Color.Black.copy(alpha = scrim.value.coerceIn(0f, 1f))) }
        if (visible) {
            Box(
                Modifier.matchParentSize().clickable(
                    enabled = model.secondary == null, interactionSource = null,
                    indication = null, onClickLabel = stringResource(R.string.back), onClick = model::back
                ).semantics { hideFromAccessibility() }
            )
        }
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .fillMaxHeight(if (maxHeight < 450.dp) .95f else .88f),
            enter = slideInVertically(PhoneMotion.sheet()) { it },
            exit = slideOutVertically(PhoneMotion.sheet()) { it }
        ) {
            Surface(
                Modifier.fillMaxSize().graphicsLayer { translationY = dragOffset.coerceAtLeast(0f) }
                    .then(if (visible && model.secondary == null) Modifier else Modifier.semantics { hideFromAccessibility() })
                    .semantics { paneTitle = title },
                shape = panelShape,
                color = lerp(PhoneCard, Color(model.player.palette.colorAt(0)), .15f)
            ) {
                Column(Modifier.fillMaxSize()) {
                    QueueHandle(
                        onStart = { dragging = true },
                        onDelta = { dragOffset = (dragOffset + it).coerceAtLeast(0f) },
                        onEnd = { threshold, commit ->
                            if (visible && commit && dragOffset >= threshold) model.back()
                            dragging = false
                        }
                    )
                    QueueScreen(model, connection, visible && model.secondary == null)
                }
            }
        }
    }
}

@Composable
private fun QueueHandle(onStart: () -> Unit, onDelta: (Float) -> Unit, onEnd: (Float, Boolean) -> Unit) {
    val begin by rememberUpdatedState(onStart)
    val delta by rememberUpdatedState(onDelta)
    val end by rememberUpdatedState(onEnd)
    Box(
        Modifier.fillMaxWidth().height(22.dp).pointerInput(Unit) {
            val threshold = 52.dp.toPx()
            detectVerticalDragGestures(
                onDragStart = { begin() },
                onDragEnd = { end(threshold, true) },
                onDragCancel = { end(threshold, false) },
                onVerticalDrag = { change, amount -> change.consume(); delta(amount) }
            )
        },
        contentAlignment = Alignment.Center
    ) {
        Spacer(Modifier.size(34.dp, 4.dp).background(MaterialTheme.colorScheme.outline, CircleShape))
    }
}

private fun mix(start: Float, end: Float, progress: Float) = start + (end - start) * progress
