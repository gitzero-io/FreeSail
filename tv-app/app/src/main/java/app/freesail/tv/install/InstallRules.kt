package app.freesail.tv.install

import android.content.pm.PackageInstaller
import app.freesail.tv.R
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/**
 * Pure logic that protects users during installs. No Android classes (only constants), so
 * it's covered by plain unit tests (app/src/test).
 */

/** SHA-256 of a stream, reporting progress as bytes are read. */
fun sha256Hex(input: InputStream, onBytes: (Long) -> Unit = {}): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        val n = input.read(buf)
        if (n < 0) break
        digest.update(buf, 0, n)
        total += n
        onBytes(total)
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/** Copies [input] to [output] and returns the SHA-256 of exactly the bytes copied. */
fun copyWithSha256(input: InputStream, output: OutputStream, onBytes: (Long) -> Unit = {}): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        val n = input.read(buf)
        if (n < 0) break
        output.write(buf, 0, n)
        digest.update(buf, 0, n)
        total += n
        onBytes(total)
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/**
 * Copies a verified file into Android's install session, hashing the bytes as
 * they go. False if they no longer match [expectedSha256] (the file changed on
 * disk after it was checked): the caller must then abandon the session.
 */
fun copyVerifying(input: InputStream, output: OutputStream, expectedSha256: String): Boolean =
    hashMatches(copyWithSha256(input, output), expectedSha256)

/** The downloaded file must be exactly the file the listing describes. */
fun hashMatches(actualHex: String, expectedHex: String): Boolean =
    expectedHex.length == 64 && actualHex.equals(expectedHex, ignoreCase = true)

data class InstalledInfo(
    val versionCode: Long, val certSha256: String?, val versionName: String? = null,
    /** When it was first installed; updates don't change it. */
    val installedAt: Long = 0,
)

sealed interface InstallState {
    data object NotInstalled : InstallState
    data object UpToDate : InstallState
    data object UpdateAvailable : InstallState
    /** Installed copy is signed by someone else: Android would refuse the update anyway. */
    data object SignedDifferently : InstallState
}

/**
 * "Update available" only when the listing has a higher version code AND the
 * same signing certificate as what's installed (SPEC §4.7). A different
 * signer means a different publisher; offering it would fail at best and
 * mislead at worst.
 */
fun installState(installed: InstalledInfo?, listingVersionCode: Long, listingCert: String): InstallState = when {
    installed == null -> InstallState.NotInstalled
    installed.certSha256 == null || !installed.certSha256.equals(listingCert, ignoreCase = true) -> InstallState.SignedDifferently
    listingVersionCode > installed.versionCode -> InstallState.UpdateAvailable
    else -> InstallState.UpToDate
}

/** The signer(s) Android read from an APK. */
sealed interface Signers {
    data class One(val certSha256: String) : Signers
    /** Signed by more than one certificate: never a FreeSail listing (the worker refuses them). */
    data object Several : Signers
    /** Android gave no signer at all. */
    data object Unreadable : Signers
}

/** What a downloaded APK says it is (read by Android from the file itself). */
data class ApkIdentity(val packageName: String, val versionCode: Long, val signers: Signers)

/** The result of [verifyApk]. */
enum class ApkCheck { OK, WRONG_PACKAGE, WRONG_VERSION, WRONG_KEY, UNVERIFIABLE }

private val HEX64 = Regex("^[0-9a-fA-F]{64}$")

/**
 * From Android 7 (API 24) Android reads v1 and v2 signers from an APK file, so
 * a signer is required. Android 6 (API 23) keeps the hash-only fallback for an
 * unreadable signer: the hash already ties the file to the one the catalog inspected.
 */
const val SIGNER_REQUIRED_FROM_SDK = 24

/**
 * The catalog's version code is what the worker's aapt2 reports: the manifest's
 * versionCode, without versionCodeMajor. Android 9+ reports both together
 * (major in the upper 32 bits), so compare only the part the catalog has.
 */
fun catalogVersionCode(fileVersionCode: Long): Long = fileVersionCode and 0xFFFF_FFFFL

/**
 * Before anything is handed to Android's installer, the downloaded APK must be
 * the package, version and signer the listing promised. Runs after the hash check.
 *
 * - [file] null: Android couldn't read it as an APK at all -> [ApkCheck.WRONG_PACKAGE].
 * - [expectedCert] missing or malformed: nothing to compare against -> [ApkCheck.UNVERIFIABLE].
 * - Several signers -> [ApkCheck.WRONG_KEY], on every Android version.
 * - No signer read: fails ([ApkCheck.UNVERIFIABLE]) from Android 7; allowed only on Android 6.
 */
fun verifyApk(expectedPackage: String, expectedVersionCode: Long, expectedCert: String?, file: ApkIdentity?, sdkInt: Int): ApkCheck {
    if (file == null || file.packageName != expectedPackage) return ApkCheck.WRONG_PACKAGE
    if (catalogVersionCode(file.versionCode) != expectedVersionCode) return ApkCheck.WRONG_VERSION
    if (expectedCert == null || !HEX64.matches(expectedCert)) return ApkCheck.UNVERIFIABLE
    return when (val s = file.signers) {
        Signers.Several -> ApkCheck.WRONG_KEY
        Signers.Unreadable -> if (sdkInt >= SIGNER_REQUIRED_FROM_SDK) ApkCheck.UNVERIFIABLE else ApkCheck.OK
        is Signers.One -> if (s.certSha256.equals(expectedCert, ignoreCase = true)) ApkCheck.OK else ApkCheck.WRONG_KEY
    }
}

/**
 * The signer an app install must have: the app's and its version's certificate,
 * which must agree. Null if they don't (a catalog inconsistency): the install then
 * fails as unverifiable instead of trusting either one.
 */
fun listingCert(appCert: String, versionCert: String): String? =
    versionCert.takeIf { it.equals(appCert, ignoreCase = true) && HEX64.matches(it) }

/** Words for an app install the checks stopped, or null when it passed. */
fun appCheckMessage(check: ApkCheck): Int? = when (check) {
    ApkCheck.OK -> null
    ApkCheck.WRONG_PACKAGE -> R.string.inst_wrong_package
    ApkCheck.WRONG_VERSION -> R.string.inst_wrong_version
    ApkCheck.WRONG_KEY -> R.string.inst_wrong_key
    ApkCheck.UNVERIFIABLE -> R.string.inst_unverifiable
}

// ---- Installing through Shizuku: reading what Android's own install tool prints

/** "Success: created install session [1234]" */
fun shellSessionId(said: String?): Int? = said?.let { Regex("""Success.*\[(\d+)]""").find(it)?.groupValues?.get(1)?.toIntOrNull() }

fun shellSucceeded(said: String?): Boolean = said?.lineSequence()?.any { it.trim().startsWith("Success") } == true

/** "Failure [INSTALL_FAILED_X: some words]": the part between the brackets. */
fun shellReason(said: String): String? =
    Regex("""Failure \[(.+)]""", RegexOption.DOT_MATCHES_ALL).find(said)?.groupValues?.get(1) ?: said.trim().takeIf { it.isNotEmpty() && !shellSucceeded(it) }

/** The same status PackageInstaller would have given, so the person reads the same words either way. */
fun shellInstallStatus(said: String): Int = when {
    shellSucceeded(said) -> PackageInstaller.STATUS_SUCCESS
    listOf("UPDATE_INCOMPATIBLE", "VERSION_DOWNGRADE", "ALREADY_EXISTS", "CONFLICTING_PROVIDER", "DUPLICATE_PERMISSION").any { it in said } -> PackageInstaller.STATUS_FAILURE_CONFLICT
    listOf("INSUFFICIENT_STORAGE", "MEDIA_UNAVAILABLE").any { it in said } -> PackageInstaller.STATUS_FAILURE_STORAGE
    listOf("OLDER_SDK", "NEWER_SDK", "NO_MATCHING_ABIS", "CPU_ABI_INCOMPATIBLE", "MISSING_FEATURE", "MISSING_SHARED_LIBRARY").any { it in said } -> PackageInstaller.STATUS_FAILURE_INCOMPATIBLE
    "ABORTED" in said -> PackageInstaller.STATUS_FAILURE_ABORTED
    else -> PackageInstaller.STATUS_FAILURE
}

fun shizukuStatus(running: Boolean, allowed: () -> Boolean, installed: () -> Boolean): ShizukuInstalls.Status = when {
    running -> if (allowed()) ShizukuInstalls.Status.READY else ShizukuInstalls.Status.NOT_ALLOWED
    installed() -> ShizukuInstalls.Status.STOPPED
    else -> ShizukuInstalls.Status.MISSING
}
