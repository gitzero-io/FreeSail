package app.freesail.tv.ui

import android.app.Application
import android.os.Build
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Text
import app.freesail.tv.Services
import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.Report
import app.freesail.tv.install.ApkInstaller
import app.freesail.tv.install.HashMismatchException
import app.freesail.tv.install.InstallEvents
import app.freesail.tv.install.InstallResult
import app.freesail.tv.install.InstallState
import app.freesail.tv.install.Installed
import app.freesail.tv.install.UnknownSources
import app.freesail.tv.install.installState
import app.freesail.tv.util.describePermissions
import app.freesail.tv.util.shortCert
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
                    if (d == null) { error = "This app isn't available."; return@onSuccess }
                    detail = d
                    refreshInstalled()
                    reports = runCatching { Services.api.recentReports(id) }.getOrDefault(emptyList())
                    liked = runCatching { Services.api.isLiked(id) }.getOrDefault(false)
                }
                .onFailure { error = "Can't reach FreeSail right now. Check the TV's internet connection." }
        }
    }

    fun refreshInstalled() {
        val d = detail ?: return
        val v = d.latest ?: return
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
                progress = Progress.Failed(e.message ?: "Download failed.")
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
                .onSuccess { reported = "Thanks! Your report was saved." }
                .onFailure { reported = "Couldn't save your report. Try again later." }
        }
    }

    /** Install progress is per screen; clear it when the user leaves a failed install. */
    fun clearFailure() { if (progress is Progress.Failed) progress = Progress.Idle }
}

@Composable
fun AppScreen(appId: String, needsSetup: () -> Unit) {
    val vm: AppVm = viewModel(key = "app-$appId")
    val context = LocalContext.current
    LaunchedEffect(appId) { vm.load(appId) }
    // Coming back from Android's installer dialog or Settings: re-check what's installed.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshInstalled() }

    vm.error?.let { Message(it); return }
    val d = vm.detail ?: run { Message("Loading…"); return }
    val v = d.latest
    val primaryFocus = remember { FocusRequester() }
    // The main button changes (Install -> Downloading -> Open); keep focus on it so it never jumps to the nav.
    LaunchedEffect(d.id, vm.state, vm.progress::class) { runCatching { primaryFocus.requestFocus() } }

    LazyColumn(contentPadding = PaddingValues(horizontal = 48.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().glass().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                AppIcon(d.iconUrl, d.name, 88.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(d.name, style = FsType.Hero)
                        CodeBadge(d.shortCode)
                    }
                    Text(listOfNotNull(d.developerName.ifBlank { null }, v?.versionName?.let { "v$it" }).joinToString(" · "), style = FsType.Small)
                    d.modifiedOf?.let { Text("Modified version of ${it.name}${it.shortCode?.let { c -> " ($c)" } ?: ""}", style = FsType.Label.copy(color = FsColors.Accent)) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Likes(d.likeCount); WorkingBar(d.workingPct)
                    }
                    InstallRow(vm, d, primaryFocus) {
                        if (!UnknownSources.allowed(context)) needsSetup() else vm.install()
                    }
                }
            }
        }
        if (d.previewUrls.isNotEmpty() || d.coverUrl != null) item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(listOfNotNull(d.coverUrl) + d.previewUrls) { url ->
                    AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.width(320.dp).height(180.dp).glass())
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f).glass().padding(28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("About", style = FsType.Heading)
                    Text(d.description.ifBlank { "No description." }, style = FsType.Body)
                    if (d.tags.isNotEmpty()) Text(d.tags.joinToString("  ·  "), style = FsType.Small)
                }
                if (v != null) TrustPanel(d, Modifier.weight(1f))
            }
        }
        item {
            Column(Modifier.fillMaxWidth().glass().padding(28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Is it working?", style = FsType.Heading)
                WorkingBar(d.workingPct, width = 320.dp)
                if (vm.state != InstallState.NotInstalled && vm.state != InstallState.SignedDifferently && v != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        FsButton("It works", { vm.report(true) })
                        FsButton("It's broken", { vm.report(false) })
                        vm.reported?.let { Text(it, style = FsType.Small) }
                    }
                } else Text("Install the app to report whether it works on your TV.", style = FsType.Small)
                vm.reports.forEach { r ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(if (r.kind == "working") FsColors.Working else FsColors.Broken))
                        Text(listOfNotNull(r.deviceModel, r.androidSdk?.let { "API $it" }, r.versionName?.let { "v$it" }).joinToString(" · "), style = FsType.Body)
                        r.note?.let { Text("“$it”", style = FsType.Small) }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstallRow(vm: AppVm, d: AppDetail, focus: FocusRequester, onInstall: () -> Unit) {
    val context = LocalContext.current
    val v = d.latest
    val tooNew = v?.minSdk?.let { it > Build.VERSION.SDK_INT } == true
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        val main = Modifier.focusRequester(focus)
        when {
            v == null -> Text("No download available.", style = FsType.Small)
            tooNew -> Text("Needs a newer Android version than this TV has (API ${v.minSdk}).", style = FsType.Label)
            else -> when (val p = vm.progress) {
                is Progress.Downloading -> {
                    FsButton("Downloading ${(p.fraction * 100).toInt()}%", {}, main)
                    Box(Modifier.width(200.dp).height(6.dp).clip(CircleShape).background(FsColors.Glass)) {
                        Box(Modifier.fillMaxWidth(p.fraction).fillMaxHeight().background(FsColors.Accent))
                    }
                }
                Progress.Installing -> FsButton("Verified ✓ Installing…", {}, main)
                else -> when (vm.state) {
                    InstallState.NotInstalled -> FsButton("Install", onInstall, main, primary = true)
                    InstallState.UpdateAvailable -> {
                        FsButton("Update available", onInstall, main, primary = true)
                        OpenButton(context, d.packageName)
                    }
                    InstallState.UpToDate -> OpenButton(context, d.packageName, main)
                    InstallState.SignedDifferently -> {
                        OpenButton(context, d.packageName, main)
                        Text("Installed copy is from another source, so FreeSail can't update it.", style = FsType.Small)
                    }
                }
            }
        }
        FsButton(if (vm.liked) "♥ Liked" else "♡ Like", vm::toggleLike)
    }
    (vm.progress as? Progress.Failed)?.let { Text(it.message, style = FsType.Label.copy(color = FsColors.Accent)) }
}

@Composable
private fun OpenButton(context: android.content.Context, pkg: String, modifier: Modifier = Modifier) {
    Installed.launchIntent(context, pkg)?.let { intent ->
        FsButton("Open", { context.startActivity(intent) }, modifier, primary = true)
    }
}

/** Trust check (SPEC §4.8): what the app can do, where it came from, and the scan result. */
@Composable
private fun TrustPanel(d: AppDetail, modifier: Modifier) {
    val v = d.latest ?: return
    Column(modifier.glass().padding(28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Trust check", style = FsType.Heading)
        Text(
            when (v.scanStatus) {
                "clean" -> "Malware scan: no problems found"
                "flagged" -> "Malware scan: flagged by scanners"
                "pending" -> "Malware scan: in progress"
                else -> "Malware scan: not scanned yet"
            },
            style = FsType.Label,
        )
        Text("Signed by ${shortCert(d.certSha256)}", style = FsType.Small)
        Text("File SHA-256 ${shortCert(v.fileSha256)} — checked after download", style = FsType.Small)
        val perms = describePermissions(v.permissions)
        if (perms.isEmpty()) Text("Asks for no special permissions.", style = FsType.Body)
        perms.take(8).forEach { p ->
            Text((if (p.sensitive) "• " else "· ") + p.text, style = if (p.sensitive) FsType.Label else FsType.Body)
        }
        if (perms.size > 8) Text("and ${perms.size - 8} more", style = FsType.Small)
    }
}
