package app.freesail.tv.util

import app.freesail.tv.R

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

/** Design style: "4,812" up to 99,999, then "123k", "1.2M". */
fun formatCount(n: Int): String = when {
    n >= 1_000_000 -> String.format(Lang.locale, "%.1fM", n / 1_000_000.0)
    n >= 100_000 -> "${n / 1000}k"
    else -> String.format(Lang.locale, "%,d", n)
}

fun formatSize(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> String.format(Lang.locale, "%.1f GB", bytes / 1e9)
    bytes >= 1_000_000 -> "${(bytes / 1e6).toInt().coerceAtLeast(1)} MB"
    else -> "${(bytes / 1e3).toInt().coerceAtLeast(1)} KB"
}

/**
 * One plain sentence for the trust card ("Uses the internet. Can use the
 * microphone and see your approximate location."). Sensitive access is
 * always named; harmless permissions are left to the detail list.
 */
fun permissionSummary(raw: List<String>): String {
    val internet = raw.any { it.endsWith(".INTERNET") || it == "INTERNET" }
    val sensitive = describePermissions(raw).filter { it.sensitive }.map { it.text.removePrefix("Can ") }
    val lead = if (internet) "Uses the internet. " else ""
    if (sensitive.isEmpty()) return lead + "No access to your files, microphone, camera or location."
    val named = sensitive.take(4)
    val more = sensitive.size - named.size
    val list = when {
        more > 0 -> named.joinToString(", ") + " and ${more} more"
        named.size == 1 -> named[0]
        else -> named.dropLast(1).joinToString(", ") + " and " + named.last()
    }
    return "${lead}Can $list."
}

private val ANDROID_NAMES = mapOf(
    21 to "5.0", 22 to "5.1", 23 to "6.0", 24 to "7.0", 25 to "7.1", 26 to "8.0", 27 to "8.1", 28 to "9",
    29 to "10", 30 to "11", 31 to "12", 32 to "12L", 33 to "13", 34 to "14", 35 to "15", 36 to "16", 37 to "17",
)

fun androidVersionName(sdk: Int): String = ANDROID_NAMES[sdk] ?: if (sdk < 21) "4.x" else "API $sdk"

/** How long ago, as a number and the unit's string ("%1$sh"). */
data class Age(val n: Long, val unit: Int)

/** From a Postgres timestamp like 2026-12-09T14:52:47.12+00:00 (Supabase returns UTC). Null when unreadable. */
fun ageOf(iso: String, nowMillis: Long = System.currentTimeMillis()): Age? {
    val fmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
    val then = runCatching { fmt.parse(iso.take(19))!!.time }.getOrNull() ?: return null
    val mins = ((nowMillis - then) / 60_000).coerceAtLeast(0)
    return when {
        mins < 1 -> Age(0, R.string.age_now)
        mins < 60 -> Age(mins, R.string.age_m)
        mins < 60 * 24 -> Age(mins / 60, R.string.age_h)
        mins < 60 * 24 * 30 -> Age(mins / (60 * 24), R.string.age_d)
        mins < 60 * 24 * 365 -> Age(mins / (60 * 24 * 30), R.string.age_mo)
        else -> Age(mins / (60 * 24 * 365), R.string.age_y)
    }
}

/** "2h", "5d", "now". */
fun ageLabel(iso: String): String = ageOf(iso)?.let { t(it.unit, it.n) } ?: ""

fun shortCert(hex: String): String = hex.take(8).uppercase().chunked(4).joinToString(" ") + " … " + hex.takeLast(4).uppercase()

private const val STORAGE_PUBLIC = "/storage/v1/object/public/"

/**
 * Image URLs from FreeSail storage are re-pointed at [base] (this build's
 * Supabase URL). Seed data stores bare paths, and locally the posting
 * function records the server's internal address (http://kong:8000), which
 * a TV can't reach. Other URLs pass through unchanged.
 */
fun resolveStorageUrl(url: String?, base: String): String? {
    if (url.isNullOrBlank()) return null
    val i = url.indexOf(STORAGE_PUBLIC)
    return if (i >= 0) base.trimEnd('/') + url.substring(i) else url
}

/**
 * The link in the "Post an app" QR code. The token goes after '#', so it is
 * never sent to the web server hosting the page (browsers keep the part after
 * '#' to themselves); the page reads it and removes it from the address bar.
 */
fun pairingLink(page: String, token: String): String = page.substringBefore('#') + "#t=" + token

/** The page address as people can type it: no scheme, query or trailing slash. */
fun typeableAddress(page: String): String =
    page.substringBefore('#').substringBefore('?').substringAfter("://").trimEnd('/')

/** "642198" -> "642 198", easier to read across a room. */
fun spacedCode(code: String): String = if (code.length == 6) code.take(3) + " " + code.drop(3) else code

/**
 * Link to an app's share page: [page]?c=<code>&ref=<ref>. GitHub Pages can't
 * serve /a/<code> paths, so the code is a query parameter. The referral code
 * is only added when it looks like one (10 lowercase hex characters).
 */
fun shareLink(page: String, code: String, ref: String?): String {
    val base = page.substringBefore('#').substringBefore('?')
    val r = ref?.takeIf { Regex("^[0-9a-f]{10}$").matches(it) }
    return "$base?c=$code" + (r?.let { "&ref=$it" } ?: "")
}

/** What the screenshot row shows: the cover first, then the screenshots; no blanks or repeats. */
fun galleryImages(cover: String?, previews: List<String>, max: Int = 7): List<String> =
    (listOfNotNull(cover) + previews).map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(max)

/** Next picture in the full-screen viewer. Stops at the ends rather than wrapping round. */
fun galleryStep(index: Int, delta: Int, size: Int): Int =
    if (size <= 0) 0 else (index + delta).coerceIn(0, size - 1)
