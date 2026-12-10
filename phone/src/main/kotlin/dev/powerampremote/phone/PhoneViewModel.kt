// This presentation stays in the same package as the existing Java service contracts.
@file:Suppress("EXPOSED_PACKAGE_PRIVATE_TYPE_FROM_INTERNAL_WARNING")

package dev.powerampremote.phone

import android.app.Application
import android.graphics.Bitmap
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel

internal class PhoneViewModel(app: Application) : AndroidViewModel(app), PhoneRuntime.Observer {
    val runtime = PhoneRuntime(app, this)
    val browse = BrowseModel(app, runtime) { label, args -> showMessage(label, *args) }
    val player = PlayerModel(app, runtime)
    private val preferences = ConnectionPreferences(app)

    private var restored = false
    var tab by mutableStateOf(PhoneTab.LIBRARY)
        private set
    var secondary by mutableStateOf<SecondaryScreen?>(null)
        private set
    var playerOpen by mutableStateOf(false)
        private set
    var queueOpen by mutableStateOf(false)
        private set
    var dialog by mutableStateOf<PhoneDialog?>(null)
        private set
    var policy by mutableStateOf(preferences.policy())
        private set
    var developerMode by mutableStateOf(preferences.developerMode())
        private set
    var language by mutableStateOf(PhoneLocale.selected(app))
        private set
    var deviceError by mutableStateOf<Int?>(null)
        private set
    var message by mutableStateOf<UiMessage?>(null)
        private set

    class UiMessage(val label: Int, val args: List<Any>)

    fun restore(saved: Bundle?) {
        if (restored) return
        restored = true
        if (saved == null) return
        tab = PhoneTab.entries.firstOrNull { it.name == saved.getString("tab") } ?: PhoneTab.LIBRARY
        secondary = SecondaryScreen.entries.firstOrNull { it.name == saved.getString("secondary") }
        playerOpen = saved.getBoolean("player")
        queueOpen = playerOpen && saved.getBoolean("queue")
        browse.restore(saved.getBundle("browse"))
        updateBrowseVisibility()
    }

    fun save(): Bundle = Bundle().apply {
        putString("tab", tab.name)
        putString("secondary", secondary?.name)
        putBoolean("player", playerOpen)
        putBoolean("queue", queueOpen)
        putBundle("browse", browse.save())
    }

    fun selectTab(next: PhoneTab) {
        if (browse.addInFlight && browse.hasSelection(false)) return
        if (tab != next) {
            browse.clearSelection(false)
            browse.changeTab(next)
        }
        tab = next
        secondary = null
        updateBrowseVisibility()
    }

    fun openDevice() {
        secondary = SecondaryScreen.DEVICES
        updateBrowseVisibility()
    }

    fun openAbout() {
        secondary = SecondaryScreen.ABOUT
        updateBrowseVisibility()
    }

    fun openPlayer() {
        dialog = null
        playerOpen = true
        updateBrowseVisibility()
    }

    fun collapsePlayer() {
        if (backTarget == BackLayer.PLAYER) back()
    }

    fun useNotificationEntry() {
        queueOpen = false
        secondary = null
        openPlayer()
    }

    fun openQueue() {
        if (!playerOpen || queueOpen) return
        queueOpen = true
        updateBrowseVisibility()
    }

    val backTarget: BackLayer
        get() {
            val selection = when {
                secondary != null -> false
                queueOpen -> browse.hasSelection(true)
                playerOpen -> false
                else -> browse.hasSelection(false)
            }
            return backLayer(dialog != null, selection, queueOpen, playerOpen,
                secondary != null, tab == PhoneTab.LIBRARY && browse.canGoBack)
        }

    fun back() {
        when (backTarget) {
            BackLayer.DIALOG -> dialog = null
            BackLayer.SELECTION -> browse.clearSelection(queueOpen)
            BackLayer.QUEUE -> queueOpen = false
            BackLayer.PLAYER -> playerOpen = false
            BackLayer.SECONDARY -> secondary = null
            BackLayer.LIBRARY -> if (browse.pop()) tab = PhoneTab.SEARCH
            BackLayer.EXIT -> Unit
        }
        updateBrowseVisibility()
    }

    fun openLibraryItem(item: LibraryItem) {
        if (browse.openItem(item, tab)) {
            tab = PhoneTab.LIBRARY
            updateBrowseVisibility()
        }
    }

    private fun updateBrowseVisibility() {
        browse.show(if (playerOpen || secondary != null) null else tab, queueOpen && secondary == null)
    }

    fun showDialog(next: PhoneDialog?) {
        dialog = next
    }

    fun languageChanged(value: AppLanguage) {
        language = value
    }

    fun saveConnectionPolicy(value: ConnectionPolicy) {
        if (!preferences.savePolicy(value)) {
            showMessage(R.string.connection_settings_storage_error)
            return
        }
        policy = value
        refreshConnectionSettings()
    }

    fun saveDeveloperMode(value: Boolean) {
        if (!preferences.saveDeveloperMode(value)) {
            showMessage(R.string.connection_settings_storage_error)
            return
        }
        developerMode = value
        ConnectionDiagnostics.setEnabled(value)
        refreshConnectionSettings()
    }

    private fun refreshConnectionSettings() {
        try {
            PhoneConnectionService.refreshConnectionSettings(getApplication())
        } catch (_: RuntimeException) {
            serviceUnavailable()
        }
    }

    fun switchTransport(transport: DiscoveredServer.Transport) {
        if (runtime.binder?.switchTransport(transport) == true) {
            deviceError = null
            runtime.refresh()
        }
    }

    fun forget() {
        if (runtime.binder?.forgetPairing() != true) {
            deviceError = R.string.pairing_storage_error
        } else {
            deviceError = null
            runtime.refresh()
        }
    }

    fun showDeviceError(label: Int?) {
        deviceError = label
    }

    fun showMessage(label: Int, vararg args: Any) {
        message = UiMessage(label, args.toList())
    }

    fun consumeMessage(shown: UiMessage) {
        if (message === shown) message = null
    }

    override fun connectionChanged(connection: ConnectionUi) {
        player.onConnection(connection)
        browse.onConnection(connection)
    }

    override fun remoteStateChanged(state: RemoteState) {
        player.onRemoteState(state)
        browse.onRemoteState(state)
    }

    override fun playbackChanged(snapshot: PlaybackUiSnapshot) = player.onPlayback(snapshot)
    override fun artworkChanged(artwork: Bitmap?) = player.onArtwork(artwork)
    override fun lyricsChanged(serverId: String?, lyrics: RemoteLyrics) = player.onLyrics(serverId, lyrics)

    override fun pairingFailed(error: RemoteClientController.PairingError) {
        deviceError = when (error) {
            RemoteClientController.PairingError.INVALID_QR -> R.string.pairing_invalid_qr
            RemoteClientController.PairingError.INVALID_TOKEN -> R.string.pairing_invalid_token
            RemoteClientController.PairingError.QR_REJECTED -> R.string.pairing_secret_rejected
            RemoteClientController.PairingError.TOKEN_REJECTED -> R.string.pairing_unauthorized
            RemoteClientController.PairingError.MANUAL_NETWORK -> R.string.pairing_network_error
            RemoteClientController.PairingError.STORAGE -> R.string.pairing_storage_error
            RemoteClientController.PairingError.NETWORK -> R.string.pairing_network_error_qr
        }
    }

    override fun pairingSucceeded(name: String) {
        deviceError = null
        showMessage(R.string.pairing_success_device, name)
    }

    override fun commandFailed(auth: Boolean) {
        player.onCommandFailure()
        showMessage(if (auth) R.string.status_auth_required else R.string.command_error)
    }

    override fun queueAddCompleted(id: Long, generation: Int, result: QueueAddResult?,
                                   failure: RemoteClientController.LibraryFailure?) =
        browse.onQueueAddCompleted(id, generation, result, failure)

    override fun serviceUnavailable() {
        showMessage(R.string.connection_service_error)
    }

    override fun onCleared() {
        runtime.detach()
        browse.close()
        player.close()
    }
}
