package app.freesail.tv.ui

import android.content.res.Configuration
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.material3.ColorScheme as M3ColorScheme
import androidx.compose.material3.MaterialTheme as M3MaterialTheme
import androidx.compose.material3.Shapes as M3Shapes
import androidx.compose.material3.Typography as M3Typography
import androidx.compose.material3.darkColorScheme as m3DarkColorScheme
import androidx.tv.material3.ColorScheme
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Shapes
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme
import app.freesail.tv.R
import app.freesail.tv.ui.theme.SystemMotion
import app.freesail.tv.util.Look

/*
 * Sizes are written in design px: the designs in docs/designs are drawn on a
 * 1280x720 canvas, so `20.px` matches the HTML's inline styles. Sizing.scale
 * turns design px into dp for the TV's real screen (docs/decisions/0007-sizing.md).
 *
 * Never keep a size in a top-level or object `val`: it would be worked out once,
 * with whatever scale was current. Use `get()` (see CardShape, FsType).
 */
object Sizing {
    const val DESIGN_WIDTH = 1280f
    const val DESIGN_HEIGHT = 720f
    /** The scale on most TVs (960x540 dp), and until the real screen is known. */
    const val STANDARD = 0.75f
    const val MIN = 0.6f
    const val MAX = 1.6f

    /** dp per design px. Set at startup and when the activity is created. */
    @Volatile
    var scale: Float = STANDARD
        private set

    /**
     * Fits the 1280x720 design to the screen: 0.75 on a 960x540 dp TV (as
     * before), 1.0 on 1280x720 dp, 1.5 on 1920x1080 dp. An unknown size keeps 0.75.
     */
    fun scaleFor(widthDp: Int, heightDp: Int): Float =
        if (widthDp <= 0 || heightDp <= 0) STANDARD
        else minOf(widthDp / DESIGN_WIDTH, heightDp / DESIGN_HEIGHT).coerceIn(MIN, MAX)

    fun update(widthDp: Int, heightDp: Int) { scale = scaleFor(widthDp, heightDp) }
    fun update(config: Configuration) = update(config.screenWidthDp, config.screenHeightDp)
}

val Int.px: Dp get() = (this * Sizing.scale).dp
/** Text size in design px. In sp, so the TV's font size setting still applies on top. */
val Int.fs: TextUnit get() = (this * Sizing.scale).sp

/** Border widths: 1 dp and 2 dp on a 960x540 dp TV, as before, scaled like the rest. */
val Hairline: Dp get() = (Sizing.scale / Sizing.STANDARD).dp
val FocusBorder: Dp get() = (2 * Sizing.scale / Sizing.STANDARD).dp

/**
 * Material 3 Expressive tonal surface & semantic color tokens for FreeSail TV, dark and light (decision 0036).
 *
 * Hierarchy relies on opaque tonal surface containers rather than resting grey outlines.
 * [Working] and [Broken] remain strictly reserved for app working/broken status (SPEC §7).
 */
object FsColors {
    /** The dark value, or the light one if that look is on. Read [Look.light] each time: it's Compose state. */
    private fun pick(dark: Long, light: Long) = Color(if (Look.light) light else dark)

    val Background get() = pick(0xFF0B0D11, 0xFFF5F7FB)
    val SurfaceContainerLowest get() = pick(0xFF07090C, 0xFFFFFFFF)
    val SurfaceContainerLow get() = pick(0xFF141A24, 0xFFFFFFFF)
    val SurfaceContainer get() = pick(0xFF1D2533, 0xFFE8EDF5)
    val SurfaceContainerHigh get() = pick(0xFF273143, 0xFFDAE2EE)
    val SurfaceContainerHighest get() = pick(0xFF323E54, 0xFFC8D3E2)

    val Accent get() = pick(0xFF3D9BFF, 0xFF0B5FBF)
    val OnAccent get() = pick(0xFF04172E, 0xFFFFFFFF)
    val PrimaryContainer get() = pick(0xFF0F3561, 0xFFD3E5FF)
    val OnPrimaryContainer get() = pick(0xFFC7E2FF, 0xFF0A3566)
    /** Around something filled with [Accent]. */
    val FocusRingOnAccent get() = pick(0xFFFFFFFF, 0xFF12171F)

    val Secondary get() = pick(0xFF9EC5FE, 0xFF3B6391)
    val OnSecondary get() = pick(0xFF092442, 0xFFFFFFFF)
    val SecondaryContainer get() = pick(0xFF1E2B3D, 0xFFDCE7F5)
    val OnSecondaryContainer get() = pick(0xFFD7E6FA, 0xFF14304F)

    val Tertiary get() = pick(0xFF7DD3FC, 0xFF00658A)
    val OnTertiary get() = pick(0xFF062433, 0xFFFFFFFF)
    val TertiaryContainer get() = pick(0xFF12364A, 0xFFC6E9FF)
    val OnTertiaryContainer get() = pick(0xFFC9EEFF, 0xFF00344A)

    // Report status only (SPEC §7)
    val Working get() = pick(0xFF2BD67B, 0xFF0B6E3B)
    val WorkingContainer get() = pick(0xFF103322, 0xFFD3F3E0)
    val Broken get() = pick(0xFFF2555A, 0xFFBA1F28)
    val BrokenContainer get() = pick(0xFF3C1619, 0xFFFFE0E0)

    // Trust check status (isolated from report green/red and the destructive red, SPEC §7)
    val TrustClean get() = pick(0xFF7DD3FC, 0xFF005F82)
    val TrustWarn get() = pick(0xFFF5A623, 0xFF7E4B00)
    val TrustFlagged get() = pick(0xFFFF9447, 0xFF9A3D00)

    // Fallback app tile and hero ambient swatches (cool & neutral only; excludes red/green hues, SPEC §7)
    val TilePalette: List<Pair<Color, Color>> = listOf(
        Color(0xFF3B82F6) to Color.White,
        Color(0xFF6366F1) to Color.White,
        Color(0xFF8B5CF6) to Color.White,
        Color(0xFF0EA5E9) to Color(0xFF031A26),
        Color(0xFF0284C7) to Color.White,
        Color(0xFF64748B) to Color.White,
        Color(0xFF475569) to Color.White,
    )

    // System feedback (non-report warnings & destructive actions)
    val Warning get() = pick(0xFFF5A623, 0xFF7E4B00)
    /** Rating stars, and nothing else. */
    val Star get() = pick(0xFFFFC857, 0xFF9A6700)
    val Destructive get() = pick(0xFFF28B82, 0xFFB3261E)
    val DestructiveContainer get() = pick(0xFF3E1A1D, 0xFFFFDAD6)
    val OnDestructiveContainer get() = pick(0xFFFFDAD6, 0xFF5C1512)

    // Text hierarchy
    /** The focused card's name: the strongest text there is. */
    val TextStrong get() = pick(0xFFFFFFFF, 0xFF000000)
    /** Laid over a surface, nearly see-through, to set something apart from it (placeholders, progress tracks). */
    val Veil get() = pick(0xFFFFFFFF, 0xFF0B1B30)
    val Text get() = pick(0xFFE8EAED, 0xFF12171F)
    val TextNav get() = pick(0xFFC4CAD4, 0xFF333C49)
    val TextDim get() = pick(0xFF9AA3AE, 0xFF485260)
    val TextFaint get() = pick(0xFF8F99A8, 0xFF525C6B)
    val RankDim get() = pick(0xFF68717F, 0xFF6B7585)

    // Outlines & overlays
    val Outline get() = pick(0xFF475366, 0xFF8591A3)
    val OutlineVariant get() = pick(0xFF232B38, 0xFFD0D8E3)
    val Track get() = SurfaceContainerHighest
    val Chip get() = pick(0xEB1D2533, 0xF5FFFFFF)
    val Scrim get() = pick(0xCC000000, 0x99000000)
    val SkeletonBase get() = SurfaceContainerLow
    val SkeletonHighlight get() = SurfaceContainerHigh

    // Compatibility aliases mapping upstream glass/control tokens to M3E tonal surfaces.
    val Glass get() = SurfaceContainerLow
    val GlassFocused get() = SurfaceContainerHigh
    val GlassBorder get() = OutlineVariant
    val GlassHero get() = SurfaceContainer
    val HeroBorder get() = OutlineVariant
    val Control get() = SurfaceContainer
    val ControlBorder get() = OutlineVariant
}

@Immutable
class FsShapeTokens {
    val pill: CornerBasedShape get() = RoundedCornerShape(50)
    val button: CornerBasedShape get() = RoundedCornerShape(50)
    val small: CornerBasedShape get() = RoundedCornerShape(12.px)
    val media: CornerBasedShape get() = RoundedCornerShape(16.px)
    val badge: CornerBasedShape get() = RoundedCornerShape(16.px)
    val tile: CornerBasedShape get() = RoundedCornerShape(20.px)
    val card: CornerBasedShape get() = RoundedCornerShape(24.px)
    val hero: CornerBasedShape get() = RoundedCornerShape(28.px)
    val dialog: CornerBasedShape get() = RoundedCornerShape(32.px)
}

object FsShapes {
    val Pill: CornerBasedShape get() = RoundedCornerShape(50)
    val Button: CornerBasedShape get() = RoundedCornerShape(50)
    val Small: CornerBasedShape get() = RoundedCornerShape(12.px)
    val Media: CornerBasedShape get() = RoundedCornerShape(16.px)
    val Badge: CornerBasedShape get() = RoundedCornerShape(16.px)
    val Tile: CornerBasedShape get() = RoundedCornerShape(20.px)
    val Card: CornerBasedShape get() = RoundedCornerShape(24.px)
    val Hero: CornerBasedShape get() = RoundedCornerShape(28.px)
    val Dialog: CornerBasedShape get() = RoundedCornerShape(32.px)
}

@Immutable
class FsSpacingTokens {
    val xxs: Dp get() = 4.px
    val xs: Dp get() = 8.px
    val sm: Dp get() = 12.px
    val md: Dp get() = 16.px
    val lg: Dp get() = 24.px
    val xl: Dp get() = 32.px
    val xxl: Dp get() = 48.px
    val screenHorizontal: Dp get() = 64.px
    val screenTop: Dp get() = 36.px
    val screenBottom: Dp get() = 36.px
    val topBarGap: Dp get() = 24.px
    val focusSafePadding: Dp get() = 20.px
}

object FsSpacing {
    val Xxs: Dp get() = 4.px
    val Xs: Dp get() = 8.px
    val Sm: Dp get() = 12.px
    val Md: Dp get() = 16.px
    val Lg: Dp get() = 24.px
    val Xl: Dp get() = 32.px
    val Xxl: Dp get() = 48.px
    val ScreenHorizontal: Dp get() = 64.px
    val ScreenTop: Dp get() = 36.px
    val ScreenBottom: Dp get() = 36.px
    val TopBarGap: Dp get() = 24.px
    val FocusSafePadding: Dp get() = 20.px
}

/** With animations off ([SystemMotion]), moves jump to their end and fades stay, short. */
@Immutable
class FsMotionTokens {
    val reduced: Boolean get() = SystemMotion.reduced

    val emphasized: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val emphasizedAccelerate: Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)

    fun <T> focusSpatial(): FiniteAnimationSpec<T> = if (reduced) snap() else spring(
        dampingRatio = 0.78f,
        stiffness = 450f,
    )

    fun <T> spatial(): FiniteAnimationSpec<T> = if (reduced) snap() else spring(
        dampingRatio = 0.82f,
        stiffness = 360f,
    )

    fun <T> effects(): FiniteAnimationSpec<T> = if (reduced) tween(REDUCED_FADE_MS) else spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 500f,
    )

    fun <T> fastEffects(): FiniteAnimationSpec<T> = if (reduced) tween(REDUCED_FAST_FADE_MS) else tween(
        durationMillis = 160,
        easing = emphasized,
    )

    fun <T> screenEnter(): FiniteAnimationSpec<T> = if (reduced) snap() else spring(
        dampingRatio = 0.82f,
        stiffness = 460f,
    )

    fun <T> screenExit(): FiniteAnimationSpec<T> = if (reduced) snap() else spring(
        dampingRatio = 0.82f,
        stiffness = 460f,
    )

    fun pillSpring(): FiniteAnimationSpec<Dp> = if (reduced) snap() else spring(
        dampingRatio = 0.82f,
        stiffness = 460f,
    )

    fun focusGlowEnter(): FiniteAnimationSpec<Float> = if (reduced) snap() else tween(
        durationMillis = 180,
        easing = emphasized,
    )

    fun focusGlowExit(): FiniteAnimationSpec<Float> = if (reduced) snap() else tween(
        durationMillis = 260,
        easing = emphasized,
    )

    /** For the few timed cases. */
    fun <T> timed(ms: Int, easing: Easing = emphasized): FiniteAnimationSpec<T> =
        if (reduced) snap() else tween(ms, easing = easing)

    private companion object {
        const val REDUCED_FADE_MS = app.freesail.tv.ui.theme.FsMotion.SHORT_MS
        const val REDUCED_FAST_FADE_MS = 90
    }
}

object FsMotion {
    private val tokens = FsMotionTokens()
    /** Animations are off in the TV's settings. */
    val reduced: Boolean get() = tokens.reduced
    val Emphasized: Easing get() = tokens.emphasized
    val EmphasizedAccelerate: Easing get() = tokens.emphasizedAccelerate
    fun <T> focusSpatial(): FiniteAnimationSpec<T> = tokens.focusSpatial()
    fun <T> spatial(): FiniteAnimationSpec<T> = tokens.spatial()
    fun <T> effects(): FiniteAnimationSpec<T> = tokens.effects()
    fun <T> fastEffects(): FiniteAnimationSpec<T> = tokens.fastEffects()
    fun <T> screenEnter(): FiniteAnimationSpec<T> = tokens.screenEnter()
    fun <T> screenExit(): FiniteAnimationSpec<T> = tokens.screenExit()
    fun pillSpring(): FiniteAnimationSpec<Dp> = tokens.pillSpring()
    fun focusGlowEnter(): FiniteAnimationSpec<Float> = tokens.focusGlowEnter()
    fun focusGlowExit(): FiniteAnimationSpec<Float> = tokens.focusGlowExit()
    fun <T> timed(ms: Int, easing: Easing = Emphasized): FiniteAnimationSpec<T> = tokens.timed(ms, easing)
    fun carouselEnter(): EnterTransition = if (reduced) fadeIn(effects()) else
        fadeIn(tween(420, easing = Emphasized)) + scaleIn(animationSpec = tween(480, easing = Emphasized), initialScale = 1.03f)
    fun carouselExit(): ExitTransition = if (reduced) fadeOut(effects()) else
        fadeOut(tween(240, easing = EmphasizedAccelerate))
}

@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

val SpaceGrotesk = FontFamily(listOf(500, 600, 700).map { variable(R.font.space_grotesk, it) })
val Inter = FontFamily(listOf(400, 500, 600, 700).map { variable(R.font.inter, it) })

fun grotesk(sizePx: Int, weight: Int = 700, color: Color = FsColors.Text, tracking: Float = 0f, lineHeight: Float? = null) =
    TextStyle(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight(weight),
        fontSize = sizePx.fs,
        color = color,
        letterSpacing = tracking.em,
        lineHeight = lineHeight?.let { (sizePx * it * Sizing.scale).sp } ?: TextUnit.Unspecified,
        // Trim the font's built-in top/bottom padding so line-height matches the HTML.
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )

/** The slogan's own typeface: Google Sans Bold, cut down to the letters of "Freedom to Explore". */
private val SloganFont = FontFamily(Font(R.font.slogan, FontWeight.Bold))

/** Only for the slogan: the font has no other letters. */
fun slogan(sizePx: Int, color: Color = FsColors.Text) =
    TextStyle(
        fontFamily = SloganFont,
        fontWeight = FontWeight.Bold,
        fontSize = sizePx.fs,
        color = color,
        letterSpacing = (-0.03f).em,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )

fun inter(sizePx: Int, weight: Int = 400, color: Color = FsColors.Text, lineHeight: Float? = null) =
    TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight(weight),
        fontSize = sizePx.fs,
        color = color,
        lineHeight = lineHeight?.let { (sizePx * it * Sizing.scale).sp } ?: TextUnit.Unspecified,
    )

object FsType {
    /** Minimum text size in design px: 16 design px = 12sp at Sizing.STANDARD (0.75f). */
    const val MIN_SIZE_PX = 16

    val DisplayLarge get() = grotesk(64, 700, tracking = -0.02f, lineHeight = 1.02f)
    val Display get() = grotesk(52, 700, tracking = -0.02f, lineHeight = 1.05f)
    val Headline get() = grotesk(40, 700, tracking = -0.02f, lineHeight = 1.08f)
    val Title get() = grotesk(34, 700, tracking = -0.02f)
    val Subhead get() = grotesk(28, 700, tracking = -0.01f)
    val SectionTitle get() = grotesk(24, 700)
    val Heading get() = inter(20, 600)
    val CardTitle get() = inter(18, 600)
    val Body get() = inter(17, color = FsColors.TextDim, lineHeight = 1.5f)
    val Label get() = inter(17, 600)
    val Button get() = inter(16, 600)
    val Small get() = inter(16, color = FsColors.TextFaint, lineHeight = 1.4f)
    val Eyebrow get() = inter(16, 600, FsColors.Accent).copy(letterSpacing = 0.08.em)
    val Code get() = grotesk(34, 700, tracking = 0.18f)
}

internal fun tvTypography(): Typography = Typography(
    displayLarge = FsType.DisplayLarge,
    displayMedium = FsType.Display,
    displaySmall = FsType.Headline,
    headlineLarge = FsType.Title,
    headlineMedium = FsType.Subhead,
    headlineSmall = FsType.SectionTitle,
    titleLarge = FsType.Heading,
    titleMedium = FsType.CardTitle,
    titleSmall = FsType.Label,
    bodyLarge = FsType.Body,
    bodyMedium = FsType.Body,
    bodySmall = FsType.Small,
    labelLarge = FsType.Label,
    labelMedium = FsType.Button,
    labelSmall = FsType.Small,
)

internal val FsTypography: Typography get() = tvTypography()

internal fun m3Typography(): M3Typography = tvTypography().let { t ->
    M3Typography(
        displayLarge = t.displayLarge,
        displayMedium = t.displayMedium,
        displaySmall = t.displaySmall,
        headlineLarge = t.headlineLarge,
        headlineMedium = t.headlineMedium,
        headlineSmall = t.headlineSmall,
        titleLarge = t.titleLarge,
        titleMedium = t.titleMedium,
        titleSmall = t.titleSmall,
        bodyLarge = t.bodyLarge,
        bodyMedium = t.bodyMedium,
        bodySmall = t.bodySmall,
        labelLarge = t.labelLarge,
        labelMedium = t.labelMedium,
        labelSmall = t.labelSmall,
    )
}

internal fun tvShapes(): Shapes = Shapes(
    extraSmall = FsShapes.Small,
    small = FsShapes.Media,
    medium = FsShapes.Tile,
    large = FsShapes.Card,
    extraLarge = FsShapes.Hero,
)

internal fun m3Shapes(): M3Shapes = M3Shapes(
    extraSmall = FsShapes.Small,
    small = FsShapes.Media,
    medium = FsShapes.Tile,
    large = FsShapes.Card,
    extraLarge = FsShapes.Hero,
)

internal fun m3ColorScheme(): M3ColorScheme = m3DarkColorScheme( // every role is set, so this is the light one too
    primary = FsColors.Accent,
    onPrimary = FsColors.OnAccent,
    primaryContainer = FsColors.PrimaryContainer,
    onPrimaryContainer = FsColors.OnPrimaryContainer,
    secondary = FsColors.Secondary,
    onSecondary = FsColors.OnSecondary,
    secondaryContainer = FsColors.SecondaryContainer,
    onSecondaryContainer = FsColors.OnSecondaryContainer,
    tertiary = FsColors.Tertiary,
    onTertiary = FsColors.OnTertiary,
    tertiaryContainer = FsColors.TertiaryContainer,
    onTertiaryContainer = FsColors.OnTertiaryContainer,
    background = FsColors.Background,
    onBackground = FsColors.Text,
    surface = FsColors.Background,
    onSurface = FsColors.Text,
    surfaceVariant = FsColors.SurfaceContainerHigh,
    onSurfaceVariant = FsColors.TextDim,
    surfaceContainerLowest = FsColors.SurfaceContainerLowest,
    surfaceContainerLow = FsColors.SurfaceContainerLow,
    surfaceContainer = FsColors.SurfaceContainer,
    surfaceContainerHigh = FsColors.SurfaceContainerHigh,
    surfaceContainerHighest = FsColors.SurfaceContainerHighest,
    inverseSurface = FsColors.Text,
    inverseOnSurface = FsColors.Background,
    outline = FsColors.Outline,
    outlineVariant = FsColors.OutlineVariant,
    error = FsColors.Destructive,
    onError = FsColors.Background,
    errorContainer = FsColors.DestructiveContainer,
    onErrorContainer = FsColors.OnDestructiveContainer,
    scrim = FsColors.Scrim,
)

internal fun tvColorScheme(): ColorScheme = darkColorScheme(
    primary = FsColors.Accent,
    onPrimary = FsColors.OnAccent,
    primaryContainer = FsColors.PrimaryContainer,
    onPrimaryContainer = FsColors.OnPrimaryContainer,
    secondary = FsColors.Secondary,
    onSecondary = FsColors.OnSecondary,
    secondaryContainer = FsColors.SecondaryContainer,
    onSecondaryContainer = FsColors.OnSecondaryContainer,
    tertiary = FsColors.Tertiary,
    onTertiary = FsColors.OnTertiary,
    tertiaryContainer = FsColors.TertiaryContainer,
    onTertiaryContainer = FsColors.OnTertiaryContainer,
    background = FsColors.Background,
    onBackground = FsColors.Text,
    surface = FsColors.Background,
    onSurface = FsColors.Text,
    surfaceVariant = FsColors.SurfaceContainerHigh,
    onSurfaceVariant = FsColors.TextDim,
    inverseSurface = FsColors.Text,
    inverseOnSurface = FsColors.Background,
    error = FsColors.Destructive,
    onError = FsColors.Background,
    errorContainer = FsColors.DestructiveContainer,
    onErrorContainer = FsColors.OnDestructiveContainer,
    border = FsColors.Outline,
    borderVariant = FsColors.OutlineVariant,
    scrim = FsColors.Scrim,
)

val LocalFsShapes = staticCompositionLocalOf { FsShapeTokens() }
val LocalFsSpacing = staticCompositionLocalOf { FsSpacingTokens() }
val LocalFsMotion = staticCompositionLocalOf { FsMotionTokens() }

object FsTheme {
    val shapes: FsShapeTokens
        @Composable @ReadOnlyComposable get() = LocalFsShapes.current
    val spacing: FsSpacingTokens
        @Composable @ReadOnlyComposable get() = LocalFsSpacing.current
    val motion: FsMotionTokens
        @Composable @ReadOnlyComposable get() = LocalFsMotion.current
}

@Composable
fun FreeSailTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalFsShapes provides FsShapeTokens(),
        LocalFsSpacing provides FsSpacingTokens(),
        LocalFsMotion provides FsMotionTokens(),
        app.freesail.tv.ui.theme.LocalFsMotion provides app.freesail.tv.ui.theme.rememberFsMotion(),
    ) {
        M3MaterialTheme(
            colorScheme = m3ColorScheme(),
            shapes = m3Shapes(),
            typography = m3Typography(),
        ) {
            MaterialTheme(
                colorScheme = tvColorScheme(),
                shapes = tvShapes(),
                typography = tvTypography(),
                content = content,
            )
        }
    }
}
