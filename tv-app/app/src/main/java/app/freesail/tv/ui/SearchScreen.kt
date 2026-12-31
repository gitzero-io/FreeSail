package app.freesail.tv.ui

import android.app.Application
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.ui.focus.focusRestorer
import androidx.tv.material3.Icon
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Text
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusable
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.util.Category
import app.freesail.tv.util.SearchModel
import app.freesail.tv.util.SearchQuery
import app.freesail.tv.util.SearchState
import app.freesail.tv.util.t

// =============================================================== Search (roadmap 0.10 item 16)

/** Kept for the whole activity like the other tabs, so the query and results survive a visit to an app page. */
class SearchVm(app: Application) : AndroidViewModel(app) {
    val model = SearchModel(viewModelScope, { OFFLINE }) { q, cursor -> Services.catalog.search(q, cursor) }
}

/**
 * Search (plan §3.8): a field at the top, results as you type.
 * - OK on the field opens the TV's keyboard; its Search key or Back closes it.
 * - Down from the field goes to the results; Up to the top bar.
 * - Back clears the query first, then leaves as on the other tabs.
 * - Nothing typed: popular searches and categories.
 * - Voice input when the TV offers it to apps (many Google TV remotes send the
 *   mic button to the Assistant instead, so the keyboard comes first).
 */
internal fun searchRecoveryTerms(): List<String> = SearchQuery.POPULAR.take(4)

/**
 * Coordinates deferred focus advancement after keyboard search submission:
 * advances focus to results once [SearchState.Results] renders while the user
 * remains on the search pill, and cancels if they navigate away or edit again.
 */
internal class SearchSubmitFocusState {
    var pendingAdvance by mutableStateOf(false)
        private set
    private var sawPillFocus = false

    fun onSubmitted(pillCurrentlyFocused: Boolean = false) {
        pendingAdvance = true
        sawPillFocus = pillCurrentlyFocused
    }

    fun onEditingChanged(editing: Boolean) {
        if (editing) {
            pendingAdvance = false
            sawPillFocus = false
        }
    }

    fun onPillFocusChanged(pillFocused: Boolean, editing: Boolean) {
        if (!pendingAdvance) return
        if (pillFocused) {
            sawPillFocus = true
        } else if (sawPillFocus && !editing) {
            pendingAdvance = false
            sawPillFocus = false
        }
    }

    fun onSearchStateChanged(state: SearchState) {
        if (state is SearchState.NoResults || state is SearchState.Failed || state is SearchState.Suggestions) {
            pendingAdvance = false
            sawPillFocus = false
        }
    }

    fun shouldAdvance(state: SearchState, pillFocused: Boolean, editing: Boolean): Boolean =
        pendingAdvance && !editing && pillFocused && state is SearchState.Results

    fun onAdvanced() {
        pendingAdvance = false
        sawPillFocus = false
    }
}

@Composable
fun SearchScreen(
    onOpenApp: (String) -> Unit,
    onOpenAdult: (String) -> Unit,
    onCategory: (Category) -> Unit,
    onBrowseAll: () -> Unit = {},
    onEnterCode: () -> Unit = {},
) {
    val vm: SearchVm = viewModel()
    val m = vm.model
    val submitFocus = remember { SearchSubmitFocusState() }
    val firstResultFocus = remember { FocusRequester() }
    var pillFocused by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }

    BackHandler(enabled = m.query.isNotEmpty()) { m.clear() }
    // Coming back after a failure (e.g. the network returned): try again, like the other screens.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (m.state is SearchState.Failed) m.retry() }

    val popularChips = remember(m) {
        searchRecoveryTerms().map { term ->
            RecoveryAction(label = term, icon = popularTermIcon(term)) { m.submit(term) }
        }
    }
    val recoveryShortcuts = listOf(
        RecoveryAction(label = t(R.string.recovery_browse_all), icon = Icons.Rounded.Apps, onClick = onBrowseAll),
        RecoveryAction(label = t(R.string.enter_a_code), icon = Icons.Rounded.Dialpad, onClick = onEnterCode),
    )

    LaunchedEffect(m.state) {
        submitFocus.onSearchStateChanged(m.state)
    }

    LaunchedEffect(m.state, pillFocused, editing, submitFocus.pendingAdvance) {
        if (!submitFocus.shouldAdvance(m.state, pillFocused, editing)) return@LaunchedEffect
        withFrameNanos { }
        if (!submitFocus.shouldAdvance(m.state, pillFocused, editing)) return@LaunchedEffect
        if (runCatching { firstResultFocus.requestFocus() }.isSuccess) {
            submitFocus.onAdvanced()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(22.px)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.px)) {
            SearchField(
                query = m.query,
                onChange = m::onQueryChange,
                onSearch = {
                    submitFocus.onSubmitted(pillCurrentlyFocused = pillFocused)
                    m.submit()
                },
                onPillFocusChanged = { focused ->
                    pillFocused = focused
                    submitFocus.onPillFocusChanged(focused, editing)
                },
                onEditingChanged = { isEditing ->
                    editing = isEditing
                    submitFocus.onEditingChanged(isEditing)
                },
                modifier = Modifier.weight(1f),
            )
            VoiceButton(onResult = { m.submit(it) })
        }
        when (val s = m.state) {
            SearchState.Suggestions -> Suggestions(onTerm = { m.submit(it) }, onCategory = onCategory)
            SearchState.Loading -> FsLoadingGrid(columns = 4, count = 8, modifier = Modifier.weight(1f))
            is SearchState.NoResults -> FsRecoverySurface(
                RecoveryConfig(
                    icon = Icons.Rounded.SearchOff,
                    title = t(R.string.search_none, s.query),
                    body = t(R.string.recovery_search_empty_body),
                    primaryAction = RecoveryAction(
                        label = t(R.string.recovery_clear_search),
                        icon = Icons.Rounded.Close,
                        onClick = { m.clear() },
                    ),
                    alternativesTitle = t(R.string.recovery_try_instead),
                    chips = popularChips,
                    shortcuts = recoveryShortcuts,
                    autoFocusPrimary = false,
                    registerTopBarDownTarget = false,
                    upToTopBar = false,
                ),
            )
            is SearchState.Failed -> FsRecoverySurface(
                RecoveryConfig(
                    icon = Icons.Rounded.WifiOff,
                    title = t(R.string.recovery_offline_title),
                    body = s.message,
                    primaryAction = RecoveryAction(
                        label = t(R.string.try_again),
                        icon = Icons.Rounded.Refresh,
                        onClick = m::retry,
                    ),
                    alternativesTitle = t(R.string.recovery_try_instead),
                    chips = popularChips,
                    shortcuts = recoveryShortcuts,
                    isError = true,
                    autoFocusPrimary = false,
                    registerTopBarDownTarget = false,
                    upToTopBar = false,
                ),
            )
            is SearchState.Results -> Results(s, firstResultFocus, onOpenApp, onOpenAdult, onEnd = m::loadMore)
        }
    }
}

/**
 * The query field. On a TV the keyboard opens whenever a text field takes focus,
 * which would trap the D-pad, so the D-pad lands on the pill around the field and
 * OK starts typing: the text field takes focus and the keyboard opens. When the
 * keyboard closes (its Search key, or Back), focus returns to the pill.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchField(
    query: String,
    onChange: (String) -> Unit,
    onSearch: () -> Unit,
    onPillFocusChanged: (Boolean) -> Unit,
    onEditingChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    // Not the keyboard's height: Google TV's floats over the screen and reports a height of 0.
    val imeVisible = WindowInsets.isImeVisible
    val pill = remember { FocusRequester() }
    val field = remember { FocusRequester() }
    var pillFocused by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var imeSeenWhileEditing by remember { mutableStateOf(false) }
    // The field keeps its own selection; the text itself comes from the model.
    var value by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }
    if (value.text != query) value = TextFieldValue(query, TextRange(query.length))

    fun setEditing(next: Boolean) {
        if (editing == next) return
        editing = next
        onEditingChanged(next)
    }

    fun stopEditing() {
        if (!editing) return
        setEditing(false)
        keyboard?.hide()
        runCatching { pill.requestFocus() }
    }

    // While typing, Back closes the keyboard and keeps the query. Registered after the
    // screen's own handler, so it comes first.
    BackHandler(enabled = editing) { stopEditing() }

    LaunchedEffect(editing) {
        if (!editing) {
            imeSeenWhileEditing = false
            return@LaunchedEffect
        }
        imeSeenWhileEditing = imeVisible
        runCatching { field.requestFocus() }
        keyboard?.show()
    }

    // Some keyboards close themselves (their own hide key): observe IME visibility reactively.
    LaunchedEffect(editing, imeVisible) {
        if (!editing) return@LaunchedEffect
        if (imeVisible) {
            imeSeenWhileEditing = true
        } else if (imeSeenWhileEditing) {
            stopEditing()
        }
    }

    val active = pillFocused || editing
    val shape = RoundedCornerShape(50)
    Row(
        modifier.heightIn(min = 56.px).glass(shape, if (active) FsColors.GlassFocused else FsColors.Control)
            .border(FocusBorder, if (active) FsColors.Accent else Color.Transparent, shape)
            .onPreviewKeyEvent { e ->
                // OK on the pill starts typing (key-up, so the press doesn't reach the keyboard).
                if (!editing && pillFocused && (e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter)) {
                    if (e.type == KeyEventType.KeyUp) setEditing(true)
                    true
                } else false
            }
            .focusRequester(pill)
            .onFocusChanged {
                pillFocused = it.isFocused
                onPillFocusChanged(it.isFocused)
            }
            .topBarDownTarget(pill)
            .semantics { contentDescription = t(R.string.tab_search) }
            .focusable()
            .padding(horizontal = 22.px),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.px),
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = if (active) FsColors.Accent else FsColors.TextDim, modifier = Modifier.size(22.px))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text(t(R.string.search_hint), style = inter(18, 400, FsColors.TextFaint), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                value = value,
                onValueChange = { value = it; if (it.text != query) onChange(it.text) },
                singleLine = true,
                textStyle = inter(18, 500),
                cursorBrush = SolidColor(if (editing) FsColors.Accent else Color.Transparent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { stopEditing(); onSearch() }),
                modifier = Modifier.fillMaxWidth()
                    .focusRequester(field)
                    .focusProperties { canFocus = editing },
            )
        }
    }
}

/** The mic, only when this TV offers speech input to apps. */
@Composable
private fun VoiceButton(onResult: (String) -> Unit) {
    val context = LocalContext.current
    val intent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, t(R.string.search_voice))
    }
    val available = remember { intent.resolveActivity(context.packageManager) != null }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let(onResult)
    }
    if (!available) return
    TonalSurface(
        onClick = { runCatching { launcher.launch(intent) } },
        modifier = Modifier.size(56.px).semantics { contentDescription = t(R.string.search_voice) },
        shape = CircleShape,
        container = FsColors.SurfaceContainer,
        focusedContainer = FsColors.SurfaceContainerHigh,
        focusedScale = 1.06f,
    ) {
        Icon(Icons.Rounded.Mic, contentDescription = null, tint = FsColors.Text, modifier = Modifier.align(Alignment.Center).size(22.px))
    }
}

private fun popularTermIcon(term: String) = when (term.lowercase()) {
    "kodi" -> Icons.Rounded.LiveTv
    "youtube" -> Icons.Rounded.PlayCircle
    "vpn" -> Icons.Rounded.VpnLock
    "jellyfin" -> Icons.Rounded.Movie
    "browser" -> Icons.Rounded.Public
    "emulator" -> Icons.Rounded.SportsEsports
    else -> Icons.Rounded.Search
}

@Composable
private fun Suggestions(onTerm: (String) -> Unit, onCategory: (Category) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(18.px), modifier = Modifier.fillMaxSize().padding(top = 10.px)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.px)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.px)) {
                Icon(Icons.AutoMirrored.Rounded.TrendingUp, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(20.px))
                Text(t(R.string.search_popular), style = inter(16, 600, FsColors.Text))
            }
            LazyRow(
                modifier = Modifier.focusRestorer(),
                contentPadding = PaddingValues(horizontal = 4.px, vertical = 4.px),
                horizontalArrangement = Arrangement.spacedBy(12.px),
            ) {
                items(SearchQuery.POPULAR, key = { it }) { term ->
                    TonalSurface(
                        onClick = { onTerm(term) },
                        modifier = Modifier.returnFocusTarget("term-$term"),
                        shape = FsShapes.Pill,
                        container = FsColors.SurfaceContainerLow,
                        focusedContainer = FsColors.SurfaceContainerHigh,
                        focusedScale = 1.05f,
                    ) {
                        Row(
                            Modifier.padding(horizontal = 18.px, vertical = 12.px),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.px),
                        ) {
                            Icon(
                                popularTermIcon(term),
                                contentDescription = null,
                                tint = FsColors.Accent,
                                modifier = Modifier.size(18.px),
                            )
                            Text(term, style = FsType.Button.copy(color = FsColors.Text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.px), modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.px)) {
                Icon(Icons.Rounded.Category, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(20.px))
                Text(t(R.string.tab_categories), style = inter(16, 600, FsColors.Text))
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.focusRestorer(),
                contentPadding = PaddingValues(start = 4.px, top = 6.px, end = 4.px, bottom = FsSpacing.ScreenBottom),
                horizontalArrangement = Arrangement.spacedBy(16.px),
                verticalArrangement = Arrangement.spacedBy(16.px),
            ) {
                items(Category.entries, key = { it.name }) { c ->
                    TonalSurface(
                        onClick = { onCategory(c) },
                        shape = FsShapes.Card,
                        container = FsColors.SurfaceContainerLow,
                        focusedContainer = FsColors.SurfaceContainerHigh,
                        focusedScale = 1.04f,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 18.px, vertical = 16.px),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.px),
                        ) {
                            Box(
                                Modifier.size(40.px).clip(CircleShape).background(FsColors.PrimaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    categoryIcon(c),
                                    contentDescription = null,
                                    tint = FsColors.OnPrimaryContainer,
                                    modifier = Modifier.size(20.px),
                                )
                            }
                            Text(
                                t(c.label),
                                style = inter(16, 600, FsColors.Text),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Results(s: SearchState.Results, firstResultFocus: FocusRequester, onOpenApp: (String) -> Unit, onOpenAdult: (String) -> Unit, onEnd: () -> Unit) {
    val grid = rememberLazyGridState()
    // Near the end of what's loaded: fetch the next page.
    LaunchedEffect(grid, s.apps.size) {
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { last -> if (last >= s.apps.size - 6) onEnd() }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        state = grid,
        modifier = Modifier.focusRestorer(),
        contentPadding = PaddingValues(
            start = FsSpacing.FocusSafePadding,
            top = FsSpacing.FocusSafePadding,
            end = FsSpacing.FocusSafePadding,
            bottom = FsSpacing.ScreenBottom,
        ),
        horizontalArrangement = Arrangement.spacedBy(22.px),
        verticalArrangement = Arrangement.spacedBy(22.px),
    ) {
        itemsIndexed(s.apps, key = { _, a -> a.id }) { index, a ->
            AppBannerCard(
                name = a.name,
                developer = a.developerName,
                icon = a.iconUrl,
                cover = a.coverUrl,
                rating = a.ratingAvg,
                reviews = a.ratingCount,
                adult = a.isAdult,
                maiden = rememberMaiden(a.id),
                modifier = Modifier.then(if (index == 0) Modifier.focusRequester(firstResultFocus) else Modifier).returnFocusTarget(a.id),
                onClick = { if (a.isAdult) onOpenAdult(a.id) else onOpenApp(a.id) },
            )
        }
    }
}

/** A magnifier, drawn (the app has no icon font). */
@Composable
fun SearchIcon(size: Dp, color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) {
    val w = this.size.minDimension
    val stroke = w * 0.13f
    val r = w * 0.32f
    val c = Offset(w * 0.42f, w * 0.42f)
    drawCircle(color, r, c, style = Stroke(stroke))
    val d = r * 0.7071f
    drawLine(color, Offset(c.x + d, c.y + d), Offset(w * 0.92f, w * 0.92f), stroke, StrokeCap.Round)
}

/** A microphone, drawn. */
@Composable
private fun MicIcon(size: Dp, color: Color) = Canvas(Modifier.size(size)) {
    val w = this.size.minDimension
    val stroke = w * 0.1f
    drawRoundRect(color, topLeft = Offset(w * 0.34f, w * 0.06f), size = androidx.compose.ui.geometry.Size(w * 0.32f, w * 0.52f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.16f))
    drawArc(color, 0f, 180f, false, topLeft = Offset(w * 0.2f, w * 0.2f), size = androidx.compose.ui.geometry.Size(w * 0.6f, w * 0.52f),
        style = Stroke(stroke, cap = StrokeCap.Round))
    drawLine(color, Offset(w / 2, w * 0.72f), Offset(w / 2, w * 0.92f), stroke, StrokeCap.Round)
}
