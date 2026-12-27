package app.freesail.tv

import app.freesail.tv.util.AdultLock
import app.freesail.tv.util.LockStore
import app.freesail.tv.util.PinResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdultLockTest {
    private class MapStore : LockStore {
        val values = HashMap<String, String>()
        override fun read(key: String) = values[key]
        override fun write(values: Map<String, String?>) =
            values.forEach { (k, v) -> if (v == null) this.values.remove(k) else this.values[k] = v }
    }

    private var now = 1_000_000L
    private val store = MapStore()
    private fun lock() = AdultLock(store) { now }

    @Test fun offUntilAPinIsChosen() {
        val l = lock()
        assertFalse(l.enabled); assertFalse(l.unlocked)
        listOf("", "123", "12345", "12a4", "١٢٣٤").forEach { assertFalse(it, l.create(it)) }
        assertFalse(l.enabled)
        assertTrue(l.create("0420"))
        assertTrue(l.enabled); assertTrue(l.unlocked)
        assertFalse("a second PIN can't replace the first", l.create("1111"))
    }

    @Test fun thePinItselfIsNotStored() {
        lock().create("0420")
        assertFalse(store.values.values.any { "0420" == it })
        val first = store.values["adult_hash"]
        store.values.clear()
        lock().create("0420")
        assertFalse("salted: the same PIN looks different", first == store.values["adult_hash"])
    }

    @Test fun aRestartLocksItAndThePinOpensIt() {
        lock().create("0420")
        val l = lock()
        assertTrue(l.enabled); assertFalse(l.unlocked)
        assertEquals(PinResult.Wrong(4), l.open("0421")); assertFalse(l.unlocked)
        assertEquals(PinResult.Opened, l.open("0420")); assertTrue(l.unlocked)
        l.lock(); assertFalse(l.unlocked)
        assertEquals("a right PIN clears the wrong tries", PinResult.Wrong(4), l.open("9999"))
    }

    @Test fun fiveWrongTriesMeanAWaitThatGrowsAndSurvivesARestart() {
        lock().create("0420")
        val l = lock()
        assertEquals(listOf(4, 3, 2, 1).map { PinResult.Wrong(it) }, List(4) { l.open("0000") })
        assertEquals(PinResult.Wait(60), l.open("0000"))
        assertEquals("even the right PIN waits", PinResult.Wait(60), lock().open("0420"))
        now += 59_001
        assertEquals(1, lock().waitSeconds())
        now += 999
        assertEquals(0, lock().waitSeconds())
        val again = lock()
        repeat(4) { again.open("0000") }
        assertEquals(PinResult.Wait(120), again.open("0000"))
        now += 120_000
        assertEquals(PinResult.Opened, lock().open("0420"))
    }

    @Test fun theWaitHasALimit() {
        lock().create("0420")
        val l = lock()
        repeat(200) { l.open("0000"); if (l.waitSeconds() > 0) now += l.waitSeconds() * 1000 }
        repeat(4) { l.open("0000") }
        assertEquals(PinResult.Wait(1800), l.open("0000"))
        now -= 10_000_000 // the TV's clock was set back
        assertEquals(1800, l.waitSeconds())
    }

    @Test fun beingAwayLocksItButAShortInstallDoesNot() {
        val l = lock().also { it.create("0420") }
        l.away(); now += AdultLock.AWAY_MS - 1; l.back(); assertTrue(l.unlocked)
        now += AdultLock.AWAY_MS; l.back(); assertTrue("back without having left", l.unlocked)
        l.away(); now += AdultLock.AWAY_MS; l.back(); assertFalse(l.unlocked)
        l.open("0420"); l.away(); now -= 5; l.back(); assertFalse("clock set back", l.unlocked)
    }

    @Test fun turningItOffNeedsItOpen() {
        lock().create("0420")
        val l = lock()
        assertFalse(l.turnOff()); assertTrue(l.enabled)
        l.open("0420")
        assertTrue(l.turnOff()); assertFalse(l.enabled); assertFalse(l.unlocked)
        assertTrue(store.values.isEmpty())
        assertTrue("and a new PIN can be chosen", l.create("7777"))
    }
}
