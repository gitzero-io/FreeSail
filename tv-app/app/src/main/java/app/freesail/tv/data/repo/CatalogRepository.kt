package app.freesail.tv.data.repo

import app.freesail.tv.data.RatingCount
import app.freesail.tv.util.ReleaseNotes
import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.CodeHit
import app.freesail.tv.data.LeaderRow
import app.freesail.tv.data.Period
import app.freesail.tv.data.PosterBadge
import app.freesail.tv.data.Review
import app.freesail.tv.data.SearchHit
import app.freesail.tv.data.SourceInfo
import app.freesail.tv.data.Version
import app.freesail.tv.util.BrowseChoice
import app.freesail.tv.util.BrowseSort
import app.freesail.tv.util.SearchQuery
import app.freesail.tv.util.ratingAfter

/** The server's read API for the catalog (FreeSailApi; a fake in tests). */
interface CatalogSource {
    suspend fun leaderboard(period: Period, limit: Int = 50): List<LeaderRow>
    /** Ranked by likes, stars, reviews, reports and installs together (decision 0015). */
    suspend fun communityPicks(limit: Int): List<LeaderRow> = emptyList()
    /** The apps with the most reviews. */
    suspend fun ratedApps(limit: Int): List<AppSummary> = emptyList()
    suspend fun allApps(): List<AppSummary>
    suspend fun app(id: String): AppDetail?
    /** The live versions of a public app, newest first, each with its builds. */
    suspend fun versions(appId: String): List<Version> = emptyList()
    suspend fun appSource(appId: String): SourceInfo?
    suspend fun appBadge(appId: String): PosterBadge? = null
    suspend fun appDownloads(appId: String): Int? = null
    suspend fun adultApps(): List<AppSummary> = emptyList()
    suspend fun adultApp(id: String): AppDetail? = null
    /** Written reviews, newest first; [after] is the last one of the page before. */
    suspend fun reviews(appId: String, limit: Int, after: Review?): List<Review>
    /** How the ratings split over the stars. */
    suspend fun reviewBreakdown(appId: String): List<RatingCount> = emptyList()
    suspend fun releaseNotes(apkUrl: String): ReleaseNotes? = null
    /** Everything a number opens (decision 0025): almost always one app. */
    suspend fun lookupCodes(code: String): List<CodeHit>
    /** The apps of a shared list; empty when it is no longer shared. */
    suspend fun appList(id: String): List<String> = emptyList()
    /**
     * One page of search_apps; [cursor] is the last row's cursor of the page before.
     * [category], [sort] and [only] are the server's keys; null means all apps, by relevance.
     */
    suspend fun search(query: String, limit: Int, cursor: String?, category: String? = null, sort: String? = null, only: List<String> = emptyList()): List<SearchHit>
}

/** A page of search results; [next] is null on the last page. */
data class SearchPage(val apps: List<AppSummary>, val next: String?)

/** Home's data: the "Most liked" row (this week, or all time while the week is empty) and its top app. */
data class HomeFeed(val rows: List<LeaderRow>, val weekly: Boolean, val hero: AppDetail?)

/**
 * The catalog, read through one memory cache (plan §3.7, assessment C1).
 *
 * Values younger than [ttlMs] come from memory; older ones are fetched again.
 * The time limit matches Loader.STALE_AFTER_MS, so a screen coming back after a
 * minute still gets fresh data, while screens opened in between share one fetch
 * (My apps and Charts read the same app list; Browse and Search load pages).
 *
 * Reports, reviews, codes and the tracked source aren't cached: they change with the
 * person's own actions, or are looked up once.
 */
class CatalogRepository(
    private val api: CatalogSource,
    ttlMs: Long = TTL_MS,
    clock: () -> Long = System::currentTimeMillis,
) {
    private val boards = MemoryCache<Pair<Period, Int>, List<LeaderRow>>(ttlMs, clock)
    private val rated = MemoryCache<Unit, List<AppSummary>>(ttlMs, clock)
    private val picks = MemoryCache<Unit, List<LeaderRow>>(ttlMs, clock)
    private val apps = MemoryCache<Unit, List<AppSummary>>(ttlMs, clock)
    private val details = MemoryCache<String, AppDetail>(ttlMs, clock)
    private val home = MemoryCache<Unit, HomeFeed>(ttlMs, clock)
    private val notes = MemoryCache<String, List<ReleaseNotes>>(Long.MAX_VALUE, clock)
    private val searches = MemoryCache<PageKey, SearchPage>(ttlMs, clock)

    suspend fun leaderboard(period: Period, limit: Int = 50): List<LeaderRow> =
        boards.get(period to limit) { api.leaderboard(period, limit) }
    fun cachedLeaderboard(period: Period, limit: Int = 50): List<LeaderRow>? = boards.peek(period to limit)

    /** The most reviewed apps, not in order of rating (see topRated). */
    suspend fun ratedApps(): List<AppSummary> = rated.get(Unit) { api.ratedApps(RATED) }
    fun cachedRatedApps(): List<AppSummary>? = rated.peek(Unit)

    suspend fun communityPicks(): List<LeaderRow> = picks.get(Unit) { api.communityPicks(PICKS) }
    fun cachedCommunityPicks(): List<LeaderRow>? = picks.peek(Unit)

    /** Every app the server shows to this TV (RLS already hides 18+ and non-live). */
    suspend fun allApps(): List<AppSummary> = apps.get(Unit) { api.allApps() }
    fun cachedApps(): List<AppSummary>? = apps.peek(Unit)

    /** One app, or null if it's gone (removed, hidden, or never existed). Gone isn't cached. */
    suspend fun app(id: String): AppDetail? = try {
        details.get(id) { api.app(id) ?: throw Gone() }
    } catch (_: Gone) {
        null
    }
    fun cachedApp(id: String): AppDetail? = details.peek(id)

    /** Early on the week may be empty: Home falls back to all-time (SPEC §4.4 note). */
    suspend fun homeFeed(): HomeFeed = home.get(Unit) {
        val week = leaderboard(Period.Week, HOME_ROWS)
        val rows = week.ifEmpty { leaderboard(Period.All, HOME_ROWS) }
        HomeFeed(rows, week.isNotEmpty(), rows.firstOrNull()?.let { app(it.appId) })
    }
    fun cachedHomeFeed(): HomeFeed? = home.peek(Unit)

    suspend fun versions(appId: String): List<Version> = api.versions(appId)
    suspend fun appSource(appId: String): SourceInfo? = api.appSource(appId)
    suspend fun appBadge(appId: String): PosterBadge? = api.appBadge(appId)
    suspend fun appDownloads(appId: String): Int? = api.appDownloads(appId)

    /** The 18+ apps. Their pages are never cached: nothing of them stays in memory once locked. */
    suspend fun adultApps(): List<AppSummary> = api.adultApps()
    suspend fun adultApp(id: String): AppDetail? = api.adultApp(id)
    suspend fun reviews(appId: String, after: Review? = null): List<Review> = api.reviews(appId, REVIEW_PAGE, after)
    suspend fun reviewBreakdown(appId: String): List<RatingCount> = api.reviewBreakdown(appId)

    /** Kept until the app closes: a release's notes hardly change, and GitHub limits how often we may ask. */
    suspend fun releaseNotes(apkUrl: String): ReleaseNotes? = notes.get(apkUrl) { listOfNotNull(api.releaseNotes(apkUrl)) }.firstOrNull()
    suspend fun lookupCodes(code: String): List<CodeHit> = api.lookupCodes(code)
    /** The apps of a shared list, by name, as far as this TV's catalog has them. */
    suspend fun appList(id: String): List<AppSummary> {
        val ids = api.appList(id)
        val byId = (if (ids.isEmpty()) emptyList() else allApps()).associateBy { it.id }
        return ids.mapNotNull(byId::get)
    }

    /** A like or unlike went through: every cached copy of the app's count moves by [change]. */
    fun likeChanged(appId: String, change: Int) {
        details.update(appId) { it.copy(likeCount = it.likeCount + change) }
        rated.updateAll { list -> list.map { if (it.id == appId) it.copy(likeCount = it.likeCount + change) else it } }
        apps.updateAll { list -> list.map { if (it.id == appId) it.copy(likeCount = it.likeCount + change) else it } }
        boards.updateAll { list ->
            list.map { if (it.appId == appId) it.copy(likeCount = it.likeCount + change, periodLikes = it.periodLikes + change) else it }
        }
        picks.updateAll { list -> list.map { if (it.appId == appId) it.copy(likeCount = it.likeCount + change) else it } }
        home.update(Unit) { f -> f.copy(hero = f.hero?.let { if (it.id == appId) it.copy(likeCount = it.likeCount + change) else it }) }
        searches.updateAll { p -> p.copy(apps = p.apps.map { if (it.id == appId) it.copy(likeCount = it.likeCount + change) else it }) }
    }

    /** This TV's rating went from [old] to [new] stars (null: none): every cached copy of the app's average follows. */
    fun ratingChanged(appId: String, old: Int?, new: Int?) {
        fun AppDetail.rated() = if (id != appId) this else ratingAfter(ratingAvg, ratingCount, old, new).let { copy(ratingAvg = it.avg, ratingCount = it.count) }
        fun AppSummary.rated() = if (id != appId) this else ratingAfter(ratingAvg, ratingCount, old, new).let { copy(ratingAvg = it.avg, ratingCount = it.count) }
        fun LeaderRow.rated() = if (this.appId != appId) this else ratingAfter(ratingAvg, ratingCount, old, new).let { copy(ratingAvg = it.avg, ratingCount = it.count) }
        details.update(appId) { it.rated() }
        rated.updateAll { list -> list.map { it.rated() } }
        apps.updateAll { list -> list.map { it.rated() } }
        boards.updateAll { list -> list.map { it.rated() } }
        picks.updateAll { list -> list.map { it.rated() } }
        home.update(Unit) { f -> f.copy(rows = f.rows.map { it.rated() }, hero = f.hero?.rated()) }
        searches.updateAll { p -> p.copy(apps = p.apps.map { it.rated() }) }
    }

    /**
     * A page of search results (search_apps). Typing back to an earlier query
     * within a minute comes from memory. Queries that differ only in case or
     * spacing share one entry.
     */
    suspend fun search(query: String, cursor: String? = null): SearchPage {
        val q = SearchQuery.normalize(query)
        return searches.get(PageKey(SearchQuery.key(q), cursor)) { toPage(api.search(q, SEARCH_PAGE, cursor)) }
    }

    /** A page of Browse: search_apps without a query, in one category or all. */
    suspend fun browse(choice: BrowseChoice, cursor: String? = null): SearchPage =
        searches.get(PageKey("", cursor, choice)) { toPage(api.search("", SEARCH_PAGE, cursor, choice.categoryKey, choice.sort.key, choice.filterKeys)) }
    /** The newest apps, newest first: the same page as Browse in the order "New". */
    suspend fun recentApps(): List<AppSummary> = browse(NEWEST).apps
    fun cachedRecentApps(): List<AppSummary>? = cachedBrowse(NEWEST)?.apps
    fun cachedBrowse(choice: BrowseChoice): SearchPage? = searches.peek(PageKey("", null, choice))

    private fun toPage(rows: List<SearchHit>) =
        SearchPage(rows.map(SearchHit::toSummary), rows.lastOrNull()?.cursor?.takeIf { rows.size == SEARCH_PAGE && it.isNotEmpty() })

    private data class PageKey(val query: String, val cursor: String?, val choice: BrowseChoice? = null)

    private class Gone : Exception()

    companion object {
        /** Same as Loader.STALE_AFTER_MS. */
        const val TTL_MS = 60_000L
        const val HOME_ROWS = 6
        /** How many apps Top rated is chosen from. */
        const val RATED = 100
        /** Enough to fill the row after those already in "Most liked" are left out. */
        const val PICKS = 20
        /** Results per page: five rows of six tiles. */
        const val SEARCH_PAGE = 30
        const val REVIEW_PAGE = 20
        private val NEWEST = BrowseChoice(sort = BrowseSort.New)
    }
}
