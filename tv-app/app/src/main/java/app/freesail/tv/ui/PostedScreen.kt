package app.freesail.tv.ui

import android.app.Application
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Text
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.data.PosterStats
import app.freesail.tv.data.StatDay
import app.freesail.tv.ui.components.FsSurface
import app.freesail.tv.ui.components.SurfaceColors
import app.freesail.tv.util.Loader
import app.freesail.tv.util.formatCount
import app.freesail.tv.util.formatRating
import app.freesail.tv.util.t

/** The periods my_app_stats answers for. */
internal val STAT_SPANS = listOf(7, 30, 90)

/** What the chart can show. */
enum class StatMetric(val label: Int, val of: (StatDay) -> Int) {
    Devices(R.string.stat_new_devices, { it.devices }),
    Installs(R.string.stat_installs, { it.installs }),
    Views(R.string.stat_views, { it.views }),
    Opens(R.string.stat_opens, { it.opens }),
}

/** The apps posted from this TV and how they're doing; each period is kept once loaded. */
class PostedVm(app: Application) : AndroidViewModel(app) {
    var span by mutableIntStateOf(30); private set
    private val loaded = mutableMapOf<Int, List<PosterStats>>()
    val stats: Loader<List<PosterStats>> = Loader(viewModelScope, { OFFLINE }, cached = { loaded[span] }) {
        val days = span
        Services.api.posterStats(days).also { loaded[days] = it }
    }.also { it.load() }

    fun choose(days: Int) {
        if (days == span) return
        span = days
        stats.reload(keepContent = true)
    }
}

/** My apps, Posted (decision 0016): only this TV's own posts, only totals. */
@Composable
internal fun PostedApps(onOpenApp: (String) -> Unit, onPost: () -> Unit) {
    val vm: PostedVm = viewModel(key = "posted")
    Loaded(
        loader = vm.stats,
        skeleton = { FsLoadingList(2, 220.px) },
        isEmpty = { it.isEmpty() },
        emptyRecovery = {
            RecoveryConfig(
                icon = Icons.Rounded.Leaderboard,
                title = t(R.string.posted_empty),
                body = t(R.string.posted_empty_text),
                primaryAction = RecoveryAction(t(R.string.posted_post), Icons.Rounded.Add, onPost),
                upToTopBar = false,
                autoFocusPrimary = false, // the tabs keep focus
                registerTopBarDownTarget = true,
            )
        },
        upToTopBar = false,
        autoFocusPrimary = false,
    ) { list -> PostedList(list, vm.span, vm::choose, onOpenApp) }
}

@Composable
internal fun PostedList(apps: List<PosterStats>, span: Int, onSpan: (Int) -> Unit, onOpenApp: (String) -> Unit) {
    var metric by rememberSaveable { mutableStateOf(StatMetric.Devices) }
    Column(verticalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Segmented(StatMetric.entries, metric, { t(it.label) }, { metric = it })
            Segmented(STAT_SPANS, span, { t(R.string.stat_days, it.toString()) }, onSpan)
        }
        LazyColumn(
            modifier = Modifier.focusRestorer().topBarDownTarget().testTag("posted-list"),
            contentPadding = PaddingValues(start = 10.px, top = 10.px, end = 10.px, bottom = FsSpacing.ScreenBottom),
            verticalArrangement = Arrangement.spacedBy(FsSpacing.Md),
        ) {
            items(apps, key = { it.appId }) { a -> StatCard(a, metric, Modifier.returnFocusTarget(a.appId)) { onOpenApp(a.appId) } }
            item { Text(t(R.string.posted_note), style = FsType.Small.copy(color = FsColors.TextDim)) }
        }
    }
}

/** "12 more than before": how a number moved against the period before; null when there's nothing fair to compare. */
internal fun changeText(now: Int, before: Int?, text: (Int, String) -> String): String? = when {
    before == null -> null
    now > before -> text(R.string.stat_more, formatCount(now - before))
    now < before -> text(R.string.stat_fewer, formatCount(before - now))
    else -> text(R.string.stat_same, "")
}

@Composable
private fun StatCard(a: PosterStats, metric: StatMetric, modifier: Modifier, onClick: () -> Unit) {
    val change = { now: Int, before: Int? -> changeText(now, before) { id, n -> if (n.isEmpty()) t(id) else t(id, n) } }
    FsSurface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().testTag("posted-${a.appId}"),
        colors = SurfaceColors(FsColors.SurfaceContainerLow, FsColors.SurfaceContainer, Color.Transparent),
        focusedScale = 1f,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.px, vertical = 18.px), verticalArrangement = Arrangement.spacedBy(14.px)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.px)) {
                AppIcon(a.iconUrl, a.name, 44.px)
                Text(a.name, style = FsType.Heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.px)) {
                val cell = Modifier.weight(1f)
                Stat(cell, R.string.stat_new_devices, formatCount(a.newDevices), change(a.newDevices, a.prevDevices))
                Stat(cell, R.string.stat_installs, formatCount(a.newInstalls), change(a.newInstalls, a.prevInstalls))
                Stat(cell, R.string.stat_views, formatCount(a.views))
                Stat(cell, R.string.stat_opens, formatCount(a.opens))
                Stat(cell, R.string.stat_devices, formatCount(a.devices))
                Stat(cell, R.string.favorites, formatCount(a.favorites))
                Stat(cell, R.string.stat_rating, a.ratingAvg?.takeIf { a.ratingCount > 0 }?.let { "${formatRating(it)} (${formatCount(a.ratingCount)})" } ?: "–")
                Stat(cell, R.string.stat_shares, formatCount(a.shares))
            }
            DayChart(a.daily.map(metric.of), t(metric.label))
        }
    }
}

@Composable
private fun Stat(modifier: Modifier, label: Int, value: String, note: String? = null) {
    Column(modifier) {
        Text(t(label), style = FsType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = FsType.Heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (note != null) Text(note, style = FsType.Small.copy(color = FsColors.TextDim), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** One bar a day, today on the right. */
@Composable
private fun DayChart(days: List<Int>, label: String) {
    val max = days.maxOrNull() ?: 0
    if (max == 0) {
        Text(t(R.string.stat_none), style = FsType.Small.copy(color = FsColors.TextDim))
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.px)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(t(R.string.stat_per_day, label), style = FsType.Small)
            Text(t(R.string.stat_highest, formatCount(max)), style = FsType.Small)
        }
        Canvas(Modifier.fillMaxWidth().height(64.px)) {
            val line = 1f
            drawRect(FsColors.SurfaceContainerHighest, Offset(0f, size.height - line), Size(size.width, line))
            val step = size.width / days.size
            val gap = (step * 0.2f).coerceAtLeast(1f)
            val width = (step - gap).coerceAtMost(size.height / 2)
            days.forEachIndexed { i, n ->
                if (n == 0) return@forEachIndexed
                val h = ((size.height - line) * n / max).coerceAtLeast(3f)
                drawRoundRect(FsColors.Accent, Offset(step * i + (step - width) / 2, size.height - line - h), Size(width, h), CornerRadius(width * 0.15f))
            }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { Text(t(R.string.stat_today), style = FsType.Small.copy(color = FsColors.TextDim)) }
    }
}
