package app.freesail.tv

import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.CodeHit
import app.freesail.tv.data.LeaderRow
import app.freesail.tv.data.Period
import app.freesail.tv.data.SearchHit
import app.freesail.tv.data.SourceInfo
import app.freesail.tv.data.repo.CatalogRepository
import app.freesail.tv.data.repo.CatalogSource
import app.freesail.tv.ui.HomeController
import app.freesail.tv.ui.HomeData
import app.freesail.tv.util.LoadState
import app.freesail.tv.util.Loader
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** Home loading, offline recovery, resume retry, featured detail failures, and category partial failures. */
class HomeLoaderTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private var now = 0L

    private class FakeHomeCatalog : CatalogSource {
        var weekRows: List<LeaderRow> = listOf(
            leaderRow("a1", 1, 12),
            leaderRow("a2", 2, 8),
        )
        var allRows: List<LeaderRow> = emptyList()
        var details: MutableMap<String, AppDetail> = mutableMapOf(
            "a1" to appDetail("a1", 12),
            "a2" to appDetail("a2", 8),
        )
        var catalogApps: List<AppSummary> = listOf(
            AppSummary("a1", name = "App a1", tags = listOf("video")),
            AppSummary("a2", name = "App a2", tags = listOf("music")),
        )
        var picks: List<LeaderRow> = emptyList()
        var failPicks = false
        var rated: List<AppSummary> = emptyList()
        var failLeaderboard = false
        var failAllApps = false
        var failDetails: MutableSet<String> = mutableSetOf()
        var failAllDetails = false
        /** Set: that answer waits until the gate opens. */
        var allAppsGate: CompletableDeferred<Unit>? = null
        var detailGate: CompletableDeferred<Unit>? = null
        var catalogCalls = 0
        val detailCalls = mutableListOf<String>()

        override suspend fun leaderboard(period: Period, limit: Int): List<LeaderRow> {
            if (failLeaderboard) throw IOException("leaderboard offline")
            return if (period == Period.Week) weekRows else allRows
        }

        override suspend fun communityPicks(limit: Int): List<LeaderRow> {
            if (failPicks) throw IOException("no such function")
            return picks
        }

        override suspend fun ratedApps(limit: Int): List<AppSummary> {
            if (failPicks) throw IOException("no such column")
            return rated
        }

        override suspend fun allApps(): List<AppSummary> {
            catalogCalls++
            allAppsGate?.await()
            if (failAllApps) throw IOException("catalog offline")
            return catalogApps
        }

        override suspend fun app(id: String): AppDetail? {
            detailCalls += id
            detailGate?.await()
            if (failAllDetails || id in failDetails) throw IOException("detail offline: $id")
            return details[id]
        }

        override suspend fun appSource(appId: String): SourceInfo? = null
        override suspend fun reviews(appId: String, limit: Int, after: app.freesail.tv.data.Review?) = emptyList<app.freesail.tv.data.Review>()
        override suspend fun lookupCodes(code: String): List<CodeHit> = emptyList()
        override suspend fun search(query: String, limit: Int, cursor: String?, category: String?, sort: String?, only: List<String>): List<SearchHit> {
            if (failPicks) throw IOException("search offline")
            return if (sort == "new" && category == null && only.isEmpty()) newest else emptyList()
        }
        var newest: List<SearchHit> = emptyList()
    }

    private fun controller(
        api: FakeHomeCatalog,
        liked: Set<String> = setOf("a1"),
    ): Pair<HomeController, CatalogRepository> {
        val repo = CatalogRepository(api, clock = { now })
        val ctrl = HomeController(
            scope = scope,
            catalog = repo,
            isLiked = { it in liked },
            describe = { "offline: ${it.message}" },
            clock = { now },
        )
        return ctrl to repo
    }

    @Test fun crewPicksFillTheBannersInTheirOrder() {
        val api = FakeHomeCatalog().apply {
            picks = listOf("a2", "gone", "a1").mapIndexed { i, id -> leaderRow(id, i + 1, 3) } // one was removed a moment ago
        }
        val (ctrl, repo) = controller(api)
        ctrl.load()
        assertEquals(listOf("a2", "a1"), ctrl.loader.value!!.featured.map { it.id })
        assertTrue(ctrl.loader.value!!.crewPicks)
        val cached = app.freesail.tv.ui.cachedHomeData(repo)!!
        assertEquals(listOf("a2", "a1"), cached.featured.map { it.id })
        assertTrue(cached.crewPicks)
    }

    @Test fun withoutCrewPicksTheChartsFillTheBanners() {
        val (ctrl, _) = controller(FakeHomeCatalog())
        ctrl.load()
        assertEquals(listOf("a1", "a2"), ctrl.loader.value!!.featured.map { it.id })
        assertTrue(!ctrl.loader.value!!.crewPicks)
    }

    private fun ratedApp(id: String, avg: Double, reviews: Int) = AppSummary(id = id, name = id, ratingAvg = avg, ratingCount = reviews)

    @Test fun topRatedWeighsTheAverageByHowManyReviewed() {
        val apps = listOf(ratedApp("one", 5.0, 1), ratedApp("many", 4.7, 40), ratedApp("some", 4.7, 6), ratedApp("poor", 3.4, 90), ratedApp("none", 0.0, 0))
        assertEquals(listOf("many", "some", "one"), app.freesail.tv.util.topRated(apps, 10).map { it.id })
        assertEquals(listOf("many"), app.freesail.tv.util.topRated(apps, 1).map { it.id })
    }

    @Test fun topRatedIsARowFromThreeApps() {
        val api = FakeHomeCatalog().apply {
            rated = listOf(ratedApp("b", 5.0, 2), ratedApp("c", 4.0, 2), ratedApp("a1", 4.5, 2))
        }
        val (ctrl, _) = controller(api)
        ctrl.load()
        assertEquals(listOf("b", "a1", "c"), ctrl.loader.value!!.topRated.map { it.id })
        assertTrue(app.freesail.tv.ui.homeTopRated(api.rated.take(2)).isEmpty())
    }

    @Test fun homeLeavesOutAppsThatAreOnlyForPhones() {
        val phone = ratedApp("phone", 5.0, 9).copy(tvReady = false)
        val shown = listOf(ratedApp("a", 5.0, 2).copy(tvReady = true), ratedApp("b", 4.5, 2), ratedApp("c", 4.0, 2))
        assertEquals(listOf("a", "b", "c"), app.freesail.tv.ui.homeTopRated(shown + phone).map { it.id })
        val api = FakeHomeCatalog().apply { catalogApps = shown + phone }
        val (ctrl, _) = controller(api)
        ctrl.loadCategories()
        assertEquals(listOf("a", "b", "c"), ctrl.categories.apps.map { it.id })
    }

    @Test fun recentlyAddedKeepsTheOrderOfNewAndNeedsThreeApps() {
        val api = FakeHomeCatalog().apply { newest = List(15) { SearchHit(id = "n$it", name = "N$it") } }
        val (ctrl, repo) = controller(api)
        ctrl.load()
        assertEquals(List(12) { "n$it" }, ctrl.loader.value!!.recent.map { it.id })
        assertEquals("n0", app.freesail.tv.ui.cachedHomeData(repo)!!.recent.first().id)
        assertEquals(listOf("a", "b", "c"), app.freesail.tv.ui.homeRecent(
            listOf("a", "adult", "b", "c").map { AppSummary(it, name = it, isAdult = it == "adult") }).map { it.id })
        api.newest = api.newest.take(2)
        val (few, _) = controller(api)
        few.load()
        assertTrue(few.loader.value!!.recent.isEmpty())
    }

    @Test fun homeShowsWithoutCommunityPicksWhenTheyFail() {
        val api = FakeHomeCatalog().apply { failPicks = true }
        val (ctrl, _) = controller(api)
        ctrl.load()
        assertEquals(listOf("a1", "a2"), ctrl.loader.value!!.featured.map { it.id })
        assertTrue(!ctrl.loader.value!!.crewPicks)
        assertTrue(ctrl.loader.value!!.topRated.isEmpty())
        assertTrue(ctrl.loader.value!!.recent.isEmpty())
    }

    @Test fun offlineLaunchRecoversOnRetry() {
        val api = FakeHomeCatalog().apply { failLeaderboard = true }
        val (ctrl, _) = controller(api)

        ctrl.load()
        assertTrue(ctrl.loader.state is LoadState.Failed)

        api.failLeaderboard = false
        ctrl.retry()
        val loaded = ctrl.loader.state as LoadState.Loaded<HomeData>
        assertEquals(listOf("a1", "a2"), loaded.value.featured.map { it.id })
        assertEquals(setOf("a1"), ctrl.likedIds)
        assertFalse(ctrl.categories.failed)
    }

    @Test fun resumeRetriesAfterFailureAndKeepsCachedDataWhenOfflineRefreshFails() {
        val api = FakeHomeCatalog().apply { failLeaderboard = true }
        val (ctrl, _) = controller(api)

        ctrl.load()
        assertTrue(ctrl.loader.state is LoadState.Failed)

        // Coming back to Home after failure triggers retry automatically.
        api.failLeaderboard = false
        ctrl.refreshIfStale()
        val first = (ctrl.loader.state as LoadState.Loaded<HomeData>).value
        assertEquals(listOf("a1", "a2"), first.featured.map { it.id })

        // Background stale refresh fails while offline: keep previously loaded HomeData visible.
        now = Loader.STALE_AFTER_MS + 1
        api.failLeaderboard = true
        ctrl.refreshIfStale()
        val stillLoaded = ctrl.loader.state as LoadState.Loaded<HomeData>
        assertEquals(first, stillLoaded.value)
    }

    @Test fun totalFeaturedDetailFailureFailsInsteadOfShowingEmptyLikes() {
        val api = FakeHomeCatalog().apply { failAllDetails = true }
        val (ctrl, _) = controller(api)

        ctrl.load()
        val failed = ctrl.loader.state as LoadState.Failed
        assertTrue(failed.message.contains("detail offline"))
    }

    @Test fun genuinelyEmptyLeaderboardLoadsAsEmptyNotFailed() {
        val api = FakeHomeCatalog().apply {
            weekRows = emptyList()
            allRows = emptyList()
        }
        val (ctrl, _) = controller(api)

        ctrl.load()
        val loaded = ctrl.loader.state as LoadState.Loaded<HomeData>
        assertTrue(loaded.value.rows.isEmpty())
        assertTrue(loaded.value.featured.isEmpty())
        assertFalse(loaded.value.weekly)
    }

    @Test fun allAppsPartialFailureKeepsHeroAndRecoversWithRetryCategories() {
        val api = FakeHomeCatalog().apply { failAllApps = true }
        val (ctrl, _) = controller(api)

        ctrl.load()
        val loaded = (ctrl.loader.state as LoadState.Loaded<HomeData>).value
        assertEquals(listOf("a1", "a2"), loaded.featured.map { it.id })
        assertTrue(ctrl.categories.apps.isEmpty())
        assertTrue(ctrl.categories.failed)

        // Failed category retry keeps hero intact and still offers another try.
        ctrl.loadCategories()
        assertEquals(loaded, (ctrl.loader.state as LoadState.Loaded<HomeData>).value)
        assertTrue(ctrl.categories.failed)
        assertFalse(ctrl.categories.loading)

        // Successful category retry fills the row without blanking the hero.
        api.failAllApps = false
        ctrl.loadCategories()
        assertEquals(loaded, (ctrl.loader.state as LoadState.Loaded<HomeData>).value)
        assertEquals(2, ctrl.categories.apps.size)
        assertFalse(ctrl.categories.failed)
        assertFalse(ctrl.categories.loading)
    }

    @Test fun homeShowsBeforeTheCatalogArrives() {
        val api = FakeHomeCatalog().apply { allAppsGate = CompletableDeferred() }
        val (ctrl, _) = controller(api)

        ctrl.load()
        val shown = (ctrl.loader.state as LoadState.Loaded<HomeData>).value
        assertEquals(listOf("a1", "a2"), shown.featured.map { it.id })
        assertTrue(ctrl.categories.loading)

        api.allAppsGate!!.complete(Unit)
        assertEquals(2, ctrl.categories.apps.size)
        assertFalse(ctrl.categories.loading)
    }

    @Test fun theCatalogDetailsAndLikesAreAskedForTogether() {
        val api = FakeHomeCatalog().apply { allAppsGate = CompletableDeferred(); detailGate = CompletableDeferred() }
        val likesAsked = mutableListOf<String>()
        val ctrl = HomeController(scope, CatalogRepository(api, clock = { now }), isLiked = { likesAsked += it; false }, clock = { now })

        ctrl.load()
        // No answer yet to the catalog or the details, and everything has been asked.
        assertEquals(1, api.catalogCalls)
        assertEquals(listOf("a1", "a2"), api.detailCalls)
        assertEquals(listOf("a1", "a2"), likesAsked)
        assertTrue(ctrl.loader.state is LoadState.Loading)

        api.detailGate!!.complete(Unit)
        assertTrue(ctrl.loader.state is LoadState.Loaded)
        api.allAppsGate!!.complete(Unit)
        assertEquals(1, api.catalogCalls)
    }

    @Test fun aFailedCatalogRefreshKeepsTheCategoriesShown() {
        val api = FakeHomeCatalog()
        val (ctrl, _) = controller(api)
        ctrl.load()
        api.failAllApps = true
        now = Loader.STALE_AFTER_MS + 1
        ctrl.refreshIfStale()
        assertEquals(2, ctrl.categories.apps.size)
        assertFalse(ctrl.categories.failed)
    }

    @Test fun cachedRepositorySeedsNewControllerAndLikeUpdateMutatesLoader() {
        val api = FakeHomeCatalog()
        val (first, repo) = controller(api)
        first.load()
        assertTrue(first.loader.state is LoadState.Loaded)

        // Second controller sharing the warm repository sees cached data even if network is offline.
        api.failLeaderboard = true
        now = Loader.STALE_AFTER_MS + 1
        val second = HomeController(
            scope = scope,
            catalog = repo,
            isLiked = { false },
            describe = { "offline" },
            clock = { now },
        )
        second.load()
        val seeded = (second.loader.state as LoadState.Loaded<HomeData>).value
        assertEquals(listOf("a1", "a2"), seeded.featured.map { it.id })

        // Like update mutates HomeData via loader.update.
        second.applyLikeChange("a1", currentlyLiked = false)
        val updated = (second.loader.state as LoadState.Loaded<HomeData>).value
        assertTrue("a1" in second.likedIds)
        assertEquals(13, updated.featured.first { it.id == "a1" }.likeCount)
        assertEquals(13, updated.rows.first { it.appId == "a1" }.likeCount)
    }

    companion object {
        private fun leaderRow(id: String, rank: Int, likes: Int) = LeaderRow(
            appId = id,
            name = "App $id",
            developerName = "Dev",
            rank = rank.toLong(),
            likeCount = likes,
            periodLikes = likes.toLong(),
        )

        private fun appDetail(id: String, likes: Int) = AppDetail(
            id = id,
            name = "App $id",
            packageName = "app.test.$id",
            description = "Description for $id",
            certSha256 = "",
            likeCount = likes,
        )
    }
}
