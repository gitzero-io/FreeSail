package app.freesail.tv.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.Bottle
import app.freesail.tv.install.InstalledInfo
import app.freesail.tv.install.InstallState
import app.freesail.tv.install.installState
import app.freesail.tv.util.LockStore
import app.freesail.tv.util.isoMillis
import app.freesail.tv.util.t
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

// Maiden Voyage, Message in a Bottle and the news at the start (decision 0033).

private const val MAIDEN_DAYS = 7L

internal fun millisOf(iso: String?): Long? = iso?.let(::isoMillis)

/** A month of a year; [month] is 1 to 12. Not java.time: Android 7 doesn't have it. */
data class Month(val year: Int, val month: Int) {
    fun before() = if (month == 1) Month(year - 1, 12) else Month(year, month - 1)
    override fun toString() = "$year-${month.toString().padStart(2, '0')}"
    /** "December", in the app's language. */
    fun name(locale: Locale): String = SimpleDateFormat("LLLL", locale)
        .format(Calendar.getInstance().apply { clear(); set(year, month - 1, 1) }.time).replaceFirstChar { it.titlecase(locale) }

    companion object {
        fun of(millis: Long, zone: TimeZone = TimeZone.getDefault()) =
            Calendar.getInstance(zone).apply { time = Date(millis) }.let { Month(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1) }
        fun now() = of(System.currentTimeMillis())
    }
}

/** An app's first week on FreeSail. */
internal fun isMaiden(listedAt: String?, adult: Boolean = false, now: Long = System.currentTimeMillis()): Boolean =
    !adult && millisOf(listedAt)?.let { it > now - MAIDEN_DAYS * 86_400_000 } == true

/** While a rating would be one of the first three, which can earn miles (private.award_miles). */
internal fun canBeFirstAboard(d: AppDetail, now: Long = System.currentTimeMillis()): Boolean = isMaiden(d.listedAt, d.isAdult, now) && d.ratingCount < 3

/** For cards from search results, which don't say when an app went live: the whole list does, once it's loaded. */
@Composable
internal fun rememberMaiden(id: String): Boolean {
    val apps = Services.catalog.cachedApps()
    return remember(id, apps) { apps?.firstOrNull { it.id == id }?.let { isMaiden(it.listedAt, it.isAdult) } == true }
}

/** The newest note this TV hasn't announced yet, for an app that is on it from the same publisher. */
internal fun nextBottle(all: List<Bottle>, certs: Map<String, String>, onTv: Map<String, InstalledInfo>, store: LockStore): Bottle? {
    val seen = store.read("seen")?.toLongOrNull() ?: 0
    val mine = all.filter { b ->
        val cert = certs[b.packageName]
        b.id > seen && cert != null && installState(onTv[b.packageName], 0, cert) == InstallState.UpToDate
    }
    // The oldest first, so that none is skipped: the others come at the next starts.
    return mine.minByOrNull { it.id }?.also { store.write(mapOf("seen" to it.id.toString())) }
}

private suspend fun <T> orNull(block: suspend () -> T): T? = try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

/** One line of news for this start, or null. What isn't shown isn't marked as seen, so it comes next time. */
internal suspend fun startNews(context: Context): String? {
    orNull { Services.api.myMiles() }?.let { m -> milesNews(m, PrefsLockStore(context, "miles"))?.let { return it } }
    val onTv = withTimeoutOrNull(20_000) { snapshotFlow { Services.installed.index }.filterNotNull().first() } ?: return null
    val apps = orNull { Services.catalog.allApps() } ?: return null
    orNull { Services.api.bottles() }?.let { all ->
        nextBottle(all, apps.associate { it.packageName to it.certSha256 }, onTv, PrefsLockStore(context, "bottles"))
            ?.let { return t(R.string.bottle_news, it.app) }
    }
    val last = Month.now().before()
    return if (logIsNews(last, PrefsLockStore(context, "log")) { orNull { loadLog(last) }?.isEmpty == false }) t(R.string.log_news, monthName(last)) else null
}
