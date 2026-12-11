package app.freesail.tv

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import app.freesail.tv.data.FreeSailApi
import app.freesail.tv.ui.AppScreen
import app.freesail.tv.ui.BrowseScreen
import app.freesail.tv.ui.EnterCodeScreen
import app.freesail.tv.ui.FreeSailTheme
import app.freesail.tv.ui.FsColors
import app.freesail.tv.ui.HomeScreen
import app.freesail.tv.ui.LeaderboardScreen
import app.freesail.tv.ui.MyAppsScreen
import app.freesail.tv.ui.TopBar
import app.freesail.tv.ui.px
import app.freesail.tv.ui.SetupGuideScreen
import app.freesail.tv.ui.Tab

/** Simple service locator: one API client for the whole app. */
object Services {
    lateinit var api: FreeSailApi
    lateinit var updates: app.freesail.tv.update.SelfUpdater
}

class FreeSailApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        app.freesail.tv.util.Lang.init(this)
        app.freesail.tv.install.PackageChanges.watch(this)
        Services.api = FreeSailApi(this)
        Services.updates = app.freesail.tv.update.SelfUpdater(this, Services.api.http)
    }
}

/** Screens beyond the top-level tabs, pushed on a small back stack. */
sealed interface Route {
    data class App(val id: String, val install: Boolean = false) : Route
    data object Setup : Route
    data object Post : Route
    data object Settings : Route
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app.freesail.tv.util.Lang.refresh() // the TV's language may have changed
        // Once a day at most (and only if turned on in Settings): is there a newer FreeSail?
        lifecycleScope.launch { Services.updates.checkIfDue() }
        setContent {
            FreeSailTheme {
                var welcomed by remember { mutableStateOf(app.freesail.tv.ui.Welcome.seen(this)) }
                if (!welcomed) { app.freesail.tv.ui.WelcomeScreen(onDone = { welcomed = true }); return@FreeSailTheme }
                var tab by rememberSaveable { mutableStateOf(Tab.Home) }
                var category by rememberSaveable { mutableStateOf<String?>(null) }
                val stack = remember { mutableStateListOf<Route>() }
                val returnFocus = remember { mutableStateOf<String?>(null) }
                val open: (String) -> Unit = { returnFocus.value = it; stack.add(Route.App(it)) }
                val install: (String) -> Unit = { returnFocus.value = it; stack.add(Route.App(it, install = true)) }
                val back: () -> Unit = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
                BackHandler(enabled = stack.isNotEmpty()) { stack.removeAt(stack.lastIndex) }

                // Frame from docs/designs: 36px top, 56px sides, 26px between bar and page.
                Column(
                    Modifier.fillMaxSize().background(FsColors.Background).padding(start = 56.px, end = 56.px, top = 36.px),
                    verticalArrangement = Arrangement.spacedBy(26.px),
                ) {
                    TopBar(
                        current = if (stack.isEmpty()) tab else null,
                        onSelect = { tab = it; category = null; stack.clear(); returnFocus.value = null },
                        onPost = { if (stack.lastOrNull() != Route.Post) { stack.clear(); stack.add(Route.Post) } },
                        postSelected = stack.lastOrNull() == Route.Post,
                        onSettings = { if (stack.lastOrNull() != Route.Settings) { stack.clear(); stack.add(Route.Settings) } },
                        settingsSelected = stack.lastOrNull() == Route.Settings,
                        updateReady = Services.updates.highlight,
                    )
                    Box(Modifier.weight(1f)) { androidx.compose.runtime.CompositionLocalProvider(app.freesail.tv.ui.LocalReturnFocus provides returnFocus) {
                        when (val top = stack.lastOrNull()) {
                            is Route.App -> AppScreen(top.id, top.install, onBack = back, needsSetup = { stack.add(Route.Setup) })
                            Route.Setup -> SetupGuideScreen(onDone = { stack.removeAt(stack.lastIndex) })
                            Route.Post -> app.freesail.tv.ui.PostScreen()
                            Route.Settings -> app.freesail.tv.ui.SettingsScreen()
                            null -> when (tab) {
                                Tab.Home -> HomeScreen(open, install, onSeeAll = { tab = Tab.Leaderboard })
                                Tab.Leaderboard -> LeaderboardScreen(open, install)
                                Tab.Browse -> BrowseScreen(open)
                                Tab.Categories -> app.freesail.tv.ui.CategoriesScreen(open, category, onChoose = { category = it })
                                Tab.Code -> EnterCodeScreen(open)
                                Tab.MyApps -> MyAppsScreen(open, onPopular = { tab = Tab.Leaderboard }, onEnterCode = { tab = Tab.Code })
                            }
                        }
                    } }
                }
            }
        }
    }
}
