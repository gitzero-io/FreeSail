package app.freesail.tv.ui

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Text
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.ui.components.ChipRow
import app.freesail.tv.ui.components.FsChip
import app.freesail.tv.util.BrowseModel
import app.freesail.tv.util.BrowseSort
import app.freesail.tv.util.BrowseState
import app.freesail.tv.util.Category
import app.freesail.tv.util.t

// =============================================================== Browse (roadmap 0.10 item 17)

/** Kept for the whole activity like the other tabs: the chips and the place in the list survive a visit to an app page. */
class BrowseVm(app: Application) : AndroidViewModel(app) {
    val model = BrowseModel(
        viewModelScope, { OFFLINE },
        cached = { category, sort -> Services.catalog.cachedBrowse(category, sort) },
    ) { category, sort, cursor -> Services.catalog.browse(category, sort, cursor) }.also { it.load() }

    /** Where the grid is scrolled to. A new choice starts at the top. */
    var grid by mutableStateOf(LazyGridState())
        private set

    fun select(category: Category? = model.category, sort: BrowseSort = model.sort) {
        if (model.select(category, sort)) grid = LazyGridState()
    }
}

/**
 * Browse (plan §3.11): a row of category chips, a row of sort chips, and the apps,
 * loaded a page at a time.
 * - Down from the top bar lands on the chosen category.
 * - Back from a category goes to All first, then leaves as on the other tabs.
 *
 * [start] is a category picked on Search; [onStarted] tells the caller it's shown.
 */
@Composable
fun BrowseScreen(onOpenApp: (String) -> Unit, start: Category? = null, onStarted: () -> Unit = {}) {
    val vm: BrowseVm = viewModel()
    val m = vm.model
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { m.refreshIfStale() }

    // Puts focus on the chosen category's chip when what had focus goes away.
    val downTargets = LocalDownTargets.current
    val screenKey = LocalScreenKey.current
    var focusChosen by remember { mutableIntStateOf(0) }
    LaunchedEffect(focusChosen) { if (focusChosen > 0) runCatching { downTargets[screenKey]?.requestFocus() } }

    LaunchedEffect(start) {
        if (start == null) return@LaunchedEffect
        vm.select(category = start)
        focusChosen++
        onStarted()
    }
    BackHandler(enabled = m.category != null) { vm.select(category = null); focusChosen++ }

    Column(verticalArrangement = Arrangement.spacedBy(12.px)) {
        ChipRow {
            CategoryChip(t(R.string.browse_all), m.category == null) { vm.select(category = null) }
            Category.entries.forEach { c -> CategoryChip(t(c.label), m.category == c) { vm.select(category = c) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.px)) {
            Text(t(R.string.browse_sort), style = FsType.Small.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(600), color = FsColors.TextDim))
            ChipRow { BrowseSort.entries.forEach { s -> FsChip(t(s.label), m.sort == s, { vm.select(sort = s) }) } }
        }
        when (val s = m.state) {
            BrowseState.Loading -> FsLoadingGrid(columns = 4, count = 8)
            is BrowseState.Failed -> LoadFailed(s.message, onRetry = { m.load(); focusChosen++ })
            is BrowseState.Loaded ->
                if (s.apps.isEmpty()) Message(t(R.string.browse_empty)) else Apps(s, vm.grid, onOpenApp, onEnd = m::loadMore)
        }
    }
}

@Composable
private fun CategoryChip(text: String, selected: Boolean, onClick: () -> Unit) =
    FsChip(text, selected, onClick, if (selected) Modifier.topBarDownTarget() else Modifier)

@Composable
private fun Apps(s: BrowseState.Loaded, grid: LazyGridState, onOpenApp: (String) -> Unit, onEnd: () -> Unit) {
    // Near the end of what's loaded: fetch the next page.
    LaunchedEffect(grid, s.apps.size) {
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { last -> if (last >= s.apps.size - 6) onEnd() }
    }
    LazyVerticalGrid(GridCells.Fixed(6), state = grid, contentPadding = PaddingValues(top = 16.px, bottom = FsSpacing.ScreenBottom),
        horizontalArrangement = Arrangement.spacedBy(27.px), verticalArrangement = Arrangement.spacedBy(27.px)) {
        items(s.apps, key = { it.id }) { a -> AppTile(a.name, a.iconUrl, a.likeCount, a.workingPct, Modifier.returnFocusTarget(a.id)) { onOpenApp(a.id) } }
    }
}
