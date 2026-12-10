package app.freesail.tv.ui

import android.app.Application
import app.freesail.tv.util.byCategory
import androidx.lifecycle.repeatOnLifecycle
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
        // Same rule as the App page: update only for a higher version AND the same signer.
        installState(it, a.latest?.versionCode ?: it.versionCode, a.certSha256)
    }
}

@Composable
fun BrowseScreen(onOpenApp: (String) -> Unit) {
    val vm: CatalogVm = viewModel()
    vm.error?.let { Message(it); return }
    LazyVerticalGrid(GridCells.Fixed(6), contentPadding = PaddingValues(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        items(vm.apps, key = { it.id }) { a -> AppTile(a.name, a.iconUrl, a.likeCount, a.workingPct, Modifier.returnFocusTarget(a.id)) { onOpenApp(a.id) } }
    }
}

/**
 * Categories: a card per category with apps in it; choosing one shows its apps.
 * The chosen category is kept by the caller, so Back from an app returns to it.
 */
@Composable
fun CategoriesScreen(onOpenApp: (String) -> Unit, chosen: String?, onChoose: (String?) -> Unit) {
    val vm: CatalogVm = viewModel()
    vm.error?.let { Message(it); return }
    val groups = remember(vm.apps) { byCategory(vm.apps) { it.tags } }
    val current = groups.firstOrNull { it.first.name == chosen }
    // Keep the highlight in the content: the first app when a category opens,
    // and the category's own card when Back returns to the list.
    val focus = LocalReturnFocus.current
    androidx.activity.compose.BackHandler(enabled = current != null) { focus.value = "cat-$chosen"; onChoose(null) }
    if (current == null) {
        if (vm.loaded && groups.isEmpty()) { Message("No categories yet."); return }
        LazyVerticalGrid(GridCells.Fixed(3), contentPadding = PaddingValues(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            items(groups, key = { it.first.name }) { (c, apps) ->
                GlassSurface({ focus.value = apps.first().id; onChoose(c.name) }, Modifier.fillMaxWidth().returnFocusTarget("cat-" + c.name), shape = RoundedCornerShape(22.px)) {
                    Column(Modifier.padding(24.px), verticalArrangement = Arrangement.spacedBy(10.px)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.px)) {
                            apps.take(4).forEach { AppIcon(it.iconUrl, it.name, 44.px, radius = 12.px) }
                        }
                        Text(c.label, style = grotesk(26, 700, tracking = -0.01f), maxLines = 1)
                        Text("${c.blurb} · ${apps.size} ${if (apps.size == 1) "app" else "apps"}",
                            style = inter(15, 400, FsColors.TextDim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        return
    }
    val (c, apps) = current
    Column(verticalArrangement = Arrangement.spacedBy(14.px)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.px)) {
            Text(c.label, style = grotesk(40, 700, tracking = -0.02f))
            Text("${apps.size} ${if (apps.size == 1) "app" else "apps"} · Back for all categories", style = inter(15, 400, FsColors.TextFaint),
                modifier = Modifier.padding(bottom = 6.px))
        }
        LazyVerticalGrid(GridCells.Fixed(6), contentPadding = PaddingValues(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            items(apps, key = { it.id }) { a -> AppTile(a.name, a.iconUrl, a.likeCount, a.workingPct, Modifier.returnFocusTarget(a.id)) { onOpenApp(a.id) } }
        }
    }
}

@Composable
fun MyAppsScreen(onOpenApp: (String) -> Unit, onPopular: () -> Unit = {}, onEnterCode: () -> Unit = {}) {
    val vm: CatalogVm = viewModel(key = "myapps")
    val installed = vm.apps.mapNotNull { a -> vm.stateOf(a)?.let { a to it } }
    vm.error?.let { Message(it); return }
    if (vm.loaded && installed.isEmpty()) {
        Column(Modifier.fillMaxWidth().padding(top = 80.px), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.px)) {
            Text("Nothing here yet", style = grotesk(40, 700, tracking = -0.02f))
            Text("Apps you install from FreeSail show up here, with updates when there are any.",
                style = inter(17, 400, FsColors.TextDim))
            Row(horizontalArrangement = Arrangement.spacedBy(12.px), modifier = Modifier.padding(top = 8.px)) {
                FsButton("See what's popular", onPopular, kind = ButtonKind.Primary)
                FsButton("Enter a code", onEnterCode)
            }
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(installed, key = { it.first.id }) { (a, state) ->
            GlassSurface({ onOpenApp(a.id) }, Modifier.fillMaxWidth().returnFocusTarget(a.id)) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    AppIcon(a.iconUrl, a.name, 52.dp)
                    Text(a.name, style = FsType.Label, modifier = Modifier.weight(1f))
                    Text(
                        when (state) {
                            InstallState.SignedDifferently -> "Installed from another source"
                            InstallState.UpdateAvailable -> "Update available"
                            else -> "Installed"
                        },
                        style = if (state == InstallState.UpdateAvailable) FsType.Label.copy(color = FsColors.Accent) else FsType.Small,
                    )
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
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) { allowed = UnknownSources.allowed(context) }
    }
    val start = remember { FocusRequester() }
    val cont = remember { FocusRequester() }
    LaunchedEffect(allowed) { if (allowed) runCatching { cont.requestFocus() } }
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
            }, Modifier.focusRequester(cont), primary = allowed)
        }
    }
}
