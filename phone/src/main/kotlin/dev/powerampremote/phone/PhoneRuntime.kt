// This presentation stays in the same package as the existing Java service contracts.
@file:Suppress("EXPOSED_PACKAGE_PRIVATE_TYPE_FROM_INTERNAL_WARNING")

package dev.powerampremote.phone

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.graphics.Bitmap
import android.os.IBinder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class ConnectionUi(
    val bound: Boolean = false,
    val status: RemoteClientController.Status = RemoteClientController.Status.SEARCHING,
    val device: PlayerDeviceSnapshot? = null,
    val generation: Int = -1,
    val bindingEpoch: Int = 0,
    val pairing: RemoteClientController.PairingMode = RemoteClientController.PairingMode.NONE,
    val switching: Boolean = false,
    val switchFailure: RemoteClientController.SwitchFailure = RemoteClientController.SwitchFailure.NONE
) {
    val serverId get() = device?.serverId
    val connected get() = bound && (status == RemoteClientController.Status.CONNECTED ||
        status == RemoteClientController.Status.CONNECTED_DIRECT)
}

/** The visible host subscribes to the existing local binder and receives its original replay. */
internal class PhoneRuntime(
    private val context: Context,
    private val observer: Observer
) : PhoneConnectionService.Listener {
    interface Observer {
        fun connectionChanged(connection: ConnectionUi)
        fun remoteStateChanged(state: RemoteState)
        fun playbackChanged(snapshot: PlaybackUiSnapshot)
        fun artworkChanged(artwork: Bitmap?)
        fun lyricsChanged(serverId: String?, lyrics: RemoteLyrics)
        fun pairingFailed(error: RemoteClientController.PairingError)
        fun pairingSucceeded(name: String)
        fun commandFailed(auth: Boolean)
        fun queueAddCompleted(id: Long, generation: Int, result: QueueAddResult?,
                              failure: RemoteClientController.LibraryFailure?)
        fun serviceUnavailable()
    }

    private val current = MutableStateFlow(ConnectionUi())
    val connection = current.asStateFlow()
    var binder: PhoneConnectionService.LocalBinder? = null
        private set
    var replaying: Boolean = false
        private set
    private var requested = false

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            if (!requested) return
            val local = service as? PhoneConnectionService.LocalBinder
            if (local == null) {
                lostBinding()
                return
            }
            binder = local
            replaying = true
            try {
                local.addListener(this@PhoneRuntime)
                local.consumePairingError()?.let(observer::pairingFailed)
            } finally {
                replaying = false
            }
        }

        override fun onServiceDisconnected(name: ComponentName) = lostBinding()
        override fun onNullBinding(name: ComponentName) = lostBinding()

        override fun onBindingDied(name: ComponentName) {
            detach()
            attach()
        }
    }

    fun attach() {
        if (requested) return
        requested = try {
            context.bindService(
                PhoneConnectionService.bindingIntent(context),
                serviceConnection,
                Context.BIND_AUTO_CREATE
            )
        } catch (_: RuntimeException) {
            false
        }
        if (!requested) lostBinding()
    }

    fun detach() {
        binder?.removeListener(this)
        binder = null
        if (requested) {
            requested = false
            context.unbindService(serviceConnection)
        }
        publish(current.value.copy(bound = false, bindingEpoch = current.value.bindingEpoch + 1))
    }

    private fun lostBinding() {
        binder?.removeListener(this)
        binder = null
        publish(current.value.copy(
            bound = false,
            status = RemoteClientController.Status.ERROR,
            bindingEpoch = current.value.bindingEpoch + 1
        ))
        observer.serviceUnavailable()
    }

    private fun publish(next: ConnectionUi) {
        current.value = next
        observer.connectionChanged(next)
    }

    fun refresh() {
        binder?.let { onStatusChanged(it.playerDeviceSnapshot().runtimeStatus, 0) }
    }

    override fun onStatusChanged(status: RemoteClientController.Status, retryDelayMilliseconds: Long) {
        val local = binder ?: return
        publish(ConnectionUi(
            bound = true,
            status = status,
            device = local.playerDeviceSnapshot(),
            generation = local.libraryConnectionGeneration(),
            bindingEpoch = current.value.bindingEpoch,
            pairing = local.pairingMode(),
            switching = local.switchingTransport(),
            switchFailure = local.switchFailure()
        ))
    }

    override fun onStateChanged(state: RemoteState, receivedRealtimeMilliseconds: Long) =
        observer.remoteStateChanged(state)

    override fun onPlaybackSnapshot(snapshot: PlaybackUiSnapshot) = observer.playbackChanged(snapshot)
    override fun onArtworkChanged(artwork: Bitmap?) = observer.artworkChanged(artwork)
    override fun onLyricsChanged(serverId: String?, lyrics: RemoteLyrics) =
        observer.lyricsChanged(serverId, lyrics)

    override fun onPairingFailed(error: RemoteClientController.PairingError) {
        binder?.consumePairingError()
        refresh()
        observer.pairingFailed(error)
    }

    override fun onPairingSucceeded(serviceName: String) {
        refresh()
        observer.pairingSucceeded(serviceName)
    }

    override fun onCommandError(authenticationError: Boolean) = observer.commandFailed(authenticationError)

    override fun onQueueAddCompleted(
        operationId: Long,
        connectionGeneration: Int,
        result: QueueAddResult?,
        failure: RemoteClientController.LibraryFailure?
    ) = observer.queueAddCompleted(operationId, connectionGeneration, result, failure)
}
