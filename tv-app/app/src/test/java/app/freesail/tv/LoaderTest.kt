package app.freesail.tv

import app.freesail.tv.util.LoadState
import app.freesail.tv.util.Loader
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

/** Loading, error, retry and refresh (roadmap PR 10). */
class LoaderTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private var now = 0L
    /** Each fetch waits on its own answer, completed by the test. */
    private val answers = mutableListOf<CompletableDeferred<String>>()

    private val loader = Loader(scope, { "offline: ${it.message}" }, clock = { now }) {
        CompletableDeferred<String>().also { answers += it }.await()
    }

    private fun answer(value: String) = answers.last().complete(value)
    private fun fail() = answers.last().completeExceptionally(IOException("no network"))

    @Test fun skeletonThenData() {
        assertEquals(LoadState.Loading, loader.state)
        loader.load()
        assertEquals(LoadState.Loading, loader.state)
        answer("apps")
        assertEquals(LoadState.Loaded("apps"), loader.state)
        assertEquals("apps", loader.value)
    }

    @Test fun failureThenTryAgain() {
        loader.load(); fail()
        assertEquals(LoadState.Failed("offline: no network"), loader.state)
        assertNull(loader.value)
        loader.retry()
        assertEquals(LoadState.Loading, loader.state) // the skeleton again, not the error
        answer("apps")
        assertEquals(LoadState.Loaded("apps"), loader.state)
    }

    @Test fun oneFetchAtATime() {
        loader.load(); loader.load(); loader.retry()
        assertEquals(1, answers.size)
    }

    @Test fun aRefreshKeepsTheDataShownAndNeverReplacesItWithAnError() {
        loader.load(); answer("old")
        loader.refresh()
        assertEquals(LoadState.Loaded("old"), loader.state) // still shown while refreshing
        fail()
        assertEquals(LoadState.Loaded("old"), loader.state)
        loader.refresh(); answer("new")
        assertEquals(LoadState.Loaded("new"), loader.state)
    }

    @Test fun backOnTheScreen() {
        loader.load(); answer("v1")
        now = Loader.STALE_AFTER_MS - 1
        loader.refreshIfStale()
        assertEquals(1, answers.size) // still fresh
        now = Loader.STALE_AFTER_MS
        loader.refreshIfStale()
        assertEquals(2, answers.size)
        answer("v2")
        assertEquals(LoadState.Loaded("v2"), loader.state)
    }

    @Test fun anotherQuestionKeepsTheOldDataUntilItsAnswer() {
        loader.load(); answer("week")
        loader.reload(keepContent = true)
        assertEquals(LoadState.Loaded("week"), loader.state)
        answer("month")
        assertEquals(LoadState.Loaded("month"), loader.state)
    }

    @Test fun anotherQuestionsFailureReplacesTheOldData() {
        loader.load(); answer("week")
        loader.reload(keepContent = true); fail()
        assertEquals(LoadState.Failed("offline: no network"), loader.state)
        loader.retry()
        assertEquals(LoadState.Loading, loader.state)
        answer("month")
        loader.refresh(); fail()
        assertEquals(LoadState.Loaded("month"), loader.state) // a plain refresh again
    }

    @Test fun onlyTheLastQuestionIsAnswered() {
        loader.load(); answer("week")
        loader.reload(keepContent = true)
        val month = answers.last()
        loader.reload(keepContent = true)
        month.complete("month")
        assertEquals(LoadState.Loaded("week"), loader.state)
        answer("all")
        assertEquals(LoadState.Loaded("all"), loader.state)
        assertEquals(3, answers.size)
    }

    @Test fun reloadWithoutKeepingStartsFromTheSkeleton() {
        loader.load(); answer("week")
        loader.reload()
        assertEquals(LoadState.Loading, loader.state)
    }

    @Test fun backOnTheScreenAfterAFailureTriesAgain() {
        loader.load(); fail()
        loader.refreshIfStale()
        assertEquals(LoadState.Loading, loader.state)
        answer("apps")
        assertEquals(LoadState.Loaded("apps"), loader.state)
    }

    @Test fun backOnTheScreenWhileLoadingDoesNothing() {
        loader.refreshIfStale() // not started yet: the screen starts it
        assertEquals(0, answers.size)
        loader.load()
        loader.refreshIfStale()
        assertEquals(1, answers.size)
    }

    @Test fun reloadDropsWhatIsShownAndTheOldFetch() {
        loader.load(); answer("week")
        loader.refresh() // a slow refresh of the old choice
        val old = answers.last()
        loader.reload()  // a different period was chosen
        assertEquals(LoadState.Loading, loader.state)
        old.complete("stale week")
        assertEquals(LoadState.Loading, loader.state) // the cancelled fetch can't land
        answer("month")
        assertEquals(LoadState.Loaded("month"), loader.state)
    }

    @Test fun updateChangesOnlyLoadedData() {
        loader.update { "$it!" }
        assertEquals(LoadState.Loading, loader.state)
        loader.load(); answer("likes 1")
        loader.update { "likes 2" }
        assertEquals("likes 2", loader.value)
    }

    @Test fun reloadKeepingContentRetainsDataAndTracksFetching() {
        loader.load()
        org.junit.Assert.assertTrue(loader.isFetching)
        answer("week")
        org.junit.Assert.assertFalse(loader.isFetching)

        loader.reload(keepContent = true)
        assertEquals(LoadState.Loaded("week"), loader.state) // stays visible, no skeleton flash
        org.junit.Assert.assertTrue(loader.isFetching)

        val cancelled = answers.last()
        loader.reload(keepContent = true)
        assertEquals(LoadState.Loaded("week"), loader.state)
        org.junit.Assert.assertTrue(loader.isFetching)
        cancelled.complete("stale")
        assertEquals(LoadState.Loaded("week"), loader.state)
        org.junit.Assert.assertTrue(loader.isFetching)

        answer("rising")
        assertEquals(LoadState.Loaded("rising"), loader.state)
        org.junit.Assert.assertFalse(loader.isFetching)
    }

    @Test fun somethingThatIsGoneIsNotAnUnreachableServer() {
        val gone = Loader<String>(CoroutineScope(Dispatchers.Unconfined), { "m" }) { throw app.freesail.tv.util.GoneException() }
        gone.load()
        assertEquals(LoadState.Failed("m", gone = true), gone.state)
        val offline = Loader<String>(CoroutineScope(Dispatchers.Unconfined), { "m" }) { throw java.io.IOException() }
        offline.load()
        assertEquals(LoadState.Failed("m", gone = false), offline.state)
    }
}
