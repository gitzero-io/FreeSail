package app.freesail.tv

import android.content.pm.PackageInstaller
import app.freesail.tv.install.ShizukuInstalls.Status
import app.freesail.tv.install.shellInstallStatus
import app.freesail.tv.install.shellReason
import app.freesail.tv.install.shellSessionId
import app.freesail.tv.install.shellSucceeded
import app.freesail.tv.install.shizukuStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShizukuRulesTest {
    @Test fun readsTheSessionNumber() {
        assertEquals(1234, shellSessionId("Success: created install session [1234]"))
        assertNull(shellSessionId("Failure [INSTALL_FAILED_X: 12]"))
        assertNull(shellSessionId(""))
        assertNull(shellSessionId(null))
    }

    @Test fun onlySuccessCounts() {
        assertTrue(shellSucceeded("Success"))
        assertTrue(shellSucceeded("Success: streamed 100 bytes"))
        assertFalse(shellSucceeded(""))
        assertFalse(shellSucceeded(null))
        assertFalse(shellSucceeded("Failure [INSTALL_FAILED_ABORTED: Success was near]"))
    }

    @Test fun failuresGetTheSameWordsAsTheNormalInstaller() {
        fun status(why: String) = shellInstallStatus("Failure [$why]")
        assertEquals(PackageInstaller.STATUS_FAILURE_CONFLICT, status("INSTALL_FAILED_UPDATE_INCOMPATIBLE: signatures do not match"))
        assertEquals(PackageInstaller.STATUS_FAILURE_STORAGE, status("INSTALL_FAILED_INSUFFICIENT_STORAGE"))
        assertEquals(PackageInstaller.STATUS_FAILURE_INCOMPATIBLE, status("INSTALL_FAILED_NO_MATCHING_ABIS: x"))
        assertEquals(PackageInstaller.STATUS_FAILURE_INCOMPATIBLE, status("INSTALL_FAILED_OLDER_SDK"))
        assertEquals(PackageInstaller.STATUS_FAILURE, status("INSTALL_PARSE_FAILED_NOT_APK"))
        assertEquals(PackageInstaller.STATUS_FAILURE, shellInstallStatus(""))
        assertEquals("INSTALL_PARSE_FAILED_NOT_APK: a [b]", shellReason("Failure [INSTALL_PARSE_FAILED_NOT_APK: a [b]]"))
        assertNull(shellReason("Success"))
    }

    @Test fun readyOnlyWhenRunningAndAllowed() {
        assertEquals(Status.READY, shizukuStatus(true, { true }, { error("not asked") }))
        assertEquals(Status.NOT_ALLOWED, shizukuStatus(true, { false }, { true }))
        assertEquals(Status.STOPPED, shizukuStatus(false, { error("not asked") }, { true }))
        assertEquals(Status.MISSING, shizukuStatus(false, { error("not asked") }, { false }))
    }
}
