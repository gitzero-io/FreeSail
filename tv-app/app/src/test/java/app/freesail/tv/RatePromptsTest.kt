package app.freesail.tv

import app.freesail.tv.data.AppEvent
import app.freesail.tv.data.AppSummary
import app.freesail.tv.util.LockStore
import app.freesail.tv.util.RateAsk
import app.freesail.tv.util.RateCandidate
import app.freesail.tv.util.RatePrompts
import app.freesail.tv.util.RatePrompts.Companion.DAY
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

/** The question for a rating on Home (decision 0024). */
class RatePromptsTest {
    private val saved = mutableMapOf<String, String>()
    private val store = object : LockStore {
        override fun read(key: String) = saved[key]
        override fun write(values: Map<String, String?>) { values.forEach { (k, v) -> if (v == null) saved -= k else saved[k] = v } }
    }
    private var now = 100 * DAY
    private val installed = mutableListOf<RateCandidate>()
    private val rated = mutableMapOf<String, Int>()
    private val counted = mutableListOf<String>()
    private var offline = false

    private fun prompts() = RatePrompts(
        CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), store,
        candidates = { installed },
        myStars = { if (offline) throw IOException() else rated[it] },
        save = { id, stars, _ -> if (offline) throw IOException() else stars.also { rated[id] = it } },
        count = { e, id -> counted += "${e.api}:$id" },
        clock = { now },
    )
    private fun install(id: String, daysAgo: Double) { installed += RateCandidate(AppSummary(id, name = id), now - (daysAgo * DAY).toLong()) }
    private val RatePrompts.app get() = ask?.app?.id

    @Test fun asksAboutTheNewestAppThatIsADayOldAndNotRated() {
        install("old", 9.0); install("new", 0.5); install("rated", 1.5); install("this", 2.0)
        rated["rated"] = 4
        val p = prompts(); p.refresh()
        assertEquals("this", p.app)
        assertEquals(listOf("ask:this"), counted)
    }

    @Test fun nothingToAskAbout() {
        install("new", 0.9)
        val p = prompts(); p.refresh()
        assertNull(p.ask)
    }

    @Test fun aRatingIsSavedAndTheNextQuestionWaitsADay() {
        install("a", 2.0); install("b", 3.0)
        val p = prompts(); p.refresh(); p.rate(4)
        assertEquals(RateAsk.Note.Saved, p.ask!!.note)
        assertEquals(4, rated["a"])
        p.rate(5) // a change of mind counts once
        assertEquals(5, rated["a"])
        p.refresh()
        assertNull(p.ask) // the thanks are gone, and it's too early for "b"
        now += DAY; p.refresh()
        assertEquals("b", p.app)
        assertEquals(listOf("ask:a", "ask_rate:a", "ask:b"), counted)
    }

    @Test fun notNowWaitsAWeekAndNeverAsksAboutThatAppAgain() {
        install("a", 2.0); install("b", 3.0)
        val p = prompts(); p.refresh(); p.later()
        assertNull(p.ask)
        now += 6 * DAY; p.refresh()
        assertNull(p.ask)
        now += DAY
        val later = prompts().also { it.refresh() } // also after a restart
        assertEquals("b", later.app)
        assertEquals(listOf("ask:a", "ask_later:a", "ask:b"), counted)
    }

    @Test fun anIgnoredQuestionGoesAfterThreeDays() {
        install("a", 2.0); install("b", 3.0)
        repeat(3) { prompts().let { p -> p.refresh(); p.refresh(); assertEquals("a", p.app) }; now += DAY }
        assertEquals(listOf("ask:a", "ask:a", "ask:a"), counted) // once a day
        val p = prompts(); p.refresh()
        assertNull(p.ask)
        now += 7 * DAY; p.refresh()
        assertEquals("b", p.app)
    }

    @Test fun anOpenQuestionGoesWhenTheAppIsRemovedOrRatedElsewhere() {
        install("a", 2.0)
        val p = prompts(); p.refresh()
        installed.clear(); p.refresh()
        assertNull(p.ask)
        install("b", 2.0); p.refresh()
        assertEquals("b", p.app)
        p.rated("b")
        assertNull(p.ask)
        now += DAY; p.refresh()
        assertNull(p.ask)
    }

    @Test fun aLikeAsksAtOnceButOnlyForAnAppOnThisTv() {
        install("a", 2.0); install("fresh", 0.1)
        val p = prompts(); p.refresh(); p.later()
        p.liked("elsewhere")
        assertNull(p.ask)
        p.liked("fresh")
        assertEquals("fresh", p.app)
        p.later(); p.liked("fresh")
        assertNull(p.ask) // asked once
        rated["c"] = 3; install("c", 0.1); p.liked("c")
        assertNull(p.ask)
    }

    @Test fun offlineNothingIsAskedOrLost() {
        install("a", 2.0)
        offline = true
        val p = prompts(); p.refresh()
        assertNull(p.ask)
        offline = false; p.refresh(); offline = true
        p.rate(5)
        assertEquals(RateAsk.Note.Failed, p.ask!!.note)
        assertEquals(0, p.ask!!.stars)
        offline = false; p.rate(5)
        assertEquals(RateAsk.Note.Saved, p.ask!!.note)
        assertEquals(1, counted.count { it == AppEvent.AskRated.api + ":a" })
    }
}
