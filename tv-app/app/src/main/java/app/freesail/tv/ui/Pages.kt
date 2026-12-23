package app.freesail.tv.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity

/**
 * Screenfuls, one above the other. The page shows whichever has focus, whole:
 * it never stops half way, and [first] keeps the size it has on its own.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Pages(modifier: Modifier = Modifier, first: @Composable ColumnScope.() -> Unit, rest: List<@Composable () -> Unit>) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val page = maxHeight
        val pagePx = with(LocalDensity.current) { page.roundToPx() }
        val scroll = rememberScrollState()
        var shown by rememberSaveable { mutableIntStateOf(0) }
        LaunchedEffect(shown, pagePx) { scroll.animateScrollTo(shown * pagePx, FsMotion.spatial()) }
        // Focus moves whole pages (above); the rows and lists inside still scroll by themselves.
        val normal = LocalBringIntoViewSpec.current
        val still = remember { object : BringIntoViewSpec { override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f } }
        CompositionLocalProvider(LocalBringIntoViewSpec provides still) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                CompositionLocalProvider(LocalBringIntoViewSpec provides normal) {
                    Column(
                        Modifier.fillMaxWidth().height(page).onFocusChanged { if (it.hasFocus) shown = 0 },
                        verticalArrangement = Arrangement.spacedBy(20.px),
                        content = first,
                    )
                    rest.forEachIndexed { i, content ->
                        Box(Modifier.fillMaxWidth().height(page).onFocusChanged { if (it.hasFocus) shown = i + 1 }) { content() }
                    }
                }
            }
        }
    }
}
