package app.freesail.tv.ui

import android.app.Application
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.Text
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.LikedApp
import app.freesail.tv.data.MilesEntry
import app.freesail.tv.data.PosterStats
import app.freesail.tv.install.InstalledInfo
import app.freesail.tv.util.Lang
import app.freesail.tv.util.Loader
import app.freesail.tv.util.LockStore
import app.freesail.tv.util.formatCount
import app.freesail.tv.util.t
import java.util.TimeZone

/** The Captain's Log (decision 0033): one month on this TV. Put together here; nothing about it is sent or stored. */
data class CaptainLog(
    val month: Month,
    /** Apps from the catalog that came onto this TV and are still on it. */
    val installed: List<AppSummary>,
    /** Apps favorited in this month that still are favorites. */
    val found: List<AppSummary>,
    val miles: Int,
    /** Devices that got an app posted from this TV. */
    val devices: Int,
) {
    val isEmpty get() = installed.isEmpty() && found.isEmpty() && miles == 0 && devices == 0
}

internal fun monthName(month: Month): String = month.name(Lang.locale)

internal fun captainLog(
    month: Month, apps: List<AppSummary>, onTv: Map<String, InstalledInfo>, favorites: List<LikedApp>,
    miles: List<MilesEntry>, posted: List<PosterStats>, zone: TimeZone = TimeZone.getDefault(),
): CaptainLog {
    fun inMonth(at: Long?) = at != null && Month.of(at, zone) == month
    val byId = apps.associateBy { it.id }
    return CaptainLog(
        month,
        installed = apps.filter { a ->
            val copy = onTv[a.packageName]
            !a.isAdult && copy != null && copy.certSha256.equals(a.certSha256, ignoreCase = true) && copy.installedAt > 0 && inMonth(copy.installedAt)
        }.sortedByDescending { onTv.getValue(it.packageName).installedAt },
        found = favorites.filter { inMonth(millisOf(it.createdAt)) }.mapNotNull { byId[it.appId] },
        miles = miles.filter { inMonth(millisOf(it.earnedAt)) }.sumOf { it.miles },
        // Counted per UTC day on the server.
        devices = posted.sumOf { p -> p.daily.filter { it.day.startsWith("$month-") }.sumOf { it.devices } },
    )
}

internal suspend fun loadLog(month: Month): CaptainLog = captainLog(
    month, Services.catalog.allApps(), Services.installed.index.orEmpty(),
    Services.api.myFavorites(), Services.api.myMiles().latest, Services.api.posterStats(90),
)

/** Whether to point at [month]'s log: once, not for a month before FreeSail was used, and only if [hasSomething]. */
internal suspend fun logIsNews(month: Month, store: LockStore, hasSomething: suspend () -> Boolean): Boolean {
    val told = store.read("told")
    if (told == month.toString()) return false
    // Also remembered when it's empty: it won't fill up any more.
    val news = hasSomething()
    store.write(mapOf("told" to month.toString()))
    return news
}

class LogVm(app: Application) : AndroidViewModel(app) {
    val months: List<Month> = Month.now().let { listOf(it, it.before()) }
    var month by mutableStateOf(months[0]); private set
    val log = Loader(viewModelScope, { OFFLINE }) { loadLog(month) }.also { it.load() }

    fun choose(m: Month) {
        if (m == month) return
        month = m
        log.reload(keepContent = true)
    }
}

@Composable
internal fun CaptainsLog(onOpenApp: (String) -> Unit, onFindNew: () -> Unit) {
    val vm: LogVm = viewModel(key = "log")
    Loaded(loader = vm.log, skeleton = { FsLoadingList(4, 84.px) }, upToTopBar = false, autoFocusPrimary = false) { LogPage(it, vm.months, vm.month, vm::choose, onOpenApp, onFindNew) }
}

@Composable
internal fun LogPage(log: CaptainLog, months: List<Month>, chosen: Month, onMonth: (Month) -> Unit, onOpenApp: (String) -> Unit, onFindNew: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FsSpacing.Xl)) {
        Column(
            Modifier.width(470.px).tonalCard(FsShapes.Card, FsColors.SurfaceContainer).padding(24.px),
            verticalArrangement = Arrangement.spacedBy(14.px),
        ) {
            CardTitle(t(R.string.log_title), Icons.AutoMirrored.Rounded.MenuBook)
            Segmented(months, chosen, ::monthName, onMonth)
            Line(formatCount(log.installed.size), t(R.string.log_installed))
            Line(formatCount(log.found.size), t(R.string.log_found))
            Line(formatCount(log.miles), t(R.string.log_miles))
            if (log.devices > 0) Line(formatCount(log.devices), t(R.string.log_devices))
            Text(t(R.string.log_note), style = FsType.Small.copy(color = FsColors.TextDim))
        }
        LazyColumn(
            modifier = Modifier.weight(1f).focusRestorer().topBarDownTarget().testTag("log-list"),
            contentPadding = PaddingValues(start = 4.px, top = 4.px, end = 4.px, bottom = FsSpacing.ScreenBottom),
            verticalArrangement = Arrangement.spacedBy(FsSpacing.Sm),
        ) {
            if (log.installed.isEmpty() && log.found.isEmpty()) item { Text(t(R.string.log_empty), style = FsType.Body) }
            section(R.string.log_installed, "in-", log.installed, onOpenApp)
            section(R.string.log_found, "fav-", log.found, onOpenApp)
            item { FsButton(t(R.string.miles_find), onFindNew, icon = Icons.Rounded.Apps) }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(title: Int, key: String, apps: List<AppSummary>, onOpenApp: (String) -> Unit) {
    if (apps.isEmpty()) return
    item(key = key) { Text(t(title), style = FsType.Heading) }
    items(apps, key = { key + it.id }) { a ->
        ListItem(
            selected = false,
            onClick = { onOpenApp(a.id) },
            modifier = Modifier.fillMaxWidth(),
            shape = ListItemDefaults.shape(FsShapes.Tile),
            colors = ListItemDefaults.colors(
                containerColor = FsColors.SurfaceContainerLow,
                contentColor = FsColors.Text,
                focusedContainerColor = FsColors.SurfaceContainerHigh,
                focusedContentColor = FsColors.Text,
            ),
            border = ListItemDefaults.border(border = Border.None, focusedBorder = Border(BorderStroke(FocusBorder, FsColors.Accent), shape = FsShapes.Tile)),
            scale = ListItemDefaults.scale(focusedScale = 1f),
            leadingContent = { AppIcon(a.iconUrl, a.name, 40.px, radius = 11.px) },
            headlineContent = { Text(a.name, style = FsType.CardTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = { Text(a.developerName, style = FsType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        )
    }
}

@Composable
private fun Line(value: String, label: String) = Column {
    Text(value, style = FsType.Title)
    Text(label, style = FsType.Small)
}
