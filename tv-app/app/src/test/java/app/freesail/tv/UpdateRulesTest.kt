package app.freesail.tv

import app.freesail.tv.install.ApkIdentity
import app.freesail.tv.install.Signers
import app.freesail.tv.update.UpdateInfo
import app.freesail.tv.update.UpdateRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateRulesTest {
    private val prefix = "https://github.com/gitzero-io/FreeSail/releases/download/"
    private val hash = "a".repeat(64)
    private fun info(code: Long = 4, url: String = "${prefix}v0.4.0/FreeSail.apk", sha: String = hash, name: String = "0.4.0") =
        UpdateInfo(code, name, url, sha, 8_000_000, "Faster installs")

    @Test fun checksAtMostOnceADay() {
        val day = UpdateRules.CHECK_INTERVAL_MS
        assertTrue("never checked", UpdateRules.shouldCheck(0, 1_000, 13, 13))
        assertFalse(UpdateRules.shouldCheck(10_000, 10_000 + day - 1, 13, 13))
        assertTrue(UpdateRules.shouldCheck(10_000, 10_000 + day, 13, 13))
        assertTrue("clock moved back", UpdateRules.shouldCheck(10_000, 5_000, 13, 13))
        assertTrue("just updated from 0.8.4, which didn't say", UpdateRules.shouldCheck(10_000, 10_001, 13, 0))
        assertTrue("just updated from 0.8.5", UpdateRules.shouldCheck(10_000, 10_001, 14, 13))
    }

    @Test fun offersOnlyNewerVersions() {
        assertNotNull(UpdateRules.available(3, info(code = 4), prefix, 30))
        assertNull("same version", UpdateRules.available(4, info(code = 4), prefix, 30))
        assertNull("older version", UpdateRules.available(5, info(code = 4), prefix, 30))
        assertNull("nothing fetched", UpdateRules.available(3, null, prefix, 30))
    }

    @Test fun rejectsApksFromElsewhere() {
        assertNull(UpdateRules.available(3, info(url = "https://evil.example/FreeSail.apk"), prefix, 30))
        assertNull(UpdateRules.available(3, info(url = "http://github.com/gitzero-io/FreeSail/releases/download/v1/FreeSail.apk"), prefix, 30))
        assertNull("another repo", UpdateRules.available(3, info(url = "https://github.com/gitzero-io/FreeSailX/releases/download/v1/a.apk"), prefix, 30))
        assertNull("path tricks", UpdateRules.available(3, info(url = "${prefix}../../other/x.apk"), prefix, 30))
    }

    @Test fun rejectsBadHashesAndText() {
        assertNull("short hash", UpdateRules.available(3, info(sha = "abc"), prefix, 30))
        assertNull("uppercase/non-hex", UpdateRules.available(3, info(sha = "Z".repeat(64)), prefix, 30))
        assertNull("blank name", UpdateRules.available(3, info(name = " "), prefix, 30))
        assertNull("huge notes", UpdateRules.available(3, info().copy(notes = "x".repeat(301)), prefix, 30))
        assertNull("silly size", UpdateRules.available(3, info().copy(size = 0), prefix, 30))
    }

    @Test fun laterQuietsOnlyThatVersion() {
        assertTrue(UpdateRules.highlight(info(code = 4), dismissedCode = 0))
        assertFalse(UpdateRules.highlight(info(code = 4), dismissedCode = 4))
        assertTrue("a newer one shows again", UpdateRules.highlight(info(code = 5), dismissedCode = 4))
        assertFalse(UpdateRules.highlight(null, 0))
    }

    @Test fun downloadedFileMustBeFreeSailSameKeySameVersion() {
        val u = info(code = 4)
        val own = "b".repeat(64)
        val me = "app.freesail.tv"
        fun f(p: String = me, code: Long = 4, c: String? = own) = ApkIdentity(p, code, c?.let { Signers.One(it) } ?: Signers.Unreadable)
        assertNull(UpdateRules.verifyFile(u, me, own, f(), 30))
        assertNull("signer unreadable on Android 6: hash-only fallback, every other check applies",
            UpdateRules.verifyFile(u, me, own, f(c = null), 23))
        assertEquals("signer unreadable on Android 7+: fails closed", R.string.inst_unverifiable,
            UpdateRules.verifyFile(u, me, own, f(c = null), 24))
        assertEquals("several signers: fails everywhere", R.string.upd_wrong_key,
            UpdateRules.verifyFile(u, me, own, ApkIdentity(me, 4, Signers.Several), 23))
        assertEquals("own signer unknown: nothing to compare", R.string.inst_unverifiable,
            UpdateRules.verifyFile(u, me, null, f(), 30))
        assertEquals(R.string.upd_not_freesail, UpdateRules.verifyFile(u, me, own, f(p = "com.other"), 30))
        assertEquals(R.string.upd_wrong_version, UpdateRules.verifyFile(u, me, own, f(code = 3), 30))
        assertEquals(R.string.upd_wrong_key, UpdateRules.verifyFile(u, me, own, f(c = "c".repeat(64)), 23))
        assertEquals("not an APK at all", R.string.upd_not_freesail, UpdateRules.verifyFile(u, me, own, null, 30))
    }

    // ---- The Android version an update needs

    @Test fun android6IsNotOfferedAnUpdateThatNeedsAndroid7() {
        val u = info(code = 4).copy(minSdk = 24)
        assertNull("Android 6", UpdateRules.available(3, u, prefix, 23))
        assertEquals("and Settings can say why", u, UpdateRules.tooNew(3, u, prefix, 23))
        assertFalse("so the top bar shows no badge", UpdateRules.highlight(UpdateRules.available(3, u, prefix, 23), 0))
        assertFalse("nor may it be downloaded", UpdateRules.runsOn(u, 23))
    }

    @Test fun android7AndNewerAreOfferedItAsBefore() {
        val u = info(code = 4).copy(minSdk = 24)
        for (sdk in listOf(24, 25, 30, 36)) {
            assertEquals("API $sdk", u, UpdateRules.available(3, u, prefix, sdk))
            assertNull("API $sdk", UpdateRules.tooNew(3, u, prefix, sdk))
            assertTrue("API $sdk", UpdateRules.runsOn(u, sdk))
        }
    }

    @Test fun aVersionFileWithoutTheFieldIsTakenToNeedAndroid7() {
        val u = info(code = 4)
        assertNull(u.minSdk)
        assertNull("Android 6: not offered", UpdateRules.available(3, u, prefix, 23))
        assertEquals("Android 7: offered, as with today's version file", u, UpdateRules.available(3, u, prefix, 24))
    }

    @Test fun anUpdateMadeForAndroid6IsOfferedThere() {
        assertNotNull(UpdateRules.available(3, info(code = 4).copy(minSdk = 23), prefix, 23))
    }

    @Test fun aLaterRaiseIsHandledTheSameWay() {
        val u = info(code = 4).copy(minSdk = 28)
        assertNull(UpdateRules.available(3, u, prefix, 27))
        assertNotNull(UpdateRules.available(3, u, prefix, 28))
    }

    @Test fun onlyAValidNewerVersionIsReportedAsTooNew() {
        val u = info(code = 4).copy(minSdk = 24)
        assertNull("same version", UpdateRules.tooNew(4, u, prefix, 23))
        assertNull("from elsewhere", UpdateRules.tooNew(3, u.copy(url = "https://evil.example/FreeSail.apk"), prefix, 23))
        assertNull("bad hash", UpdateRules.tooNew(3, u.copy(sha256 = "abc"), prefix, 23))
        assertNull("nothing fetched", UpdateRules.tooNew(3, null, prefix, 23))
    }

    @Test fun theAndroidVersionDoesNotReplaceTheOtherChecks() {
        val u = info(code = 4).copy(minSdk = 24)
        assertNull(UpdateRules.available(3, u.copy(url = "https://evil.example/FreeSail.apk"), prefix, 30))
        assertNull(UpdateRules.available(3, u.copy(sha256 = "abc"), prefix, 30))
        assertEquals(R.string.upd_wrong_key,
            UpdateRules.verifyFile(u, "app.freesail.tv", "b".repeat(64), ApkIdentity("app.freesail.tv", 4, Signers.One("c".repeat(64))), 24))
    }
}
