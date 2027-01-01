package app.freesail.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import app.freesail.tv.R
import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.PosterBadge
import app.freesail.tv.util.categoryLabel
import app.freesail.tv.util.formatCount
import app.freesail.tv.util.formatRating
import app.freesail.tv.util.formatSize
import app.freesail.tv.util.t

/** One fact of the row: a name, a big value or an icon, and what it's about (or [stars]). */
internal data class GlanceFact(val label: String, val value: String? = null, val icon: ImageVector? = null, val detail: String = "", val stars: Double? = null)

/** Ratings, downloads, place in the category, developer and size, like the website's row (decision 0043). Unknown ones are left out. */
internal fun glanceFacts(d: AppDetail, downloads: Int?, place: Int?, badge: PosterBadge?): List<GlanceFact> = listOfNotNull(
    d.ratingAvg?.takeIf { d.ratingCount > 0 }?.let { GlanceFact(ratingsText(d.ratingCount), formatRating(it), stars = it) }
        ?: GlanceFact(t(R.string.glance_ratings), "–", detail = t(R.string.glance_none)).takeIf { !d.isAdult },
    downloads?.let { GlanceFact(t(R.string.glance_downloads), formatCount(it), detail = t(R.string.glance_through)) },
    categoryLabel(d.category)?.let { t(it) }?.let { name ->
        if (place != null) GlanceFact(t(R.string.glance_by_rating), t(R.string.glance_place, place), detail = name)
        else GlanceFact(t(R.string.info_category), icon = Icons.Rounded.Apps, detail = name)
    },
    d.developerName.trim().takeIf { it.isNotEmpty() }?.let {
        GlanceFact(t(R.string.info_developer), icon = if (badge == PosterBadge.Developer) Icons.Rounded.Verified else Icons.Rounded.Code, detail = it)
    },
    d.latest?.fileSize?.takeIf { it > 0 }?.let { formatSize(it).split(" ") }?.let { (n, unit) -> GlanceFact(t(R.string.glance_size), n, detail = unit) },
)

/** Nothing here to press: the page it's on shows whole as soon as something in it has focus. */
@Composable
internal fun GlanceBar(facts: List<GlanceFact>, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(112.px).tonalCard(FsShapes.Hero, FsColors.SurfaceContainer).padding(vertical = 14.px).testTag("glance"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        facts.forEachIndexed { i, f ->
            if (i > 0) Box(Modifier.width(1.px).fillMaxHeight().background(FsColors.OutlineVariant))
            Column(
                Modifier.weight(1f).padding(horizontal = 12.px).semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.px),
            ) {
                Text(f.label, style = FsType.Small.copy(color = FsColors.TextDim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.height(32.px), contentAlignment = Alignment.Center) {
                    if (f.icon != null) Icon(f.icon, contentDescription = null, tint = FsColors.TextNav, modifier = Modifier.size(28.px))
                    else Text(f.value.orEmpty(), style = grotesk(28, 700, tracking = -0.02f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (f.stars != null) Stars(f.stars, 16)
                else Text(f.detail, style = FsType.Small.copy(fontWeight = FontWeight(600), color = FsColors.TextNav), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The app page's last screenful: the developer's other apps. */
@Composable
internal fun MoreByPage(developer: String, apps: List<AppSummary>, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
        Text(t(R.string.more_from, developer), style = FsType.Title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        LazyVerticalGrid(
            GridCells.Fixed(4),
            Modifier.fillMaxWidth().weight(1f).focusRestorer(),
            contentPadding = PaddingValues(12.px),
            horizontalArrangement = Arrangement.spacedBy(22.px),
            verticalArrangement = Arrangement.spacedBy(22.px),
        ) {
            items(apps, key = { it.id }) { a ->
                AppBannerCard(
                    a.name, a.developerName, a.iconUrl, a.coverUrl, Modifier.returnFocusTarget(MORE_KEY + a.id).testTag("more-${a.id}"),
                    rating = a.ratingAvg, reviews = a.ratingCount, adult = a.isAdult, maiden = isMaiden(a.listedAt, a.isAdult), onClick = { onOpen(a.id) },
                )
            }
        }
    }
}

/** The same app can also be in the list the page was opened from. */
internal const val MORE_KEY = "more:"
