package app.freesail.tv.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/**
 * Motion tokens (plan §6.3): "calm water, quick wind". Every animation takes its
 * spec from here, so there are no inline tween(250) calls around the app.
 *
 * Spatial springs (scale, position, shape) may overshoot; effects springs
 * (colour, alpha) never do. Bounce is only for celebrations (install done, like).
 *
 * Reduced motion: when the TV's animator duration scale is 0 (Developer options,
 * or accessibility "Remove animations"), spatial specs snap and effects become a
 * short crossfade. Read it from [LocalFsMotion].
 */
@Immutable
class FsMotion private constructor(val reduced: Boolean) {
    /** Focus scale, small moves. */
    fun <T> spatialFast(): FiniteAnimationSpec<T> = spatial(0.9f, 1400f)
    /** Cards, panels, shape changes, the top-bar indicator. */
    fun <T> spatialDefault(): FiniteAnimationSpec<T> = spatial(0.8f, 700f)
    /** Hero and page-level moves. */
    fun <T> spatialSlow(): FiniteAnimationSpec<T> = spatial(0.8f, 300f)
    /** Celebrations only: install done, like. */
    fun <T> spatialBouncy(): FiniteAnimationSpec<T> = spatial(0.6f, 500f)
    /** Colour and alpha, no overshoot. */
    fun <T> effectsFast(): FiniteAnimationSpec<T> = effects(3800f)
    fun <T> effectsDefault(): FiniteAnimationSpec<T> = effects(1600f)

    /** For the few non-spring cases. */
    fun <T> short(): FiniteAnimationSpec<T> = timed(SHORT_MS)
    fun <T> medium(): FiniteAnimationSpec<T> = timed(MEDIUM_MS)
    fun <T> long(): FiniteAnimationSpec<T> = timed(LONG_MS)

    /** Delay before the [index]th item of a list appears: 30 ms apart, the 9th and later together. */
    fun staggerMillis(index: Int): Int = if (reduced) 0 else index.coerceIn(0, STAGGER_CAP) * STAGGER_MS

    private fun <T> spatial(damping: Float, stiffness: Float): FiniteAnimationSpec<T> =
        if (reduced) snap() else spring(dampingRatio = damping, stiffness = stiffness)

    private fun <T> effects(stiffness: Float): FiniteAnimationSpec<T> =
        if (reduced) tween(SHORT_MS) else spring(dampingRatio = 1f, stiffness = stiffness)

    private fun <T> timed(ms: Int): FiniteAnimationSpec<T> =
        if (reduced) snap() else tween(ms, easing = Emphasized)

    companion object {
        const val SHORT_MS = 150
        const val MEDIUM_MS = 300
        const val LONG_MS = 450
        const val STAGGER_MS = 30
        const val STAGGER_CAP = 8
        /** Material's emphasized easing curve. */
        val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)

        val Standard = FsMotion(reduced = false)
        val Reduced = FsMotion(reduced = true)

        /** [scale] is Settings.Global.ANIMATOR_DURATION_SCALE: 0 turns animations off. */
        fun forAnimatorScale(scale: Float): FsMotion = if (scale == 0f) Reduced else Standard

        fun animatorScale(context: Context): Float =
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }
}

/**
 * The app's one answer to "are animations off?", read from the TV's setting at start and
 * each time the app comes back. Both motion sets follow it: [LocalFsMotion], and the
 * redesign's app.freesail.tv.ui.FsMotion, which also works outside composition.
 *
 * Compose already shortens its own animations when the setting is off. This is for what it
 * can't know about: waits, loops, the carousel moving by itself, and effects that only move.
 */
object SystemMotion {
    var reduced by mutableStateOf(false); private set

    fun refresh(context: Context) = follow(FsMotion.animatorScale(context))

    /** [scale]: see [FsMotion.forAnimatorScale]. */
    fun follow(scale: Float) { reduced = FsMotion.forAnimatorScale(scale).reduced }
}

val LocalFsMotion = staticCompositionLocalOf { FsMotion.Standard }

/** The motion set for the TV's current setting, checked again each time the app comes back. */
@Composable
fun rememberFsMotion(): FsMotion {
    val context = LocalContext.current
    // While composing, not in an effect: the first frame already has to know.
    remember(context) { SystemMotion.apply { refresh(context) } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { SystemMotion.refresh(context) }
    return if (SystemMotion.reduced) FsMotion.Reduced else FsMotion.Standard
}
