package app.freesail.tv.ui

import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.focusable
import android.app.Application
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import app.freesail.tv.BuildConfig
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.data.Pairing
import app.freesail.tv.data.PairingStatus
import app.freesail.tv.util.pairingLink
import app.freesail.tv.util.spacedCode
import app.freesail.tv.util.t
import app.freesail.tv.util.typeableAddress
import io.nayuki.qrcodegen.QrCode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// =============================================================== Post an app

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
                        t(R.string.too_many_codes) else OFFLINE
                }
                pairing = started.getOrNull() ?: return@launch
                status = null
                while (isActive) {
                    delay(3_000)
                    val s = runCatching { Services.api.postPairingStatus() }.getOrNull() ?: continue
                    status = s
                    if (s.postStatus != null && s.postStatus != "draft") return@launch
                    if (s.expired) break
                }
                if (status?.claimed == true) return@launch
            }
        }
    }
}

@Composable
fun PostScreen(onBack: () -> Unit) {
    val vm: PostVm = viewModel()
    PostContent(vm.pairing, vm.status, vm.error, vm::restart, onBack)
}

@Composable
internal fun PostContent(pairing: Pairing?, status: PairingStatus?, error: String?, onRestart: () -> Unit, onBack: () -> Unit) {
    val back = remember { FocusRequester() }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(FsSpacing.Xxl), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(26.px)) {
            FsButton(t(R.string.back_link), onBack, Modifier.focusRequester(back).testTag("post-back"), icon = Icons.AutoMirrored.Rounded.ArrowBack, compact = true)
            Column(verticalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.px)) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(24.px))
                    Text(t(R.string.post_eyebrow), style = FsType.Eyebrow)
                }
                Text(t(R.string.post_title), style = FsType.Display)
                Text(
                    t(R.string.post_text),
                    style = inter(17, 400, FsColors.TextDim, lineHeight = 1.5f),
                    modifier = Modifier.widthIn(max = 560.px),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(14.px)) {
                Step(1, t(R.string.post_s1))
                Step(2, t(R.string.post_s2))
                Step(3, t(R.string.post_s3))
            }
        }

        PostCard(pairing, status, error, back, onRestart)
    }
}

/** What the card shows; a new [phase] is a new card. */
internal data class PostCardState(val pairing: Pairing?, val status: PairingStatus?, val error: String?) {
    val phase: String
        get() = when {
            error != null -> "error"
            pairing == null -> "loading"
            status?.postStatus != null && status.postStatus != "draft" -> "result-${status.postStatus}"
            status?.claimed == true && status.expired -> "expired"
            status?.claimed == true -> "claimed"
            else -> "qr-${pairing.token}"
        }
}

/**
 * The card with the code, and what became of it. Every state keeps the remote's focus
 * in the card: while a new code loads the card itself has it, then the new button.
 */
@Composable
internal fun PostCard(pairing: Pairing?, status: PairingStatus?, error: String?, back: FocusRequester? = null, onRestart: () -> Unit) {
    val focus = remember { FocusRequester() }
    val card = PostCardState(pairing, status, error)

    Box(
        Modifier
            .width(400.px)
            .tonalCard(FsShapes.Hero, FsColors.SurfaceContainer)
            .padding(30.px)
            .topBarDownTarget(focus)
            .focusSlot(stateKey = card.phase, target = focus),
    ) {
        AnimatedContent(
            targetState = card,
            contentKey = { it.phase },
            transitionSpec = { fadeIn(FsMotion.fastEffects()) togetherWith fadeOut(FsMotion.fastEffects()) },
            label = "postCard",
        ) { shown ->
            // What this card was made for: one that fades out keeps its button (and the focus on it) until the next is there.
            val phase = shown.phase
            val p = shown.pairing
            val s = shown.status
            val actionFocus = if (phase == card.phase) {
                // Left goes to the Back button; without this the top bar is nearer.
                Modifier.focusRequester(focus).then(if (back != null) Modifier.focusProperties { left = back } else Modifier)
            } else {
                Modifier
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.px),
            ) {
                when {
                    phase == "error" -> {
                        CardTitle(t(R.string.no_code))
                        CardText(shown.error.orEmpty())
                        FsButton(t(R.string.try_again), onRestart, actionFocus, kind = ButtonKind.Primary, icon = Icons.Rounded.Refresh)
                    }
                    phase == "loading" || p == null -> {
                        // Holds the remote's focus until the new button is there.
                        FsSkeletonBox(actionFocus.focusable().testTag("post-loading").size(220.px), FsShapes.Tile)
                        FsContainedLoadingIndicator(size = 56.px)
                        CardText(t(R.string.getting_code))
                    }
                    s?.postStatus != null && s.postStatus != "draft" -> {
                        val live = s.postStatus == "live"
                        CardTitle(
                            when (s.postStatus) {
                                "live" -> t(R.string.app_is_live, s.appName ?: t(R.string.your_app))
                                "review" -> t(R.string.sent_review)
                                else -> t(R.string.not_accepted)
                            },
                        )
                        if (s.postStatus == "review") CardText(t(R.string.review_text, s.appName ?: t(R.string.your_app)))
                        if (s.postStatus == "rejected") CardText(t(R.string.phone_shows_why))
                        if (s.shortCode != null && (live || s.postStatus == "review")) {
                            Text(t(R.string.its_code), style = FsType.Small.copy(color = FsColors.TextDim))
                            Text(s.shortCode, style = grotesk(44, 700, tracking = 0.06f))
                        }
                        FsButton(t(R.string.post_another), onRestart, actionFocus, kind = ButtonKind.Primary, icon = Icons.Rounded.Add)
                    }
                    s?.claimed == true && s.expired -> {
                        CardTitle(t(R.string.session_ended))
                        CardText(t(R.string.session_text))
                        FsButton(t(R.string.start_again), onRestart, actionFocus, kind = ButtonKind.Primary, icon = Icons.Rounded.Refresh)
                    }
                    s?.claimed == true -> {
                        Box(Modifier.size(72.px).clip(CircleShape).background(FsColors.PrimaryContainer), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = FsColors.OnPrimaryContainer, modifier = Modifier.size(34.px))
                        }
                        CardTitle(t(R.string.phone_connected))
                        CardText(t(R.string.finish_phone))
                        FsButton(t(R.string.different_phone), onRestart, actionFocus, kind = ButtonKind.Ghost)
                    }
                    else -> {
                        Box(Modifier.size(220.px).clip(FsShapes.Tile).background(Color.White).padding(FsSpacing.Md)) {
                            QrCodeImage(pairingLink(BuildConfig.POST_PAGE_URL, p.token), Modifier.fillMaxSize())
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.px)) {
                            Text(t(R.string.no_camera), style = FsType.Small.copy(color = FsColors.TextDim), textAlign = TextAlign.Center)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.px)) {
                                Icon(Icons.Rounded.Link, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(16.px))
                                Text(typeableAddress(BuildConfig.POST_PAGE_URL), style = inter(16, 600), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(t(R.string.and_enter), style = FsType.Small.copy(color = FsColors.TextDim), textAlign = TextAlign.Center)
                            Text(spacedCode(p.code), style = FsType.Code)
                        }
                        Text(t(R.string.code_15), style = FsType.Small, textAlign = TextAlign.Center)
                        FsButton(t(R.string.new_code), onRestart, actionFocus, kind = ButtonKind.Ghost, icon = Icons.Rounded.Refresh, compact = true, padH = 18)
                    }
                }
            }
        }
    }
    }

@Composable
private fun Step(n: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(FsSpacing.Md), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.px).clip(CircleShape).background(FsColors.SurfaceContainerHigh), contentAlignment = Alignment.Center) {
            Text("$n", style = FsType.Button.copy(fontWeight = FontWeight(700), color = FsColors.Accent))
        }
        Text(text, style = inter(17, 400))
    }
}

@Composable private fun CardTitle(text: String) =
    Text(text, style = grotesk(28, 700), textAlign = TextAlign.Center)

@Composable private fun CardText(text: String) =
    Text(text, style = FsType.Small.copy(color = FsColors.TextDim), textAlign = TextAlign.Center)

@Composable
fun QrCodeImage(text: String, modifier: Modifier = Modifier) {
    val qr = remember(text) { QrCode.encodeText(text, QrCode.Ecc.MEDIUM) }
    Canvas(modifier) {
        val cell = size.minDimension / qr.size
        for (y in 0 until qr.size) for (x in 0 until qr.size) {
            if (qr.getModule(x, y)) {
                drawRect(FsColors.Background, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
    }
}
