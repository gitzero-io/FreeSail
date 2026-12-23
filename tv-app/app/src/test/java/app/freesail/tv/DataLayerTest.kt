package app.freesail.tv

import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.CodeHit
import app.freesail.tv.data.LeaderRow
import app.freesail.tv.data.LikeLimitedException
import app.freesail.tv.data.MyReport
import app.freesail.tv.data.MyReview
import app.freesail.tv.data.Period
import app.freesail.tv.data.Report
import app.freesail.tv.data.SourceInfo
import app.freesail.tv.data.repo.AccountRepository
import app.freesail.tv.data.repo.AccountSource
import app.freesail.tv.data.repo.CatalogRepository
import app.freesail.tv.data.repo.CatalogSource
import app.freesail.tv.data.repo.MemoryCache
import app.freesail.tv.install.InstalledApps
import app.freesail.tv.install.InstalledInfo
import app.freesail.tv.util.LoadState
import app.freesail.tv.util.Loader
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

/** Repositories, cache and installed-app index (roadmap PR 15). */
class DataLayerTest {
    private var now = 0L

    // ------------------------------------------------------------ MemoryCache

    @Test fun freshValuesComeFromMemoryStaleOnesAreFetchedAgain() = runBlocking {
        val cache = MemoryCache<String, Int>(ttlMs = 60_000, clock = { now })
        var calls = 0
        assertEquals(1, cache.get("k") { ++calls })
        now = 59_999
        assertEquals(1, cache.get("k") { ++calls })
        assertEquals(1, calls)
        now = 60_000
        assertEquals(2, cache.get("k") { ++calls })
    }

    @Test fun callersAskingAtOnceShareOneFetch() = runBlocking {
        val cache = MemoryCache<String, String>(60_000, { now })
        val gate = CompletableDeferred<String>()
        var calls = 0
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val a = scope.async { cache.get("k") { calls++; gate.await() } }
        val b = scope.async { cache.get("k") { calls++; gate.await() } }
        gate.complete("apps")
        assertEquals("apps", a.await()); assertEquals("apps", b.await())
        assertEquals(1, calls)
    }

    @Test fun aFailedFetchKeepsTheOldValueAndThrows() = runBlocking {
        val cache = MemoryCache<String, String>(60_000, { now })
        cache.get("k") { "old" }
        now = 120_000
        try { cache.get("k") { throw IOException("offline") }; fail() } catch (_: IOException) {}
        assertEquals("old", cache.peek("k")) // still there for the screen to show
        assertEquals("new", cache.get("k") { "new" })
    }

    @Test fun aWaiterFetchesItselfWhenTheFetchingCallerGoesAway() = runBlocking {
        val cache = MemoryCache<String, String>(60_000, { now })
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val never = CompletableDeferred<String>()
        val first = scope.launch { cache.get("k") { never.await() } }
        val second = scope.async { cache.get("k") { "fetched by the second" } }
        first.cancel() // e.g. the app page that started it was closed
        assertEquals("fetched by the second", second.await())
    }

    @Test fun updatesKeepTheAge() = runBlocking {
        val cache = MemoryCache<String, Int>(60_000, { now })
        cache.get("k") { 1 }
        now = 30_000
        cache.update("k") { it + 10 }
        cache.updateAll { it * 2 }
        now = 59_000
        assertEquals(22, cache.get("k") { fail(); 0 })
        now = 60_000
        assertEquals(5, cache.get("k") { 5 }) // aged out on the original time
    }

    // ------------------------------------------------------------ CatalogRepository

    private class FakeCatalog : CatalogSource {
        var week = listOf<LeaderRow>()
        var all = listOf(row("a", 9))
        val apps = mutableMapOf("a" to detail("a", 9), "b" to detail("b", 3))
        var calls = mutableListOf<String>()
        var offline = false

        private fun net(what: String) { if (offline) throw IOException("offline"); calls += what }
        override suspend fun leaderboard(period: Period, limit: Int) = net("board:${period.api}").let { if (period == Period.Week) week else all }
        override suspend fun allApps() = net("apps").let { apps.values.map { AppSummary(it.id, name = it.name, likeCount = it.likeCount) } }
        override suspend fun app(id: String) = net("app:$id").let { apps[id] }
        override suspend fun appSource(appId: String): SourceInfo? = null
        override suspend fun recentReports(appId: String) = net("reports:$appId").let { emptyList<Report>() }
        override suspend fun reviews(appId: String, limit: Int, after: app.freesail.tv.data.Review?) = emptyList<app.freesail.tv.data.Review>()
        override suspend fun lookupCode(code: String): CodeHit? = null
        override suspend fun search(query: String, limit: Int, cursor: String?, category: String?, sort: String?) = net("search:$query:$cursor").let { emptyList<app.freesail.tv.data.SearchHit>() }
    }

    @Test fun screensShareOneAppListUntilItIsStale() = runBlocking {
        val api = FakeCatalog(); val repo = CatalogRepository(api, clock = { now })
        repo.allApps(); repo.allApps(); repo.allApps() // Browse, Categories, My apps
        assertEquals(listOf("apps"), api.calls)
        now = CatalogRepository.TTL_MS
        repo.allApps()
        assertEquals(listOf("apps", "apps"), api.calls)
    }

    @Test fun homeFallsBackToAllTimeWhileTheWeekIsEmpty() = runBlocking {
        val api = FakeCatalog(); val repo = CatalogRepository(api, clock = { now })
        val feed = repo.homeFeed()
        assertFalse(feed.weekly)
        assertEquals("a", feed.hero?.id)
        assertEquals(listOf("board:week", "board:all", "app:a"), api.calls)
        assertEquals(feed, repo.cachedHomeFeed())
    }

    @Test fun aWeeklyHomeUsesTheWeek() = runBlocking {
        val api = FakeCatalog().apply { week = listOf(row("b", 3)) }
        val feed = CatalogRepository(api, clock = { now }).homeFeed()
        assertTrue(feed.weekly)
        assertEquals("b", feed.hero?.id)
    }

    @Test fun aGoneAppIsNullAndNotCached() = runBlocking {
        val api = FakeCatalog(); val repo = CatalogRepository(api, clock = { now })
        assertNull(repo.app("zzz"))
        assertNull(repo.app("zzz"))
        assertEquals(listOf("app:zzz", "app:zzz"), api.calls) // asked again: it may come back
    }

    @Test fun offlineThrowsAndTheCachedCopyStays() = runBlocking {
        val api = FakeCatalog(); val repo = CatalogRepository(api, clock = { now })
        repo.app("a")
        now = CatalogRepository.TTL_MS; api.offline = true
        try { repo.app("a"); fail() } catch (_: IOException) {}
        assertEquals("a", repo.cachedApp("a")?.id)
    }

    @Test fun aLikeMovesEveryCachedCount() = runBlocking {
        val api = FakeCatalog(); val repo = CatalogRepository(api, clock = { now })
        repo.homeFeed(); repo.allApps(); repo.leaderboard(Period.All)
        repo.likeChanged("a", +1)
        assertEquals(10, repo.cachedApp("a")?.likeCount)
        assertEquals(10, repo.cachedHomeFeed()?.hero?.likeCount)
        assertEquals(10, repo.cachedApps()?.first { it.id == "a" }?.likeCount)
        assertEquals(10, repo.cachedLeaderboard(Period.All)?.first()?.likeCount)
        assertEquals(3, repo.cachedApps()?.first { it.id == "b" }?.likeCount) // others untouched
    }

    @Test fun aRatingMovesEveryCachedAverage() = runBlocking {
        val catalog = CatalogRepository(FakeCatalog(), clock = { now }).apply { homeFeed(); allApps(); leaderboard(Period.All) }
        val repo = AccountRepository(FakeAccount(), catalog)
        repo.reviewed("a", old = null, stars = 4)
        assertEquals(4.0, catalog.cachedApp("a")?.ratingAvg)
        assertEquals(1, catalog.cachedApps()?.first { it.id == "a" }?.ratingCount)
        assertEquals(4.0, catalog.cachedLeaderboard(Period.All)?.first()?.ratingAvg)
        assertEquals(4.0, catalog.cachedHomeFeed()?.hero?.ratingAvg)
        repo.reviewed("a", old = 4, stars = 2)
        assertEquals(2.0, catalog.cachedApp("a")?.ratingAvg)
        assertEquals(1, catalog.cachedApp("a")?.ratingCount)
        repo.deleteReview("a", 2)
        assertNull(catalog.cachedApp("a")?.ratingAvg)
        assertNull(catalog.cachedApps()?.first { it.id == "b" }?.ratingAvg) // others untouched
    }

    // ------------------------------------------------------------ AccountRepository

    private class FakeAccount : AccountSource {
        var likes = listOf("a")
        var likeLoads = 0
        var offline = false
        var limited = false
        override suspend fun myLikes(): List<String> { if (offline) throw IOException("offline"); likeLoads++; return likes }
        override suspend fun setLiked(appId: String, liked: Boolean) {
            if (limited) throw LikeLimitedException()
            likes = if (liked) listOf(appId) + likes else likes - appId
        }
        override suspend fun report(appId: String, versionId: String, working: Boolean) = MyReport("r", if (working) "works" else "broken")
        override suspend fun myReport(versionId: String): MyReport? = null
        override suspend fun myReview(appId: String): app.freesail.tv.data.MyReview? = null
        override suspend fun rate(appId: String, stars: Int) = MyReview("x", stars)
        override suspend fun deleteReview(appId: String) {}
        override suspend fun reportReview(reviewId: String, reason: app.freesail.tv.data.ReviewReportReason) {}
    }

    @Test fun likesAreLoadedOnceForEveryApp() = runBlocking {
        val api = FakeAccount(); val repo = AccountRepository(api)
        assertEquals(true, repo.isLiked("a"))
        assertEquals(false, repo.isLiked("b"))
        assertEquals(false, repo.isLiked("c"))
        assertEquals(1, api.likeLoads)
    }

    @Test fun likesUnknownWhileOfflineThenLoaded() = runBlocking {
        val api = FakeAccount().apply { offline = true }; val repo = AccountRepository(api)
        assertNull(repo.isLiked("a")) // screens keep what they show
        api.offline = false
        assertEquals(true, repo.isLiked("a"))
    }

    @Test fun likingUpdatesTheSetAndTheCounts() = runBlocking {
        val catalog = CatalogRepository(FakeCatalog(), clock = { now }).apply { app("b") }
        val repo = AccountRepository(FakeAccount(), catalog)
        repo.isLiked("b")
        repo.setLiked("b", true)
        assertEquals(true, repo.isLiked("b"))
        assertEquals(4, catalog.cachedApp("b")?.likeCount)
        repo.setLiked("b", true) // already liked: the count doesn't move twice
        assertEquals(4, catalog.cachedApp("b")?.likeCount)
        repo.setLiked("b", false)
        assertEquals(false, repo.isLiked("b"))
        assertEquals(3, catalog.cachedApp("b")?.likeCount)
    }

    @Test fun likingAddsAFavoriteAndUnlikingRemovesIt() = runBlocking {
        val catalog = CatalogRepository(FakeCatalog(), clock = { now })
        val repo = AccountRepository(FakeAccount().apply { likes = listOf("gone", "a") }, catalog)
        repo.loadLikes()
        assertNull(repo.favorites()) // the catalog isn't there yet
        catalog.allApps()
        assertEquals(listOf("a"), repo.favorites()?.map { it.id }) // an app taken off FreeSail isn't shown
        repo.setLiked("b", true)
        assertEquals(listOf("b", "a"), repo.favorites()?.map { it.id }) // newest first
        assertEquals(4, repo.favorites()?.first()?.likeCount)
        repo.setLiked("a", false)
        assertEquals(listOf("b"), repo.favorites()?.map { it.id })
    }

    @Test fun aRefusedLikeChangesNothing() = runBlocking {
        val catalog = CatalogRepository(FakeCatalog(), clock = { now }).apply { app("b") }
        val api = FakeAccount().apply { limited = true }; val repo = AccountRepository(api, catalog)
        repo.isLiked("b")
        try { repo.setLiked("b", true); fail() } catch (_: LikeLimitedException) {}
        assertEquals(false, repo.isLiked("b"))
        assertEquals(3, catalog.cachedApp("b")?.likeCount)
    }

    // ------------------------------------------------------------ InstalledApps

    private val unconfined = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @Test fun beforeTheFirstPassOnePackageIsAskedAboutDirectly() {
        var one = 0
        val apps = InstalledApps(unconfined, readAll = { error("not yet") }, readOne = { one++; InstalledInfo(1, "c") }, io = Dispatchers.Unconfined)
        assertEquals(InstalledInfo(1, "c"), apps.info("x"))
        assertEquals(1, one)
        assertNull(apps.info("")) // no package name, nothing to ask
    }

    @Test fun afterAPassTheIndexAnswersWithoutAskingAndroid() {
        var all = 0; var one = 0
        val apps = InstalledApps(unconfined, readAll = { all++; mapOf("x" to InstalledInfo(5, "c")) }, readOne = { one++; null }, io = Dispatchers.Unconfined)
        apps.refresh()
        assertEquals(InstalledInfo(5, "c"), apps.info("x"))
        assertNull(apps.info("y")) // not installed
        assertEquals(1, all); assertEquals(0, one)
    }

    @Test fun aChangeDuringAPassMakesOneMorePass() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        var passes = 0
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val apps = InstalledApps(scope, readAll = { passes++; if (passes == 1) runBlocking { gate.await() }; mapOf("p$passes" to InstalledInfo(1, null)) }, readOne = { null })
        apps.refresh()
        while (passes == 0) Thread.sleep(5)
        apps.refresh(); apps.refresh() // two changes while the first pass runs
        gate.complete(Unit)
        var waited = 0
        while (apps.index?.containsKey("p2") != true && waited < 2_000) { Thread.sleep(5); waited += 5 }
        Thread.sleep(50)
        assertEquals(2, passes) // one more pass, not two
        assertTrue(apps.index!!.containsKey("p2"))
    }

    @Test fun aFailedPassKeepsTheLastIndex() {
        var fail = false
        val apps = InstalledApps(unconfined, readAll = { if (fail) error("binder") else mapOf("x" to InstalledInfo(1, null)) }, readOne = { null }, io = Dispatchers.Unconfined)
        apps.refresh(); fail = true; apps.refresh()
        assertTrue(apps.info("x") != null)
    }

    // ------------------------------------------------------------ Loader with a cache

    @Test fun aCachedCopyShowsAtOnceAndIsReplacedQuietly() {
        val answer = CompletableDeferred<String>()
        val loader = Loader(unconfined, { "offline" }, cached = { "cached" }) { answer.await() }
        loader.load()
        assertEquals(LoadState.Loaded("cached"), loader.state) // no skeleton
        answer.complete("fresh")
        assertEquals(LoadState.Loaded("fresh"), loader.state)
    }

    @Test fun aFailedFetchKeepsTheCachedCopy() {
        val answer = CompletableDeferred<String>()
        val loader = Loader(unconfined, { "offline" }, cached = { "cached" }) { answer.await() }
        loader.load()
        answer.completeExceptionally(IOException("no network"))
        assertEquals(LoadState.Loaded("cached"), loader.state)
    }

    @Test fun nothingCachedMeansTheSkeletonAsBefore() {
        val loader = Loader(unconfined, { "offline" }, cached = { null }) { CompletableDeferred<String>().await() }
        loader.load()
        assertEquals(LoadState.Loading, loader.state)
    }

    private companion object {
        fun row(id: String, likes: Int) = LeaderRow(rank = 1, appId = id, name = id, likeCount = likes, periodLikes = likes.toLong())
        fun detail(id: String, likes: Int) = AppDetail(id = id, name = id, likeCount = likes, packageName = "pkg.$id", certSha256 = "c")
    }
}
