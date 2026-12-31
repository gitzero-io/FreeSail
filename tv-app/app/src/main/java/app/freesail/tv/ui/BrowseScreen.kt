package app.freesail.tv.ui

import android.app.Application
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Text
import app.freesail.tv.BuildConfig
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.data.AppSummary
import app.freesail.tv.ui.components.Shimmer
import app.freesail.tv.ui.theme.FsReveal
import app.freesail.tv.util.AppFilter
import app.freesail.tv.util.BrowseChoice
import app.freesail.tv.util.BrowseModel
import app.freesail.tv.util.BrowseSort
import app.freesail.tv.util.BrowseState
import app.freesail.tv.util.Category
import app.freesail.tv.util.Loader
import app.freesail.tv.util.Kind
import app.freesail.tv.util.groupOf
import app.freesail.tv.util.t

// =============================================================== Apps (roadmap 0.10 item 17)

/** Kept for the whole activity like the other tabs: the chips and the place in the list survive a visit to an app page. */
class BrowseVm(app: Application) : AndroidViewModel(app) {
    val model = BrowseModel(
        viewModelScope, { OFFLINE },
        cached = { Services.catalog.cachedBrowse(it) },
    ) { choice, cursor -> Services.catalog.browse(choice, cursor) }.also { it.load() }

    /** Only for the numbers on the chips. */
    val adult = Loader(viewModelScope, { OFFLINE }) { if (BuildConfig.ADULT_SECTION) Services.catalog.adultApps() else emptyList() }.also { it.load() }

    /** Where the grid is scrolled to. A new choice starts at the top. */
    var grid by mutableStateOf(LazyGridState())
        private set

    fun select(choice: BrowseChoice) {
        if (model.select(choice)) grid = LazyGridState()
    }
}

/**
 * Apps: a row of category chips, the kinds in the chosen one, a row to sort and filter, and the apps, loaded a page at a time.
 *
 * [chosen] is the category's name, or null for all apps. [focusFirstCard] is for a category
 * picked on another page: it opens without filters, and focus goes to its first app, once, as soon as it's there.
 */
@Composable
fun AppsScreen(
    onOpenApp: (String) -> Unit,
    onOpenAdult: (String) -> Unit,
    chosen: String?,
    onChoose: (String?) -> Unit,
    onMyApps: () -> Unit = {},
    onEnterCode: () -> Unit = {},
    onSearch: () -> Unit = {},
    focusFirstCard: Boolean = false,
    onFocusedFirstCard: () -> Unit = {},
    /** With [focusFirstCard]: opens with the newest apps first. */
    newest: Boolean = false,
) {
    val vm: BrowseVm = viewModel()
    val catalog: CatalogVm = viewModel() // only for the numbers on the chips; Home has usually loaded it
    val m = vm.model
    val category = remember(chosen) { Category.entries.firstOrNull { it.name == chosen } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { m.refreshIfStale() }
    val choice = m.choice
    // Picked on another page, whose number counts everything in it.
    val fresh = focusFirstCard && choice != choice.openedOn(category, newest)
    LaunchedEffect(category, fresh) {
        if (fresh) vm.select(choice.openedOn(category, newest))
        else if (choice.category != category) vm.select(BrowseChoice(category, choice.sort, only = choice.only))
    }
    val counts = remember(catalog.apps.value, vm.adult.value) {
        val all = catalog.apps.value.orEmpty()
        // The server never lists 18+ apps under Kids. Without the big list there are no numbers at all.
        val listed = if (all.isEmpty()) all else all + vm.adult.value.orEmpty().filter { it.category != Category.Kids.key }
        listed.mapNotNull { it.category }.groupingBy { it }.eachCount()
    }
    AppsContent(
        // Until the choice above has been made, the apps are still another category's.
        state = if (choice.category == category && !fresh) m.state else BrowseState.Loading,
        choice = choice.copy(category = category, kind = choice.kind?.takeIf { it.group == category }),
        counts = counts,
        grid = vm.grid,
        onCategory = { onChoose(it?.name) },
        // A choice made here counts, also while the page it was opened for is still loading.
        onChoice = { onFocusedFirstCard(); vm.select(it) },
        onShowAll = { vm.select(BrowseChoice(sort = choice.sort)); onChoose(null) },
        onRetry = m::load,
        onEnd = m::loadMore,
        onOpenApp = onOpenApp,
        onOpenAdult = onOpenAdult,
        onMyApps = onMyApps,
        onEnterCode = onEnterCode,
        onSearch = onSearch,
        focusFirstCard = focusFirstCard,
        onFocusedFirstCard = onFocusedFirstCard,
    )
}

@Composable
internal fun AppsContent(
    state: BrowseState,
    choice: BrowseChoice,
    /** How many apps are in each category, by its key. */
    counts: Map<String, Int>,
    grid: LazyGridState,
    onCategory: (Category?) -> Unit,
    /** Another kind, order or filter in the same group. */
    onChoice: (BrowseChoice) -> Unit,
    onRetry: () -> Unit,
    onEnd: () -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenAdult: (String) -> Unit = {},
    onMyApps: () -> Unit = {},
    onEnterCode: () -> Unit = {},
    onSearch: () -> Unit = {},
    onShowAll: () -> Unit = { onCategory(null) },
    focusFirstCard: Boolean = false,
    onFocusedFirstCard: () -> Unit = {},
) {
    val category = choice.category
    val firstCard = remember { FocusRequester() }
    val chosenChip = remember { FocusRequester() }
    val tryAgain = remember { FocusRequester() }
    // The error may take focus only after its own Try again, never from the category and sort rows.
    var retried by remember(choice) { mutableStateOf(false) }
    val retry = { retried = true; onRetry() }
    LaunchedEffect(focusFirstCard, state) {
        if (!focusFirstCard || state == BrowseState.Loading) return@LaunchedEffect
        val apps = (state as? BrowseState.Loaded)?.apps
        // Nothing to land on in an empty category: its chip.
        (if (apps == null) tryAgain else if (apps.isEmpty()) chosenChip else firstCard).requestWhenReady()
        onFocusedFirstCard()
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.px)) {
        CategoryChips(category, counts, chosenChip, onCategory)
        KindChips(choice, counts, onChoice)
        SortAndFilters(choice, onChoice)
        // When what had focus below goes away (Try again, a card that isn't in the new list), it moves to the chosen category.
        Box(Modifier.keepFocus(state::class to choice, chosenChip)) {
            FsReveal(loading = state == BrowseState.Loading) {
                when (state) {
                    BrowseState.Loading -> Shimmer { FsLoadingGrid(4, 8) }
                    is BrowseState.Failed -> LoadFailed(
                        message = state.message,
                        onRetry = retry,
                        shortcuts = listOf(
                            RecoveryAction(t(R.string.tab_myapps), Icons.Rounded.Apps, onMyApps),
                            RecoveryAction(t(R.string.enter_a_code), Icons.Rounded.Dialpad, onEnterCode),
                        ),
                        autoFocusPrimary = retried,
                        registerTopBarDownTarget = false,
                        upToTopBar = false,
                        primaryFocus = tryAgain,
                    )
                    is BrowseState.Loaded -> when {
                        state.apps.isNotEmpty() -> AppsGrid(state, grid, firstCard, onOpenApp, onOpenAdult, onEnd)
                        category != null || choice.only.isNotEmpty() -> FsRecoverySurface(
                            RecoveryConfig(
                                icon = category?.let(::categoryIcon) ?: Icons.Rounded.Apps,
                                title = t(if (choice.only.isEmpty()) R.string.browse_empty else R.string.browse_empty_filters),
                                body = "",
                                primaryAction = RecoveryAction(t(R.string.recovery_browse_all), Icons.Rounded.Apps, onShowAll),
                                autoFocusPrimary = false,
                                registerTopBarDownTarget = false,
                                upToTopBar = false,
                            ),
                        )
                        else -> FsRecoverySurface(
                            RecoveryConfig(
                                icon = Icons.Rounded.Apps,
                                title = t(R.string.none_all),
                                body = t(R.string.recovery_apps_empty_body),
                                primaryAction = RecoveryAction(t(R.string.try_again), Icons.Rounded.Refresh, retry),
                                alternativesTitle = t(R.string.recovery_try_instead),
                                shortcuts = listOf(
                                    RecoveryAction(t(R.string.tab_myapps), Icons.Rounded.Apps, onMyApps),
                                    RecoveryAction(t(R.string.enter_a_code), Icons.Rounded.Dialpad, onEnterCode),
                                    RecoveryAction(t(R.string.tab_search), Icons.Rounded.Search, onSearch),
                                ),
                                autoFocusPrimary = retried,
                                registerTopBarDownTarget = false,
                                upToTopBar = false,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryChips(category: Category?, counts: Map<String, Int>, chosenChip: FocusRequester, onCategory: (Category?) -> Unit) {
    val rowFocus = remember { FocusRequester() }
    val rowState = rememberLazyListState()
    val canScrollForward by remember { derivedStateOf { rowState.canScrollForward } }
    val chipFadeAlpha by animateFloatAsState(if (canScrollForward) 1f else 0f, FsMotion.fastEffects(), label = "chipFadeAlpha")
    // Opened on a category further along the row: bring its chip into view.
    // All comes first, and has to be on screen to get the focus an empty category leaves behind.
    LaunchedEffect(category) { rowState.scrollToItem(if (category == null) 0 else Category.entries.indexOf(category)) }
    Box(Modifier.fillMaxWidth()) {
        LazyRow(
            state = rowState,
            modifier = Modifier.fillMaxWidth().focusRestorer(chosenChip).focusRequester(rowFocus).topBarDownTarget(rowFocus),
            contentPadding = PaddingValues(horizontal = 4.px, vertical = 4.px),
            horizontalArrangement = Arrangement.spacedBy(10.px),
        ) {
            item(key = "all") {
                CategoryFilterChip(
                    t(R.string.filter_all), Icons.Rounded.Apps, category == null, { onCategory(null) },
                    if (category == null) Modifier.focusRequester(chosenChip) else Modifier,
                )
            }
            items(Category.entries, key = { it.name }) { c ->
                val n = counts.filterKeys { groupOf(it) == c }.values.sum().takeIf { it > 0 }
                CategoryFilterChip(
                    if (n == null) t(c.label) else "${t(c.label)} · $n", categoryIcon(c), category == c,
                    { onCategory(if (category == c) null else c) },
                    if (category == c) Modifier.focusRequester(chosenChip) else Modifier,
                )
            }
        }
        if (chipFadeAlpha > 0.01f) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = chipFadeAlpha },
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .width(72.px)
                        .fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, FsColors.Background),
                            ),
                        ),
                )
            }
        }
    }
}

/** The categories inside the chosen group, if it has more than one. */
@Composable
private fun KindChips(choice: BrowseChoice, counts: Map<String, Int>, onChoice: (BrowseChoice) -> Unit) {
    val kinds = Kind.of(choice.category)
    if (kinds.isEmpty()) return
    ScrollingChips {
        CategoryFilterChip(t(R.string.filter_all), null, choice.kind == null, { onChoice(choice.copy(kind = null)) }, Modifier.testTag("kind-all"))
        kinds.forEach { k ->
            val n = counts[k.key]
            CategoryFilterChip(
                if (n == null) t(k.label) else "${t(k.label)} · $n", null, choice.kind == k,
                { onChoice(choice.copy(kind = if (choice.kind == k) null else k)) }, Modifier.testTag("kind-${k.key}").stopRight(k == kinds.last()),
            )
        }
    }
}

@Composable
private fun SortAndFilters(choice: BrowseChoice, onChoice: (BrowseChoice) -> Unit) = ScrollingChips {
    val heading = FsType.Small.copy(fontWeight = FontWeight(600), color = FsColors.TextDim)
    Text(t(R.string.browse_sort), style = heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
    BrowseSort.entries.forEach { s ->
        CategoryFilterChip(t(s.label), null, choice.sort == s, { onChoice(choice.copy(sort = s)) }, Modifier.testTag("sort-${s.key}"))
    }
    Text(t(R.string.browse_only), style = heading, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 14.px))
    AppFilter.entries.forEach { f ->
        val on = f in choice.only
        CategoryFilterChip(
            t(f.label), null, on,
            { onChoice(choice.copy(only = if (on) choice.only - f else choice.only + f)) }, Modifier.testTag("only-${f.key}").stopRight(f == AppFilter.entries.last()),
        )
    }
}

/** Right on the last chip stays there; otherwise focus jumps to the top bar. */
private fun Modifier.stopRight(last: Boolean) = if (last) focusProperties { right = FocusRequester.Cancel } else this

/** A row of chips that scrolls to the focused one when they don't fit. */
@Composable
private fun ScrollingChips(content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().focusRestorer().horizontalScroll(rememberScrollState()).padding(horizontal = 4.px, vertical = 4.px),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.px),
    content = content,
)

@Composable
private fun AppsGrid(s: BrowseState.Loaded, grid: LazyGridState, firstCard: FocusRequester, onOpenApp: (String) -> Unit, onOpenAdult: (String) -> Unit, onEnd: () -> Unit) {
    // Near the end of what's loaded: fetch the next page.
    LaunchedEffect(grid, s.apps.size) {
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { last -> if (last >= s.apps.size - 8) onEnd() }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        state = grid,
        modifier = Modifier.focusRestorer().testTag("apps-grid"),
        contentPadding = PaddingValues(
            start = FsSpacing.FocusSafePadding,
            top = FsSpacing.FocusSafePadding,
            end = FsSpacing.FocusSafePadding,
            bottom = FsSpacing.ScreenBottom,
        ),
        horizontalArrangement = Arrangement.spacedBy(22.px),
        verticalArrangement = Arrangement.spacedBy(22.px),
    ) {
        items(s.apps.size, key = { s.apps[it].id }) { index ->
            val a = s.apps[index]
            AppBannerCard(
                name = a.name,
                developer = a.developerName,
                icon = a.iconUrl,
                cover = a.coverUrl,
                rating = a.ratingAvg,
                reviews = a.ratingCount,
                adult = a.isAdult,
                maiden = rememberMaiden(a.id),
                modifier = Modifier
                    .then(if (index == 0) Modifier.focusRequester(firstCard) else Modifier)
                    .returnFocusTarget(a.id)
                    .testTag("app-${a.id}"),
                onClick = { if (a.isAdult) onOpenAdult(a.id) else onOpenApp(a.id) },
            )
        }
    }
}
