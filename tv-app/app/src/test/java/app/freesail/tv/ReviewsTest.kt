package app.freesail.tv

import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.CodeHit
import app.freesail.tv.data.LeaderRow
import app.freesail.tv.data.MyReport
import app.freesail.tv.data.MyReview
import app.freesail.tv.data.Period
import app.freesail.tv.data.RatingLimitedException
import app.freesail.tv.data.Report
import app.freesail.tv.data.Review
import app.freesail.tv.data.ReviewLockedException
import app.freesail.tv.data.ReviewReportReason
import app.freesail.tv.data.SearchHit
import app.freesail.tv.data.SourceInfo
import app.freesail.tv.data.isRatingLimit
import app.freesail.tv.data.repo.AccountRepository
import app.freesail.tv.data.repo.AccountSource
import app.freesail.tv.data.repo.CatalogRepository
import app.freesail.tv.data.repo.CatalogSource
import app.freesail.tv.ui.ReviewNote
import app.freesail.tv.ui.ReviewsModel
import app.freesail.tv.util.LoadState
import app.freesail.tv.util.Rating
import app.freesail.tv.util.ratingAfter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** Star ratings and reviews (decision 0014). */
class ReviewsTest {
    private class Server : CatalogSource, AccountSource {
        var all = (1..45).map { Review("r$it", 5, "Review $it", "2026-12-22T00:00:00Z") }
        var mine: MyReview? = null
        var fail: Exception? = null
        var pages = 0
        var gate: CompletableDeferred<Unit>? = null
        val rated = mutableListOf<Int>()
        override suspend fun reviews(appId: String, limit: Int, after: Review?): List<Review> {
            fail?.let { throw it }
            pages++
            return all.drop(if (after == null) 0 else all.indexOf(after) + 1).take(limit)
        }
        override suspend fun myReview(appId: String) = mine
        override suspend fun rate(appId: String, stars: Int): MyReview {
            gate?.await()
            fail?.let { throw it }
            rated += stars
            return (mine?.copy(stars = stars) ?: MyReview("mine", stars)).also { mine = it }
        }
        override suspend fun deleteReview(appId: String) { fail?.let { throw it }; mine = null }
        override suspend fun reportReview(reviewId: String, reason: ReviewReportReason) { fail?.let { throw it } }
        override suspend fun leaderboard(period: Period, limit: Int) = emptyList<LeaderRow>()
        override suspend fun allApps() = emptyList<AppSummary>()
        override suspend fun app(id: String): AppDetail? = null
        override suspend fun appSource(appId: String): SourceInfo? = null
        override suspend fun recentReports(appId: String) = emptyList<Report>()
        override suspend fun lookupCode(code: String): CodeHit? = null
        override suspend fun search(query: String, limit: Int, cursor: String?, category: String?, sort: String?) = emptyList<SearchHit>()
        override suspend fun myLikes() = emptyList<String>()
        override suspend fun setLiked(appId: String, liked: Boolean) {}
        override suspend fun report(appId: String, versionId: String, working: Boolean) = MyReport("x", "working")
        override suspend fun myReport(versionId: String): MyReport? = null
    }

    private val server = Server()
    private val changes = mutableListOf<Pair<Int?, Int?>>()
    private val catalog = CatalogRepository(server)
    private val model = ReviewsModel(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), { "a" }, catalog, AccountRepository(server, catalog)) { o, n -> changes += o to n }

    @Test fun theAverageFollowsOneRating() {
        assertEquals(Rating(4.0, 1), ratingAfter(null, 0, null, 4))
        assertEquals(Rating(4.5, 2), ratingAfter(4.0, 1, null, 5))
        assertEquals(Rating(3.0, 2), ratingAfter(4.5, 2, 5, 2))
        assertEquals(Rating(4.0, 1), ratingAfter(3.0, 2, 2, null))
        assertEquals(Rating(null, 0), ratingAfter(4.0, 1, 4, null))
        assertEquals(Rating(4.0, 3), ratingAfter(3.67, 3, 1, 2)) // 11 stars, rounded on the way here
    }

    @Test fun limitsAreRecognised() {
        assertTrue(isRatingLimit("""Server error 400: {"message":"rating_rate_limited"}"""))
        assertTrue(isRatingLimit("rating_new_account_limit"))
        assertFalse(isRatingLimit("like_rate_limited"))
        assertFalse(isRatingLimit(null))
    }

    @Test fun ratingShowsAtOnceAndIsSaved() {
        server.gate = CompletableDeferred()
        model.load()
        model.rate(4, installed = true)
        assertEquals(4, model.stars)
        assertEquals(ReviewNote.Saving, model.note)
        assertTrue(changes.isEmpty()) // the average waits for the server
        server.gate!!.complete(Unit)
        assertEquals(ReviewNote.Saved, model.note)
        assertEquals(listOf<Pair<Int?, Int?>>(null to 4), changes)
    }

    @Test fun quickPressesSaveTheLastOne() {
        val gate = CompletableDeferred<Unit>().also { server.gate = it }
        model.rate(2, true); model.rate(3, true); model.rate(5, true)
        assertEquals(5, model.stars)
        gate.complete(Unit)
        assertEquals(listOf(5), server.rated.takeLast(1))
        assertEquals(5, model.mine?.stars)
        assertEquals(5, model.stars)
        assertEquals(ReviewNote.Saved, model.note)
    }

    @Test fun aRefusedRatingGoesBackToTheSavedOne() {
        model.rate(3, true)
        server.fail = RatingLimitedException()
        model.rate(5, true)
        assertEquals(3, model.stars)
        assertEquals(ReviewNote.SlowDown, model.note)
        server.fail = IOException("offline")
        model.rate(1, true)
        assertEquals(3, model.stars)
        assertEquals(ReviewNote.Failed, model.note)
        assertEquals(listOf<Pair<Int?, Int?>>(null to 3), changes)
    }

    @Test fun ratingNeedsTheAppUnlessItIsAlreadyRated() {
        model.rate(3, installed = false)
        assertEquals(ReviewNote.NotInstalled, model.note)
        assertTrue(server.rated.isEmpty())
        server.mine = MyReview("mine", 2)
        model.load()
        model.rate(3, installed = false) // uninstalled since: can still change it
        assertEquals(listOf(3), server.rated)
    }

    @Test fun theRemoteKeepsTheWordsAndStopsAtAHiddenReview() {
        server.mine = MyReview("mine", 2, "Some words")
        model.load()
        model.rate(5, true)
        assertEquals("Some words", model.mine?.body)
        server.fail = ReviewLockedException()
        model.rate(1, true)
        assertEquals(5, model.stars)
        assertEquals(ReviewNote.Hidden, model.note)
    }

    @Test fun theTotalsFollowWhatThePhoneSaved() {
        model.load()
        model.saved(MyReview("mine", 4))
        model.saved(MyReview("mine", 2, "Changed my mind"))
        assertEquals("Changed my mind", model.mine?.body)
        assertEquals(listOf<Pair<Int?, Int?>>(null to 4, 4 to 2), changes)
        assertEquals(3, server.pages) // the list was fetched again each time
    }

    @Test fun reviewingNeedsTheAppUnlessItIsAlreadyReviewed() {
        assertFalse(model.mayWrite(installed = false))
        assertEquals(ReviewNote.NotInstalled, model.note)
        assertTrue(model.mayWrite(installed = true))
        assertEquals(ReviewNote.Hint, model.note)
        server.mine = MyReview("mine", 2)
        model.load()
        assertTrue(model.mayWrite(installed = false)) // uninstalled since: can still change it
    }

    @Test fun aHiddenReviewCannotBeChanged() {
        server.mine = MyReview("mine", 1, hidden = true)
        model.load()
        assertEquals(ReviewNote.Hidden, model.note)
        assertFalse(model.mayWrite(installed = true))
    }

    @Test fun deletingTakesTheRatingAndTheReviewAway() {
        server.mine = MyReview("r2", 5, "Review 2")
        model.load()
        model.delete()
        assertNull(model.mine)
        assertEquals(listOf<Pair<Int?, Int?>>(5 to null), changes)
        assertTrue(model.list.value!!.none { it.id == "r2" })
    }

    @Test fun aFailedDeleteKeepsIt() {
        server.mine = MyReview("r2", 5, "Review 2")
        model.load()
        server.fail = IOException("offline")
        model.delete()
        assertEquals(5, model.mine?.stars)
        assertEquals(ReviewNote.Failed, model.note)
    }

    @Test fun pagesAddUpWithoutRepeats() {
        model.load()
        assertEquals(20, model.list.value!!.size)
        model.more(); model.more(); model.more(); model.more()
        assertEquals(server.all, model.list.value)
        assertEquals(3, server.pages) // the short page was the last
    }

    @Test fun aFailedListCanBeTriedAgain() {
        server.fail = IOException("offline")
        model.load()
        assertTrue(model.list.state is LoadState.Failed)
        server.fail = null
        model.load()
        assertEquals(20, model.list.value!!.size)
    }
}
