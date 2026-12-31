package app.freesail.tv

import app.freesail.tv.util.Bells
import app.freesail.tv.util.LockStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** When the ship's bell rings: one strike for a download, two for new updates, and never twice for the same one. */
class BellsTest {
    private val saved = mutableMapOf<String, String>()
    private val store = object : LockStore {
        override fun read(key: String) = saved[key]
        override fun write(values: Map<String, String?>) { values.forEach { (k, v) -> if (v == null) saved.remove(k) else saved[k] = v } }
    }
    private val rung = mutableListOf<Int>()
    private fun bells() = Bells(store) { rung += it }.apply { onScreen = true }
    private val one = R.raw.bell_one
    private val two = R.raw.bell_two

    @Test fun aDownloadRingsOnce() { bells().downloaded(); assertEquals(listOf(one), rung) }

    @Test fun anUpdateIsAnnouncedOnceAlsoAfterARestart() {
        bells().updates(setOf("a 2", "b 5"))
        bells().updates(setOf("a 2", "b 5"))
        assertEquals(listOf(two), rung)
    }

    @Test fun aNewerVersionRingsAgainAndAnInstalledOneDoesNot() {
        val b = bells()
        b.updates(setOf("a 2", "b 5"))
        b.updates(setOf("b 5")) // a was updated
        assertEquals(1, rung.size)
        b.updates(setOf("b 6"))
        assertEquals(listOf(two, two), rung)
    }

    @Test fun nothingToUpdateIsQuiet() { bells().updates(emptySet()); assertEquals(0, rung.size) }

    @Test fun quietWhileAnotherAppIsOnScreen() {
        bells().apply { onScreen = false; downloaded(); updates(setOf("a 2")) }
        assertEquals(0, rung.size)
    }

    @Test fun offStaysOffAndOldUpdatesAreNotAnnouncedLater() {
        bells().change(false)
        val b = bells()
        assertFalse(b.on)
        b.downloaded(); b.updates(setOf("a 2"))
        assertEquals(0, rung.size)
        b.change(true) // lets you hear it
        b.updates(setOf("a 2"))
        assertEquals(listOf(one), rung)
    }
}
