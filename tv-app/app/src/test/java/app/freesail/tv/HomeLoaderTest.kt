package app.freesail.tv

import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.CodeHit
import app.freesail.tv.data.LeaderRow
import app.freesail.tv.data.Period
import app.freesail.tv.data.Report
import app.freesail.tv.data.SearchHit
import app.freesail.tv.data.SourceInfo
import app.freesail.tv.data.repo.CatalogRepository
import app.freesail.tv.data.repo.CatalogSource
import app.freesail.tv.ui.HomeController
import app.freesail.tv.ui.HomeData
import app.freesail.tv.util.LoadState
import app.freesail.tv.util.Loader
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
        var failLeaderboard = false
        var failAllApps = false
        var failDetails: MutableSet<String> = mutableSetOf()
        var failAllDetails = false

        override suspend fun leaderboard(period: Period, limit: Int): List<LeaderRow> {
            if (failLeaderboard) throw IOException("leaderboard offline")
            return if (period == Period.Week) weekRows else allRows
        }

        override suspend fun allApps(): List<AppSummary> {
            if (failAllApps) throw IOException("catalog offline")
            return catalogApps
        }

        override suspend fun app(id: String): AppDetail? {
            if (failAllDetails || id in failDetails) throw IOException("detail offline: $id")
            return details[id]
        }

        override suspend fun appSource(appId: String): SourceInfo? = null
        override suspend fun recentReports(appId: String): List<Report> = emptyList()
        override suspend fun lookupCode(code: String): CodeHit? = null
        override suspend fun search(query: String, limit: Int, cursor: String?, category: String?, sort: String?): List<SearchHit> = emptyList()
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
        assertFalse(loaded.value.categoriesFailed)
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
        assertTrue(loaded.allApps.isEmpty())
        assertTrue(loaded.categoriesFailed)

        // Failed category retry keeps hero intact and categoriesFailed = true.
        ctrl.retryCategories()
        val stillFailed = (ctrl.loader.state as LoadState.Loaded<HomeData>).value
        assertEquals(listOf("a1", "a2"), stillFailed.featured.map { it.id })
        assertTrue(stillFailed.categoriesFailed)
        assertFalse(ctrl.retryingCategories)

        // Successful category retry populates allApps and clears categoriesFailed without blanking hero.
        api.failAllApps = false
        ctrl.retryCategories()
        val recovered = (ctrl.loader.state as LoadState.Loaded<HomeData>).value
        assertEquals(listOf("a1", "a2"), recovered.featured.map { it.id })
        assertEquals(2, recovered.allApps.size)
        assertFalse(recovered.categoriesFailed)
        assertFalse(ctrl.retryingCategories)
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
