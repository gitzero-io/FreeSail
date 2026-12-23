package app.freesail.tv

import app.freesail.tv.util.workingPct
import app.freesail.tv.data.Report
import app.freesail.tv.install.InstallState
import app.freesail.tv.install.InstalledInfo
import app.freesail.tv.util.Tone
import app.freesail.tv.util.TrustLine
import app.freesail.tv.util.androidLine
import app.freesail.tv.util.installedLine
import app.freesail.tv.util.sameModelLine
import app.freesail.tv.util.versionLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The app page's Version card. */
class VersionInfoTest {
    private val mine = InstalledInfo(4, "c", "1.4")

    @Test fun versionNamesGetOneV() {
        assertEquals("v1.4", versionLabel(" 1.4 "))
        assertEquals("v1.4", versionLabel("v1.4"))
        assertNull(versionLabel(" "))
        assertNull(versionLabel(null))
    }

    @Test fun installedCopyAgainstTheListing() {
        assertEquals(TrustLine(R.string.ver_not_installed), installedLine(InstallState.NotInstalled, null, 5))
        assertEquals(TrustLine(R.string.ver_update, listOf("v1.4"), Tone.Good), installedLine(InstallState.UpdateAvailable, mine, 5))
        assertEquals(TrustLine(R.string.latest_version, tone = Tone.Good), installedLine(InstallState.UpToDate, mine, 4))
        assertEquals(TrustLine(R.string.ver_newer, listOf("v1.4")), installedLine(InstallState.UpToDate, mine, 3))
        assertEquals(TrustLine(R.string.ver_other_source, listOf("v1.4"), Tone.Warn), installedLine(InstallState.SignedDifferently, mine, 5))
        // No name in the package: its number.
        assertEquals(TrustLine(R.string.ver_update, listOf("4"), Tone.Good), installedLine(InstallState.UpdateAvailable, InstalledInfo(4, "c"), 5))
    }

    @Test fun androidIsNewEnoughOrNot() {
        assertEquals(TrustLine(R.string.ver_android_ok, listOf("5.0", "11"), Tone.Good), androidLine(21, 30))
        assertEquals(TrustLine(R.string.ver_android_ok, listOf("11", "11"), Tone.Good), androidLine(30, 30))
        assertEquals(TrustLine(R.string.ver_android_old, listOf("12", "11"), Tone.Warn), androidLine(31, 30))
        assertNull(androidLine(null, 30))
    }

    @Test fun reportsFromThisModelOnly() {
        fun report(kind: String, model: String?, latest: Boolean? = true) = Report(kind, deviceModel = model, isLatest = latest, createdAt = "2026-12-22T00:00:00Z")
        val all = listOf(
            report("working", "Acme TV 1"), report("working", "ACME tv 1"), report("broken", "Acme TV 1"),
            report("broken", "Acme TV 1", latest = false), report("broken", "Other TV"), report("broken", null),
        )
        assertEquals(TrustLine(R.string.ver_model, listOf("2", "1")), sameModelLine(all, "Acme TV 1"))
        assertEquals(TrustLine(R.string.ver_model_none), sameModelLine(all, "New TV"))
    }

    @Test fun theFirstReportSetsThePercentage() {
        val now = app.freesail.tv.util.isoMillis("2026-12-22T12:00:00Z")!!
        fun r(kind: String, at: String = "2026-12-22T11:00:00+00:00", latest: Boolean = true) = Report(kind, createdAt = at, isLatest = latest)
        assertEquals(null, workingPct(emptyList(), now))
        assertEquals(100.0, workingPct(listOf(r("working")), now)!!, 0.0)
        assertEquals(0.0, workingPct(listOf(r("broken")), now)!!, 0.0)
        assertEquals(50.0, workingPct(listOf(r("working"), r("broken")), now)!!, 0.0)
        // Other versions and old reports don't count, as on the server.
        assertEquals(null, workingPct(listOf(r("working", latest = false), r("broken", at = "2026-11-01T00:00:00+00:00")), now))
    }
}
