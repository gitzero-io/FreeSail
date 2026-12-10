package app.freesail.tv.ui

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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import app.freesail.tv.BuildConfig
import app.freesail.tv.Services
import app.freesail.tv.data.Pairing
import app.freesail.tv.util.pairingLink
import app.freesail.tv.util.spacedCode
import app.freesail.tv.util.typeableAddress
import kotlinx.coroutines.delay

/**
 * "Add a note" to this TV's "Is it working?" report, written on a phone (the
 * same QR + 6-digit code hand-off as posting). The note is checked by the
 * server's content filter, so the TV never sends it itself. While open, the
 * dialog checks every few seconds whether the note arrived.
 */
@Composable
fun NoteDialog(
    appName: String,
    versionId: String,
    reportId: String,
    oldNote: String?,
    onSaved: (String?) -> Unit,
    onClose: () -> Unit,
) {
    var pairing by remember { mutableStateOf<Pairing?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(attempt) {
        error = null
        runCatching { Services.api.startNotePairing(reportId) }
            .onSuccess { pairing = it }
            .onFailure { error = "Couldn't get a code. Check the connection and try again." }
    }
    // Watch for the phone's note (or its removal).
    LaunchedEffect(pairing) {
        if (pairing == null) return@LaunchedEffect
        while (!done) {
            delay(3_000)
            val r = runCatching { Services.api.myReport(versionId) }.getOrNull() ?: continue
            if (r.id != reportId) break
            if (r.note != oldNote) { saved = r.note; done = true; onSaved(r.note) }
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
            Row(
                Modifier.width(980.px).glass(RoundedCornerShape(32.px), FsColors.Background.copy(alpha = 0.97f), FsColors.HeroBorder)
                    .padding(40.px),
                horizontalArrangement = Arrangement.spacedBy(40.px),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val p = pairing
                if (!done) {
                    Box(Modifier.size(300.px).clip(RoundedCornerShape(22.px)).background(Color.White).padding(20.px)) {
                        if (p != null) QrCodeImage(pairingLink(BuildConfig.NOTE_PAGE_URL, p.token), Modifier.fillMaxSize())
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.px)) {
                    Text("ADD A NOTE", style = inter(13, 600, FsColors.Accent))
                    Text(appName, style = grotesk(40, 700, tracking = -0.02f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    when {
                        done -> {
                            Text(if (saved != null) "Thanks, your note is up" else "Your note was removed", style = inter(20, 700))
                            saved?.let { Text("“$it”", style = inter(16, 400, FsColors.TextDim, lineHeight = 1.5f), maxLines = 5, overflow = TextOverflow.Ellipsis) }
                        }
                        error != null -> {
                            Text(error!!, style = inter(16, 400, FsColors.TextDim, lineHeight = 1.5f))
                            FsButton("Try again", { attempt++ }, kind = ButtonKind.Primary)
                        }
                        p == null -> Text("Getting a code…", style = inter(16, 400, FsColors.TextDim))
                        else -> {
                            Text(
                                "Scan with your phone and tell others how it runs on your TV, like what to change in its settings. " +
                                    "Up to 280 characters; it's shown with your report.",
                                style = inter(16, 400, FsColors.TextDim, lineHeight = 1.5f),
                            )
                            Text("No camera? Go to ${typeableAddress(BuildConfig.NOTE_PAGE_URL)} and enter",
                                style = inter(15, 400, FsColors.TextDim), maxLines = 1)
                            Text(spacedCode(p.code), style = grotesk(34, 700, tracking = 0.18f))
                        }
                    }
                    FsButton(if (done) "Done" else "Close", onClose, Modifier.padding(top = 6.px).focusRequester(focus))
                }
            }
        }
        LaunchedEffect(done) { delay(50); runCatching { focus.requestFocus() } }
    }
}
