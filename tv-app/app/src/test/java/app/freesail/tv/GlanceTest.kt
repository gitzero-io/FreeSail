package app.freesail.tv

import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.Review
import app.freesail.tv.util.moreBy
import app.freesail.tv.util.placeInCategory
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The place in the category and the developer's other apps (decision 0043). */
class GlanceTest {
    private fun app(id: String, avg: Double?, n: Int, category: String = "players", by: String = "Ann", adult: Boolean = false) =
        AppSummary(id = id, name = id, developerName = by, ratingAvg = avg, ratingCount = n, category = category, isAdult = adult)
    private fun page(a: AppSummary) = AppDetail(
        id = a.id, name = a.name, packageName = "p", certSha256 = "c", developerName = a.developerName,
        ratingAvg = a.ratingAvg, ratingCount = a.ratingCount, category = a.category, isAdult = a.isAdult,
    )

    @Test fun thePlaceIsByRatingWithinTheCategory() {
        val a = app("a", 4.7, 40); val b = app("b", 5.0, 3); val c = app("c", 2.0, 9); val other = app("o", 5.0, 90, "games")
        val all = listOf(c, app("n", null, 0), other, b, a)
        assertEquals(listOf(1, 2, 3), listOf(a, b, c).map { placeInCategory(page(it), all) })
        assertEquals(1, placeInCategory(page(other), all))
    }

    @Test fun fewRatingsNoCategoryOr18PlusHaveNoPlace() {
        val two = app("a", 5.0, 2)
        assertNull(placeInCategory(page(two), listOf(two)))
        val three = app("a", 5.0, 3)
        assertNull(placeInCategory(page(three).copy(category = null), listOf(three)))
        assertNull(placeInCategory(page(three).copy(isAdult = true), listOf(three)))
        assertNull("the list hasn't loaded", placeInCategory(page(three), emptyList()))
    }

    @Test fun aRatingGivenJustNowCountsAtOnce() {
        val old = app("a", 1.0, 3); val b = app("b", 3.0, 3)
        assertEquals(2, placeInCategory(page(old), listOf(old, b)))
        assertEquals(1, placeInCategory(page(old).copy(ratingAvg = 5.0, ratingCount = 4), listOf(old, b)))
    }

    @Test fun otherAppsOfTheDeveloperBestFirst() {
        val me = app("me", 4.0, 1)
        val all = listOf(me, app("low", 2.0, 5, by = "ann "), app("new", null, 0), app("top", 4.9, 9), app("x", 5.0, 9, by = "Bob"), app("a18", null, 0, adult = true))
        assertEquals(listOf("top", "low", "new"), moreBy(page(me), all).map { it.id })
        assertEquals(listOf("top", "low", "a18", "new"), moreBy(page(me).copy(isAdult = true), all).map { it.id })
    }

    @Test fun madeUpNamesAreNotDevelopers() {
        for (by in listOf("user-1a2b3c4d", " ", "")) {
            val a = app("a", null, 0, by = by)
            assertEquals(by, emptyList<AppSummary>(), moreBy(page(a), listOf(a, app("b", null, 0, by = by))))
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    @Test fun aReviewComesWithItsReplyOrWithout() {
        val json = Json { namingStrategy = JsonNamingStrategy.SnakeCase; ignoreUnknownKeys = true }
        val head = """{"id":"r","stars":4,"body":"Good","created_at":"x","updated_at":"x""""
        val r = json.decodeFromString<Review>("""$head,"reply":"Thanks","replied_at":"y","reply_by":"developer"}""")
        assertEquals(listOf("Thanks", "y", "developer"), listOf(r.reply, r.repliedAt, r.replyBy))
        assertNull(json.decodeFromString<Review>("$head,\"reply\":null,\"replied_at\":null,\"reply_by\":null}").reply)
        assertNull("an older server", json.decodeFromString<Review>("$head}").reply)
    }
}
