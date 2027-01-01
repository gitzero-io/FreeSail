package app.freesail.tv.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.NewReleases
import app.freesail.tv.util.ageLabel
import app.freesail.tv.util.githubProject
import app.freesail.tv.util.ReleaseNotes
import androidx.tv.material3.LocalTextStyle
import app.freesail.tv.data.AppReportReason
import app.freesail.tv.data.PosterBadge
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.BoxWithConstraints
import app.freesail.tv.util.categoryLabel
import app.freesail.tv.util.t
import app.freesail.tv.util.Lang
import android.app.Application
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.zIndex
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.rounded.Check
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.HowToReg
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
import androidx.compose.ui.platform.testTag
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
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import app.freesail.tv.BuildConfig
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.Bottle
import app.freesail.tv.data.AppEvent
import app.freesail.tv.data.SourceInfo
import app.freesail.tv.data.Version
import app.freesail.tv.install.InstallFile
import app.freesail.tv.install.InstallState
import app.freesail.tv.install.bestFile
import app.freesail.tv.install.catalogVersionCode
import app.freesail.tv.install.filesOf
import app.freesail.tv.install.runsOn
import app.freesail.tv.install.Progress
import app.freesail.tv.install.Installed
import app.freesail.tv.install.InstalledInfo
import app.freesail.tv.install.PackageChanges
import app.freesail.tv.install.UnknownSources
import app.freesail.tv.install.UserException
import app.freesail.tv.install.installState
import app.freesail.tv.install.listingCert
import app.freesail.tv.util.GoneException
import app.freesail.tv.util.Loader
import app.freesail.tv.util.Tone
import app.freesail.tv.util.TrustLine
import app.freesail.tv.util.ageOf
import app.freesail.tv.util.androidLine
import app.freesail.tv.util.installedLine
import app.freesail.tv.util.versionLabel
import app.freesail.tv.util.joinNames
import app.freesail.tv.util.permissionFacts
import app.freesail.tv.util.scanLine
import app.freesail.tv.util.signerLine
import app.freesail.tv.util.sourceLine
import app.freesail.tv.util.androidVersionName
import app.freesail.tv.util.formatCount
import app.freesail.tv.util.ratingAfter
import app.freesail.tv.util.formatSize
import app.freesail.tv.util.galleryImages
import app.freesail.tv.util.moreBy
import app.freesail.tv.util.placeInCategory
import app.freesail.tv.util.resolveStorageUrl
import coil3.compose.AsyncImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The processors this TV runs apps for, best first. */
private val TV_ABIS: List<String> by lazy { Build.SUPPORTED_ABIS.toList() }

class AppVm(app: Application) : AndroidViewModel(app) {
    private var appId: String? = null
    private var adult = false
    private var viewCounted = false
    /** The page's data (roadmap PR 10): skeleton, error with Try again, refresh on resume. */
    val page: Loader<AppDetail> = Loader(
        viewModelScope, { if (it is GoneException) t(R.string.app_unavailable) else OFFLINE },
        cached = { appId?.takeIf { !adult }?.let { Services.catalog.cachedApp(it) }?.also { refreshInstalled(it) } },
    ) {
        val id = appId!!
        val d = (if (adult) Services.catalog.adultApp(id) else Services.catalog.app(id)) ?: throw GoneException()
        refreshInstalled(d)
        if (!viewCounted && !adult) { viewCounted = true; Services.count(AppEvent.View, d.id, d.ownerId) }
        Services.installs.restoreFailure(d.packageName)
        // The rest fills in after the page shows (each has its own fallback).
        if (!adult) viewModelScope.launch {
            // Without the function, or an answer, the page just has no badge.
            badge = runCatching { Services.catalog.appBadge(id) }.getOrNull()
        }
        // Servers without app_downloads, or an answer: the row goes without the number.
        if (!adult) viewModelScope.launch { downloads = runCatching { Services.catalog.appDownloads(id) }.getOrNull() ?: downloads }
        // For the place in the category and the developer's other apps; without an answer both are left out.
        viewModelScope.launch { others = runCatching { if (adult) Services.catalog.adultApps() else Services.catalog.allApps() }.getOrDefault(others) }
        // The developer's note, for people who have the app. Servers without it: no note.
        if (!adult && onThisTv) viewModelScope.launch { bottle = runCatching { Services.api.bottles().firstOrNull { it.appId == id } }.getOrNull() }
        if (!adult) viewModelScope.launch {
            // Servers without app_source yet: the card falls back to the link's domain.
            source = runCatching { Services.catalog.appSource(id) }.getOrNull()
            liked = Services.account.isLiked(id) ?: liked
        }
        // Without an answer there is only the listed file, as before.
        if (!adult) versionsJob = viewModelScope.launch { versions = runCatching { Services.catalog.versions(id) }.getOrDefault(versions) }
        // Without notes, or without an answer, the page just goes without "What's new".
        viewModelScope.launch { notes = d.latest?.let { runCatching { Services.catalog.releaseNotes(it.apkUrl) }.getOrNull() } }
        if (!adult) reviews.load()
        d
    }
    /** Ratings and reviews; this TV's own rating moves the page's average at once. */
    val reviews: ReviewsModel = ReviewsModel(viewModelScope, { appId!! }, Services.catalog, Services.account) { old, new ->
        if (new != null) appId?.let(Services.ratePrompts::rated)
        page.update { d -> ratingAfter(d.ratingAvg, d.ratingCount, old, new).let { d.copy(ratingAvg = it.avg, ratingCount = it.count) } }
    }
    val detail: AppDetail? get() = page.value
    /** The tracked source (kind and domain), when FreeSail follows one. */
    var source by mutableStateOf<SourceInfo?>(null); private set
    /** What the developer wrote about this version. */
    var notes by mutableStateOf<ReleaseNotes?>(null); private set
    /** The live versions with their builds, newest first; empty until loaded, and for 18+ apps. */
    var versions by mutableStateOf<List<Version>>(emptyList()); private set
    private var versionsJob: Job? = null
    /** Whether the poster is signed in, or confirmed as the app's developer. */
    var badge by mutableStateOf<PosterBadge?>(null); private set
    var bottle by mutableStateOf<Bottle?>(null); private set
    var downloads by mutableStateOf<Int?>(null); private set
    /** The apps this one is compared with: all of them, or the 18+ ones. */
    var others by mutableStateOf<List<AppSummary>>(emptyList()); private set
    /** What gets focus once this page is left, kept while another app opened from here is on top. */
    var cameFrom: String? = null
    var liked by mutableStateOf(false); private set
    /** Just liked: the stars ask for a rating too (decision 0024). */
    var likedNow by mutableStateOf(false); private set
    var state by mutableStateOf<InstallState>(InstallState.NotInstalled); private set
    /** Installed here, from the same publisher: this TV may rate it. */
    val onThisTv: Boolean get() = state == InstallState.UpToDate || state == InstallState.UpdateAvailable
    /** This TV's copy, when it's installed. */
    var installed by mutableStateOf<InstalledInfo?>(null); private set
    /** The download and install run in [Services.installs], so they carry on after Back; this page just shows them. */
    val progress: Progress get() = detail?.let { Services.installs.progress(it.packageName) } ?: Progress.Idle
    var autoInstallHandled = false

    fun load(id: String, adult: Boolean = false) {
        if (appId == id) return
        appId = id
        this.adult = adult
        page.load()
    }

    fun refreshInstalled(d: AppDetail? = detail) {
        val v = d?.latest ?: return
        installed = Services.installed.info(d.packageName)
        state = installState(installed, v.versionCode, d.certSha256)
    }

    /** Installs [chosen], or the file that suits this TV. */
    fun install(chosen: InstallFile? = null) {
        val d = detail ?: return
        val v = d.latest ?: return
        val listed = bestFile(v, TV_ABIS, Build.VERSION.SDK_INT)
        val loading = versionsJob?.takeIf { it.isActive }
        if (chosen != null || loading == null || listed.runsOn(TV_ABIS, Build.VERSION.SDK_INT)) {
            start(d, chosen ?: best ?: listed)
        } else viewModelScope.launch { // the listed file can't run here: see first whether another build can
            loading.join()
            start(d, best ?: listed)
        }
    }

    private fun start(d: AppDetail, file: InstallFile) {
        Services.buildCodes.installing(d.packageName, file)
        Services.installs.install(
            d.id, file.versionId, file.url, file.sha256, file.size,
            d.packageName, file.versionCode, listingCert(d.certSha256, file.certSha256),
        )
    }

    /** What [install] takes when nobody chooses; null until the versions have loaded. */
    val best: InstallFile? get() = versions.firstOrNull { it.id == detail?.latest?.id }?.let { bestFile(it, TV_ABIS, Build.VERSION.SDK_INT) }

    /** Every file this TV can install, newest version first; of older versions only those with a clean scan. */
    val files: List<InstallFile> get() = versions.filter { it.id == detail?.latest?.id || it.scanStatus == "clean" }.flatMap(::filesOf).filter { it.runsOn(TV_ABIS, Build.VERSION.SDK_INT) }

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
                likedNow = liked
                val change = if (liked) 1 else -1
                page.update { it.copy(likeCount = it.likeCount + change) }
            }.onFailure(::likeFailed)
        }
    }

    suspend fun reportApp(reason: AppReportReason): Boolean {
        val id = appId ?: return false
        return try {
            Services.account.reportApp(id, reason)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }
}

/** App page, M3 Expressive tonal layout. */
@Composable
fun AppScreen(appId: String, autoInstall: Boolean, onBack: () -> Unit, needsSetup: () -> Unit, adult: Boolean = false, onOpenApp: (String) -> Unit = {}) {
    val vm: AppVm = pageViewModel("app-$appId")
    LaunchedEffect(appId) { vm.load(appId, adult) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshInstalled() }
    // The installed-app index was rebuilt (an app was installed, updated or removed).
    LaunchedEffect(Services.installed.index) { vm.refreshInstalled() }
    LaunchedEffect(vm.progress) { if (vm.progress is Progress.Failed) vm.failureShown() }

    val primaryFocus = remember { FocusRequester() }
    // The skeleton's Back button has focus while the page loads; it moves on to Install.
    Loaded(vm.page, { AppScreenLoadingSkeleton(onBack) }, contentFocus = primaryFocus, goneRecovery = { appGone(onBack) }) { d ->
        AppPage(vm, d, primaryFocus, autoInstall, onBack, needsSetup, onOpenApp)
    }
}

/** The app was removed or hidden: says so, and offers Back instead of Try again. */
internal fun appGone(onBack: () -> Unit) = RecoveryConfig(
    icon = Icons.Rounded.Block,
    title = t(R.string.app_unavailable),
    body = t(R.string.app_unavailable_body),
    primaryAction = RecoveryAction(t(R.string.back_link), onClick = onBack),
)

@Composable
private fun AppPage(vm: AppVm, d: AppDetail, primaryFocus: FocusRequester, autoInstall: Boolean, onBack: () -> Unit, needsSetup: () -> Unit, onOpenApp: (String) -> Unit) {
    val context = LocalContext.current
    val installFile: (InstallFile?) -> Unit = { if (!UnknownSources.allowed(context) && !Services.shizuku.ready) needsSetup() else vm.install(it) }
    val startInstall = { installFile(null) }

    LaunchedEffect(d.id) {
        if (autoInstall && !vm.autoInstallHandled) {
            vm.autoInstallHandled = true
            if (vm.state == InstallState.NotInstalled || vm.state == InstallState.UpdateAvailable) startInstall()
        }
    }
    val topBarHasFocus = LocalTopBarHasFocus.current
    // The one this page was shown with: while it fades out it gets an empty one (ReturnFocusScope).
    val current = LocalReturnFocus.current
    val returnFocus = remember { current }
    val more = remember(d.id, d.developerName, vm.others) { moreBy(d, vm.others) }
    // Once its card has focus again, Back from here leads to where this page was opened.
    LaunchedEffect(returnFocus.value) {
        if (returnFocus.value == null) vm.cameFrom?.let { returnFocus.value = it; vm.cameFrom = null }
    }
    LaunchedEffect(d.id) {
        // Back from another of the developer's apps, its card takes focus instead.
        if (more.none { MORE_KEY + it.id == returnFocus.value } && !topBarHasFocus.value) {
            withFrameNanos { }
            if (!topBarHasFocus.value) runCatching { primaryFocus.requestFocus() }
        }
    }

    val rateFocus = remember { FocusRequester() }
    val shots = remember(d.previewUrls) { galleryImages(null, d.previewUrls) }
    Pages(Modifier.topBarDownTarget(existing = primaryFocus), first = {
        Hero(vm, d, primaryFocus, onBack, startInstall, onReviews = { runCatching { rateFocus.requestFocus() } })
        Row(Modifier.fillMaxWidth().weight(1f).padding(bottom = FsSpacing.ScreenBottom), horizontalArrangement = Arrangement.spacedBy(18.px)) {
            Card(weight = 1.15f) {
                VersionCard(d, vm.state, vm.installed, vm.notes) {
                    val busy = vm.progress is Progress.Downloading || vm.progress == Progress.Installing
                    if (vm.files.size > 1 && !busy) VersionsButton(d, vm.files, vm.best, installFile)
                }
            }
            Card(weight = 1.3f) { TrustCard(d, vm.state, vm.source) }
        }
    }, rest = buildList {
        add { AboutPage(d, vm.notes, Modifier.fillMaxSize().padding(bottom = FsSpacing.ScreenBottom), glanceFacts(d, vm.downloads, placeInCategory(d, vm.others), vm.badge)) }
        if (shots.isNotEmpty()) add { ScreenshotsPage(shots, Modifier.fillMaxSize().padding(bottom = FsSpacing.ScreenBottom)) }
        // 18+ apps have no ratings, likes or sharing: those are public or tied to this TV's account.
        if (!d.isAdult) add {
            ReviewsSection(vm.reviews, d.name, d.ratingAvg, d.ratingCount, canReview = vm.onThisTv, rateFocus, Modifier.fillMaxSize().padding(bottom = FsSpacing.ScreenBottom))
        }
        // Last, so the pages above keep their place when it arrives.
        if (more.isNotEmpty()) add {
            MoreByPage(d.developerName.trim(), more, { id ->
                vm.cameFrom = returnFocus.value
                onOpenApp(id)
                returnFocus.value = MORE_KEY + id
            }, Modifier.fillMaxSize().padding(bottom = FsSpacing.ScreenBottom))
        }
    })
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

/** What the app is, above its name: a modified version of another app, and its first two tags. */
@Composable
internal fun HeroBadges(modified: String?, tags: List<String>, poster: PosterBadge? = null) {
    val labels = tags.take(2).map(::tagLabel).filter { it.isNotEmpty() }
    if (modified == null && labels.isEmpty() && poster == null) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(FsSpacing.Xs),
        verticalArrangement = Arrangement.spacedBy(FsSpacing.Xs),
    ) {
        if (modified != null) FsStatusBadge(modified, FsColors.PrimaryContainer, FsColors.OnPrimaryContainer)
        labels.forEach { FsStatusBadge(it, FsColors.SurfaceContainerHigh, FsColors.TextNav) }
        poster?.let { VerifiedBadge(it) }
    }
}

/** "Verified Developer" next to the developer's name, or "Posted by a verified user" after the tags (decision 0018). */
@Composable
internal fun VerifiedBadge(badge: PosterBadge) = when (badge) {
    PosterBadge.Developer -> FsStatusBadge(t(R.string.badge_developer), FsColors.PrimaryContainer, FsColors.OnPrimaryContainer, Modifier.testTag("badge-developer"), icon = Icons.Rounded.Verified)
    PosterBadge.User -> FsStatusBadge(t(R.string.badge_posted_by_user), FsColors.SurfaceContainerHigh, FsColors.TextNav, Modifier.testTag("badge-user"), icon = Icons.Rounded.HowToReg)
}

/** "screensaver" as "Screensaver". */
internal fun tagLabel(tag: String): String =
    tag.trim().lowercase(Lang.locale).replaceFirstChar { it.titlecase(Lang.locale) }

@Composable
private fun Hero(vm: AppVm, d: AppDetail, focus: FocusRequester, onBack: () -> Unit, onInstall: () -> Unit, onReviews: () -> Unit) {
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
            // One line, to leave the cards below more room.
            Row(horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm), verticalAlignment = Alignment.CenterVertically) {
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
                if (d.isAdult) FsStatusBadge("18+", FsColors.DestructiveContainer, FsColors.OnDestructiveContainer)
                if (isMaiden(d.listedAt, d.isAdult)) FsStatusBadge(t(R.string.maiden), FsColors.PrimaryContainer, FsColors.OnPrimaryContainer, Modifier.testTag("maiden"), icon = Icons.Rounded.NewReleases)
                HeroBadges(d.modifiedOf?.let { t(R.string.modified_version, it.name) }, d.tags, vm.badge?.takeIf { it == PosterBadge.User })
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
                Row(
                    Modifier.widthIn(max = 760.px),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm),
                ) {
                    // Installed: the stars themselves are under the buttons, so no "Rate it" that leads to others.
                    if (!d.isAdult && (d.ratingAvg != null || !vm.onThisTv)) RatingButton(d.ratingAvg, d.ratingCount, onReviews, firstAboard = canBeFirstAboard(d))
                    if (developerName.isNotEmpty()) {
                        Text(
                            t(R.string.by_developer, developerName),
                            style = FsType.Small.copy(fontWeight = FontWeight(500), color = FsColors.TextNav),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    // "Posted by a verified user" is up with the tags: here it could leave no room for the developer's name.
                    vm.badge?.takeIf { it == PosterBadge.Developer }?.let { VerifiedBadge(it) }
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
            }
            Text(
                descriptionText,
                style = FsType.Body,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { result -> descriptionOverflows = result.hasVisualOverflow },
                modifier = Modifier.widthIn(max = 760.px),
            )
            // On two lines when the language or an update's extra buttons need it.
            FlowRow(
                Modifier.padding(top = FsSpacing.Xs),
                horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(FsSpacing.Xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                InstallButtons(vm.state, vm.progress, d, focus, onInstall, vm::cancelDownload)
                if (!d.isAdult) FsButton(
                    text = "${t(if (vm.liked) R.string.liked else R.string.like)} · ${formatCount(d.likeCount)}",
                    onClick = vm::toggleLike,
                    selected = vm.liked,
                    icon = if (vm.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                )
                var sharing by rememberSaveable(d.id) { mutableStateOf(false) }
                val shareFocus = remember { FocusRequester() }
                var reporting by rememberSaveable { mutableStateOf(false) }
                val reportFocus = remember { FocusRequester() }
                RestoreFocusOnClose(reporting, reportFocus)
                RestoreFocusOnClose(sharing, shareFocus)
                d.shortCode?.takeIf { !d.isAdult }?.let { code ->
                    FsButton(t(R.string.share), { sharing = true }, Modifier.focusRequester(shareFocus), kind = ButtonKind.Ghost, icon = Icons.Rounded.Share)
                    if (sharing) ShareDialog(code, d.name, iconUrl = d.iconUrl, description = d.description, likeCount = d.likeCount, onClose = { sharing = false })
                }
                FsButton(t(R.string.report), { reporting = true }, Modifier.focusRequester(reportFocus).testTag("report-app"), kind = ButtonKind.Ghost, icon = Icons.Rounded.Flag)
                if (reporting) ReportAppDialog(d.name, vm::reportApp, onClose = { reporting = false })
                if (vm.state == InstallState.NotInstalled && !d.isAdult) Box(Modifier.padding(start = FsSpacing.Xs)) { CodeText(d.shortCode) }
                if (vm.onThisTv && !d.isAdult) HeroStars(vm.reviews, vm.likedNow)
            }
            // Under the buttons (the hero grows to fit): some messages, like a changed file's,
            // take two or three lines.
            (vm.progress as? Progress.Failed)?.let {
                Text(it.message, style = FsType.Small.copy(fontWeight = FontWeight(600), color = FsColors.Accent), maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 760.px))
            }
            if (vm.state == InstallState.SignedDifferently) {
                Text(t(R.string.other_source), style = FsType.Small)
            }
            vm.bottle?.takeIf { vm.onThisTv }?.let { b ->
                Row(Modifier.widthIn(max = 760.px).testTag("bottle"), horizontalArrangement = Arrangement.spacedBy(8.px)) {
                    Icon(Icons.Rounded.Mail, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.padding(top = 2.px).size(18.px))
                    Text("${t(R.string.bottle)}: “${b.body}”", style = FsType.Small.copy(color = FsColors.TextNav), maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        HeroArt(d)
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

/** What's wrong with an app, in one press. [report] says whether it went through. */
@Composable
internal fun ReportAppDialog(appName: String, report: suspend (AppReportReason) -> Boolean, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    // The first button is the same one before and after sending: focus is lost when its button is removed.
    val first = remember { FocusRequester() }
    var sending by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val send = { why: AppReportReason ->
        if (!sending) {
            sending = true
            failed = false
            scope.launch {
                if (report(why)) { runCatching { first.requestFocus() }; sent = true } else failed = true
                sending = false
            }
        }
    }
    FsDialogShell(onDismissRequest = onClose, width = 760.px) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.px)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.px)) {
                Icon(Icons.Rounded.Flag, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(18.px))
                Text(t(R.string.report), style = FsType.Eyebrow)
            }
            Text(appName, style = grotesk(36, 700, tracking = -0.02f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t(if (sent) R.string.report_sent else R.string.report_app_why), style = FsType.Body)
            if (failed) Text(t(R.string.save_failed), style = FsType.Label.copy(color = FsColors.Warning))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm), verticalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
                val reasons = AppReportReason.entries
                FsButton(
                    t(if (sent) R.string.done else reasons.first().label),
                    { if (sent) onClose() else send(reasons.first()) },
                    Modifier.focusRequester(first).testTag("report-first"),
                    icon = if (sent) Icons.Rounded.Check else null,
                )
                if (!sent) {
                    reasons.drop(1).forEach { why -> FsButton(t(why.label), { send(why) }, Modifier.testTag("report-${why.api}")) }
                    FsButton(t(R.string.close), onClose, kind = ButtonKind.Ghost, icon = Icons.Rounded.Close)
                }
            }
        }
    }
    LaunchedEffect(Unit) { delay(50); runCatching { first.requestFocus() } }
}

@Composable
internal fun DescriptionDialog(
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
            DialogBody {
                Text(description, style = FsType.Body)
            }
            FsButton(t(R.string.close), onClose, Modifier.padding(top = 6.px).focusRequester(close), icon = Icons.Rounded.Close)
        }
    }
    LaunchedEffect(Unit) { delay(50); runCatching { close.requestFocus() } }
}

@Composable
internal fun RestoreFocusOnClose(open: Boolean, target: FocusRequester) {
    var wasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(open) {
        if (wasOpen && !open) {
            delay(50)
            runCatching { target.requestFocus() }
        }
        wasOpen = open
    }
}

/** Install, the download's progress, Open: whichever fits. When one replaces another, focus stays on the main button. */
@Composable
internal fun InstallButtons(
    state: InstallState,
    progress: Progress,
    d: AppDetail,
    focus: FocusRequester,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
) = Row(
    Modifier.keepFocus(Triple(state, progress::class, d.latest?.id), focus),
    horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm),
    verticalAlignment = Alignment.CenterVertically,
) {
    val context = LocalContext.current
    val v = d.latest
    val main = Modifier.focusRequester(focus)
    val size = v?.fileSize?.let { " · ${formatSize(it)}" }.orEmpty()
    val open: @Composable (Modifier) -> Unit = { m ->
        Installed.launchIntent(context, d.packageName)?.let { intent ->
            FsButton(t(R.string.open), { context.startActivity(intent); if (!d.isAdult) Services.count(AppEvent.Open, d.id, d.ownerId) }, m, kind = ButtonKind.Primary, icon = Icons.AutoMirrored.Rounded.OpenInNew)
        }
    }
    when {
        v == null -> FsButton(t(R.string.not_available), {}, main, enabled = false, icon = Icons.Rounded.Block)
        (v.minSdk ?: 0) > Build.VERSION.SDK_INT -> FsButton(t(R.string.needs_android, androidVersionName(v.minSdk!!)), {}, main, enabled = false, icon = Icons.Rounded.Block)
        else -> when (val p = progress) {
            // One button for both steps, so the waves can ease flat as the download completes.
            is Progress.Downloading, Progress.Installing -> DownloadProgressButton(
                text = when {
                    p == Progress.Installing -> t(R.string.verified_installing)
                    (p as Progress.Downloading).fraction == null -> t(R.string.downloading_unknown)
                    else -> t(R.string.downloading, (p.fraction!! * 100).toInt())
                },
                fraction = if (p is Progress.Downloading) p.fraction else 1f,
                modifier = main,
                isActive = p is Progress.Downloading,
                onCancel = if (p is Progress.Downloading) onCancel else null,
            )
            else -> when (state) {
                InstallState.NotInstalled -> FsButton(t(R.string.install) + size, onInstall, main, kind = ButtonKind.Primary, icon = Icons.Rounded.Download, padH = 26)
                InstallState.UpdateAvailable -> { FsButton(t(R.string.update) + size, onInstall, main, kind = ButtonKind.Primary, icon = Icons.Rounded.SystemUpdate, padH = 26); open(Modifier) }
                InstallState.UpToDate, InstallState.SignedDifferently -> open(main)
            }
        }
    }
    if (progress !is Progress.Downloading && progress !is Progress.Installing) UninstallButton(d.packageName, state)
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
internal fun CardTitle(text: String, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.px)) {
        Icon(icon, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(18.px))
        Text(text, style = FsType.CardTitle)
    }
}

/** The app's cover with its icon over the corner, as on Home; pressing it shows every picture. Just the icon when there's no picture. */
@Composable
private fun HeroArt(d: AppDetail) {
    val pictures = remember(d.coverUrl, d.previewUrls) { galleryImages(d.coverUrl, d.previewUrls) }
    if (pictures.isEmpty()) {
        Box(
            Modifier.tonalCard(RoundedCornerShape(52.px), FsColors.SurfaceContainerHigh).padding(12.px),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(d.iconUrl, d.name, 196.px, radius = 44.px)
        }
        return
    }
    var viewing by rememberSaveable(d.id) { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    RestoreFocusOnClose(viewing, focus)
    // Room on the left and below for the icon, which hangs over the corner.
    Box(Modifier.padding(start = 24.px, bottom = 20.px)) {
        val label = t(R.string.screenshots)
        TonalSurface(
            onClick = { viewing = true },
            modifier = Modifier.size(340.px, 191.px).focusRequester(focus).semantics { contentDescription = label }.testTag("hero-art"),
            shape = FsShapes.Media,
            container = FsColors.SurfaceContainerLowest,
            focusedContainer = FsColors.SurfaceContainerLowest,
            focusedScale = 1.03f,
        ) {
            AsyncImage(
                resolveStorageUrl(pictures.first(), BuildConfig.SUPABASE_URL),
                null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(FsShapes.Media),
            )
            if (pictures.size > 1) {
                Row(
                    Modifier.align(Alignment.BottomEnd).padding(10.px).tonalCard(FsShapes.Pill, FsColors.SurfaceContainerHigh).padding(horizontal = 10.px, vertical = 4.px),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.px),
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = FsColors.TextNav, modifier = Modifier.size(14.px))
                    Text(pictures.size.toString(), style = FsType.Small.copy(fontWeight = FontWeight(600), color = FsColors.Text))
                }
            }
        }
        Box(
            // Above the picture, which grows when focused.
            Modifier.zIndex(1f).align(Alignment.BottomStart).offset(x = (-24).px, y = 20.px)
                .tonalCard(RoundedCornerShape(26.px), FsColors.SurfaceContainer).padding(5.px),
        ) {
            AppIcon(d.iconUrl, d.name, 80.px, radius = 21.px)
        }
    }
    if (viewing) ScreenshotViewer(pictures, 0, onClose = { viewing = false })
}

/** Keeps the focused picture in the middle, its neighbours showing on both sides. */
@OptIn(ExperimentalFoundationApi::class)
private val CenterFocused = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = offset - (containerSize - size) / 2
}

/** The app's screenshots, large enough to judge it by. Only for apps that have some. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ScreenshotsPage(shots: List<String>, modifier: Modifier = Modifier) {
    var focused by remember { mutableIntStateOf(0) }
    var viewing by rememberSaveable { mutableStateOf<Int?>(null) }
    val firstFocus = remember { FocusRequester() }
    val rowFocus = remember { FocusRequester() }
    RestoreFocusOnClose(viewing != null, rowFocus)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            CardTitle(t(R.string.screenshots), Icons.Rounded.PhotoLibrary)
            if (shots.size > 1) Text(t(R.string.n_of_m, focused + 1, shots.size), style = FsType.Small)
        }
        CompositionLocalProvider(LocalBringIntoViewSpec provides CenterFocused) { LazyRow(
            // Coming in starts at the first picture, or the one last looked at.
            Modifier.fillMaxWidth().weight(1f).focusRequester(rowFocus).focusRestorer(firstFocus),
            horizontalArrangement = Arrangement.spacedBy(FsSpacing.Md),
            // Room for the focused picture's outline and growth.
            contentPadding = PaddingValues(vertical = 10.px, horizontal = 14.px),
        ) {
            itemsIndexed(shots) { i, url ->
                TonalSurface(
                    onClick = { viewing = i },
                    modifier = Modifier
                        .fillParentMaxHeight()
                        .aspectRatio(16f / 9f, matchHeightConstraintsFirst = true)
                        .onFocusChanged { if (it.isFocused) focused = i }
                        .then(if (i == 0) Modifier.focusRequester(firstFocus) else Modifier)
                        .testTag("screenshot-$i"),
                    shape = FsShapes.Media,
                    container = FsColors.SurfaceContainerLowest,
                    focusedContainer = FsColors.SurfaceContainerLowest,
                    focusedScale = 1.02f,
                ) {
                    AsyncImage(
                        resolveStorageUrl(url, BuildConfig.SUPABASE_URL),
                        t(R.string.n_of_m, i + 1, shots.size),
                        contentScale = ContentScale.Fit, // whole, whatever its shape
                        modifier = Modifier.fillMaxSize().clip(FsShapes.Media),
                    )
                }
            }
        } }
    }
    viewing?.let { ScreenshotViewer(shots, it, onClose = { viewing = null }) }
}

/** The screenful under the first: the facts at a glance, what changed in this version, when its developer says, and the rest that's known. */
@Composable
internal fun AboutPage(d: AppDetail, notes: ReleaseNotes?, modifier: Modifier = Modifier, glance: List<GlanceFact> = emptyList()) {
    var reading by rememberSaveable(d.id) { mutableStateOf(false) }
    val notesFocus = remember { FocusRequester() }
    RestoreFocusOnClose(reading, notesFocus)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(18.px)) {
        if (glance.isNotEmpty()) GlanceBar(glance)
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(18.px)) {
            if (notes != null) TonalSurface(
                onClick = { reading = true },
                modifier = Modifier.weight(1.2f).fillMaxHeight().focusRequester(notesFocus).testTag("notes-card"),
                shape = FsShapes.Hero,
                container = FsColors.SurfaceContainer,
                focusedContainer = FsColors.SurfaceContainerHigh,
                focusedScale = 1f, // fills the page: growing would cut it off
            ) {
                Column(Modifier.fillMaxSize().padding(28.px), verticalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
                    CardTitle(t(R.string.whats_new), Icons.Rounded.NewReleases)
                    notesLine(d, notes)?.let { Text(it, style = FsType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Text(notes.text, style = FsType.Body, overflow = TextOverflow.Ellipsis, maxLines = 40, modifier = Modifier.weight(1f, fill = false))
                }
            }
            // Nothing to press here, but the remote has to be able to reach it.
            var focused by remember { mutableStateOf(false) }
            Column(
                Modifier.weight(1f).fillMaxHeight().tonalCard(FsShapes.Hero, FsColors.SurfaceContainerLow)
                    .border(2.px, if (focused) FsColors.Accent else Color.Transparent, FsShapes.Hero)
                    .onFocusChanged { focused = it.isFocused }.focusable().testTag("information").padding(28.px),
                verticalArrangement = Arrangement.spacedBy(16.px),
            ) {
                CardTitle(t(R.string.information), Icons.Rounded.Info)
                WholeItems(gap = 14.px) {
                    // Not twice: these are in the row above.
                    appFacts(d).filter { glance.isEmpty() || it.first !in IN_GLANCE }.forEach { (label, value) ->
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.px)) {
                            Text(t(label), style = FsType.Small.copy(color = FsColors.TextDim))
                            Text(value, style = FsType.Body.copy(color = FsColors.Text), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
    if (reading && notes != null) NotesDialog(d, notes, onClose = { reading = false })
}

private val IN_GLANCE = setOf(R.string.info_developer, R.string.info_category, R.string.info_size)

/** What is known about the app; a fact it doesn't have is left out. */
internal fun appFacts(d: AppDetail): List<Pair<Int, String>> = listOfNotNull(
    d.developerName.trim().takeIf { it.isNotEmpty() }?.let { R.string.info_developer to it },
    (categoryLabel(d.category)?.let { t(it) } ?: d.tags.filter { it.isNotBlank() }.joinToString(", ", transform = ::tagLabel))
        .takeIf { it.isNotEmpty() }?.let { R.string.info_category to it },
    listOfNotNull(
        when (d.price) { "free" -> R.string.fact_free; "extras" -> R.string.fact_extras; "paid" -> R.string.fact_paid; else -> null },
        R.string.only_open.takeIf { d.openSource == true },
        when (d.needsAccount) { true -> R.string.fact_account; false -> R.string.only_noaccount; null -> null },
    ).takeIf { it.isNotEmpty() }?.let { R.string.info_facts to it.map { f -> t(f) }.joinToString(" · ") },
    d.latest?.fileSize?.takeIf { it > 0 }?.let { R.string.info_size to formatSize(it) },
    d.latest?.minSdk?.let { R.string.info_requires to t(R.string.trust_min_android, androidVersionName(it)) },
    githubProject(d.latest?.apkUrl)?.let { R.string.info_website to it },
    R.string.info_package to d.packageName,
    d.certSha256.takeIf { it.length == 64 }?.let { R.string.info_signature to it.take(16).uppercase().chunked(4).joinToString(" ") + "…" },
)

/** "v2.44.0 · 3d ago". */
private fun notesLine(d: AppDetail, notes: ReleaseNotes): String? =
    listOfNotNull(versionLabel(d.latest?.versionName), notes.publishedAt?.let(::ageLabel)?.takeIf { it.isNotBlank() }).joinToString(" · ").takeIf { it.isNotEmpty() }

@Composable
private fun NotesDialog(d: AppDetail, notes: ReleaseNotes, onClose: () -> Unit) {
    val close = remember { FocusRequester() }
    FsDialogShell(onDismissRequest = onClose) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.px)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.px)) {
                Icon(Icons.Rounded.NewReleases, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(18.px))
                Text(t(R.string.whats_new), style = FsType.Eyebrow)
            }
            Text(d.name, style = grotesk(36, 700, tracking = -0.02f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            notesLine(d, notes)?.let { Text(it, style = FsType.Small) }
            DialogBody { Text(notes.text, style = FsType.Body) }
            FsButton(t(R.string.close), onClose, Modifier.padding(top = 6.px).focusRequester(close), icon = Icons.Rounded.Close)
        }
    }
    LaunchedEffect(Unit) { delay(50); runCatching { close.requestFocus() } }
}

/** A small button in a card's title row. */
@Composable
private fun CardButton(text: String, onClick: () -> Unit, modifier: Modifier) = TonalSurface(
    onClick = onClick,
    modifier = modifier,
    shape = FsShapes.Pill,
    container = FsColors.SurfaceContainerHigh,
    focusedContainer = FsColors.SurfaceContainerHighest,
    focusedScale = 1.03f,
) {
    Text(
        text,
        style = FsType.Small.copy(fontWeight = FontWeight(600), color = FsColors.TextNav),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 12.px, vertical = 3.px),
    )
}

/** Opens the list of files to install instead of the one FreeSail would take. */
@Composable
private fun VersionsButton(d: AppDetail, files: List<InstallFile>, best: InstallFile?, onInstall: (InstallFile?) -> Unit) {
    val context = LocalContext.current
    var open by rememberSaveable(d.id) { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    RestoreFocusOnClose(open, focus)
    CardButton(t(R.string.versions), { open = true }, Modifier.focusRequester(focus).testTag("versions"))
    if (open) VersionsDialog(
        d.name, files, best,
        installedCode = remember { Installed.info(context, d.packageName)?.versionCode?.let(::catalogVersionCode) },
        onInstall = { open = false; onInstall(it) },
        onClose = { open = false },
    )
}

/** Other builds and older versions (decision 0039). Android never replaces an app with an older one, so those are off while it's installed. */
@Composable
internal fun VersionsDialog(appName: String, files: List<InstallFile>, best: InstallFile?, installedCode: Long?, onInstall: (InstallFile) -> Unit, onClose: () -> Unit) {
    val close = remember { FocusRequester() }
    val older = { f: InstallFile -> installedCode != null && f.versionCode < installedCode }
    FsDialogShell(onDismissRequest = onClose, width = 860.px) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.px)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.px)) {
                Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(18.px))
                Text(t(R.string.versions), style = FsType.Eyebrow)
            }
            Text(appName, style = grotesk(36, 700, tracking = -0.02f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t(if (files.any(older)) R.string.versions_older else R.string.versions_text), style = FsType.Body)
            Column(
                Modifier.heightIn(max = 380.px).verticalScroll(rememberScrollState()).padding(FsSpacing.Xs),
                verticalArrangement = Arrangement.spacedBy(FsSpacing.Xs),
            ) {
                files.forEachIndexed { i, f ->
                    FsButton(fileLabel(f, f == best), { onInstall(f) }, Modifier.testTag("version-$i"), enabled = !older(f), icon = Icons.Rounded.Download, compact = true)
                }
            }
            FsButton(t(R.string.close), onClose, Modifier.focusRequester(close), kind = ButtonKind.Ghost, icon = Icons.Rounded.Close)
        }
    }
    LaunchedEffect(Unit) { delay(50); runCatching { close.requestFocus() } }
}

private fun fileLabel(f: InstallFile, best: Boolean): String = listOfNotNull(
    versionLabel(f.versionName) ?: f.versionCode.toString(),
    f.abi?.let { if (it == "universal") t(R.string.versions_universal) else it },
    f.size?.let(::formatSize),
    if (best) t(R.string.versions_best) else null,
).joinToString(" · ")

/** The listing's version against this TV's, and whether it suits this TV: most useful line first, whole lines only. */
@Composable
internal fun ColumnScope.VersionCard(d: AppDetail, state: InstallState, installed: InstalledInfo?, notes: ReleaseNotes? = null, versions: @Composable () -> Unit = {}) {
    val v = d.latest
    var readingNotes by rememberSaveable(d.id) { mutableStateOf(false) }
    val notesFocus = remember { FocusRequester() }
    RestoreFocusOnClose(readingNotes, notesFocus)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.px), verticalAlignment = Alignment.CenterVertically) {
        CardTitle(t(R.string.ver_title), Icons.Rounded.SystemUpdate)
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = FsColors.Text, fontWeight = FontWeight.Bold)) { append(versionLabel(v?.versionName).orEmpty()) }
                v?.let(::updatedText)?.let { append(if (length > 0) " · $it" else it) }
            },
            style = FsType.Small,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        versions()
        if (notes != null) CardButton(t(R.string.whats_new), { readingNotes = true }, Modifier.focusRequester(notesFocus).testTag("whats-new"))
    }
    if (readingNotes && notes != null) NotesDialog(d, notes, onClose = { readingNotes = false })
    if (v == null) {
        Text(t(R.string.not_available), style = FsType.Small)
        return
    }
    val android = androidLine(v.minSdk, Build.VERSION.SDK_INT)
    val lines = listOfNotNull(installedLine(state, installed, v.versionCode), android)
        .sortedByDescending { it === android && it.tone == Tone.Warn }
    Box(Modifier.weight(1f)) {
        WholeItems(gap = 8.px) {
            lines.forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.px)) {
                    Icon(
                        when (line.tone) { Tone.Good -> Icons.Rounded.Check; Tone.Warn, Tone.Bad -> Icons.Rounded.WarningAmber; Tone.Neutral -> Icons.Rounded.Info },
                        contentDescription = null,
                        tint = when (line.tone) { Tone.Good -> FsColors.Accent; Tone.Neutral -> FsColors.TextDim; else -> toneColor(line.tone) },
                        modifier = Modifier.padding(top = 2.px).size(16.px),
                    )
                    Text(line.str(), style = FsType.Small.copy(color = if (line.tone == Tone.Neutral) FsColors.TextNav else FsColors.Text), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/**
 * Trust check (docs/designs/3-app-page.html, roadmap PR 8): the scan and the
 * signer, what the app can access, and where the file comes from. The version has its own card.
 */
@Composable
internal fun ColumnScope.TrustCard(d: AppDetail, state: InstallState, posted: SourceInfo?) {
    val v = d.latest
    if (v == null) {
        CardTitle(t(R.string.trust_check), Icons.Rounded.Security)
        Text(t(R.string.trust_scan_none), style = FsType.Small)
        return
    }
    val scan = scanLine(v.scanStatus)
    val signer = signerLine(state, d.certSha256)
    val source = sourceLine(posted, d.sourceType, v.apkUrl)
    val version = versionFooter(v)
    var cut by remember(d.id, v.id) { mutableStateOf(false) }
    var viewingDetails by rememberSaveable(d.id) { mutableStateOf(false) }
    val detailsFocus = remember { FocusRequester() }
    RestoreFocusOnClose(viewingDetails, detailsFocus)

    // "Details" sits beside the title, so it takes no room from the lines below it.
    Row(
        Modifier.fillMaxWidth().heightIn(min = 30.px),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) { CardTitle(t(R.string.trust_check), Icons.Rounded.Security) }
        if (cut || permissionFacts(v.permissions).sensitive.size > 2) {
            TonalSurface(
                onClick = { viewingDetails = true },
                modifier = Modifier.focusRequester(detailsFocus),
                shape = FsShapes.Pill,
                container = FsColors.SurfaceContainerHigh,
                focusedContainer = FsColors.SurfaceContainerHighest,
                focusedScale = 1.03f,
            ) {
                Text(
                    t(R.string.details),
                    style = FsType.Small.copy(fontWeight = FontWeight(600), color = FsColors.TextNav),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.px, vertical = 3.px),
                )
            }
        }
    }
    TrustFacts(scan, signer, permissionText(v.permissions), source.str(), Modifier.weight(1f), onCut = { cut = it })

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
            DialogBody(Arrangement.spacedBy(12.px)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.px), verticalAlignment = Alignment.Top) {
                    toneIcon(scan.tone)?.let {
                        Icon(it, contentDescription = null, tint = toneColor(scan.tone), modifier = Modifier.padding(top = 2.px).size(18.px).testTag("trust-details-icon"))
                    }
                    Text(
                        scanAndSigner(scan, signer, FsColors.TextNav),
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

/** How the trust card's lines share its height: the most lines each may take. */
internal data class TrustLayout(val scan: Int, val permissions: Int, val source: Int, val gap: Int = 6)

/**
 * Roomiest first. The spacing goes first, so the scan, the signer, the
 * permissions and the source keep their full lines as long as they can ("Details" has the rest).
 */
internal val trustLayouts = listOf(
    TrustLayout(2, 3, 2), TrustLayout(2, 3, 2, gap = 3), TrustLayout(2, 2, 2, gap = 3), TrustLayout(1, 2, 2, gap = 3),
    TrustLayout(1, 2, 1, gap = 3), TrustLayout(1, 1, 1, gap = 3),
)

/** The first of [trustLayouts] that [fits]; the smallest if none does. */
internal fun trustLayout(fits: (TrustLayout) -> Boolean): TrustLayout = trustLayouts.firstOrNull(fits) ?: trustLayouts.last()

/**
 * The trust check's lines. What the app can access and where its file comes from always
 * show, shortened when the hero above leaves less room; [onCut] says whether "Details" has more.
 */
@Composable
internal fun TrustFacts(
    scan: TrustLine,
    signer: TrustLine,
    permissions: String,
    source: String,
    modifier: Modifier = Modifier,
    onCut: (Boolean) -> Unit = {},
) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val measurer = rememberTextMeasurer()
    val base = LocalTextStyle.current
    val density = LocalDensity.current
    val scanColor = toneColor(scan.tone)
    val scanIcon = toneIcon(scan.tone)
    val scanText = scanAndSigner(scan, signer, FsColors.TextFaint)
    val width = constraints.maxWidth
    val room = constraints.maxHeight
    val iconSpace = with(density) { if (scanIcon != null) 21.px.roundToPx() else 0 }
    fun lines(text: AnnotatedString, max: Int, inset: Int = 0) =
        measurer.measure(text, base.merge(FsType.Small), TextOverflow.Ellipsis, maxLines = max, constraints = Constraints(maxWidth = (width - inset).coerceAtLeast(0)))
    val layout = trustLayout { l ->
        val used = lines(scanText, l.scan, iconSpace).size.height + lines(AnnotatedString(permissions), l.permissions).size.height +
            lines(AnnotatedString(source), l.source).size.height
        used + with(density) { l.gap.px.roundToPx() } * 2 <= room
    }
    val isCut = lines(scanText, layout.scan, iconSpace).hasVisualOverflow ||
        lines(AnnotatedString(permissions), layout.permissions).hasVisualOverflow || lines(AnnotatedString(source), layout.source).hasVisualOverflow
    LaunchedEffect(isCut) { onCut(isCut) }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(layout.gap.px)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.px), verticalAlignment = Alignment.Top) {
            if (scanIcon != null) {
                Icon(scanIcon, contentDescription = null, tint = scanColor, modifier = Modifier.padding(top = 2.px).size(15.px))
            }
            Text(scanText, style = FsType.Small.copy(color = FsColors.Text), maxLines = layout.scan, overflow = TextOverflow.Ellipsis)
        }
        Text(permissions, style = FsType.Small.copy(color = FsColors.TextNav), maxLines = layout.permissions, overflow = TextOverflow.Ellipsis)
        Text(source, style = FsType.Small.copy(color = FsColors.TextDim), maxLines = layout.source, overflow = TextOverflow.Ellipsis)
    }
}

/** The scan, then the signer: each in its warning color when it is one, the signer otherwise in [quiet]. */
private fun scanAndSigner(scan: TrustLine, signer: TrustLine, quiet: Color) = buildAnnotatedString {
    withStyle(SpanStyle(color = toneColor(scan.tone), fontWeight = FontWeight.Bold)) { append(scan.str()) }
    withStyle(SpanStyle(color = if (signer.tone == Tone.Warn) FsColors.TrustWarn else quiet)) { append(" · " + signer.str()) }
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
    versionLabel(v.versionName),
    v.minSdk?.let { t(R.string.trust_min_android, androidVersionName(it)) },
    updatedText(v),
).joinToString(" · ")

/** "updated 3d ago". */
private fun updatedText(v: Version): String? = v.createdAt?.let(::ageOf)?.let { a ->
    if (a.unit == R.string.age_now) t(R.string.trust_updated_now) else t(R.string.trust_updated, t(a.unit, a.n))
}
