package app.freesail.tv.ui

import app.freesail.tv.R
import app.freesail.tv.util.t
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import app.freesail.tv.BuildConfig
import app.freesail.tv.util.galleryStep
import app.freesail.tv.util.resolveStorageUrl
import coil3.compose.AsyncImage

/**
 * Full-screen screenshots. Left/right move between them, Back closes. A Dialog
 * keeps the remote's focus here, so the page behind can't be moved by accident.
 */
@Composable
fun ScreenshotViewer(urls: List<String>, start: Int, onClose: () -> Unit) {
    if (urls.isEmpty()) return
    var index by remember { mutableIntStateOf(start.coerceIn(0, urls.lastIndex)) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Color.Black)
                .focusRequester(focus).focusable()
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (e.key) {
                        Key.DirectionLeft -> { index = galleryStep(index, -1, urls.size); true }
                        Key.DirectionRight -> { index = galleryStep(index, 1, urls.size); true }
                        // OK closes too: it's how people opened it.
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { onClose(); true }
                        else -> false
                    }
                },
        ) {
            AsyncImage(
                resolveStorageUrl(urls[index], BuildConfig.SUPABASE_URL), null,
                contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(48.px),
            )
            if (urls.size > 1) {
                if (index > 0) Arrow("‹", Modifier.align(Alignment.CenterStart))
                if (index < urls.lastIndex) Arrow("›", Modifier.align(Alignment.CenterEnd))
            }
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 18.px),
                horizontalArrangement = Arrangement.spacedBy(18.px), verticalAlignment = Alignment.CenterVertically,
            ) {
                if (urls.size > 1) Text("${index + 1} / ${urls.size}", style = inter(16, 700))
                Text(if (urls.size > 1) t(R.string.viewer_move) else t(R.string.viewer_close), style = inter(14, color = FsColors.TextDim))
            }
        }
    }
}

@Composable
private fun Arrow(text: String, modifier: Modifier) =
    Text(text, style = inter(64, 300, Color.White.copy(alpha = 0.6f)), modifier = modifier.padding(horizontal = 20.px))
