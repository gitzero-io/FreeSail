package app.freesail.tv.ui

import android.app.Application
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Sailing
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Share
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Border
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.Text
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.data.MilesEntry
import app.freesail.tv.data.MyMiles
import app.freesail.tv.util.Loader
import app.freesail.tv.util.LockStore
import app.freesail.tv.util.formatCount
import app.freesail.tv.util.t

class MilesVm(app: Application) : AndroidViewModel(app) {
    val miles = Loader(viewModelScope, { OFFLINE }) { Services.api.myMiles() }.also { it.load() }
}

internal fun rankName(rank: String): Int = when (rank) {
    "captain" -> R.string.rank_captain
    "navigator" -> R.string.rank_navigator
    "sailor" -> R.string.rank_sailor
    else -> R.string.rank_deckhand
}

/** What miles were for; null for a kind this version doesn't know yet. */
internal fun milesReason(kind: String): Int? = when (kind) {
    "first_aboard" -> R.string.miles_first
    "good_post" -> R.string.miles_post
    "shared" -> R.string.miles_shared
    "shipmate" -> R.string.miles_shipmate
    "installed" -> R.string.miles_installed
    else -> null
}

private fun milesIcon(kind: String): ImageVector = when (kind) {
    "good_post" -> Icons.Rounded.Explore
    "shared" -> Icons.Rounded.Share
    "shipmate" -> Icons.Rounded.Groups
    "installed" -> Icons.Rounded.Download
    "first_aboard" -> Icons.Rounded.Flag
    else -> Icons.Rounded.Sailing
}

/** How far along the way from this rank to the next, 0 to 1. */
internal fun rankProgress(m: MyMiles): Float {
    val goal = m.nextAt ?: return 1f
    val from = when (m.rank) { "navigator" -> 250L; "sailor" -> 50L; else -> 0L }
    return ((m.total - from).toFloat() / (goal - from)).coerceIn(0f, 1f)
}

/** The message for miles earned since the last time, or null. One thing says what it was for; several give their sum. */
internal fun milesNews(m: MyMiles, store: LockStore, text: (Int, Array<Any>) -> String = { id, args -> t(id, *args) }): String? {
    val seen = store.read("seen")?.toLongOrNull() ?: 0
    val new = m.latest.filter { it.id > seen }
    if (new.isEmpty()) return null
    store.write(mapOf("seen" to new.maxOf { it.id }.toString()))
    val one = new.singleOrNull()
    val reason = one?.let { milesReason(it.kind) }
    return if (one?.app != null && reason != null) text(R.string.miles_news, arrayOf(one.miles.toString(), text(reason, emptyArray()), one.app))
    else text(R.string.miles_many, arrayOf(new.sumOf { it.miles }.toString()))
}

/** My apps, Miles (decision 0031): the total and rank, how to earn them, and what this TV earned them for. */
@Composable
internal fun Miles(onOpenApp: (String) -> Unit, onFindNew: () -> Unit) {
    val vm: MilesVm = viewModel(key = "miles")
    Loaded(loader = vm.miles, skeleton = { FsLoadingList(4, 84.px) }, upToTopBar = false, autoFocusPrimary = false) { MilesPage(it, onOpenApp, onFindNew) }
}

@Composable
internal fun MilesPage(m: MyMiles, onOpenApp: (String) -> Unit, onFindNew: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FsSpacing.Xl)) {
        Column(
            Modifier.width(470.px).tonalCard(FsShapes.Card, FsColors.SurfaceContainer).padding(24.px),
            verticalArrangement = Arrangement.spacedBy(12.px),
        ) {
            CardTitle(t(R.string.miles_full), Icons.Rounded.Sailing)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.px)) {
                Text(formatCount(m.total.toInt()), style = FsType.Display)
                FsStatusBadge(t(rankName(m.rank)), FsColors.PrimaryContainer, FsColors.OnPrimaryContainer)
            }
            FsWavyBar(Modifier.fillMaxWidth(), progress = rankProgress(m))
            val goal = m.nextAt
            val next = m.nextRank
            Text(
                if (goal == null || next == null) t(R.string.miles_top) else t(R.string.miles_to, formatCount((goal - m.total).toInt()), t(rankName(next))),
                style = FsType.Small.copy(color = FsColors.TextNav),
            )
            Text(t(R.string.miles_about), style = FsType.Body)
            for (line in listOf(R.string.miles_first_how, R.string.miles_post_how, R.string.miles_shared_how, R.string.miles_shipmate_how, R.string.miles_installed_how)) Text(t(line), style = FsType.Small)
        }
        LazyColumn(
            modifier = Modifier.weight(1f).focusRestorer().topBarDownTarget().testTag("miles-list"),
            contentPadding = PaddingValues(start = 4.px, top = 4.px, end = 4.px, bottom = FsSpacing.ScreenBottom),
            verticalArrangement = Arrangement.spacedBy(FsSpacing.Sm),
        ) {
            if (m.latest.isEmpty()) item { Text(t(R.string.miles_empty), style = FsType.Body) }
            items(m.latest, key = { it.id }) { MilesRow(it, onOpenApp) }
            item { FsButton(t(R.string.miles_find), onFindNew, Modifier.testTag("miles-find"), icon = Icons.Rounded.Apps) }
        }
    }
}

@Composable
private fun MilesRow(e: MilesEntry, onOpenApp: (String) -> Unit) {
    ListItem(
        selected = false,
        onClick = { e.appId?.let(onOpenApp) },
        modifier = Modifier.fillMaxWidth().then(e.appId?.let { Modifier.returnFocusTarget(it) } ?: Modifier),
        shape = ListItemDefaults.shape(FsShapes.Tile),
        colors = ListItemDefaults.colors(
            containerColor = FsColors.SurfaceContainerLow,
            contentColor = FsColors.Text,
            focusedContainerColor = FsColors.SurfaceContainerHigh,
            focusedContentColor = FsColors.Text,
        ),
        border = ListItemDefaults.border(border = Border.None, focusedBorder = Border(BorderStroke(FocusBorder, FsColors.Accent), shape = FsShapes.Tile)),
        scale = ListItemDefaults.scale(focusedScale = 1f),
        leadingContent = { Icon(milesIcon(e.kind), contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(28.px)) },
        headlineContent = { Text(t(milesReason(e.kind) ?: R.string.miles), style = FsType.Heading, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(e.app ?: t(R.string.miles_gone), style = FsType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = { Text(t(R.string.miles_plus, e.miles.toString()), style = FsType.Heading.copy(color = FsColors.Accent)) },
    )
}
