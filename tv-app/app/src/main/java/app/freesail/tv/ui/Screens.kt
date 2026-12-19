package app.freesail.tv.ui

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.FilterChip
import androidx.tv.material3.FilterChipDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.Text
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.data.AppSummary
import app.freesail.tv.install.InstallState
import app.freesail.tv.install.Installed
import app.freesail.tv.install.UnknownSources
import app.freesail.tv.install.installState
import app.freesail.tv.util.Category
import app.freesail.tv.util.CodeEntry
import app.freesail.tv.util.LoadState
import app.freesail.tv.util.Loader
import app.freesail.tv.util.byCategory
import app.freesail.tv.util.t
import app.freesail.tv.util.tn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// =============================================================== My apps

class CatalogVm(app: Application) : AndroidViewModel(app) {
    /** Every app this TV can see (roadmap PR 10: skeleton, Try again, refresh on resume). */
    val apps = Loader(viewModelScope, { OFFLINE }, cached = { Services.catalog.cachedApps() }) { Services.catalog.allApps() }.also { it.load() }

    /** From the installed-app index (no call to Android per app); re-read when it changes. */
    fun stateOf(a: AppSummary): InstallState? = Services.installed.info(a.packageName)?.let {
        // Same rule as the App page: update only for a higher version AND the same signer.
        installState(it, a.latest?.versionCode ?: it.versionCode, a.certSha256)
    }
}

internal fun categoryIcon(c: Category): ImageVector = when (c) {
    Category.Video -> Icons.Rounded.Movie
    Category.Music -> Icons.Rounded.MusicNote
    Category.Games -> Icons.Rounded.SportsEsports
    Category.LiveTv -> Icons.Rounded.LiveTv
    Category.Browsers -> Icons.Rounded.Public
    Category.Network -> Icons.Rounded.VpnLock
    Category.Launchers -> Icons.Rounded.Dashboard
    Category.Tools -> Icons.Rounded.Build
    Category.Kids -> Icons.Rounded.ChildCare
}

/**
 * Play Store style unified Apps catalog combining category FilterChips + 16:9 AppBannerCards.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun AppsScreen(
    onOpenApp: (String) -> Unit,
    chosen: String?,
    onChoose: (String?) -> Unit,
    onMyApps: () -> Unit = {},
    onEnterCode: () -> Unit = {},
    onSearch: () -> Unit = {},
    focusFirstCard: Boolean = false,
    onFocusedFirstCard: () -> Unit = {},
) {
    val vm: CatalogVm = viewModel()
    Loaded(
        loader = vm.apps,
        skeleton = { FsLoadingGrid(4, 8) },
        isEmpty = { it.isEmpty() },
        emptyRecovery = {
            RecoveryConfig(
                icon = Icons.Rounded.Apps,
                title = t(R.string.none_all),
                body = t(R.string.recovery_apps_empty_body),
                primaryAction = RecoveryAction(t(R.string.try_again), Icons.Rounded.Refresh, vm.apps::retry),
                alternativesTitle = t(R.string.recovery_try_instead),
                shortcuts = listOf(
                    RecoveryAction(t(R.string.tab_myapps), Icons.Rounded.Apps, onMyApps),
                    RecoveryAction(t(R.string.enter_a_code), Icons.Rounded.Dialpad, onEnterCode),
                    RecoveryAction(t(R.string.tab_search), Icons.Rounded.Search, onSearch),
                ),
            )
        },
        errorShortcuts = listOf(
            RecoveryAction(t(R.string.tab_myapps), Icons.Rounded.Apps, onMyApps),
            RecoveryAction(t(R.string.enter_a_code), Icons.Rounded.Dialpad, onEnterCode),
        ),
    ) { appsList ->
        val groups = remember(appsList) { byCategory(appsList) { it.tags } }
        val chosenCategory = Category.entries.firstOrNull { it.name == chosen }
        val activeGroup = groups.firstOrNull { it.first.name == chosen }
        val displayed = when {
            activeGroup != null -> activeGroup.second
            chosenCategory != null -> emptyList()
            else -> appsList
        }
        val firstAppFocus = remember { FocusRequester() }
        val chipRowFocus = remember { FocusRequester() }
        val chipRowState = rememberLazyListState()
        val canScrollChipsForward by remember { derivedStateOf { chipRowState.canScrollForward } }
        val chipFadeAlpha by animateFloatAsState(
            targetValue = if (canScrollChipsForward) 1f else 0f,
            animationSpec = FsMotion.fastEffects(),
            label = "chipFadeAlpha",
        )
        LaunchedEffect(focusFirstCard, chosen) {
            if (focusFirstCard) {
                if (chosen != null && displayed.isNotEmpty()) {
                    withFrameNanos { }
                    runCatching { firstAppFocus.requestFocus() }
                }
                onFocusedFirstCard()
            }
        }

        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.px)) {
            Box(Modifier.fillMaxWidth()) {
                LazyRow(
                    state = chipRowState,
                    modifier = Modifier.fillMaxWidth().focusRestorer().focusRequester(chipRowFocus).topBarDownTarget(chipRowFocus),
                    contentPadding = PaddingValues(horizontal = 4.px, vertical = 4.px),
                    horizontalArrangement = Arrangement.spacedBy(10.px),
                ) {
                    item(key = "all") {
                        CategoryFilterChip(
                            label = t(R.string.filter_all),
                            icon = Icons.Rounded.Apps,
                            selected = chosenCategory == null,
                            onClick = { onChoose(null) },
                        )
                    }
                    items(groups, key = { it.first.name }) { (cat, apps) ->
                        val selected = chosenCategory == cat
                        CategoryFilterChip(
                            label = "${t(cat.label)} · ${apps.size}",
                            icon = categoryIcon(cat),
                            selected = selected,
                            onClick = { onChoose(if (selected) null else cat.name) },
                        )
                    }
                    if (chosenCategory != null && activeGroup == null) {
                        item(key = chosenCategory.name) {
                            CategoryFilterChip(
                                label = "${t(chosenCategory.label)} · 0",
                                icon = categoryIcon(chosenCategory),
                                selected = true,
                                onClick = { onChoose(null) },
                            )
                        }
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

            Crossfade(
                targetState = chosenCategory?.name ?: "all",
                animationSpec = FsMotion.fastEffects(),
                label = "appsGrid",
            ) { targetKey ->
                val targetCategory = Category.entries.firstOrNull { it.name == targetKey }
                val targetGroup = groups.firstOrNull { it.first.name == targetKey }
                val targetDisplayed = when {
                    targetGroup != null -> targetGroup.second
                    targetCategory != null -> emptyList()
                    else -> appsList
                }
                if (targetDisplayed.isEmpty() && targetCategory != null) {
                    FsRecoverySurface(
                        RecoveryConfig(
                            icon = categoryIcon(targetCategory),
                            title = t(R.string.browse_empty),
                            body = t(R.string.recovery_apps_empty_body),
                            primaryAction = RecoveryAction(t(R.string.filter_all), Icons.Rounded.Apps) { onChoose(null) },
                            autoFocusPrimary = false,
                            registerTopBarDownTarget = false,
                        ),
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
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
                        items(targetDisplayed.size, key = { targetDisplayed[it].id }) { index ->
                            val a = targetDisplayed[index]
                            AppBannerCard(
                                name = a.name,
                                developer = a.developerName,
                                icon = a.iconUrl,
                                cover = a.coverUrl,
                                likes = a.likeCount,
                                pct = a.workingPct,
                                modifier = Modifier
                                    .then(if (index == 0) Modifier.focusRequester(firstAppFocus) else Modifier)
                                    .returnFocusTarget(a.id),
                                onClick = { onOpenApp(a.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun CategoryFilterChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.px)) },
        shape = FilterChipDefaults.shape(FsShapes.Pill),
        colors = FilterChipDefaults.colors(
            containerColor = FsColors.SurfaceContainer,
            contentColor = FsColors.TextNav,
            focusedContainerColor = FsColors.Text,
            focusedContentColor = FsColors.Background,
            selectedContainerColor = FsColors.PrimaryContainer,
            selectedContentColor = FsColors.OnPrimaryContainer,
            focusedSelectedContainerColor = FsColors.Accent,
            focusedSelectedContentColor = FsColors.OnAccent,
        ),
        border = FilterChipDefaults.border(
            border = Border.None,
            focusedBorder = Border(BorderStroke(FocusBorder, if (selected) FsColors.FocusRingOnAccent else FsColors.Accent), shape = FsShapes.Pill),
            selectedBorder = Border.None,
            focusedSelectedBorder = Border(BorderStroke(FocusBorder, FsColors.FocusRingOnAccent), shape = FsShapes.Pill),
        ),
        scale = FilterChipDefaults.scale(focusedScale = 1.05f),
    ) {
        Text(label, style = FsType.Button.copy(fontWeight = FontWeight(if (selected) 600 else 500), color = Color.Unspecified), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

internal data class OfflineInstalledCandidate(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean,
    val isLaunchable: Boolean,
)

internal data class OfflineInstalledApp(
    val packageName: String,
    val label: String,
)

internal fun filterOfflineInstalledApps(
    candidates: Iterable<OfflineInstalledCandidate>,
    ownPackageName: String,
): List<OfflineInstalledApp> = candidates
    .asSequence()
    .filter { !it.isSystemApp && it.isLaunchable && it.packageName != ownPackageName }
    .map { OfflineInstalledApp(it.packageName, it.label.ifBlank { it.packageName }) }
    .sortedBy { it.label.lowercase() }
    .toList()

private fun resolveOfflineInstalledApps(context: Context, packageNames: Set<String>): List<OfflineInstalledApp> {
    val pm = context.packageManager
    val ownPackage = context.packageName
    val candidates = packageNames.mapNotNull { pkg ->
        if (pkg == ownPackage) return@mapNotNull null
        val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: return@mapNotNull null
        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        if (isSystem) return@mapNotNull null
        if (Installed.launchIntent(context, pkg) == null) return@mapNotNull null
        val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrNull().orEmpty()
        OfflineInstalledCandidate(
            packageName = pkg,
            label = label,
            isSystemApp = false,
            isLaunchable = true,
        )
    }
    return filterOfflineInstalledApps(candidates, ownPackage)
}

@Composable
fun MyAppsScreen(
    onOpenApp: (String) -> Unit,
    onPopular: () -> Unit = {},
    onEnterCode: () -> Unit = {},
    onBrowseApps: () -> Unit = {},
) {
    val vm: CatalogVm = viewModel(key = "myapps")
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.apps.refreshIfStale() }
    when (val s = vm.apps.state) {
        LoadState.Loading -> FsLoadingList(5, 84.px)
        is LoadState.Failed -> OfflineMyApps(s.message, vm.apps::retry)
        is LoadState.Loaded -> MyApps(vm, s.value, onOpenApp, onPopular, onEnterCode, onBrowseApps)
    }
}

@Composable
private fun OfflineMyApps(message: String, onRetry: () -> Unit) {
    val context = LocalContext.current
    val installedIndex = Services.installed.index
    var offlineApps by remember { mutableStateOf<List<OfflineInstalledApp>>(emptyList()) }

    LaunchedEffect(installedIndex) {
        val packages = installedIndex?.keys ?: emptySet()
        offlineApps = if (packages.isEmpty()) {
            emptyList()
        } else {
            withContext(Dispatchers.IO) { resolveOfflineInstalledApps(context, packages) }
        }
    }

    Column(
        Modifier.fillMaxSize().padding(top = 8.px),
        verticalArrangement = Arrangement.spacedBy(FsSpacing.Md),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .tonalCard(FsShapes.Card, FsColors.SurfaceContainer)
                .padding(horizontal = 24.px, vertical = 18.px),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FsSpacing.Md),
        ) {
            Box(
                Modifier.size(48.px).clip(CircleShape).background(FsColors.SurfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = FsColors.Warning,
                    modifier = Modifier.size(26.px),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.px)) {
                Text(message, style = FsType.Heading, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    t(R.string.offline_installed_subtitle),
                    style = FsType.Body,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FsButton(
                text = t(R.string.try_again),
                onClick = onRetry,
                modifier = Modifier.topBarDownTarget(),
                kind = ButtonKind.Primary,
                icon = Icons.Rounded.Refresh,
            )
        }

        if (offlineApps.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier.weight(1f).focusRestorer(),
                contentPadding = PaddingValues(horizontal = 4.px, vertical = 4.px),
                verticalArrangement = Arrangement.spacedBy(FsSpacing.Sm),
            ) {
                items(offlineApps, key = { it.packageName }) { app ->
                    ListItem(
                        selected = false,
                        onClick = {
                            Installed.launchIntent(context, app.packageName)?.let { intent ->
                                runCatching { context.startActivity(intent) }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = ListItemDefaults.shape(FsShapes.Tile),
                        colors = ListItemDefaults.colors(
                            containerColor = FsColors.SurfaceContainerLow,
                            contentColor = FsColors.Text,
                            focusedContainerColor = FsColors.SurfaceContainerHigh,
                            focusedContentColor = FsColors.Text,
                        ),
                        border = ListItemDefaults.border(
                            border = Border.None,
                            focusedBorder = Border(BorderStroke(FocusBorder, FsColors.Accent), shape = FsShapes.Tile),
                        ),
                        scale = ListItemDefaults.scale(focusedScale = 1f),
                        leadingContent = { AppIcon(null, app.label, 52.px) },
                        headlineContent = { Text(app.label, style = FsType.Heading, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(app.packageName, style = FsType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.px)) {
                                FsStatusBadge(t(R.string.open), FsColors.SurfaceContainerHigh, FsColors.TextNav)
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = FsColors.TextDim,
                                    modifier = Modifier.size(22.px),
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MyApps(
    vm: CatalogVm,
    apps: List<AppSummary>,
    onOpenApp: (String) -> Unit,
    onPopular: () -> Unit,
    onEnterCode: () -> Unit,
    onBrowseApps: () -> Unit,
) {
    val installed = apps.mapNotNull { a -> vm.stateOf(a)?.let { a to it } }
    if (installed.isEmpty()) {
        FsRecoverySurface(
            RecoveryConfig(
                icon = Icons.Rounded.Apps,
                title = t(R.string.nothing_here),
                body = t(R.string.nothing_here_text),
                primaryAction = RecoveryAction(t(R.string.see_popular), Icons.Rounded.Leaderboard, onPopular),
                alternativesTitle = t(R.string.recovery_try_instead),
                shortcuts = listOf(
                    RecoveryAction(t(R.string.enter_a_code), Icons.Rounded.Dialpad, onEnterCode),
                    RecoveryAction(t(R.string.recovery_browse_all), Icons.Rounded.Apps, onBrowseApps),
                ),
            ),
        )
        return
    }
    LazyColumn(
        modifier = Modifier.focusRestorer().topBarDownTarget(),
        contentPadding = PaddingValues(start = 4.px, top = 14.px, end = 4.px, bottom = FsSpacing.ScreenBottom),
        verticalArrangement = Arrangement.spacedBy(FsSpacing.Sm),
    ) {
        items(installed, key = { it.first.id }) { (a, state) ->
            ListItem(
                selected = false,
                onClick = { onOpenApp(a.id) },
                modifier = Modifier.fillMaxWidth().returnFocusTarget(a.id),
                shape = ListItemDefaults.shape(FsShapes.Tile),
                colors = ListItemDefaults.colors(
                    containerColor = FsColors.SurfaceContainerLow,
                    contentColor = FsColors.Text,
                    focusedContainerColor = FsColors.SurfaceContainerHigh,
                    focusedContentColor = FsColors.Text,
                ),
                border = ListItemDefaults.border(
                    border = Border.None,
                    focusedBorder = Border(BorderStroke(FocusBorder, FsColors.Accent), shape = FsShapes.Tile),
                ),
                scale = ListItemDefaults.scale(focusedScale = 1f),
                leadingContent = { AppIcon(a.iconUrl, a.name, 52.px) },
                headlineContent = { Text(a.name, style = FsType.Heading, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text(a.developerName, style = FsType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.px)) {
                        when (state) {
                            InstallState.UpdateAvailable -> FsStatusBadge(t(R.string.update_available), FsColors.PrimaryContainer, FsColors.OnPrimaryContainer, icon = Icons.Rounded.SystemUpdate)
                            InstallState.SignedDifferently -> FsStatusBadge(t(R.string.installed_other), FsColors.SurfaceContainerHigh, FsColors.TextDim, icon = Icons.Rounded.Info)
                            else -> FsStatusBadge(t(R.string.installed), FsColors.SurfaceContainerHigh, FsColors.TextNav, icon = Icons.Rounded.CheckCircle)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = FsColors.TextDim, modifier = Modifier.size(22.px))
                    }
                },
            )
        }
    }
}

// =============================================================== Enter code

private const val GO = "go"

private sealed interface CodeStatus {
    data object Idle : CodeStatus
    data class NotFound(val code: String) : CodeStatus
    data object StackNotice : CodeStatus
    data object Offline : CodeStatus
}

@Composable
fun EnterCodeScreen(onOpenApp: (String) -> Unit) {
    var entry by remember { mutableStateOf(CodeEntry()) }
    var status by remember { mutableStateOf<CodeStatus>(CodeStatus.Idle) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }

    fun submit() {
        if (!entry.canSubmit || busy) return
        val submitted = entry.digits
        status = CodeStatus.Idle
        busy = true
        scope.launch {
            val hit = runCatching { Services.catalog.lookupCode(submitted) }
            busy = false
            hit.onSuccess { h ->
                when {
                    h == null -> status = CodeStatus.NotFound(submitted)
                    h.kind == "app" -> onOpenApp(h.id)
                    else -> status = CodeStatus.StackNotice
                }
            }.onFailure { status = CodeStatus.Offline }
        }
    }

    Column(
        Modifier.fillMaxSize().onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val native = e.key.nativeKeyCode
            val digit = when (native) {
                in 7..16 -> native - 7
                in 144..153 -> native - 144
                else -> -1
            }
            val isCodeKey = digit in 0..9 ||
                e.key == Key.Backspace || e.key == Key.Delete ||
                e.key == Key.Enter || e.key == Key.NumPadEnter
            if (busy && isCodeKey) return@onPreviewKeyEvent true
            when {
                digit in 0..9 -> { entry = entry.press('0' + digit); status = CodeStatus.Idle; true }
                e.key == Key.Backspace || e.key == Key.Delete -> { entry = entry.backspace(); status = CodeStatus.Idle; true }
                e.key == Key.Enter || e.key == Key.NumPadEnter -> {
                    if (entry.canSubmit) {
                        submit()
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.px),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.px)) {
            Icon(Icons.Rounded.Dialpad, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(28.px))
            Text(t(R.string.enter_code_title), style = FsType.Title)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.px)) {
            repeat(CodeEntry.MAX) { i ->
                val ch = entry.digits.getOrNull(i)?.toString()
                val isCurrent = i == entry.digits.length && entry.digits.length < CodeEntry.MAX
                val slotFill by animateColorAsState(
                    if (ch != null) FsColors.PrimaryContainer else FsColors.SurfaceContainer,
                    FsMotion.effects(),
                    label = "slotFill",
                )
                val slotScale by animateFloatAsState(
                    if (ch != null) 1.03f else 1f,
                    FsMotion.focusSpatial(),
                    label = "slotScale",
                )
                Box(
                    Modifier
                        .size(54.px, 66.px)
                        .graphicsLayer { scaleX = slotScale; scaleY = slotScale }
                        .clip(FsShapes.Small)
                        .background(slotFill)
                        .then(if (isCurrent) Modifier.border(FocusBorder, FsColors.Accent, FsShapes.Small) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(ch ?: "", style = FsType.Title.copy(color = if (ch != null) FsColors.OnPrimaryContainer else FsColors.TextFaint))
                }
            }
        }
        Row(
            modifier = Modifier.heightIn(min = 40.px),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.px),
        ) {
            when (val current = status) {
                CodeStatus.Idle -> Text(
                    t(R.string.code_length),
                    style = FsType.Small.copy(color = FsColors.TextFaint),
                )
                is CodeStatus.NotFound -> CodeStatusPill(
                    text = t(R.string.code_not_found, current.code),
                    icon = Icons.Rounded.WarningAmber,
                    containerColor = FsColors.DestructiveContainer,
                    contentColor = FsColors.OnDestructiveContainer,
                    iconTint = FsColors.Destructive,
                )
                CodeStatus.StackNotice -> CodeStatusPill(
                    text = t(R.string.code_stack),
                    icon = Icons.Rounded.Info,
                    containerColor = FsColors.SecondaryContainer,
                    contentColor = FsColors.OnSecondaryContainer,
                    iconTint = FsColors.Accent,
                )
                CodeStatus.Offline -> CodeStatusPill(
                    text = OFFLINE,
                    icon = Icons.Rounded.WarningAmber,
                    containerColor = FsColors.DestructiveContainer,
                    contentColor = FsColors.OnDestructiveContainer,
                    iconTint = FsColors.Destructive,
                )
            }
            if (status is CodeStatus.Offline && !busy) {
                FsButton(
                    text = t(R.string.try_again),
                    onClick = { submit() },
                    compact = true,
                )
            }
            if (entry.digits.isNotEmpty() && !busy) {
                FsButton(
                    text = t(R.string.code_clear),
                    onClick = {
                        entry = entry.clear()
                        status = CodeStatus.Idle
                        runCatching { first.requestFocus() }
                    },
                    kind = ButtonKind.Ghost,
                    compact = true,
                )
            }
        }
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", GO)
        keys.chunked(3).forEachIndexed { r, rowKeys ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.px)) {
                rowKeys.forEachIndexed { c, k ->
                    val primary = k == GO
                    val activeGo = primary && entry.canSubmit
                    val lockedKey = busy && !primary
                    val container by animateColorAsState(
                        when {
                            activeGo -> FsColors.Accent
                            primary -> FsColors.SurfaceContainer
                            else -> FsColors.SurfaceContainerHigh
                        },
                        FsMotion.effects(),
                        label = "keyBg",
                    )
                    val labelColor by animateColorAsState(
                        when {
                            activeGo -> FsColors.OnAccent
                            primary -> FsColors.TextFaint
                            else -> FsColors.Text
                        },
                        FsMotion.effects(),
                        label = "keyFg",
                    )
                    val keyAlpha by animateFloatAsState(
                        if (lockedKey) 0.45f else 1f,
                        FsMotion.effects(),
                        label = "keyAlpha",
                    )
                    TonalSurface(
                        onClick = {
                            if (busy) return@TonalSurface
                            when (k) {
                                "⌫" -> { entry = entry.backspace(); status = CodeStatus.Idle }
                                GO -> submit()
                                else -> { entry = entry.press(k[0]); status = CodeStatus.Idle }
                            }
                        },
                        modifier = Modifier
                            .width(104.px)
                            .heightIn(min = 62.px)
                            .graphicsLayer { alpha = keyAlpha }
                            .then(if (r == 0 && c == 0) Modifier.focusRequester(first).topBarDownTarget() else Modifier),
                        shape = FsShapes.Button,
                        container = container,
                        focusedContainer = when {
                            lockedKey -> container
                            activeGo -> FsColors.Accent
                            else -> FsColors.SurfaceContainerHighest
                        },
                        focusedBorder = if (activeGo) FsColors.FocusRingOnAccent else FsColors.Accent,
                        focusedScale = if (lockedKey) 1f else 1.04f,
                    ) {
                        when {
                            k == "⌫" -> Icon(
                                Icons.AutoMirrored.Rounded.Backspace,
                                contentDescription = t(R.string.code_clear),
                                tint = FsColors.TextNav,
                                modifier = Modifier.align(Alignment.Center).size(24.px),
                            )
                            primary && busy -> FsContainedLoadingIndicator(
                                modifier = Modifier.align(Alignment.Center),
                                size = 32.px,
                                containerColor = FsColors.OnAccent.copy(alpha = 0.2f),
                                indicatorColor = FsColors.OnAccent,
                            )
                            primary -> Row(
                                Modifier.align(Alignment.Center),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.px),
                            ) {
                                Text(t(R.string.go), style = grotesk(22, 700, labelColor))
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = labelColor, modifier = Modifier.size(20.px))
                            }
                            else -> Text(k, style = grotesk(26, 700, labelColor), modifier = Modifier.align(Alignment.Center))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeStatusPill(
    text: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    iconTint: Color,
) {
    Row(
        modifier = Modifier
            .clip(FsShapes.Pill)
            .background(containerColor)
            .padding(horizontal = 16.px, vertical = 8.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.px),
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.px))
        Text(
            text = text,
            style = FsType.Small.copy(fontWeight = FontWeight(500), color = contentColor),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// =============================================================== First-run guide

@Composable
fun SetupGuideScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(UnknownSources.allowed(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { allowed = UnknownSources.allowed(context) }
    }
    val start = remember { FocusRequester() }
    val cont = remember { FocusRequester() }
    LaunchedEffect(allowed) { if (allowed) runCatching { cont.requestFocus() } }
    LaunchedEffect(Unit) { runCatching { start.requestFocus() } }
    Column(
        Modifier
            .padding(horizontal = 48.px, vertical = 24.px)
            .tonalCard(FsShapes.Hero, FsColors.SurfaceContainer)
            .padding(40.px)
            .fillMaxWidth()
            .topBarDownTarget(existing = if (allowed) cont else start),
        verticalArrangement = Arrangement.spacedBy(18.px),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.px)) {
            Icon(Icons.Rounded.Security, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(30.px))
            Text(t(R.string.setup_title), style = FsType.Title)
        }
        Text(t(R.string.setup_text), style = FsType.Body, modifier = Modifier.widthIn(max = 760.px))
        Column(verticalArrangement = Arrangement.spacedBy(10.px)) {
            listOf(
                t(R.string.setup_1),
                t(R.string.setup_2),
                t(R.string.setup_3),
            ).forEach { Text(it, style = FsType.Label) }
        }
        Spacer(Modifier.height(6.px))
        FsStatusBadge(
            text = if (allowed) t(R.string.can_install) else t(R.string.not_allowed_yet),
            containerColor = if (allowed) FsColors.PrimaryContainer else FsColors.SurfaceContainerHigh,
            contentColor = if (allowed) FsColors.OnPrimaryContainer else FsColors.TextFaint,
            icon = if (allowed) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
            FsButton(t(R.string.open_settings), { UnknownSources.openSettings(context) }, Modifier.focusRequester(start), primary = !allowed, icon = Icons.Rounded.Settings)
            FsButton(
                text = if (allowed) t(R.string.continue_btn) else t(R.string.check_again),
                onClick = {
                    allowed = UnknownSources.allowed(context)
                    if (allowed) onDone()
                },
                modifier = Modifier.focusRequester(cont),
                primary = allowed,
                icon = if (allowed) Icons.Rounded.Check else Icons.Rounded.Refresh,
            )
        }
    }
}
