package app.freesail.tv

import app.freesail.tv.install.InstallState
import app.freesail.tv.install.InstalledInfo
import app.freesail.tv.install.hashMatches
import app.freesail.tv.install.installState
import app.freesail.tv.install.sha256Hex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallRulesTest {
    private val certA = "a".repeat(64)
    private val certB = "b".repeat(64)

    @Test fun sha256OfKnownInput() {
        // Standard test vector for "abc".
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256Hex("abc".byteInputStream()))
    }

    @Test fun sha256ReportsProgress() {
        var last = 0L
        sha256Hex(ByteArray(200_000).inputStream()) { last = it }
        assertEquals(200_000L, last)
    }

    @Test fun hashMatchIsExactButCaseInsensitive() {
        val h = sha256Hex("abc".byteInputStream())
        assertTrue(hashMatches(h, h.uppercase()))
        assertFalse(hashMatches(h, h.dropLast(1) + "0"))
        assertFalse(hashMatches(h, ""))            // missing expected hash never passes
        assertFalse(hashMatches("", ""))
    }

    @Test fun notInstalled() = assertEquals(InstallState.NotInstalled, installState(null, 5, certA))

    @Test fun updateOnlyWithHigherVersionAndSameSigner() {
        assertEquals(InstallState.UpdateAvailable, installState(InstalledInfo(4, certA), 5, certA))
        assertEquals(InstallState.UpdateAvailable, installState(InstalledInfo(4, certA.uppercase()), 5, certA))
        assertEquals(InstallState.UpToDate, installState(InstalledInfo(5, certA), 5, certA))
        assertEquals(InstallState.UpToDate, installState(InstalledInfo(6, certA), 5, certA))
    }

    @Test fun differentSignerIsNeverAnUpdate() {
        assertEquals(InstallState.SignedDifferently, installState(InstalledInfo(4, certB), 5, certA))
        assertEquals(InstallState.SignedDifferently, installState(InstalledInfo(4, null), 5, certA))
    }
}
