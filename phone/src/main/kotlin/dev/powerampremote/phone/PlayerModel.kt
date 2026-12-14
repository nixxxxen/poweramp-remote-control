// This presentation stays in the same package as the existing Java service contracts.
@file:Suppress("EXPOSED_PACKAGE_PRIVATE_TYPE_FROM_INTERNAL_WARNING")

package dev.powerampremote.phone

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal typealias CoverDirection = ArtworkNavigationCoordinator.Direction
internal typealias NavigationSource = ArtworkNavigationCoordinator.Source

internal data class CoverFrame(
    val identity: String? = null,
    val bitmap: Bitmap? = null,
    val direction: CoverDirection = CoverDirection.NEUTRAL,
    val animate: Boolean = false
)

internal data class PlayerControls(
    val hasTrack: Boolean = false,
    val available: Boolean = false,
    val playing: Boolean = false,
    val rating: Int? = null,
    val shuffle: Boolean = false,
    val duration: Int = 0,
    val volume: Int? = null,
    val volumeMax: Int? = null,
    val volumeAvailable: Boolean = false
)

internal class LyricsReadingState(val identity: String, restored: Bundle?) {
    val follow = LyricsFollowState(restored?.getBoolean("follow", true) ?: true)
    val list = LazyListState(
        restored?.getInt("first")?.coerceAtLeast(0) ?: 0,
        restored?.getInt("top")?.unaryMinus()?.coerceAtLeast(0) ?: 0
    )

    fun save() = Bundle().apply {
        putString("identity", identity)
        putBoolean("follow", follow.following)
        putInt("first", list.firstVisibleItemIndex)
        putInt("top", -list.firstVisibleItemScrollOffset)
    }
}

internal class PlayerModel(
    context: Context,
    private val runtime: PhoneRuntime
) {
    private val handler = Handler(Looper.getMainLooper())
    private var connection = ConnectionUi()
    private var rawState: RemoteState? = null
    private var metadataKey: List<Any?>? = null

    var metadata by mutableStateOf<RemoteState?>(null)
        private set
    var controls by mutableStateOf(PlayerControls())
        private set

    private val progress = PlaybackProgressCoordinator()
    private var immediateProgress = true
    var position by mutableLongStateOf(0L)
        private set
    var clockVersion by mutableIntStateOf(0)
        private set
    var trackIdentity by mutableStateOf<String?>(null)
        private set
    val trackReady get() = connection.connected && controls.available && controls.hasTrack
    private val playTarget = ControlTarget(false)
    private val shuffleTarget = ControlTarget(false)
    private val ratingTarget = ControlTarget<Int?>(null)
    private val volumeTarget = ControlTarget<Int?>(null)
    private val playTimeout = Runnable { playTarget.clear(); updateControls() }
    private val shuffleTimeout = Runnable { shuffleTarget.clear(); updateControls() }
    private val ratingTimeout = Runnable { ratingTarget.clear(); updateControls() }
    private val volumeTimeout = Runnable { volumeTarget.clear(); updateControls() }

    private var navigation = ArtworkNavigationCoordinator()
    private var artworkRequest: ArtworkNavigationCoordinator.ArtworkRequest? = null
    private val paletteGate = ArtworkThemeRequestGate()
    private val paletteRepository = ArtworkPaletteRepository.get()
    private var artworkFallback: Runnable? = null
    private var navTimeout: Runnable? = null
    private var confirmedCover = CoverFrame()
    private var preview: CoverFrame? = null
    var cover by mutableStateOf(CoverFrame())
        private set
    val miniMetadataMotion = MiniMetadataMotion()
    var palette by mutableStateOf(ArtworkPalette.FALLBACK)
        private set

    var lyricsVisible by mutableStateOf(PhoneConnectionService.savedLyricsVisible(context))
        private set
    var lyricsIdentity by mutableStateOf<String?>(null)
        private set
    var lyrics by mutableStateOf<RemoteLyrics?>(null)
        private set
    var lyricsReading by mutableStateOf<LyricsReadingState?>(null)
        private set
    private var latestLyrics: RemoteLyrics? = null
    private var latestLyricsServer: String? = null
    private var readingRestore: Bundle? = null
    var confirmedPlayback by mutableStateOf<PlaybackUiSnapshot?>(null)
        private set
    var lyricsPosition by mutableLongStateOf(-1L)
        private set

    fun onConnection(next: ConnectionUi) {
        val previous = connection
        connection = next
        if (next.bound && previous.serverId != next.serverId) {
            resetTrack()
            ArtworkPresentationStore.retainOnly(next.serverId)
        }
        if (runtime.replaying) {
            runtime.binder?.let {
                lyricsVisible = it.lyricsVisible()
                if (lyricsReading == null) readingRestore = it.lyricsReadingState() ?: readingRestore
            }
        }
        if (previous.connected && !next.connected) {
            progress.freezeAt(now())
            immediateProgress = true
            clearTargets()
            abortNavigation()
            refreshPosition()
        }
        updateControls()
        updateLyrics()
    }

    fun onRemoteState(next: RemoteState) {
        val last = rawState
        rawState = next
        val identity = next.takeIf { it.hasTrack }?.trackIdentity()
        if (trackIdentity != identity) {
            trackIdentity = identity
            confirmedPlayback = null
            progress.onTrackChanged(durationMs(next))
            immediateProgress = true
            ratingTarget.clear()
            refreshPosition()
        }
        playTarget.confirm(next.playbackState == "playing")
        shuffleTarget.confirm(next.shuffle == true)
        ratingTarget.confirm(next.rating)
        volumeTarget.confirm(next.volume)
        updateControls()
        updateMetadata(next)
        updateLyrics()

        if (last?.shuffle != next.shuffle && last != null) {
            ArtworkPresentationStore.clearAdjacency(connection.serverId)
        }
        updateArtwork(identity, artworkKey(next))
    }

    fun onPlayback(snapshot: PlaybackUiSnapshot) {
        if (confirmedPlayback === snapshot && !runtime.replaying) return
        confirmedPlayback = snapshot
        progress.onSnapshot(snapshot, now(), durationMs(rawState),
            immediateProgress || runtime.replaying, ValueAnimator.areAnimatorsEnabled())
        // The service delivers its frozen anchor on disconnect. The slider can also stop
        // locally when the visible host unbinds.
        if (!connection.connected) progress.freezeAt(now())
        immediateProgress = false
        refreshPosition()
    }

    fun samplePosition() {
        val sampleTime = now()
        position = progress.positionMillisecondsAt(sampleTime)
        lyricsPosition = confirmedPlayback?.confirmedPositionMillisecondsAt(sampleTime) ?: -1L
    }

    fun needsLyricSamples() = lyricsVisible && lyrics?.synced == true

    fun canTick(): Boolean {
        if (!connection.connected || confirmedPlayback?.isAdvancing != true) return false
        val duration = durationMs(rawState)
        val lyricsAdvancing = needsLyricSamples() && (duration <= 0L || lyricsPosition < duration)
        val sliderAdvancing = duration > 0L && progress.shouldRunContinuousUpdates(
            true, true, rawState?.let { it.playbackState == "playing" && it.hasTrack } == true
        ) && (position < duration || progress.hasPendingSeek())
        return lyricsAdvancing || sliderAdvancing
    }

    fun pausedSeekTimeout() = progress.pendingTimeoutDelayMilliseconds(now())

    private fun refreshPosition() {
        samplePosition()
        clockVersion++
    }

    fun dragSeek(milliseconds: Long) {
        if (!trackReady || controls.duration <= 0) return
        if (!progress.isDragging) progress.startDragging(position)
        progress.updateDragPosition(milliseconds)
        refreshPosition()
    }

    fun finishSeek(identity: String?) {
        if (!progress.isDragging) return
        if (identity != trackIdentity || !trackReady || controls.duration <= 0) {
            cancelSeekDrag()
            return
        }
        sendSeek(progress.positionMillisecondsAt(now()))
    }

    fun cancelSeekDrag() {
        if (!progress.isDragging) return
        progress.onCommandFailure(now())
        refreshPosition()
    }

    private fun sendSeek(milliseconds: Long) {
        val binder = runtime.binder ?: return
        val seconds = progress.commitSeek(milliseconds, now(),
            connection.connected && rawState?.playbackState == "playing")
        binder.seek(seconds)
        refreshPosition()
    }

    fun seekLyric(identity: String, milliseconds: Long?) {
        val seconds = LyricsSeekPolicy.seconds(milliseconds, rawState?.durationSeconds,
            trackReady, identity, lyricsIdentity) ?: return
        sendSeek(seconds * 1000L)
    }

    fun togglePlayback() {
        val binder = runtime.binder ?: return
        if (!connection.connected || !controls.available) return
        val playing = !playTarget.value
        playTarget.request(playing)
        updateControls()
        restartTimeout(playTimeout, PLAY_TIMEOUT_MS)
        if (playing) binder.play() else binder.pause()
    }

    fun setRating(value: Int) {
        val binder = runtime.binder ?: return
        if (!trackReady || value !in 0..5) return
        ratingTarget.request(value)
        updateControls()
        restartTimeout(ratingTimeout)
        binder.setRating(value)
    }

    fun toggleRating(value: Int) = setRating(if (ratingTarget.value == value) 0 else value)

    fun toggleShuffle() {
        val binder = runtime.binder ?: return
        if (!trackReady) return
        val enabled = !shuffleTarget.value
        shuffleTarget.request(enabled)
        updateControls()
        restartTimeout(shuffleTimeout)
        binder.setShuffle(enabled)
    }

    fun setVolume(value: Int) {
        val binder = runtime.binder ?: return
        if (!connection.connected || !controls.volumeAvailable) return
        val maximum = controls.volumeMax ?: return
        volumeTarget.request(value.coerceIn(0, maximum))
        updateControls()
        restartTimeout(volumeTimeout)
        binder.setVolume(volumeTarget.value ?: return)
    }

    fun onCommandFailure() {
        clearTargets()
        abortNavigation()
        progress.onCommandFailure(now())
        refreshPosition()
    }

    private fun updateControls() {
        val state = rawState
        controls = PlayerControls(
            hasTrack = state?.hasTrack == true,
            available = state?.powerampAvailable == true,
            playing = playTarget.value,
            rating = ratingTarget.value,
            shuffle = shuffleTarget.value,
            duration = state?.durationSeconds?.coerceAtLeast(0) ?: 0,
            volume = volumeTarget.value,
            volumeMax = state?.volumeMax,
            volumeAvailable = state?.volumeControlAvailable == true && (state.volumeMax ?: 0) > 0
        )
    }

    private fun updateMetadata(state: RemoteState) {
        val key = listOf(trackIdentity, state.title, state.artist, state.album, state.fileTypeName,
            state.codec, state.bitsPerSample, state.sampleRate, state.bitRate, state.sourceCategory,
            state.positionInList, state.listSize)
        if (key == metadataKey) return
        metadataKey = key
        metadata = state.takeIf { it.hasTrack }
    }

    private fun resetTrack() {
        rawState = null
        metadataKey = null
        metadata = null
        trackIdentity = null
        confirmedPlayback = null
        progress.onTrackChanged(0)
        immediateProgress = true
        clearTargets()
        playTarget.confirm(false)
        shuffleTarget.confirm(false)
        ratingTarget.confirm(null)
        volumeTarget.confirm(null)
        navigation = ArtworkNavigationCoordinator()
        miniMetadataMotion.cancel()
        artworkRequest = null
        artworkFallback?.let(handler::removeCallbacks)
        navTimeout?.let(handler::removeCallbacks)
        paletteGate.invalidate()
        confirmedCover = CoverFrame()
        cover = confirmedCover
        preview = null
        palette = ArtworkPalette.FALLBACK
        latestLyrics = null
        latestLyricsServer = null
        lyricsIdentity = null
        lyrics = null
        lyricsReading = null
        refreshPosition()
    }

    fun onArtwork(bitmap: Bitmap?) {
        val request = artworkRequest ?: return
        if (bitmap == null) {
            if (navigation.needsArtworkFallback(request)) scheduleArtworkFallback(request)
            return
        }
        applyArtwork(request, bitmap, artworkKey(rawState))
    }

    private fun updateArtwork(identity: String?, key: String?) {
        val update = navigation.confirmState(identity ?: "no-track", key, runtime.replaying,
            ValueAnimator.areAnimatorsEnabled())
        artworkRequest = update.artworkRequest
        if (update.trackChanged) {
            val request = update.artworkRequest
            miniMetadataMotion.trackConfirmed(identity, request?.takeUnless {
                it.immediate || (it.relationReliable && update.previewMismatch)
            }?.navigationGeneration)
        }
        if (!update.changed) return
        paletteGate.begin(key)
        artworkFallback?.let(handler::removeCallbacks)
        val request = update.artworkRequest ?: return
        if (identity == null) {
            abortNavigation()
            confirmedCover = CoverFrame()
            cover = confirmedCover
            palette = ArtworkPalette.FALLBACK
            ArtworkPresentationStore.clearAdjacency(connection.serverId)
            return
        }
        if (update.previewMismatch || request.direction != CoverDirection.NEUTRAL &&
            !request.relationReliable || update.trackChanged &&
            request.direction == CoverDirection.NEUTRAL && !runtime.replaying) {
            ArtworkPresentationStore.clearAdjacency(connection.serverId)
        }
        if (update.previewMismatch) {
            preview = null
            cover = confirmedCover.copy(animate = true, direction = CoverDirection.NEUTRAL)
        }
        if (update.navigationRelationReady) ArtworkPresentationStore.confirmNavigation(
            connection.serverId, request.originArtworkIdentity, request.direction, key
        )
        paletteRepository.getCached(key)?.let { palette = it }
        ArtworkPresentationStore.getArtwork(connection.serverId, key)?.let {
            applyArtwork(request, it.artwork, it.contentIdentity)
        }
        if (navigation.needsArtworkFallback(request)) scheduleArtworkFallback(request)
    }

    private fun scheduleArtworkFallback(request: ArtworkNavigationCoordinator.ArtworkRequest) {
        artworkFallback?.let(handler::removeCallbacks)
        artworkFallback = Runnable {
            val placeholder = "placeholder\u0000${request.trackIdentity}"
            val display = navigation.onArtworkUnavailable(request, placeholder,
                ValueAnimator.areAnimatorsEnabled())
            if (display.mode != ArtworkNavigationCoordinator.DisplayMode.IGNORE) {
                ArtworkPresentationStore.clearAdjacency(connection.serverId)
                publishCover(CoverFrame(placeholder, null, display.direction,
                    display.mode == ArtworkNavigationCoordinator.DisplayMode.TRANSITION))
                palette = ArtworkPalette.FALLBACK
            }
        }.also { handler.postDelayed(it, ARTWORK_FALLBACK_MS) }
    }

    private fun applyArtwork(request: ArtworkNavigationCoordinator.ArtworkRequest, bitmap: Bitmap,
                             key: String?) {
        val display = navigation.onArtworkReady(request, key, ValueAnimator.areAnimatorsEnabled())
        if (display.mode == ArtworkNavigationCoordinator.DisplayMode.IGNORE) return
        artworkFallback?.let(handler::removeCallbacks)
        publishCover(CoverFrame(key, bitmap, display.direction,
            display.mode == ArtworkNavigationCoordinator.DisplayMode.TRANSITION))
        ArtworkPresentationStore.put(connection.serverId, key, bitmap)
        val stamp = paletteGate.begin(key)
        if (!paletteRepository.request(key, bitmap) { completed, found ->
                if (completed == key && paletteGate.accepts(stamp)) {
                    palette = found ?: ArtworkPalette.FALLBACK
                }
            }) palette = paletteRepository.getCached(key) ?: ArtworkPalette.FALLBACK
    }

    private fun publishCover(frame: CoverFrame) {
        confirmedCover = frame
        val shown = preview
        cover = if (shown?.identity == frame.identity) frame.copy(
            direction = shown?.direction ?: frame.direction, animate = shown?.animate ?: false
        ) else frame
        preview = null
        if (!navigation.hasPendingNavigation() && miniMetadataMotion.pending == null) {
            navTimeout?.let(handler::removeCallbacks)
        }
    }

    fun cachedNeighbor(direction: CoverDirection): ArtworkPresentationStore.Entry? {
        val key = artworkKey(rawState) ?: return null
        if (key != confirmedCover.identity || preview != null) return null
        return ArtworkPresentationStore.getNeighbor(connection.serverId, key, direction)
    }

    fun navigateTrack(direction: CoverDirection, source: NavigationSource, animateMiniTitle: Boolean = false) {
        val binder = runtime.binder ?: return
        val neighbor = cachedNeighbor(direction)
        val intent = navigation.requestNavigation(direction, source, trackReady)
        if (!intent.accepted) return
        if (animateMiniTitle) miniMetadataMotion.submitted(trackIdentity, intent.generation, direction)
        else miniMetadataMotion.cancel()
        navigation.attachExpectedPreview(intent.generation, neighbor?.contentIdentity)
        preview = neighbor?.let { CoverFrame(it.contentIdentity, it.artwork, direction, true) }
        preview?.let { cover = it }
        navTimeout?.let(handler::removeCallbacks)
        navTimeout = Runnable {
            miniMetadataMotion.cancel(intent.generation)
            if (navigation.abortNavigation(intent.generation)) restoreCover()
        }.also { handler.postDelayed(it, ARTWORK_NAVIGATION_MS) }
        when (intent.command) {
            ArtworkNavigationCoordinator.Command.PREVIOUS -> binder.previous()
            ArtworkNavigationCoordinator.Command.NEXT -> binder.next()
            ArtworkNavigationCoordinator.Command.NONE -> Unit
        }
    }

    private fun abortNavigation() {
        navTimeout?.let(handler::removeCallbacks)
        miniMetadataMotion.cancel()
        if (navigation.abortNavigation()) restoreCover()
    }

    private fun restoreCover() {
        if (preview == null) return
        ArtworkPresentationStore.clearAdjacency(connection.serverId)
        preview = null
        cover = confirmedCover.copy(direction = CoverDirection.NEUTRAL, animate = true)
    }

    fun setLyricsMode(visible: Boolean) {
        if (lyricsVisible == visible) return
        lyricsVisible = visible
        runtime.binder?.setLyricsVisible(visible)
        saveReading()
        refreshPosition()
    }

    fun retryLyrics() {
        if (connection.connected && lyricsIdentity != null) runtime.binder?.retryLyrics()
    }

    fun onLyrics(serverId: String?, result: RemoteLyrics) {
        latestLyrics = result
        latestLyricsServer = serverId
        val wasTimed = needsLyricSamples()
        updateLyrics()
        if (wasTimed != needsLyricSamples()) refreshPosition()
    }

    private fun updateLyrics() {
        val state = rawState
        val track = trackIdentity
        val server = connection.serverId
        val realId = state?.trackRealId ?: 0L
        val identity = if (realId > 0 && track != null && server != null)
            "$server\u0000$track\u0000${state?.lyricsAccessVersion}" else null
        if (identity != lyricsIdentity) {
            lyricsIdentity = identity
            lyricsReading = null
        }
        val value = latestLyrics
        val matching = value != null && identity != null && latestLyricsServer == server &&
            value.realId == realId
        val status = when {
            identity == null -> "no_track"
            !connection.connected -> "disconnected"
            else -> "loading"
        }
        lyrics = if (matching) value else if (lyrics?.status == status && lyrics?.realId == realId) {
            lyrics
        } else RemoteLyrics.status(realId, status)
        if (identity != null && lyrics?.status == "ready" && lyricsReading == null) {
            val restored = readingRestore?.takeIf { it.getString("identity") == identity }
            lyricsReading = LyricsReadingState(identity, restored)
            readingRestore = null
        }
    }

    fun saveReading() {
        val reading = lyricsReading?.save() ?: return
        readingRestore = reading
        runtime.binder?.saveLyricsReadingState(reading)
    }

    fun restoreReading(saved: Bundle?) {
        if (lyricsReading == null && readingRestore == null) readingRestore = saved
    }

    fun readingSnapshot(): Bundle? = lyricsReading?.save() ?: readingRestore

    private fun artworkKey(state: RemoteState?) =
        ArtworkPaletteCacheKey.create(connection.serverId, state?.artworkKey())

    private fun restartTimeout(task: Runnable, time: Long = CONTROL_TIMEOUT_MS) {
        handler.removeCallbacks(task)
        handler.postDelayed(task, time)
    }

    private fun clearTargets() {
        playTarget.clear()
        shuffleTarget.clear()
        ratingTarget.clear()
        volumeTarget.clear()
        for (task in listOf(playTimeout, shuffleTimeout, ratingTimeout, volumeTimeout)) {
            handler.removeCallbacks(task)
        }
        updateControls()
    }

    fun close() {
        handler.removeCallbacksAndMessages(null)
    }

    private fun now() = SystemClock.elapsedRealtime()
    private fun durationMs(state: RemoteState?) = (state?.durationSeconds ?: 0) * 1000L

    private companion object {
        const val ARTWORK_FALLBACK_MS = 1500L
        const val ARTWORK_NAVIGATION_MS = 2200L
        const val PLAY_TIMEOUT_MS = 1200L
        const val CONTROL_TIMEOUT_MS = 2000L
    }
}
