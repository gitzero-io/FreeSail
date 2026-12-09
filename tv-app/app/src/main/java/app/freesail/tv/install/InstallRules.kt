package app.freesail.tv.install

import java.io.InputStream
import java.security.MessageDigest

/**
 * Pure logic that protects users during installs. No Android classes, so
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

/** The downloaded file must be exactly the file the listing describes. */
fun hashMatches(actualHex: String, expectedHex: String): Boolean =
    expectedHex.length == 64 && actualHex.equals(expectedHex, ignoreCase = true)

data class InstalledInfo(val versionCode: Long, val certSha256: String?)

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
