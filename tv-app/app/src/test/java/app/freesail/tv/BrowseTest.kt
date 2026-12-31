package app.freesail.tv

import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.CodeHit
import app.freesail.tv.data.LeaderRow
import app.freesail.tv.data.Period
import app.freesail.tv.data.SearchHit
import app.freesail.tv.data.SourceInfo
import app.freesail.tv.data.repo.CatalogRepository
import app.freesail.tv.data.repo.CatalogSource
import app.freesail.tv.data.repo.SearchPage
import app.freesail.tv.util.AppFilter
import app.freesail.tv.util.BrowseChoice
import app.freesail.tv.util.BrowseModel
import app.freesail.tv.util.BrowseSort
import app.freesail.tv.util.BrowseState
import app.freesail.tv.util.Category
import app.freesail.tv.util.Kind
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
        override suspend fun search(query: String, limit: Int, cursor: String?, category: String?, sort: String?, only: List<String>): List<SearchHit> {
            calls += listOfNotNull(query, category ?: "null", sort ?: "null", cursor ?: "null", only.joinToString("+").ifEmpty { null }).joinToString("|")
            return (1..rows).map { SearchHit(id = "a$it", name = "App $it", cursor = "c$it") }
        }
        override suspend fun allApps(): List<AppSummary> { fail("Browse must not fetch the whole catalog"); return emptyList() }
        override suspend fun leaderboard(period: Period, limit: Int) = emptyList<LeaderRow>()
        override suspend fun app(id: String): AppDetail? = null
        override suspend fun appSource(appId: String): SourceInfo? = null
        override suspend fun reviews(appId: String, limit: Int, after: app.freesail.tv.data.Review?) = emptyList<app.freesail.tv.data.Review>()
        override suspend fun lookupCodes(code: String): List<CodeHit> = emptyList()
    }

    @Test fun eachChoiceIsFetchedOnceAMinute() = runBlocking {
        var now = 0L
        val api = FakeBrowse(); val repo = CatalogRepository(api, clock = { now })
        repo.browse(BrowseChoice(null, BrowseSort.Popular)); repo.browse(BrowseChoice(null, BrowseSort.Popular))
        repo.browse(BrowseChoice(Category.LiveTv, BrowseSort.Popular))
        repo.browse(BrowseChoice(Category.LiveTv, BrowseSort.Updated))
        repo.search("") // not the same thing as Browse
        assertEquals(listOf("|null|popular|null", "|live_tv|popular|null", "|live_tv|updated|null", "|null|null|null"), api.calls)
        now = CatalogRepository.TTL_MS
        repo.browse(BrowseChoice(null, BrowseSort.Popular))
        assertEquals(5, api.calls.size)
    }

    @Test fun aKindAndFiltersAreSentAndRememberedApart() = runBlocking {
        val api = FakeBrowse(); val repo = CatalogRepository(api)
        val video = BrowseChoice(Category.Video)
        repo.browse(video)
        repo.browse(video.copy(kind = Kind.Servers))
        repo.browse(video.copy(kind = Kind.Servers, only = setOf(AppFilter.Free, AppFilter.Tv)))
        repo.browse(video.copy(kind = Kind.Servers, only = setOf(AppFilter.Tv, AppFilter.Free))) // the same choice
        assertEquals(listOf("|video|popular|null", "|servers|popular|null", "|servers|popular|null|tv+free"), api.calls)
    }

    @Test fun onlyAFullPageHasANextOne() = runBlocking {
        val api = FakeBrowse(); val repo = CatalogRepository(api)
        assertNull(repo.browse(BrowseChoice(null, BrowseSort.Name)).next)
        api.rows = CatalogRepository.SEARCH_PAGE
        val page = repo.browse(BrowseChoice(null, BrowseSort.New))
        assertEquals("c30", page.next)
        repo.browse(BrowseChoice(null, BrowseSort.New), page.next)
        assertEquals("|null|new|c30", api.calls.last())
    }

    @Test fun aLikeMovesTheCountInCachedPages() = runBlocking {
        val repo = CatalogRepository(FakeBrowse())
        assertNull(repo.cachedBrowse(BrowseChoice(null, BrowseSort.Popular)))
        repo.browse(BrowseChoice(null, BrowseSort.Popular))
        repo.likeChanged("a1", +1)
        assertEquals(listOf(1, 0), repo.cachedBrowse(BrowseChoice(null, BrowseSort.Popular))!!.apps.map { it.likeCount })
    }

    // ------------------------------------------------------------ BrowseModel

    private var now = 1_000_000L
    private val memory = mutableMapOf<BrowseChoice, SearchPage>()
    /** Each fetch waits for its answer from the test. */
    private val calls = mutableListOf<String>()
    private val answers = mutableListOf<CompletableDeferred<SearchPage>>()

    private val model = BrowseModel(
        CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), { "offline" }, { now },
        cached = { memory[it] },
    ) { c, cursor ->
        calls += "${c.categoryKey}|${c.sort.key}|$cursor"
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
        assertTrue(model.select(BrowseChoice(Category.Games)))
        assertEquals(BrowseState.Loading, model.state)
        answer(page("g"))
        assertTrue(model.select(model.choice.copy(sort = BrowseSort.Name))) // keeps the category
        assertEquals("games|name|null", calls.last())
    }

    @Test fun choosingWhatIsShownDoesNothing() {
        model.load(); answer(page("a"))
        assertFalse(model.select(BrowseChoice()))
        assertEquals(1, calls.size)
    }

    @Test fun onlyTheLatestChoiceIsShown() {
        model.load(); answer(page("a"))
        model.select(BrowseChoice(Category.Games))
        val games = answers.last()
        model.select(BrowseChoice(Category.Music)); answer(page("m"))
        games.complete(page("g")) // arrives late
        assertEquals(listOf("m"), shown())
    }

    @Test fun aRecentChoiceShowsFromMemoryAtOnce() {
        memory[BrowseChoice(Category.Games)] = page("g")
        model.load(); answer(page("a"))
        model.select(BrowseChoice(Category.Games))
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
        model.select(BrowseChoice(Category.Games)); answer(page("g"))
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

    @Test fun openedFromHomeStartsWithoutFiltersAndNewestFirstOnlyWhenAsked() {
        val used = BrowseChoice(Category.Tools, BrowseSort.Name, Kind.Files, setOf(AppFilter.Open))
        assertEquals(BrowseChoice(null, BrowseSort.New), used.openedOn(null, newest = true))
        assertEquals(BrowseChoice(Category.Games, BrowseSort.Name), used.openedOn(Category.Games, newest = false))
    }
}
