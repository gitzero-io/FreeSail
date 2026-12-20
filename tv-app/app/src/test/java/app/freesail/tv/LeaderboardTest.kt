package app.freesail.tv

import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.LeaderRow
import app.freesail.tv.data.Period
import app.freesail.tv.util.LeaderboardModel
import app.freesail.tv.util.LoadState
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

/** Charts period debouncing, stale-while-revalidate switching, and resilient allApps loading. */
class LeaderboardTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private var now = 0L

    private val waits = mutableListOf<Pair<Long, CompletableDeferred<Unit>>>()
    private val boardCalls = mutableListOf<Period>()
    private val boardAnswers = mutableListOf<CompletableDeferred<List<LeaderRow>>>()
    private val appAnswers = mutableListOf<CompletableDeferred<List<AppSummary>>>()
    private val cachedBoards = mutableMapOf<Period, List<LeaderRow>>()

    private val likedAnswers = mutableListOf<Pair<String, CompletableDeferred<Boolean?>>>()
    private val saves = mutableListOf<Triple<String, Boolean, CompletableDeferred<Boolean>>>()

    private val model = LeaderboardModel(
        scope = scope,
        describe = { "offline: ${it.message}" },
        clock = { now },
        debounceMs = 280L,
        wait = { ms -> CompletableDeferred<Unit>().also { waits += ms to it }.await() },
        cachedLeaderboard = { cachedBoards[it] },
        fetchLeaderboard = { p ->
            boardCalls += p
            CompletableDeferred<List<LeaderRow>>().also { boardAnswers += it }.await()
        },
        fetchApps = {
            CompletableDeferred<List<AppSummary>>().also { appAnswers += it }.await()
        },
        fetchIsLiked = { id -> CompletableDeferred<Boolean?>().also { likedAnswers += id to it }.await() },
        toggleLikeRemote = { id, was -> CompletableDeferred<Boolean>().also { saves += Triple(id, was, it) }.await() },
    )

    private fun row(id: String, rank: Long = 1L) = LeaderRow(rank = rank, appId = id, name = "App $id")
    private fun app(id: String, pkg: String = "pkg.$id") = AppSummary(id = id, packageName = pkg, name = "App $id")
    private fun answerBoard(vararg ids: String) = boardAnswers.last().complete(ids.mapIndexed { i, id -> row(id, (i + 1).toLong()) })
    private fun failBoard() = boardAnswers.last().completeExceptionally(IOException("no network"))
    private fun answerApps(vararg ids: String) = appAnswers.last().complete(ids.map { app(it) })
    private fun failApps() = appAnswers.last().completeExceptionally(IOException("no network"))
    private fun completeDebounce() = waits.last().second.complete(Unit)

    @Test fun steppingAcrossAllFourPeriodsIssuesOnlyOneFetchForRestingTab() {
        model.load()
        answerBoard("a1", "a2")
        answerApps("a1", "a2")
        assertEquals(listOf(Period.Week), boardCalls)
        assertEquals(Period.Week, model.period)
        assertEquals(Period.Week, model.loadedPeriod)

        // Rapidly step across This month -> All time -> Rising before debounce settles.
        model.select(Period.Month, immediate = false)
        assertEquals(Period.Month, model.period)
        assertEquals(1, boardCalls.size)

        model.select(Period.All, immediate = false)
        assertEquals(Period.All, model.period)
        assertEquals(1, boardCalls.size)

        model.select(Period.Rising, immediate = false)
        assertEquals(Period.Rising, model.period)
        assertEquals(1, boardCalls.size)
        assertEquals(280L, waits.last().first)

        // Focus settles on Rising -> debounce fires once.
        completeDebounce()
        assertEquals(listOf(Period.Week, Period.Rising), boardCalls)

        // Existing rows and panel remain visible while Rising is fetching (no skeleton flash).
        assertTrue(model.rows.state is LoadState.Loaded)
        assertTrue(model.isRefreshingRows)
        assertEquals(Period.Week, model.loadedPeriod)
        assertEquals("a1", model.focused?.appId)

        // New rows land -> loadedPeriod updates and progress indicator clears.
        answerBoard("r1", "r2")
        assertFalse(model.isRefreshingRows)
        assertEquals(Period.Rising, model.loadedPeriod)
        assertEquals("r1", model.focused?.appId)
    }

    @Test fun explicitClickAppliesImmediatelyWithoutWaitingForDebounce() {
        model.load()
        answerBoard("a1")
        answerApps("a1")

        model.select(Period.Rising, immediate = false)
        assertEquals(1, boardCalls.size)

        // Explicit OK press cancels pending debounce and fetches immediately.
        model.select(Period.Rising, immediate = true)
        assertEquals(listOf(Period.Week, Period.Rising), boardCalls)
        assertTrue(model.isRefreshingRows)

        answerBoard("r1")
        assertFalse(model.isRefreshingRows)
        assertEquals(Period.Rising, model.loadedPeriod)
    }

    @Test fun returningToLoadedPeriodBeforeDebounceIssuesNoFetch() {
        model.load()
        answerBoard("a1")
        answerApps("a1")

        model.select(Period.Month, immediate = false)
        model.select(Period.Week, immediate = false)

        assertEquals(Period.Week, model.period)
        assertEquals(listOf(Period.Week), boardCalls)
        assertFalse(model.isRefreshingRows)
    }

    @Test fun failedAllAppsLeavesMetadataNullAndRetriesOnResumeAndChartRetry() {
        model.load()
        answerBoard("a1")
        assertTrue(model.isLoadingApps)

        failApps()
        assertTrue(model.apps.state is LoadState.Failed)
        assertNull(model.apps.value)
        assertFalse(model.isLoadingApps)

        // Resuming the screen retries allApps.
        model.onResume()
        assertEquals(2, appAnswers.size)
        assertTrue(model.isLoadingApps)
        failApps()
        assertNull(model.apps.value)

        // Chart retry also retries failed allApps.
        model.retry()
        assertEquals(3, appAnswers.size)
        answerApps("a1")
        assertEquals("pkg.a1", model.apps.value?.get("a1")?.packageName)
        assertFalse(model.isLoadingApps)
    }

    @Test fun failedChartRetryRetriesBothRowsAndFailedApps() {
        model.load()
        failBoard()
        failApps()
        assertTrue(model.rows.state is LoadState.Failed)
        assertTrue(model.apps.state is LoadState.Failed)

        model.retry()
        assertEquals(2, boardAnswers.size)
        assertEquals(2, appAnswers.size)
        answerBoard("a1")
        answerApps("a1")
        assertTrue(model.rows.state is LoadState.Loaded)
        assertEquals("pkg.a1", model.apps.value?.get("a1")?.packageName)
    }

    @Test fun aPeriodThatFailsToLoadShowsTheErrorNotTheLastPeriodsApps() {
        model.load()
        answerBoard("a1"); answerApps("a1")

        model.select(Period.Month)
        failBoard()
        assertEquals(LoadState.Failed("offline: no network"), model.rows.state)
        assertFalse(model.isRefreshingRows)

        // Try again asks for the period that was chosen.
        model.retry()
        assertEquals(listOf(Period.Week, Period.Month, Period.Month), boardCalls)
        answerBoard("m1")
        assertEquals(Period.Month, model.loadedPeriod)
        assertEquals("m1", model.focused?.appId)
    }

    @Test fun afterAFailureThePeriodBeforeCanBeChosenAgain() {
        model.load()
        answerBoard("a1"); answerApps("a1")
        model.select(Period.Month); failBoard()
        model.select(Period.Week)
        assertEquals(listOf(Period.Week, Period.Month, Period.Week), boardCalls)
        answerBoard("a1")
        assertTrue(model.rows.state is LoadState.Loaded)
    }

    // ---- Likes: an answer only counts for the app it is about

    private fun rowOf(id: String) = model.rows.value!!.first { it.appId == id }
    private fun twoApps() { model.load(); answerBoard("a", "b"); answerApps("a", "b") }
    private fun answerLiked(index: Int, liked: Boolean?) = likedAnswers[index].second.complete(liked)
    private fun answerSave(index: Int, ok: Boolean = true) = saves[index].third.complete(ok)

    @Test fun aLateLikedAnswerDoesNotReachTheNextApp() {
        twoApps()
        model.focus(rowOf("b"))
        answerLiked(1, false)
        answerLiked(0, true) // about a, which has left the panel
        assertEquals("b", model.focused?.appId)
        assertFalse(model.liked)
    }

    @Test fun theLikedAnswerForTheAppInThePanelCounts() {
        twoApps()
        model.focus(rowOf("b"))
        answerLiked(1, true)
        answerLiked(0, false)
        assertTrue(model.liked)
    }

    @Test fun aLikeSavedAfterMovingOnChangesOnlyItsOwnApp() {
        twoApps()
        answerLiked(0, false)
        model.toggleLike()
        model.focus(rowOf("b")); answerLiked(1, false)
        answerSave(0)
        assertEquals("b", model.focused?.appId)
        assertFalse("b was never liked", model.liked)
        assertEquals(1, rowOf("a").likeCount); assertEquals(1L, rowOf("a").periodLikes)
        assertEquals(0, rowOf("b").likeCount)
        assertEquals(0, model.focused?.likeCount)
    }

    @Test fun anAnswerAskedBeforeTheLikeDoesNotUndoIt() {
        twoApps()
        model.toggleLike()
        answerSave(0)
        assertTrue(model.liked)
        answerLiked(0, false) // asked before the press
        assertTrue(model.liked)
        assertEquals(1, model.focused?.likeCount)
    }

    @Test fun pressingAgainWhileSavingCountsOnce() {
        twoApps()
        answerLiked(0, false)
        model.toggleLike(); model.toggleLike()
        assertEquals(1, saves.size)
        answerSave(0)
        assertEquals(1, rowOf("a").likeCount)
        model.toggleLike() // saved: the next press unlikes
        assertEquals("a" to true, saves[1].first to saves[1].second)
        answerSave(1)
        assertFalse(model.liked)
        assertEquals(0, rowOf("a").likeCount)
    }

    @Test fun aLikeThatFailsChangesNothingAndCanBeTriedAgain() {
        twoApps()
        answerLiked(0, false)
        model.toggleLike(); answerSave(0, ok = false)
        assertFalse(model.liked)
        assertEquals(0, rowOf("a").likeCount)
        model.toggleLike()
        assertEquals(2, saves.size)
    }

    @Test fun aLikeSavedAfterThePeriodChangedKeepsTheNewRows() {
        twoApps()
        answerLiked(0, false)
        model.toggleLike()
        model.select(Period.Month)
        boardAnswers.last().complete(listOf(row("a").copy(likeCount = 40, periodLikes = 7), row("b", 2)))
        answerSave(0)
        assertEquals(41, rowOf("a").likeCount); assertEquals(8L, rowOf("a").periodLikes)
        assertEquals(rowOf("a"), model.focused)
        assertTrue(model.liked)
    }
}
