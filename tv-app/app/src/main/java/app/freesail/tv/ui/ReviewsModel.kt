package app.freesail.tv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.freesail.tv.R
import app.freesail.tv.data.MyReview
import app.freesail.tv.data.RatingLimitedException
import app.freesail.tv.data.Review
import app.freesail.tv.data.ReviewReportReason
import app.freesail.tv.data.repo.AccountRepository
import app.freesail.tv.data.repo.CatalogRepository
import app.freesail.tv.util.Loader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What the line under the stars says. */
enum class RatingNote(val text: Int, val isProblem: Boolean = false) {
    Hint(R.string.rate_hint), Saving(R.string.rating_saving), Saved(R.string.rating_saved),
    NotInstalled(R.string.install_to_rate, true), Failed(R.string.save_failed, true), SlowDown(R.string.rating_slow_down, true),
}

/**
 * One app's written reviews, and this TV's own rating of it. [onRated] hears about
 * every change of the rating (null: none), so the page's average moves with it.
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
    var note by mutableStateOf(RatingNote.Hint); private set
    /** The stars pressed but not saved yet. */
    private var wanted by mutableStateOf<Int?>(null)
    val stars: Int get() = wanted ?: mine?.stars ?: 0

    private var atEnd = false
    private var paging: Job? = null
    private var saving: Job? = null

    fun load() {
        list.load()
        scope.launch {
            val r = attempt { account.myReview(appId()) }
            if (r.isSuccess && saving?.isActive != true) mine = r.getOrNull()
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

    /** Shows the stars at once. Pressing others while saving saves the last ones pressed. */
    fun rate(stars: Int, installed: Boolean) {
        if (!installed && mine == null) { note = RatingNote.NotInstalled; return }
        if (stars == this.stars) return
        wanted = stars
        if (saving?.isActive == true) return
        note = RatingNote.Saving
        saving = scope.launch {
            while (true) {
                val target = wanted ?: break
                val old = mine?.stars
                val r = attempt { account.rate(appId(), target, old) }
                val saved = r.getOrNull()
                if (saved == null) {
                    wanted = null // back to the saved rating
                    note = if (r.exceptionOrNull() is RatingLimitedException) RatingNote.SlowDown else RatingNote.Failed
                    break
                }
                mine = saved
                onRated(old, saved.stars)
                if (wanted == target) { wanted = null; note = RatingNote.Saved }
            }
            if (mine?.body != null) list.refresh() // the review in the list shows the new stars
        }
    }

    fun delete() {
        val old = mine ?: return
        if (saving?.isActive == true) return
        saving = scope.launch {
            attempt { account.deleteReview(appId(), old.stars) }
                .onSuccess {
                    mine = null
                    note = RatingNote.Hint
                    onRated(old.stars, null)
                    list.update { l -> l.filter { it.id != old.id } }
                }
                .onFailure { note = RatingNote.Failed }
        }
    }

    /** The phone saved the text, or removed it. */
    fun textSaved(text: String?) {
        mine = mine?.copy(body = text)
        list.refresh()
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
