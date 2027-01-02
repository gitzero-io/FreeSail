package app.freesail.tv

import app.freesail.tv.util.AppUpdate
import app.freesail.tv.util.LockStore
import app.freesail.tv.util.UpdateNotices
import app.freesail.tv.util.noticeText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When Android's notification about updates appears: once per version, and never for what was seen in FreeSail. */
class UpdateNoticesTest {
    private val saved = mutableMapOf<String, String>()
    private val store = object : LockStore {
        override fun read(key: String) = saved[key]
        override fun write(values: Map<String, String?>) { values.forEach { (k, v) -> if (v == null) saved.remove(k) else saved[k] = v } }
    }
    private val shown = mutableListOf<List<String>>()
    private var hidden = 0
    private val scheduled = mutableListOf<Boolean>()
    private fun notices() = UpdateNotices(store, { shown += it }, { hidden++ }, { scheduled += it })
    private val kodi = AppUpdate("org.kodi 2", "Kodi")
    private val vlc = AppUpdate("org.vlc 5", "VLC")

    @Test fun announcedOnceAlsoAfterARestart() {
        notices().found(listOf(kodi)); notices().found(listOf(kodi))
        assertEquals(listOf(listOf("Kodi")), shown)
    }

    @Test fun aNewOneNamesThemAll() {
        notices().found(listOf(kodi)); notices().found(listOf(kodi, vlc))
        assertEquals(listOf("Kodi", "VLC"), shown.last())
    }

    @Test fun aNewerVersionIsNew() {
        notices().found(listOf(kodi)); notices().found(listOf(kodi.copy(key = "org.kodi 3")))
        assertEquals(2, shown.size)
    }

    @Test fun seenInFreeSailIsNotAnnounced() {
        notices().seen(listOf(kodi)); notices().found(listOf(kodi))
        assertTrue(shown.isEmpty()); assertEquals(1, hidden)
    }

    @Test fun nothingLeftTakesItAway() {
        notices().found(listOf(kodi)); notices().found(emptyList())
        assertEquals(1, hidden)
    }

    @Test fun oneUpdatedAndTheOtherNotIsQuiet() {
        notices().found(listOf(kodi, vlc)); notices().found(listOf(vlc))
        assertEquals(1, shown.size)
    }

    @Test fun offStaysOffAndStopsTheCheck() {
        notices().change(false)
        val n = notices()
        assertFalse(n.on)
        n.found(listOf(kodi))
        assertTrue(shown.isEmpty()); assertEquals(listOf(false), scheduled); assertFalse(n.mayAsk())
        n.change(true)
        assertTrue(notices().on); assertEquals(listOf(false, true), scheduled)
    }

    @Test fun androidsQuestionIsAskedOnce() { assertTrue(notices().mayAsk()); assertFalse(notices().mayAsk()) }

    @Test fun manyNamesAreCut() {
        assertEquals("A, B, C", noticeText(listOf("A", "B", "C")))
        assertEquals("A, B, C, …", noticeText(listOf("A", "B", "C", "D")))
    }
}
