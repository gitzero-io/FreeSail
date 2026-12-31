package app.freesail.tv

import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.Bottle
import app.freesail.tv.data.LikedApp
import app.freesail.tv.data.MilesEntry
import app.freesail.tv.data.PosterStats
import app.freesail.tv.data.StatDay
import app.freesail.tv.install.InstalledInfo
import app.freesail.tv.ui.Month
import app.freesail.tv.ui.canBeFirstAboard
import app.freesail.tv.ui.captainLog
import app.freesail.tv.ui.isMaiden
import app.freesail.tv.ui.logIsNews
import app.freesail.tv.ui.nextBottle
import app.freesail.tv.util.LockStore
import java.time.Instant
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Maiden Voyage, Message in a Bottle and the Captain's Log (decision 0033). */
class NauticalTest {
    private val saved = mutableMapOf<String, String>()
    private val store = object : LockStore {
        override fun read(key: String) = saved[key]
        override fun write(values: Map<String, String?>) { values.forEach { (k, v) -> if (v == null) saved.remove(k) else saved[k] = v } }
    }
    private val now = Instant.parse("2026-12-31T12:00:00Z").toEpochMilli()

    @Test fun aMaidenVoyageLastsAWeek() {
        assertTrue(isMaiden("2026-12-25T00:00:00+00:00", now = now))
        assertFalse(isMaiden("2026-12-24T11:00:00.123456+00:00", now = now))
        assertFalse(isMaiden("2026-12-30T00:00:00+00:00", adult = true, now = now))
        assertFalse(isMaiden(null, now = now))
        assertFalse(isMaiden("soon", now = now))
    }

    @Test fun firstAboardIsOnlyOfferedWhileItCanStillEarnMiles() {
        fun app(ratings: Int, listed: String) = AppDetail(id = "a", name = "A", packageName = "p", certSha256 = "c", ratingCount = ratings, listedAt = listed)
        assertTrue(canBeFirstAboard(app(2, "2026-12-30T00:00:00+00:00"), now))
        assertFalse(canBeFirstAboard(app(3, "2026-12-30T00:00:00+00:00"), now))
        assertFalse(canBeFirstAboard(app(0, "2026-11-30T00:00:00+00:00"), now))
    }

    private fun bottle(id: Long, pkg: String) = Bottle(id, "id-$pkg", pkg, pkg, "Hello there", "")

    @Test fun bottlesAreForAppsOnThisTvFromTheSamePublisherAndEachComesOnce() {
        val all = listOf(bottle(4, "here"), bottle(3, "here2"), bottle(2, "elsewhere"), bottle(1, "resigned"))
        val certs = listOf("here", "here2", "elsewhere", "resigned").associateWith { "aa" }
        val onTv = mapOf("here" to InstalledInfo(9, "AA"), "here2" to InstalledInfo(1, "aa"), "resigned" to InstalledInfo(1, "bb"))
        assertEquals("here2", nextBottle(all, certs, onTv, store)?.packageName)
        assertEquals("here", nextBottle(all, certs, onTv, store)?.packageName)
        assertNull(nextBottle(all, certs, onTv, store))
    }

    @Test fun theLogIsWhatHappenedInThatMonthHere() {
        val zone = TimeZone.getTimeZone("America/Los_Angeles")
        fun app(id: String, adult: Boolean = false) = AppSummary(id = id, name = id, packageName = "p.$id", certSha256 = "aa", isAdult = adult)
        fun at(iso: String, cert: String = "AA") = InstalledInfo(1, cert, installedAt = Instant.parse(iso).toEpochMilli())
        val log = captainLog(
            Month(2026, 12),
            apps = listOf(app("new"), app("newer"), app("old"), app("other"), app("adult", true), app("liked")),
            onTv = mapOf(
                "p.new" to at("2026-12-05T10:00:00Z"), "p.newer" to at("2027-01-01T05:00:00Z"), // still December in Los Angeles
                "p.old" to at("2026-12-01T05:00:00Z"), "p.other" to at("2026-12-05T10:00:00Z", "BB"), "p.adult" to at("2026-12-05T10:00:00Z"),
            ),
            favorites = listOf(LikedApp("liked", "2026-12-20T10:00:00+00:00"), LikedApp("gone", "2026-12-20T10:00:00+00:00"), LikedApp("old", "2026-11-20T10:00:00+00:00"), LikedApp("new")),
            miles = listOf(MilesEntry(2, "good_post", 100, "2026-12-31T00:41:00+00:00"), MilesEntry(1, "first_aboard", 50, "2026-11-30T00:41:00+00:00")),
            posted = listOf(PosterStats(appId = "x", name = "x", daily = listOf(StatDay("2026-11-30", devices = 5), StatDay("2026-12-01", devices = 2), StatDay("2026-12-31", devices = 1)))),
            zone = zone,
        )
        assertEquals(listOf("newer", "new"), log.installed.map { it.id })
        assertEquals(listOf("liked"), log.found.map { it.id })
        assertEquals(100, log.miles)
        assertEquals(3, log.devices)
        assertFalse(log.isEmpty)
    }

    @Test fun monthsCountAcrossTheYearAndHaveTheirName() {
        assertEquals(Month(2026, 12), Month(2027, 1).before())
        assertEquals("2026-09", Month(2026, 9).toString())
        assertEquals("Diciembre", Month(2026, 12).name(Locale.forLanguageTag("es")))
    }

    @Test fun aMonthsLogIsAnnouncedOnceAndOnlyWithSomethingInIt() = runBlocking {
        assertTrue(logIsNews(Month(2026, 12), store) { true })
        assertFalse(logIsNews(Month(2026, 12), store) { true })
        assertFalse(logIsNews(Month(2027, 1), store) { false })
        assertFalse(logIsNews(Month(2027, 1), store) { true })
    }
}
