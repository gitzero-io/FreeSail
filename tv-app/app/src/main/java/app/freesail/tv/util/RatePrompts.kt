package app.freesail.tv.util

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.freesail.tv.data.AppEvent
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.RatingLimitedException
import app.freesail.tv.data.ReviewLockedException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** A catalog app this TV has, and since when. */
data class RateCandidate(val app: AppSummary, val installedAt: Long)

/** The question on Home. [stars] is the rating saved or being saved; 0 before one is pressed. */
data class RateAsk(val app: AppSummary, val stars: Int = 0, val note: Note = Note.Ask) {
    enum class Note { Ask, Saving, Saved, Failed, SlowDown }
}

/**
 * "How is this app?" on Home (decision 0024): one app at a time, installed for at least a day and
 * not rated yet, the newest first. Each app is asked about once. After a rating the next question
 * waits a day, after "Not now" a week, and one nobody answers is given up after [DAYS_SHOWN] days.
 *
 * What was asked stays on this TV. All calls come from the main thread.
 */
class RatePrompts(
    private val scope: CoroutineScope,
    private val store: LockStore,
    /** Apps from the catalog that are on this TV, signed by their publisher. */
    private val candidates: suspend () -> List<RateCandidate>,
    /** This TV's rating of an app, or null. Throws when that can't be found out. */
    private val myStars: suspend (appId: String) -> Int?,
    /** Saves a rating and returns it. */
    private val save: suspend (appId: String, stars: Int, old: Int?) -> Int,
    private val count: (AppEvent, appId: String) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    var ask by mutableStateOf<RateAsk?>(null); private set

    private var looking: Job? = null
    private var saving: Job? = null

    /** Home is showing. Thanks from last time goes; the open question stays, or the next one comes when it's time. */
    fun refresh() {
        if (ask?.note == RateAsk.Note.Saved) ask = null
        if (looking?.isActive == true || saving?.isActive == true) return
        val open = current()
        if (open == null && clock() < (store.read(NEXT)?.toLongOrNull() ?: 0)) return
        look {
            val old = candidates().filter { clock() - it.installedAt >= DAY && it.app.id !in done() }.sortedByDescending { it.installedAt }
            val (first, rest) = old.partition { it.app.id == open?.id }
            if (open != null && first.isEmpty()) { store.write(mapOf(CURRENT to null)); ask = null } // removed from the TV
            firstUnrated((first + rest).take(LOOK_AT))?.let(::show)
        }
    }

    /** This TV just liked [appId]: if it has the app and hasn't rated it, now is the time to ask, whatever else is waiting. */
    fun liked(appId: String) {
        if (appId in done() || ask?.app?.id == appId || saving?.isActive == true) return
        looking?.cancel()
        look { firstUnrated(candidates().filter { it.app.id == appId })?.let(::show) }
    }

    fun rate(stars: Int) {
        val now = ask ?: return
        if (saving?.isActive == true || (now.stars == stars && now.note == RateAsk.Note.Saved)) return
        ask = now.copy(stars = stars, note = RateAsk.Note.Saving)
        saving = scope.launch {
            val old = now.stars.takeIf { it > 0 }
            ask = try {
                val saved = save(now.app.id, stars, old)
                if (old == null) { finish(now.app.id, wait = DAY); count(AppEvent.AskRated, now.app.id) }
                now.copy(stars = saved, note = RateAsk.Note.Saved)
            } catch (e: CancellationException) {
                throw e
            } catch (_: ReviewLockedException) {
                finish(now.app.id, wait = DAY) // a moderator hid its review: nothing to ask
                null
            } catch (e: Exception) {
                now.copy(note = if (e is RatingLimitedException) RateAsk.Note.SlowDown else RateAsk.Note.Failed)
            }
        }
    }

    fun later() {
        val now = ask ?: return
        if (saving?.isActive == true) return
        if (now.stars == 0) { finish(now.app.id, wait = 7 * DAY); count(AppEvent.AskLater, now.app.id) }
        ask = null
    }

    /** Rated on its own page or from a phone: no need to ask any more. */
    fun rated(appId: String) {
        if (saving?.isActive == true && ask?.app?.id == appId) return
        val open = ask?.app?.id == appId || current()?.id == appId
        finish(appId, wait = if (open) DAY else null)
        if (ask?.app?.id == appId) ask = null
    }

    private fun look(block: suspend () -> Unit) {
        looking = scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Offline: the next visit to Home tries again.
            }
        }
    }

    /** The first of [apps] this TV hasn't rated; the rated ones are never looked at again. */
    private suspend fun firstUnrated(apps: List<RateCandidate>): AppSummary? =
        apps.firstOrNull { c -> (myStars(c.app.id) == null).also { if (!it) finish(c.app.id, wait = null) } }?.app

    private fun show(app: AppSummary) {
        val today = clock() / DAY
        val open = current()?.takeIf { it.id == app.id }
        val days = (open?.days ?: 0) + if (open?.day == today) 0 else 1
        if (days > DAYS_SHOWN) { finish(app.id, wait = 7 * DAY); ask = null; return }
        store.write(mapOf(CURRENT to "${app.id}|$today|$days"))
        if (open?.day != today) count(AppEvent.Ask, app.id)
        if (ask?.app?.id != app.id) ask = RateAsk(app)
    }

    private class Current(val id: String, val day: Long, val days: Int)
    private fun current(): Current? = store.read(CURRENT)?.split('|')?.takeIf { it.size == 3 }?.let {
        Current(it[0], it[1].toLongOrNull() ?: 0, it[2].toIntOrNull() ?: 0)
    }

    private fun done(): Set<String> = store.read(DONE)?.split(',')?.toSet().orEmpty()

    /** Never asks about [appId] again. [wait]: how long until the next question; null leaves that alone. */
    private fun finish(appId: String, wait: Long?) = store.write(
        buildMap {
            put(DONE, (done() + appId).filter { it.isNotEmpty() }.joinToString(","))
            if (wait != null) put(NEXT, (clock() + wait).toString())
            if (current()?.id == appId) put(CURRENT, null)
        },
    )

    companion object {
        const val DAY = 86_400_000L
        const val DAYS_SHOWN = 3
        /** How many apps to look through for one that isn't rated, at most, per visit. */
        const val LOOK_AT = 8
        private const val DONE = "done"
        private const val NEXT = "next"
        private const val CURRENT = "current"
    }
}
