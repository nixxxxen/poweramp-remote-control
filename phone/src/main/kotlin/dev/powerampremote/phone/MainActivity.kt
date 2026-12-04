// This presentation stays in the same package as the existing Java service contracts.
@file:Suppress("EXPOSED_PACKAGE_PRIVATE_TYPE_FROM_INTERNAL_WARNING")

package dev.powerampremote.phone

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.util.UUID

/** Platform entry points. Screen state survives this host's recreation in the ViewModel. */
internal class MainActivity : LocaleAwareActivity() {
    private lateinit var model: PhoneViewModel
    private var scannerDeliveryId: String? = null
    private var directPermissionAttempted = false
    private var directPermissionInFlight = false

    private val scan = registerForActivityResult(ScanContract()) { result ->
        val id = scannerDeliveryId ?: UUID.randomUUID().toString()
        scannerDeliveryId = null
        val contents = result.contents ?: return@registerForActivityResult
        try {
            model.showDeviceError(null)
            PhoneConnectionService.requestQrPairing(this, contents, id)
        } catch (_: IllegalArgumentException) {
            model.showDeviceError(R.string.pairing_invalid_qr)
        } catch (_: RuntimeException) {
            model.showDeviceError(R.string.connection_service_error)
        }
    }

    private val directPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        directPermissionInFlight = false
        model.runtime.binder?.onDirectPermissionOrSettingsChanged()
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model = ViewModelProvider(this)[PhoneViewModel::class.java]
        model.restore(savedInstanceState?.getBundle("phone"))
        model.player.restoreReading(savedInstanceState?.getBundle("lyrics_reading"))
        directPermissionAttempted = savedInstanceState?.getBoolean("direct_permission_attempted") ?: false
        directPermissionInFlight = savedInstanceState?.getBoolean("direct_permission_in_flight") ?: false
        scannerDeliveryId = savedInstanceState?.getString("scanner_delivery_id")
        if (savedInstanceState == null) handleEntry(intent)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        try {
            PhoneConnectionService.start(this)
        } catch (_: RuntimeException) {
            model.serviceUnavailable()
        }
        setContent { PhoneApp(model, this) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && savedInstanceState == null &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onStart() {
        super.onStart()
        model.runtime.attach()
    }

    override fun onResume() {
        super.onResume()
        if (model.runtime.connection.value.status in directRecoveryStatuses) {
            model.runtime.binder?.onDirectPermissionOrSettingsChanged()
        }
    }

    override fun onStop() {
        model.player.saveReading()
        model.player.cancelSeekDrag()
        model.runtime.detach()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleEntry(intent)
    }

    private fun handleEntry(intent: Intent) {
        if (intent.action == ACTION_OPEN_PLAYER) model.useNotificationEntry()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBundle("phone", model.save())
        outState.putBundle("lyrics_reading", model.player.readingSnapshot())
        outState.putString("scanner_delivery_id", scannerDeliveryId)
        outState.putBoolean("direct_permission_attempted", directPermissionAttempted)
        outState.putBoolean("direct_permission_in_flight", directPermissionInFlight)
        super.onSaveInstanceState(outState)
    }

    internal fun launchScanner() {
        if (scannerDeliveryId != null) return
        model.showDeviceError(null)
        try {
            PhoneConnectionService.start(this)
        } catch (_: RuntimeException) {
            model.showDeviceError(R.string.connection_service_error)
            return
        }
        scannerDeliveryId = UUID.randomUUID().toString()
        try {
            scan.launch(ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt(getString(R.string.pairing_scan_prompt))
                .setBeepEnabled(false)
                .setBarcodeImageEnabled(false)
                .setCaptureActivity(QrScannerActivity::class.java)
                .setOrientationLocked(false)
                .addExtra(QrScannerActivity.EXTRA_REQUESTED_ORIENTATION,
                    QrScannerOrientation.fromCallerConfiguration(resources.configuration.orientation)))
        } catch (_: RuntimeException) {
            scannerDeliveryId = null
            model.showDeviceError(R.string.pairing_scanner_unavailable)
        }
    }

    internal fun submitManualPairing(token: String): Boolean {
        return try {
            PhoneConnectionService.requestManualPairing(this, token)
            model.showDeviceError(null)
            true
        } catch (_: IllegalArgumentException) {
            false
        } catch (_: RuntimeException) {
            model.showDeviceError(R.string.connection_service_error)
            true
        }
    }

    internal fun offerDirectPermission() {
        if (!directPermissionAttempted) requestDirectPermission()
    }

    internal fun requestDirectPermission() {
        if (directPermissionInFlight) return
        val permission = WifiDirectConnectionClient.requiredRuntimePermission()
        if (checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            model.runtime.binder?.onDirectPermissionOrSettingsChanged()
        } else if (directPermissionAttempted && !shouldShowRequestPermissionRationale(permission)) {
            openSystemSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        } else {
            directPermissionAttempted = true
            directPermissionInFlight = true
            directPermissions.launch(WifiDirectConnectionClient.requiredRuntimePermissions())
        }
    }

    internal fun openSystemSettings(action: String) {
        val intent = Intent(action)
        if (action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
            intent.data = Uri.fromParts("package", packageName, null)
        }
        try {
            startActivity(intent)
        } catch (_: RuntimeException) {
            if (action != Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
                openSystemSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            }
        }
    }

    internal fun selectLanguage(language: AppLanguage) {
        if (language == model.language) return
        if (!PhoneLocale.apply(this, language)) {
            model.showMessage(R.string.language_storage_error)
            return
        }
        model.languageChanged(language)
        PhoneConnectionService.refreshLanguage(this)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) recreate()
    }

    internal fun openLink(label: Int) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, getString(label).toUri()))
        } catch (_: RuntimeException) {
            model.showMessage(R.string.link_open_error)
        }
    }

    companion object {
        const val ACTION_OPEN_PLAYER = "dev.powerampremote.phone.action.OPEN_PLAYER"

        private val directRecoveryStatuses = setOf(
            RemoteClientController.Status.DIRECT_PERMISSION_REQUIRED,
            RemoteClientController.Status.DIRECT_LOCATION_REQUIRED,
            RemoteClientController.Status.DIRECT_WIFI_REQUIRED
        )
    }
}
