package dev.powerampremote.phone

internal enum class PhoneTab(val label: Int, val icon: Int) {
    LIBRARY(R.string.nav_library, R.drawable.ic_nav_library),
    SEARCH(R.string.nav_search, R.drawable.ic_nav_search),
    SETTINGS(R.string.nav_settings, R.drawable.ic_nav_settings)
}

internal enum class SecondaryScreen { DEVICES, ABOUT }
internal enum class PhoneDialog { LANGUAGE, LOGS, SORT, RATING, PAIR_METHOD, MANUAL_PAIR, FORGET, SWITCH_LAN }
internal enum class BackLayer { DIALOG, SELECTION, QUEUE, PLAYER, SECONDARY, LIBRARY, EXIT }

internal fun backLayer(
    dialog: Boolean,
    selection: Boolean,
    queue: Boolean,
    player: Boolean,
    secondary: Boolean,
    library: Boolean
): BackLayer = when {
    dialog -> BackLayer.DIALOG
    secondary -> BackLayer.SECONDARY
    selection -> BackLayer.SELECTION
    queue -> BackLayer.QUEUE
    player -> BackLayer.PLAYER
    library -> BackLayer.LIBRARY
    else -> BackLayer.EXIT
}
