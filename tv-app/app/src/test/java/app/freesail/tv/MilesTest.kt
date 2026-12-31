package app.freesail.tv

import app.freesail.tv.data.MilesEntry
import app.freesail.tv.data.MyMiles
import app.freesail.tv.ui.milesNews
import app.freesail.tv.ui.rankProgress
import app.freesail.tv.util.LockStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Nautical Miles (decision 0031): what the TV says about new ones, and the way to the next rank. */
class MilesTest {
    private val saved = mutableMapOf<String, String>()
    private val store = object : LockStore {
        override fun read(key: String) = saved[key]
        override fun write(values: Map<String, String?>) { values.forEach { (k, v) -> if (v == null) saved.remove(k) else saved[k] = v } }
    }
    private fun entry(id: Long, app: String? = "Nuvio", kind: String = "first_aboard", miles: Int = 50) = MilesEntry(id, kind, miles, "", "x", app)
    private fun of(vararg e: MilesEntry) = MyMiles(e.sumOf { it.miles }.toLong(), "sailor", "navigator", 250, e.toList())
    private fun news(m: MyMiles) = milesNews(m, store) { id, args -> "$id ${args.joinToString("|")}".trim() }

    @Test fun oneNewThingSaysWhyAndOnlyOnce() {
        assertEquals("${R.string.miles_news} 50|${R.string.miles_first}|Nuvio", news(of(entry(7))))
        assertNull(news(of(entry(7))))
    }

    @Test fun severalNewOnesGiveTheirSum() {
        news(of(entry(7)))
        assertEquals("${R.string.miles_many} 150", news(of(entry(9, miles = 100), entry(8), entry(7))))
    }

    @Test fun aRemovedAppOrAnUnknownReasonStillCounts() {
        assertEquals("${R.string.miles_many} 50", news(of(entry(1, app = null))))
        assertEquals("${R.string.miles_many} 50", news(of(entry(2, kind = "something_new"), entry(1, app = null))))
    }

    @Test fun nothingEarnedSaysNothing() = assertNull(news(MyMiles(0, "deckhand", "sailor", 50)))

    @Test fun theBarRunsFromThisRankToTheNext() {
        assertEquals(0.5f, rankProgress(MyMiles(150, "sailor", "navigator", 250)), 0.001f)
        assertEquals(0f, rankProgress(MyMiles(0, "deckhand", "sailor", 50)), 0f)
        assertEquals(1f, rankProgress(MyMiles(5000, "captain")), 0f)
    }
}
