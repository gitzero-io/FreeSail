package app.freesail.tv.ui

import android.app.Application
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Text
import app.freesail.tv.BuildConfig
import app.freesail.tv.Services
import app.freesail.tv.data.Pairing
import app.freesail.tv.data.PairingStatus
import app.freesail.tv.util.pairingLink
import app.freesail.tv.util.spacedCode
import app.freesail.tv.util.typeableAddress
import io.nayuki.qrcodegen.QrCode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// =============================================================== Post an app (design 4)

/**
 * Starts a pairing, then watches it: a phone scanning the QR (or typing the
 * code) can post as this TV. Unused codes expire after 15 minutes; a fresh
 * one is fetched automatically while this screen is open.
 */
class PostVm(app: Application) : AndroidViewModel(app) {
    var pairing by mutableStateOf<Pairing?>(null); private set
    var status by mutableStateOf<PairingStatus?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    private var job: Job? = null

    init { restart() }

    fun restart() {
        job?.cancel()
        pairing = null; status = null; error = null
        job = viewModelScope.launch {
            while (isActive) {
                val started = runCatching { Services.api.startPostPairing() }
                started.onFailure {
                    error = if (it.message.orEmpty().contains("pairing_rate_limited"))
                        "You've asked for a lot of codes today. Try again tomorrow." else OFFLINE
                }
                pairing = started.getOrNull() ?: return@launch
                status = null
                // Poll until a post is published, the session ends, or the code expires unused.
                while (isActive) {
                    delay(3_000)
                    val s = runCatching { Services.api.postPairingStatus() }.getOrNull() ?: continue
                    status = s
                    if (s.postStatus != null && s.postStatus != "draft") return@launch
                    if (s.expired) break
                }
                if (status?.claimed == true) return@launch // phone session ran out (2 hours): let them restart
            }
        }
    }
}

@Composable
fun PostScreen() {
    val vm: PostVm = viewModel()
    val focus = remember { FocusRequester() }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(48.px), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(26.px)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.px)) {
                Text("POST AN APP", style = inter(13, 600, FsColors.Accent))
                Text("Share your app in about a minute", style = grotesk(52, 700, tracking = -0.02f, lineHeight = 1.05f))
                Text(
                    "Typing on a remote is slow, so you post from your phone. Paste the APK link and we fill in the rest.",
                    style = inter(17, 400, FsColors.TextDim, lineHeight = 1.5f), modifier = Modifier.widthIn(max = 560.px),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(14.px)) {
                Step(1, "Scan the code with your phone camera")
                Step(2, "Paste the APK link or GitHub repo. Name, icon and version come from the APK")
                Step(3, "Check the preview and publish. You get a short code")
            }
        }

        Column(
            Modifier.width(400.px).glass(RoundedCornerShape(28.px), FsColors.GlassHero, FsColors.HeroBorder).padding(30.px),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.px),
        ) {
            val p = vm.pairing
            val s = vm.status
            when {
                vm.error != null -> {
                    CardTitle("Couldn't get a code")
                    CardText(vm.error!!)
                    FsButton("Try again", vm::restart, Modifier.focusRequester(focus), kind = ButtonKind.Primary)
                }
                p == null -> CardText("Getting a code…")
                s?.postStatus != null && s.postStatus != "draft" -> {
                    val live = s.postStatus == "live"
                    CardTitle(when (s.postStatus) { "live" -> "${s.appName ?: "Your app"} is live"; "review" -> "Sent for review"; else -> "Not accepted" })
                    if (s.postStatus == "review") CardText("${s.appName ?: "Your app"} goes live after a quick check by a person.")
                    if (s.postStatus == "rejected") CardText("Your phone shows why.")
                    if (s.shortCode != null && (live || s.postStatus == "review")) {
                        Text("Its code", style = inter(15, 400, FsColors.TextDim))
                        Text(s.shortCode, style = grotesk(44, 700, tracking = 0.06f))
                    }
                    FsButton("Post another app", vm::restart, Modifier.focusRequester(focus), kind = ButtonKind.Primary)
                }
                s?.claimed == true && s.expired -> {
                    CardTitle("Session ended")
                    CardText("Phone sessions last 2 hours. Start again to post.")
                    FsButton("Start again", vm::restart, Modifier.focusRequester(focus), kind = ButtonKind.Primary)
                }
                s?.claimed == true -> {
                    Box(Modifier.size(72.px).clip(CircleShape).background(FsColors.Accent.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                        Text("✓", style = grotesk(34, 700, FsColors.Accent))
                    }
                    CardTitle("Phone connected")
                    CardText("Finish on your phone. This screen updates when you publish.")
                    FsButton("Use a different phone", vm::restart, Modifier.focusRequester(focus), kind = ButtonKind.Ghost)
                }
                else -> {
                    Box(Modifier.size(220.px).clip(RoundedCornerShape(20.px)).background(Color.White).padding(16.px)) {
                        QrCodeImage(pairingLink(BuildConfig.POST_PAGE_URL, p.token), Modifier.fillMaxSize())
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.px)) {
                        // Address on its own line so it never wraps in the middle.
                        Text("No camera? On any phone or computer, go to", style = inter(15, 400, FsColors.TextDim), textAlign = TextAlign.Center)
                        Text(typeableAddress(BuildConfig.POST_PAGE_URL), style = inter(16, 600), textAlign = TextAlign.Center, maxLines = 1)
                        Text("and enter", style = inter(15, 400, FsColors.TextDim), textAlign = TextAlign.Center)
                        Text(spacedCode(p.code), style = grotesk(34, 700, tracking = 0.18f))
                    }
                    Text(
                        "The code works for 15 minutes. Apps you post are linked to this TV.",
                        style = inter(13, 400, FsColors.TextFaint), textAlign = TextAlign.Center,
                    )
                    FsButton("New code", vm::restart, Modifier.focusRequester(focus), kind = ButtonKind.Ghost, sizePx = 14, padH = 20)
                }
            }
        }
    }
    // Take focus from the top bar so the remote lands on this screen's button.
    LaunchedEffect(vm.pairing, vm.status?.claimed, vm.status?.postStatus, vm.error) {
        delay(50); runCatching { focus.requestFocus() }
    }
}

@Composable
private fun Step(n: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.px), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.px).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
            Text("$n", style = inter(16, 700))
        }
        Text(text, style = inter(17, 400))
    }
}

@Composable private fun CardTitle(text: String) =
    Text(text, style = grotesk(28, 700), textAlign = TextAlign.Center)

@Composable private fun CardText(text: String) =
    Text(text, style = inter(15, 400, FsColors.TextDim, lineHeight = 1.45f), textAlign = TextAlign.Center)

/** Dark modules on the white box around it (QR codes need dark-on-light to scan). */
@Composable
fun QrCodeImage(text: String, modifier: Modifier = Modifier) {
    val qr = remember(text) { QrCode.encodeText(text, QrCode.Ecc.MEDIUM) }
    Canvas(modifier) {
        val cell = size.minDimension / qr.size
        for (y in 0 until qr.size) for (x in 0 until qr.size) {
            if (qr.getModule(x, y)) {
                // Slight overlap avoids hairline gaps between modules on some screens.
                drawRect(FsColors.Background, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
    }
}
