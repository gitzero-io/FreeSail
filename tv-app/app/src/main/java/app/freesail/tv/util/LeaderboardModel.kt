package app.freesail.tv.util

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.LeaderRow
import app.freesail.tv.data.Period
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * State and loading logic for Charts ([app.freesail.tv.ui.LeaderboardScreen]):
 * - Focus-driven period changes update [period] immediately so the pill indicator glides,
 *   while debouncing the network fetch by [debounceMs] so traversing tabs issues one fetch.
 * - Explicit clicks apply immediately without waiting for the debounce timer.
 * - Period switches retain the previous rows and [focused] panel on screen until new rows
 *   arrive, tracking [loadedPeriod] separately from [period].
 * - Catalog metadata (`allApps`) runs through its own [Loader] so failures retry cleanly
 *   on resume, chart retry, or period switch instead of silently breaking install state.
 */
class LeaderboardModel(
    private val scope: CoroutineScope,
    describe: (Throwable) -> String,
    clock: () -> Long = System::currentTimeMillis,
    private val debounceMs: Long = PERIOD_DEBOUNCE_MS,
    private val wait: suspend (Long) -> Unit = ::delay,
    private val cachedLeaderboard: (Period) -> List<LeaderRow>? = { null },
    private val fetchLeaderboard: suspend (Period) -> List<LeaderRow>,
    private val cachedApps: () -> List<AppSummary>? = { null },
    private val fetchApps: suspend () -> List<AppSummary>,
    private val fetchIsLiked: suspend (String) -> Boolean? = { false },
    private val toggleLikeRemote: suspend (String, Boolean) -> Boolean = { _, _ -> false },
) {
    /** Period highlighted in the tab bar (updates immediately on focus so the pill glides). */
    var period by mutableStateOf(Period.Week); private set

    /** Period that the currently displayed [rows] belong to. */
    var loadedPeriod by mutableStateOf(Period.Week); private set

    /** Period currently requested for [rows] fetching. */
    private var requestedPeriod: Period = Period.Week

    var focused by mutableStateOf<LeaderRow?>(null); private set
    var liked by mutableStateOf(false); private set

    private var debounceJob: Job? = null
    private var likeStateJob: Job? = null

    /** The chart for [requestedPeriod]; a refresh keeps the focused app's panel if it's still listed. */
    val rows = Loader(
        scope = scope,
        describe = describe,
        clock = clock,
        cached = {
            val target = requestedPeriod
            cachedLeaderboard(target)?.also {
                loadedPeriod = target
                keepFocus(it)
            }
        },
    ) {
        val target = requestedPeriod
        fetchLeaderboard(target).also {
            loadedPeriod = target
            keepFocus(it)
        }
    }

    /** Package and version of each app, to show Install, Update or Open. */
    val apps = Loader(
        scope = scope,
        describe = describe,
        clock = clock,
        cached = { cachedApps()?.associateBy { it.id } },
    ) {
        fetchApps().associateBy { it.id }
    }

    /** True while switching or refreshing periods with existing chart rows still on screen. */
    val isRefreshingRows: Boolean
        get() = rows.state is LoadState.Loaded && rows.isFetching

    /** True while catalog metadata is being fetched so LeaderPanel can show a checking state. */
    val isLoadingApps: Boolean
        get() = apps.state is LoadState.Loading || apps.isFetching

    fun load() {
        rows.load()
        apps.load()
    }

    /** Keeps the focused app's panel if it's still listed; otherwise the first app. */
    private fun keepFocus(list: List<LeaderRow>) {
        val keep = list.firstOrNull { it.appId == focused?.appId }
        if (keep != null) focused = keep else { focused = null; focus(list.firstOrNull()) }
    }

    fun select(p: Period, immediate: Boolean = true) {
        if (!immediate && p == period && debounceJob?.isActive == true) return
        period = p
        debounceJob?.cancel()
        debounceJob = null
        if (p == loadedPeriod && rows.state is LoadState.Loaded && !rows.isFetching) return
        if (immediate) {
            startPeriodLoad(p)
        } else {
            debounceJob = scope.launch {
                wait(debounceMs)
                startPeriodLoad(p)
            }
        }
    }

    private fun startPeriodLoad(p: Period) {
        requestedPeriod = p
        rows.reload(keepContent = true)
        if (apps.state is LoadState.Failed) apps.retry()
    }

    fun retry() {
        requestedPeriod = period
        rows.retry()
        apps.refreshIfStale()
    }

    fun onResume() {
        apps.refreshIfStale()
    }

    fun focus(row: LeaderRow?) {
        if (row == null || row.appId == focused?.appId) return
        focused = row
        liked = false
        likeStateJob?.cancel()
        likeStateJob = scope.launch {
            val isLiked = fetchIsLiked(row.appId) ?: false
            if (focused?.appId == row.appId) liked = isLiked
        }
    }

    fun toggleLike() {
        val f = focused ?: return
        val wasLiked = liked
        scope.launch {
            if (toggleLikeRemote(f.appId, wasLiked)) {
                val nowLiked = !wasLiked
                val d = if (nowLiked) 1 else -1
                val updated = f.copy(likeCount = f.likeCount + d, periodLikes = f.periodLikes + d)
                if (focused?.appId == f.appId) {
                    liked = nowLiked
                    focused = updated
                }
                rows.update { list -> list.map { if (it.appId == f.appId) updated else it } }
            }
        }
    }

    companion object {
        const val PERIOD_DEBOUNCE_MS = 280L
    }
}
