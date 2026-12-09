package app.freesail.tv.ui

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Text
import app.freesail.tv.Services
import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.LeaderRow
import app.freesail.tv.data.Period
import app.freesail.tv.install.InstallState
import app.freesail.tv.install.Installed
import app.freesail.tv.install.UnknownSources
import app.freesail.tv.install.installState
import app.freesail.tv.util.CodeEntry
import kotlinx.coroutines.launch

private const val OFFLINE = "Can't reach FreeSail right now. Check the TV's internet connection."

// =============================================================== Home

class HomeVm : ViewModel() {
    var rows by mutableStateOf<List<LeaderRow>>(emptyList()); private set
    var hero by mutableStateOf<AppDetail?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    var liked by mutableStateOf(false); private set
    var heroLabel by mutableStateOf("#1 this week"); private set

    init {
        viewModelScope.launch {
            runCatching {
                // Early on the week may be empty: fall back to all-time (SPEC §4.4 note).
                val week = Services.api.leaderboard(Period.Week, 20)
                rows = week.ifEmpty { heroLabel = "#1 all time"; Services.api.leaderboard(Period.All, 20) }
                hero = rows.firstOrNull()?.let { Services.api.app(it.appId) }
                hero?.let { liked = runCatching { Services.api.isLiked(it.id) }.getOrDefault(false) }
            }.onFailure { error = OFFLINE }
        }
    }

    fun toggleLike() {
        val h = hero ?: return
        viewModelScope.launch {
            runCatching { Services.api.setLiked(h.id, !liked) }.onSuccess {
                liked = !liked
                hero = h.copy(likeCount = h.likeCount + if (liked) 1 else -1)
            }
        }
    }
}

@Composable
fun HomeScreen(onOpenApp: (String) -> Unit) {
    val vm: HomeVm = viewModel()
    val hero = vm.hero
    LazyColumn(contentPadding = PaddingValues(horizontal = 40.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        vm.error?.let { item { Message(it) } }
        if (hero != null) item {
            Row(Modifier.fillMaxWidth().glass().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                AppIcon(hero.iconUrl, hero.name, 96.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(vm.heroLabel, style = FsType.Small.copy(color = FsColors.Accent))
                    Text(hero.name, style = FsType.Hero, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(hero.description, style = FsType.Body, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Likes(hero.likeCount); WorkingBar(hero.workingPct); CodeBadge(hero.shortCode)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FsButton("Install", { onOpenApp(hero.id) }, primary = true)
                        FsButton(if (vm.liked) "♥ Liked" else "♡ Like", vm::toggleLike)
                        FsButton("Details", { onOpenApp(hero.id) })
                    }
                }
            }
        }
        if (vm.rows.isNotEmpty()) item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(if (vm.heroLabel == "#1 this week") "Most liked this week" else "Most liked", style = FsType.Heading)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(20.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                    items(vm.rows, key = { it.appId }) { row ->
                        AppTile(row.name, row.iconUrl, row.likeCount, row.shortCode) { onOpenApp(row.appId) }
                    }
                }
            }
        }
    }
}

@Composable
fun AppTile(name: String, icon: String?, likes: Int, code: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    GlassSurface(onClick, modifier.width(180.dp).height(124.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AppIcon(icon, name, 40.dp)
            Text(name, style = FsType.Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Likes(likes)
                code?.let { Text(it, style = FsType.Small) }
            }
        }
    }
}

// =============================================================== Leaderboard

class LeaderboardVm : ViewModel() {
    var period by mutableStateOf(Period.Week); private set
    var rows by mutableStateOf<List<LeaderRow>>(emptyList()); private set
    var focused by mutableStateOf<LeaderRow?>(null); private set
    var focusedDetail by mutableStateOf<AppDetail?>(null); private set
    var error by mutableStateOf<String?>(null); private set

    init { select(Period.Week) }

    fun select(p: Period) {
        period = p
        viewModelScope.launch {
            runCatching { Services.api.leaderboard(p, 50) }
                .onSuccess { rows = it; error = null; focus(it.firstOrNull()) }
                .onFailure { error = OFFLINE }
        }
    }

    fun focus(row: LeaderRow?) {
        if (row == null || row.appId == focused?.appId) return
        focused = row
        focusedDetail = null
        viewModelScope.launch { focusedDetail = runCatching { Services.api.app(row.appId) }.getOrNull() }
    }
}

@Composable
fun LeaderboardScreen(onOpenApp: (String) -> Unit) {
    val vm: LeaderboardVm = viewModel()
    Column(Modifier.padding(horizontal = 48.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Period.entries.forEach { p -> FsButton(p.label, { vm.select(p) }, primary = p == vm.period) }
        }
        vm.error?.let { Message(it) }
        if (vm.error == null && vm.rows.isEmpty()) Message("No likes in this period yet.")
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            LazyColumn(Modifier.weight(0.6f), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp)) {
                items(vm.rows, key = { it.appId }) { row ->
                    GlassSurface({ onOpenApp(row.appId) }, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) vm.focus(row) }) {
                        Row(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            Text("${row.rank}", style = FsType.Rank, modifier = Modifier.width(44.dp))
                            AppIcon(row.iconUrl, row.name, 40.dp)
                            Column(Modifier.weight(1f)) {
                                Text(row.name, style = FsType.Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(row.developerName, style = FsType.Small, maxLines = 1)
                            }
                            WorkingBar(row.workingPct, width = 90.dp)
                            Likes(if (vm.period == Period.All) row.likeCount else row.periodLikes.toInt())
                        }
                    }
                }
            }
            vm.focused?.let { f ->
                Column(Modifier.weight(0.4f).glass().padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    AppIcon(f.iconUrl, f.name, 72.dp)
                    Text(f.name, style = FsType.Title)
                    Text(vm.focusedDetail?.description.orEmpty(), style = FsType.Body, maxLines = 5, overflow = TextOverflow.Ellipsis)
                    Likes(f.likeCount); WorkingBar(f.workingPct); CodeBadge(f.shortCode)
                    Text("Press OK to open", style = FsType.Small)
                }
            }
        }
    }
}

// =============================================================== Browse / My apps

class CatalogVm(app: Application) : AndroidViewModel(app) {
    var apps by mutableStateOf<List<AppSummary>>(emptyList()); private set
    var error by mutableStateOf<String?>(null); private set
    var loaded by mutableStateOf(false); private set

    init {
        viewModelScope.launch {
            runCatching { Services.api.allApps() }.onSuccess { apps = it }.onFailure { error = OFFLINE }
            loaded = true
        }
    }

    fun stateOf(a: AppSummary): InstallState? = Installed.info(getApplication(), a.packageName)?.let {
        // My apps can't see the latest version code without a detail call; a
        // signer mismatch is still worth flagging here.
        installState(it, it.versionCode, a.certSha256)
    }
}

@Composable
fun BrowseScreen(onOpenApp: (String) -> Unit) {
    val vm: CatalogVm = viewModel()
    vm.error?.let { Message(it); return }
    LazyVerticalGrid(GridCells.Adaptive(180.dp), contentPadding = PaddingValues(horizontal = 48.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        items(vm.apps, key = { it.id }) { a -> AppTile(a.name, a.iconUrl, a.likeCount, a.shortCode) { onOpenApp(a.id) } }
    }
}

@Composable
fun MyAppsScreen(onOpenApp: (String) -> Unit) {
    val vm: CatalogVm = viewModel(key = "myapps")
    val installed = vm.apps.mapNotNull { a -> vm.stateOf(a)?.let { a to it } }
    vm.error?.let { Message(it); return }
    if (vm.loaded && installed.isEmpty()) { Message("Apps you install from FreeSail show up here."); return }
    LazyColumn(contentPadding = PaddingValues(horizontal = 48.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(installed, key = { it.first.id }) { (a, state) ->
            GlassSurface({ onOpenApp(a.id) }, Modifier.fillMaxWidth()) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    AppIcon(a.iconUrl, a.name, 52.dp)
                    Text(a.name, style = FsType.Label, modifier = Modifier.weight(1f))
                    Text(if (state == InstallState.SignedDifferently) "Installed from another source" else "Installed", style = FsType.Small)
                }
            }
        }
    }
}

// =============================================================== Enter code

@Composable
fun EnterCodeScreen(onOpenApp: (String) -> Unit) {
    var entry by remember { mutableStateOf(CodeEntry()) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val first = remember { FocusRequester() }

    fun submit() {
        if (!entry.canSubmit || busy) return
        busy = true
        scope.launch {
            val hit = runCatching { Services.api.lookupCode(entry.digits) }
            busy = false
            hit.onSuccess { h ->
                when {
                    h == null -> message = "No app or stack with code ${entry.digits}."
                    h.kind == "app" -> onOpenApp(h.id)
                    else -> message = "That's a stack. Stacks are coming soon."
                }
            }.onFailure { message = OFFLINE }
        }
    }

    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    Column(
        Modifier.fillMaxSize().onPreviewKeyEvent { e ->
            // Number keys on the remote work too.
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            // nativeKeyCode is Android's KeyEvent code: KEYCODE_0..9 = 7..16, NUMPAD_0..9 = 144..153.
            val native = e.key.nativeKeyCode
            val digit = when (native) { in 7..16 -> native - 7; in 144..153 -> native - 144; else -> -1 }
            when {
                digit in 0..9 -> { entry = entry.press('0' + digit); message = null; true }
                e.key == Key.Backspace || e.key == Key.Delete -> { entry = entry.backspace(); true }
                else -> false
            }
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Enter a FreeSail code", style = FsType.Title)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(CodeEntry.MAX) { i ->
                Box(Modifier.size(40.dp, 50.dp).glass(RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    Text(entry.digits.getOrNull(i)?.toString() ?: "", style = FsType.Title.copy(color = FsColors.Accent))
                }
            }
        }
        Text(message ?: "Codes are 5 to 7 digits", style = FsType.Small)
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "Go")
        keys.chunked(3).forEachIndexed { r, rowKeys ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                rowKeys.forEachIndexed { c, k ->
                    val primary = k == "Go"
                    GlassSurface(
                        onClick = {
                            message = null
                            when (k) { "⌫" -> entry = entry.backspace(); "Go" -> submit(); else -> entry = entry.press(k[0]) }
                        },
                        modifier = Modifier.size(76.dp, 46.dp).then(if (r == 0 && c == 0) Modifier.focusRequester(first) else Modifier),
                        shape = RoundedCornerShape(20.dp),
                        container = if (primary && entry.canSubmit) FsColors.Accent else FsColors.Glass,
                    ) { Text(if (primary && busy) "…" else k, style = FsType.Title, modifier = Modifier.align(Alignment.Center)) }
                }
            }
        }
    }
}

// =============================================================== First-run guide

@Composable
fun SetupGuideScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(UnknownSources.allowed(context)) }
    val start = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { start.requestFocus() } }
    Column(Modifier.padding(64.dp).glass().padding(40.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text("Allow FreeSail to install apps", style = FsType.Title)
        Text("Android TV only installs apps from the Play Store unless you allow another app to do it. You only need to do this once.", style = FsType.Body)
        listOf(
            "1.  Press \"Open settings\" below.",
            "2.  Find FreeSail in the list (it may be under Security & restrictions → Unknown sources).",
            "3.  Turn it on, then press Back to return here.",
        ).forEach { Text(it, style = FsType.Label) }
        Spacer(Modifier.height(8.dp))
        Text(if (allowed) "✓ FreeSail can install apps." else "Not allowed yet.", style = FsType.Label.copy(color = if (allowed) FsColors.Accent else FsColors.TextFaint))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FsButton("Open settings", { UnknownSources.openSettings(context) }, Modifier.focusRequester(start), primary = !allowed)
            FsButton(if (allowed) "Continue" else "Check again", {
                allowed = UnknownSources.allowed(context)
                if (allowed) onDone()
            }, primary = allowed)
        }
    }
}
