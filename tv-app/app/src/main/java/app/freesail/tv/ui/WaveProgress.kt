package app.freesail.tv.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text
import app.freesail.tv.R
import app.freesail.tv.util.t
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The part still to download: a flat, quiet line. */
private val WaveTrack get() = FsColors.Veil.copy(alpha = 0.10f)

/** The download button's own see-through fill and edge, so its waves look the same on any card. */
internal val DownloadButtonColors get() = app.freesail.tv.ui.components.SurfaceColors(
    container = FsColors.Veil.copy(alpha = 0.06f),
    focusedContainer = FsColors.Veil.copy(alpha = 0.07f),
    border = FsColors.Veil.copy(alpha = 0.12f),
)

/** One wavelength rolls past every 2 s: an unhurried, steady pace. */
private const val WAVE_SPEED = (2 * PI / 2.0).toFloat()
/** While waiting, a short wave glides along the track once every 1.8 s. */
private const val GLIDE_SECONDS = 1.8f
/** How long 0% may last before the bar shows it's waiting rather than looking frozen. */
private const val WAIT_MS = 600L

/**
 * FreeSail's download progress: the finished part is a row of short, even FreeSail-blue
 * waves (Material 3's wavy style), symmetrical about the centre line, and the rest a flat
 * dark track.
 *
 * [progress] is the real fraction downloaded, 0f..1f; changes glide instead of jumping.
 * While [isActive] the wave keeps moving; when a download finishes, fails or stops
 * ([isActive] false), the wave eases into a straight line and the animation stops.
 *
 * [indeterminate] is for downloads of unknown size: a short wave glides along the track.
 * The bar also does this on its own while an active download is still at 0%, so a slow
 * start never looks frozen.
 *
 * Cheap to run on a TV: the clock is read only while drawing, so it redraws the Canvas
 * without recomposing anything, and the frame loop stops when nothing moves or the
 * component leaves the screen (Compose pauses frames while the app is in the background).
 * Not focusable, so it never takes the remote's focus. Height is 12 design px unless
 * [modifier] sets one; the caller sets the width.
 */
@Composable
fun FreeSailWaveProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    showPercentage: Boolean = false,
    indeterminate: Boolean = false,
) {
    val target = progress.coerceIn(0f, 1f)
    // Material's progress spring: smooth, no overshoot past the real value.
    val shown = animateFloatAsState(
        target, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.001f),
        label = "progress",
    )
    // The waves ease down into a straight line when nothing is moving: finished or stopped.
    val amplitude = animateFloatAsState(
        if (isActive && target < 1f) 1f else 0f, tween(800, easing = FastOutSlowInEasing), label = "amplitude",
    )

    var waiting by remember { mutableStateOf(false) }
    val atZero = target == 0f
    LaunchedEffect(atZero, isActive) {
        waiting = false
        if (atZero && isActive) { delay(WAIT_MS); waiting = true }
    }
    val gliding = isActive && (indeterminate || waiting)
    val glide = animateFloatAsState(if (gliding) 1f else 0f, tween(300), label = "glide")

    // People who turned animations off in Android's settings get a still wave.
    val motion = !FsMotion.reduced
    val clock = remember { mutableFloatStateOf(0f) }   // seconds of motion so far
    LaunchedEffect(isActive, motion) {
        if (!isActive || !motion) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                clock.floatValue = (clock.floatValue + (now - last) / 1e9f) % (GLIDE_SECONDS * 100)
                last = now
            }
        }
    }

    val bar = @Composable { m: Modifier ->
        Canvas(
            m.height(12.px).semantics {
                progressBarRangeInfo = if (gliding) ProgressBarRangeInfo.Indeterminate else ProgressBarRangeInfo(target, 0f..1f)
            },
        ) {
            val time = if (motion) clock.floatValue else GLIDE_SECONDS * 0.5f
            drawWaveProgress(shown.value, amplitude.value, time, glide.value)
        }
    }
    if (!showPercentage) {
        bar(modifier)
    } else {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.px), verticalAlignment = Alignment.CenterVertically) {
            bar(Modifier.weight(1f))
            Text(if (indeterminate) "" else "${(target * 100).toInt()}%", style = tabular(FsType.Small.copy(fontWeight = FontWeight(600), color = FsColors.TextNav)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Fixed-width digits, so "5%" -> "54%" -> "100%" doesn't make the text shuffle sideways. */
private fun tabular(style: androidx.compose.ui.text.TextStyle) = style.copy(fontFeatureSettings = "tnum")

private fun DrawScope.drawWaveProgress(progress: Float, amplitude: Float, time: Float, glide: Float) {
    val h = size.height
    val stroke = h * 0.34f
    val cy = h / 2
    val start = stroke / 2
    val length = size.width - stroke
    if (length <= 0f) return
    // Material 3's wavy proportions: short, low, even waves; a thinner track after a small gap.
    val gap = stroke * 2f
    val wavelength = stroke * 9.5f
    val swing = stroke * 0.8f
    val k = 2 * PI.toFloat() / wavelength
    val phase = time * WAVE_SPEED

    fun track(from: Float, to: Float, alpha: Float) {
        if (to - from > 0.5f) {
            drawLine(WaveTrack.copy(alpha = WaveTrack.alpha * alpha), Offset(from, cy), Offset(to, cy), stroke * 0.75f, StrokeCap.Round)
        }
    }
    fun wave(from: Float, to: Float, height: Float, alpha: Float) {
        if (to - from < 0.5f || alpha <= 0f) return
        val path = Path()
        var x = from
        while (true) {
            val y = cy + height * sin(k * (x - start) - phase)
            if (x == from) path.moveTo(x, y) else path.lineTo(x, y)
            if (x >= to) break
            x = min(x + 2f, to)
        }
        drawPath(path, FsColors.Accent.copy(alpha = alpha), style = Stroke(stroke, cap = StrokeCap.Round))
    }

    // Real progress: waves up to the amount downloaded, then the track.
    val solid = 1f - glide
    if (solid > 0f) {
        val end = start + length * progress
        track(min(end + gap, start + length), start + length, solid)
        if (progress * length >= 0.5f) wave(start, end, swing * amplitude, solid)
    }
    // Waiting: a short wave glides from left to right along the track, again and again.
    if (glide > 0f) {
        val span = length * 0.3f
        val t = (time % GLIDE_SECONDS) / GLIDE_SECONDS
        val eased = FastOutSlowInEasing.transform(t)
        val head = start + eased * (length + span)
        val from = max(start, head - span)
        val to = min(start + length, head)
        track(start, from - gap, glide)
        track(to + gap, start + length, glide)
        wave(from, to, swing, glide)
    }
}

/**
 * The install button while a download runs: the same focusable spot as the Install button,
 * dark so the blue waves show, with the status above them. [fraction] null = size unknown.
 *
 * Pressing OK once asks "Press OK again to cancel" for a few seconds; a second press calls
 * [onCancel]. One stray press (say, pressing Install twice) never cancels a download.
 */
@Composable
fun DownloadProgressButton(
    text: String,
    fraction: Float?,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    onCancel: (() -> Unit)? = null,
) {
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(armed) { if (armed) { delay(3_000); armed = false } }
    // The same surface and corners as the Install button it replaces.
    app.freesail.tv.ui.components.FsSurface(
        onClick = {
            if (onCancel == null) return@FsSurface
            if (armed) { armed = false; onCancel() } else armed = true
        },
        modifier = modifier,
        colors = DownloadButtonColors,
        radius = app.freesail.tv.ui.theme.FsRadius.BUTTON,
    ) {
        Column(
            Modifier.align(Alignment.Center).padding(start = 24.px, end = 24.px, top = 9.px, bottom = 10.px),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.px),
        ) {
            Text(
                if (armed) t(R.string.press_again_cancel) else text,
                style = tabular(inter(16, 600, if (armed) FsColors.Accent else FsColors.Text)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            FreeSailWaveProgress(fraction ?: 0f, Modifier.width(200.px), isActive = isActive, indeterminate = fraction == null)
        }
    }
}
