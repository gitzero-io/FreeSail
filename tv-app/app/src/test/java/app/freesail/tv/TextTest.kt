package app.freesail.tv

import app.freesail.tv.util.CodeEntry
import app.freesail.tv.util.describePermissions
import app.freesail.tv.util.formatCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextTest {
    @Test fun codeEntryLimits() {
        var e = CodeEntry()
        "1234".forEach { e = e.press(it) }
        assertFalse(e.canSubmit)
        e = e.press('5'); assertTrue(e.canSubmit)
        "6789".forEach { e = e.press(it) }
        assertEquals("1234567", e.digits)           // capped at 7
        assertEquals("1234567", e.press('x').digits) // non-digits ignored
        assertEquals("123456", e.backspace().digits)
        assertEquals("", CodeEntry().backspace().digits)
    }

    @Test fun sensitivePermissionsFirstAndInternalHidden() {
        val lines = describePermissions(listOf(
            "android.permission.INTERNET",
            "android.permission.RECORD_AUDIO",
            "com.example.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
            "android.permission.INTERNET",
            "com.vendor.SOMETHING_ODD",
        ))
        assertEquals("Can use the microphone", lines.first().text)
        assertTrue(lines.first().sensitive)
        assertEquals(3, lines.size)
        assertEquals("Other: something odd", lines.last().text)
    }

    @Test fun counts() {
        assertEquals("999", formatCount(999))
        assertEquals("1,500", formatCount(1500))
        assertEquals("12,400", formatCount(12_400))
        assertEquals("2.0M", formatCount(2_000_000))
    }
}

class DesignTextTest {
    @Test fun countsUseCommasLikeTheDesigns() {
        org.junit.Assert.assertEquals("4,812", app.freesail.tv.util.formatCount(4812))
        org.junit.Assert.assertEquals("99,999", app.freesail.tv.util.formatCount(99_999))
        org.junit.Assert.assertEquals("123k", app.freesail.tv.util.formatCount(123_456))
        org.junit.Assert.assertEquals("2.0M", app.freesail.tv.util.formatCount(2_000_000))
    }

    @Test fun permissionSentence() {
        val p = app.freesail.tv.util.permissionSummary(listOf("android.permission.INTERNET"))
        org.junit.Assert.assertEquals("Uses the internet. No access to your files, microphone, camera or location.", p)
        val q = app.freesail.tv.util.permissionSummary(listOf("android.permission.RECORD_AUDIO", "android.permission.CAMERA"))
        org.junit.Assert.assertEquals("Can use the microphone and use the camera.", q)
        val many = app.freesail.tv.util.permissionSummary(listOf("RECORD_AUDIO", "CAMERA", "READ_CONTACTS", "ACCESS_FINE_LOCATION", "SYSTEM_ALERT_WINDOW").map { "android.permission.$it" })
        org.junit.Assert.assertTrue(many, many.endsWith(" and 1 more."))
    }

    @Test fun ages() {
        val t0 = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
            .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.parse("2026-12-09T12:00:00")!!.time
        val age = { iso: String, long: Boolean -> app.freesail.tv.util.ageLabel(iso, long, t0) }
        org.junit.Assert.assertEquals("2h", age("2026-12-09T10:00:00.5+00:00", false))
        org.junit.Assert.assertEquals("3 days ago", age("2026-12-06T11:00:00+00:00", true))
        org.junit.Assert.assertEquals("1 day ago", age("2026-12-08T11:00:00+00:00", true))
        org.junit.Assert.assertEquals("", age("garbage", false))
    }

    @Test fun androidNames() {
        org.junit.Assert.assertEquals("5.0", app.freesail.tv.util.androidVersionName(21))
        org.junit.Assert.assertEquals("12L", app.freesail.tv.util.androidVersionName(32))
    }
}

class StorageUrlTest {
    private val base = "http://10.0.2.2:54321/"
    @Test fun pathsAndInternalHostsAreRepointed() {
        val p = "/storage/v1/object/public/app-images/seed/a.png"
        org.junit.Assert.assertEquals("http://10.0.2.2:54321$p", app.freesail.tv.util.resolveStorageUrl(p, base))
        org.junit.Assert.assertEquals("http://10.0.2.2:54321$p", app.freesail.tv.util.resolveStorageUrl("http://kong:8000$p", base))
    }
    @Test fun otherUrlsPassThrough() {
        org.junit.Assert.assertEquals("https://example.org/x.png", app.freesail.tv.util.resolveStorageUrl("https://example.org/x.png", base))
        org.junit.Assert.assertNull(app.freesail.tv.util.resolveStorageUrl("", base))
        org.junit.Assert.assertNull(app.freesail.tv.util.resolveStorageUrl(null, base))
    }
}

class PostLinkTest {
    private val page = "https://gitzero-io.github.io/FreeSail/post/"
    @Test fun tokenGoesAfterTheHash() {
        org.junit.Assert.assertEquals("$page#t=abc", app.freesail.tv.util.pairingLink(page, "abc"))
        // A local page with query parameters keeps them, and an old fragment is dropped.
        org.junit.Assert.assertEquals("http://h/post/?api=x#t=abc", app.freesail.tv.util.pairingLink("http://h/post/?api=x#old", "abc"))
    }
    @Test fun typeableAddressIsShort() {
        org.junit.Assert.assertEquals("gitzero-io.github.io/FreeSail/post", app.freesail.tv.util.typeableAddress(page))
        org.junit.Assert.assertEquals("127.0.0.1:8000/post", app.freesail.tv.util.typeableAddress("http://127.0.0.1:8000/post/?api=x&key=y"))
    }
    @Test fun codeIsSpaced() {
        org.junit.Assert.assertEquals("642 198", app.freesail.tv.util.spacedCode("642198"))
        org.junit.Assert.assertEquals("12345", app.freesail.tv.util.spacedCode("12345"))
    }
}

class ShareLinkTest {
    private val page = "https://gitzero-io.github.io/FreeSail/a/"
    @Test fun codeAndReferral() {
        org.junit.Assert.assertEquals("${page}?c=96973&ref=0123456789", app.freesail.tv.util.shareLink(page, "96973", "0123456789"))
    }
    @Test fun noReferralWhenMissingOrOdd() {
        org.junit.Assert.assertEquals("${page}?c=96973", app.freesail.tv.util.shareLink(page, "96973", null))
        // Anything that isn't a plain referral code is left out rather than put in the link.
        org.junit.Assert.assertEquals("${page}?c=96973", app.freesail.tv.util.shareLink(page, "96973", "x&y=1"))
    }
    @Test fun dropsQueryAndFragmentFromThePage() {
        org.junit.Assert.assertEquals("http://h/a/?c=1", app.freesail.tv.util.shareLink("http://h/a/?old=1#x", "1", ""))
    }
}

class GalleryTest {
    private fun images(cover: String?, vararg p: String) = app.freesail.tv.util.galleryImages(cover, p.toList())
    private fun step(i: Int, d: Int, n: Int) = app.freesail.tv.util.galleryStep(i, d, n)

    @Test fun coverFirstThenScreenshots() = assertEquals(listOf("c", "a", "b"), images("c", "a", "b"))
    @Test fun noCover() = assertEquals(listOf("a", "b"), images(null, "a", "b"))
    @Test fun dropsBlanksAndRepeats() = assertEquals(listOf("c", "a"), images("c", " ", "a", "c", " a "))
    @Test fun atMostSeven() = assertEquals(7, images("c", "1", "2", "3", "4", "5", "6", "7", "8").size)
    @Test fun stepsWithinBounds() {
        assertEquals(1, step(0, 1, 3))
        assertEquals(2, step(2, 1, 3))   // stays on the last one
        assertEquals(0, step(0, -1, 3))  // and on the first
        assertEquals(0, step(0, 1, 0))   // nothing to show
    }
}
