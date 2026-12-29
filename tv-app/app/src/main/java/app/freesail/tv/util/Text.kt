package app.freesail.tv.util

import app.freesail.tv.R

/** Number-pad entry for short codes (SPEC §4.5): 5-7 digits. */
data class CodeEntry(val digits: String = "") {
    fun press(d: Char): CodeEntry = if (d.isDigit() && digits.length < MAX) copy(digits = digits + d) else this
    fun backspace(): CodeEntry = copy(digits = digits.dropLast(1))
    fun clear(): CodeEntry = CodeEntry()
    val canSubmit: Boolean get() = digits.length in MIN..MAX

    companion object {
        const val MIN = 5
        const val MAX = 7
    }
}

/** A like count; likes gained in a period ([isDelta]) get a plus: "+12". */
fun formatLikesLabel(count: Int, isDelta: Boolean = false): String =
    if (isDelta && count > 0) "+${formatCount(count)}" else formatCount(count)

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

private val ANDROID_NAMES = mapOf(
    21 to "5.0", 22 to "5.1", 23 to "6.0", 24 to "7.0", 25 to "7.1", 26 to "8.0", 27 to "8.1", 28 to "9",
    29 to "10", 30 to "11", 31 to "12", 32 to "12L", 33 to "13", 34 to "14", 35 to "15", 36 to "16", 37 to "17",
)

fun androidVersionName(sdk: Int): String = ANDROID_NAMES[sdk] ?: if (sdk < 21) "4.x" else "API $sdk"

/** How long ago, as a number and the unit's string ("%1$sh"). */
data class Age(val n: Long, val unit: Int)

/** The time in a Postgres timestamp like 2026-12-09T14:52:47.12+00:00 (Supabase returns UTC). Null when unreadable. */
fun isoMillis(iso: String): Long? {
    val fmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
    return runCatching { fmt.parse(iso.take(19))!!.time }.getOrNull()
}

/** How long ago a Postgres timestamp was. Null when unreadable. */
fun ageOf(iso: String, nowMillis: Long = System.currentTimeMillis()): Age? {
    val then = isoMillis(iso) ?: return null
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

/** "642198" -> "642 198" and "12345678" -> "1234 5678", easier to read across a room. */
fun spacedCode(code: String): String =
    if (code.length == 6 || code.length == 8) code.take(code.length / 2) + " " + code.drop(code.length / 2) else code

/** The link in the "Send apps to this TV" QR code: the 8 digits, after '#' like [pairingLink]'s token. */
fun tvLinkLink(page: String, code: String): String = page.substringBefore('#') + "#c=" + code

/**
 * Link to an app's own share page: [page]<code>/?ref=<ref>. That page carries the
 * app's link preview (name, picture, card) for Discord, WhatsApp and the like; for
 * an app too new to have one yet, the website's 404 page sends people on to
 * [page]?c=<code>. The referral code is only added when it looks like one
 * (10 lowercase hex characters).
 */
fun shareLink(page: String, code: String, ref: String?): String {
    val base = page.substringBefore('#').substringBefore('?').trimEnd('/') + "/"
    val r = ref?.takeIf { Regex("^[0-9a-f]{10}$").matches(it) }
    return "$base$code/" + (r?.let { "?ref=$it" } ?: "")
}

/** What the screenshot row shows: the cover first, then the screenshots; no blanks or repeats. */
fun galleryImages(cover: String?, previews: List<String>, max: Int = 7): List<String> =
    (listOfNotNull(cover) + previews).map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(max)

/** Next picture in the full-screen viewer. Stops at the ends rather than wrapping round. */
fun galleryStep(index: Int, delta: Int, size: Int): Int =
    if (size <= 0) 0 else (index + delta).coerceIn(0, size - 1)
