package dev.powerampremote.phone

import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun ConnectionPill(connection: ConnectionUi, action: () -> Unit) {
    val presence = ConnectionIndicatorPolicy.resolve(connection.status)
    val (label, description, color) = when (presence) {
        ConnectionIndicatorPolicy.PresentationState.LAN -> Triple(
            R.string.connection_indicator_lan, R.string.connection_indicator_description_lan, Color(0xff9ee3c3))
        ConnectionIndicatorPolicy.PresentationState.WI_FI_DIRECT -> Triple(
            R.string.connection_indicator_wifi_direct, R.string.connection_indicator_description_wifi_direct, Color(0xff9ee3c3))
        ConnectionIndicatorPolicy.PresentationState.CONNECTING -> Triple(
            R.string.connection_indicator_connecting, R.string.connection_indicator_description_connecting, Color(0xffffd18d))
        ConnectionIndicatorPolicy.PresentationState.DISCONNECTED -> Triple(
            R.string.connection_indicator_disconnected, R.string.connection_indicator_description_disconnected, Color(0xffbbc2d1))
    }
    val spoken = stringResource(description)
    Box(
        Modifier.heightIn(min = 48.dp).clip(CircleShape)
            .clickable(role = Role.Button, onClick = action)
            .semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier.clip(CircleShape).background(PhonePanel).padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(7.dp).background(color, CircleShape))
            Text(stringResource(label), Modifier.widthIn(max = 110.dp), maxLines = 1,
                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
internal fun SettingsScreen(model: PhoneViewModel, connection: ConnectionUi) {
    Column(Modifier.fillMaxSize()) {
        PhoneHeader(stringResource(R.string.settings), large = true) {
            ConnectionPill(connection, model::openDevice)
        }
        SettingsBody {
            SettingsGroup(R.string.connection_settings_title) {
                SettingsLink(R.string.player_devices, onClick = model::openDevice)
                SettingSwitch(R.string.connection_allow_direct, model.policy.allowsDirect()) {
                    model.saveConnectionPolicy(ConnectionPolicy.fromSwitches(
                        it, model.policy == ConnectionPolicy.DIRECT_PREFERRED))
                }
                SettingSwitch(
                    R.string.connection_prefer_direct,
                    model.policy == ConnectionPolicy.DIRECT_PREFERRED,
                    model.policy.allowsDirect()
                ) {
                    model.saveConnectionPolicy(ConnectionPolicy.fromSwitches(model.policy.allowsDirect(), it))
                }
            }
            SettingsGroup {
                SettingsLink(R.string.app_language, stringResource(model.language.label())) {
                    model.showDialog(PhoneDialog.LANGUAGE)
                }
                SettingsLink(R.string.settings_open_about, onClick = model::openAbout)
            }
            SettingsGroup {
                SettingSwitch(R.string.connection_developer_mode, model.developerMode,
                    onChange = model::saveDeveloperMode)
                if (model.developerMode) SettingsLink(R.string.connection_view_logs) {
                    model.showDialog(PhoneDialog.LOGS)
                }
            }
        }
    }
}

@Composable
private fun SettingsBody(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
            start = ScreenPadding, end = ScreenPadding, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content
    )
}

@Composable
private fun SettingsGroup(label: Int? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label != null) {
            Text(stringResource(label), Modifier.padding(start = 4.dp).semantics { heading() },
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
        Column(Modifier.fillMaxWidth().clip(CardShape).background(PhoneCard), content = content)
    }
}

@Composable
private fun SettingsLink(label: Int, subtitle: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium)
        }
        PhoneIcon(R.drawable.ic_chevron, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingSwitch(label: Int, value: Boolean, enabled: Boolean = true,
                          onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 62.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(stringResource(label), Modifier.weight(1f), color = actionColor(enabled),
            style = MaterialTheme.typography.titleMedium)
        Switch(checked = value, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
internal fun PlayerDevicesScreen(model: PhoneViewModel, activity: MainActivity, connection: ConnectionUi) {
    val device = connection.device
    val pairing = connection.pairing != RemoteClientController.PairingMode.NONE
    val managePairing = !pairing && !connection.switching
    val switchAvailable = managePairing && connection.bound && device?.saved == true &&
        connection.status != RemoteClientController.Status.AUTH_REQUIRED
    Column(Modifier.fillMaxSize()) {
        PhoneHeader(stringResource(R.string.player_devices), back = model::back)
        SettingsBody {
            if (device?.saved == true) {
                Column(
                    Modifier.fillMaxWidth().clip(CardShape).background(PhoneCard).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(device.deviceName.orEmpty(), style = MaterialTheme.typography.headlineSmall)
                    Text(
                        stringResource(if (connection.connected && !connection.switching) R.string.device_connected
                            else connection.status.label()),
                        color = if (connection.connected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(stringResource(when (device.transport) {
                        PlayerDeviceSnapshot.Transport.LAN -> R.string.transport_lan
                        PlayerDeviceSnapshot.Transport.WIFI_DIRECT -> R.string.transport_wifi_direct
                        else -> R.string.transport_none
                    }), style = MaterialTheme.typography.labelLarge)
                    SelectionContainer {
                        Text(
                            stringResource(R.string.device_diagnostics, device.serviceName.orEmpty(), device.apiVersion,
                                device.serverId.orEmpty(), device.endpoint ?: stringResource(R.string.endpoint_not_connected),
                                stringResource(device.runtimeStatus.label())),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { model.switchTransport(DiscoveredServer.Transport.WIFI_DIRECT) },
                        enabled = switchAvailable && model.policy.allowsDirect() &&
                            device.transport != PlayerDeviceSnapshot.Transport.WIFI_DIRECT
                    ) { Text(stringResource(R.string.connection_switch_direct)) }
                    FilledTonalButton(
                        onClick = {
                            if (model.policy == ConnectionPolicy.DIRECT_PREFERRED) model.showDialog(PhoneDialog.SWITCH_LAN)
                            else model.switchTransport(DiscoveredServer.Transport.LAN)
                        },
                        enabled = switchAvailable && device.transport != PlayerDeviceSnapshot.Transport.LAN
                    ) { Text(stringResource(R.string.connection_switch_lan)) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { model.showDialog(PhoneDialog.PAIR_METHOD) }, enabled = managePairing) {
                        Text(stringResource(R.string.repair_player))
                    }
                    TextButton(onClick = { model.showDialog(PhoneDialog.FORGET) },
                        enabled = connection.bound && !pairing) {
                        Text(stringResource(R.string.forget_device), color = if (connection.bound && !pairing)
                            MaterialTheme.colorScheme.error else Color.Unspecified)
                    }
                }
            } else {
                Text(stringResource(R.string.no_player_devices), style = MaterialTheme.typography.bodyLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = activity::launchScanner, enabled = managePairing) {
                        Text(stringResource(R.string.scan_qr_code))
                    }
                    FilledTonalButton(onClick = { model.showDialog(PhoneDialog.MANUAL_PAIR) }, enabled = managePairing) {
                        Text(stringResource(R.string.enter_token_manually))
                    }
                }
            }
            if (pairing) {
                val verifying = connection.status == RemoteClientController.Status.VERIFYING
                val label = when (connection.pairing) {
                    RemoteClientController.PairingMode.MANUAL_TOKEN ->
                        if (verifying) R.string.pairing_verifying_manual else R.string.pairing_searching_manual
                    else -> if (verifying) R.string.pairing_exchanging else R.string.pairing_searching_target
                }
                PanelMessage(label, loading = true)
            }
            if (pairing || device?.saved == true) {
                ConnectionRecovery(model, activity, connection)
            }
            val error = model.deviceError ?: connection.switchFailure.label()
            if (error != null) {
                Text(stringResource(error), Modifier.padding(horizontal = 6.dp),
                    color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun ConnectionRecovery(model: PhoneViewModel, activity: MainActivity, connection: ConnectionUi) {
    val actionable = when (connection.switchFailure) {
        RemoteClientController.SwitchFailure.PERMISSION -> RemoteClientController.Status.DIRECT_PERMISSION_REQUIRED
        RemoteClientController.SwitchFailure.LOCATION -> RemoteClientController.Status.DIRECT_LOCATION_REQUIRED
        RemoteClientController.SwitchFailure.WIFI -> RemoteClientController.Status.DIRECT_WIFI_REQUIRED
        else -> connection.status
    }
    val (label, action) = when (actionable) {
        RemoteClientController.Status.DIRECT_PERMISSION_REQUIRED ->
            R.string.direct_action_permission to activity::requestDirectPermission
        RemoteClientController.Status.DIRECT_LOCATION_REQUIRED -> R.string.direct_action_location to {
            activity.openSystemSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        }
        RemoteClientController.Status.DIRECT_WIFI_REQUIRED -> R.string.direct_action_wifi to {
            activity.openSystemSettings(Settings.ACTION_WIFI_SETTINGS)
        }
        RemoteClientController.Status.DIRECT_ACTION_REQUIRED -> R.string.direct_action_retry to {
            model.runtime.binder?.retryDirectConnection(); Unit
        }
        RemoteClientController.Status.DIRECT_UNSUPPORTED, RemoteClientController.Status.SERVER_UNAVAILABLE ->
            R.string.direct_action_retry_lan to { model.runtime.binder?.retryLanDiscovery(); Unit }
        else -> {
            if (connection.pairing != RemoteClientController.PairingMode.NONE &&
                actionable == RemoteClientController.Status.DIRECT_WAITING_APPROVAL) {
                Text(stringResource(R.string.connection_waiting_approval))
            }
            return
        }
    }
    FilledTonalButton(onClick = action) { Text(stringResource(label)) }
}

@Composable
internal fun AboutScreen(model: PhoneViewModel, activity: MainActivity) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val info = remember(context) {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }
    @Suppress("DEPRECATION")
    val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info?.longVersionCode
        else info?.versionCode?.toLong()
    Column(Modifier.fillMaxSize()) {
        PhoneHeader(stringResource(R.string.about), back = model::back)
        SettingsBody {
            Column(
                Modifier.fillMaxWidth().clip(CardShape).background(PhoneCard).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.about_product_name), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.about_description))
                Text(stringResource(R.string.about_version_name,
                    info?.versionName ?: stringResource(R.string.about_version_unavailable)))
                Text(stringResource(R.string.about_version_code, code ?: 0L))
                Text(stringResource(R.string.about_local_api))
                Text(stringResource(R.string.about_license), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SettingsGroup {
                SettingsLink(R.string.about_open_repository) { activity.openLink(R.string.repository_url) }
                SettingsLink(R.string.about_open_third_party) { activity.openLink(R.string.third_party_notices_url) }
            }
        }
    }
}

@Composable
internal fun PhoneDialogs(model: PhoneViewModel, activity: MainActivity) {
    val close = { model.showDialog(null) }
    when (model.dialog) {
        PhoneDialog.LANGUAGE -> ChoiceDialog(
            R.string.app_language,
            AppLanguage.values().map { stringResource(it.label()) },
            AppLanguage.values().indexOf(model.language), close
        ) { model.showDialog(null); activity.selectLanguage(AppLanguage.values()[it]) }
        PhoneDialog.SORT -> {
            val sort = model.browse.library.page?.request?.sort ?: LibrarySort.POWERAMP
            val criteria = LibrarySort.Criterion.values().filter { model.browse.capabilities.supports(it) }
            ChoiceDialog(R.string.library_sort_dialog_title,
                criteria.map { stringResource(it.label()) }, criteria.indexOf(sort.criterion), close) {
                model.browse.changeSort(LibrarySort.forCriterion(criteria[it]))
                close()
            }
        }
        PhoneDialog.RATING -> ChoiceDialog(R.string.rating_dialog_title,
            stringArrayResource(R.array.rating_options).toList(), model.player.controls.rating ?: 0, close) {
            model.player.setRating(it)
            close()
        }
        PhoneDialog.PAIR_METHOD -> ChoiceDialog(R.string.repair_player, listOf(
            stringResource(R.string.scan_qr_code), stringResource(R.string.enter_token_manually)
        ), null, close) {
            if (it == 0) {
                close()
                activity.launchScanner()
            } else model.showDialog(PhoneDialog.MANUAL_PAIR)
        }
        PhoneDialog.MANUAL_PAIR -> ManualPairDialog(activity, close)
        PhoneDialog.FORGET -> ConfirmDialog(R.string.forget_device_title, R.string.forget_device_message,
            R.string.forget_device_confirm, close) { close(); model.forget() }
        PhoneDialog.SWITCH_LAN -> ConfirmDialog(R.string.connection_switch_lan,
            R.string.connection_switch_lan_confirmation, R.string.connection_switch_lan, close) {
            close()
            model.switchTransport(DiscoveredServer.Transport.LAN)
        }
        PhoneDialog.LOGS -> ConnectionLogDialog(close)
        null -> Unit
    }
}

@Composable
private fun ChoiceDialog(label: Int, options: List<String>, selected: Int?, close: () -> Unit,
                         select: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(label)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                options.forEachIndexed { index, text ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedChoiceShape)
                            .then(
                                if (selected == null) Modifier.clickable(role = Role.Button) { select(index) }
                                else Modifier.selectable(selected == index, role = Role.RadioButton) { select(index) }
                            ).heightIn(min = 48.dp).padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selected != null) RadioButton(selected == index, onClick = null)
                        Text(text, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } }
    )
}

private val RoundedChoiceShape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)

@Composable
private fun ConfirmDialog(title: Int, body: Int, action: Int, close: () -> Unit, confirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(body), Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = confirm) { Text(stringResource(action)) } },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun ManualPairDialog(activity: MainActivity, close: () -> Unit) {
    var token by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val submit = {
        if (activity.submitManualPairing(token)) close() else error = true
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.manual_pairing_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.manual_pairing_instruction))
                OutlinedTextField(
                    value = token, onValueChange = { if (it.length <= 64) { token = it; error = false } },
                    label = { Text(stringResource(R.string.token_hint)) },
                    singleLine = true, isError = error,
                    supportingText = if (error) ({ Text(stringResource(R.string.pairing_invalid_token)) }) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() })
                )
            }
        },
        confirmButton = { TextButton(onClick = submit) { Text(stringResource(R.string.manual_pairing_submit)) } },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConnectionLogDialog(close: () -> Unit) {
    var entries by remember { mutableStateOf(ConnectionDiagnostics.snapshot().toList()) }
    var stickToEnd by remember { mutableStateOf(true) }
    val scroll = rememberScrollState()
    LaunchedEffect(entries) {
        if (stickToEnd) {
            withFrameNanos { }
            scroll.scrollTo(scroll.maxValue)
        }
    }
    BasicAlertDialog(onDismissRequest = close) {
        Surface(shape = CardShape, color = PhoneCard) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.connection_logs_title), style = MaterialTheme.typography.headlineSmall)
                SelectionContainer(Modifier.weight(1f, fill = false)) {
                    Text(entries.joinToString("\n").ifBlank { stringResource(R.string.connection_logs_empty) },
                        Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(scroll),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        stickToEnd = scroll.value >= scroll.maxValue - 32
                        entries = ConnectionDiagnostics.snapshot().toList()
                    }) { Text(stringResource(R.string.connection_logs_refresh)) }
                    TextButton(onClick = {
                        stickToEnd = false
                        ConnectionDiagnostics.clear()
                        entries = ConnectionDiagnostics.snapshot().toList()
                    }) { Text(stringResource(R.string.connection_logs_clear)) }
                    TextButton(onClick = close) { Text(stringResource(R.string.connection_logs_close)) }
                }
            }
        }
    }
}

private fun AppLanguage.label() = when (this) {
    AppLanguage.RUSSIAN -> R.string.language_russian
    AppLanguage.ENGLISH -> R.string.language_english
    AppLanguage.SYSTEM -> R.string.language_system_default
}

private fun RemoteClientController.Status.label() = when (this) {
    RemoteClientController.Status.SEARCHING -> R.string.runtime_status_searching
    RemoteClientController.Status.PAIRING -> R.string.runtime_status_pairing
    RemoteClientController.Status.VERIFYING -> R.string.runtime_status_verifying
    RemoteClientController.Status.CONNECTING -> R.string.runtime_status_connecting
    RemoteClientController.Status.CONNECTED -> R.string.runtime_status_connected
    RemoteClientController.Status.DIRECT_SEARCHING -> R.string.runtime_status_direct_searching
    RemoteClientController.Status.DIRECT_PERMISSION_REQUIRED -> R.string.runtime_status_direct_permission
    RemoteClientController.Status.DIRECT_LOCATION_REQUIRED -> R.string.runtime_status_direct_location
    RemoteClientController.Status.DIRECT_WIFI_REQUIRED -> R.string.runtime_status_direct_wifi
    RemoteClientController.Status.DIRECT_CONNECTING -> R.string.runtime_status_direct_connecting
    RemoteClientController.Status.DIRECT_WAITING_APPROVAL -> R.string.connection_waiting_approval
    RemoteClientController.Status.SWITCHING -> R.string.connection_switching
    RemoteClientController.Status.SERVER_UNAVAILABLE -> R.string.connection_server_unavailable
    RemoteClientController.Status.CONNECTED_DIRECT -> R.string.runtime_status_connected_direct
    RemoteClientController.Status.DIRECT_UNSUPPORTED -> R.string.runtime_status_direct_unsupported
    RemoteClientController.Status.DIRECT_ACTION_REQUIRED -> R.string.runtime_status_direct_action
    RemoteClientController.Status.RETRYING -> R.string.runtime_status_retrying
    RemoteClientController.Status.AUTH_REQUIRED -> R.string.runtime_status_auth_required
    RemoteClientController.Status.ERROR -> R.string.runtime_status_error
}

private fun RemoteClientController.SwitchFailure.label(): Int? = when (this) {
    RemoteClientController.SwitchFailure.TIMEOUT -> R.string.connection_switch_timeout
    RemoteClientController.SwitchFailure.PERMISSION -> R.string.runtime_status_direct_permission
    RemoteClientController.SwitchFailure.LOCATION -> R.string.runtime_status_direct_location
    RemoteClientController.SwitchFailure.WIFI -> R.string.runtime_status_direct_wifi
    RemoteClientController.SwitchFailure.UNSUPPORTED -> R.string.runtime_status_direct_unsupported
    RemoteClientController.SwitchFailure.DIRECT_FAILED -> R.string.connection_switch_failed
    RemoteClientController.SwitchFailure.NONE -> null
}
