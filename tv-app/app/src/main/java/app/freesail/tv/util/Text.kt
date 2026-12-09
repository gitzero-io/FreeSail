package app.freesail.tv.util

/** Plain-language permissions for the trust check (SPEC §4.8). */
data class PermissionLine(val text: String, val sensitive: Boolean)

private val PERMISSIONS: Map<String, PermissionLine> = mapOf(
    "RECORD_AUDIO" to PermissionLine("Can use the microphone", true),
    "CAMERA" to PermissionLine("Can use the camera", true),
    "ACCESS_FINE_LOCATION" to PermissionLine("Can see your precise location", true),
    "ACCESS_COARSE_LOCATION" to PermissionLine("Can see your approximate location", true),
    "READ_CONTACTS" to PermissionLine("Can read your contacts", true),
    "READ_EXTERNAL_STORAGE" to PermissionLine("Can read files on shared storage", true),
    "WRITE_EXTERNAL_STORAGE" to PermissionLine("Can change files on shared storage", true),
    "READ_MEDIA_IMAGES" to PermissionLine("Can read your photos", true),
    "READ_MEDIA_VIDEO" to PermissionLine("Can read your videos", true),
    "READ_MEDIA_AUDIO" to PermissionLine("Can read your music and audio", true),
    "READ_MEDIA_VISUAL_USER_SELECTED" to PermissionLine("Can read photos and videos you pick", true),
    "REQUEST_INSTALL_PACKAGES" to PermissionLine("Can ask to install other apps", true),
    "QUERY_ALL_PACKAGES" to PermissionLine("Can see every app installed on this TV", true),
    "SYSTEM_ALERT_WINDOW" to PermissionLine("Can draw over other apps", true),
    "BLUETOOTH_CONNECT" to PermissionLine("Can connect to Bluetooth devices", true),
    "INTERNET" to PermissionLine("Uses the internet", false),
    "ACCESS_NETWORK_STATE" to PermissionLine("Can see network connections", false),
    "ACCESS_WIFI_STATE" to PermissionLine("Can see Wi-Fi connections", false),
    "CHANGE_WIFI_STATE" to PermissionLine("Can turn Wi-Fi on or off", false),
    "CHANGE_WIFI_MULTICAST_STATE" to PermissionLine("Can find devices on your home network", false),
    "ACCESS_LOCAL_NETWORK" to PermissionLine("Can reach devices on your home network", false),
    "WAKE_LOCK" to PermissionLine("Can keep the TV awake", false),
    "RECEIVE_BOOT_COMPLETED" to PermissionLine("Starts when the TV turns on", false),
    "FOREGROUND_SERVICE" to PermissionLine("Can keep running in the background", false),
    "FOREGROUND_SERVICE_MEDIA_PLAYBACK" to PermissionLine("Can keep playing in the background", false),
    "FOREGROUND_SERVICE_DATA_SYNC" to PermissionLine("Can sync data in the background", false),
    "POST_NOTIFICATIONS" to PermissionLine("Can show notifications", false),
    "VIBRATE" to PermissionLine("Can vibrate controllers", false),
    "MODIFY_AUDIO_SETTINGS" to PermissionLine("Can change audio settings", false),
    "CAPTURE_KEYBOARD" to PermissionLine("Can capture keyboard input", false),
    "WRITE_EPG_DATA" to PermissionLine("Can add channels to the TV guide", false),
    "READ_EPG_DATA" to PermissionLine("Can read the TV guide", false),
    "USB_PERMISSION" to PermissionLine("Can use USB devices", false),
    "BROADCAST_STICKY" to PermissionLine("Can send system broadcasts", false),
)

/** Sensitive permissions first; app-internal ones (e.g. *DYNAMIC_RECEIVER_NOT_EXPORTED*) hidden. */
fun describePermissions(raw: List<String>): List<PermissionLine> =
    raw.asSequence()
        .filterNot { it.endsWith("DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION") }
        .map { full ->
            val short = full.substringAfterLast('.')
            PERMISSIONS[short] ?: PermissionLine("Other: ${short.lowercase().replace('_', ' ')}", false)
        }
        .distinct()
        .sortedByDescending { it.sensitive }
        .toList()

/** Number-pad entry for short codes (SPEC §4.5): 5-7 digits. */
data class CodeEntry(val digits: String = "") {
    fun press(d: Char): CodeEntry = if (d.isDigit() && digits.length < MAX) copy(digits = digits + d) else this
    fun backspace(): CodeEntry = copy(digits = digits.dropLast(1))
    val canSubmit: Boolean get() = digits.length in MIN..MAX

    companion object {
        const val MIN = 5
        const val MAX = 7
    }
}

fun formatCount(n: Int): String = when {
    n >= 1_000_000 -> "%.1fM".format(n / 1_000_000.0)
    n >= 10_000 -> "${n / 1000}k"
    n >= 1_000 -> "%.1fk".format(n / 1000.0)
    else -> n.toString()
}

fun shortCert(hex: String): String = hex.take(8).uppercase().chunked(4).joinToString(" ") + " … " + hex.takeLast(4).uppercase()
