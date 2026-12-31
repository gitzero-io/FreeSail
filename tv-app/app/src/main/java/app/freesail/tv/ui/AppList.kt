package app.freesail.tv.ui

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.data.AppSummary
import app.freesail.tv.util.Loader
import app.freesail.tv.util.t
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** On My apps: this TV's list as a code for another TV (decision 0040). [apps]: the catalog ids installed here. */
@Composable
internal fun ShareAppList(apps: List<String>) {
    var open by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    RestoreFocusOnClose(open, focus)
    val code = Services.appList.code
    FsButton(
        if (code == null) t(R.string.app_list_share) else t(R.string.app_list_shared, code),
        { open = true },
        Modifier.focusRequester(focus).testTag("share-app-list"),
        icon = Icons.Rounded.Share,
        compact = true,
    )
    if (open) AppListDialog(code, start = { Services.appList.start(apps) }, stop = { Services.appList.stop() }, onClose = { open = false })
}

@Composable
internal fun AppListDialog(code: String?, start: suspend () -> Unit, stop: suspend () -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    // The same button before and after: focus is lost when its button is removed.
    val first = remember { FocusRequester() }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val run = { what: suspend () -> Unit ->
        if (!busy) {
            busy = true
            failed = false
            scope.launch {
                try { what() } catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true }
                busy = false
            }
        }
    }
    FsDialogShell(onDismissRequest = onClose, width = 760.px) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.px)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.px)) {
                Icon(Icons.Rounded.Share, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(18.px))
                Text(t(R.string.app_list_share), style = FsType.Eyebrow)
            }
            if (code != null) Text(code, style = grotesk(56, 700))
            Text(t(if (code == null) R.string.app_list_text else R.string.app_list_how), style = FsType.Body)
            if (failed) Text(t(R.string.save_failed), style = FsType.Label.copy(color = FsColors.Warning))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm), verticalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
                FsButton(
                    t(if (code == null) R.string.app_list_start else R.string.close),
                    { if (code == null) run(start) else onClose() },
                    Modifier.focusRequester(first).testTag("app-list-first"),
                )
                if (code == null) FsButton(t(R.string.close), onClose, kind = ButtonKind.Ghost, icon = Icons.Rounded.Close)
                else FsButton(t(R.string.app_list_stop), { runCatching { first.requestFocus() }; run(stop) }, Modifier.testTag("app-list-stop"), kind = ButtonKind.Ghost)
            }
        }
    }
    LaunchedEffect(Unit) { delay(50); runCatching { first.requestFocus() } }
}

/** Belongs to the page (RouteStack). */
class AppListVm(app: Application) : AndroidViewModel(app) {
    private var id = ""
    val apps = Loader(viewModelScope, { OFFLINE }) { Services.catalog.appList(id) }
    fun open(list: String) { if (id != list) { id = list; apps.load() } }
}

/** The apps of another TV, from its code: the ones missing here first, one press from installing. */
@Composable
fun AppListScreen(id: String, onOpenApp: (String) -> Unit, onInstall: (String) -> Unit, onBack: () -> Unit) {
    val vm: AppListVm = viewModel()
    LaunchedEffect(id) { vm.open(id) }
    Loaded(
        loader = vm.apps,
        skeleton = { FsLoadingList(5, 84.px) },
        isEmpty = { it.isEmpty() },
        emptyRecovery = { RecoveryConfig(icon = Icons.Rounded.Apps, title = t(R.string.app_list_title), body = t(R.string.app_list_gone), primaryAction = RecoveryAction(t(R.string.enter_a_code), Icons.Rounded.Dialpad, onBack)) },
    ) { apps -> AppListRows(apps, { Services.installed.info(it.packageName) != null }, onOpenApp, onInstall) }
}

@Composable
internal fun AppListRows(apps: List<AppSummary>, isHere: (AppSummary) -> Boolean, onOpenApp: (String) -> Unit, onInstall: (String) -> Unit) {
    // The order stays while apps are installed one after another, so the next one is where it was.
    val order = remember(apps) { apps.sortedBy(isHere) }
    val first = remember { FocusRequester() }
    // Back from an app, its own row takes focus instead (ReturnFocusScope).
    val returning = LocalReturnFocus.current.value.let { id -> apps.any { it.id == id } }
    LaunchedEffect(Unit) { if (!returning) { delay(50); runCatching { first.requestFocus() } } }
    Column(verticalArrangement = Arrangement.spacedBy(FsSpacing.Md)) {
        Row(horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Apps, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(28.px))
            Text(t(R.string.app_list_title), style = FsType.Title)
            Text(t(R.string.app_list_count, apps.count(isHere), apps.size), style = FsType.Small)
        }
        LazyColumn(
            modifier = Modifier.focusRequester(first).focusRestorer().topBarDownTarget(),
            contentPadding = PaddingValues(start = 4.px, top = 4.px, end = 4.px, bottom = FsSpacing.ScreenBottom),
            verticalArrangement = Arrangement.spacedBy(FsSpacing.Sm),
        ) {
            items(order, key = { it.id }) { a ->
                val here = isHere(a)
                AppRow(a, { if (here) onOpenApp(a.id) else onInstall(a.id) }) {
                    if (here) FsStatusBadge(t(R.string.installed), FsColors.SurfaceContainerHigh, FsColors.TextNav, icon = Icons.Rounded.CheckCircle)
                    else FsStatusBadge(t(R.string.install), FsColors.PrimaryContainer, FsColors.OnPrimaryContainer, icon = Icons.Rounded.Download)
                }
            }
        }
    }
}
