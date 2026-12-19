package app.freesail.tv.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tag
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import app.freesail.tv.BuildConfig
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.util.shareLink
import app.freesail.tv.util.t
import kotlinx.coroutines.delay

@Composable
fun ShareDialog(code: String, appName: String, onClose: () -> Unit) {
    var ref by remember { mutableStateOf<String?>(null) }
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(code) {
        ref = runCatching { Services.api.recordShare(code) }.getOrNull()?.refCode
        ready = true
    }
    val link = shareLink(BuildConfig.SHARE_PAGE_URL, code, ref)
    val close = remember { FocusRequester() }

    FsDialogShell(onDismissRequest = onClose) {
        Crossfade(targetState = ready, animationSpec = FsMotion.fastEffects(), label = "shareQr") { isReady ->
            if (isReady) {
                Box(Modifier.size(300.px).clip(FsShapes.Card).background(Color.White).padding(20.px)) {
                    QrCodeImage(link, Modifier.fillMaxSize())
                }
            } else {
                Box(Modifier.size(300.px), contentAlignment = Alignment.Center) {
                    FsSkeletonBox(Modifier.fillMaxSize(), FsShapes.Card)
                    FsContainedLoadingIndicator(size = 56.px)
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.px)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.px)) {
                Icon(Icons.Rounded.Share, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(18.px))
                Text(t(R.string.share), style = FsType.Eyebrow)
            }
            Text(appName, style = grotesk(40, 700, tracking = -0.02f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t(R.string.share_text), style = FsType.Body)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
                Text(t(R.string.tell_code), style = FsType.Small.copy(color = FsColors.TextDim))
                Row(
                    Modifier.clip(FsShapes.Pill).background(FsColors.SurfaceContainerHigh).padding(horizontal = 14.px, vertical = 6.px),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.px),
                ) {
                    Icon(Icons.Rounded.Tag, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(20.px))
                    Text(code, style = grotesk(28, 700, tracking = 0.08f))
                }
            }
            FsButton(t(R.string.close), onClose, Modifier.padding(top = 6.px).focusRequester(close), icon = Icons.Rounded.Close)
        }
    }
    LaunchedEffect(Unit) { delay(50); runCatching { close.requestFocus() } }
}
