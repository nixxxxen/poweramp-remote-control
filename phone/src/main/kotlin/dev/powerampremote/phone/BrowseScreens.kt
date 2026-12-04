// This presentation stays in the same package as the existing Java service contracts.
@file:Suppress("EXPOSED_PACKAGE_PRIVATE_TYPE_FROM_INTERNAL_WARNING")

package dev.powerampremote.phone

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Date

private val rootCategories = listOf(
    LibraryDestination.TRACKS, LibraryDestination.ARTISTS, LibraryDestination.ALBUMS,
    LibraryDestination.FOLDERS, LibraryDestination.PLAYLISTS
)

private val folderCategories = listOf(LibraryDestination.FOLDER_TRACKS, LibraryDestination.SUBFOLDERS)

@Composable
internal fun LibraryScreen(model: PhoneViewModel, connection: ConnectionUi) {
    val browse = model.browse
    val level = browse.library
    val page = level.page
    Column(Modifier.fillMaxSize()) {
        if (browse.hasSelection(false)) {
            SelectionHeader(browse, fromQueue = false, connection)
        } else {
            val sorting = page != null && page.request.isTrackList && browse.capabilities.hasSelectableSort()
            PhoneHeader(
                level.title?.takeIf(String::isNotBlank) ?: stringResource(level.destination.label),
                back = if (browse.canGoBack) model::back else null,
                large = !browse.canGoBack
            ) {
                if (sorting) {
                    val sort = page.request.sort
                    PhoneIconButton(
                        R.drawable.ic_sort,
                        stringResource(R.string.library_sort_by, stringResource(sort.criterion.label())),
                        { model.showDialog(PhoneDialog.SORT) }
                    )
                    PhoneIconButton(
                        if (sort.direction == LibrarySort.Direction.ASCENDING)
                            R.drawable.ic_sort_ascending else R.drawable.ic_sort_descending,
                        stringResource(R.string.library_sort_direction, stringResource(sort.directionLabel())),
                        { browse.changeSort(LibrarySort(sort.criterion, sort.direction.opposite())) },
                        enabled = !sort.isPowerampOrder
                    )
                } else if (!browse.canGoBack) {
                    ConnectionPill(connection, model::openDevice)
                }
            }
        }

        if (page == null) {
            LazyColumn(
                state = level.viewport.state,
                contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (level.destination == LibraryDestination.ROOT && connection.device?.saved != true) {
                    item("pair") {
                        IntroCard(
                            stringResource(R.string.no_player_devices),
                            R.string.pair_new_player, model::openDevice
                        )
                    }
                }
                items(if (level.destination == LibraryDestination.ROOT) rootCategories else folderCategories,
                    key = { it.name }) { category ->
                    CategoryRow(category) { browse.openCategory(category) }
                }
            }
        } else {
            PageList(
                model, connection, page, fromQueue = false,
                more = { browse.pageMore(level) }, retry = { browse.retryPage(level) }
            )
        }
    }
}

@Composable
private fun CategoryRow(type: LibraryDestination, action: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(CardShape).background(PhoneCard)
            .clickable(role = Role.Button, onClick = action)
            .heightIn(min = 70.dp).padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(PhonePanel),
            contentAlignment = Alignment.Center) {
            PhoneIcon(type.icon(), tint = MaterialTheme.colorScheme.primary)
        }
        Text(stringResource(type.label), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        PhoneIcon(R.drawable.ic_chevron, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun LibraryDestination.icon() = when (this) {
    LibraryDestination.ARTISTS -> R.drawable.ic_artist
    LibraryDestination.ALBUMS -> R.drawable.ic_album_placeholder
    LibraryDestination.FOLDERS, LibraryDestination.SUBFOLDERS -> R.drawable.ic_folder
    LibraryDestination.PLAYLISTS -> R.drawable.ic_queue
    else -> R.drawable.ic_nav_player
}

@Composable
internal fun IntroCard(message: String, action: Int, onAction: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(CardShape).background(PhoneCard).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(message, style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onAction) { Text(stringResource(action)) }
    }
}

@Composable
internal fun SearchScreen(model: PhoneViewModel, connection: ConnectionUi) {
    val browse = model.browse
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val keyboardVisible = ime.getBottom(density) > 0
    val selecting = browse.hasSelection(false)
    val result = browse.result
    val hasRows = result?.sections?.any { it.items.isNotEmpty() } == true

    LaunchedEffect(keyboardVisible) { browse.imeChanged(keyboardVisible) }
    DisposableEffect(browse) { onDispose { browse.imeChanged(false) } }

    Column(Modifier.fillMaxSize()) {
        if (selecting) SelectionHeader(browse, false, connection)
        else PhoneHeader(stringResource(R.string.nav_search), large = true) {
            ConnectionPill(connection, model::openDevice)
        }

        OutlinedTextField(
            value = browse.query,
            onValueChange = { if (it.length <= 160) browse.editQuery(it) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 6.dp)
                .focusRequester(focus).onFocusChanged { focused = it.isFocused },
            enabled = !browse.addInFlight && !selecting,
            singleLine = true,
            shape = CardShape,
            placeholder = { Text(stringResource(R.string.library_search_hint)) },
            leadingIcon = { PhoneIcon(R.drawable.ic_nav_search) },
            trailingIcon = if (browse.query.isNotEmpty()) {
                {
                    PhoneIconButton(R.drawable.ic_close, stringResource(R.string.search_clear), {
                        browse.editQuery("")
                        focus.requestFocus()
                        keyboard?.show()
                    }, enabled = !browse.addInFlight && !selecting)
                }
            } else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                browse.submitSearch()
                keyboard?.hide()
            })
        )

        val showHistory = browse.query.isBlank() && focused && keyboardVisible
        if (!connection.connected && browse.query.isNotBlank()) {
            PanelMessage(R.string.library_disconnected)
        }
        LazyColumn(
            state = browse.searchViewport.state,
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 16.dp)
        ) {
            if (showHistory && browse.history.isNotEmpty()) {
                item("history-header") { ListHeading(stringResource(R.string.search_history_title)) }
                items(browse.history, key = { "history:$it" }, contentType = { "history" }) { entry ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)), verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            entry, Modifier.weight(1f)
                                .clickable(role = Role.Button) { browse.chooseHistory(entry) }
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                        PhoneIconButton(R.drawable.ic_close, stringResource(R.string.search_history_remove),
                            { browse.deleteHistory(entry) })
                    }
                }
            } else if (browse.query.isBlank()) {
                if (!connection.connected && !showHistory) item("connection") {
                    PanelMessage(R.string.library_disconnected, actionLabel = R.string.player_devices,
                        onAction = model::openDevice)
                } else item("prompt") { PanelMessage(R.string.library_search_prompt) }
            } else {
                for (type in SearchSection.values()) {
                    val section = result?.section(type) ?: continue
                    if (section.items.isEmpty()) continue
                    item("header:${type.name}") { ListHeading(stringResource(type.label())) }
                    items(section.items, key = { "${type.name}:${it.rowKey()}" }, contentType = { "result" }) { row ->
                        LibraryRow(row, model, connection, fromQueue = false) {
                            if (SearchOriginState.supportsDestination(row)) {
                                keyboard?.hide()
                                focusManager.clearFocus()
                            }
                            model.openLibraryItem(row)
                        }
                    }
                    val continuation = browse.sections.getValue(type)
                    if (section.nextPageToken != null || continuation.loading || continuation.failure != null) {
                        item("more:${type.name}") {
                            val failure = continuation.failure
                            val label = when (failure) {
                                LibraryFailure.PAGE_EXPIRED -> R.string.search_section_reload
                                null -> R.string.search_show_more
                                else -> R.string.search_section_retry
                            }
                            PanelMessage(
                                failure?.label(false),
                                loading = continuation.loading,
                                actionLabel = label.takeIf {
                                    connection.connected && !continuation.loading &&
                                        failure != LibraryFailure.UNSUPPORTED
                                },
                                onAction = { browse.loadSection(type) }
                            )
                        }
                    }
                }
                val failure = browse.searchFailure
                when {
                    !connection.connected -> Unit
                    failure != null -> item("failure") {
                        PanelMessage(failure.label(false),
                            actionLabel = R.string.library_retry.takeIf { failure != LibraryFailure.UNSUPPORTED },
                            onAction = browse::loadSearch)
                    }
                    browse.searchLoading -> item("searching") {
                        PanelMessage(R.string.library_loading, loading = true)
                    }
                    result != null && !hasRows -> item("empty") { PanelMessage(R.string.library_search_empty) }
                }
            }
        }
    }
}

@Composable
private fun ListHeading(title: String) {
    Text(title, Modifier.padding(start = 10.dp, top = 18.dp, bottom = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
internal fun QueueScreen(model: PhoneViewModel, connection: ConnectionUi, active: Boolean) {
    val browse = model.browse
    Column(Modifier.fillMaxSize()) {
        if (browse.hasSelection(true)) SelectionHeader(browse, true, connection)
        else PhoneHeader(stringResource(R.string.queue_title), back = if (active) model::back else null) {
            PhoneIconButton(
                R.drawable.ic_reload, stringResource(R.string.queue_reload_description),
                browse::reloadQueue, enabled = active && connection.connected && !browse.queue.loading && !browse.addInFlight
            )
        }
        val state = model.player.metadata
        if (state?.sourceCategory == RemoteSourceCategory.QUEUE) {
            val formatter = RemoteMetadataFormatter.from(LocalContext.current)
            formatter.source(state)?.let {
                Text(it, Modifier.padding(start = ScreenPadding, end = ScreenPadding, bottom = 6.dp),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        PageList(model, connection, browse.queue, fromQueue = true,
            more = browse::pageQueue, retry = browse::retryQueue, active = active)
    }
}

@Composable
private fun SelectionHeader(browse: BrowseModel, fromQueue: Boolean, connection: ConnectionUi) {
    val count = if (fromQueue) browse.queueSelectionCount else browse.librarySelectionCount
    PhoneHeader(pluralStringResource(R.plurals.selection_count, count, count)) {
        PhoneIconButton(
            R.drawable.ic_queue_add, stringResource(R.string.selection_add_queue_description),
            { browse.add(null, fromQueue) }, enabled = connection.connected && !browse.addInFlight
        )
        PhoneIconButton(R.drawable.ic_close, stringResource(R.string.selection_close_description),
            { browse.clearSelection(fromQueue) }, enabled = !browse.addInFlight)
    }
}

@Composable
private fun PageList(
    model: PhoneViewModel,
    connection: ConnectionUi,
    page: PagedRows,
    fromQueue: Boolean,
    more: () -> Unit,
    retry: () -> Unit,
    active: Boolean = true
) {
    val state = page.viewport.state
    val requestMore by rememberUpdatedState(more)
    if (active && connection.connected) {
        LaunchedEffect(page) {
            snapshotFlow {
                val last = state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                page.canAppend && !page.loading && page.failure == null &&
                    last >= 0 && last >= page.items.size - 5
            }.collect { nearEnd -> if (nearEnd) requestMore() }
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (!connection.connected) {
            PanelMessage(if (fromQueue) R.string.queue_disconnected else R.string.library_disconnected)
        }
        LazyColumn(
            state = state, modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 16.dp)
        ) {
            rows(page.items, model, connection, fromQueue)
            if (connection.connected) item("page-status") {
                if (fromQueue) QueuePageIndicator(page, more, retry)
                else LibraryPageIndicator(page, more, retry)
            }
        }
    }
}

private fun LazyListScope.rows(
    rows: List<LibraryItem>,
    model: PhoneViewModel,
    connection: ConnectionUi,
    fromQueue: Boolean
) {
    items(rows, key = { it.rowKey() }, contentType = { if (it.underlyingId == null) "container" else "track" }) { item ->
        LibraryRow(item, model, connection, fromQueue) {
            if (fromQueue) item.playTarget?.let { model.browse.play(it, fromQueue = true) }
            else model.openLibraryItem(item)
        }
    }
}

@Composable
private fun LibraryPageIndicator(page: PagedRows, more: () -> Unit, retry: () -> Unit) {
    val failure = page.failure
    when {
        failure != null -> PanelMessage(failure.label(false),
            actionLabel = when (failure) {
                LibraryFailure.UNSUPPORTED -> null
                LibraryFailure.PAGE_EXPIRED -> R.string.library_reload
                else -> R.string.library_retry
            }, onAction = retry)
        page.loading -> PanelMessage(R.string.library_loading.takeIf { page.items.isEmpty() }, loading = true)
        page.initialized && page.items.isEmpty() -> PanelMessage(R.string.library_empty)
        page.truncated -> PanelMessage(R.string.library_truncated)
        page.canAppend -> PanelMessage(null, actionLabel = R.string.library_more, onAction = more)
    }
}

@Composable
private fun QueuePageIndicator(page: PagedRows, more: () -> Unit, retry: () -> Unit) {
    val state = QueuePresentationPolicy.resolve(true, page.initialized, page.loading, page.items.size,
        page.canAppend, page.truncated, page.failure)
    val label = when (state.message) {
        QueuePresentationPolicy.Message.NONE -> null
        QueuePresentationPolicy.Message.LOADING -> R.string.queue_loading
        QueuePresentationPolicy.Message.EMPTY -> R.string.queue_empty
        QueuePresentationPolicy.Message.INCOMPLETE -> R.string.queue_incomplete
        else -> page.failure?.label(true) ?: R.string.queue_error
    }
    val action = when (state.action) {
        QueuePresentationPolicy.Action.LOAD_MORE -> R.string.queue_more
        QueuePresentationPolicy.Action.RETRY -> R.string.queue_retry
        QueuePresentationPolicy.Action.RELOAD -> R.string.queue_reload
        QueuePresentationPolicy.Action.NONE -> null
    }
    if (label != null || state.progressVisible || action != null) {
        PanelMessage(label, loading = state.progressVisible, actionLabel = action,
            onAction = if (state.action == QueuePresentationPolicy.Action.LOAD_MORE) more else retry)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryRow(
    item: LibraryItem,
    model: PhoneViewModel,
    connection: ConnectionUi,
    fromQueue: Boolean,
    open: () -> Unit
) {
    val browse = model.browse
    val current by remember(item, browse) { derivedStateOf {
        CurrentTrackMatcher.matches(browse.confirmedState, item)
    } }
    val selecting = browse.hasSelection(fromQueue)
    val selected = browse.isSelected(item, fromQueue)
    val canAdd = browse.canAdd(item)
    val mutable = connection.connected && !browse.addInFlight
    val tap = TrackRowInteractionPolicy.tap(selecting, canAdd, mutable)
    val hold = TrackRowInteractionPolicy.longPress(canAdd, mutable)
    val title = item.title?.takeIf(String::isNotBlank) ?: stringResource(R.string.library_unknown_item)
    val subtitle = remember(item) {
        listOfNotNull(item.artist, item.album).filter(String::isNotBlank).distinct().joinToString(" · ")
    }
    val detail = rowDetail(item, fromQueue)
    val status = when {
        current && fromQueue -> stringResource(R.string.queue_current_entry)
        current -> stringResource(R.string.library_current_track)
        else -> null
    }
    val tint by animateColorAsState(
        when {
            selected -> PhonePanel
            current -> MaterialTheme.colorScheme.primary.copy(alpha = .09f)
            else -> Color.Transparent
        }, label = "row selection"
    )
    val haptic = LocalHapticFeedback.current
    val canOpen = if (item.underlyingId != null) mutable && item.playTarget != null else !browse.addInFlight

    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(15.dp)).background(tint),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier.weight(1f)
                .combinedClickable(
                    enabled = tap != TrackRowInteractionPolicy.Action.NONE && canOpen,
                    role = Role.Button,
                    onLongClick = if (hold == TrackRowInteractionPolicy.Action.TOGGLE_SELECTION) {
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            browse.toggle(item, fromQueue)
                        }
                    } else null,
                    onClick = {
                        if (tap == TrackRowInteractionPolicy.Action.TOGGLE_SELECTION) browse.toggle(item, fromQueue)
                        else if (tap == TrackRowInteractionPolicy.Action.OPEN) open()
                    }
                )
                .semantics { status?.let { stateDescription = it } }
                .heightIn(min = 68.dp).padding(start = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RowArtwork(item, model.runtime, connection, selected, current)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (!selecting && canAdd && mutable) {
            TrackMenu { browse.add(item, fromQueue) }
        } else if (item.underlyingId == null) {
            PhoneIcon(R.drawable.ic_chevron, modifier = Modifier.padding(horizontal = 12.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Spacer(Modifier.size(10.dp))
        }
    }
}

@Composable
private fun TrackMenu(add: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        PhoneIconButton(R.drawable.ic_more_vert, stringResource(R.string.track_actions_description),
            { open = true })
        DropdownMenu(open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.add_to_queue)) },
                leadingIcon = { PhoneIcon(R.drawable.ic_queue_add) },
                onClick = { open = false; add() }
            )
        }
    }
}

@Composable
private fun rowDetail(item: LibraryItem, fromQueue: Boolean): String {
    val context = LocalContext.current
    val date = remember(item, context) {
        item.dateAddedEpochSeconds?.takeIf { it in 0..Long.MAX_VALUE / 1000 }?.let {
            android.text.format.DateFormat.getDateFormat(context).format(Date(it * 1000))
        }
    }
    val parts = mutableListOf<String>()
    item.trackCount?.let { parts.add(pluralStringResource(R.plurals.library_track_count, it, it)) }
    item.durationMilliseconds?.let { parts.add(TimeFormatter.formatSeconds(
        (it / 1000L).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt())) }
    if (!fromQueue) {
        date?.let { parts.add(stringResource(R.string.library_date_added, it)) }
        item.playCount?.let { parts.add(pluralStringResource(R.plurals.library_play_count,
            it.coerceIn(0, Int.MAX_VALUE.toLong()).toInt(), it)) }
    }
    return parts.joinToString(" · ")
}

@Composable
private fun RowArtwork(item: LibraryItem, runtime: PhoneRuntime, connection: ConnectionUi,
                       selected: Boolean, current: Boolean) {
    var bitmap by remember(item.artworkPath, item.representativeType(), item.id, connection.serverId) {
        mutableStateOf<Bitmap?>(null)
    }
    DisposableEffect(item, connection.bindingEpoch, connection.generation, connection.connected, connection.serverId) {
        val binder = runtime.binder
        var valid = true
        if (binder != null && connection.connected) {
            if (item.underlyingId != null) {
                val key = binder.libraryArtworkKey(item.artworkPath)
                binder.cachedLibraryArtwork(key)?.let { bitmap = it }
                if (bitmap == null && key != null) {
                    binder.requestLibraryArtwork(item.artworkPath) { generation, delivered, image, _ ->
                        if (valid && binder === runtime.binder && generation == binder.libraryConnectionGeneration()
                            && key == delivered && image != null) bitmap = image
                    }
                }
            } else {
                val key = binder.representativeArtworkKey(item.representativeType(), item.id)
                binder.cachedRepresentativeArtwork(key)?.let { bitmap = it }
                if (bitmap == null && key != null) {
                    binder.requestRepresentativeArtwork(key) { generation, delivered, image ->
                        if (valid && binder === runtime.binder && generation == binder.libraryConnectionGeneration()
                            && key == delivered && image != null) bitmap = image
                    }
                }
            }
        }
        onDispose { valid = false }
    }

    Box(Modifier.size(52.dp).clip(RoundedCornerShape(11.dp)).background(PhonePanel),
        contentAlignment = Alignment.Center) {
        val artwork = bitmap
        if (artwork != null) {
            Image(remember(artwork) { artwork.asImageBitmap() }, null, Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop)
        } else {
            PhoneIcon(
                when (item.type) {
                    "folder" -> R.drawable.ic_folder
                    "artist" -> R.drawable.ic_artist
                    "playlist" -> R.drawable.ic_queue
                    else -> R.drawable.ic_album_placeholder
                }, tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (selected || current) {
            Box(
                Modifier.align(Alignment.BottomEnd).padding(3.dp).size(20.dp)
                    .clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                PhoneIcon(if (selected) R.drawable.ic_check else R.drawable.ic_play,
                    modifier = Modifier.size(14.dp), tint = PhoneBackground)
            }
        }
    }
}

private fun LibraryItem.rowKey() = when (type) {
    "queue_entry" -> "queue:$entryId"
    "playlist_entry" -> "playlist:$parentId:$entryId"
    else -> "$type:$id"
}

private fun SearchSection.label() = when (this) {
    SearchSection.TRACKS -> R.string.search_section_tracks
    SearchSection.ARTISTS -> R.string.search_section_artists
    SearchSection.ALBUMS -> R.string.search_section_albums
}

internal fun LibrarySort.Criterion.label() = when (this) {
    LibrarySort.Criterion.DEFAULT -> R.string.library_sort_default
    LibrarySort.Criterion.TITLE -> R.string.library_sort_title
    LibrarySort.Criterion.ALBUM -> R.string.library_sort_album
    LibrarySort.Criterion.ARTIST -> R.string.library_sort_artist
    LibrarySort.Criterion.DURATION -> R.string.library_sort_duration
    LibrarySort.Criterion.DATE_ADDED -> R.string.library_sort_date_added
    LibrarySort.Criterion.PLAY_COUNT -> R.string.library_sort_play_count
}

private fun LibrarySort.directionLabel(): Int {
    val ascending = direction == LibrarySort.Direction.ASCENDING
    return when (criterion) {
        LibrarySort.Criterion.DEFAULT -> R.string.library_sort_direction_poweramp
        LibrarySort.Criterion.DURATION -> if (ascending) R.string.library_sort_shortest else R.string.library_sort_longest
        LibrarySort.Criterion.DATE_ADDED -> if (ascending) R.string.library_sort_oldest else R.string.library_sort_newest
        LibrarySort.Criterion.PLAY_COUNT -> if (ascending) R.string.library_sort_least_played else R.string.library_sort_most_played
        else -> if (ascending) R.string.library_sort_a_to_z else R.string.library_sort_z_to_a
    }
}
