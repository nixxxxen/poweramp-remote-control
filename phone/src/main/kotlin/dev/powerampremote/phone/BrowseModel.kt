// This presentation stays in the same package as the existing Java service contracts.
@file:Suppress("EXPOSED_PACKAGE_PRIVATE_TYPE_FROM_INTERNAL_WARNING")

package dev.powerampremote.phone

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

internal typealias LibraryFailure = RemoteClientController.LibraryFailure
internal typealias SearchSection = CategorizedSearchResult.SectionType

internal enum class LibraryDestination(val label: Int) {
    ROOT(R.string.nav_library),
    TRACKS(R.string.library_all_tracks),
    ARTISTS(R.string.library_artists),
    ALBUMS(R.string.library_albums),
    FOLDERS(R.string.library_folders),
    PLAYLISTS(R.string.library_playlists),
    FOLDER(R.string.library_folders),
    FOLDER_TRACKS(R.string.library_folder_tracks),
    SUBFOLDERS(R.string.library_subfolders),
    ARTIST_TRACKS(R.string.library_artists),
    ARTIST_MEMBERS(R.string.library_artists),
    ALBUM_TRACKS(R.string.library_albums),
    PLAYLIST_TRACKS(R.string.library_playlists);

    fun request(id: Long): LibraryRequest? = when (this) {
        ROOT, FOLDER -> null
        TRACKS -> LibraryRequest.tracks()
        ARTISTS -> LibraryRequest.artists()
        ALBUMS -> LibraryRequest.albums()
        FOLDERS -> LibraryRequest.subfolders(0)
        PLAYLISTS -> LibraryRequest.playlists()
        FOLDER_TRACKS -> LibraryRequest.folderTracks(id)
        SUBFOLDERS -> LibraryRequest.subfolders(id)
        ARTIST_TRACKS -> LibraryRequest.artistTracks(id)
        ARTIST_MEMBERS -> LibraryRequest.artistMemberTracks(id)
        ALBUM_TRACKS -> LibraryRequest.albumTracks(id)
        PLAYLIST_TRACKS -> LibraryRequest.playlistTracks(id)
    }

    val representativeType get() = when (this) {
        FOLDER_TRACKS -> RepresentativeArtworkKey.TYPE_FOLDER
        ARTIST_TRACKS -> RepresentativeArtworkKey.TYPE_ARTIST
        ARTIST_MEMBERS -> RepresentativeArtworkKey.TYPE_ARTIST_MEMBERSHIP
        ALBUM_TRACKS -> RepresentativeArtworkKey.TYPE_ALBUM
        PLAYLIST_TRACKS -> RepresentativeArtworkKey.TYPE_PLAYLIST
        else -> null
    }
}

internal data class ListPosition(val index: Int, val offset: Int) {
    companion object {
        fun read(bundle: Bundle) = ListPosition(
            bundle.getInt("index").coerceAtLeast(0),
            bundle.getInt("offset").coerceAtLeast(0)
        )
    }

    fun write(bundle: Bundle) {
        bundle.putInt("index", index)
        bundle.putInt("offset", offset)
    }
}

internal class BrowseViewport {
    val state = LazyListState()
    var restore: ListPosition? = null
        private set

    fun position() = restore ?: ListPosition(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)

    fun reset(position: ListPosition? = null) {
        restore = position
        state.requestScrollToItem(0)
    }

    fun applyWhenLoaded(count: Int, hasMore: Boolean): Boolean {
        val position = restore ?: return true
        if (count <= position.index && hasMore) return false
        if (count > 0) state.requestScrollToItem(
            position.index.coerceAtMost(count - 1), position.offset
        )
        restore = null
        return true
    }
}

/** Holds one opaque continuation chain and its list viewport across screen changes. */
internal class PagedRows(request: LibraryRequest) {
    var request by mutableStateOf(request)
    val pager = LibraryPager()
    val gate = QueueRequestGate()
    val viewport = BrowseViewport()
    private val loadedItems = mutableStateListOf<LibraryItem>()
    val items: List<LibraryItem> = loadedItems
    var loading by mutableStateOf(false)
    var failure by mutableStateOf<LibraryFailure?>(null)
    var initialized by mutableStateOf(false)
        private set
    var canAppend by mutableStateOf(false)
        private set
    var truncated by mutableStateOf(false)
        private set

    fun accept(token: String?, page: LibraryPage) {
        pager.accept(token, page)
        loadedItems.addAll(page.items)
        initialized = true
        canAppend = pager.canLoadMore()
        truncated = pager.truncated()
    }

    fun cancel() {
        gate.invalidate()
        loading = false
    }

    fun reset(position: ListPosition? = null) {
        cancel()
        failure = null
        pager.reset()
        loadedItems.clear()
        initialized = false
        canAppend = false
        truncated = false
        viewport.reset(position)
    }
}

internal class LibraryLevel(
    val destination: LibraryDestination,
    val id: Long = 0,
    val title: String? = null
) {
    val page = destination.request(id)?.let(::PagedRows)
    val viewport = page?.viewport ?: BrowseViewport()
}

internal class SearchContinuation {
    val gate = SearchRequestGate()
    var loading by mutableStateOf(false)
    var failure by mutableStateOf<LibraryFailure?>(null)

    fun cancel(resetFailure: Boolean) {
        gate.invalidate()
        loading = false
        if (resetFailure) failure = null
    }
}

/** Screen state and request gates. All I/O is delegated to the service binder. */
internal class BrowseModel(
    context: Context,
    private val runtime: PhoneRuntime,
    private val message: (Int, Array<out Any>) -> Unit
) {
    private val sortStore = LibrarySortStore(context)
    private val historyStore = SearchHistoryStore(context)
    private val handler = Handler(Looper.getMainLooper())
    private var connection = ConnectionUi()
    private var knownServer: String? = null
    private var visibleTab: PhoneTab? = PhoneTab.LIBRARY
    private var queueVisible = false
    private var capabilityGeneration: Int? = null
    private var capabilityRequest = 0L
    private var capabilitiesLoading = false
    var capabilities by mutableStateOf(LibrarySortCapabilities.defaultOnly())
        private set

    private val stack = mutableStateListOf(LibraryLevel(LibraryDestination.ROOT))
    val library get() = stack.last()
    val canGoBack get() = stack.size > 1
    private var searchOriginDepth: Int? = null
    val queue = PagedRows(LibraryRequest.queue())
    private var queueGeneration: Long? = null

    val searchViewport = BrowseViewport()
    val sections = SearchSection.entries.associateWith { SearchContinuation() }
    private val searchGate = SearchRequestGate()
    private var debounceScheduled = false
    private val debounce = Runnable {
        debounceScheduled = false
        loadSearch()
    }
    var query by mutableStateOf("")
        private set
    var result by mutableStateOf<CategorizedSearchResult?>(null)
        private set
    var searchLoading by mutableStateOf(false)
        private set
    var searchFailure by mutableStateOf<LibraryFailure?>(null)
        private set
    var history by mutableStateOf(historyStore.load().toList())
        private set
    private var imeVisible = false
    private var successfulQuery: String? = null
    private var recordOnSuccess: String? = null

    private val librarySelection = TrackSelection()
    private val queueSelection = TrackSelection()
    var librarySelectionCount by mutableIntStateOf(0)
        private set
    var queueSelectionCount by mutableIntStateOf(0)
        private set
    var addInFlight by mutableStateOf(false)
        private set
    private data class AddOperation(val id: Long, val generation: Int,
                                    val binder: PhoneConnectionService.LocalBinder,
                                    val selection: TrackSelection?)
    private var adding: AddOperation? = null

    var confirmedState by mutableStateOf<RemoteState?>(null)
        private set

    fun onRemoteState(next: RemoteState) {
        val previous = confirmedState
        if (previous?.hasTrack != next.hasTrack || previous.trackRealId != next.trackRealId ||
            !QueueRowIdentity.sameIndicator(previous, next)) confirmedState = next
    }

    fun onConnection(next: ConnectionUi) {
        val old = connection
        connection = next
        val changedServer = next.bound && knownServer != null && knownServer != next.serverId
        if (next.bound) knownServer = next.serverId
        if (changedServer) {
            confirmedState = null
            stack.clear()
            stack.add(LibraryLevel(LibraryDestination.ROOT))
            searchOriginDepth = null
            queue.reset()
            queueGeneration = null
            resetSearch()
            capabilities = LibrarySortCapabilities.defaultOnly()
            capabilityGeneration = null
            adding = null
            librarySelection.clear()
            queueSelection.clear()
            updateSelection()
        }
        if (changedServer || next.generation != old.generation ||
            next.bindingEpoch != old.bindingEpoch || (old.connected && !next.connected)) {
            stack.forEach { it.page?.cancel() }
            queue.cancel()
            cancelSearchRequests(resetFailure = false)
            capabilityRequest++
            if (capabilitiesLoading) capabilityGeneration = null
            capabilitiesLoading = false
        }
        if (!next.bound) return
        val operation = runtime.binder?.queueAddOperation()
        if (adding?.let { it.binder !== runtime.binder || it.id != operation?.id } == true) {
            adding = null
        }
        addInFlight = operation?.inFlight == true
        if (!next.connected) return
        if (!old.connected || next.generation != old.generation) {
            stack.forEach { level ->
                level.page?.let { if (it.failure == LibraryFailure.DISCONNECTED) it.failure = null }
            }
            if (queue.failure == LibraryFailure.DISCONNECTED) queue.failure = null
            if (searchFailure == LibraryFailure.DISCONNECTED) searchFailure = null
        }
        requestCapabilities()
        loadVisible()
    }

    fun show(tab: PhoneTab?, showQueue: Boolean) {
        visibleTab = tab
        queueVisible = showQueue
        loadVisible()
    }

    private fun loadVisible() {
        if (!connection.connected) return
        when (visibleTab) {
            PhoneTab.LIBRARY -> library.page?.let { page ->
                if (page.failure == null && (!page.initialized || page.viewport.restore != null)) {
                    if (page.request.isTrackList && capabilitiesLoading) return@let
                    applyStoredSort(library)
                    requestPage(page, library)
                }
            }
            PhoneTab.SEARCH -> if (!debounceScheduled && result == null && searchFailure == null) loadSearch()
            else -> Unit
        }
        if (queueVisible) {
            refreshQueueIfChanged()
            if (queue.failure == null && (!queue.initialized || queue.viewport.restore != null)) {
                requestPage(queue)
            }
        }
    }

    fun changeTab(tab: PhoneTab) {
        val origin = searchOriginDepth ?: return
        if (tab == PhoneTab.SEARCH) {
            while (stack.size > origin) stack.removeAt(stack.lastIndex).page?.cancel()
            searchOriginDepth = null
        }
    }

    fun openCategory(destination: LibraryDestination) {
        val id = if (destination == LibraryDestination.FOLDER_TRACKS ||
            destination == LibraryDestination.SUBFOLDERS) library.id else 0L
        push(LibraryLevel(destination, id))
    }

    fun openItem(item: LibraryItem, tab: PhoneTab): Boolean {
        if (tab == PhoneTab.SEARCH) recordHistory(query.trim())
        val destination = when (item.type) {
            "artist" -> if (item.browseTarget?.type == LibraryBrowseTarget.TYPE_ARTIST_MEMBERSHIP)
                LibraryDestination.ARTIST_MEMBERS else LibraryDestination.ARTIST_TRACKS
            "album" -> LibraryDestination.ALBUM_TRACKS
            "folder" -> LibraryDestination.FOLDER
            "playlist" -> LibraryDestination.PLAYLIST_TRACKS
            else -> {
                item.playTarget?.let { play(it, fromQueue = false) }
                return false
            }
        }
        if (tab == PhoneTab.SEARCH) searchOriginDepth = stack.size
        push(LibraryLevel(destination, item.id, item.title))
        return tab == PhoneTab.SEARCH
    }

    private fun push(level: LibraryLevel) {
        clearSelection(false)
        library.page?.cancel()
        applyStoredSort(level)
        stack.add(level)
        loadVisible()
    }

    /** Returns true when popping the container opened from categorized Search. */
    fun pop(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex).page?.cancel()
        if (stack.size == searchOriginDepth) {
            searchOriginDepth = null
            visibleTab = PhoneTab.SEARCH
            return true
        }
        loadVisible()
        return false
    }

    private fun requestCapabilities() {
        val binder = runtime.binder ?: return
        val generation = connection.generation
        if (capabilityGeneration == generation) return
        capabilityGeneration = generation
        val serial = ++capabilityRequest
        capabilitiesLoading = true
        binder.requestLibraryCapabilities { returned, found, failure ->
            if (serial != capabilityRequest || !current(binder, generation, returned)) {
                return@requestLibraryCapabilities
            }
            capabilitiesLoading = false
            if (failure == null && found != null) {
                capabilities = found
                if (!found.supportsQueueAdd() && !addInFlight) {
                    clearSelection(false)
                    clearSelection(true)
                }
                applyStoredSort(library)
            }
            loadVisible()
        }
    }

    private fun applyStoredSort(level: LibraryLevel) {
        val page = level.page ?: return
        val view = page.request.sortView ?: return
        val selected = capabilities.supportedOrDefault(sortStore.load(view))
        if (selected == page.request.sort) return
        val restore = page.viewport.restore
        page.request = page.request.withSort(selected)
        page.reset(restore)
    }

    fun changeSort(sort: LibrarySort) {
        val page = library.page ?: return
        val view = page.request.sortView ?: return
        val supported = capabilities.supportedOrDefault(sort)
        if (page.request.sort == supported) return
        sortStore.save(view, supported)
        page.request = page.request.withSort(supported)
        page.reset()
        clearSelection(false)
        loadVisible()
    }

    fun pageMore(level: LibraryLevel) {
        if (level !== library || visibleTab != PhoneTab.LIBRARY) return
        level.page?.takeIf { it.canAppend && it.failure == null }?.let { requestPage(it, level) }
    }

    fun retryPage(level: LibraryLevel) {
        val page = level.page ?: return
        if (page.failure == LibraryFailure.PAGE_EXPIRED) page.reset()
        requestPage(page, level)
    }

    fun pageQueue() {
        if (queueVisible && queue.canAppend && queue.failure == null) requestPage(queue)
    }

    fun retryQueue() {
        if (queue.failure == LibraryFailure.PAGE_EXPIRED) reloadQueue() else requestPage(queue)
    }

    fun reloadQueue() {
        clearSelection(true)
        queue.reset(queue.viewport.position())
        queueGeneration = null
        loadVisible()
    }

    private fun refreshQueueIfChanged() {
        val loaded = queueGeneration ?: return
        if (runtime.binder?.queueContentGeneration() != loaded) {
            queue.reset(queue.viewport.position())
            queueGeneration = null
        }
    }

    private fun requestPage(rows: PagedRows, level: LibraryLevel? = null) {
        val binder = runtime.binder ?: return
        if (!connection.connected || rows.loading || (rows.initialized && !rows.canAppend)) return
        val generation = connection.generation
        val token = rows.pager.nextPageToken()
        val request = rows.request
        val stamp = rows.gate.begin(generation, token)
        if (rows === queue && token == null) queueGeneration = binder.queueContentGeneration()
        rows.failure = null
        rows.loading = true
        binder.requestLibraryPage(request, token) { returned, page, problem ->
            if (!current(binder, generation, returned) ||
                !rows.gate.accepts(stamp, returned, token) || request !== rows.request) {
                return@requestLibraryPage
            }
            rows.loading = false
            rows.failure = problem
            if (problem != null || page == null) return@requestLibraryPage
            try {
                require(rows !== queue || page.category == "queue")
                rows.accept(token, page)
            } catch (_: IllegalArgumentException) {
                rows.failure = LibraryFailure.SERVER_ERROR
                return@requestLibraryPage
            }
            if (token == null && level != null) {
                level.destination.representativeType?.let { type ->
                    val key = binder.representativeArtworkKey(type, level.id)
                    binder.rememberRepresentativeCandidates(key, page.items)
                }
            }
            if (!rows.viewport.applyWhenLoaded(rows.items.size, rows.canAppend) &&
                (rows === queue && queueVisible || level === library && visibleTab == PhoneTab.LIBRARY)) {
                requestPage(rows, level)
            }
        }
    }

    fun editQuery(value: String, immediate: Boolean = false) {
        if (value == query && !immediate) return
        val previous = query.trim()
        query = value
        if (previous != value.trim() || immediate) {
            clearSelection(false)
            resetSearch()
            if (query.isBlank()) return
            if (immediate) loadSearch() else {
                debounceScheduled = true
                handler.postDelayed(debounce, SEARCH_DEBOUNCE_MS)
            }
        }
    }

    private fun cancelDebounce() {
        handler.removeCallbacks(debounce)
        debounceScheduled = false
    }

    private fun cancelSearchRequests(resetFailure: Boolean) {
        cancelDebounce()
        searchGate.invalidate()
        searchLoading = false
        sections.values.forEach { it.cancel(resetFailure) }
    }

    private fun resetSearch() {
        cancelSearchRequests(resetFailure = true)
        result = null
        searchFailure = null
        successfulQuery = null
        recordOnSuccess = null
        searchViewport.reset()
    }

    fun submitSearch() {
        cancelDebounce()
        val trimmed = query.trim()
        if (result != null && successfulQuery == trimmed) {
            recordHistory(trimmed)
        } else {
            recordOnSuccess = trimmed.takeIf(String::isNotEmpty)
            loadSearch()
        }
    }

    fun loadSearch() {
        val binder = runtime.binder ?: return
        val trimmed = query.trim()
        if (!connection.connected || visibleTab != PhoneTab.SEARCH ||
            searchLoading || trimmed.isEmpty() || result != null) return
        val request = try {
            CategorizedSearchRequest.create(trimmed)
        } catch (_: IllegalArgumentException) {
            searchFailure = LibraryFailure.SERVER_ERROR
            return
        }
        val generation = connection.generation
        val stamp = searchGate.begin(trimmed, generation)
        searchLoading = true
        searchFailure = null
        binder.requestCategorizedSearch(request) { returned, response, failure ->
            if (!current(binder, generation, returned) ||
                !searchGate.accepts(stamp, query.trim(), returned)) return@requestCategorizedSearch
            searchLoading = false
            searchFailure = failure
            if (failure == null && response != null) {
                result = response
                successfulQuery = trimmed
                if (recordOnSuccess == trimmed) {
                    recordOnSuccess = null
                    recordHistory(trimmed)
                }
                val count = SearchPresentationPolicy.rows(response).size
                searchViewport.applyWhenLoaded(count, false)
            }
        }
    }

    fun loadSection(type: SearchSection) {
        val binder = runtime.binder ?: return
        val model = sections.getValue(type)
        val currentResult = result ?: return
        if (!connection.connected || visibleTab != PhoneTab.SEARCH || model.loading) return
        val reload = model.failure == LibraryFailure.PAGE_EXPIRED
        val token = currentResult.section(type)?.nextPageToken
        if (!reload && token == null) return
        val trimmed = query.trim()
        val request = try {
            CategorizedSearchRequest.section(trimmed, type, if (reload) null else token)
        } catch (_: IllegalArgumentException) {
            model.failure = LibraryFailure.SERVER_ERROR
            return
        }
        val generation = connection.generation
        val stamp = model.gate.begin(trimmed, generation)
        model.loading = true
        model.failure = null
        binder.requestCategorizedSearch(request) { returned, response, failure ->
            if (!current(binder, generation, returned) ||
                !model.gate.accepts(stamp, query.trim(), returned)) return@requestCategorizedSearch
            model.loading = false
            model.failure = failure
            if (failure == null && response != null) {
                try {
                    // Merge into the latest result. Other sections may have appended meanwhile.
                    result = result?.mergeSection(type, response, reload)
                } catch (_: IllegalArgumentException) {
                    model.failure = LibraryFailure.SERVER_ERROR
                }
            }
        }
    }

    fun imeChanged(visible: Boolean) {
        if (imeVisible && !visible) {
            val trimmed = query.trim()
            if (successfulQuery == trimmed) recordHistory(trimmed)
            else if (searchLoading) recordOnSuccess = trimmed
        }
        imeVisible = visible
    }

    private fun recordHistory(value: String) {
        if (value.isNotBlank() && historyStore.record(value)) history = historyStore.load().toList()
    }

    fun chooseHistory(value: String) {
        recordHistory(value)
        editQuery(value, immediate = true)
    }

    fun deleteHistory(value: String) {
        if (historyStore.remove(value)) history = historyStore.load().toList()
    }

    fun play(target: LibraryPlayTarget, fromQueue: Boolean) {
        val binder = runtime.binder ?: return
        if (!connection.connected || addInFlight) return
        val generation = connection.generation
        binder.playLibraryTarget(target) { returned, failure ->
            if (failure != null && current(binder, generation, returned)) {
                message(failure.label(fromQueue, play = true), emptyArray())
            }
        }
    }

    fun canAdd(item: LibraryItem): Boolean = capabilities.supportsQueueAdd() &&
        when (item.playTarget?.type) {
            "track", "playlist_entry", "queue_entry" -> true
            else -> false
        }

    fun hasSelection(fromQueue: Boolean) =
        (if (fromQueue) queueSelectionCount else librarySelectionCount) > 0

    fun isSelected(item: LibraryItem, fromQueue: Boolean): Boolean {
        // Read the observable revision even when two operations produce the same count.
        val target = item.playTarget?.takeIf { item.underlyingId != null } ?: return false
        return TrackSelection.key(target) in (if (fromQueue) chosenQueue else chosenLibrary)
    }

    private var chosenQueue by mutableStateOf(emptySet<String>())
    private var chosenLibrary by mutableStateOf(emptySet<String>())

    fun toggle(item: LibraryItem, fromQueue: Boolean) {
        if (!connection.connected || addInFlight || !canAdd(item)) return
        val selected = selection(fromQueue)
        if (!selected.contains(item.playTarget) && selected.size() >= QueueAddRequest.MAX_ITEMS) {
            message(R.string.selection_limit, arrayOf(QueueAddRequest.MAX_ITEMS))
            return
        }
        selected.toggle(item.playTarget)
        updateSelection()
    }

    fun clearSelection(fromQueue: Boolean) {
        if (!addInFlight) {
            selection(fromQueue).clear()
            updateSelection()
        }
    }

    private fun selection(fromQueue: Boolean) = if (fromQueue) queueSelection else librarySelection
    private fun updateSelection() {
        librarySelectionCount = librarySelection.size()
        queueSelectionCount = queueSelection.size()
        chosenLibrary = librarySelection.targets().mapTo(mutableSetOf(), TrackSelection::key)
        chosenQueue = queueSelection.targets().mapTo(mutableSetOf(), TrackSelection::key)
    }

    fun add(item: LibraryItem?, fromQueue: Boolean) {
        val binder = runtime.binder ?: return
        if (addInFlight || !connection.connected || !capabilities.supportsQueueAdd()) return
        val selected = if (item == null) selection(fromQueue) else null
        val targets = selected?.targets() ?: listOfNotNull(item?.playTarget)
        if (targets.isEmpty()) return
        val request = try {
            QueueAddRequest(targets)
        } catch (_: IllegalArgumentException) {
            message(R.string.add_to_queue_error, emptyArray())
            return
        }
        val id = binder.addToQueue(request)
        if (id > 0) {
            adding = AddOperation(id, connection.generation, binder, selected)
            addInFlight = true
        } else {
            addInFlight = binder.queueAddOperation()?.inFlight == true
            message(R.string.add_to_queue_error, emptyArray())
        }
    }

    fun onQueueAddCompleted(id: Long, generation: Int, result: QueueAddResult?,
                            failure: LibraryFailure?) {
        addInFlight = runtime.binder?.queueAddOperation()?.inFlight == true
        val own = adding?.takeIf { it.id == id && it.generation == generation &&
            it.binder === runtime.binder }
        if (own != null) {
            adding = null
            when {
                result == null || failure != null || result.addedCount == 0 ->
                    message(R.string.add_to_queue_error, emptyArray())
                result.complete -> {
                    own.selection?.clear()
                    message(R.string.add_to_queue_success, emptyArray())
                }
                else -> {
                    own.selection?.removeFirst(result.addedCount)
                    message(R.string.add_to_queue_result,
                        arrayOf(result.addedCount, result.requestedCount))
                }
            }
            updateSelection()
        }
        if (queueVisible && result != null && result.addedCount > 0) loadVisible()
    }

    private fun current(binder: PhoneConnectionService.LocalBinder, expected: Int, returned: Int) =
        runtime.binder === binder && connection.connected && expected == returned &&
            expected == binder.libraryConnectionGeneration()

    fun save() = Bundle().apply {
        putString("server", knownServer)
        putString("query", query)
        putBundle("search", Bundle().also(searchViewport.position()::write))
        putBundle("queue", Bundle().also(queue.viewport.position()::write))
        putInt("searchOrigin", searchOriginDepth ?: -1)
        putStringArrayList("selected", ArrayList(librarySelection.targets().map { it.toJson() }))
        putStringArrayList("queueSelected", ArrayList(queueSelection.targets().map { it.toJson() }))
        putParcelableArrayList("stack", ArrayList(stack.drop(1).map { level ->
            Bundle().apply {
                putString("route", level.destination.name)
                putLong("id", level.id)
                putString("title", level.title)
                level.viewport.position().write(this)
            }
        }))
    }

    @Suppress("DEPRECATION")
    fun restore(saved: Bundle?) {
        if (saved == null) return
        knownServer = saved.getString("server")
        query = saved.getString("query").orEmpty()
        saved.getBundle("search")?.let { searchViewport.reset(ListPosition.read(it)) }
        saved.getBundle("queue")?.let { queue.viewport.reset(ListPosition.read(it)) }
        saved.getParcelableArrayList<Bundle>("stack").orEmpty().forEach { entry ->
            val route = LibraryDestination.entries.firstOrNull { it.name == entry.getString("route") }
                ?: return@forEach
            val level = LibraryLevel(route, entry.getLong("id"), entry.getString("title"))
            if (level.page != null) level.viewport.reset(ListPosition.read(entry))
            stack.add(level)
        }
        searchOriginDepth = saved.getInt("searchOrigin").takeIf { it in 1 until stack.size }
        saved.getStringArrayList("selected").orEmpty().forEach {
            runCatching { librarySelection.toggle(LibraryPlayTarget.parse(JSONObject(it))) }
        }
        saved.getStringArrayList("queueSelected").orEmpty().forEach {
            runCatching { queueSelection.toggle(LibraryPlayTarget.parse(JSONObject(it))) }
        }
        updateSelection()
    }

    fun close() {
        cancelDebounce()
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
    }
}

internal fun LibraryFailure.label(queue: Boolean, play: Boolean = false): Int = when (this) {
    LibraryFailure.DISCONNECTED -> if (queue) R.string.queue_disconnected else R.string.library_disconnected
    LibraryFailure.PERMISSION_REQUIRED -> if (queue) R.string.queue_permission_required else R.string.library_permission_required
    LibraryFailure.UNSUPPORTED -> if (queue) R.string.queue_unsupported else R.string.library_unsupported
    LibraryFailure.PROVIDER_UNAVAILABLE -> if (queue) R.string.queue_provider_unavailable else R.string.library_provider_unavailable
    LibraryFailure.PAGE_EXPIRED -> if (queue) R.string.queue_page_expired else R.string.library_page_expired
    LibraryFailure.AUTHENTICATION, LibraryFailure.SERVER_ERROR -> when {
        play && queue -> R.string.queue_play_error
        play -> R.string.library_play_error
        queue -> R.string.queue_error
        else -> R.string.library_error
    }
}
