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
import app.freesail.tv.util.SearchModel
import app.freesail.tv.util.SearchQuery
import app.freesail.tv.util.SearchState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** Search: query tidying, the repository's paging and cache, and search-as-you-type (roadmap 0.10 item 16). */
class SearchTest {
    // ------------------------------------------------------------ SearchQuery

    @Test fun queriesAreTidied() {
        assertEquals("smart tube", SearchQuery.normalize("  smart \t  tube \n"))
        assertEquals("", SearchQuery.normalize("   "))
        assertEquals(SearchQuery.MAX, SearchQuery.normalize("x".repeat(500)).length)
        assertEquals(SearchQuery.key("Kodi"), SearchQuery.key("kodi"))
        assertEquals(SearchQuery.key("émulateur"), SearchQuery.key("Emulateur")) // like the server's search_fold
        assertEquals(SearchQuery.key("straße"), SearchQuery.key("strasse"))
        assertEquals("日本語", SearchQuery.key("日本語")) // other scripts kept
    }

    // ------------------------------------------------------------ CatalogRepository.search

    private class FakeSearch : CatalogSource {
        val calls = mutableListOf<String>()
        var rows: (String, String?) -> List<SearchHit> = { _, _ -> emptyList() }
        override suspend fun search(query: String, limit: Int, cursor: String?, category: String?, sort: String?, only: List<String>): List<SearchHit> {
            calls += "$query|$limit|$cursor"; return rows(query, cursor)
        }
        override suspend fun leaderboard(period: Period, limit: Int) = emptyList<LeaderRow>()
        override suspend fun allApps() = emptyList<AppSummary>()
        override suspend fun app(id: String): AppDetail? = null
        override suspend fun appSource(appId: String): SourceInfo? = null
        override suspend fun reviews(appId: String, limit: Int, after: app.freesail.tv.data.Review?) = emptyList<app.freesail.tv.data.Review>()
        override suspend fun lookupCodes(code: String): List<CodeHit> = emptyList()
    }

    private fun hits(prefix: String, n: Int) = (1..n).map { SearchHit(id = "$prefix$it", name = "$prefix $it", cursor = "c-$prefix$it", latestVersionCode = 3) }

    @Test fun aFullPageHasANextCursorAndAShortOneDoesNot() = runBlocking {
        val api = FakeSearch().apply { rows = { _, c -> if (c == null) hits("a", CatalogRepository.SEARCH_PAGE) else hits("b", 4) } }
        val repo = CatalogRepository(api)
        val first = repo.search("kodi")
        assertEquals(CatalogRepository.SEARCH_PAGE, first.apps.size)
        assertEquals("c-a30", first.next)
        assertEquals(3L, first.apps[0].latest?.versionCode) // the summary shape the tiles use
        val second = repo.search("kodi", first.next)
        assertEquals(4, second.apps.size)
        assertNull(second.next)
        assertEquals(listOf("kodi|30|null", "kodi|30|c-a30"), api.calls)
    }

    @Test fun theSameQueryWithinAMinuteComesFromMemory() = runBlocking {
        var now = 0L
        val api = FakeSearch().apply { rows = { _, _ -> hits("a", 2) } }
        val repo = CatalogRepository(api, clock = { now })
        repo.search("Kodi"); repo.search("  kodi "); repo.search("KODI")
        assertEquals(1, api.calls.size) // case and spaces don't matter
        assertEquals("Kodi|30|null", api.calls[0]) // sent tidied
        now = CatalogRepository.TTL_MS
        repo.search("kodi")
        assertEquals(2, api.calls.size)
    }

    /** The card's tag, and whether opening it asks first (decision 0020), both come from this. */
    @Test fun an18PlusAppIsMarkedInSearchAndBrowse() = runBlocking {
        val api = FakeSearch().apply { rows = { _, _ -> hits("a", 1) + hits("b", 1).map { it.copy(isAdult = true) } } }
        val repo = CatalogRepository(api)
        assertEquals(listOf(false, true), repo.search("x").apps.map { it.isAdult })
        assertEquals(listOf(false, true), repo.browse(app.freesail.tv.util.BrowseChoice(sort = app.freesail.tv.util.BrowseSort.New)).apps.map { it.isAdult })
    }

    @Test fun aLikeMovesTheCountInCachedResults() = runBlocking {
        val api = FakeSearch().apply { rows = { _, _ -> hits("a", 2) } }
        val repo = CatalogRepository(api)
        repo.search("x")
        repo.likeChanged("a1", +1)
        assertEquals(1, repo.search("x").apps.first { it.id == "a1" }.likeCount)
    }

    // ------------------------------------------------------------ SearchModel

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    /** Each debounce waits until the test lets it go. */
    private val pauses = mutableListOf<CompletableDeferred<Unit>>()
    /** Each search waits for its answer from the test. */
    private val answers = mutableListOf<Pair<String, CompletableDeferred<SearchPage>>>()

    private val model = SearchModel(
        scope, describe = { "offline" },
        wait = { CompletableDeferred<Unit>().also { pauses += it }.await() },
    ) { q, cursor -> CompletableDeferred<SearchPage>().also { answers += "$q|$cursor" to it }.await() }

    private fun page(vararg ids: String, next: String? = null) = SearchPage(ids.map { AppSummary(it, name = it) }, next)
    private fun pause() = pauses.last().complete(Unit)
    private fun answer(p: SearchPage) = answers.last().second.complete(p)

    @Test fun nothingTypedShowsSuggestions() {
        assertEquals(SearchState.Suggestions, model.state)
        model.onQueryChange("   ")
        assertEquals(SearchState.Suggestions, model.state)
        assertTrue(answers.isEmpty())
    }

    @Test fun typingWaitsForAPauseAndSearchesOnce() {
        model.onQueryChange("k"); model.onQueryChange("ko"); model.onQueryChange("kodi")
        assertTrue(answers.isEmpty()) // nothing sent while typing
        assertEquals(SearchState.Loading, model.state)
        pause()
        assertEquals(listOf("kodi|null"), answers.map { it.first }) // only the last query
        answer(page("k1"))
        assertEquals(SearchState.Results("kodi", page("k1").apps, null), model.state)
    }

    @Test fun noResults() {
        model.submit("zzz")
        answer(page())
        assertEquals(SearchState.NoResults("zzz"), model.state)
    }

    @Test fun aFailureCanBeRetried() {
        model.submit("kodi")
        answers.last().second.completeExceptionally(IOException("no network"))
        assertEquals(SearchState.Failed("offline"), model.state)
        model.retry()
        assertEquals(SearchState.Loading, model.state)
        answer(page("k1"))
        assertTrue(model.state is SearchState.Results)
    }

    @Test fun anOlderAnswerNeverReplacesANewerQuery() {
        model.submit("vlc")
        val old = answers.last().second
        model.submit("kodi")
        answer(page("k1"))
        old.complete(page("v1")) // arrives late
        assertEquals("kodi", (model.state as SearchState.Results).query)
    }

    @Test fun resultsStayWhileTheNextQueryLoads() {
        model.submit("kod"); answer(page("k1"))
        model.onQueryChange("kodi")
        assertEquals("kod", (model.state as SearchState.Results).query) // no skeleton flash between keys
        pause(); answer(page("k1", "k2"))
        assertEquals(2, (model.state as SearchState.Results).apps.size)
    }

    @Test fun aTrailingSpaceDoesNotSearchAgain() {
        model.submit("kodi"); answer(page("k1"))
        model.onQueryChange("kodi ")
        assertEquals(1, answers.size)
    }

    @Test fun pagesAppendWithoutDuplicatesAndStopAtTheEnd() {
        model.submit("x"); answer(page("a", "b", next = "c1"))
        model.loadMore(); model.loadMore() // one request at a time
        assertEquals(listOf("x|null", "x|c1"), answers.map { it.first })
        answer(page("b", "c", next = null))
        val s = model.state as SearchState.Results
        assertEquals(listOf("a", "b", "c"), s.apps.map { it.id })
        model.loadMore()
        assertEquals(2, answers.size) // no next page
    }

    @Test fun aFailedPageKeepsTheResults() {
        model.submit("x"); answer(page("a", next = "c1"))
        model.loadMore()
        answers.last().second.completeExceptionally(IOException("no network"))
        val s = model.state as SearchState.Results
        assertEquals(listOf("a"), s.apps.map { it.id })
        assertEquals(false, s.loadingMore)
        model.loadMore() // tries again
        assertEquals(3, answers.size)
    }

    @Test fun backClearsTheQueryThenLeaves() {
        model.submit("kodi"); answer(page("k1"))
        assertTrue(model.clear())
        assertEquals("", model.query)
        assertEquals(SearchState.Suggestions, model.state)
        assertEquals(false, model.clear()) // nothing left: Back leaves the screen
    }

    @Test fun aRepeatedSearchAfterClearingSearchesAgain() {
        model.submit("kodi"); answer(page("k1"))
        model.clear()
        model.submit("kodi")
        assertEquals(2, answers.size)
    }
}
