package app.freesail.tv

import app.freesail.tv.data.eventVisitor
import app.freesail.tv.ui.changeText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.UUID

/** Counting for posters (decision 0016). */
class PosterStatsTest {
    @Test fun aTvsCodeIsStableForOneAppAndDayOnly() {
        val code = eventVisitor("secret", "app", "2026-12-24")
        assertEquals(code, UUID.fromString(code).toString())
        assertEquals(code, eventVisitor("secret", "app", "2026-12-24"))
        assertNotEquals("another day", code, eventVisitor("secret", "app", "2026-12-25"))
        assertNotEquals("another app", code, eventVisitor("secret", "other", "2026-12-24"))
        assertNotEquals("another TV", code, eventVisitor("secret2", "app", "2026-12-24"))
    }

    @Test fun changeAgainstThePeriodBefore() {
        val text = { id: Int, n: String -> "$id:$n" }
        assertEquals("${R.string.stat_more}:3", changeText(5, 2, text))
        assertEquals("${R.string.stat_fewer}:2", changeText(0, 2, text))
        assertEquals("${R.string.stat_same}:", changeText(2, 2, text))
        assertNull("too new to compare", changeText(5, null, text))
    }
}
