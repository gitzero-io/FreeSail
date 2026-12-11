package app.freesail.tv.ui

import app.freesail.tv.R
import app.freesail.tv.util.t
import app.freesail.tv.util.Lang
import app.freesail.tv.install.UserException
import app.freesail.tv.install.PackageChanges
import android.app.Application
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Text
import app.freesail.tv.BuildConfig
import app.freesail.tv.Services
import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.MyReport
import app.freesail.tv.data.Report
import app.freesail.tv.install.ApkInstaller
import app.freesail.tv.install.HashMismatchException
import app.freesail.tv.install.InstallEvents
import app.freesail.tv.install.InstallResult
import app.freesail.tv.install.InstallState
import app.freesail.tv.install.Installed
import app.freesail.tv.install.UnknownSources
import app.freesail.tv.install.installState
import app.freesail.tv.util.ageLabel
import app.freesail.tv.util.androidVersionName
import app.freesail.tv.util.formatCount
import app.freesail.tv.util.formatSize
import app.freesail.tv.util.galleryImages
import app.freesail.tv.util.resolveStorageUrl
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

/** Where the install button is in its journey. */
sealed interface Progress {
    data object Idle : Progress
    data class Downloading(val fraction: Float) : Progress
    data object Installing : Progress
    data class Failed(val message: String) : Progress
}

class AppVm(app: Application) : AndroidViewModel(app) {
    var detail by mutableStateOf<AppDetail?>(null); private set
    var reports by mutableStateOf<List<Report>>(emptyList()); private set
    var liked by mutableStateOf(false); private set
    var state by mutableStateOf<InstallState>(InstallState.NotInstalled); private set
    var progress by mutableStateOf<Progress>(Progress.Idle); private set
    var error by mutableStateOf<String?>(null); private set
    var reported by mutableStateOf<String?>(null); private set
    /** This TV's own working/broken report on the latest version, if any. */
    var mine by mutableStateOf<MyReport?>(null); private set
    /** "Install" pressed on Home/Leaderboard: start once, as soon as the page has loaded. */
    var autoInstallHandled = false
    private val installer = ApkInstaller(app, Services.api.http)

    init {
        viewModelScope.launch {
            InstallEvents.results.collect { r ->
                progress = when (r) {
                    InstallResult.Success -> {
                        detail?.let { d -> d.latest?.let { Services.api.recordInstall(d.id, it.id) } }
                        Progress.Idle
                    }
                    is InstallResult.Failure -> Progress.Failed(r.message)
                }
                refreshInstalled()
            }
        }
    }

    fun load(id: String) {
        if (detail?.id == id) return
        viewModelScope.launch {
            runCatching { Services.api.app(id) }
                .onSuccess { d ->
                    if (d == null) { error = t(R.string.app_unavailable); return@onSuccess }
                    refreshInstalled(d)
                    detail = d
                    reports = runCatching { Services.api.recentReports(id) }.getOrDefault(emptyList())
                    liked = runCatching { Services.api.isLiked(id) }.getOrDefault(false)
                    mine = d.latest?.let { v -> runCatching { Services.api.myReport(v.id) }.getOrNull() }
                }
                .onFailure { error = OFFLINE }
        }
    }

    fun refreshInstalled(d: AppDetail? = detail) {
        val v = d?.latest ?: return
        state = installState(Installed.info(getApplication(), d.packageName), v.versionCode, d.certSha256)
    }

    fun install() {
        val d = detail ?: return
        val v = d.latest ?: return
        if (progress is Progress.Downloading || progress is Progress.Installing) return
        viewModelScope.launch {
            try {
                progress = Progress.Downloading(0f)
                val file = installer.download(v.apkUrl, v.fileSha256, v.fileSize) { progress = Progress.Downloading(it) }
                progress = Progress.Installing
                installer.install(file, d.packageName)
            } catch (e: HashMismatchException) {
                progress = Progress.Failed(e.message!!)
            } catch (e: Exception) {
                progress = Progress.Failed((e as? UserException)?.message ?: t(R.string.download_failed))
            }
        }
    }

    fun toggleLike() {
        val d = detail ?: return
        viewModelScope.launch {
            runCatching { Services.api.setLiked(d.id, !liked) }.onSuccess {
                liked = !liked
                detail = d.copy(likeCount = d.likeCount + if (liked) 1 else -1)
            }
        }
    }

    fun report(working: Boolean) {
        val d = detail ?: return
        val v = d.latest ?: return
        viewModelScope.launch {
            runCatching { Services.api.report(d.id, v.id, working) }
                .onSuccess { mine = it; reported = null; refreshReports() }
                .onFailure { reported = t(R.string.save_failed) }
        }
    }

    fun noteSaved(note: String?) {
        mine = mine?.copy(note = note)
        refreshReports()
    }

    private fun refreshReports() {
        val d = detail ?: return
        viewModelScope.launch { reports = runCatching { Services.api.recentReports(d.id) }.getOrDefault(reports) }
    }
}

/** App page, docs/designs/3-app-page.html. */
@Composable
fun AppScreen(appId: String, autoInstall: Boolean, onBack: () -> Unit, needsSetup: () -> Unit) {
    val vm: AppVm = viewModel(key = "app-$appId")
    val context = LocalContext.current
    LaunchedEffect(appId) { vm.load(appId) }
    // Back from Android's installer dialog or Settings: re-check what's installed.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshInstalled() }
    LaunchedEffect(PackageChanges.count) { vm.refreshInstalled() }

    vm.error?.let { Message(it); return }
    val d = vm.detail ?: return
    val startInstall = { if (!UnknownSources.allowed(context)) needsSetup() else vm.install() }

    LaunchedEffect(d.id) {
        if (autoInstall && !vm.autoInstallHandled) {
            vm.autoInstallHandled = true
            if (vm.state == InstallState.NotInstalled || vm.state == InstallState.UpdateAvailable) startInstall()
        }
    }
    val primaryFocus = remember { FocusRequester() }
    // The main button changes (Install -> Downloading -> Open); keep focus on it so it never jumps to the nav.
    LaunchedEffect(d.id, vm.state, vm.progress::class) { runCatching { primaryFocus.requestFocus() } }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(22.px)) {
        Hero(vm, d, primaryFocus, onBack, startInstall)
        Row(Modifier.fillMaxWidth().weight(1f).padding(bottom = 32.px), horizontalArrangement = Arrangement.spacedBy(18.px)) {
            Card { Screenshots(d) }
            Card { Working(vm, d) }
        }
    }
}

@Composable
private fun Hero(vm: AppVm, d: AppDetail, focus: FocusRequester, onBack: () -> Unit, onInstall: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 320.px).glass(RoundedCornerShape(28.px), FsColors.GlassHero, FsColors.HeroBorder)
            .padding(horizontal = 34.px, vertical = 28.px),
    ) {
        // Big tilted icon bleeding off the top-right corner (clipped by the card).
        Box(Modifier.align(Alignment.TopEnd).offset(x = (34 + 50).px, y = (-28 - 60).px).rotate(-10f)) {
            AppIcon(d.iconUrl, d.name, 400.px, radius = 100.px)
        }
        Column(Modifier.widthIn(max = 860.px), verticalArrangement = Arrangement.spacedBy(12.px)) {
            GlassSurface(onBack, shape = RoundedCornerShape(50), container = Color.Transparent, border = Color.Transparent) {
                Text(t(R.string.back_link), style = inter(14, color = FsColors.TextDim), modifier = Modifier.padding(horizontal = 8.px, vertical = 2.px))
            }
            val eyebrow = listOfNotNull(d.modifiedOf?.let { t(R.string.modified_version, it.name) }) + d.tags.take(2)
            if (eyebrow.isNotEmpty()) Text(eyebrow.joinToString(" · ").uppercase(Lang.locale), style = FsType.Eyebrow, maxLines = 1)
            // Long names step down in size so they fit on one line (the hero card is only as tall as it needs to be).
            val titlePx = when { d.name.length > 30 -> 40; d.name.length > 20 -> 48; else -> 60 }
            Text(d.name, style = grotesk(titlePx, tracking = -0.02f, lineHeight = 1f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 680.px))
            Text(
                listOf(d.description.trim().ifBlank { t(R.string.no_description) }, d.developerName.takeIf { it.isNotBlank() }?.let { t(R.string.by_developer, it) })
                    .filterNotNull().joinToString(" "),
                style = inter(16, color = FsColors.TextDim, lineHeight = 1.5f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 680.px),
            )
            Row(Modifier.padding(top = 8.px), horizontalArrangement = Arrangement.spacedBy(12.px), verticalAlignment = Alignment.CenterVertically) {
                InstallButtons(vm, d, focus, onInstall)
                FsButton("${t(if (vm.liked) R.string.liked else R.string.like)} · ${formatCount(d.likeCount)}", vm::toggleLike)
                // Share needs a code (every live app has one).
                var sharing by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
                d.shortCode?.let { code ->
                    FsButton(t(R.string.share), { sharing = true }, kind = ButtonKind.Ghost)
                    if (sharing) ShareDialog(code, d.name, onClose = { sharing = false })
                }
                if (vm.state == InstallState.NotInstalled) Box(Modifier.padding(start = 8.px)) { CodeText(d.shortCode) }
                // Inline: the hero card has a fixed height, so a line below would be clipped.
                (vm.progress as? Progress.Failed)?.let {
                    Text(it.message, style = inter(14, 600, FsColors.Accent), maxLines = 2, modifier = Modifier.padding(start = 8.px))
                }
            }
            if (vm.state == InstallState.SignedDifferently) {
                Text(t(R.string.other_source), style = inter(13, color = FsColors.TextFaint))
            }
        }
    }
}

@Composable
private fun InstallButtons(vm: AppVm, d: AppDetail, focus: FocusRequester, onInstall: () -> Unit) {
    val context = LocalContext.current
    val v = d.latest
    val main = Modifier.focusRequester(focus)
    val size = v?.fileSize?.let { " · ${formatSize(it)}" }.orEmpty()
    val open: @Composable (Modifier) -> Unit = { m ->
        Installed.launchIntent(context, d.packageName)?.let { intent ->
            FsButton(t(R.string.open), { context.startActivity(intent) }, m, kind = ButtonKind.Primary)
        }
    }
    when {
        v == null -> FsButton(t(R.string.not_available), {}, main, enabled = false)
        (v.minSdk ?: 0) > Build.VERSION.SDK_INT -> FsButton(t(R.string.needs_android, androidVersionName(v.minSdk!!)), {}, main, enabled = false)
        else -> when (val p = vm.progress) {
            is Progress.Downloading -> FsButton(t(R.string.downloading, (p.fraction * 100).toInt()), {}, main, kind = ButtonKind.Primary)
            Progress.Installing -> FsButton(t(R.string.verified_installing), {}, main, kind = ButtonKind.Primary)
            else -> when (vm.state) {
                InstallState.NotInstalled -> FsButton(t(R.string.install) + size, onInstall, main, kind = ButtonKind.Primary, padH = 32)
                InstallState.UpdateAvailable -> { FsButton(t(R.string.update) + size, onInstall, main, kind = ButtonKind.Primary, padH = 32); open(Modifier) }
                InstallState.UpToDate, InstallState.SignedDifferently -> open(main)
            }
        }
    }
    if (vm.progress !is Progress.Downloading && vm.progress !is Progress.Installing) UninstallButton(d.packageName, vm.state)
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Card(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.weight(1f).fillMaxHeight().glass(RoundedCornerShape(22.px)).padding(20.px),
        verticalArrangement = Arrangement.spacedBy(12.px), content = content,
    )
}

@Composable
private fun CardTitle(text: String) = Text(text, style = inter(16, 600))

/**
 * Every screenshot (the cover first) in a row the remote moves through; the row
 * scrolls by itself as focus moves. OK opens the full-screen viewer.
 */
@Composable
private fun ColumnScope.Screenshots(d: AppDetail) {
    val shots = remember(d.id) { galleryImages(d.coverUrl, d.previewUrls) }
    var focused by remember { mutableIntStateOf(0) }
    var viewing by rememberSaveable { mutableStateOf<Int?>(null) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        CardTitle(t(R.string.screenshots))
        if (shots.size > 1) Text(t(R.string.n_of_m, focused + 1, shots.size), style = inter(13, color = FsColors.TextFaint))
    }
    if (shots.isEmpty()) {
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(14.px)).background(Color(0xFF12151B)), contentAlignment = Alignment.Center) {
            Text(t(R.string.no_screenshots), style = inter(13, color = FsColors.TextFaint))
        }
        return
    }
    // Vertical padding leaves room for the focused picture to grow without being clipped.
    // Pictures take the card's height (16:9 from there), so they fit however wide the card is.
    LazyRow(
        Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.px),
        contentPadding = PaddingValues(vertical = 6.px, horizontal = 4.px),
    ) {
        itemsIndexed(shots) { i, url ->
            GlassSurface(
                { viewing = i },
                Modifier.fillParentMaxHeight().aspectRatio(16f / 9f, matchHeightConstraintsFirst = true)
                    .onFocusChanged { if (it.isFocused) focused = i },
                shape = RoundedCornerShape(14.px), container = Color(0xFF12151B), focusedScale = 1.03f,
            ) {
                AsyncImage(resolveStorageUrl(url, BuildConfig.SUPABASE_URL), null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.px)))
            }
        }
    }
    viewing?.let { ScreenshotViewer(shots, it, onClose = { viewing = null }) }
}

@Composable
private fun ColumnScope.Working(vm: AppVm, d: AppDetail) {
    val pct = d.workingPct
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        CardTitle(t(R.string.is_it_working))
        if (pct != null) Text(t(R.string.pct_working, pct.toInt()), style = inter(14, 700, workingColor(pct)))
        else Text(t(R.string.not_enough_reports), style = inter(13, color = FsColors.TextFaint))
    }
    SplitBar(pct, 6)
    val canReport = vm.state == InstallState.UpToDate || vm.state == InstallState.UpdateAvailable
    var noting by rememberSaveable { mutableStateOf(false) }
    val shown = vm.reports.take(if (canReport) 2 else 3)
    if (shown.isEmpty()) Text(t(R.string.no_reports), style = inter(14, color = FsColors.TextFaint))
    Column(verticalArrangement = Arrangement.spacedBy(10.px)) {
        shown.forEach { r ->
            val ok = r.kind == "working"
            Row(horizontalArrangement = Arrangement.spacedBy(10.px), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.px).clip(CircleShape).background(if (ok) FsColors.Working else FsColors.Broken))
                Text(
                    t(if (ok) R.string.works_on else R.string.broken_on, r.deviceModel ?: t(R.string.a_tv)), style = inter(14),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                Text(ageLabel(r.createdAt), style = inter(13, color = FsColors.TextFaint))
            }
            r.note?.let {
                Text(
                    "\u201C$it\u201D", style = inter(13, 400, FsColors.TextDim, lineHeight = 1.4f),
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 18.px),
                )
            }
        }
    }
    Spacer(Modifier.weight(1f))
    if (canReport) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.px), verticalAlignment = Alignment.CenterVertically) {
            val mine = vm.mine
            FsButton((if (mine?.kind == "working") "✓ " else "") + t(R.string.it_works), { vm.report(true) }, sizePx = 13, padH = 14)
            FsButton((if (mine?.kind == "broken") "✓ " else "") + t(R.string.its_broken), { vm.report(false) }, sizePx = 13, padH = 14)
            if (mine != null) FsButton(if (mine.note == null) t(R.string.add_note) else t(R.string.edit_note), { noting = true }, sizePx = 13, padH = 14)
            vm.reported?.let { Text(it, style = inter(12, color = FsColors.TextFaint)) }
        }
        val mine = vm.mine
        val v = d.latest
        if (noting && mine != null && v != null) {
            NoteDialog(d.name, v.id, mine.id, mine.note, onSaved = vm::noteSaved, onClose = { noting = false })
        }
    } else Text(t(R.string.install_to_report), style = inter(13, color = FsColors.TextFaint))
}
