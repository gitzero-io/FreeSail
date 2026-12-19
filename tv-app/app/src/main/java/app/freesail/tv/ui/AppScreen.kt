package app.freesail.tv.ui

import app.freesail.tv.util.t
import app.freesail.tv.util.Lang
import android.app.Application
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.FilterChip
import androidx.tv.material3.FilterChipDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import app.freesail.tv.BuildConfig
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.MyReport
import app.freesail.tv.data.Report
import app.freesail.tv.data.SourceInfo
import app.freesail.tv.data.Version
import app.freesail.tv.install.InstallState
import app.freesail.tv.install.Progress
import app.freesail.tv.install.Installed
import app.freesail.tv.install.PackageChanges
import app.freesail.tv.install.UnknownSources
import app.freesail.tv.install.UserException
import app.freesail.tv.install.installState
import app.freesail.tv.install.listingCert
import app.freesail.tv.util.Loader
import app.freesail.tv.util.Tone
import app.freesail.tv.util.TrustLine
import app.freesail.tv.util.ageLabel
import app.freesail.tv.util.ageOf
import app.freesail.tv.util.joinNames
import app.freesail.tv.util.permissionFacts
import app.freesail.tv.util.scanLine
import app.freesail.tv.util.signerLine
import app.freesail.tv.util.sourceLine
import app.freesail.tv.util.androidVersionName
import app.freesail.tv.util.formatCount
import app.freesail.tv.util.formatSize
import app.freesail.tv.util.galleryImages
import app.freesail.tv.util.resolveStorageUrl
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The app is gone (removed, hidden, or never existed): not worth a Try again. */
private class AppUnavailable : Exception()

class AppVm(app: Application) : AndroidViewModel(app) {
    private var appId: String? = null
    /** The page's data (roadmap PR 10): skeleton, error with Try again, refresh on resume. */
    val page = Loader(
        viewModelScope, { if (it is AppUnavailable) t(R.string.app_unavailable) else OFFLINE },
        cached = { appId?.let { Services.catalog.cachedApp(it) }?.also { refreshInstalled(it) } },
    ) {
        val id = appId!!
        val d = Services.catalog.app(id) ?: throw AppUnavailable()
        refreshInstalled(d)
        Services.installs.restoreFailure(d.packageName)
        // The rest fills in after the page shows (each has its own fallback).
        viewModelScope.launch {
            reports = runCatching { Services.catalog.recentReports(id) }.getOrDefault(reports)
            // Servers without app_source yet: the card falls back to the link's domain.
            source = runCatching { Services.catalog.appSource(id) }.getOrNull()
            liked = Services.account.isLiked(id) ?: liked
            mine = d.latest?.let { v -> runCatching { Services.account.myReport(v.id) }.getOrNull() }
        }
        d
    }
    val detail: AppDetail? get() = page.value
    var reports by mutableStateOf<List<Report>>(emptyList()); private set
    /** The tracked source (kind and domain), when FreeSail follows one. */
    var source by mutableStateOf<SourceInfo?>(null); private set
    var liked by mutableStateOf(false); private set
    var state by mutableStateOf<InstallState>(InstallState.NotInstalled); private set
    /** The download and install run in [Services.installs], so they carry on after Back; this page just shows them. */
    val progress: Progress get() = detail?.let { Services.installs.progress(it.packageName) } ?: Progress.Idle
    var reported by mutableStateOf<String?>(null); private set
    var mine by mutableStateOf<MyReport?>(null); private set
    var autoInstallHandled = false

    fun load(id: String) {
        if (appId == id) return
        appId = id
        page.load()
    }

    fun refreshInstalled(d: AppDetail? = detail) {
        val v = d?.latest ?: return
        state = installState(Services.installed.info(d.packageName), v.versionCode, d.certSha256)
    }

    fun install() {
        val d = detail ?: return
        val v = d.latest ?: return
        Services.installs.install(
            d.id, v.id, v.apkUrl, v.fileSha256, v.fileSize,
            d.packageName, v.versionCode, listingCert(d.certSha256, v.certSha256),
        )
    }

    /** Stops a download in progress; the page then reports "Download cancelled." */
    fun cancelDownload() {
        detail?.let { Services.installs.cancel(it.packageName) }
    }

    /** This page has shown the install failure. */
    fun failureShown() {
        detail?.let { Services.installs.acknowledgeFailure(it.packageName) }
    }

    fun toggleLike() {
        val d = detail ?: return
        viewModelScope.launch {
            runCatching { Services.account.setLiked(d.id, !liked) }.onSuccess {
                liked = !liked
                val change = if (liked) 1 else -1
                page.update { it.copy(likeCount = it.likeCount + change) }
            }.onFailure(::likeFailed)
        }
    }

    fun report(working: Boolean) {
        val d = detail ?: return
        val v = d.latest ?: return
        viewModelScope.launch {
            runCatching { Services.account.report(d.id, v.id, working) }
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
        viewModelScope.launch { reports = runCatching { Services.catalog.recentReports(d.id) }.getOrDefault(reports) }
    }
}

/** App page, M3 Expressive tonal layout. */
@Composable
fun AppScreen(appId: String, autoInstall: Boolean, onBack: () -> Unit, needsSetup: () -> Unit) {
    val vm: AppVm = viewModel(key = "app-$appId")
    LaunchedEffect(appId) { vm.load(appId) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshInstalled() }
    // The installed-app index was rebuilt (an app was installed, updated or removed).
    LaunchedEffect(Services.installed.index) { vm.refreshInstalled() }
    LaunchedEffect(vm.progress) { if (vm.progress is Progress.Failed) vm.failureShown() }

    Loaded(vm.page, { AppScreenLoadingSkeleton(onBack) }) { d -> AppPage(vm, d, autoInstall, onBack, needsSetup) }
}

@Composable
private fun AppPage(vm: AppVm, d: AppDetail, autoInstall: Boolean, onBack: () -> Unit, needsSetup: () -> Unit) {
    val context = LocalContext.current
    val startInstall = { if (!UnknownSources.allowed(context)) needsSetup() else vm.install() }

    LaunchedEffect(d.id) {
        if (autoInstall && !vm.autoInstallHandled) {
            vm.autoInstallHandled = true
            if (vm.state == InstallState.NotInstalled || vm.state == InstallState.UpdateAvailable) startInstall()
        }
    }
    val topBarHasFocus = LocalTopBarHasFocus.current
    val primaryFocus = remember { FocusRequester() }
    LaunchedEffect(d.id) {
        if (!topBarHasFocus.value) {
            withFrameNanos { }
            if (!topBarHasFocus.value) runCatching { primaryFocus.requestFocus() }
        }
    }

    Column(Modifier.fillMaxSize().topBarDownTarget(existing = primaryFocus), verticalArrangement = Arrangement.spacedBy(20.px)) {
        Hero(vm, d, primaryFocus, onBack, startInstall)
        Row(Modifier.fillMaxWidth().weight(1f).padding(bottom = FsSpacing.ScreenBottom), horizontalArrangement = Arrangement.spacedBy(18.px)) {
            Card(weight = 1.5f) { Screenshots(d) }
            Card(weight = 1f) { Working(vm, d) }
            Card(weight = 1f) { Trust(vm, d) }
        }
    }
}

@Composable
private fun AppScreenLoadingSkeleton(onBack: () -> Unit) {
    val topBarHasFocus = LocalTopBarHasFocus.current
    val loadingFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (!topBarHasFocus.value) runCatching { loadingFocus.requestFocus() }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(20.px)) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 324.px)
                .tonalCard(FsShapes.Hero, FsColors.SurfaceContainer)
                .padding(horizontal = 32.px, vertical = 20.px),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(FsSpacing.Md)) {
                TonalSurface(
                    onClick = onBack,
                    modifier = Modifier.focusRequester(loadingFocus).topBarDownTarget(existing = loadingFocus),
                    shape = FsShapes.Pill,
                    container = FsColors.SurfaceContainerHigh,
                    focusedContainer = FsColors.SurfaceContainerHighest,
                    focusedScale = 1.03f,
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.px, vertical = 7.px),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.px),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = FsColors.TextNav, modifier = Modifier.size(16.px))
                        Text(t(R.string.back_link), style = FsType.Button.copy(color = FsColors.TextNav))
                    }
                }
                FsSkeletonBox(Modifier.size(160.px, 16.px), FsShapes.Pill)
                FsSkeletonBox(Modifier.size(380.px, 52.px), FsShapes.Media)
                FsSkeletonBox(Modifier.size(460.px, 36.px), FsShapes.Media)
                FsContainedLoadingIndicator(size = 52.px)
                Row(horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
                    FsSkeletonBox(Modifier.size(150.px, 44.px), FsShapes.Button)
                    FsSkeletonBox(Modifier.size(110.px, 44.px), FsShapes.Button)
                    FsSkeletonBox(Modifier.size(110.px, 44.px), FsShapes.Button)
                }
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f).padding(bottom = FsSpacing.ScreenBottom), horizontalArrangement = Arrangement.spacedBy(18.px)) {
            FsSkeletonBox(Modifier.weight(1.5f).fillMaxHeight(), FsShapes.Card)
            FsSkeletonBox(Modifier.weight(1f).fillMaxHeight(), FsShapes.Card)
            FsSkeletonBox(Modifier.weight(1f).fillMaxHeight(), FsShapes.Card)
        }
    }
}

@Composable
private fun Hero(vm: AppVm, d: AppDetail, focus: FocusRequester, onBack: () -> Unit, onInstall: () -> Unit) {
    val descriptionText = d.description.trim().ifBlank { t(R.string.no_description) }
    val developerName = d.developerName.trim()
    var descriptionOverflows by remember(d.id, descriptionText) { mutableStateOf(false) }
    var readingMore by rememberSaveable(d.id) { mutableStateOf(false) }
    val readMoreFocus = remember { FocusRequester() }
    RestoreFocusOnClose(readingMore, readMoreFocus)

    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 324.px)
            .tonalCard(FsShapes.Hero, FsColors.SurfaceContainer)
            .padding(horizontal = 32.px, vertical = 20.px),
        horizontalArrangement = Arrangement.spacedBy(28.px),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FsSpacing.Xs)) {
            TonalSurface(
                onClick = onBack,
                shape = FsShapes.Pill,
                container = FsColors.SurfaceContainerHigh,
                focusedContainer = FsColors.SurfaceContainerHighest,
                focusedScale = 1.03f,
            ) {
                Row(
                    Modifier.padding(horizontal = 14.px, vertical = 7.px),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.px),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = FsColors.TextNav, modifier = Modifier.size(16.px))
                    Text(t(R.string.back_link), style = FsType.Button.copy(color = FsColors.TextNav))
                }
            }
            val modifiedLabel = d.modifiedOf?.let { t(R.string.modified_version, it.name) }
            val tagLabels = d.tags.take(2).map { raw ->
                raw.trim().lowercase(Lang.locale).replaceFirstChar { ch -> ch.titlecase(Lang.locale) }
            }.filter { it.isNotEmpty() }
            if (modifiedLabel != null || tagLabels.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(FsSpacing.Xs),
                    verticalArrangement = Arrangement.spacedBy(FsSpacing.Xs),
                ) {
                    modifiedLabel?.let { label ->
                        FsStatusBadge(
                            text = label,
                            containerColor = FsColors.PrimaryContainer,
                            contentColor = FsColors.OnPrimaryContainer,
                        )
                    }
                    tagLabels.forEach { label ->
                        FsStatusBadge(
                            text = label,
                            containerColor = FsColors.SurfaceContainerHigh,
                            contentColor = FsColors.TextNav,
                        )
                    }
                }
            }
            val titlePx = when {
                d.name.length > 30 -> 36
                d.name.length > 20 -> 44
                else -> 52
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.px)) {
                Text(
                    d.name,
                    style = grotesk(titlePx, tracking = -0.02f, lineHeight = 1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 760.px),
                )
                if (developerName.isNotEmpty()) {
                    Text(
                        t(R.string.by_developer, developerName),
                        style = FsType.Small.copy(fontWeight = FontWeight(500), color = FsColors.TextNav),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 760.px),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.px)) {
                Text(
                    descriptionText,
                    style = FsType.Body,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { result -> descriptionOverflows = result.hasVisualOverflow },
                    modifier = Modifier.widthIn(max = 760.px),
                )
                if (descriptionOverflows) {
                    TonalSurface(
                        onClick = { readingMore = true },
                        modifier = Modifier.focusRequester(readMoreFocus),
                        shape = FsShapes.Pill,
                        container = FsColors.SurfaceContainerHigh,
                        focusedContainer = FsColors.SurfaceContainerHighest,
                        focusedScale = 1.03f,
                    ) {
                        Row(
                            Modifier.padding(horizontal = 12.px, vertical = 5.px),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.px),
                        ) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(14.px))
                            Text(t(R.string.read_more), style = FsType.Small.copy(fontWeight = FontWeight(600), color = FsColors.TextNav))
                        }
                    }
                }
            }
            Row(
                Modifier.padding(top = FsSpacing.Xs),
                horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val installSlotKey = remember(vm.state, vm.progress::class, d.latest?.id) {
                    Triple(vm.state, vm.progress::class, d.latest?.id)
                }
                Row(
                    Modifier.focusSlot(stateKey = installSlotKey, target = focus),
                    horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    InstallButtons(vm, d, focus, onInstall)
                }
                FsButton(
                    text = "${t(if (vm.liked) R.string.liked else R.string.like)} · ${formatCount(d.likeCount)}",
                    onClick = vm::toggleLike,
                    selected = vm.liked,
                    icon = if (vm.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                )
                var sharing by rememberSaveable(d.id) { mutableStateOf(false) }
                val shareFocus = remember { FocusRequester() }
                RestoreFocusOnClose(sharing, shareFocus)
                d.shortCode?.let { code ->
                    FsButton(t(R.string.share), { sharing = true }, Modifier.focusRequester(shareFocus), kind = ButtonKind.Ghost, icon = Icons.Rounded.Share)
                    if (sharing) ShareDialog(code, d.name, onClose = { sharing = false })
                }
                if (vm.state == InstallState.NotInstalled) Box(Modifier.padding(start = FsSpacing.Xs)) { CodeText(d.shortCode) }
            }
            // Under the buttons (the hero grows to fit): some messages, like a changed file's,
            // take two or three lines.
            (vm.progress as? Progress.Failed)?.let {
                Text(it.message, style = FsType.Small.copy(fontWeight = FontWeight(600), color = FsColors.Warning), maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 760.px))
            }
            val prog = vm.progress
            if (prog is Progress.Downloading || prog is Progress.Installing) {
                FsWavyBar(
                    modifier = Modifier.width(360.px).padding(top = 4.px),
                    progress = (prog as? Progress.Downloading)?.fraction,
                )
            }
            if (vm.state == InstallState.SignedDifferently) {
                Text(t(R.string.other_source), style = FsType.Small)
            }
        }
        Box(
            Modifier
                .tonalCard(RoundedCornerShape(52.px), FsColors.SurfaceContainerHigh)
                .padding(12.px),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(d.iconUrl, d.name, 196.px, radius = 44.px)
        }
    }
    if (readingMore) {
        DescriptionDialog(
            appName = d.name,
            iconUrl = d.iconUrl,
            developerName = developerName,
            description = descriptionText,
            onClose = { readingMore = false },
        )
    }
}

@Composable
private fun DescriptionDialog(
    appName: String,
    iconUrl: String?,
    developerName: String,
    description: String,
    onClose: () -> Unit,
) {
    val close = remember { FocusRequester() }
    FsDialogShell(onDismissRequest = onClose) {
        Box(
            Modifier
                .tonalCard(RoundedCornerShape(40.px), FsColors.SurfaceContainerHigh)
                .padding(10.px),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(iconUrl, appName, 140.px, radius = 32.px)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.px)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.px)) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(18.px))
                Text(t(R.string.details), style = FsType.Eyebrow)
            }
            Text(appName, style = grotesk(36, 700, tracking = -0.02f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (developerName.isNotEmpty()) {
                Text(t(R.string.by_developer, developerName), style = FsType.Button.copy(color = FsColors.TextNav))
            }
            val scroll = rememberScrollState()
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            var bodyFocused by remember { mutableStateOf(false) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.px)
                    .then(
                        if (scroll.maxValue > 0) {
                            Modifier
                                .clip(FsShapes.Small)
                                .border(FocusBorder, if (bodyFocused) FsColors.Accent else Color.Transparent, FsShapes.Small)
                                .onFocusChanged { bodyFocused = it.isFocused }
                                .focusable()
                                .onPreviewKeyEvent { e ->
                                    if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when (e.key) {
                                        androidx.compose.ui.input.key.Key.DirectionDown -> {
                                            if (scroll.canScrollForward) {
                                                scope.launch { scroll.animateScrollBy(140f) }
                                                true
                                            } else false
                                        }
                                        androidx.compose.ui.input.key.Key.DirectionUp -> {
                                            if (scroll.canScrollBackward) {
                                                scope.launch { scroll.animateScrollBy(-140f) }
                                                true
                                            } else false
                                        }
                                        else -> false
                                    }
                                }
                                .padding(horizontal = 8.px, vertical = 4.px)
                        } else Modifier,
                    )
                    .verticalScroll(scroll),
            ) {
                Text(description, style = FsType.Body)
            }
            FsButton(t(R.string.close), onClose, Modifier.padding(top = 6.px).focusRequester(close), icon = Icons.Rounded.Close)
        }
    }
    LaunchedEffect(Unit) { delay(50); runCatching { close.requestFocus() } }
}

@Composable
private fun RestoreFocusOnClose(open: Boolean, target: FocusRequester) {
    var wasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(open) {
        if (wasOpen && !open) {
            delay(50)
            runCatching { target.requestFocus() }
        }
        wasOpen = open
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
            FsButton(t(R.string.open), { context.startActivity(intent) }, m, kind = ButtonKind.Primary, icon = Icons.AutoMirrored.Rounded.OpenInNew)
        }
    }
    when {
        v == null -> FsButton(t(R.string.not_available), {}, main, enabled = false, icon = Icons.Rounded.Block)
        (v.minSdk ?: 0) > Build.VERSION.SDK_INT -> FsButton(t(R.string.needs_android, androidVersionName(v.minSdk!!)), {}, main, enabled = false, icon = Icons.Rounded.Block)
        else -> when (val p = vm.progress) {
            is Progress.Downloading -> {
                val frac = p.fraction
                FsButton(
                    text = if (frac == null) t(R.string.downloading_unknown) else t(R.string.downloading, (frac * 100).toInt()),
                    onClick = {},
                    modifier = main,
                    kind = ButtonKind.Primary,
                    icon = Icons.Rounded.HourglassTop,
                )
                FsButton(t(R.string.cancel), vm::cancelDownload, kind = ButtonKind.Ghost, icon = Icons.Rounded.Close)
            }
            Progress.Installing -> FsButton(t(R.string.verified_installing), {}, main, kind = ButtonKind.Primary, icon = Icons.Rounded.Verified)
            else -> when (vm.state) {
                InstallState.NotInstalled -> FsButton(t(R.string.install) + size, onInstall, main, kind = ButtonKind.Primary, icon = Icons.Rounded.Download, padH = 26)
                InstallState.UpdateAvailable -> { FsButton(t(R.string.update) + size, onInstall, main, kind = ButtonKind.Primary, icon = Icons.Rounded.SystemUpdate, padH = 26); open(Modifier) }
                InstallState.UpToDate, InstallState.SignedDifferently -> open(main)
            }
        }
    }
    if (vm.progress !is Progress.Downloading && vm.progress !is Progress.Installing) UninstallButton(d.packageName, vm.state)
}

@Composable
private fun RowScope.Card(weight: Float = 1f, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.weight(weight).fillMaxHeight().tonalCard(FsShapes.Card, FsColors.SurfaceContainerLow).padding(20.px),
        verticalArrangement = Arrangement.spacedBy(FsSpacing.Sm),
        content = content,
    )
}

@Composable
private fun CardTitle(text: String, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.px)) {
        Icon(icon, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(18.px))
        Text(text, style = FsType.CardTitle)
    }
}

@Composable
private fun ColumnScope.Screenshots(d: AppDetail) {
    val shots = remember(d.id) { galleryImages(d.coverUrl, d.previewUrls) }
    var focused by remember { mutableIntStateOf(0) }
    var viewing by rememberSaveable(d.id) { mutableStateOf<Int?>(null) }
    val rowFocus = remember { FocusRequester() }
    RestoreFocusOnClose(viewing != null, rowFocus)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        CardTitle(t(R.string.screenshots), Icons.Rounded.PhotoLibrary)
        if (shots.size > 1) Text(t(R.string.n_of_m, focused + 1, shots.size), style = FsType.Small)
    }
    if (shots.isEmpty()) {
        Box(Modifier.fillMaxWidth().weight(1f).clip(FsShapes.Media).background(FsColors.SurfaceContainerLowest), contentAlignment = Alignment.Center) {
            Text(t(R.string.no_screenshots), style = FsType.Small)
        }
        return
    }
    LazyRow(
        Modifier.fillMaxWidth().weight(1f).focusRequester(rowFocus).focusRestorer(),
        horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm),
        contentPadding = PaddingValues(vertical = 4.px, horizontal = 6.px),
    ) {
        itemsIndexed(shots) { i, url ->
            TonalSurface(
                onClick = { viewing = i },
                modifier = Modifier
                    .fillParentMaxHeight()
                    .aspectRatio(16f / 9f, matchHeightConstraintsFirst = true)
                    .onFocusChanged { if (it.isFocused) focused = i },
                shape = FsShapes.Media,
                container = FsColors.SurfaceContainerLowest,
                focusedContainer = FsColors.SurfaceContainerLowest,
                focusedScale = 1.03f,
            ) {
                AsyncImage(
                    resolveStorageUrl(url, BuildConfig.SUPABASE_URL),
                    null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(FsShapes.Media),
                )
            }
        }
    }
    viewing?.let { ScreenshotViewer(shots, it, onClose = { viewing = null }) }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ColumnScope.Working(vm: AppVm, d: AppDetail) {
    val pct = d.workingPct
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        CardTitle(t(R.string.is_it_working), Icons.Rounded.CheckCircle)
        if (pct != null) Text(t(R.string.pct_working, pct.toInt()), style = FsType.Small.copy(fontWeight = FontWeight(700), color = workingColor(pct)))
        else Text(t(R.string.not_enough_reports), style = FsType.Small)
    }
    SplitBar(pct, 6)
    val canReport = vm.state == InstallState.UpToDate || vm.state == InstallState.UpdateAvailable
    var noting by rememberSaveable { mutableStateOf(false) }
    val shown = vm.reports.take(if (canReport) 2 else 3)
    if (shown.isEmpty()) Text(t(R.string.no_reports), style = FsType.Small)
    Column(verticalArrangement = Arrangement.spacedBy(10.px)) {
        shown.forEach { r ->
            val ok = r.kind == "working"
            Row(horizontalArrangement = Arrangement.spacedBy(8.px), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = if (ok) FsColors.Working else FsColors.Broken,
                    modifier = Modifier.size(16.px),
                )
                Text(
                    t(if (ok) R.string.works_on else R.string.broken_on, r.deviceModel ?: t(R.string.a_tv)),
                    style = FsType.Small.copy(color = FsColors.Text),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(ageLabel(r.createdAt), style = FsType.Small)
            }
            r.note?.let {
                Text(
                    "\u201C$it\u201D",
                    style = FsType.Small.copy(color = FsColors.TextDim),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 24.px),
                )
            }
        }
    }
    Spacer(Modifier.weight(1f))
    if (canReport) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(FsSpacing.Xs),
            verticalArrangement = Arrangement.spacedBy(FsSpacing.Xs),
        ) {
            val mine = vm.mine
            ReportFilterChip(
                text = t(R.string.it_works),
                selected = mine?.kind == "working",
                accent = FsColors.Working,
                containerTint = FsColors.WorkingContainer,
                icon = Icons.Rounded.ThumbUp,
                onClick = { vm.report(true) },
            )
            ReportFilterChip(
                text = t(R.string.its_broken),
                selected = mine?.kind == "broken",
                accent = FsColors.Broken,
                containerTint = FsColors.BrokenContainer,
                icon = Icons.Rounded.ThumbDown,
                onClick = { vm.report(false) },
            )
            if (mine != null) {
                FsButton(
                    text = if (mine.note == null) t(R.string.add_note) else t(R.string.edit_note),
                    onClick = { noting = true },
                    icon = Icons.Rounded.EditNote,
                    compact = true,
                    padH = 14,
                )
            }
            vm.reported?.let { Text(it, style = FsType.Small.copy(color = FsColors.Warning)) }
        }
        val mine = vm.mine
        val v = d.latest
        if (noting && mine != null && v != null) {
            NoteDialog(d.name, v.id, mine.id, mine.note, onSaved = vm::noteSaved, onClose = { noting = false })
        }
    } else Text(t(R.string.install_to_report), style = FsType.Small)
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ReportFilterChip(
    text: String,
    selected: Boolean,
    accent: Color,
    containerTint: Color,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(15.px)) },
        shape = FilterChipDefaults.shape(FsShapes.Pill),
        colors = FilterChipDefaults.colors(
            containerColor = FsColors.SurfaceContainerHigh,
            contentColor = FsColors.TextNav,
            focusedContainerColor = FsColors.SurfaceContainerHighest,
            focusedContentColor = FsColors.Text,
            selectedContainerColor = containerTint,
            selectedContentColor = accent,
            focusedSelectedContainerColor = accent,
            focusedSelectedContentColor = FsColors.OnAccent,
        ),
        border = FilterChipDefaults.border(
            border = Border.None,
            selectedBorder = Border.None,
            focusedBorder = Border(BorderStroke(FocusBorder, FsColors.Accent), shape = FsShapes.Pill),
            focusedSelectedBorder = Border(BorderStroke(FocusBorder, FsColors.FocusRingOnAccent), shape = FsShapes.Pill),
        ),
        scale = FilterChipDefaults.scale(focusedScale = 1.04f),
    ) {
        Text(text, style = FsType.Button.copy(fontWeight = FontWeight(if (selected) 700 else 600), color = Color.Unspecified))
    }
}

/**
 * Trust check (docs/designs/3-app-page.html, roadmap PR 8): the scan and the
 * signer, what the app can access, where the file comes from, and the version.
 */
@Composable
private fun ColumnScope.Trust(vm: AppVm, d: AppDetail) {
    CardTitle(t(R.string.trust_check), Icons.Rounded.Security)
    val v = d.latest
    if (v == null) {
        Text(t(R.string.trust_scan_none), style = FsType.Small)
        return
    }
    val scan = scanLine(v.scanStatus)
    val signer = signerLine(vm.state, d.certSha256)
    val scanColor = toneColor(scan.tone)
    val scanIcon = toneIcon(scan.tone)
    val source = sourceLine(vm.source, d.sourceType, v.apkUrl)
    val version = versionFooter(v)
    val permFacts = remember(v.permissions) { permissionFacts(v.permissions) }

    var omittedLines by remember(d.id, v.id) { mutableIntStateOf(0) }
    var scanOverflow by remember(d.id, v.id) { mutableStateOf(false) }
    var permOverflow by remember(d.id, v.id) { mutableStateOf(false) }
    var sourceOverflow by remember(d.id, v.id) { mutableStateOf(false) }
    var viewingDetails by rememberSaveable(d.id) { mutableStateOf(false) }
    val detailsFocus = remember { FocusRequester() }
    RestoreFocusOnClose(viewingDetails, detailsFocus)

    // The middle lines fill the card and give way first, whole lines only (see FitColumn),
    // so the overflow trigger and version line always stay visible at the bottom.
    FitColumn(
        modifier = Modifier.weight(1f),
        gap = 8.px,
        onOverflowChanged = { omitted -> if (omittedLines != omitted) omittedLines = omitted },
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.px),
            verticalAlignment = Alignment.Top,
        ) {
            if (scanIcon != null) {
                Icon(
                    scanIcon,
                    contentDescription = null,
                    tint = scanColor,
                    modifier = Modifier.padding(top = 2.px).size(15.px),
                )
            }
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = scanColor, fontWeight = FontWeight.Bold)) { append(scan.str()) }
                    withStyle(SpanStyle(color = if (signer.tone == Tone.Warn) FsColors.TrustWarn else FsColors.TextFaint)) { append(" · " + signer.str()) }
                },
                style = FsType.Small.copy(color = FsColors.Text),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { scanOverflow = it.hasVisualOverflow },
            )
        }
        Text(
            permissionText(v.permissions),
            style = FsType.Small.copy(color = FsColors.TextNav),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { permOverflow = it.hasVisualOverflow },
        )
        Text(
            source.str(),
            style = FsType.Small.copy(color = FsColors.TextDim),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { sourceOverflow = it.hasVisualOverflow },
        )
    }
    val showDetailsTrigger = omittedLines > 0 || scanOverflow || permOverflow || sourceOverflow || permFacts.sensitive.size > 3
    if (showDetailsTrigger) {
        val triggerLabel = if (omittedLines > 0) t(R.string.trust_more_details, omittedLines) else t(R.string.details)
        TonalSurface(
            onClick = { viewingDetails = true },
            modifier = Modifier.focusRequester(detailsFocus),
            shape = FsShapes.Pill,
            container = FsColors.SurfaceContainerHigh,
            focusedContainer = FsColors.SurfaceContainerHighest,
            focusedScale = 1.03f,
        ) {
            Row(
                Modifier.padding(horizontal = 12.px, vertical = 5.px),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.px),
            ) {
                Icon(Icons.Rounded.Security, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(14.px))
                Text(triggerLabel, style = FsType.Small.copy(fontWeight = FontWeight(600), color = FsColors.TextNav), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    Text(version, style = FsType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)

    if (viewingDetails) {
        TrustDetailsDialog(
            appName = d.name,
            scan = scan,
            signer = signer,
            permissions = fullPermissionText(v.permissions),
            source = source.str(),
            version = version,
            onClose = { viewingDetails = false },
        )
    }
}

@Composable
private fun TrustDetailsDialog(
    appName: String,
    scan: TrustLine,
    signer: TrustLine,
    permissions: String,
    source: String,
    version: String,
    onClose: () -> Unit,
) {
    val close = remember { FocusRequester() }
    FsDialogShell(onDismissRequest = onClose) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.px)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.px)) {
                Icon(Icons.Rounded.Security, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(18.px))
                Text(t(R.string.trust_check), style = FsType.Eyebrow)
            }
            Text(appName, style = grotesk(36, 700, tracking = -0.02f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            val scroll = rememberScrollState()
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            var bodyFocused by remember { mutableStateOf(false) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.px)
                    .then(
                        if (scroll.maxValue > 0) {
                            Modifier
                                .clip(FsShapes.Small)
                                .border(FocusBorder, if (bodyFocused) FsColors.Accent else Color.Transparent, FsShapes.Small)
                                .onFocusChanged { bodyFocused = it.isFocused }
                                .focusable()
                                .onPreviewKeyEvent { e ->
                                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when (e.key) {
                                        Key.DirectionDown -> if (scroll.canScrollForward) {
                                            scope.launch { scroll.animateScrollBy(140f) }; true
                                        } else false
                                        Key.DirectionUp -> if (scroll.canScrollBackward) {
                                            scope.launch { scroll.animateScrollBy(-140f) }; true
                                        } else false
                                        else -> false
                                    }
                                }
                                .padding(horizontal = 8.px, vertical = 4.px)
                        } else Modifier,
                    )
                    .verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(12.px),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.px),
                    verticalAlignment = Alignment.Top,
                ) {
                    toneIcon(scan.tone)?.let { scanIcon ->
                        Icon(
                            scanIcon,
                            contentDescription = null,
                            tint = toneColor(scan.tone),
                            modifier = Modifier.padding(top = 2.px).size(18.px),
                        )
                    }
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = toneColor(scan.tone), fontWeight = FontWeight.Bold)) { append(scan.str()) }
                            withStyle(SpanStyle(color = if (signer.tone == Tone.Warn) FsColors.TrustWarn else FsColors.TextNav)) { append(" · " + signer.str()) }
                        },
                        style = inter(16, lineHeight = 1.45f),
                    )
                }
                Text(permissions, style = FsType.Small.copy(color = FsColors.TextNav))
                Text(source, style = FsType.Small.copy(color = FsColors.TextDim))
                if (version.isNotBlank()) {
                    Text(version, style = FsType.Small)
                }
            }
            FsButton(t(R.string.close), onClose, Modifier.padding(top = 6.px).focusRequester(close), icon = Icons.Rounded.Close)
        }
    }
    LaunchedEffect(Unit) { delay(50); runCatching { close.requestFocus() } }
}

/** Number of leading items that fit whole inside [maxHeight] with [gap] between items. */
internal fun fitColumnVisibleCount(itemHeights: List<Int>, maxHeight: Int, gap: Int): Int {
    var bottom = 0
    var count = 0
    for (height in itemHeights) {
        val top = if (count == 0) 0 else bottom + gap
        if (top + height > maxHeight) break
        count++
        bottom = top + height
    }
    return count
}

/**
 * A column that shows its children in order while they fit whole, and reports how
 * many trailing children were omitted (no line cut in half when a long language or
 * an error message above leaves less room).
 */
@Composable
private fun FitColumn(
    modifier: Modifier,
    gap: androidx.compose.ui.unit.Dp,
    onOverflowChanged: (Int) -> Unit = {},
    content: @Composable () -> Unit,
) =
    androidx.compose.ui.layout.Layout(content, modifier) { measurables, c ->
        val gapPx = gap.roundToPx()
        val loose = c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)
        val measured = measurables.map { it.measure(loose) }
        val visibleCount = fitColumnVisibleCount(measured.map { it.height }, c.maxHeight, gapPx)
        onOverflowChanged(measured.size - visibleCount)
        val placed = mutableListOf<Pair<androidx.compose.ui.layout.Placeable, Int>>()
        var bottom = 0
        for (i in 0 until visibleCount) {
            val p = measured[i]
            val top = if (placed.isEmpty()) 0 else bottom + gapPx
            placed += p to top
            bottom = top + p.height
        }
        layout(c.maxWidth, if (c.hasBoundedHeight) c.maxHeight else bottom) { placed.forEach { (p, top) -> p.placeRelative(0, top) } }
    }

private fun TrustLine.str(): String = t(text, *args.toTypedArray())

// Dedicated trust palette (SPEC §7), keeping report Working/Broken strictly isolated.
internal fun toneColor(tone: Tone) = when (tone) {
    Tone.Good -> FsColors.TrustClean
    Tone.Warn -> FsColors.TrustWarn
    Tone.Bad -> FsColors.TrustFlagged
    Tone.Neutral -> FsColors.TextDim
}

internal fun toneIcon(tone: Tone): ImageVector? = when (tone) {
    Tone.Good -> Icons.Rounded.VerifiedUser
    Tone.Warn -> Icons.Rounded.WarningAmber
    Tone.Bad -> Icons.Rounded.GppBad
    Tone.Neutral -> null
}

/**
 * "Uses the internet. No access to your files, microphone, camera or location.", or, when the
 * app has sensitive access, just that: "Can access the microphone and your contacts." (three
 * names, or two and "and 2 more", so it fits the card in every language).
 */
private fun permissionText(raw: List<String>): String {
    val f = permissionFacts(raw)
    if (f.sensitive.isEmpty()) return (if (f.internet) t(R.string.perm_internet) + " " else "") + t(R.string.perm_no_sensitive)
    val names = joinNames(f.sensitive.map { t(it) }, { a, b -> t(R.string.list_and, a, b) }, { a, n -> t(R.string.list_more, a, n) }, max = 2)
    return t(R.string.perm_can_access, names)
}

/** Full permission summary for the Trust details dialog (lists every sensitive permission). */
private fun fullPermissionText(raw: List<String>): String {
    val f = permissionFacts(raw)
    if (f.sensitive.isEmpty()) return (if (f.internet) t(R.string.perm_internet) + " " else "") + t(R.string.perm_no_sensitive)
    val names = joinNames(
        f.sensitive.map { t(it) },
        { a, b -> t(R.string.list_and, a, b) },
        { a, n -> t(R.string.list_more, a, n) },
        max = f.sensitive.size,
    )
    return (if (f.internet) t(R.string.perm_internet) + " " else "") + t(R.string.perm_can_access, names)
}

/** "v29.4 · Android 5.0+ · updated 3d ago". */
private fun versionFooter(v: Version): String = listOfNotNull(
    v.versionName?.trim()?.takeIf { it.isNotEmpty() }?.let { if (it.startsWith("v", ignoreCase = true)) it else "v$it" },
    v.minSdk?.let { t(R.string.trust_min_android, androidVersionName(it)) },
    v.createdAt?.let { iso ->
        ageOf(iso)?.let { a -> if (a.unit == R.string.age_now) t(R.string.trust_updated_now) else t(R.string.trust_updated, t(a.unit, a.n)) }
    },
).joinToString(" · ")
