package app.freesail.tv

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import app.freesail.tv.data.FreeSailApi
import app.freesail.tv.ui.AppScreen
import app.freesail.tv.ui.BrowseScreen
import app.freesail.tv.ui.EnterCodeScreen
import app.freesail.tv.ui.FreeSailTheme
import app.freesail.tv.ui.FsColors
import app.freesail.tv.ui.HomeScreen
import app.freesail.tv.ui.LeaderboardScreen
import app.freesail.tv.ui.MyAppsScreen
import app.freesail.tv.ui.PillNav
import app.freesail.tv.ui.SetupGuideScreen
import app.freesail.tv.ui.Tab

/** Simple service locator: one API client for the whole app. */
object Services {
    lateinit var api: FreeSailApi
}

class FreeSailApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Services.api = FreeSailApi(this)
    }
}

/** Screens beyond the top-level tabs, pushed on a small back stack. */
sealed interface Route {
    data class App(val id: String) : Route
    data object Setup : Route
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FreeSailTheme {
                var tab by rememberSaveable { mutableStateOf(Tab.Home) }
                val stack = remember { mutableStateListOf<Route>() }
                val open: (String) -> Unit = { stack.add(Route.App(it)) }
                BackHandler(enabled = stack.isNotEmpty()) { stack.removeAt(stack.lastIndex) }

                Column(Modifier.fillMaxSize().background(FsColors.Background)) {
                    PillNav(
                        current = if (stack.isEmpty()) tab else null,
                        onSelect = { tab = it; stack.clear() },
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp, bottom = 14.dp),
                    )
                    Box(Modifier.weight(1f)) {
                        when (val top = stack.lastOrNull()) {
                            is Route.App -> AppScreen(top.id, needsSetup = { stack.add(Route.Setup) })
                            Route.Setup -> SetupGuideScreen(onDone = { stack.removeAt(stack.lastIndex) })
                            null -> when (tab) {
                                Tab.Home -> HomeScreen(open)
                                Tab.Leaderboard -> LeaderboardScreen(open)
                                Tab.Browse -> BrowseScreen(open)
                                Tab.Code -> EnterCodeScreen(open)
                                Tab.MyApps -> MyAppsScreen(open)
                            }
                        }
                    }
                }
            }
        }
    }
}
