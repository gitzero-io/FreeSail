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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import app.freesail.tv.data.MyReview
import app.freesail.tv.data.Pairing
import app.freesail.tv.util.pairingLink
import app.freesail.tv.util.spacedCode
import app.freesail.tv.util.t
import app.freesail.tv.util.typeableAddress
import kotlinx.coroutines.delay

/** Writing a note on this TV's own "Is it working?" report, from a phone. */
@Composable
fun NoteDialog(
    appName: String,
    versionId: String,
    reportId: String,
    oldNote: String?,
    onSaved: (String?) -> Unit,
    onClose: () -> Unit,
) = PhoneDialog(
    appName = appName,
    words = PhoneWords(R.string.add_note, R.string.note_text, R.string.note_up, R.string.note_removed),
    old = PhoneAnswer(oldNote),
    startPairing = { Services.api.startNotePairing(reportId) },
    current = { Services.account.myReport(versionId)?.takeIf { it.id == reportId }?.let { PhoneAnswer(it.note) } },
    onSaved = { onSaved(it.text) },
    onClose = onClose,
)

/** Reviewing an app from a phone: stars, and text if wanted. [old]: this TV's review until now. */
@Composable
fun ReviewDialog(appName: String, appId: String, old: MyReview?, onSaved: (MyReview) -> Unit, onClose: () -> Unit) = PhoneDialog(
    appName = appName,
    words = PhoneWords(R.string.write_review, R.string.review_phone_text, R.string.review_up, R.string.review_up),
    old = old?.let { PhoneAnswer(it.body, it) },
    startPairing = { Services.api.startReviewPairing(appId) },
    current = { Services.account.myReview(appId)?.let { PhoneAnswer(it.body, it) } },
    onSaved = { a -> a.review?.let(onSaved) },
    onClose = onClose,
)

private class PhoneWords(val title: Int, val explain: Int, val saved: Int, val removed: Int)

/** What the phone sent, as the server has it: a note's text, or a review. */
private data class PhoneAnswer(val text: String?, val review: MyReview? = null)

/** A QR code and a typed code for the phone page, then what was written there. */
@Composable
private fun PhoneDialog(
    appName: String,
    words: PhoneWords,
    old: PhoneAnswer?,
    startPairing: suspend () -> Pairing,
    current: suspend () -> PhoneAnswer?,
    onSaved: (PhoneAnswer) -> Unit,
    onClose: () -> Unit,
) {
    var pairing by remember { mutableStateOf<Pairing?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val before = remember { old }
    var saved by remember { mutableStateOf<PhoneAnswer?>(null) }
    val done = saved != null
    var attempt by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(attempt) {
        error = null
        runCatching { startPairing() }
            .onSuccess { pairing = it }
            .onFailure { error = t(R.string.note_no_code) }
    }
    LaunchedEffect(pairing) {
        if (pairing == null) return@LaunchedEffect
        // Goes on after the first answer: the phone page can change it.
        while (true) {
            delay(3_000)
            val now = runCatching { current() }.getOrNull() ?: continue
            if (now != (saved ?: before)) { saved = now; onSaved(now) }
        }
    }

    FsDialogShell(onDismissRequest = onClose) {
        val p = pairing
        if (!done) {
            Crossfade(targetState = p?.token, animationSpec = FsMotion.fastEffects(), label = "noteQr") { token ->
                if (token != null) {
                    Box(Modifier.size(300.px).clip(FsShapes.Card).background(Color.White).padding(20.px)) {
                        QrCodeImage(pairingLink(BuildConfig.NOTE_PAGE_URL, token), Modifier.fillMaxSize())
                    }
                } else {
                    Box(Modifier.size(300.px), contentAlignment = Alignment.Center) {
                        FsSkeletonBox(Modifier.fillMaxSize(), FsShapes.Card)
                        if (error == null) FsContainedLoadingIndicator(size = 56.px)
                    }
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.px)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.px)) {
                Icon(Icons.Rounded.EditNote, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(18.px))
                Text(t(words.title), style = FsType.Eyebrow)
            }
            Text(appName, style = grotesk(40, 700, tracking = -0.02f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            when {
                done -> {
                    Text(t(if (saved?.text != null) words.saved else words.removed), style = inter(20, 700))
                    saved?.review?.let { Stars(it.stars.toDouble(), 28) }
                    saved?.text?.let {
                        Text("“$it”", style = FsType.Body, maxLines = 5, overflow = TextOverflow.Ellipsis)
                    }
                }
                error != null -> {
                    Text(error!!, style = inter(16, 400, FsColors.Warning, lineHeight = 1.5f))
                    FsButton(t(R.string.try_again), { attempt++ }, kind = ButtonKind.Primary, icon = Icons.Rounded.Refresh)
                }
                p == null -> Text(t(R.string.getting_code), style = FsType.Body)
                else -> {
                    Text(t(words.explain), style = FsType.Body)
                    Text(
                        t(R.string.note_no_camera, typeableAddress(BuildConfig.NOTE_PAGE_URL)),
                        style = FsType.Small.copy(color = FsColors.TextDim),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(spacedCode(p.code), style = FsType.Code)
                }
            }
            FsButton(
                text = if (done) t(R.string.done) else t(R.string.close),
                onClick = onClose,
                modifier = Modifier.padding(top = 6.px).focusRequester(focus),
                icon = if (done) Icons.Rounded.Check else Icons.Rounded.Close,
            )
        }
    }
    LaunchedEffect(done) { delay(50); runCatching { focus.requestFocus() } }
}
