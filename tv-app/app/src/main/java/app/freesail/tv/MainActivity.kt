package app.freesail.tv

import app.freesail.tv.util.updatesOnTv
import app.freesail.tv.util.UpdateNotices
import app.freesail.tv.update.asUpdate
import app.freesail.tv.update.UpdateNotification
import app.freesail.tv.update.UpdateCheckJob
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Build
import android.content.Intent
import android.Manifest
import app.freesail.tv.ui.ReturnFocusScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import app.freesail.tv.util.Look
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.toArgb
import android.graphics.drawable.ColorDrawable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.freesail.tv.data.FreeSailApi
import app.freesail.tv.data.repo.AccountRepository
import app.freesail.tv.data.repo.CatalogRepository
import app.freesail.tv.data.repo.TvLinks
import app.freesail.tv.install.ApkFiles
import app.freesail.tv.install.ApkInstaller
import app.freesail.tv.install.InstallCoordinator
import app.freesail.tv.install.Installed
import app.freesail.tv.install.BuildCodes
import app.freesail.tv.install.InstalledApps
import app.freesail.tv.install.PackageChanges
import app.freesail.tv.install.PendingInstalls
import app.freesail.tv.install.ShizukuInstalls
import app.freesail.tv.install.installFailureText
import app.freesail.tv.install.pendingInstallsStore
import app.freesail.tv.ui.ADULT_OPEN
import app.freesail.tv.ui.AdultOnly
import app.freesail.tv.ui.AdultScreen
import app.freesail.tv.ui.AppListScreen
import app.freesail.tv.ui.AppScreen
import app.freesail.tv.ui.AppsScreen
import app.freesail.tv.ui.EnterCodeScreen
import app.freesail.tv.ui.FreeSailTheme
import app.freesail.tv.ui.FsColors
import app.freesail.tv.ui.FsMotion
import app.freesail.tv.ui.FsSpacing
import app.freesail.tv.ui.HomeScreen
import app.freesail.tv.ui.LaunchOverlay
import app.freesail.tv.ui.LaunchScreenBack
import app.freesail.tv.ui.LeaderboardScreen
import app.freesail.tv.ui.LocalDownTargets
import app.freesail.tv.ui.LocalReturnFocus
import app.freesail.tv.ui.LocalScreenKey
import app.freesail.tv.ui.LocalTopBarFocus
import app.freesail.tv.ui.LocalTopBarHasFocus
import app.freesail.tv.ui.MyAppsScreen
import app.freesail.tv.ui.MyAppsTab
import app.freesail.tv.ui.PostScreen
import app.freesail.tv.ui.PrefsLinkedStore
import app.freesail.tv.ui.PrefsLockStore
import app.freesail.tv.ui.RouteStack
import app.freesail.tv.ui.RouteOwner
import app.freesail.tv.ui.SearchScreen
import app.freesail.tv.ui.SEND_TO_TV
import app.freesail.tv.ui.SentAppDialog
import app.freesail.tv.ui.SettingsScreen
import app.freesail.tv.ui.SetupGuideScreen
import app.freesail.tv.ui.Sizing
import app.freesail.tv.ui.Tab
import app.freesail.tv.ui.TV_LINK_OPEN
import app.freesail.tv.ui.TopBar
import app.freesail.tv.ui.TvLinkScreen
import app.freesail.tv.ui.Welcome
import app.freesail.tv.ui.WelcomeScreen
import app.freesail.tv.ui.launchScreenKeys
import app.freesail.tv.ui.px
import app.freesail.tv.update.SelfUpdater
import app.freesail.tv.ui.requestWhenReady
import app.freesail.tv.ui.startNews
import app.freesail.tv.util.AdultLock
import app.freesail.tv.util.BackAction
import app.freesail.tv.util.backAction
import app.freesail.tv.util.Bells
import app.freesail.tv.util.Category
import app.freesail.tv.util.RateCandidate
import app.freesail.tv.util.RatePrompts
import app.freesail.tv.util.Lang
import app.freesail.tv.util.SharedAppList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

/** Simple service locator: one API client and shared repositories for the whole app. */
object Services {
    /** The network client. Screens read through the repositories below (plan §3.7). */
    lateinit var api: FreeSailApi
    /** The catalog, through a memory cache. */
    lateinit var catalog: CatalogRepository
    /** This TV's account: likes and its own reports. */
    lateinit var account: AccountRepository
    /** What's installed, as one index rebuilt when apps change. */
    lateinit var installed: InstalledApps
    /** Which listing version an installed build for another processor is. */
    lateinit var buildCodes: BuildCodes
    lateinit var updates: SelfUpdater
    /** The phones and computers that may send apps here, and what they sent. */
    lateinit var tvLinks: TvLinks
    /** The lock on the 18+ section. */
    lateinit var adult: AdultLock
    /** The question for a rating on Home. */
    lateinit var ratePrompts: RatePrompts
    /** This TV's apps under a code, for another TV. */
    lateinit var appList: SharedAppList
    /** App installs and their results, for the whole process. */
    lateinit var installs: InstallCoordinator
    /** Installing without Android's question, if turned on in Settings. */
    lateinit var shizuku: ShizukuInstalls
    /** The two sounds. */
    lateinit var bells: Bells
    /** Android's notification about updates, while FreeSail is closed. */
    lateinit var notices: UpdateNotices
    private lateinit var app: Application

    /** Outlives the screens: opening an app leaves FreeSail while the count is still on its way. */
    private val eventScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Counts a page view or an opening for the app's poster; never waits or fails. */
    fun count(event: app.freesail.tv.data.AppEvent, appId: String, ownerId: String? = catalog.cachedApp(appId)?.ownerId) {
        eventScope.launch { api.recordEvent(appId, event, ownerId) }
    }

    fun init(app: Application) { this.app = app }

    /** A short message at the bottom of the screen (e.g. a refused like). */
    fun notify(text: String) = android.widget.Toast.makeText(app, text, android.widget.Toast.LENGTH_LONG).show()
}

class FreeSailApplication : Application() {
    private val bellScope = CoroutineScope(SupervisorJob() + Dispatchers.IO) // reading a sound file isn't for the main thread

    override fun onCreate() {
        super.onCreate()
        // First, before any screen is built: sizes come from the real screen (ui/Theme.kt, Sizing).
        Sizing.update(resources.configuration)
        Lang.init(this)
        Look.init(this)
        Services.init(this)
        Services.api = FreeSailApi(this)
        Services.catalog = CatalogRepository(Services.api)
        Services.adult = AdultLock(PrefsLockStore(this))
        Services.account = AccountRepository(Services.api, Services.catalog)
        Services.tvLinks = TvLinks(
            Services.api, PrefsLinkedStore(this), adultAllowed = BuildConfig.ADULT_SECTION,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        )
        val builds = getSharedPreferences("freesail_builds", MODE_PRIVATE)
        Services.buildCodes = BuildCodes({ builds.getString(it, null) }) { pkg, codes -> builds.edit().putString(pkg, codes).apply() }
        Services.installed = InstalledApps(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            readAll = { Installed.all(this).mapValues { (pkg, info) -> Services.buildCodes.asListed(pkg, info) } },
            readOne = { pkg -> Installed.info(this, pkg)?.let { Services.buildCodes.asListed(pkg, it) } },
        ).also { it.refresh() }
        PackageChanges.watch(this) { Services.installed.refresh() }
        Services.ratePrompts = RatePrompts(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            store = PrefsLockStore(this, "rate_prompts"),
            candidates = {
                val index = snapshotFlow { Services.installed.index }.filterNotNull().first()
                Services.catalog.allApps().mapNotNull { a ->
                    index[a.packageName]?.takeIf { it.certSha256.equals(a.certSha256, ignoreCase = true) }?.let { RateCandidate(a, it.installedAt) }
                }
            },
            myStars = { Services.account.myReview(it)?.stars },
            save = { id, stars, old -> Services.account.rate(id, stars, old).stars },
            count = { event, id -> Services.count(event, id) },
        )
        Services.appList = SharedAppList(PrefsLockStore(this, "app_list"), Services.api::saveAppList, Services.api::stopAppList)
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            // Only while it is shared. Several changes in a row, such as an update, are saved once.
            snapshotFlow { Services.installed.index.takeIf { Services.appList.code != null } }.filterNotNull().collectLatest { index ->
                delay(5_000)
                val apps = runCatching { Services.catalog.allApps() }.getOrNull() ?: return@collectLatest
                Services.appList.keep(apps.filter { it.packageName in index }.map { it.id })
            }
        }
        val pending = PendingInstalls(pendingInstallsStore(this))
        // One owner of the APK download folder. Nothing is downloading yet, so leftovers go.
        val apkFiles = ApkFiles(File(cacheDir, "apks")).also { it.sweepAll() }
        Services.updates = SelfUpdater(this, Services.api.http, pending, apkFiles)
        val milesScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        Services.shizuku = ShizukuInstalls(this)
        Services.installs = InstallCoordinator(
            pending = pending,
            recorder = { appId, versionId ->
                Services.api.recordInstall(appId, versionId).also { sent ->
                    // On its own, so a slow or failed answer can't make the install count twice.
                    if (sent == PendingInstalls.SendResult.SENT) milesScope.launch { runCatching { Services.api.earnInstall(appId) } }
                }
            },
            sessionExists = { id -> packageManager.packageInstaller.getSessionInfo(id) != null },
            failureText = ::installFailureText,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            newInstaller = { ApkInstaller(this, Services.api.http, pending, apkFiles, Services.shizuku) },
            reportChanged = { versionId -> Services.api.reportSourceChanged(versionId) },
        )
        Services.bells = Bells(PrefsLockStore(this, "bells")) { sound -> bellScope.launch { Bells.play(this@FreeSailApplication, sound) } }
        Services.notices = UpdateNotices(
            PrefsLockStore(this, "notices"),
            show = { names -> UpdateNotification.show(this, names) },
            hide = { UpdateNotification.hide(this) },
            schedule = { on -> UpdateCheckJob.schedule(this, on) },
        )
        UpdateCheckJob.schedule(this, Services.notices.on)
        Services.installs.onDownloaded = Services.bells::downloaded
        Services.updates.onDownloaded = Services.bells::downloaded
        Services.installs.onSelfFailure = Services.updates::installFailed
        // Runs before any receiver or activity in this process: safe to drop sends a dead process left behind.
        Services.installs.onProcessStart()
    }
}

/** Screens beyond the top-level tabs, pushed on a small back stack. */
sealed interface Route {
    /** [adult]: an 18+ app, so only shown after the question and PIN (AdultOnly). */
    data class App(val id: String, val install: Boolean = false, val adult: Boolean = false) : Route
    data object Search : Route
    data object Code : Route
    /** The apps of another TV, from its code. */
    data class AppList(val id: String) : Route
    data object Setup : Route
    data object Post : Route
    data object Settings : Route
    data object Adult : Route
    /** A code for a phone or computer that may send apps here. */
    data object LinkTv : Route
}

internal data class ScreenInsets(val top: Dp, val side: Dp)

internal fun screenInsets(route: Route?, activeTab: Tab, topBarHeight: Dp = 60.px): ScreenInsets {
    val isItemImmersiveHome = route == null && activeTab == Tab.Home
    return if (isItemImmersiveHome) {
        ScreenInsets(top = 0.px, side = 0.px)
    } else {
        ScreenInsets(
            top = FsSpacing.ScreenTop + topBarHeight + FsSpacing.TopBarGap,
            side = FsSpacing.ScreenHorizontal,
        )
    }
}

class MainActivity : ComponentActivity() {
    companion object {
        /** The logo shows once per process; tests set it back. */
        internal var hasPlayedLaunchReveal = false
    }

    /** Came from the notification about updates: show the installed apps. */
    private var openUpdates by mutableStateOf(false)

    /** Android's question about notifications. The answer needs nothing here: Settings reads it from Android. */
    private val askNotices = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(UpdateNotification.OPEN_UPDATES, false)) openUpdates = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // A new screen size or density recreates the activity, so this keeps the scale current.
        Sizing.update(resources.configuration)
        Lang.refresh() // the TV's language may have changed
        Look.refresh(this)
        if (savedInstanceState == null) openUpdates = intent.getBooleanExtra(UpdateNotification.OPEN_UPDATES, false)
        // Once a day at most (and only if turned on in Settings): is there a newer FreeSail?
        lifecycleScope.launch { Services.updates.checkIfDue() }
        setContent {
            FreeSailTheme {
                // What shows behind the app, and the clock and battery on a phone: dark ones on a light screen.
                val background = FsColors.Background.toArgb()
                val light = Look.light
                LaunchedEffect(background) {
                    window.setBackgroundDrawable(ColorDrawable(background))
                    WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = light }
                }
                var showLaunch by rememberSaveable { mutableStateOf(!hasPlayedLaunchReveal) }
                var homeReady by remember { mutableStateOf(false) }
                val dismissLaunch = {
                    hasPlayedLaunchReveal = true
                    showLaunch = false
                }

                Box(
                    Modifier
                        .fillMaxSize()
                        .background(FsColors.Background)
                        .launchScreenKeys(showing = showLaunch, onDismiss = dismissLaunch),
                ) {
                    MainContent(launching = showLaunch, onHomeReady = { homeReady = true })
                    LaunchScreenBack(showing = showLaunch, onDismiss = dismissLaunch) // after the content, so it goes first
                    if (showLaunch) {
                        LaunchOverlay(ready = homeReady, onFinished = dismissLaunch)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Services.bells.onScreen = true
        Services.adult.back() // locked if we were away for a while
        Services.installs.onForeground() // retry install records that certainly weren't sent
        Services.installed.refresh() // an app may have been added or removed while we were away
        lifecycleScope.launch { Services.api.markActive() } // the daily active count, once a day (roadmap PR 12)
    }

    override fun onPause() {
        Services.adult.away() // not onStop: Android's install screen is a dialog over FreeSail, which is only paused
        super.onPause()
    }

    override fun onStop() {
        Services.bells.onScreen = false // not onPause: a download ends while Android's install question may already show
        super.onStop()
    }

    @Composable
    private fun MainContent(launching: Boolean, onHomeReady: () -> Unit) {
        var welcomed by remember { mutableStateOf(Welcome.seen(this)) }
        if (!welcomed) {
            LaunchedEffect(Unit) { onHomeReady() }
            WelcomeScreen(onDone = { welcomed = true })
            return
        }

        var tab by rememberSaveable { mutableStateOf(Tab.Home) }
        var category by rememberSaveable { mutableStateOf<String?>(null) }
        var myAppsTab by rememberSaveable { mutableStateOf(MyAppsTab.Installed) }
        var focusAppsGrid by rememberSaveable { mutableStateOf(false) }
        var appsNewest by rememberSaveable { mutableStateOf(false) }
        // App pages get their own view models, released when they leave the stack (RouteStack).
        val nav: RouteStack<Route> = viewModel { RouteStack { it is Route.App || it is Route.AppList || it == Route.Adult } }
        val returnFocus = remember { mutableStateOf<String?>(null) }
        // A list keeps its place while an app opened from it is on screen.
        val places = rememberSaveableStateHolder()
        LaunchedEffect(tab) { Tab.entries.forEach { if (it != tab) places.removeState("tab-${it.name}") } }
        val topBarFocus = remember { FocusRequester() }
        val downTargets = remember { mutableStateMapOf<String, FocusRequester>() }
        val topBarHasFocus = remember { mutableStateOf(false) }
        var homeScrolled by remember { mutableStateOf(false) }

        val open: (String) -> Unit = { returnFocus.value = it; nav.push(Route.App(it)) }
        val install: (String) -> Unit = { returnFocus.value = it; nav.push(Route.App(it, install = true)) }
        val openAdult: (String) -> Unit = { returnFocus.value = it; nav.push(Route.App(it, adult = true)) }
        // From Apps or Search: always asks. A PIN still being checked when the last one was left may have opened the lock since.
        val askAdult: (String) -> Unit = { Services.adult.lock(); openAdult(it) }
        val back: () -> Unit = { nav.pop() }
        // Leaving an 18+ app or their list, by Back or a tab, locks them.
        val inAdult = nav.entries.any { val r = it.route; r == Route.Adult || r is Route.App && r.adult }
        LaunchedEffect(inAdult) {
            if (inAdult) return@LaunchedEffect
            Services.adult.lock()
            if (nav.top?.route == Route.Settings) returnFocus.value = ADULT_OPEN // back on the button that opened it
        }

        LaunchedEffect(openUpdates) {
            if (!openUpdates) return@LaunchedEffect
            openUpdates = false
            nav.clear()
            myAppsTab = MyAppsTab.Installed
            tab = Tab.MyApps
        }

        // News at the start, one thing at a time: earned miles, a developer's note, last month's log. The rest waits for the next start.
        LaunchedEffect(launching) {
            if (launching) return@LaunchedEffect
            startNews(this@MainActivity)?.let(Services::notify)
        }

        // Two bells when something new can be updated: FreeSail itself, or an app from the catalog on this TV.
        val own = Services.updates.available?.takeIf { Services.updates.highlight }
        val onTv = Services.installed.index
        LaunchedEffect(launching, own, onTv) {
            if (launching || onTv == null) return@LaunchedEffect
            delay(1_500) // the checks finish one after another: one sound for all of them
            val apps = try { Services.catalog.allApps() } catch (e: CancellationException) { throw e } catch (_: Exception) { return@LaunchedEffect }
            val updates = updatesOnTv(apps, onTv) + listOfNotNull(own?.asUpdate())
            Services.bells.updates(updates.map { it.key }.toSet())
            Services.notices.seen(updates)
            if (updates.isNotEmpty() && Build.VERSION.SDK_INT >= 33 && !UpdateNotification.allowed(this@MainActivity) && Services.notices.mayAsk()) {
                askNotices.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        // Apps sent from a linked phone or computer. Asked for only while FreeSail is on screen.
        if (SEND_TO_TV) LaunchedEffect(Unit) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { Services.tvLinks.watch() } }
        val sent = Services.tvLinks.inbox.firstOrNull()
        if (sent != null && !launching) key(sent.id) {
            SentAppDialog(
                sent,
                onInstall = {
                    Services.tvLinks.answer(sent)
                    if (sent.isAdult) Services.adult.lock() // always asks, as from Apps or Search
                    returnFocus.value = null
                    nav.push(Route.App(sent.appId, install = true, adult = sent.isAdult))
                },
                onNotNow = { Services.tvLinks.answer(sent) },
            )
        }

        val topEntry = nav.top
        val onSearch = topEntry?.route == Route.Search
        val backAction = backAction(
            pageOpen = topEntry != null && !onSearch, // Search is on the stack, but it's a tab
            topBarFocused = topBarHasFocus.value,
            onHome = topEntry == null && tab == Tab.Home,
        )
        // Back to Home ends on Home's tab. With a screen reader on, the banners ask for focus
        // as they appear, so this waits for them.
        var wentHome by remember { mutableIntStateOf(0) }
        LaunchedEffect(wentHome) {
            if (wentHome == 0) return@LaunchedEffect
            repeat(3) { withFrameNanos { } }
            topBarFocus.requestWhenReady()
        }
        BackHandler(enabled = backAction != BackAction.LeaveApp) {
            when (backAction) {
                BackAction.ClosePage -> nav.pop()
                BackAction.FocusTab -> runCatching { topBarFocus.requestFocus() }
                BackAction.GoHome -> {
                    returnFocus.value = null
                    nav.clear()
                    tab = Tab.Home
                    category = null
                    focusAppsGrid = false
                    homeScrolled = false
                    wentHome++
                }
                BackAction.LeaveApp -> {}
            }
        }

        val isImmersiveHome = topEntry == null && tab == Tab.Home
        val screenKey = when (val top = topEntry?.route) {
            is Route.App -> "app-${top.id}-${topEntry.key}"
            Route.Search -> "search"
            Route.Code -> "code"
            is Route.AppList -> "list-${top.id}"
            Route.Setup -> "setup"
            Route.Post -> "post"
            Route.Settings -> "settings"
            Route.Adult -> "adult"
            Route.LinkTv -> "link-tv"
            null -> "tab-${tab.name}"
        }

        CompositionLocalProvider(
            LocalReturnFocus provides returnFocus,
            LocalTopBarFocus provides topBarFocus,
            LocalTopBarHasFocus provides topBarHasFocus,
            LocalDownTargets provides downTargets,
            LocalScreenKey provides screenKey,
        ) {
            Box(Modifier.fillMaxSize().background(FsColors.Background)) {
                val density = LocalDensity.current
                val minTopBarHeight = 60.px
                var topBarHeightPx by remember { mutableIntStateOf(0) }
                val topBarHeight = if (topBarHeightPx > 0) with(density) { topBarHeightPx.toDp() } else minTopBarHeight
                AnimatedContent(
                    targetState = Triple(screenKey, topEntry, tab),
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        val initialEntry = initialState.second
                        val targetEntry = targetState.second
                        val initialTab = initialState.third
                        val targetTab = targetState.third
                        val initialIdx = when {
                            initialEntry?.route == Route.Search -> 0
                            initialEntry == null -> initialTab.ordinal + 1
                            else -> -1
                        }
                        val targetIdx = when {
                            targetEntry?.route == Route.Search -> 0
                            targetEntry == null -> targetTab.ordinal + 1
                            else -> -1
                        }
                        if (initialIdx >= 0 && targetIdx >= 0 && initialIdx != targetIdx) {
                            val dir = if (targetIdx > initialIdx) 1 else -1
                            (slideInHorizontally(FsMotion.screenEnter()) { dir * it / 5 } +
                                fadeIn(FsMotion.effects()))
                                .togetherWith(
                                    slideOutHorizontally(FsMotion.screenExit()) { -dir * it / 5 } +
                                        fadeOut(FsMotion.effects()),
                                )
                        } else {
                            (fadeIn(FsMotion.timed(240)) +
                                scaleIn(animationSpec = FsMotion.timed(240), initialScale = 0.985f))
                                .togetherWith(fadeOut(FsMotion.timed(140, FsMotion.EmphasizedAccelerate)))
                        }
                    },
                    contentKey = { it.first },
                    label = "mainContent",
                ) { (itemKey, entry, activeTab) ->
                    val insets = screenInsets(entry?.route, activeTab, topBarHeight)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(start = insets.side, end = insets.side, top = insets.top),
                    ) {
                        ReturnFocusScope(itemKey == screenKey, returnFocus) { CompositionLocalProvider(LocalScreenKey provides itemKey) {
                            if (entry != null) {
                                key(entry.key) {
                                    when (val top = entry.route) {
                                        is Route.App -> {
                                            RouteOwner(nav, entry, application) {
                                                val page = @Composable { AppScreen(top.id, top.install, onBack = back, needsSetup = { nav.push(Route.Setup) }, adult = top.adult, onOpenApp = if (top.adult) openAdult else open) }
                                                if (top.adult) AdultOnly(itemKey == screenKey, back, page) else page()
                                            }
                                        }
                                        Route.Search -> SearchScreen(
                                            onOpenApp = open,
                                            onOpenAdult = askAdult,
                                            onCategory = { cat: Category ->
                                                category = cat.name
                                                appsNewest = false; focusAppsGrid = true
                                                homeScrolled = false
                                                nav.clear()
                                                tab = Tab.Apps
                                            },
                                            onBrowseAll = {
                                                category = null
                                                homeScrolled = false
                                                nav.clear()
                                                tab = Tab.Apps
                                            },
                                            onEnterCode = {
                                                homeScrolled = false
                                                nav.clear()
                                                nav.push(Route.Code)
                                            },
                                        )
                                        Route.Code -> EnterCodeScreen(onOpenList = { nav.push(Route.AppList(it)) }, onOpenApp = open)
                                        is Route.AppList -> RouteOwner(nav, entry, application) { AppListScreen(top.id, onOpenApp = open, onInstall = install, onBack = back) }
                                        Route.Setup -> SetupGuideScreen(onDone = { nav.pop() })
                                        Route.Post -> PostScreen(onBack = back)
                                        Route.Settings -> SettingsScreen(onAdult = {
                                            // A PIN still being checked when the section was left may have opened it since.
                                            Services.adult.lock()
                                            nav.push(Route.Adult)
                                        }, onLinkTv = { returnFocus.value = TV_LINK_OPEN; nav.push(Route.LinkTv) })
                                        Route.LinkTv -> TvLinkScreen()
                                        Route.Adult -> RouteOwner(nav, entry, application) {
                                            AdultOnly(itemKey == screenKey, back) { AdultScreen(onOpenApp = openAdult, onBack = back) }
                                        }
                                    }
                                }
                            } else {
                                places.SaveableStateProvider(itemKey) { when (activeTab) {
                                    Tab.Home -> HomeScreen(
                                        onOpenApp = open,
                                        onInstall = install,
                                        onSeeAll = { homeScrolled = false; tab = Tab.Charts },
                                        onChooseCategory = { category = it; appsNewest = false; focusAppsGrid = true; homeScrolled = false; tab = Tab.Apps },
                                        onScrolledChanged = { homeScrolled = it },
                                        topBarHeight = topBarHeight,
                                        onReady = onHomeReady,
                                        onMyApps = { homeScrolled = false; tab = Tab.MyApps },
                                        onSeeFavorites = {
                                            returnFocus.value = Services.account.favorites()?.firstOrNull()?.id // focus goes to the first one
                                            homeScrolled = false
                                            myAppsTab = MyAppsTab.Favorites
                                            tab = Tab.MyApps
                                        },
                                        onEnterCode = { homeScrolled = false; nav.clear(); nav.push(Route.Code) },
                                        onBrowseApps = { category = null; homeScrolled = false; tab = Tab.Apps },
                                        onSeeNewest = { category = null; appsNewest = true; focusAppsGrid = true; homeScrolled = false; tab = Tab.Apps },
                                    )
                                    Tab.Apps -> AppsScreen(
                                        onOpenApp = open,
                                        onOpenAdult = askAdult,
                                        chosen = category,
                                        onChoose = { category = it },
                                        focusFirstCard = focusAppsGrid,
                                        newest = appsNewest,
                                        onFocusedFirstCard = { focusAppsGrid = false },
                                        onMyApps = { tab = Tab.MyApps },
                                        onEnterCode = { nav.clear(); nav.push(Route.Code) },
                                        onSearch = { if (nav.top?.route != Route.Search) { homeScrolled = false; nav.clear(); nav.push(Route.Search) } },
                                    )
                                    Tab.Charts -> LeaderboardScreen(
                                        onOpenApp = open,
                                        onInstall = install,
                                        onBrowseApps = { category = null; tab = Tab.Apps },
                                        onMyApps = { tab = Tab.MyApps },
                                        onEnterCode = { nav.clear(); nav.push(Route.Code) },
                                    )
                                    Tab.MyApps -> MyAppsScreen(
                                        onOpenApp = open,
                                        onPopular = { tab = Tab.Charts },
                                        onEnterCode = { nav.clear(); nav.push(Route.Code) },
                                        // Into the list: left without focus, "My apps" in the top bar takes it and switches back.
                                        onBrowseApps = { category = null; focusAppsGrid = true; tab = Tab.Apps },
                                        onFindNew = { category = null; appsNewest = true; focusAppsGrid = true; tab = Tab.Apps },
                                        selected = myAppsTab,
                                        onSelect = { myAppsTab = it },
                                        onPost = { nav.clear(); nav.push(Route.Post) },
                                    )
                                } }
                            }
                        } }
                    }
                }
                val scrimAlpha by animateFloatAsState(
                    targetValue = if (isImmersiveHome && homeScrolled) 1f else 0f,
                    animationSpec = FsMotion.timed(180),
                    label = "topBarScrim",
                )
                if (scrimAlpha > 0.01f) {
                    val scrim = homeTopBarScrimSpec(topBarHeight)
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(scrim.totalHeight)
                            .alpha(scrimAlpha)
                            .background(
                                Brush.verticalGradient(
                                    0.0f to FsColors.Background,
                                    scrim.solidStop to FsColors.Background,
                                    scrim.midFadeStop to FsColors.Background.copy(alpha = 0.45f),
                                    1.0f to Color.Transparent,
                                ),
                            )
                            .zIndex(1f),
                    )
                }
                TopBar(
                    current = if (nav.isEmpty) tab else null,
                    onSelect = { tab = it; category = null; focusAppsGrid = false; homeScrolled = false; nav.clear(); returnFocus.value = null },
                    onSearch = { if (nav.top?.route != Route.Search) { homeScrolled = false; returnFocus.value = null; nav.clear(); nav.push(Route.Search) } },
                    searchSelected = nav.top?.route == Route.Search,
                    onCode = { if (nav.top?.route != Route.Code) { homeScrolled = false; returnFocus.value = null; nav.clear(); nav.push(Route.Code) } },
                    codeSelected = nav.top?.route == Route.Code,
                    onPost = { if (nav.top?.route != Route.Post) { homeScrolled = false; returnFocus.value = null; nav.clear(); nav.push(Route.Post) } },
                    postSelected = nav.top?.route == Route.Post,
                    onSettings = { if (nav.top?.route != Route.Settings) { homeScrolled = false; returnFocus.value = null; nav.clear(); nav.push(Route.Settings) } },
                    settingsSelected = nav.top?.route == Route.Settings,
                    updateReady = Services.updates.highlight,
                    overlay = isImmersiveHome && !homeScrolled,
                    onTopBarFocusChanged = { topBarHasFocus.value = it },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(start = FsSpacing.ScreenHorizontal, end = FsSpacing.ScreenHorizontal, top = FsSpacing.ScreenTop)
                        .onSizeChanged { topBarHeightPx = it.height }
                        .zIndex(2f),
                )
            }
        }
    }
}

internal data class HomeTopBarScrimSpec(
    val solidHeight: Dp,
    val fadeHeight: Dp,
) {
    val totalHeight: Dp get() = solidHeight + fadeHeight
    val solidStop: Float get() = solidHeight / totalHeight
    val midFadeStop: Float get() = solidStop + (1f - solidStop) * 0.5f
}

internal fun homeTopBarScrimSpec(topBarHeight: Dp = 60.px): HomeTopBarScrimSpec = HomeTopBarScrimSpec(
    solidHeight = FsSpacing.ScreenTop + topBarHeight + FsSpacing.Sm,
    fadeHeight = 44.px,
)
