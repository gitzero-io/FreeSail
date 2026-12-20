package app.freesail.tv.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.freesail.tv.R
import app.freesail.tv.ui.components.Shimmer
import app.freesail.tv.ui.components.SkeletonBlock as ShimmerSkeletonBlock
import app.freesail.tv.ui.theme.FsReveal
import app.freesail.tv.util.LoadState
import app.freesail.tv.util.Loader
import app.freesail.tv.util.t

// Loading, error and retry for every screen that loads data (roadmap PR 10).

/**
 * Shows [loader]'s state: [skeleton] while loading, a recovery surface with Try again
 * after a failure, optional empty-state recovery when [isEmpty] holds, otherwise [content].
 * Coming back to the screen (on resume) refreshes data older than a minute, or retries after a failure.
 */
@Composable
fun <T> Loaded(
    loader: Loader<T>,
    skeleton: @Composable () -> Unit,
    isEmpty: (T) -> Boolean = { false },
    emptyRecovery: ((T) -> RecoveryConfig)? = null,
    errorShortcuts: List<RecoveryAction> = emptyList(),
    errorChips: List<RecoveryAction> = emptyList(),
    errorAlternativesTitle: String? = null,
    /** Shown instead of the error when there is nothing to load any more ([LoadState.Failed.gone]). */
    goneRecovery: (() -> RecoveryConfig)? = null,
    upToTopBar: Boolean = true,
    /** Whether the error and empty screens may take focus when they appear. Focus that was in the page stays in it either way. */
    autoFocusPrimary: Boolean = true,
    /** What gets focus when the page had it while loading; by default what Down from the top bar goes to. */
    contentFocus: FocusRequester? = null,
    /** For the error and empty screens, on a page that draws under the top bar. */
    recoveryModifier: Modifier = Modifier,
    onRetry: () -> Unit = loader::retry,
    content: @Composable (T) -> Unit,
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { loader.refreshIfStale() }
    val state = loader.state
    val phase = when {
        state is LoadState.Loading -> PagePhase.Loading
        state is LoadState.Failed -> PagePhase.Failed
        emptyRecovery != null && state is LoadState.Loaded && isEmpty(state.value) -> PagePhase.Empty
        else -> PagePhase.Content
    }
    KeepPageFocus(phase, contentFocus) {
        FsReveal(loading = state is LoadState.Loading) {
            when (state) {
                LoadState.Loading -> Shimmer(skeleton)
                is LoadState.Failed -> if (state.gone && goneRecovery != null) FsRecoverySurface(goneRecovery(), recoveryModifier) else LoadFailed(
                    message = state.message,
                    onRetry = onRetry,
                    shortcuts = errorShortcuts,
                    chips = errorChips,
                    alternativesTitle = errorAlternativesTitle,
                    autoFocusPrimary = autoFocusPrimary,
                    registerTopBarDownTarget = true,
                    upToTopBar = upToTopBar,
                    modifier = recoveryModifier,
                )
                is LoadState.Loaded -> {
                    if (emptyRecovery != null && isEmpty(state.value)) {
                        val config = emptyRecovery(state.value)
                        FsRecoverySurface(config.copy(autoFocusPrimary = config.autoFocusPrimary && autoFocusPrimary), recoveryModifier)
                    } else {
                        content(state.value)
                    }
                }
            }
        }
    }
}

internal enum class PagePhase { Loading, Failed, Empty, Content }

/**
 * Focus that is in the page stays in the page when what it shows is replaced: from Try again
 * to the loading screen, and on to what comes after it. Focus elsewhere (the top bar, the
 * tabs above a chart) is left alone.
 */
@Composable
internal fun KeepPageFocus(phase: PagePhase, contentFocus: FocusRequester? = null, content: @Composable () -> Unit) {
    val keeper = remember { FocusKeeper() }
    val waiting = remember { FocusRequester() }
    var holding by remember { mutableStateOf(false) }
    val downTargets = LocalDownTargets.current
    val screenKey = LocalScreenKey.current
    remember(phase) { keeper.onChanging() } // while composing, before the focused button is removed
    LaunchedEffect(phase) {
        withFrameNanos {}
        if (!keeper.takeRestore()) return@LaunchedEffect
        if (phase == PagePhase.Loading) {
            holding = true
            waiting.requestWhenReady()
        } else {
            repeat(10) {
                val target = contentFocus?.takeIf { phase == PagePhase.Content } ?: downTargets[screenKey]
                if (target?.requestWhenReady(frames = 1) == true) return@LaunchedEffect
                if (target == null) withFrameNanos {}
            }
        }
    }
    Box(Modifier.onFocusChanged { keeper.onFocusChanged(it.hasFocus) }) {
        content()
        if (phase == PagePhase.Loading) {
            // Nothing in a loading screen takes focus, so this does, until the page is there or the user moves away.
            Box(
                Modifier
                    .focusRequester(waiting)
                    .focusProperties { canFocus = holding }
                    .focusable()
                    .size(1.px)
                    .testTag("page-loading"),
            )
        }
    }
}

/** The error recovery surface with a Try again button and optional fallback shortcuts. */
@Composable
fun LoadFailed(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    shortcuts: List<RecoveryAction> = emptyList(),
    chips: List<RecoveryAction> = emptyList(),
    alternativesTitle: String? = null,
    autoFocusPrimary: Boolean = true,
    registerTopBarDownTarget: Boolean = autoFocusPrimary,
    upToTopBar: Boolean = true,
    primaryFocus: FocusRequester = remember { FocusRequester() },
) {
    FsRecoverySurface(
        primaryFocus = primaryFocus,
        config = RecoveryConfig(
            icon = Icons.Rounded.WifiOff,
            title = t(R.string.recovery_offline_title),
            body = message,
            primaryAction = RecoveryAction(
                label = t(R.string.try_again),
                icon = Icons.Rounded.Refresh,
                onClick = onRetry,
            ),
            alternativesTitle = alternativesTitle ?: t(R.string.recovery_try_instead),
            chips = chips,
            shortcuts = shortcuts,
            isError = true,
            autoFocusPrimary = autoFocusPrimary,
            registerTopBarDownTarget = registerTopBarDownTarget,
            upToTopBar = upToTopBar,
        ),
        modifier = modifier,
    )
}

/** A placeholder block sharing the screen-wide shimmer wave while its screen loads. */
@Composable
fun SkeletonBlock(modifier: Modifier, radius: Dp = 14.px) {
    ShimmerSkeletonBlock(modifier, radius)
}

@Composable
private fun RowScope.TileSkeleton() = Column(
    Modifier.weight(1f).glass(RoundedCornerShape(20.px)).padding(14.px), verticalArrangement = Arrangement.spacedBy(10.px),
) {
    SkeletonBlock(Modifier.size(48.px), 14.px)
    SkeletonBlock(Modifier.fillMaxWidth(0.7f).height(16.px), 6.px)
    SkeletonBlock(Modifier.fillMaxWidth().height(12.px), 6.px)
}

/** Rows of app tiles (Home's row, Browse, a category). */
@Composable
fun TileGridSkeleton(rows: Int = 2, columns: Int = 6) = Column(
    Modifier.fillMaxWidth().padding(vertical = 12.px), verticalArrangement = Arrangement.spacedBy(20.px),
) {
    repeat(rows) { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.px)) { repeat(columns) { TileSkeleton() } } }
}

/** A list of rows (Charts, My apps). */
@Composable
fun ListSkeleton(rows: Int = 6, modifier: Modifier = Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(8.px)) {
    repeat(rows) {
        Row(
            Modifier.fillMaxWidth().glass(RoundedCornerShape(20.px)).padding(horizontal = 20.px, vertical = 14.px),
            horizontalArrangement = Arrangement.spacedBy(20.px), verticalAlignment = Alignment.CenterVertically,
        ) {
            SkeletonBlock(Modifier.size(46.px), 14.px)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.px)) {
                SkeletonBlock(Modifier.fillMaxWidth(0.4f).height(16.px), 6.px)
                SkeletonBlock(Modifier.fillMaxWidth(0.25f).height(12.px), 6.px)
            }
        }
    }
}

@Composable
private fun ColumnScope.TextSkeleton() {
    SkeletonBlock(Modifier.width(180.px).height(14.px), 6.px)
    SkeletonBlock(Modifier.width(420.px).height(56.px), 12.px)
    SkeletonBlock(Modifier.fillMaxWidth(0.8f).height(16.px), 6.px)
    SkeletonBlock(Modifier.fillMaxWidth(0.6f).height(16.px), 6.px)
    Row(horizontalArrangement = Arrangement.spacedBy(12.px), modifier = Modifier.padding(top = 8.px)) {
        SkeletonBlock(Modifier.size(180.px, 52.px), 26.px)
        SkeletonBlock(Modifier.size(120.px, 52.px), 26.px)
    }
}

/** Home: the top app, then the "Most liked" row. */
@Composable
fun HomeSkeleton() = Column(verticalArrangement = Arrangement.spacedBy(26.px)) {
    Row(Modifier.fillMaxWidth().heightIn(min = 280.px), horizontalArrangement = Arrangement.spacedBy(48.px), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.px)) { TextSkeleton() }
        SkeletonBlock(Modifier.size(400.px, 225.px), 22.px)
    }
    SkeletonBlock(Modifier.width(160.px).height(20.px), 6.px)
    TileGridSkeleton(rows = 1)
}

/** App page: the hero card and the three cards below it. */
@Composable
fun AppSkeleton() = Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(22.px)) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 320.px).glass(RoundedCornerShape(28.px), FsColors.GlassHero, FsColors.HeroBorder)
            .padding(horizontal = 34.px, vertical = 28.px),
        verticalArrangement = Arrangement.spacedBy(12.px),
    ) { TextSkeleton() }
    Row(Modifier.fillMaxWidth().weight(1f).padding(bottom = 32.px), horizontalArrangement = Arrangement.spacedBy(18.px)) {
        repeat(3) {
            Column(Modifier.weight(1f).glass(RoundedCornerShape(22.px)).padding(20.px), verticalArrangement = Arrangement.spacedBy(12.px)) {
                SkeletonBlock(Modifier.width(140.px).height(16.px), 6.px)
                SkeletonBlock(Modifier.fillMaxWidth().height(14.px), 6.px)
                SkeletonBlock(Modifier.fillMaxWidth(0.7f).height(14.px), 6.px)
            }
        }
    }
}
