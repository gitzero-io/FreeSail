package app.freesail.tv.ui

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
import androidx.tv.material3.Text
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Clean, glow-free M3E animated FreeSail SVG splash shown once per cold launch.
 *
 * Renders the three exact sail paths from `docs/branding/freesail-icon-sails.svg`
 * ([FreeSailPaths]) over pure black. Each sail catches the wind in sequence using
 * [FsMotion.spatial] springs. The overlay holds until both the sails have settled
 * and [ready] is true (capped at 3.5s so slow/offline networks never trap the user),
 * then exits expressively into Home.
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

    val mainProgress = remember { Animatable(0f) }
    val accentProgress = remember { Animatable(0f) }
    val jibProgress = remember { Animatable(0f) }
    val wordmarkAlpha = remember { Animatable(0f) }
    val wordmarkShift = remember { Animatable(16f) }
    val curtainAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }
    var sailsSettled by remember { mutableStateOf(false) }

    val reduced = app.freesail.tv.ui.theme.LocalFsMotion.current.reduced
    val swayPhase = if (reduced) {
        0f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "splashSway")
        infiniteTransition.animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "sailSway",
        ).value
    }

    LaunchedEffect(reduced) {
        if (reduced) {
            mainProgress.snapTo(1f)
            accentProgress.snapTo(1f)
            jibProgress.snapTo(1f)
            wordmarkAlpha.snapTo(1f)
            wordmarkShift.snapTo(0f)
            sailsSettled = true
            if (!isReady.value) {
                withTimeoutOrNull(3500L) {
                    snapshotFlow { isReady.value }.first { it }
                }
            }
            finished.value()
            return@LaunchedEffect
        }
        coroutineScope {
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
        }
        sailsSettled = true
        if (!isReady.value) {
            withTimeoutOrNull(3500L) {
                snapshotFlow { isReady.value }.first { it }
            }
        }
        delay(120)
        coroutineScope {
            launch { exitScale.animateTo(1.06f, FsMotion.effects()) }
            launch { curtainAlpha.animateTo(0f, FsMotion.effects()) }
        }
        finished.value()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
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
        }
    }
}
