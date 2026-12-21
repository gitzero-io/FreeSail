package app.freesail.tv.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.tv.material3.Text
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How long the finished logo and slogan stay before leaving, so the slogan can be read. */
private const val SLOGAN_HOLD_MS = 700L

/**
 * Clean, glow-free M3E animated FreeSail SVG splash shown once per cold launch.
 *
 * Renders the three exact sail paths from `docs/branding/freesail-icon-sails.svg`
 * ([FreeSailPaths]) over pure black. Each sail catches the wind in sequence using
 * [FsMotion.spatial] springs, then the wordmark and the slogan follow. The overlay holds until both the sails have settled
 * and [ready] is true (capped at 3.5s so slow/offline networks never trap the user),
 * then exits expressively into Home.
 *
 * With animations off, the finished logo just stands there until Home is ready.
 */
@Composable
fun LaunchOverlay(
    ready: Boolean,
    onFinished: () -> Unit,
) {
    val finished = rememberUpdatedState(onFinished)
    val isReady = rememberUpdatedState(ready)

    val mainSail = remember { PathParser().parsePathString(FreeSailPaths.MAIN_SAIL).toPath() }
    val accentSail = remember { PathParser().parsePathString(FreeSailPaths.ACCENT_SAIL).toPath() }
    val jibSail = remember { PathParser().parsePathString(FreeSailPaths.JIB_SAIL).toPath() }

    val still = remember { FsMotion.reduced }
    val from = if (still) 1f else 0f
    val mainProgress = remember { Animatable(from) }
    val accentProgress = remember { Animatable(from) }
    val jibProgress = remember { Animatable(from) }
    val wordmarkAlpha = remember { Animatable(from) }
    val wordmarkShift = remember { Animatable(if (still) 0f else 16f) }
    val sloganAlpha = remember { Animatable(from) }
    val sloganShift = remember { Animatable(if (still) 0f else 12f) }
    val curtainAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }
    var sailsSettled by remember { mutableStateOf(false) }

    val swayPhase = if (still) 0f else rememberSailSway()

    LaunchedEffect(Unit) {
        if (!still) coroutineScope {
            launch { mainProgress.animateTo(1f, FsMotion.spatial()) }
            launch {
                delay(100)
                accentProgress.animateTo(1f, FsMotion.spatial())
            }
            launch {
                delay(200)
                jibProgress.animateTo(1f, FsMotion.spatial())
            }
            launch {
                delay(320)
                launch { wordmarkAlpha.animateTo(1f, FsMotion.effects()) }
                launch { wordmarkShift.animateTo(0f, FsMotion.spatial()) }
            }
            launch {
                delay(480)
                launch { sloganAlpha.animateTo(1f, FsMotion.effects()) }
                launch { sloganShift.animateTo(0f, FsMotion.spatial()) }
            }
        }
        sailsSettled = true
        if (!isReady.value) {
            withTimeoutOrNull(3500L) {
                snapshotFlow { isReady.value }.first { it }
            }
        }
        if (!still) {
            delay(SLOGAN_HOLD_MS)
            coroutineScope {
                launch { exitScale.animateTo(1.06f, FsMotion.effects()) }
                launch { curtainAlpha.animateTo(0f, FsMotion.effects()) }
            }
        }
        finished.value()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("launch-logo")
            .graphicsLayer { alpha = curtainAlpha.value }
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.graphicsLayer {
                scaleX = exitScale.value
                scaleY = exitScale.value
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Canvas(modifier = Modifier.size(240.px)) {
                val scale = size.minDimension / FreeSailPaths.VIEW_SIZE
                val idleSway = if (sailsSettled) swayPhase * 1.2f else 0f

                fun drawSail(path: Path, color: Color, progress: Float, tiltDeg: Float, pivotX: Float, pivotY: Float) {
                    val alpha = progress.coerceIn(0f, 1f)
                    if (alpha <= 0.001f) return
                    val s = 0.86f + 0.14f * progress
                    val liftY = (1f - progress) * 84f
                    val rot = (1f - progress) * tiltDeg + idleSway
                    withTransform({
                        scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
                        translate(left = -FreeSailPaths.VIEW_X, top = -FreeSailPaths.VIEW_Y + liftY)
                        rotate(degrees = rot, pivot = Offset(pivotX, pivotY))
                        scale(scaleX = s, scaleY = s, pivot = Offset(pivotX, pivotY))
                    }) {
                        drawPath(path = path, color = color.copy(alpha = alpha))
                    }
                }

                drawSail(mainSail, Color.White, mainProgress.value, tiltDeg = -8f, pivotX = 590f, pivotY = 740f)
                drawSail(accentSail, FsColors.Accent, accentProgress.value, tiltDeg = -4f, pivotX = 720f, pivotY = 740f)
                drawSail(jibSail, Color.White, jibProgress.value, tiltDeg = 7f, pivotX = 830f, pivotY = 740f)
            }

            Row(
                modifier = Modifier
                    .offset(y = (-24).px)
                    .graphicsLayer {
                        alpha = wordmarkAlpha.value
                        translationY = wordmarkShift.value
                    },
            ) {
                Text("Free", style = grotesk(52, 700, tracking = -0.025f))
                Text("Sail", style = grotesk(52, 700, FsColors.Accent, tracking = -0.025f))
            }

            Row(
                modifier = Modifier
                    .offset(y = (-16).px)
                    .testTag("launch-slogan")
                    .graphicsLayer {
                        alpha = sloganAlpha.value
                        translationY = sloganShift.value
                    },
            ) {
                Text("Freedom to ", style = slogan(26))
                Text("Explore", style = slogan(26, FsColors.Accent))
            }
        }
    }
}

/** The sails' slow rocking, -1..1, for as long as the overlay shows. */
@Composable
private fun rememberSailSway(): Float {
    val sway by rememberInfiniteTransition(label = "splashSway").animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "sailSway",
    )
    return sway
}

/**
 * Around the app while [LaunchOverlay] covers it: any key skips the logo, and only that.
 * The whole press is used up, with its repeats and its release, so nothing under the logo is
 * moved to or opened by it. Back needs [LaunchScreenBack] too.
 */
@Composable
internal fun Modifier.launchScreenKeys(showing: Boolean, onDismiss: () -> Unit): Modifier {
    val pressed = remember { mutableStateOf<Key?>(null) }
    return onPreviewKeyEvent { event ->
        when {
            event.type == KeyEventType.KeyDown && showing -> {
                pressed.value = event.key
                onDismiss()
                true
            }
            event.key != pressed.value -> false
            event.type == KeyEventType.KeyUp -> { pressed.value = null; true }
            event.nativeKeyEvent.repeatCount > 0 -> true
            else -> { pressed.value = null; false } // a new press: the release of the last one never came
        }
    }
}

/**
 * Back while [LaunchOverlay] shows: it skips the logo too, instead of leaving the app. From
 * Android 13 the system can hand Back straight to the activity, so [launchScreenKeys] never sees it.
 *
 * Call it after the app's own content: the last handler that is enabled gets Back. It keeps the
 * press until the button is let go, even when the logo ends by itself meanwhile; otherwise letting
 * go would count as a Back for the screen underneath. The next press is an ordinary Back.
 */
@Composable
internal fun LaunchScreenBack(showing: Boolean, onDismiss: () -> Unit) {
    var held by remember { mutableStateOf(false) }
    PredictiveBackHandler(enabled = showing || held) { press ->
        held = true
        try {
            onDismiss()
            press.collect { }
        } finally {
            held = false
        }
    }
}
