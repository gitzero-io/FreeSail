package app.freesail.tv

import app.freesail.tv.util.LockStore
import app.freesail.tv.util.SharedAppList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** This TV's apps under a code (decision 0040). */
class SharedAppListTest {
    private val disk = mutableMapOf<String, String?>()
    private val store = object : LockStore {
        override fun read(key: String) = disk[key]
        override fun write(values: Map<String, String?>) { disk += values }
    }
    private val sent = mutableListOf<List<String>>()
    private var online = true
    private var stops = 0
    private fun list() = SharedAppList(store, save = { if (!online) throw IOException(); sent += it; "1234567" }, stop = { if (!online) throw IOException(); stops++ })

    @Test fun nothingIsSentUntilSomebodyAsks() = runBlocking {
        val l = list()
        l.keep(listOf("a"))
        assertTrue(sent.isEmpty())
        assertNull(l.code)
        l.start(listOf("a"))
        assertEquals("1234567", l.code)
    }

    @Test fun followsWhatIsInstalledAlsoAfterARestart() = runBlocking {
        list().start(listOf("a", "b"))
        val l = list()
        assertEquals("1234567", l.code)
        l.keep(listOf("b", "a"))
        assertEquals("the same apps aren't sent again", 1, sent.size)
        online = false
        l.keep(listOf("b"))
        online = true
        l.keep(listOf("b"))
        assertEquals(listOf(listOf("a", "b"), listOf("b")), sent)
        l.keep(emptyList())
        assertEquals("also when nothing is left", emptyList<String>(), sent.last())
        list().keep(emptyList())
        assertEquals(3, sent.size)
    }

    @Test fun stopping() = runBlocking {
        val l = list()
        l.start(listOf("a"))
        online = false
        assertTrue(runCatching { l.stop() }.isFailure)
        assertEquals("still shared, so the code stays on screen", "1234567", l.code)
        online = true
        l.stop()
        assertNull(l.code)
        assertNull(list().code)
        l.keep(listOf("a", "b"))
        assertEquals(1, sent.size)
        assertEquals(1, stops)
    }
}
