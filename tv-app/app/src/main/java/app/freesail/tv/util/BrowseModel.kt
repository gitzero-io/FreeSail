package app.freesail.tv.util

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.repo.SearchPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What Browse shows under its chips. */
sealed interface BrowseState {
    data object Loading : BrowseState
    data class Loaded(val apps: List<AppSummary>, val next: String?, val loadingMore: Boolean = false) : BrowseState
    data class Failed(val message: String) : BrowseState
}

/**
 * Browse: one category (or all apps) in one order, with filters, a page at a time (plan §3.11).
 *
 * Only the latest choice's answer is shown. A choice made in the last minute
 * comes from memory ([cached]); otherwise the skeleton shows, because another
 * category's apps under the new chip would be wrong.
 */
class BrowseModel(
    private val scope: CoroutineScope,
    private val describe: (Throwable) -> String,
    private val clock: () -> Long = System::currentTimeMillis,
    private val cached: (BrowseChoice) -> SearchPage? = { null },
    private val fetch: suspend (BrowseChoice, cursor: String?) -> SearchPage,
) {
    var choice by mutableStateOf(BrowseChoice())
        private set
    var state by mutableStateOf<BrowseState>(BrowseState.Loading)
        private set

    private var job: Job? = null
    private var more: Job? = null
    private var loadedAt = 0L

    /** Shows [choice]. Returns false when that's already showing. */
    fun select(choice: BrowseChoice): Boolean {
        if (choice == this.choice) return false
        this.choice = choice
        load()
        return true
    }

    /** Starts over with the first page. Also Try again. */
    fun load() {
        job?.cancel()
        more?.cancel()
        state = cached(choice)?.let { BrowseState.Loaded(it.apps, it.next) } ?: BrowseState.Loading
        fetchPages(atLeast = 1)
    }

    /** Back on the screen: refreshes a list older than a minute, or retries after a failure. */
    fun refreshIfStale() {
        when (val s = state) {
            is BrowseState.Failed -> load()
            is BrowseState.Loaded ->
                if (job?.isActive != true && more?.isActive != true && clock() - loadedAt >= Loader.STALE_AFTER_MS) fetchPages(s.apps.size)
            BrowseState.Loading -> {}
        }
    }

    /** Fetches the next page, if there is one and none is loading. */
    fun loadMore() {
        val s = state as? BrowseState.Loaded ?: return
        val cursor = s.next ?: return
        if (more?.isActive == true) return
        // A refresh would replace the list this page is about to extend; it runs again next time.
        job?.cancel()
        state = s.copy(loadingMore = true)
        more = scope.launch {
            try {
                val page = fetch(choice, cursor)
                state = BrowseState.Loaded(merge(s.apps, page.apps), page.next)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                state = s // keep what's shown; the next scroll to the end tries again
            }
        }
    }

    /**
     * Fetches from the top until [atLeast] apps are there, then shows them at once:
     * a refresh of a long list keeps its length, so the place in it isn't lost.
     */
    private fun fetchPages(atLeast: Int) {
        job = scope.launch {
            try {
                var page = fetch(choice, null)
                var apps = page.apps
                while (apps.size < atLeast) {
                    page = fetch(choice, page.next ?: break)
                    apps = merge(apps, page.apps)
                }
                state = BrowseState.Loaded(apps, page.next)
                loadedAt = clock()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (state !is BrowseState.Loaded) state = BrowseState.Failed(describe(e))
            }
        }
    }

    /** The grid needs unique ids; an app can move between pages (a like while browsing by popularity). */
    private fun merge(shown: List<AppSummary>, page: List<AppSummary>): List<AppSummary> {
        val seen = shown.mapTo(HashSet()) { it.id }
        return shown + page.filter { it.id !in seen }
    }
}
