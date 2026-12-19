package app.freesail.tv.ui

import app.freesail.tv.R
import app.freesail.tv.util.t
import app.freesail.tv.util.Lang
import androidx.compose.foundation.layout.FlowRow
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
import app.freesail.tv.install.UnknownSources
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import app.freesail.tv.ui.components.FsButton
import app.freesail.tv.ui.components.ButtonKind

// =============================================================== Settings

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val up = Services.updates
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    var confirmReset by remember { mutableStateOf(false) }

    // "Install apps" permission can change in Android settings while we're away: re-read on return.
    var allowed by remember { mutableStateOf(UnknownSources.allowed(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { allowed = UnknownSources.allowed(context) }
    }
    // A failed self-update (also one from before a restart) shows below; once seen, it's forgotten.
    LaunchedEffect(up.message, up.failed) { if (up.message != null && up.failed) up.failureShown() }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(48.px)) {
        Column(Modifier.widthIn(max = 380.px), verticalArrangement = Arrangement.spacedBy(12.px)) {
            Text(t(R.string.settings).uppercase(Lang.locale), style = inter(13, 600, FsColors.Accent))
            Text(t(R.string.settings), style = grotesk(52, 700, tracking = -0.02f))
            Text("FreeSail ${up.installedName}", style = inter(17, 400, FsColors.TextDim))
            Text(
                t(R.string.no_hosting),
                style = inter(15, 400, FsColors.TextFaint, lineHeight = 1.5f),
            )
            Text(t(R.string.open_source), style = inter(15, 400, FsColors.TextFaint, lineHeight = 1.5f))
            Text("github.com/gitzero-io/FreeSail", style = inter(15, 500, FsColors.TextNav), maxLines = 1)
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 40.px),
            verticalArrangement = Arrangement.spacedBy(18.px),
        ) {
            // ---- Updates
            Section(t(R.string.updates)) {
                val u = up.available
                val status = when {
                    up.progress != null -> t(R.string.upd_downloading, u?.versionName.orEmpty(), ((up.progress ?: 0f) * 100).toInt())
                    up.checking -> t(R.string.upd_checking)
                    u != null -> t(R.string.upd_available, u.versionName) + (if (u.notes.isNotBlank()) " ${u.notes}" else "")
                    else -> up.message ?: t(R.string.upd_have, up.installedName)
                }
                Text(status, style = inter(16, 400, if (u != null) FsColors.Text else FsColors.TextDim, lineHeight = 1.5f))
                up.progress?.let { FreeSailWaveProgress(it, Modifier.widthIn(max = 520.px).fillMaxWidth()) }
                up.message?.takeIf { u != null }?.let {
                    Text(it, style = inter(15, 400, if (up.failed) FsColors.Broken else FsColors.TextNav, lineHeight = 1.4f))
                }
                // "Check for updates" becomes "Update now", and "Later" goes away once pressed: focus moves to the main button.
                Row(Modifier.keepFocus((u != null) to up.highlight, first), horizontalArrangement = Arrangement.spacedBy(12.px)) {
                    if (u != null) {
                        // While downloading, the same button cancels: press once to arm, again to confirm.
                        val downloading = up.progress != null
                        var armed by remember { mutableStateOf(false) }
                        LaunchedEffect(armed) { if (armed) { delay(3_000); armed = false } }
                        FsButton(
                            when { !downloading -> t(R.string.update_now); armed -> t(R.string.press_again_cancel); else -> t(R.string.cancel) },
                            {
                                when {
                                    !downloading -> scope.launch { up.update() }
                                    armed -> { armed = false; up.cancel() }
                                    else -> armed = true
                                }
                            },
                            Modifier.focusRequester(first),
                            kind = if (downloading) ButtonKind.Tonal else ButtonKind.Primary,
                        )
                        if (up.highlight) FsButton(t(R.string.later), up::later, kind = ButtonKind.Ghost)
                    } else {
                        FsButton(t(R.string.check_updates), { scope.launch { up.check() } }, Modifier.focusRequester(first), enabled = !up.checking)
                    }
                    FsButton(
                        t(if (up.autoCheck) R.string.auto_on else R.string.auto_off),
                        { up.changeAutoCheck(!up.autoCheck) }, kind = ButtonKind.Ghost,
                    )
                }
                Text(
                    t(R.string.upd_note),
                    style = inter(13, 400, FsColors.TextFaint, lineHeight = 1.45f),
                )
            }

            // ---- Language
            Section(t(R.string.language)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.px), verticalArrangement = Arrangement.spacedBy(12.px)) {
                    (listOf<Pair<String?, String>>(null to t(R.string.language_system)) + Lang.CHOICES).forEach { (tag, name) ->
                        FsButton(name, { Lang.choose(tag) }, sizePx = 15, padH = 20,
                            kind = if (Lang.chosen == tag) ButtonKind.Primary else ButtonKind.Tonal)
                    }
                }
            }

            // ---- Installing apps
            Section(t(R.string.installing_apps)) {
                Text(
                    if (allowed) t(R.string.allowed_yes)
                    else t(R.string.allowed_no),
                    style = inter(16, 400, if (allowed) FsColors.Accent else FsColors.TextDim, lineHeight = 1.5f),
                )
                FsButton(if (allowed) t(R.string.open_android_settings) else t(R.string.allow_android_settings), { UnknownSources.openSettings(context) },
                    kind = if (allowed) ButtonKind.Tonal else ButtonKind.Primary)
            }

            // ---- This TV / reset
            Section(t(R.string.this_tv)) {
                Text(
                    t(R.string.this_tv_text),
                    style = inter(16, 400, FsColors.TextDim, lineHeight = 1.5f),
                )
                if (!confirmReset) {
                    FsButton(t(R.string.reset_data), { confirmReset = true }, kind = ButtonKind.Ghost)
                } else {
                    val cancel = remember { FocusRequester() }
                    Text(
                        t(R.string.reset_confirm),
                        style = inter(15, 500, FsColors.Broken, lineHeight = 1.5f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.px)) {
                        FsButton(t(R.string.cancel), { confirmReset = false }, Modifier.focusRequester(cancel))
                        FsButton(t(R.string.erase_close), { resetAppData(context) }, kind = ButtonKind.Ghost)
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
