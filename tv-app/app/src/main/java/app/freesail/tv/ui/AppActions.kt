package app.freesail.tv.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.freesail.tv.R
import app.freesail.tv.data.AppEvent
import app.freesail.tv.install.InstallState
import app.freesail.tv.install.Installed
import app.freesail.tv.install.Uninstall
import app.freesail.tv.install.installState
import app.freesail.tv.util.t
import app.freesail.tv.Services

/** What's on this TV, from the installed-app index: re-checked whenever any app is installed or removed. */
@Composable
fun rememberInstallState(packageName: String, versionCode: Long, cert: String): InstallState {
    val index = Services.installed.index
    return remember(packageName, versionCode, cert, index) {
        installState(Services.installed.info(packageName), versionCode, cert)
    }
}

/** Install, Update or Open, whichever fits. Used where an app is in the spotlight (Home, Leaderboard). */
@Composable
fun MainActionButton(
    appId: String, packageName: String, state: InstallState, onInstall: () -> Unit,
    modifier: Modifier = Modifier, sizePx: Int = 16, padH: Int = 24,
) {
    val context = LocalContext.current
    when (state) {
        InstallState.NotInstalled -> FsButton(t(R.string.install), onInstall, modifier, kind = ButtonKind.Primary, icon = Icons.Rounded.Download, sizePx = sizePx, padH = padH)
        InstallState.UpdateAvailable -> FsButton(t(R.string.update), onInstall, modifier, kind = ButtonKind.Primary, icon = Icons.Rounded.SystemUpdate, sizePx = sizePx, padH = padH)
        InstallState.UpToDate, InstallState.SignedDifferently -> FsButton(
            t(R.string.open),
            { Installed.launchIntent(context, packageName)?.let { runCatching { context.startActivity(it) }.onSuccess { Services.count(AppEvent.Open, appId) } } },
            modifier,
            kind = ButtonKind.Primary,
            icon = Icons.AutoMirrored.Rounded.OpenInNew,
            sizePx = sizePx,
            padH = padH,
        )
    }
}

/** Shown only for installed apps that can be removed. */
@Composable
fun UninstallButton(packageName: String, state: InstallState, modifier: Modifier = Modifier, sizePx: Int = 16, padH: Int = 20) {
    val context = LocalContext.current
    if (state == InstallState.NotInstalled || !Uninstall.possible(context, packageName)) return
    FsButton(t(R.string.uninstall), { Uninstall.start(context, packageName) }, modifier, kind = ButtonKind.Ghost, icon = Icons.Rounded.DeleteOutline, sizePx = sizePx, padH = padH)
}
