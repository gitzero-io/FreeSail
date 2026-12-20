package app.freesail.tv.update

import app.freesail.tv.R
import app.freesail.tv.install.ApkCheck
import app.freesail.tv.install.ApkIdentity
import app.freesail.tv.install.verifyApk
import kotlinx.serialization.Serializable

/**
 * What updates.json on the website says (written by scripts/make_version_json.py
 * from the signed APK, so the hash can't be mistyped).
 */
@Serializable
data class UpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val url: String,
    val sha256: String,
    val size: Long? = null,
    val notes: String = "",
    /** The lowest Android version (API level) the APK installs on. Version files from before this field don't say. */
    val minSdk: Int? = null,
)

/** Pure decisions about self-updates, kept apart from Android so they can be unit tested. */
object UpdateRules {
    const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000

    /**
     * What an update needs when its version file doesn't say: FreeSail after 0.8.5 needs Android 7 (API 24).
     * So without the field, Android 6 is offered nothing rather than something it can't install.
     */
    const val ASSUMED_MIN_SDK = 24

    private val HEX64 = Regex("^[0-9a-f]{64}$")

    /**
     * Automatic checks run at most once a day, and again if the clock jumped backwards or the last check
     * was made by another version ([checkedBy]; 0 = a version that didn't say).
     */
    fun shouldCheck(lastCheckMs: Long, nowMs: Long, installedCode: Long, checkedBy: Long): Boolean =
        checkedBy != installedCode || lastCheckMs <= 0 || nowMs < lastCheckMs || nowMs - lastCheckMs >= CHECK_INTERVAL_MS

    /**
     * A version file is only trusted if the APK comes from our own release
     * downloads ([allowedPrefix]), the hash is a full SHA-256, and the text is sane.
     * Anything else is ignored, as if there were no update.
     */
    fun isValid(u: UpdateInfo, allowedPrefix: String): Boolean =
        u.versionCode > 0 &&
            u.url.startsWith(allowedPrefix) && !u.url.contains("..") &&
            HEX64.matches(u.sha256) &&
            u.versionName.isNotBlank() && u.versionName.length <= 20 &&
            u.notes.length <= 300 &&
            (u.size == null || u.size in 1..200L * 1024 * 1024)

    /** The update to offer, or null: only a valid, strictly newer version that this Android ([sdkInt]) can install. */
    fun available(installedCode: Long, u: UpdateInfo?, allowedPrefix: String, sdkInt: Int): UpdateInfo? =
        newer(installedCode, u, allowedPrefix)?.takeIf { runsOn(it, sdkInt) }

    /** A valid, newer version that this Android is too old for, so Settings can say why nothing is offered; otherwise null. */
    fun tooNew(installedCode: Long, u: UpdateInfo?, allowedPrefix: String, sdkInt: Int): UpdateInfo? =
        newer(installedCode, u, allowedPrefix)?.takeIf { !runsOn(it, sdkInt) }

    fun minSdkOf(u: UpdateInfo): Int = u.minSdk ?: ASSUMED_MIN_SDK

    /** Can Android version [sdkInt] install [u]? Asked before offering it and again before downloading it. */
    fun runsOn(u: UpdateInfo, sdkInt: Int): Boolean = sdkInt >= minSdkOf(u)

    private fun newer(installedCode: Long, u: UpdateInfo?, allowedPrefix: String): UpdateInfo? =
        u?.takeIf { it.versionCode > installedCode && isValid(it, allowedPrefix) }

    /** "Later" quiets the top-bar badge for that version only; a newer one shows again. */
    fun highlight(available: UpdateInfo?, dismissedCode: Long): Boolean =
        available != null && available.versionCode > dismissedCode

    /**
     * After download, the file must be FreeSail itself, the advertised version,
     * and signed by the same key as the running app: the same rule as every app
     * install ([verifyApk]), including an unreadable signer failing on Android 9+.
     * Returns the message to show, or null if it may be installed.
     */
    fun verifyFile(expected: UpdateInfo, ownPackage: String, ownCert: String?, file: ApkIdentity?, sdkInt: Int): Int? =
        checkMessage(verifyApk(ownPackage, expected.versionCode, ownCert, file, sdkInt))

    /** Words for a self-update the checks stopped, or null when it passed. */
    fun checkMessage(check: ApkCheck): Int? = when (check) {
        ApkCheck.OK -> null
        ApkCheck.WRONG_PACKAGE -> R.string.upd_not_freesail
        ApkCheck.WRONG_VERSION -> R.string.upd_wrong_version
        ApkCheck.WRONG_KEY -> R.string.upd_wrong_key
        ApkCheck.UNVERIFIABLE -> R.string.inst_unverifiable
    }
}
