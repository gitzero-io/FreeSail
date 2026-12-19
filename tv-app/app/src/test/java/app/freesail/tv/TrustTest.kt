package app.freesail.tv

import app.freesail.tv.data.SourceInfo
import app.freesail.tv.install.InstallState
import app.freesail.tv.util.Tone
import app.freesail.tv.util.TrustLine
import app.freesail.tv.util.joinNames
import app.freesail.tv.util.linkDomain
import app.freesail.tv.util.permissionFacts
import app.freesail.tv.util.scanLine
import app.freesail.tv.util.signerLine
import app.freesail.tv.util.sourceLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app page's trust check (roadmap PR 8). */
class TrustTest {
    @Test fun scanLines() {
        assertEquals(TrustLine(R.string.trust_scan_clean, tone = Tone.Good), scanLine("clean"))
        assertEquals(TrustLine(R.string.trust_scan_pending), scanLine("pending"))
        assertEquals(TrustLine(R.string.trust_scan_reviewed, tone = Tone.Warn), scanLine("unknown"))
        assertEquals(TrustLine(R.string.trust_scan_flagged, tone = Tone.Bad), scanLine("flagged"))
        assertEquals(TrustLine(R.string.trust_scan_none), scanLine("something new"))
    }

    @Test fun signerLines() {
        val cert = "d6ce3a4df15060fe488fe52441a549dee4ba199b36e2cb1ed9085cca8bfa1aca"
        assertEquals(TrustLine(R.string.trust_signer_checked, listOf("D6CE 3A4D … 1ACA")), signerLine(InstallState.NotInstalled, cert))
        assertEquals(Tone.Good, signerLine(InstallState.UpToDate, cert).tone)
        assertEquals(R.string.trust_signer_matches, signerLine(InstallState.UpdateAvailable, cert).text)
        assertEquals(TrustLine(R.string.trust_signer_differs, tone = Tone.Warn), signerLine(InstallState.SignedDifferently, cert))
    }

    @Test fun trackedSourcesShowTheirKind() {
        val apk = "https://github.com/2dust/v2rayNG/releases/download/2.3.15/v2rayNG_2.3.15_arm64-v8a.apk"
        assertEquals(TrustLine(R.string.trust_source_github_tracked), sourceLine(SourceInfo("github_release", "github.com"), "github", apk))
        assertEquals(TrustLine(R.string.trust_source_fdroid_tracked), sourceLine(SourceInfo("fdroid", "f-droid.org"), "apk_url", null))
        assertEquals(
            TrustLine(R.string.trust_source_rolling, listOf("files.tivimate.com")),
            sourceLine(SourceInfo("url_rolling", "files.tivimate.com"), "apk_url", "https://files.tivimate.com/tivimate.apk"),
        )
    }

    @Test fun untrackedSourcesShowHowTheyWerePosted() {
        assertEquals(TrustLine(R.string.trust_source_uploaded), sourceLine(null, "upload", "https://x.supabase.co/storage/v1/object/public/a/b.apk"))
        assertEquals(TrustLine(R.string.trust_source_github), sourceLine(null, "github", "https://github.com/o/r/releases/download/v1/a.apk"))
        assertEquals(
            TrustLine(R.string.trust_source_link, listOf("videolan.org")),
            sourceLine(null, "apk_url", "https://www.videolan.org/vlc/VLC.apk"),
        )
        assertEquals(TrustLine(R.string.trust_source_unknown), sourceLine(null, "apk_url", "not a link"))
        // An unknown kind from a newer server: fall back to how it was posted.
        assertEquals(TrustLine(R.string.trust_source_github), sourceLine(SourceInfo("url_versioned", "example.org"), "github", null))
    }

    @Test fun domains() {
        assertEquals("get.videolan.org", linkDomain("https://get.videolan.org/vlc-android/3.7.1/x.apk"))
        assertEquals("kodi.tv", linkDomain("https://WWW.Kodi.TV/download"))
        assertEquals(null, linkDomain(null))
        assertEquals(null, linkDomain("::"))
    }

    @Test fun permissions() {
        val none = permissionFacts(listOf("android.permission.INTERNET", "android.permission.WAKE_LOCK"))
        assertTrue(none.internet)
        assertEquals(emptyList<Int>(), none.sensitive)
        val some = permissionFacts(listOf(
            "android.permission.CAMERA", "android.permission.RECORD_AUDIO", "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.WRITE_EXTERNAL_STORAGE", "com.example.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
        ))
        assertFalse(some.internet)
        // Each named once (reading and changing shared files are one line), in a fixed order.
        assertEquals(listOf(R.string.perm_microphone, R.string.perm_camera, R.string.perm_shared_files), some.sensitive)
    }

    @Test fun joiningNames() {
        val and = { a: String, b: String -> "$a and $b" }
        val more = { a: String, n: Int -> "$a and $n more" }
        assertEquals("", joinNames(emptyList(), and, more))
        assertEquals("the camera", joinNames(listOf("the camera"), and, more))
        assertEquals("a, b and c", joinNames(listOf("a", "b", "c"), and, more))
        // One past the limit is still listed: never "and 1 more".
        assertEquals("a, b, c and d", joinNames(listOf("a", "b", "c", "d"), and, more))
        assertEquals("a, b, c and 2 more", joinNames(listOf("a", "b", "c", "d", "e"), and, more))
        assertEquals("a, b and 3 more", joinNames(listOf("a", "b", "c", "d", "e"), and, more, max = 2))
        assertEquals("a, b and c", joinNames(listOf("a", "b", "c"), and, more, max = 2))
    }

    @Test fun fitColumnCountsVisibleAndOmittedItems() {
        assertEquals(0, app.freesail.tv.ui.fitColumnVisibleCount(emptyList(), maxHeight = 100, gap = 8))
        assertEquals(3, app.freesail.tv.ui.fitColumnVisibleCount(listOf(20, 20, 20), maxHeight = 100, gap = 8))
        // Exact boundary: 30 + 8 + 30 + 8 + 24 = 100
        assertEquals(3, app.freesail.tv.ui.fitColumnVisibleCount(listOf(30, 30, 24), maxHeight = 100, gap = 8))
        // 1px short of fitting the third item -> 2 visible, 1 omitted
        assertEquals(2, app.freesail.tv.ui.fitColumnVisibleCount(listOf(30, 30, 25), maxHeight = 100, gap = 8))
        // Only first fits -> 1 visible, 2 omitted
        assertEquals(1, app.freesail.tv.ui.fitColumnVisibleCount(listOf(60, 40, 20), maxHeight = 100, gap = 8))
        // Nothing fits -> 0 visible, all omitted
        assertEquals(0, app.freesail.tv.ui.fitColumnVisibleCount(listOf(50, 40), maxHeight = 40, gap = 8))
    }
}
