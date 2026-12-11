package app.freesail.tv.ui

import app.freesail.tv.R
import app.freesail.tv.util.t
import app.freesail.tv.util.Lang
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import app.freesail.tv.BuildConfig
import app.freesail.tv.Services
import app.freesail.tv.util.shareLink
import kotlinx.coroutines.delay

/**
 * "Share" on the TV (SPEC §4.9): a QR code to the app's share page, so the
 * person can send it from their phone. Typing on a remote is slow, so there's
 * nothing to type here. A Dialog keeps the remote's focus inside the card and
 * closes on Back.
 */
@Composable
fun ShareDialog(code: String, appName: String, onClose: () -> Unit) {
    // Counting the share also gives this TV's referral code for the link. If that fails
    // (offline, rate limit), the link still works, just without referral credit.
    var ref by remember { mutableStateOf<String?>(null) }
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(code) {
        ref = runCatching { Services.api.recordShare(code) }.getOrNull()?.refCode
        ready = true
    }
    val link = shareLink(BuildConfig.SHARE_PAGE_URL, code, ref)
    val close = remember { FocusRequester() }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
            Row(
                Modifier.width(980.px).glass(RoundedCornerShape(32.px), FsColors.Background.copy(alpha = 0.97f), FsColors.HeroBorder)
                    .padding(40.px),
                horizontalArrangement = Arrangement.spacedBy(40.px),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(300.px).clip(RoundedCornerShape(22.px)).background(Color.White).padding(20.px)) {
                    // Wait for the referral code so the QR doesn't change under the camera.
                    if (ready) QrCodeImage(link, Modifier.fillMaxSize())
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.px)) {
                    Text(t(R.string.share).uppercase(Lang.locale), style = inter(13, 600, FsColors.Accent))
                    Text(appName, style = grotesk(40, 700, tracking = -0.02f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        t(R.string.share_text),
                        style = inter(16, 400, FsColors.TextDim, lineHeight = 1.5f),
                    )
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.px)) {
                        Text(t(R.string.tell_code), style = inter(15, 400, FsColors.TextDim))
                        Text(code, style = grotesk(34, 700, tracking = 0.08f))
                    }
                    FsButton(t(R.string.close), onClose, Modifier.padding(top = 6.px).focusRequester(close))
                }
            }
        }
        LaunchedEffect(Unit) { delay(50); runCatching { close.requestFocus() } }
    }
}
