package app.freesail.tv.ui

import android.graphics.Bitmap
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Border
import androidx.tv.material3.Carousel
import androidx.tv.material3.CarouselDefaults
import androidx.tv.material3.CarouselState
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.IconButtonDefaults
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.tv.material3.rememberCarouselState
import app.freesail.tv.BuildConfig
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.LeaderRow
import app.freesail.tv.data.Period
import app.freesail.tv.data.forTv
import app.freesail.tv.data.repo.CatalogRepository
import app.freesail.tv.util.Category
import app.freesail.tv.util.Lang
import app.freesail.tv.util.LeaderboardModel
import app.freesail.tv.util.LoadState
import app.freesail.tv.util.Loader
import app.freesail.tv.util.RateAsk
import app.freesail.tv.util.byCategory
import app.freesail.tv.util.formatCount
import app.freesail.tv.util.formatLikesLabel
import app.freesail.tv.util.topRated
import app.freesail.tv.util.resolveStorageUrl
import app.freesail.tv.util.t
import app.freesail.tv.util.tn
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

internal val OFFLINE: String get() = t(R.string.offline)

/** Like/unlike with an optimistic count; shared by Home and Leaderboard. A refused like says "slow down". */
private suspend fun toggleLike(id: String, liked: Boolean): Boolean =
    runCatching { Services.account.setLiked(id, !liked) }.onFailure(::likeFailed).isSuccess

/** Says "slow down" when the server refused a like (roadmap PR 11); other failures stay quiet, as before. */
internal fun likeFailed(e: Throwable) {
    if (e is app.freesail.tv.data.LikeLimitedException) Services.notify(t(R.string.like_slow_down))
}

// =============================================================== Home (Immersive Carousel + Banner Rows)

data class HomeData(
    val rows: List<LeaderRow>,
    val featured: List<AppDetail>,
    val weekly: Boolean,
    /** The best rated apps, best first; empty while there are too few for a row. */
    val topRated: List<AppSummary> = emptyList(),
    /** Crew picks, also those in the rows above. Empty when there are too few, or they couldn't be loaded. */
    val picks: List<LeaderRow> = emptyList(),
    /** The newest apps, newest first. Empty when there are too few, or they couldn't be loaded. */
    val recent: List<AppSummary> = emptyList(),
)

internal fun homeTopRated(apps: List<AppSummary>): List<AppSummary> = topRated(apps.forTv(), HOME_TOP_RATED).takeIf { it.size >= HOME_ROW_MIN }.orEmpty()

/** Apps can list 18+ apps; on Home only Crew picks does. */
internal fun homeRecent(apps: List<AppSummary>): List<AppSummary> = apps.filter { !it.isAdult }.take(HOME_RECENT).takeIf { it.size >= HOME_ROW_MIN }.orEmpty()

/** The owner chose them, so they show even if a row above has them too; nothing if there are too few for a row. */
internal fun homePicks(picks: List<LeaderRow>): List<LeaderRow> = picks.take(HOME_PICKS).takeIf { it.size >= HOME_ROW_MIN }.orEmpty()

/** The whole catalog, only for Home's Categories row (names and counts). It arrives on its own. */
data class HomeCategories(
    val apps: List<AppSummary> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false,
)

internal fun cachedHomeData(catalog: CatalogRepository): HomeData? {
    val week = catalog.cachedLeaderboard(Period.Week) ?: return null
    val weekly = week.isNotEmpty()
    val rows = if (weekly) week else (catalog.cachedLeaderboard(Period.All) ?: return null)
    val featured = rows.take(5).mapNotNull { catalog.cachedApp(it.appId) }
    if (rows.isNotEmpty() && featured.isEmpty()) return null
    val topRated = homeTopRated(catalog.cachedRatedApps().orEmpty())
    return HomeData(
        rows = rows,
        featured = featured,
        weekly = weekly,
        topRated = topRated,
        picks = homePicks(catalog.cachedCommunityPicks().orEmpty()),
        recent = homeRecent(catalog.cachedRecentApps().orEmpty()),
    )
}

internal class HomeController(
    private val scope: CoroutineScope,
    private val catalog: CatalogRepository,
    private val isLiked: suspend (String) -> Boolean?,
    describe: (Throwable) -> String = { OFFLINE },
    clock: () -> Long = System::currentTimeMillis,
) {
    var likedIds by mutableStateOf<Set<String>>(emptySet()); private set
    var categories by mutableStateOf(HomeCategories(catalog.cachedApps().orEmpty().forTv())); private set
    private var categoriesJob: Job? = null

    val loader: Loader<HomeData> = Loader(
        scope = scope,
        describe = describe,
        clock = clock,
        cached = { cachedHomeData(catalog) },
    ) {
        loadCategories() // at the same time, but the banners don't wait for the whole catalog
        // Home shows without them if they fail.
        val picks = scope.async { orCached({ catalog.communityPicks() }, catalog::cachedCommunityPicks) }
        val rated = scope.async { orCached({ catalog.ratedApps() }, catalog::cachedRatedApps) }
        val recent = scope.async { orCached({ catalog.recentApps() }, catalog::cachedRecentApps) }
        val week = catalog.leaderboard(Period.Week)
        val weekly = week.isNotEmpty()
        val rows = if (weekly) week else catalog.leaderboard(Period.All)
        val ids = rows.take(FEATURED).map { it.appId }
        val (detailResults, liked) = coroutineScope {
            val details = ids.map { id ->
                async {
                    try {
                        Result.success(catalog.app(id))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        Result.failure(e)
                    }
                }
            }
            val likes = ids.map { id -> async { id.takeIf { isLiked(id) == true } } }
            details.awaitAll() to likes.awaitAll().filterNotNull().toSet()
        }
        val details = detailResults.mapNotNull { it.getOrNull() }
        if (rows.isNotEmpty() && details.isEmpty()) {
            detailResults.firstNotNullOfOrNull { it.exceptionOrNull() }?.let { throw it }
        }
        likedIds = liked
        val topRated = homeTopRated(rated.await())
        HomeData(rows = rows, featured = details, weekly = weekly, topRated = topRated, picks = homePicks(picks.await()),
            recent = homeRecent(recent.await()))
    }

    fun load() = loader.load()

    fun retry() = loader.retry()

    fun refreshIfStale(maxAgeMs: Long = Loader.STALE_AFTER_MS) = loader.refreshIfStale(maxAgeMs)

    /** Fetches the catalog (or takes it from the cache). Categories already shown stay if it fails. */
    fun loadCategories() {
        if (categoriesJob?.isActive == true) return
        categories = categories.copy(loading = true)
        categoriesJob = scope.launch {
            categories = try {
                HomeCategories(catalog.allApps().forTv())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                categories.copy(loading = false, failed = categories.apps.isEmpty())
            }
        }
    }

    fun applyLikeChange(appId: String, currentlyLiked: Boolean) {
        likedIds = if (currentlyLiked) likedIds - appId else likedIds + appId
        val delta = if (currentlyLiked) -1 else 1
        loader.update { data ->
            data.copy(
                featured = data.featured.map { if (it.id == appId) it.copy(likeCount = it.likeCount + delta) else it },
                rows = data.rows.map {
                    if (it.appId == appId) it.copy(likeCount = it.likeCount + delta, periodLikes = it.periodLikes + delta) else it
                },
                picks = data.picks.map { if (it.appId == appId) it.copy(likeCount = it.likeCount + delta) else it },
            )
        }
    }

    private suspend fun <T> orCached(fetch: suspend () -> List<T>, cached: () -> List<T>?): List<T> = try {
        fetch()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        cached().orEmpty()
    }

    private companion object {
        /** How many banners the carousel has. */
        const val FEATURED = 5
    }
}

class HomeVm : ViewModel() {
    private val controller = HomeController(viewModelScope, Services.catalog, Services.account::isLiked)

    val loader: Loader<HomeData> get() = controller.loader
    /** The account's own list once it's there: it also follows likes made on other screens. */
    val likedIds: Set<String> get() = Services.account.likes?.toSet() ?: controller.likedIds
    val categories: HomeCategories get() = controller.categories

    init {
        controller.load()
    }

    fun retryCategories() = controller.loadCategories()

    fun toggleLike(appId: String) {
        val currentlyLiked = appId in likedIds
        viewModelScope.launch {
            if (toggleLike(appId, currentlyLiked)) {
                controller.applyLikeChange(appId, currentlyLiked)
                if (!currentlyLiked) Services.ratePrompts.liked(appId)
            }
        }
    }
}

internal fun isHomeScrolled(firstVisibleItemIndex: Int, firstVisibleItemScrollOffset: Int): Boolean =
    firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > 0

/** Home draws under the top bar, so its error and empty screens start below it. */
internal fun homeRecoveryInsets(): Modifier =
    Modifier.padding(top = 110.px, start = FsSpacing.ScreenHorizontal, end = FsSpacing.ScreenHorizontal)

private const val HERO_KEY = "hero-"
private const val HERO_DETAILS_KEY = "hero-details:"

/** How many apps the first "Most liked" row has, and Crew picks. */
private const val HOME_POPULAR = 6
private const val HOME_PICKS = 10
private const val HOME_TOP_RATED = 10
private const val HOME_RECENT = 12
/** A row with fewer apps than this isn't shown. */
private const val HOME_ROW_MIN = 3
private const val RATED_KEY = "rated-"
private const val RECENT_KEY = "recent-"
private const val PICK_KEY = "pick-"

/** How many favorites Home shows; the rest are under My apps. */
private const val HOME_FAVORITES = 10
private const val FAVORITE_KEY = "favorite-"

/** Where Back goes after an app was opened from a banner: its main button, or Details. */
internal fun heroReturnFocusKey(appId: String, details: Boolean = false): String = (if (details) HERO_DETAILS_KEY else HERO_KEY) + appId

internal fun heroReturnSlideIndex(returnKey: String?, featuredIds: List<String>): Int {
    if (returnKey == null || !returnKey.startsWith(HERO_KEY)) return 0
    val appId = if (returnKey.startsWith(HERO_DETAILS_KEY)) returnKey.removePrefix(HERO_DETAILS_KEY) else returnKey.removePrefix(HERO_KEY)
    val index = featuredIds.indexOf(appId)
    return if (index >= 0) index else 0
}

internal fun shouldSuppressHomeBringIntoView(
    carouselHasFocus: Boolean,
    popularRowHasFocus: Boolean,
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int = 0,
): Boolean = carouselHasFocus ||
    (popularRowHasFocus && firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0)

@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    onOpenApp: (String) -> Unit,
    onInstall: (String) -> Unit,
    onSeeAll: () -> Unit,
    onChooseCategory: (String) -> Unit,
    onScrolledChanged: (Boolean) -> Unit = {},
    topBarHeight: Dp = 60.px,
    onReady: () -> Unit = {},
    onMyApps: () -> Unit = {},
    onSeeFavorites: () -> Unit = {},
    onEnterCode: () -> Unit = {},
    onBrowseApps: () -> Unit = {},
    /** Opens Apps with the newest first. */
    onSeeNewest: () -> Unit = {},
    /** Opens an 18+ app, after the question. */
    onOpenAdult: (String) -> Unit = {},
) {
    val vm: HomeVm = viewModel()
    LaunchedEffect(vm.loader.state) {
        if (vm.loader.state !is LoadState.Loading) onReady()
    }
    Loaded(
        loader = vm.loader,
        skeleton = { HomeLoadingSkeleton() },
        errorShortcuts = listOf(
            RecoveryAction(t(R.string.tab_myapps), Icons.Rounded.Apps, onMyApps),
            RecoveryAction(t(R.string.enter_a_code), Icons.Rounded.Dialpad, onEnterCode),
            RecoveryAction(t(R.string.tab_apps), Icons.Rounded.Category, onBrowseApps),
        ),
        upToTopBar = true,
        recoveryModifier = homeRecoveryInsets(),
    ) { data ->
        if (data.rows.isEmpty() || data.featured.isEmpty()) {
            FsRecoverySurface(
                RecoveryConfig(
                    icon = Icons.Rounded.Apps,
                    title = t(R.string.none_all),
                    body = t(R.string.recovery_apps_empty_body),
                    primaryAction = RecoveryAction(t(R.string.try_again), Icons.Rounded.Refresh, vm.loader::retry),
                    shortcuts = listOf(
                        RecoveryAction(t(R.string.enter_a_code), Icons.Rounded.Dialpad, onEnterCode),
                        RecoveryAction(t(R.string.tab_apps), Icons.Rounded.Category, onBrowseApps),
                    ),
                ),
                modifier = homeRecoveryInsets(),
            )
            return@Loaded
        }

        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { Services.ratePrompts.refresh() }
        HomeContent(
            featured = data.featured,
            rows = data.rows,
            allApps = vm.categories.apps,
            likedIds = vm.likedIds,
            favorites = remember(Services.account.likes, vm.categories) { Services.account.favorites() },
            onSeeFavorites = onSeeFavorites,
            topRated = data.topRated,
            picks = data.picks,
            recent = data.recent,
            onSeeNewest = onSeeNewest,
            ask = Services.ratePrompts.ask,
            onRate = Services.ratePrompts::rate,
            onRateLater = Services.ratePrompts::later,
            weekly = data.weekly,
            onToggleLike = vm::toggleLike,
            onOpenApp = onOpenApp,
            onOpenAdult = onOpenAdult,
            onInstall = onInstall,
            onSeeAll = onSeeAll,
            onChooseCategory = onChooseCategory,
            onScrolledChanged = onScrolledChanged,
            topBarHeight = topBarHeight,
            categoriesLoading = vm.categories.loading,
            categoriesFailed = vm.categories.failed,
            onRetryCategories = vm::retryCategories,
        )
    }
}

/** Home once loaded: the banners, then rows of apps and categories. */
@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun HomeContent(
    featured: List<AppDetail>,
    rows: List<LeaderRow>,
    allApps: List<AppSummary>,
    likedIds: Set<String>,
    weekly: Boolean,
    onToggleLike: (String) -> Unit,
    onOpenApp: (String) -> Unit,
    onInstall: (String) -> Unit,
    onSeeAll: () -> Unit,
    onChooseCategory: (String) -> Unit,
    onScrolledChanged: (Boolean) -> Unit = {},
    topBarHeight: Dp = 60.px,
    categoriesLoading: Boolean = false,
    categoriesFailed: Boolean = false,
    onRetryCategories: () -> Unit = {},
    /** The apps this TV likes; null while they load. */
    favorites: List<AppSummary>? = emptyList(),
    onSeeFavorites: () -> Unit = {},
    topRated: List<AppSummary> = emptyList(),
    picks: List<LeaderRow> = emptyList(),
    recent: List<AppSummary> = emptyList(),
    onSeeNewest: () -> Unit = {},
    onOpenAdult: (String) -> Unit = {},
    /** The question for a rating, under the banners. */
    ask: RateAsk? = null,
    onRate: (Int) -> Unit = {},
    onRateLater: () -> Unit = {},
    carouselState: CarouselState? = null,
    listState: LazyListState = rememberLazyListState(),
    // The banners don't move by themselves when animations are off; left and right still do.
    // Nor with an accessibility service on (a button mapper is one): tv-material's Carousel then takes the focus at every change.
    autoScrollDurationMillis: Long = if (FsMotion.reduced || accessibilityOn()) Long.MAX_VALUE else 7_500L,
) {
    val returnFocus = LocalReturnFocus.current
    ReturnFocusFallback(gone = returnFocus.value?.let { k -> k.startsWith(FAVORITE_KEY) && favorites != null && favorites.none { FAVORITE_KEY + it.id == k } } == true)
    val initialSlide = remember(featured) {
        heroReturnSlideIndex(returnFocus.value, featured.map { it.id })
    }
    val ownCarousel = rememberCarouselState(initialActiveItemIndex = initialSlide)
    val carouselState = carouselState ?: ownCarousel
    val slideFocusRequesters = remember(featured.map { it.id }) {
        List(featured.size) { FocusRequester() }
    }
    val slideDetailsRequesters = remember(featured.map { it.id }) {
        List(featured.size) { FocusRequester() }
    }
    // The button a banner's focus enters on: its main button, or Details when coming back from an app opened there.
    fun heroEntry(index: Int): FocusRequester? {
        val id = featured.getOrNull(index)?.id ?: return null
        val toDetails = returnFocus.value == heroReturnFocusKey(id, details = true)
        return (if (toDetails) slideDetailsRequesters else slideFocusRequesters).getOrNull(index)
    }
    val activeHeroFocus = slideFocusRequesters.getOrNull(carouselState.activeItemIndex) ?: remember { FocusRequester() }
    // Back from a banner's app: focus goes to the banner, not the first card below it.
    LaunchedEffect(returnFocus, returnFocus.value) {
        if (returnFocus.value?.startsWith(HERO_KEY) != true) return@LaunchedEffect
        withFrameNanos { }
        if (heroEntry(carouselState.activeItemIndex)?.requestWhenReady() == true) returnFocus.value = null
    }
    var carouselBoxFocused by remember { mutableStateOf(false) }
    var carouselHasFocus by remember { mutableStateOf(false) }
    // The row right under the banners: Up goes back to the banner shown, and Home doesn't scroll for it.
    var firstRowHasFocus by remember(recent.isEmpty(), topRated.isEmpty(), ask == null) { mutableStateOf(false) }
    val firstRow = Modifier
        .onFocusChanged { firstRowHasFocus = it.hasFocus }
        .focusProperties { up = activeHeroFocus }
    val scrolled by remember {
        derivedStateOf { isHomeScrolled(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) }
    }
    LaunchedEffect(scrolled) { onScrolledChanged(scrolled) }
    LaunchedEffect(carouselBoxFocused, carouselState.activeItemIndex, slideFocusRequesters) {
        if (carouselBoxFocused || carouselHasFocus) {
            heroEntry(carouselState.activeItemIndex)?.let {
                runCatching { it.requestFocus() }
            }
        }
    }
    LaunchedEffect(carouselHasFocus) {
        if (carouselHasFocus && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)) {
            listState.animateScrollToItem(0)
        }
    }
    val groups = remember(allApps) { byCategory(allApps) { it.category } }

    val defaultSpec = LocalBringIntoViewSpec.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val topClearancePx = remember(density, Sizing.scale, topBarHeight) {
        with(density) { (FsSpacing.ScreenTop + topBarHeight + FsSpacing.Sm + 44.px).toPx() }
    }
    val heroAwareSpec = remember(defaultSpec, listState, topClearancePx) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
                if (shouldSuppressHomeBringIntoView(
                        carouselHasFocus,
                        firstRowHasFocus,
                        listState.firstVisibleItemIndex,
                        listState.firstVisibleItemScrollOffset,
                    )
                ) {
                    0f
                } else if (offset < topClearancePx && size < containerSize - topClearancePx) {
                    offset - topClearancePx
                } else {
                    defaultSpec.calculateScrollDistance(offset, size, containerSize)
                }
        }
    }

    val carouselHeight by animateDpAsState(
        targetValue = if (carouselHasFocus) 608.px else 418.px,
        animationSpec = FsMotion.spatial(),
        label = "carouselHeight",
    )

    CompositionLocalProvider(LocalBringIntoViewSpec provides heroAwareSpec) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .focusRestorer()
                .topBarDownTarget(),
            state = listState,
            contentPadding = PaddingValues(bottom = FsSpacing.ScreenBottom),
            verticalArrangement = Arrangement.spacedBy(22.px),
        ) {
            item(key = "hero-carousel") {
                Carousel(
                    itemCount = featured.size,
                    carouselState = carouselState,
                    autoScrollDurationMillis = autoScrollDurationMillis,
                    contentTransformStartToEnd = FsMotion.carouselEnter() togetherWith FsMotion.carouselExit(),
                    contentTransformEndToStart = FsMotion.carouselEnter() togetherWith FsMotion.carouselExit(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(carouselHeight)
                        .testTag("hero-carousel")
                        .upToTopBar()
                        .focusProperties {
                            onEnter = {
                                heroEntry(carouselState.activeItemIndex)?.let {
                                    runCatching { it.requestFocus() }
                                }
                                FocusRequester.Default
                            }
                        }
                        .onFocusChanged {
                            carouselBoxFocused = it.isFocused
                            carouselHasFocus = it.hasFocus
                        },
                    carouselIndicator = {
                        if (featured.size > 1) {
                            Row(
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 20.px)
                                    .clip(FsShapes.Pill)
                                    .background(FsColors.SurfaceContainer.copy(alpha = 0.85f))
                                    .padding(horizontal = 14.px, vertical = 8.px),
                            ) {
                                CarouselDefaults.IndicatorRow(
                                    itemCount = featured.size,
                                    activeItemIndex = carouselState.activeItemIndex,
                                )
                            }
                        }
                    },
                ) { index ->
                    val app = featured[index]
                    val isLiked = app.id in likedIds
                    val slideFocus = slideFocusRequesters[index]
                    ImmersiveHeroSlide(
                        app = app,
                        rank = index + 1,
                        weekly = weekly,
                        liked = isLiked,
                        expanded = carouselHasFocus,
                        actionFocus = slideFocus,
                        detailsFocus = slideDetailsRequesters[index],
                        entryFocus = heroEntry(index) ?: slideFocus,
                        onInstall = {
                            onInstall(app.id)
                            returnFocus.value = heroReturnFocusKey(app.id)
                        },
                        onToggleLike = { onToggleLike(app.id) },
                        onDetails = {
                            onOpenApp(app.id)
                            returnFocus.value = heroReturnFocusKey(app.id, details = true)
                        },
                    )
                }
            }

            if (ask != null) {
                item(key = "rate-ask") {
                    RateCard(
                        ask, onRate,
                        // The card goes away: first the focus moves to the banner above it.
                        onLater = { runCatching { activeHeroFocus.requestFocus() }; onRateLater() },
                        modifier = Modifier.padding(horizontal = FsSpacing.ScreenHorizontal).then(firstRow),
                    )
                }
            }

            if (recent.isNotEmpty()) {
                item(key = "recent-row") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.px)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = FsSpacing.ScreenHorizontal),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.px),
                        ) {
                            Icon(Icons.Rounded.NewReleases, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(22.px))
                            Text(t(R.string.recently_added), style = FsType.Heading)
                        }
                        CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                            LazyRow(
                                modifier = Modifier.focusRestorer().then(if (ask == null) firstRow else Modifier),
                                contentPadding = PaddingValues(horizontal = FsSpacing.ScreenHorizontal, vertical = 10.px),
                                horizontalArrangement = Arrangement.spacedBy(18.px),
                            ) {
                                items(recent, key = { it.id }) { a ->
                                    AppBannerCard(
                                        name = a.name,
                                        developer = a.developerName,
                                        icon = a.iconUrl,
                                        cover = a.coverUrl,
                                        rating = a.ratingAvg,
                                        reviews = a.ratingCount,
                                        modifier = Modifier.width(236.px).returnFocusTarget(RECENT_KEY + a.id).testTag("recent-${a.id}"),
                                        onClick = {
                                            onOpenApp(a.id)
                                            returnFocus.value = RECENT_KEY + a.id // the app can be in another row too
                                        },
                                    )
                                }
                                item(key = "see-all-recent") {
                                    SeeAllCard(title = t(R.string.see_all), subtitle = t(R.string.sort_new), onClick = onSeeNewest)
                                }
                            }
                        }
                    }
                }
            }

            if (topRated.isNotEmpty()) {
                item(key = "rated-row") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.px)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = FsSpacing.ScreenHorizontal),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.px),
                        ) {
                            Icon(Icons.Rounded.Star, contentDescription = null, tint = FsColors.Star, modifier = Modifier.size(22.px))
                            Text(t(R.string.top_rated), style = FsType.Heading)
                        }
                        CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                            LazyRow(
                                modifier = Modifier.focusRestorer().then(if (recent.isEmpty() && ask == null) firstRow else Modifier),
                                contentPadding = PaddingValues(horizontal = FsSpacing.ScreenHorizontal, vertical = 10.px),
                                horizontalArrangement = Arrangement.spacedBy(18.px),
                            ) {
                                items(topRated, key = { it.id }) { a ->
                                    AppBannerCard(
                                        name = a.name,
                                        developer = a.developerName,
                                        icon = a.iconUrl,
                                        cover = a.coverUrl,
                                        rating = a.ratingAvg,
                                        reviews = a.ratingCount,
                                        modifier = Modifier.width(236.px).returnFocusTarget(RATED_KEY + a.id).testTag("rated-${a.id}"),
                                        onClick = {
                                            onOpenApp(a.id)
                                            returnFocus.value = RATED_KEY + a.id // the app can be in another row too
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "popular-row") {
                Column(verticalArrangement = Arrangement.spacedBy(12.px)) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = FsSpacing.ScreenHorizontal),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.px),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.TrendingUp, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(22.px))
                        Text(t(if (weekly) R.string.most_liked_week else R.string.most_liked), style = FsType.Heading)
                    }

                    CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                        LazyRow(
                            modifier = Modifier.focusRestorer().then(if (recent.isEmpty() && topRated.isEmpty() && ask == null) firstRow else Modifier),
                            contentPadding = PaddingValues(horizontal = FsSpacing.ScreenHorizontal, vertical = 10.px),
                            horizontalArrangement = Arrangement.spacedBy(18.px),
                        ) {
                            items(rows.take(HOME_POPULAR), key = { it.appId }) { r ->
                                AppBannerCard(
                                    name = r.name,
                                    developer = r.developerName,
                                    icon = r.iconUrl,
                                    cover = r.coverUrl,
                                    rating = r.ratingAvg,
                                    reviews = r.ratingCount,
                                    modifier = Modifier.width(236.px).returnFocusTarget(r.appId).testTag("popular-card-${r.appId}"),
                                    onClick = { onOpenApp(r.appId) },
                                )
                            }
                            item(key = "see-all-charts") {
                                SeeAllCard(
                                    title = t(R.string.see_all),
                                    subtitle = t(R.string.tab_leaderboard),
                                    onClick = onSeeAll,
                                )
                            }
                        }
                    }
                }
            }

            // Not there yet: its place is kept, so nothing below it moves when it arrives.
            val categoriesPending = categoriesLoading && !categoriesFailed && allApps.isEmpty()
            val favoritesPending = favorites == null && categoriesPending && likedIds.isNotEmpty()
            if (!favorites.isNullOrEmpty() || favoritesPending) {
                item(key = "favorites-row") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.px)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = FsSpacing.ScreenHorizontal),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.px),
                        ) {
                            Icon(Icons.Rounded.Favorite, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(22.px))
                            Text(t(R.string.favorites), style = FsType.Heading)
                        }
                        CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                            LazyRow(
                                modifier = Modifier.focusRestorer(),
                                contentPadding = PaddingValues(horizontal = FsSpacing.ScreenHorizontal, vertical = 10.px),
                                horizontalArrangement = Arrangement.spacedBy(18.px),
                            ) {
                                if (favorites == null) items(4) { FsSkeletonBox(Modifier.width(236.px).height(188.px), FsShapes.Card) }
                                items(favorites.orEmpty().take(HOME_FAVORITES), key = { it.id }) { a ->
                                    AppBannerCard(
                                        name = a.name,
                                        developer = a.developerName,
                                        icon = a.iconUrl,
                                        cover = a.coverUrl,
                                        rating = a.ratingAvg,
                                        reviews = a.ratingCount,
                                        modifier = Modifier.width(236.px).returnFocusTarget(FAVORITE_KEY + a.id).testTag("favorite-${a.id}"),
                                        onClick = {
                                            onOpenApp(a.id)
                                            returnFocus.value = FAVORITE_KEY + a.id // the app can be in another row too
                                        },
                                    )
                                }
                                if (favorites != null) item(key = "see-all-favorites") {
                                    SeeAllCard(title = t(R.string.see_all), subtitle = t(R.string.favorites), onClick = onSeeFavorites)
                                }
                            }
                        }
                    }
                }
            }
            if (picks.isNotEmpty()) {
                item(key = "picks-row") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.px)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = FsSpacing.ScreenHorizontal),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.px),
                        ) {
                            Icon(Icons.Rounded.Groups, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(22.px))
                            Text(t(R.string.crew_picks), style = FsType.Heading)
                            Text(t(R.string.crew_picks_text), style = FsType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                            LazyRow(
                                modifier = Modifier.focusRestorer(),
                                contentPadding = PaddingValues(horizontal = FsSpacing.ScreenHorizontal, vertical = 10.px),
                                horizontalArrangement = Arrangement.spacedBy(18.px),
                            ) {
                                items(picks, key = { it.appId }) { r ->
                                    AppBannerCard(
                                        name = r.name,
                                        developer = r.developerName,
                                        icon = r.iconUrl,
                                        cover = r.coverUrl,
                                        rating = r.ratingAvg,
                                        reviews = r.ratingCount,
                                        adult = r.isAdult,
                                        modifier = Modifier.width(236.px).returnFocusTarget(PICK_KEY + r.appId).testTag("pick-${r.appId}"),
                                        onClick = {
                                            if (r.isAdult) onOpenAdult(r.appId) else onOpenApp(r.appId)
                                            returnFocus.value = PICK_KEY + r.appId // the app can be in another row too
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (groups.isNotEmpty() || categoriesFailed || categoriesPending) {
                item(key = "categories-row") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.px)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = FsSpacing.ScreenHorizontal),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.px),
                        ) {
                            Icon(Icons.Rounded.Category, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(22.px))
                            Text(t(R.string.tab_categories), style = FsType.Heading)
                        }
                        if (groups.isNotEmpty()) {
                            CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                                LazyRow(
                                    modifier = Modifier.focusRestorer(),
                                    contentPadding = PaddingValues(horizontal = FsSpacing.ScreenHorizontal, vertical = 10.px),
                                    horizontalArrangement = Arrangement.spacedBy(16.px),
                                ) {
                                    items(groups, key = { it.first.name }) { (cat, apps) ->
                                        HomeCategoryCard(cat, apps.size) { onChooseCategory(cat.name) }
                                    }
                                }
                            }
                        } else if (categoriesPending) {
                            Row(
                                Modifier.padding(horizontal = FsSpacing.ScreenHorizontal, vertical = 10.px),
                                horizontalArrangement = Arrangement.spacedBy(16.px),
                            ) {
                                repeat(5) { FsSkeletonBox(Modifier.size(220.px, 112.px), FsShapes.Card) }
                            }
                        } else {
                            CategoriesRetryRow(
                                retrying = categoriesLoading,
                                onRetry = onRetryCategories,
                            )
                        }
                    }
                }
            }

            if (rows.size > HOME_POPULAR) {
                item(key = "more-popular-row") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.px)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = FsSpacing.ScreenHorizontal),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.px),
                        ) {
                            Icon(Icons.Rounded.Leaderboard, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(22.px))
                            Text(t(R.string.most_liked), style = FsType.Heading)
                        }
                        CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                            LazyRow(
                                modifier = Modifier.focusRestorer(),
                                contentPadding = PaddingValues(horizontal = FsSpacing.ScreenHorizontal, vertical = 10.px),
                                horizontalArrangement = Arrangement.spacedBy(18.px),
                            ) {
                                items(rows.drop(HOME_POPULAR), key = { it.appId }) { r ->
                                    AppBannerCard(
                                        name = r.name,
                                        developer = r.developerName,
                                        icon = r.iconUrl,
                                        cover = r.coverUrl,
                                        rating = r.ratingAvg,
                                        reviews = r.ratingCount,
                                        modifier = Modifier.width(236.px).returnFocusTarget(r.appId),
                                        onClick = { onOpenApp(r.appId) },
                                    )
                                }
                                item(key = "see-all-more-charts") {
                                    SeeAllCard(
                                        title = t(R.string.see_all),
                                        subtitle = t(R.string.tab_leaderboard),
                                        onClick = onSeeAll,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoriesRetryRow(retrying: Boolean, onRetry: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = FsSpacing.ScreenHorizontal)
            .tonalCard(FsShapes.Card, FsColors.SurfaceContainer)
            .padding(horizontal = 24.px, vertical = 18.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.px),
        ) {
            Box(
                Modifier.size(40.px).clip(CircleShape).background(FsColors.PrimaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = FsColors.OnPrimaryContainer,
                    modifier = Modifier.size(20.px),
                )
            }
            Text(
                t(R.string.offline),
                style = FsType.Body,
                color = FsColors.TextNav,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(16.px))
        FsButton(
            text = t(R.string.try_again),
            onClick = onRetry,
            enabled = !retrying,
            kind = ButtonKind.Secondary,
            compact = true,
            icon = Icons.Rounded.Refresh,
        )
    }
}

@Composable
private fun SeeAllCard(title: String, subtitle: String, onClick: () -> Unit) {
    Column(Modifier.width(236.px), verticalArrangement = Arrangement.spacedBy(10.px)) {
        TonalSurface(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            shape = FsShapes.Card,
            container = FsColors.SurfaceContainer,
            focusedContainer = FsColors.SurfaceContainerHigh,
            focusedScale = 1.06f,
        ) {
            Column(
                Modifier.fillMaxSize().padding(18.px),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(44.px).clip(CircleShape).background(FsColors.PrimaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = FsColors.OnPrimaryContainer,
                        modifier = Modifier.size(22.px),
                    )
                }
                Spacer(Modifier.height(10.px))
                Text(title, style = FsType.CardTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = FsType.Small.copy(color = FsColors.TextDim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun HomeCategoryCard(category: Category, count: Int, onClick: () -> Unit) {
    TonalSurface(
        onClick = onClick,
        modifier = Modifier.width(220.px).heightIn(min = 112.px),
        shape = FsShapes.Card,
        container = FsColors.SurfaceContainerLow,
        focusedContainer = FsColors.SurfaceContainerHigh,
        focusedScale = 1.05f,
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 112.px).padding(18.px),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                Modifier.size(36.px).clip(CircleShape).background(FsColors.PrimaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(categoryIcon(category), contentDescription = null, tint = FsColors.OnPrimaryContainer, modifier = Modifier.size(18.px))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.px)) {
                Text(t(category.label), style = FsType.CardTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(tn(R.plurals.count_apps, count), style = FsType.Small.copy(color = FsColors.TextDim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Extracts a saturated dominant color from a banner bitmap for the ambient hero glow.
 * Returns null if the bitmap is mostly neutral grayscale/black/white, or red or green.
 */
private fun sampleAmbientColor(bitmap: Bitmap): Color? {
    val scaled = Bitmap.createScaledBitmap(bitmap, 12, 12, true)
    var rSum = 0f
    var gSum = 0f
    var bSum = 0f
    var weightSum = 0f
    val hsv = FloatArray(3)
    for (y in 0 until scaled.height) {
        for (x in 0 until scaled.width) {
            val px = scaled.getPixel(x, y)
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            android.graphics.Color.RGBToHSV(r, g, b, hsv)
            val sat = hsv[1]
            val valLum = hsv[2]
            if (valLum < 0.14f || valLum > 0.96f) continue
            // Favor richer, saturated hues over washed-out grays.
            val w = sat * sat + 0.08f
            rSum += r * w
            gSum += g * w
            bSum += b * w
            weightSum += w
        }
    }
    if (scaled !== bitmap) scaled.recycle()
    if (weightSum <= 0.1f) return null
    val rAvg = (rSum / weightSum) / 255f
    val gAvg = (gSum / weightSum) / 255f
    val bAvg = (bSum / weightSum) / 255f
    val peak = max(rAvg, max(gAvg, bAvg))
    val floor = min(rAvg, min(gAvg, bAvg))
    if (peak - floor < 0.08f) return null
    return Color(rAvg.coerceIn(0f, 1f), gAvg.coerceIn(0f, 1f), bAvg.coerceIn(0f, 1f)).takeUnless(::isReportHue)
}

/** Red or green: kept for working/broken reports (SPEC §7), so a banner of that colour doesn't tint the page. */
internal fun isReportHue(c: Color): Boolean {
    val peak = maxOf(c.red, c.green, c.blue)
    val range = peak - minOf(c.red, c.green, c.blue)
    if (range == 0f) return false
    val hue = 60f * when (peak) {
        c.red -> ((c.green - c.blue) / range).mod(6f)
        c.green -> (c.blue - c.red) / range + 2f
        else -> (c.red - c.green) / range + 4f
    }
    return hue < 28f || hue > 332f || hue in 80f..172f
}

internal const val HERO_AMBIENT_EXPANDED_BLEND = 0.44f
internal const val HERO_AMBIENT_COLLAPSED_BLEND = 0.34f
internal const val HERO_LEFT_SCRIM_ALPHA = 0.82f

@Composable
private fun ImmersiveHeroSlide(
    app: AppDetail,
    rank: Int,
    weekly: Boolean,
    liked: Boolean,
    expanded: Boolean,
    actionFocus: FocusRequester,
    detailsFocus: FocusRequester,
    /** Which of the two gets focus when it comes into the row of buttons. */
    entryFocus: FocusRequester,
    onInstall: () -> Unit,
    onToggleLike: () -> Unit,
    onDetails: () -> Unit,
) {
    val context = LocalContext.current
    val cover = resolveStorageUrl(app.coverUrl, BuildConfig.SUPABASE_URL)
    val (fallbackTint, _) = remember(app.name) { tileColors(app.name) }
    var extractedTint by remember(app.id) { mutableStateOf<Color?>(null) }
    val ambientTarget = extractedTint ?: fallbackTint
    val ambient by animateColorAsState(
        targetValue = ambientTarget,
        animationSpec = FsMotion.timed(420),
        label = "heroAmbient",
    )

    val bannerWidth by animateDpAsState(if (expanded) 500.px else 430.px, FsMotion.spatial(), label = "heroBannerW")
    val bannerHeight by animateDpAsState(if (expanded) 281.px else 242.px, FsMotion.spatial(), label = "heroBannerH")
    val iconSize by animateDpAsState(if (expanded) 96.px else 80.px, FsMotion.spatial(), label = "heroIconSize")

    Box(Modifier.fillMaxSize().background(FsColors.Background)) {
        // Clean ambient radial backdrop tinted by the banner's dominant color.
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        Brush.radialGradient(
                            0.0f to lerp(FsColors.Background, ambient, if (expanded) HERO_AMBIENT_EXPANDED_BLEND else HERO_AMBIENT_COLLAPSED_BLEND),
                            0.55f to lerp(FsColors.Background, ambient, if (expanded) 0.16f else 0.12f),
                            1.0f to FsColors.Background,
                            center = Offset(size.width * 0.74f, size.height * 0.50f),
                            radius = size.width * 0.68f,
                        ),
                    )
                },
        )
        // Localized dark scrim behind the left metadata column so Accent, Working, and
        // Broken labels stay >= 4.5:1 during expanded radial glows while preserving the
        // ambient glow behind the right banner artwork.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to FsColors.Background.copy(alpha = HERO_LEFT_SCRIM_ALPHA),
                        0.50f to FsColors.Background.copy(alpha = HERO_LEFT_SCRIM_ALPHA),
                        0.72f to Color.Transparent,
                    ),
                ),
        )
        // Subtle bottom fade into #0B0D11 page background so the row below separates cleanly.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.64f to Color.Transparent,
                        1.0f to FsColors.Background,
                    ),
                ),
        )

        Row(
            Modifier
                .fillMaxSize()
                .padding(
                    start = FsSpacing.ScreenHorizontal,
                    end = FsSpacing.ScreenHorizontal,
                    top = 96.px,
                    bottom = if (expanded) 52.px else 36.px,
                ),
            horizontalArrangement = Arrangement.spacedBy(48.px),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left: typography, metadata & primary actions
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(if (expanded) 14.px else 10.px),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.px),
                ) {
                    Icon(Icons.Rounded.Star, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(16.px))
                    Text(
                        t(R.string.rank_phrase, rank, t(if (weekly) R.string.phrase_week else R.string.phrase_all)),
                        style = FsType.Eyebrow,
                    )
                }

                val titlePx = when {
                    app.name.length > 30 -> 38
                    app.name.length > 18 -> 46
                    else -> if (expanded) 60 else 54
                }
                Text(
                    app.name,
                    style = grotesk(titlePx, tracking = -0.02f, lineHeight = 1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    app.description,
                    style = inter(if (expanded) 17 else 16, color = FsColors.TextNav, lineHeight = 1.45f),
                    maxLines = if (expanded) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 520.px),
                )
                RatingLabel(app.ratingAvg, app.ratingCount)
                Row(
                    Modifier.padding(top = 6.px).focusRestorer(entryFocus).upToTopBar(),
                    horizontalArrangement = Arrangement.spacedBy(12.px),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val state = rememberInstallState(app.packageName, app.latest?.versionCode ?: 0, app.certSha256)
                    MainActionButton(app.id, app.packageName, state, onInstall, Modifier.testTag("hero-action-${app.id}").focusRequester(actionFocus).topBarDownTarget().upToTopBar())
                    UninstallButton(app.packageName, state, Modifier.upToTopBar())
                    FsButton(
                        text = t(R.string.details),
                        onClick = onDetails,
                        modifier = Modifier.testTag("hero-details-${app.id}").focusRequester(detailsFocus).upToTopBar(),
                        kind = ButtonKind.Ghost,
                        icon = Icons.Rounded.Info,
                    )
                    val likeInteraction = remember { MutableInteractionSource() }
                    val likeFocused by likeInteraction.collectIsFocusedAsState()
                    val likeHovered by likeInteraction.collectIsHoveredAsState()
                    val likePressed by likeInteraction.collectIsPressedAsState()
                    var prevLiked by remember(app.id) { mutableStateOf(liked) }
                    val popScale = remember(app.id) { Animatable(1f) }
                    val breakProgress = remember(app.id) { Animatable(0f) }

                    LaunchedEffect(app.id, liked) {
                        if (liked && !prevLiked) {
                            breakProgress.snapTo(0f)
                            popScale.snapTo(0.72f)
                            popScale.animateTo(1.26f, FsMotion.fastEffects())
                            popScale.animateTo(1f, FsMotion.spatial())
                        } else if (!liked && prevLiked) {
                            popScale.snapTo(1f)
                            breakProgress.snapTo(0f)
                            breakProgress.animateTo(1f, FsMotion.effects())
                            breakProgress.snapTo(0f)
                        }
                        prevLiked = liked
                    }

                    val fillProgress by animateFloatAsState(
                        targetValue = if (liked) 1f else 0f,
                        animationSpec = FsMotion.spatial(),
                        label = "heartFill",
                    )
                    val pressScale by animateFloatAsState(
                        targetValue = if (likePressed) 0.80f else 1f,
                        animationSpec = FsMotion.spatial(),
                        label = "heartPress",
                    )
                    val heartOutlineColor by animateColorAsState(
                        targetValue = if (liked || likeFocused || likeHovered) FsColors.Accent else FsColors.Text,
                        animationSpec = FsMotion.effects(),
                        label = "heartOutlineColor",
                    )

                    Surface(
                        onClick = onToggleLike,
                        interactionSource = likeInteraction,
                        modifier = Modifier
                            .height(48.px)
                            .upToTopBar()
                            .focusProperties { right = FocusRequester.Cancel },
                        shape = ClickableSurfaceDefaults.shape(CircleShape),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = if (liked) FsColors.PrimaryContainer else FsColors.SurfaceContainerHigh,
                            contentColor = if (liked) FsColors.OnPrimaryContainer else FsColors.Text,
                            focusedContainerColor = if (liked) FsColors.PrimaryContainer else FsColors.SurfaceContainerHighest,
                            focusedContentColor = if (liked) FsColors.OnPrimaryContainer else FsColors.Text,
                        ),
                        border = ClickableSurfaceDefaults.border(
                            border = Border.None,
                            focusedBorder = Border.None,
                        ),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(horizontal = 18.px),
                            horizontalArrangement = Arrangement.spacedBy(8.px),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.px)
                                    .graphicsLayer {
                                        val s = popScale.value * pressScale
                                        scaleX = s
                                        scaleY = s
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.FavoriteBorder,
                                    contentDescription = t(if (liked) R.string.liked else R.string.like),
                                    tint = heartOutlineColor,
                                    modifier = Modifier
                                        .matchParentSize()
                                        .graphicsLayer {
                                            alpha = if (breakProgress.value > 0.001f) 1f else (1f - fillProgress * 0.85f).coerceIn(0f, 1f)
                                        },
                                )
                                Icon(
                                    Icons.Rounded.Favorite,
                                    contentDescription = null,
                                    tint = FsColors.Accent,
                                    modifier = Modifier
                                        .matchParentSize()
                                        .graphicsLayer {
                                            val hidden = breakProgress.value > 0.001f
                                            scaleX = fillProgress
                                            scaleY = fillProgress
                                            alpha = if (hidden) 0f else fillProgress.coerceIn(0f, 1f)
                                        },
                                )
                                if (breakProgress.value > 0.001f) {
                                    Icon(
                                        Icons.Rounded.Favorite,
                                        contentDescription = null,
                                        tint = FsColors.Accent,
                                        modifier = Modifier
                                            .matchParentSize()
                                            .graphicsLayer {
                                                val p = breakProgress.value
                                                translationX = -size.width * 0.24f * p
                                                translationY = size.height * 0.10f * p
                                                rotationZ = -16f * p
                                                val s = 1f - 0.16f * p
                                                scaleX = s
                                                scaleY = s
                                                alpha = (1f - p).coerceIn(0f, 1f)
                                            }
                                            .drawWithContent {
                                                clipRect(right = size.width / 2f) { this@drawWithContent.drawContent() }
                                            },
                                    )
                                    Icon(
                                        Icons.Rounded.Favorite,
                                        contentDescription = null,
                                        tint = FsColors.Accent,
                                        modifier = Modifier
                                            .matchParentSize()
                                            .graphicsLayer {
                                                val p = breakProgress.value
                                                translationX = size.width * 0.24f * p
                                                translationY = size.height * 0.10f * p
                                                rotationZ = 16f * p
                                                val s = 1f - 0.16f * p
                                                scaleX = s
                                                scaleY = s
                                                alpha = (1f - p).coerceIn(0f, 1f)
                                            }
                                            .drawWithContent {
                                                clipRect(left = size.width / 2f) { this@drawWithContent.drawContent() }
                                            },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Right: crisp sized-down 16:9 banner + overlapping app icon
            if (cover != null) {
                Box(Modifier.width(bannerWidth + 28.px).height(bannerHeight + 24.px)) {
                    AsyncImage(
                        model = remember(cover) {
                            ImageRequest.Builder(context)
                                .data(cover)
                                .allowHardware(false)
                                .build()
                        },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onSuccess = { state ->
                            runCatching { sampleAmbientColor(state.result.image.toBitmap()) }.getOrNull()?.let {
                                extractedTint = it
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(bannerWidth, bannerHeight)
                            .shadow(
                                elevation = 24.px,
                                shape = FsShapes.Hero,
                                clip = false,
                                ambientColor = ambient.copy(alpha = 0.45f),
                                spotColor = ambient.copy(alpha = 0.45f),
                            )
                            .clip(FsShapes.Hero)
                            .background(FsColors.SurfaceContainer)
                            .border(Hairline, FsColors.OutlineVariant.copy(alpha = 0.45f), FsShapes.Hero),
                    )
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .offset(y = (-4).px)
                            .size(iconSize + 8.px)
                            .clip(RoundedCornerShape(iconSize * 0.29f + 4.px))
                            .background(FsColors.Background)
                            .padding(4.px),
                    ) {
                        AppIcon(
                            url = app.iconUrl,
                            name = app.name,
                            size = iconSize,
                        )
                    }
                }
            } else {
                Box(
                    Modifier
                        .size(if (expanded) 240.px else 210.px)
                        .shadow(
                            elevation = 24.px,
                            shape = RoundedCornerShape(60.px),
                            clip = false,
                            ambientColor = ambient.copy(alpha = 0.45f),
                            spotColor = ambient.copy(alpha = 0.45f),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(
                        url = app.iconUrl,
                        name = app.name,
                        size = if (expanded) 220.px else 190.px,
                        radius = 52.px,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeLoadingSkeleton() {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(22.px)) {
            FsSkeletonBox(Modifier.fillMaxWidth().height(418.px), RectangleShape)
            Column(Modifier.padding(horizontal = FsSpacing.ScreenHorizontal), verticalArrangement = Arrangement.spacedBy(14.px)) {
                FsSkeletonBox(Modifier.size(190.px, 22.px), FsShapes.Pill)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.px)) {
                    repeat(4) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.px)) {
                            FsSkeletonBox(Modifier.fillMaxWidth().aspectRatio(16f / 9f), FsShapes.Card)
                            FsSkeletonBox(Modifier.width(140.px).height(16.px), FsShapes.Small)
                        }
                    }
                }
            }
        }
        FsContainedLoadingIndicator(Modifier.align(Alignment.Center))
    }
}

// =============================================================== Leaderboard (M3 ListItem + TabRow)

class LeaderboardVm : ViewModel() {
    val model = LeaderboardModel(
        scope = viewModelScope,
        describe = { OFFLINE },
        cachedLeaderboard = { Services.catalog.cachedLeaderboard(it) },
        fetchLeaderboard = { Services.catalog.leaderboard(it) },
        cachedApps = { Services.catalog.cachedApps() },
        fetchApps = { Services.catalog.allApps() },
        fetchIsLiked = { Services.account.isLiked(it) },
        toggleLikeRemote = { appId, wasLiked -> toggleLike(appId, wasLiked) },
    ).also { it.load() }

    val period get() = model.period
    val loadedPeriod get() = model.loadedPeriod
    val focused get() = model.focused
    val liked get() = model.liked
    val rows get() = model.rows
    val apps get() = model.apps
    val isRefreshingRows get() = model.isRefreshingRows
    val isLoadingApps get() = model.isLoadingApps

    fun select(p: Period, immediate: Boolean = true) = model.select(p, immediate)
    fun retry() = model.retry()
    fun onResume() = model.onResume()
    fun focus(row: LeaderRow?) = model.focus(row)
    fun toggleLike() = model.toggleLike()
}

private fun periodLabel(p: Period) = t(when (p) { Period.Week -> R.string.period_week; Period.Month -> R.string.period_month; Period.All -> R.string.period_all; Period.Rising -> R.string.period_rising })
private fun periodPhrase(p: Period) = t(when (p) { Period.Week -> R.string.phrase_week; Period.Month -> R.string.phrase_month; Period.All -> R.string.phrase_all; Period.Rising -> R.string.phrase_rising })
private fun noneYet(p: Period) = t(when (p) { Period.Week -> R.string.none_week; Period.Month -> R.string.none_month; Period.All -> R.string.none_all; Period.Rising -> R.string.none_rising })

internal fun fallbackPeriods(current: Period): List<Period> =
    listOf(Period.Month, Period.All, Period.Week).filter { it != current }.take(2)

@Composable
fun LeaderboardScreen(
    onOpenApp: (String) -> Unit,
    onInstall: (String) -> Unit,
    onBrowseApps: () -> Unit = {},
    onMyApps: () -> Unit = {},
    onEnterCode: () -> Unit = {},
) {
    val vm: LeaderboardVm = viewModel()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResume() }
    Column(verticalArrangement = Arrangement.spacedBy(FsSpacing.Lg)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Leaderboard, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(28.px))
                Text(t(R.string.leaderboard), style = FsType.Title)
            }
            val density = androidx.compose.ui.platform.LocalDensity.current
            var segmentedWidthPx by remember { mutableIntStateOf(0) }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.px),
            ) {
                Box(Modifier.onSizeChanged { segmentedWidthPx = it.width }) {
                    Segmented(
                        options = Period.entries,
                        selected = vm.period,
                        label = ::periodLabel,
                        onSelect = { vm.select(it, immediate = true) },
                        onFocusSelect = { vm.select(it, immediate = false) },
                    )
                }
                Box(
                    Modifier
                        .width(with(density) { segmentedWidthPx.toDp() })
                        .height(2.px),
                ) {
                    if (vm.isRefreshingRows) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxSize().clip(FsShapes.Pill),
                            color = FsColors.Accent,
                            trackColor = FsColors.SurfaceContainerHigh,
                        )
                    }
                }
            }
        }
        Loaded(
            loader = vm.rows,
            skeleton = {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.px)) {
                    FsLoadingList(6, 76.px, Modifier.weight(1f))
                    FsSkeletonBox(Modifier.width(380.px).fillMaxHeight().padding(bottom = FsSpacing.ScreenBottom), FsShapes.Hero)
                }
            },
            isEmpty = { it.isEmpty() },
            emptyRecovery = {
                val primary = if (vm.period != Period.All) {
                    RecoveryAction(periodLabel(Period.All), Icons.Rounded.Leaderboard) { vm.select(Period.All) }
                } else {
                    RecoveryAction(t(R.string.recovery_browse_all), Icons.Rounded.Apps, onBrowseApps)
                }
                RecoveryConfig(
                    icon = Icons.Rounded.Leaderboard,
                    title = noneYet(vm.period),
                    body = t(R.string.recovery_charts_empty_body),
                    primaryAction = primary,
                    alternativesTitle = t(R.string.recovery_try_instead),
                    chips = fallbackPeriods(vm.period).map { p ->
                        RecoveryAction(periodLabel(p), Icons.Rounded.Leaderboard) { vm.select(p) }
                    },
                    shortcuts = listOf(
                        RecoveryAction(t(R.string.recovery_browse_all), Icons.Rounded.Apps, onBrowseApps),
                        RecoveryAction(t(R.string.enter_a_code), Icons.Rounded.Dialpad, onEnterCode),
                    ),
                    upToTopBar = false,
                )
            },
            errorShortcuts = listOf(
                RecoveryAction(t(R.string.tab_myapps), Icons.Rounded.Apps, onMyApps),
                RecoveryAction(t(R.string.enter_a_code), Icons.Rounded.Dialpad, onEnterCode),
            ),
            upToTopBar = false,
            autoFocusPrimary = false, // each period tab loads as it is passed: the tabs keep focus
            onRetry = vm::retry,
        ) { rows ->
            LeaderboardContent(
                rows = rows,
                period = vm.loadedPeriod,
                focused = vm.focused,
                onFocus = vm::focus,
                app = { vm.apps.value?.get(it) },
                appsLoading = vm.isLoadingApps,
                liked = vm.liked,
                onOpen = onOpenApp,
                onInstall = onInstall,
                onLike = vm::toggleLike,
                refreshing = vm.isRefreshingRows,
            )
        }
    }
}

/** The chart, and beside it the panel of the app that has focus, or had it last. */
@Composable
internal fun LeaderboardContent(
    rows: List<LeaderRow>,
    period: Period,
    focused: LeaderRow?,
    onFocus: (LeaderRow) -> Unit,
    app: (String) -> AppSummary?,
    appsLoading: Boolean,
    liked: Boolean,
    onOpen: (String) -> Unit,
    onInstall: (String) -> Unit,
    onLike: () -> Unit,
    /** Another period is on its way: these rows are dimmed until it's here. */
    refreshing: Boolean = false,
) {
    val panelFocus = remember { FocusRequester() }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.px)) {
        LazyColumn(
            Modifier.weight(1f).alpha(if (refreshing) 0.5f else 1f).testTag("chart-rows").focusRestorer().topBarDownTarget(),
            verticalArrangement = Arrangement.spacedBy(FsSpacing.Xs),
            contentPadding = PaddingValues(start = 4.px, top = 4.px, end = 4.px, bottom = FsSpacing.ScreenBottom),
        ) {
            items(rows, key = { it.appId }) { row ->
                LeaderRowItem(
                    row = row,
                    period = period,
                    selected = focused?.appId == row.appId,
                    onFocus = { onFocus(row) },
                    onClick = { onOpen(row.appId) },
                    // To this app's buttons. Left to itself, focus goes to the period tabs, which are nearer.
                    modifier = if (focused != null) Modifier.focusProperties { right = panelFocus } else Modifier,
                )
            }
        }
        focused?.let { f ->
            Crossfade(targetState = f.appId, animationSpec = FsMotion.fastEffects(), label = "leaderPanel") { id ->
                val current = rows.firstOrNull { it.appId == id } ?: f
                LeaderPanel(
                    f = current,
                    app = app(id),
                    appsLoading = appsLoading,
                    period = period,
                    liked = liked,
                    onOpen = { onOpen(id) },
                    onInstall = { onInstall(id) },
                    onLike = onLike,
                    // Not the panel that is fading out.
                    mainFocus = if (id == f.appId) Modifier.focusRequester(panelFocus) else Modifier,
                )
            }
        }
    }
}

@Composable
private fun LeaderRowItem(
    row: LeaderRow,
    period: Period,
    selected: Boolean,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val rankColor by animateColorAsState(if (focused || selected) FsColors.Text else FsColors.RankDim, FsMotion.effects(), label = "rankColor")
    val countColor by animateColorAsState(if (focused) FsColors.Accent else FsColors.Text, FsMotion.effects(), label = "countColor")

    ListItem(
        selected = selected,
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .returnFocusTarget(row.appId)
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocus() },
        shape = ListItemDefaults.shape(FsShapes.Tile),
        colors = ListItemDefaults.colors(
            containerColor = FsColors.SurfaceContainerLow,
            contentColor = FsColors.Text,
            focusedContainerColor = FsColors.SurfaceContainerHigh,
            focusedContentColor = FsColors.Text,
            selectedContainerColor = FsColors.SurfaceContainer,
            selectedContentColor = FsColors.Text,
            focusedSelectedContainerColor = FsColors.SurfaceContainerHigh,
            focusedSelectedContentColor = FsColors.Text,
        ),
        border = ListItemDefaults.border(
            border = Border.None,
            selectedBorder = Border.None,
            focusedBorder = Border(BorderStroke(FocusBorder, FsColors.Accent), shape = FsShapes.Tile),
            focusedSelectedBorder = Border(BorderStroke(FocusBorder, FsColors.Accent), shape = FsShapes.Tile),
        ),
        scale = ListItemDefaults.scale(focusedScale = 1f),
        leadingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.px)) {
                Text("%02d".format(row.rank), style = grotesk(36, lineHeight = 1f, color = rankColor), modifier = Modifier.width(50.px))
                AppIcon(row.iconUrl, row.name, 46.px, radius = 14.px)
            }
        },
        headlineContent = {
            Text(row.name, style = inter(17, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        supportingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.px)) {
                CardRating(row.ratingAvg, row.ratingCount)
                Text(row.developerName, style = FsType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.px)) {
                Row(
                    Modifier.width(116.px),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Favorite, contentDescription = null, tint = if (focused) FsColors.Accent else FsColors.TextDim, modifier = Modifier.size(14.px))
                    Spacer(Modifier.width(5.px))
                    Text(
                        formatLikesLabel(if (period == Period.All) row.likeCount else row.periodLikes.toInt(), isDelta = period != Period.All),
                        style = grotesk(22, color = countColor),
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
    )
}

@Composable
internal fun LeaderPanel(
    f: LeaderRow,
    app: AppSummary?,
    appsLoading: Boolean,
    period: Period,
    liked: Boolean,
    onOpen: () -> Unit,
    onInstall: () -> Unit,
    onLike: () -> Unit,
    /** For the main button: Install, Update, Open or Details. */
    mainFocus: Modifier = Modifier,
) {
    Column(
        Modifier
            .width(380.px)
            .fillMaxHeight()
            .padding(bottom = FsSpacing.ScreenBottom)
            .tonalCard(FsShapes.Hero, FsColors.SurfaceContainer)
            .padding(26.px),
        verticalArrangement = Arrangement.spacedBy(FsSpacing.Sm),
    ) {
        // The buttons below take their height first; with long words or large text this part gives way, not they.
        Column(Modifier.weight(1f).clipToBounds(), verticalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.px), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(f.iconUrl, f.name, 56.px, radius = 16.px)
                Column {
                    Text(f.name, style = FsType.Heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t(R.string.rank_phrase, f.rank, periodPhrase(period)), style = FsType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Column {
                Text(formatCount(f.likeCount), style = grotesk(56, tracking = -0.03f, lineHeight = 0.95f))
                Row(Modifier.padding(top = 4.px), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Favorite, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(16.px))
                    Spacer(Modifier.width(6.px))
                    Text(t(R.string.likes_word), style = FsType.Small.copy(color = FsColors.TextDim))
                    if (period == Period.Week || period == Period.Month) {
                        Text(" · ", style = FsType.Small.copy(color = FsColors.TextDim))
                        Text("+${formatCount(f.periodLikes.toInt())} ${periodPhrase(period)}", style = FsType.Small.copy(fontWeight = FontWeight(600), color = FsColors.Accent), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            RatingLabel(f.ratingAvg, f.ratingCount)
            Box(Modifier.fillMaxWidth().height(1.px).background(FsColors.OutlineVariant))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.px)) {
                    Icon(Icons.Rounded.Tag, contentDescription = null, tint = FsColors.TextDim, modifier = Modifier.size(16.px))
                    Text(t(R.string.short_code), style = FsType.Small.copy(color = FsColors.TextDim))
                }
                Text(f.shortCode ?: "—", style = grotesk(26, tracking = 0.08f))
            }
        }
        var sharing by rememberSaveable(f.appId) { mutableStateOf(false) }
        if (app != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.px)) {
                val state = rememberInstallState(app.packageName, app.latest?.versionCode ?: 0, app.certSha256.orEmpty())
                MainActionButton(app.id, app.packageName, state, onInstall, mainFocus.weight(1f), padH = 12)
                UninstallButton(app.packageName, state, Modifier.weight(1f), padH = 12)
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.px),
            ) {
                FsButton(
                    text = t(R.string.details),
                    onClick = onOpen,
                    modifier = mainFocus.fillMaxWidth(),
                    kind = ButtonKind.Ghost,
                    icon = Icons.Rounded.Info,
                    padH = 12,
                )
                if (appsLoading) {
                    Text(
                        t(R.string.upd_checking),
                        style = FsType.Small.copy(color = FsColors.TextDim),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.px)) {
            FsButton(
                text = if (liked) t(R.string.liked) else t(R.string.like),
                onClick = onLike,
                modifier = Modifier.weight(1f),
                selected = liked,
                icon = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                padH = 12,
            )
            f.shortCode?.let {
                FsButton(
                    text = t(R.string.share),
                    onClick = { sharing = true },
                    modifier = Modifier.weight(1f),
                    kind = ButtonKind.Ghost,
                    icon = Icons.Rounded.Share,
                    padH = 12,
                )
            }
        }
        f.shortCode?.let { code -> if (sharing) ShareDialog(code, f.name, iconUrl = f.iconUrl, likeCount = f.likeCount, onClose = { sharing = false }) }
    }
}

/** Whether any accessibility service is on, kept up to date. */
@Composable
private fun accessibilityOn(): Boolean {
    val manager = LocalContext.current.getSystemService(AccessibilityManager::class.java) ?: return false
    var on by remember { mutableStateOf(manager.isEnabled) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.AccessibilityStateChangeListener { on = it }
        manager.addAccessibilityStateChangeListener(listener)
        on = manager.isEnabled
        onDispose { manager.removeAccessibilityStateChangeListener(listener) }
    }
    return on
}
