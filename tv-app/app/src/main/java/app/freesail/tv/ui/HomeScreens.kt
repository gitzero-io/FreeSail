package app.freesail.tv.ui

import app.freesail.tv.R
import app.freesail.tv.util.t
import app.freesail.tv.util.Lang
import app.freesail.tv.data.AppSummary
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Text
import app.freesail.tv.Services
import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.LeaderRow
import app.freesail.tv.data.Period
import app.freesail.tv.util.formatCount
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import app.freesail.tv.BuildConfig
import app.freesail.tv.util.resolveStorageUrl
import coil3.compose.AsyncImage

internal val OFFLINE: String get() = t(R.string.offline)

/** Like/unlike with an optimistic count; shared by Home and Leaderboard. */
private suspend fun toggleLike(id: String, liked: Boolean): Boolean =
    runCatching { Services.api.setLiked(id, !liked) }.isSuccess

// =============================================================== Home (docs/designs/1-home.html)

class HomeVm : ViewModel() {
    var rows by mutableStateOf<List<LeaderRow>>(emptyList()); private set
    var hero by mutableStateOf<AppDetail?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    var liked by mutableStateOf(false); private set
    var weekly by mutableStateOf(true); private set

    init {
        viewModelScope.launch {
            runCatching {
                // Early on the week may be empty: fall back to all-time (SPEC §4.4 note).
                val week = Services.api.leaderboard(Period.Week, 6)
                weekly = week.isNotEmpty()
                rows = week.ifEmpty { Services.api.leaderboard(Period.All, 6) }
                hero = rows.firstOrNull()?.let { Services.api.app(it.appId) }
                hero?.let { liked = runCatching { Services.api.isLiked(it.id) }.getOrDefault(false) }
            }.onFailure { error = OFFLINE }
        }
    }

    fun toggleLike() {
        val h = hero ?: return
        viewModelScope.launch {
            if (toggleLike(h.id, liked)) {
                liked = !liked
                hero = h.copy(likeCount = h.likeCount + if (liked) 1 else -1)
            }
        }
    }
}

@Composable
fun HomeScreen(onOpenApp: (String) -> Unit, onInstall: (String) -> Unit, onSeeAll: () -> Unit) {
    val vm: HomeVm = viewModel()
    vm.error?.let { Message(it); return }
    val hero = vm.hero ?: return
    val heroRow = vm.rows.firstOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(26.px)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 280.px), horizontalArrangement = Arrangement.spacedBy(48.px), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.px)) {
                Text(t(if (vm.weekly) R.string.home_hot else R.string.home_top).uppercase(Lang.locale), style = FsType.Eyebrow)
                // Long names step down in size so they fit on one line next to the cover.
                val titlePx = when { hero.name.length > 30 -> 46; hero.name.length > 18 -> 56; else -> 68 }
                Text(hero.name, style = grotesk(titlePx, tracking = -0.02f, lineHeight = 1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(hero.description, style = inter(17, color = FsColors.TextDim, lineHeight = 1.5f), maxLines = 2,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 520.px))
                Row(horizontalArrangement = Arrangement.spacedBy(22.px), verticalAlignment = Alignment.CenterVertically) {
                    Likes(hero.likeCount); WorkingDot(hero.workingPct); CodeText(hero.shortCode)
                }
                Row(Modifier.padding(top = 6.px), horizontalArrangement = Arrangement.spacedBy(12.px)) {
                    val state = rememberInstallState(hero.packageName, hero.latest?.versionCode ?: 0, hero.certSha256)
                    MainActionButton(hero.packageName, state, { onInstall(hero.id) }, Modifier.topBarDownTarget())
                    UninstallButton(hero.packageName, state)
                    FsButton(if (vm.liked) t(R.string.liked) else t(R.string.like), vm::toggleLike)
                    FsButton(t(R.string.details), { onOpenApp(hero.id) }, kind = ButtonKind.Ghost)
                }
            }
            val cover = resolveStorageUrl(hero.coverUrl, BuildConfig.SUPABASE_URL)
            // With a cover: the cover (16:9, the hero's height) with the icon over its corner.
            // Without one: the big icon on its own, as before.
            Box(Modifier.size(if (cover != null) 440.px else 340.px, 280.px)) {
                if (cover != null) {
                    AsyncImage(cover, null, contentScale = ContentScale.Crop,
                        modifier = Modifier.align(Alignment.TopEnd).size(400.px, 225.px)
                            .glass(RoundedCornerShape(22.px), Color(0xFF12151B), Color(0xFF23262E)).clip(RoundedCornerShape(22.px)))
                    AppIcon(hero.iconUrl, hero.name, 96.px, Modifier.align(Alignment.BottomStart).offset(x = 4.px, y = (-6).px), radius = 24.px)
                } else {
                    AppIcon(hero.iconUrl, hero.name, 250.px, Modifier.align(Alignment.TopEnd).offset(x = (-40).px, y = 10.px), radius = 60.px)
                }
                if (vm.weekly && heroRow != null && heroRow.periodLikes > 0) {
                    Column(
                        Modifier.align(if (cover != null) Alignment.BottomEnd else Alignment.BottomStart).offset(y = (-18).px)
                            .glass(RoundedCornerShape(16.px), FsColors.Chip, Color.White.copy(alpha = 0.1f))
                            .padding(horizontal = 16.px, vertical = 12.px),
                        verticalArrangement = Arrangement.spacedBy(2.px),
                    ) {
                        Text("+${formatCount(heroRow.periodLikes.toInt())}", style = inter(22, 700, FsColors.Accent))
                        Text(t(R.string.likes_this_week), style = inter(12, color = FsColors.TextDim))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(t(if (vm.weekly) R.string.most_liked_week else R.string.most_liked), style = inter(19, 600))
            GlassSurface(onSeeAll, shape = RoundedCornerShape(50), container = Color.Transparent, border = Color.Transparent) {
                Text(t(R.string.see_all), style = inter(14, color = FsColors.TextDim), modifier = Modifier.padding(horizontal = 10.px, vertical = 4.px))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.px)) {
            vm.rows.take(6).forEach { r ->
                AppTile(r.name, r.iconUrl, if (vm.weekly) r.periodLikes.toInt() else r.likeCount, r.workingPct, Modifier.weight(1f).returnFocusTarget(r.appId)) { onOpenApp(r.appId) }
            }
            repeat(6 - vm.rows.size.coerceAtMost(6)) { Spacer(Modifier.weight(1f)) }
        }
    }
}

// =============================================================== Leaderboard (docs/designs/2-leaderboard.html)

class LeaderboardVm : ViewModel() {
    var period by mutableStateOf(Period.Week); private set
    var rows by mutableStateOf<List<LeaderRow>>(emptyList()); private set
    var focused by mutableStateOf<LeaderRow?>(null); private set
    var liked by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var loaded by mutableStateOf(false); private set
    /** Package and version of each app, to show Install, Update or Open. */
    var apps by mutableStateOf<Map<String, AppSummary>>(emptyMap()); private set

    init {
        select(Period.Week)
        viewModelScope.launch { runCatching { Services.api.allApps() }.onSuccess { all -> apps = all.associateBy { it.id } } }
    }

    fun select(p: Period) {
        period = p
        viewModelScope.launch {
            runCatching { Services.api.leaderboard(p, 50) }
                .onSuccess { rows = it; error = null; focused = null; focus(it.firstOrNull()) }
                .onFailure { error = OFFLINE }
            loaded = true
        }
    }

    fun focus(row: LeaderRow?) {
        if (row == null || row.appId == focused?.appId) return
        focused = row
        liked = false
        viewModelScope.launch { liked = runCatching { Services.api.isLiked(row.appId) }.getOrDefault(false) }
    }

    fun toggleLike() {
        val f = focused ?: return
        viewModelScope.launch {
            if (toggleLike(f.appId, liked)) {
                liked = !liked
                val d = if (liked) 1 else -1
                val updated = f.copy(likeCount = f.likeCount + d, periodLikes = f.periodLikes + d)
                focused = updated
                rows = rows.map { if (it.appId == f.appId) updated else it }
            }
        }
    }
}

private fun periodLabel(p: Period) = t(when (p) { Period.Week -> R.string.period_week; Period.Month -> R.string.period_month; Period.All -> R.string.period_all; Period.Rising -> R.string.period_rising })
private fun periodPhrase(p: Period) = t(when (p) { Period.Week -> R.string.phrase_week; Period.Month -> R.string.phrase_month; Period.All -> R.string.phrase_all; Period.Rising -> R.string.phrase_rising })
private fun noneYet(p: Period) = t(when (p) { Period.Week -> R.string.none_week; Period.Month -> R.string.none_month; Period.All -> R.string.none_all; Period.Rising -> R.string.none_rising })

@Composable
fun LeaderboardScreen(onOpenApp: (String) -> Unit, onInstall: (String) -> Unit) {
    val vm: LeaderboardVm = viewModel()
    Column(verticalArrangement = Arrangement.spacedBy(24.px)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.px), verticalAlignment = Alignment.Bottom) {
                Text(t(R.string.leaderboard), style = grotesk(34, tracking = -0.02f))
                Text(t(R.string.ranked_by_likes), style = inter(14, color = FsColors.TextFaint), modifier = Modifier.padding(bottom = 4.px))
            }
            Segmented(Period.entries, vm.period, ::periodLabel, vm::select)
        }
        vm.error?.let { Message(it); return }
        if (vm.loaded && vm.rows.isEmpty()) { Message(noneYet(vm.period)); return }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.px)) {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.px), contentPadding = PaddingValues(bottom = 24.px)) {
                items(vm.rows, key = { it.appId }) { row -> LeaderRowItem(row, vm.period, { vm.focus(row) }) { onOpenApp(row.appId) } }
            }
            vm.focused?.let { f -> LeaderPanel(f, vm.apps[f.appId], vm.period, vm.liked, { onInstall(f.appId) }, vm::toggleLike) }
        }
    }
}

@Composable
private fun LeaderRowItem(row: LeaderRow, period: Period, onFocus: () -> Unit, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    GlassSurface(
        onClick, Modifier.fillMaxWidth().returnFocusTarget(row.appId).onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocus() },
        shape = RoundedCornerShape(20.px), container = FsColors.Row, border = Color.Transparent, borderWidth = 2.px, focusedScale = 1f,
    ) {
        Row(Modifier.padding(horizontal = 20.px, vertical = 12.px), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.px)) {
            Text("%02d".format(row.rank), style = grotesk(40, lineHeight = 1f, color = if (focused) FsColors.Text else FsColors.RankDim), modifier = Modifier.width(56.px))
            AppIcon(row.iconUrl, row.name, 46.px, radius = 14.px)
            Column(Modifier.weight(1f)) {
                Text(row.name, style = inter(17, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(row.developerName, style = inter(13, color = FsColors.TextFaint), maxLines = 1)
            }
            WorkingChip(row.workingPct)
            Text(
                formatCount(if (period == Period.All) row.likeCount else row.periodLikes.toInt()),
                style = grotesk(22, color = if (focused) FsColors.Accent else FsColors.Text),
                textAlign = TextAlign.End, modifier = Modifier.width(76.px),
            )
        }
    }
}

@Composable
private fun LeaderPanel(f: LeaderRow, app: AppSummary?, period: Period, liked: Boolean, onInstall: () -> Unit, onLike: () -> Unit) {
    Column(
        Modifier.width(380.px).fillMaxHeight().padding(bottom = 24.px).glass(RoundedCornerShape(28.px)).padding(26.px),
        verticalArrangement = Arrangement.spacedBy(16.px),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.px), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(f.iconUrl, f.name, 56.px, radius = 16.px)
            Column {
                Text(f.name, style = inter(19, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(t(R.string.rank_phrase, f.rank, periodPhrase(period)), style = inter(13, color = FsColors.TextFaint))
            }
        }
        Column {
            Text(formatCount(f.likeCount), style = grotesk(80, tracking = -0.03f, lineHeight = 0.95f))
            Row(Modifier.padding(top = 6.px)) {
                Text(t(R.string.likes_word), style = inter(14, color = FsColors.TextDim))
                if (period == Period.Week || period == Period.Month) {
                    Text(" · ", style = inter(14, color = FsColors.TextDim))
                    Text("+${formatCount(f.periodLikes.toInt())} ${periodPhrase(period)}", style = inter(14, 600, FsColors.Accent))
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.px)) {
            val pct = f.workingPct
            if (pct == null) Text(t(R.string.not_enough_reports_yet), style = inter(14, color = FsColors.TextFaint))
            else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(t(R.string.pct_working_label, pct.toInt()), style = inter(14, 600, FsColors.Working))
                Text(t(R.string.pct_broken_label, 100 - pct.toInt()), style = inter(14, 600, FsColors.Broken))
            }
            SplitBar(pct, 8)
        }
        Box(Modifier.fillMaxWidth().height(1.px).background(FsColors.GlassBorder))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(t(R.string.short_code), style = inter(14, color = FsColors.TextDim))
            Text(f.shortCode ?: "—", style = grotesk(26, tracking = 0.08f))
        }
        Spacer(Modifier.weight(1f))
        var sharing by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.px)) {
            val state = rememberInstallState(app?.packageName.orEmpty(), app?.latest?.versionCode ?: 0, app?.certSha256.orEmpty())
            MainActionButton(app?.packageName.orEmpty(), state, onInstall, Modifier.weight(1f), sizePx = 15, padH = 0)
            UninstallButton(app?.packageName.orEmpty(), state, Modifier.weight(1f), sizePx = 15, padH = 0)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.px)) {
            FsButton(if (liked) t(R.string.liked) else t(R.string.like), onLike, Modifier.weight(1f), sizePx = 15, padH = 0)
            f.shortCode?.let { FsButton(t(R.string.share), { sharing = true }, Modifier.weight(1f), kind = ButtonKind.Ghost, sizePx = 15, padH = 0) }
        }
        f.shortCode?.let { code -> if (sharing) ShareDialog(code, f.name, onClose = { sharing = false }) }
    }
}
