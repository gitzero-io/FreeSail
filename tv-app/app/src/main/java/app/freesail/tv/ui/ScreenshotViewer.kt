package app.freesail.tv.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import app.freesail.tv.BuildConfig
import app.freesail.tv.R
import app.freesail.tv.util.galleryStep
import app.freesail.tv.util.resolveStorageUrl
import app.freesail.tv.util.t
import coil3.compose.AsyncImage

@Composable
fun ScreenshotViewer(urls: List<String>, start: Int, onClose: () -> Unit) {
    if (urls.isEmpty()) return
    var index by remember { mutableIntStateOf(start.coerceIn(0, urls.lastIndex)) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(FsColors.Background)
                .focusRequester(focus)
                .focusable()
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (e.key) {
                        Key.DirectionLeft -> { index = galleryStep(index, -1, urls.size); true }
                        Key.DirectionRight -> { index = galleryStep(index, 1, urls.size); true }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { onClose(); true }
                        else -> false
                    }
                },
        ) {
            Crossfade(targetState = index, animationSpec = FsMotion.fastEffects(), label = "screenshot") { current ->
                AsyncImage(
                    resolveStorageUrl(urls[current], BuildConfig.SUPABASE_URL),
                    null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(48.px),
                )
            }
            if (urls.size > 1) {
                if (index > 0) Arrow(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, Modifier.align(Alignment.CenterStart).padding(start = 24.px))
                if (index < urls.lastIndex) Arrow(Icons.AutoMirrored.Rounded.KeyboardArrowRight, Modifier.align(Alignment.CenterEnd).padding(end = 24.px))
            }
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.px)
                    .tonalCard(FsShapes.Pill, FsColors.SurfaceContainerHigh)
                    .padding(horizontal = 20.px, vertical = 10.px),
                horizontalArrangement = Arrangement.spacedBy(14.px),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (urls.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.px), verticalAlignment = Alignment.CenterVertically) {
                        urls.indices.forEach { i ->
                            Box(
                                Modifier
                                    .size(if (i == index) 8.px else 6.px)
                                    .clip(CircleShape)
                                    .background(if (i == index) FsColors.Accent else FsColors.TextFaint),
                            )
                        }
                    }
                    Text("${index + 1} / ${urls.size}", style = FsType.Small.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700), color = FsColors.Text))
                }
                Text(if (urls.size > 1) t(R.string.viewer_move) else t(R.string.viewer_close), style = FsType.Small.copy(color = FsColors.TextDim))
            }
        }
    }
}

@Composable
private fun Arrow(icon: ImageVector, modifier: Modifier) =
    Box(
        modifier.size(48.px).tonalCard(CircleShape, FsColors.SurfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = FsColors.Text, modifier = Modifier.size(28.px))
    }
