package app.freesail.tv.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import app.freesail.tv.ui.px
import app.freesail.tv.ui.FsColors
import app.freesail.tv.ui.theme.LocalFsMotion

/** One crossing of the screen by the wave, including the pause before the next. */
private const val SHIMMER_MS = 1800
/** The wave's width, as a share of the screen. */
const val SHIMMER_BAND = 0.35f
private val BlockFill get() = FsColors.Veil.copy(alpha = 0.05f)
private val WaveColors get() = listOf(Color.Transparent, FsColors.Veil.copy(alpha = 0.08f), Color.Transparent)

/**
 * Left edge of the wave at [progress] (0..1), as a share of the screen. It starts
 * fully off the left side, has left on the right by three quarters of the time,
 * and rests for the remainder.
 */
fun shimmerStart(progress: Float): Float = -SHIMMER_BAND + (1f + SHIMMER_BAND) * (progress / 0.75f).coerceIn(0f, 1f)

private val LocalShimmer = staticCompositionLocalOf<State<Float>?> { null }

/**
 * Loading placeholders inside share one wave of light that crosses the screen
 * (plan §6.1), instead of each block animating by itself. Still when animations are off.
 */
@Composable
fun Shimmer(content: @Composable () -> Unit) {
    if (LocalShimmer.current != null || LocalFsMotion.current.reduced) { content(); return }
    val progress = rememberInfiniteTransition(label = "shimmer")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(SHIMMER_MS, easing = LinearEasing)), label = "shimmer")
    CompositionLocalProvider(LocalShimmer provides progress, content = content)
}

/** A placeholder block. Put it inside [Shimmer]. */
@Composable
fun SkeletonBlock(modifier: Modifier, radius: Dp = 14.px) {
    val wave = LocalShimmer.current
    val window = LocalWindowInfo.current
    val left = remember { mutableFloatStateOf(0f) }
    Box(modifier.onPlaced { left.floatValue = it.positionInRoot().x }.drawBehind {
        val corner = CornerRadius(radius.toPx())
        drawRoundRect(BlockFill, cornerRadius = corner)
        if (wave == null) return@drawBehind
        val screen = window.containerSize.width.toFloat()
        val from = shimmerStart(wave.value) * screen - left.floatValue
        val to = from + SHIMMER_BAND * screen
        // Only blocks the wave is passing over draw it.
        if (to <= 0f || from >= size.width) return@drawBehind
        drawRoundRect(Brush.linearGradient(WaveColors, Offset(from, 0f), Offset(to, 0f)), cornerRadius = corner)
    })
}
