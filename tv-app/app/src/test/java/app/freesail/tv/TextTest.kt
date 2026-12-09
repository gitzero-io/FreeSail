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
        assertEquals("1.5k", formatCount(1500))
        assertEquals("12k", formatCount(12_400))
        assertEquals("2.0M", formatCount(2_000_000))
    }
}
