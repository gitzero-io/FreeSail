package app.freesail.tv.ui

import app.freesail.tv.util.breakdownAfter
import app.freesail.tv.data.RatingCount
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.freesail.tv.R
import app.freesail.tv.data.MyReview
import app.freesail.tv.data.RatingLimitedException
import app.freesail.tv.data.Review
import app.freesail.tv.data.ReviewLockedException
import app.freesail.tv.data.ReviewReportReason
import app.freesail.tv.data.repo.AccountRepository
import app.freesail.tv.data.repo.CatalogRepository
import app.freesail.tv.util.Loader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What the line under this TV's stars says. */
enum class ReviewNote(val text: Int, val isProblem: Boolean = false) {
    Hint(R.string.rate_hint), Saving(R.string.rating_saving), Saved(R.string.rating_saved), NotInstalled(R.string.install_to_rate, true),
    Hidden(R.string.review_hidden, true), Failed(R.string.save_failed, true), SlowDown(R.string.rating_slow_down, true),
}

/**
 * One app's written reviews, and this TV's own review of it. [onRated] hears about
 * every change of its stars (null: none), so the page's average moves with it.
 */
class ReviewsModel(
    private val scope: CoroutineScope,
    private val appId: () -> String,
    private val catalog: CatalogRepository,
    private val account: AccountRepository,
    private val onRated: (old: Int?, new: Int?) -> Unit,
) {
    val id: String get() = appId()
    /** The reviews shown so far; [more] adds the next page. */
    val list = Loader<List<Review>>(scope, { "" }) {
        catalog.reviews(appId()).also { atEnd = it.size < CatalogRepository.REVIEW_PAGE }
    }
    var mine by mutableStateOf<MyReview?>(null); private set
    var note by mutableStateOf(ReviewNote.Hint); private set

    /** The stars pressed but not saved yet. */
    private var wanted by mutableStateOf<Int?>(null)
    val stars: Int get() = wanted ?: mine?.stars ?: 0

    /** How the ratings split over the stars; empty until known. */
    var breakdown by mutableStateOf<List<RatingCount>>(emptyList()); private set

    private fun rated(old: Int?, new: Int?) {
        onRated(old, new)
        if (breakdown.isNotEmpty() || old == null) breakdown = breakdownAfter(breakdown, old, new)
    }

    private var atEnd = false
    private var paging: Job? = null
    /** Rating or deleting. */
    private var saving: Job? = null

    fun load() {
        list.load()
        // Servers without review_breakdown yet: the page goes without the bars.
        scope.launch { attempt { catalog.reviewBreakdown(appId()) }.onSuccess { breakdown = it } }
        scope.launch {
            val r = attempt { account.myReview(appId()) }
            if (r.isSuccess && saving?.isActive != true) {
                mine = r.getOrNull()
                if (mine?.hidden == true) note = ReviewNote.Hidden
            }
        }
    }

    /** The end of the list is near: fetches the next page. A failure is quiet; scrolling on tries again. */
    fun more() {
        val last = list.value?.lastOrNull() ?: return
        if (atEnd || list.isFetching || paging?.isActive == true) return
        paging = scope.launch {
            val next = attempt { catalog.reviews(appId(), last) }.getOrNull() ?: return@launch
            list.update { shown ->
                // The list was fetched again meanwhile: this page may not follow it.
                if (shown.lastOrNull()?.id != last.id) return@update shown
                atEnd = next.size < CatalogRepository.REVIEW_PAGE
                shown + next.filter { n -> shown.none { it.id == n.id } }
            }
        }
    }

    /** From the remote. Shows the stars at once. Pressing others while saving saves the last ones pressed. */
    fun rate(stars: Int, installed: Boolean) {
        if (!mayWrite(installed)) return
        if (stars == this.stars) return
        wanted = stars
        note = ReviewNote.Saving
        if (saving?.isActive == true) return
        saving = scope.launch {
            while (true) {
                val target = wanted ?: break
                val old = mine?.stars
                val r = attempt { account.rate(appId(), target, old) }
                val saved = r.getOrNull()
                if (saved == null) {
                    wanted = null // back to the saved rating
                    note = when (r.exceptionOrNull()) {
                        is RatingLimitedException -> ReviewNote.SlowDown
                        is ReviewLockedException -> ReviewNote.Hidden
                        else -> ReviewNote.Failed
                    }
                    break
                }
                mine = saved
                rated(old, saved.stars)
                if (wanted == target) { wanted = null; note = ReviewNote.Saved }
            }
            if (mine?.body != null) list.refresh() // the review in the list shows the new stars
        }
    }

    /** Whether this TV may rate or show the phone's code; if not, [note] says why. An app already reviewed can be uninstalled since. */
    fun mayWrite(installed: Boolean): Boolean {
        note = when {
            mine?.hidden == true -> ReviewNote.Hidden
            !installed && mine == null -> ReviewNote.NotInstalled
            else -> ReviewNote.Hint
        }
        return note == ReviewNote.Hint
    }

    /** The phone saved the review. */
    fun saved(new: MyReview) {
        val old = mine?.stars
        mine = new
        account.reviewed(id, old, new.stars)
        rated(old, new.stars)
        list.refresh()
    }

    fun delete() {
        val old = mine ?: return
        if (saving?.isActive == true) return
        saving = scope.launch {
            attempt { account.deleteReview(appId(), old.stars) }
                .onSuccess {
                    mine = null
                    note = ReviewNote.Hint
                    rated(old.stars, null)
                    list.update { l -> l.filter { it.id != old.id } }
                }
                .onFailure { note = ReviewNote.Failed }
        }
    }

    suspend fun report(id: String, reason: ReviewReportReason): Boolean = attempt { account.reportReview(id, reason) }.isSuccess

    private suspend fun <T> attempt(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
