package app.freesail.tv

import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.CodeHit
import app.freesail.tv.data.LeaderRow
import app.freesail.tv.data.Period
import app.freesail.tv.data.Report
import app.freesail.tv.data.SearchHit
import app.freesail.tv.data.SourceInfo
import app.freesail.tv.data.repo.CatalogRepository
import app.freesail.tv.data.repo.CatalogSource
import app.freesail.tv.data.repo.SearchPage
import app.freesail.tv.util.BrowseModel
import app.freesail.tv.util.BrowseSort
import app.freesail.tv.util.BrowseState
import app.freesail.tv.util.Category
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

/** Browse: categories, sorts and paging over search_apps (roadmap 0.10 item 17). */
class BrowseTest {
    // ------------------------------------------------------------ CatalogRepository.browse

    private class FakeBrowse : CatalogSource {
        val calls = mutableListOf<String>()
        var rows = 2
        override suspend fun search(query: String, limit: Int, cursor: String?, category: String?, sort: String?): List<SearchHit> {
            calls += "$query|$category|$sort|$cursor"
            return (1..rows).map { SearchHit(id = "a$it", name = "App $it", cursor = "c$it") }
        }
        override suspend fun allApps(): List<AppSummary> { fail("Browse must not fetch the whole catalog"); return emptyList() }
        override suspend fun leaderboard(period: Period, limit: Int) = emptyList<LeaderRow>()
        override suspend fun app(id: String): AppDetail? = null
        override suspend fun appSource(appId: String): SourceInfo? = null
        override suspend fun recentReports(appId: String) = emptyList<Report>()
        override suspend fun reviews(appId: String, limit: Int, after: app.freesail.tv.data.Review?) = emptyList<app.freesail.tv.data.Review>()
        override suspend fun lookupCode(code: String): CodeHit? = null
    }

    @Test fun eachChoiceIsFetchedOnceAMinute() = runBlocking {
        var now = 0L
        val api = FakeBrowse(); val repo = CatalogRepository(api, clock = { now })
        repo.browse(null, BrowseSort.Popular); repo.browse(null, BrowseSort.Popular)
        repo.browse(Category.LiveTv, BrowseSort.Popular)
        repo.browse(Category.LiveTv, BrowseSort.Updated)
        repo.search("") // not the same thing as Browse
        assertEquals(listOf("|null|popular|null", "|live_tv|popular|null", "|live_tv|updated|null", "|null|null|null"), api.calls)
        now = CatalogRepository.TTL_MS
        repo.browse(null, BrowseSort.Popular)
        assertEquals(5, api.calls.size)
    }

    @Test fun onlyAFullPageHasANextOne() = runBlocking {
        val api = FakeBrowse(); val repo = CatalogRepository(api)
        assertNull(repo.browse(null, BrowseSort.Name).next)
        api.rows = CatalogRepository.SEARCH_PAGE
        val page = repo.browse(null, BrowseSort.New)
        assertEquals("c30", page.next)
        repo.browse(null, BrowseSort.New, page.next)
        assertEquals("|null|new|c30", api.calls.last())
    }

    @Test fun aLikeMovesTheCountInCachedPages() = runBlocking {
        val repo = CatalogRepository(FakeBrowse())
        assertNull(repo.cachedBrowse(null, BrowseSort.Popular))
        repo.browse(null, BrowseSort.Popular)
        repo.likeChanged("a1", +1)
        assertEquals(listOf(1, 0), repo.cachedBrowse(null, BrowseSort.Popular)!!.apps.map { it.likeCount })
    }

    // ------------------------------------------------------------ BrowseModel

    private var now = 1_000_000L
    private val memory = mutableMapOf<Pair<Category?, BrowseSort>, SearchPage>()
    /** Each fetch waits for its answer from the test. */
    private val calls = mutableListOf<String>()
    private val answers = mutableListOf<CompletableDeferred<SearchPage>>()

    private val model = BrowseModel(
        CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), { "offline" }, { now },
        cached = { c, s -> memory[c to s] },
    ) { c, s, cursor ->
        calls += "${c?.key}|${s.key}|$cursor"
        CompletableDeferred<SearchPage>().also { answers += it }.await()
    }

    private fun page(vararg ids: String, next: String? = null) = SearchPage(ids.map { AppSummary(it, name = it) }, next)
    private fun answer(p: SearchPage) = answers.last().complete(p)
    private fun offline() = answers.last().completeExceptionally(IOException("no network"))
    private fun shown() = (model.state as BrowseState.Loaded).apps.map { it.id }

    @Test fun startsOnAllAppsByPopularity() {
        model.load()
        assertEquals(BrowseState.Loading, model.state)
        assertEquals(listOf("null|popular|null"), calls)
        answer(page("a", "b"))
        assertEquals(listOf("a", "b"), shown())
    }

    @Test fun aChoiceShowsTheSkeletonNotTheOldApps() {
        model.load(); answer(page("a"))
        assertTrue(model.select(category = Category.Games))
        assertEquals(BrowseState.Loading, model.state)
        answer(page("g"))
        assertTrue(model.select(sort = BrowseSort.Name)) // keeps the category
        assertEquals("games|name|null", calls.last())
    }

    @Test fun choosingWhatIsShownDoesNothing() {
        model.load(); answer(page("a"))
        assertFalse(model.select(category = null, sort = BrowseSort.Popular))
        assertEquals(1, calls.size)
    }

    @Test fun onlyTheLatestChoiceIsShown() {
        model.load(); answer(page("a"))
        model.select(category = Category.Games)
        val games = answers.last()
        model.select(category = Category.Music); answer(page("m"))
        games.complete(page("g")) // arrives late
        assertEquals(listOf("m"), shown())
    }

    @Test fun aRecentChoiceShowsFromMemoryAtOnce() {
        memory[Category.Games to BrowseSort.Popular] = page("g")
        model.load(); answer(page("a"))
        model.select(category = Category.Games)
        assertEquals(listOf("g"), shown())
        offline()
        assertEquals(listOf("g"), shown()) // a failed refresh keeps it
    }

    @Test fun anEmptyCategoryIsNotAFailure() {
        model.load(); answer(page())
        assertEquals(BrowseState.Loaded(emptyList(), null), model.state)
    }

    @Test fun aFailureCanBeRetriedByHandOrByComingBack() {
        model.load(); offline()
        assertEquals(BrowseState.Failed("offline"), model.state)
        model.load(); assertEquals(BrowseState.Loading, model.state)
        offline()
        model.refreshIfStale(); answer(page("a"))
        assertEquals(listOf("a"), shown())
    }

    @Test fun pagesAppendWithoutDuplicatesAndStopAtTheEnd() {
        model.load(); answer(page("a", "b", next = "c1"))
        model.loadMore(); model.loadMore() // one at a time
        assertEquals(2, calls.size)
        answer(page("b", "c"))
        assertEquals(listOf("a", "b", "c"), shown())
        model.loadMore()
        assertEquals(2, calls.size)
    }

    @Test fun aFailedPageKeepsTheListAndCanBeTriedAgain() {
        model.load(); answer(page("a", next = "c1"))
        model.loadMore(); offline()
        assertEquals(listOf("a"), shown())
        model.loadMore(); answer(page("b"))
        assertEquals(listOf("a", "b"), shown())
    }

    @Test fun aNextPageOfTheOldChoiceIsDropped() {
        model.load(); answer(page("a", next = "c1"))
        model.loadMore()
        val old = answers.last()
        model.select(category = Category.Games); answer(page("g"))
        old.complete(page("b"))
        assertEquals(listOf("g"), shown())
    }

    @Test fun comingBackAfterAMinuteRefreshesWithoutShorteningTheList() {
        model.load(); answer(page("a", "b", next = "c1"))
        model.loadMore(); answer(page("c", "d", next = "c2"))
        now += 59_999; model.refreshIfStale()
        assertEquals(2, calls.size)
        now += 1; model.refreshIfStale()
        answer(page("a", "x", next = "n1"))
        assertEquals(listOf("a", "b", "c", "d"), shown()) // still the old list: the new one isn't complete
        assertEquals("null|popular|n1", calls.last())
        answer(page("b", "c", next = "n2"))
        assertEquals(listOf("a", "x", "b", "c"), shown())
        assertEquals("n2", (model.state as BrowseState.Loaded).next)
    }

    @Test fun scrollingToTheEndDuringARefreshWins() {
        model.load(); answer(page("a", next = "c1"))
        now += 60_000; model.refreshIfStale()
        val refresh = answers.last()
        model.loadMore(); answer(page("b"))
        refresh.complete(page("z"))
        assertEquals(listOf("a", "b"), shown())
    }
}
