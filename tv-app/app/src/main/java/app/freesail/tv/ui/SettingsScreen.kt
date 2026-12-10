package app.freesail.tv.ui

import android.app.ActivityManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.tv.material3.Text
import app.freesail.tv.Services
import app.freesail.tv.install.InstallEvents
import app.freesail.tv.install.InstallResult
import app.freesail.tv.install.UnknownSources
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// =============================================================== Settings

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val up = Services.updates
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    var confirmReset by remember { mutableStateOf(false) }
    var installNote by remember { mutableStateOf<String?>(null) }

    // "Install apps" permission can change in Android settings while we're away: re-read on return.
    var allowed by remember { mutableStateOf(UnknownSources.allowed(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { allowed = UnknownSources.allowed(context) }
    }
    // A self-update the user cancels in Android's dialog reports back here.
    LaunchedEffect(Unit) {
        InstallEvents.results.collect { if (it is InstallResult.Failure) installNote = it.message }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(48.px)) {
        Column(Modifier.widthIn(max = 380.px), verticalArrangement = Arrangement.spacedBy(12.px)) {
            Text("SETTINGS", style = inter(13, 600, FsColors.Accent))
            Text("Settings", style = grotesk(52, 700, tracking = -0.02f))
            Text("FreeSail ${up.installedName}", style = inter(17, 400, FsColors.TextDim))
            Text(
                "FreeSail lists and installs apps. It doesn't host or stream any videos, films or TV.",
                style = inter(15, 400, FsColors.TextFaint, lineHeight = 1.5f),
            )
            Text("Free and open source (MIT licence):", style = inter(15, 400, FsColors.TextFaint, lineHeight = 1.5f))
            Text("github.com/gitzero-io/FreeSail", style = inter(15, 500, FsColors.TextNav), maxLines = 1)
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 40.px),
            verticalArrangement = Arrangement.spacedBy(18.px),
        ) {
            // ---- Updates
            Section("Updates") {
                val u = up.available
                val status = when {
                    up.progress != null -> "Downloading FreeSail ${u?.versionName}… ${((up.progress ?: 0f) * 100).toInt()}%"
                    up.checking -> "Checking…"
                    u != null -> "FreeSail ${u.versionName} is available." + (if (u.notes.isNotBlank()) " ${u.notes}" else "")
                    else -> up.message ?: "You have FreeSail ${up.installedName}."
                }
                Text(status, style = inter(16, 400, if (u != null) FsColors.Text else FsColors.TextDim, lineHeight = 1.5f))
                installNote?.let { Text(it, style = inter(15, 400, FsColors.Broken, lineHeight = 1.4f)) }
                up.message?.takeIf { u != null && installNote == null }?.let {
                    Text(it, style = inter(15, 400, if (up.failed) FsColors.Broken else FsColors.TextNav, lineHeight = 1.4f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.px)) {
                    if (u != null) {
                        FsButton("Update now", { installNote = null; scope.launch { up.update() } }, Modifier.focusRequester(first),
                            kind = ButtonKind.Primary, enabled = up.progress == null)
                        if (up.highlight) FsButton("Later", up::later, kind = ButtonKind.Ghost)
                    } else {
                        FsButton("Check for updates", { scope.launch { up.check() } }, Modifier.focusRequester(first), enabled = !up.checking)
                    }
                    FsButton(
                        "Check automatically: " + if (up.autoCheck) "On" else "Off",
                        { up.changeAutoCheck(!up.autoCheck) }, kind = ButtonKind.Ghost,
                    )
                }
                Text(
                    "Updates are checked once a day. Each one is checked against its published fingerprint and FreeSail's signing key before it installs.",
                    style = inter(13, 400, FsColors.TextFaint, lineHeight = 1.45f),
                )
            }

            // ---- Installing apps
            Section("Installing apps") {
                Text(
                    if (allowed) "✓ FreeSail is allowed to install apps."
                    else "FreeSail isn't allowed to install apps yet. Android asks you to turn this on once.",
                    style = inter(16, 400, if (allowed) FsColors.Accent else FsColors.TextDim, lineHeight = 1.5f),
                )
                FsButton(if (allowed) "Open Android settings" else "Allow in Android settings", { UnknownSources.openSettings(context) },
                    kind = if (allowed) ButtonKind.Secondary else ButtonKind.Primary)
            }

            // ---- This TV / reset
            Section("This TV") {
                Text(
                    "There's no sign-in. Your likes, reports and the apps you post are linked to a FreeSail account that lives only on this TV.",
                    style = inter(16, 400, FsColors.TextDim, lineHeight = 1.5f),
                )
                if (!confirmReset) {
                    FsButton("Reset app data", { confirmReset = true }, kind = ButtonKind.Ghost)
                } else {
                    val cancel = remember { FocusRequester() }
                    Text(
                        "Erase everything FreeSail keeps on this TV? It starts again with a new account, so you can't undo your old likes or manage apps you posted from this TV. " +
                            "Apps you installed stay installed. FreeSail closes; open it again to start fresh.",
                        style = inter(15, 500, FsColors.Broken, lineHeight = 1.5f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.px)) {
                        FsButton("Cancel", { confirmReset = false }, Modifier.focusRequester(cancel))
                        FsButton("Erase and close", { resetAppData(context) }, kind = ButtonKind.Ghost)
                    }
                    // Land on Cancel, so a stray press of OK doesn't erase anything.
                    LaunchedEffect(Unit) { delay(50); runCatching { cancel.requestFocus() } }
                }
            }
        }
    }
    LaunchedEffect(Unit) { delay(50); runCatching { first.requestFocus() } }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(24.px), FsColors.Glass, FsColors.GlassBorder).padding(26.px),
        verticalArrangement = Arrangement.spacedBy(14.px),
    ) {
        Text(title, style = grotesk(24, 700))
        content()
    }
}

/**
 * Android's own "Clear data" for this app: settings, the TV's account, caches.
 * The system stops FreeSail straight after, which is why the screen says it closes.
 */
private fun resetAppData(context: Context) {
    (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).clearApplicationUserData()
}
