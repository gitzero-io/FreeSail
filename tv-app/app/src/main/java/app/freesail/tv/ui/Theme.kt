package app.freesail.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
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
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import app.freesail.tv.R

/*
 * The designs in docs/designs are drawn on a 1280x720 canvas. A TV's
 * Compose canvas is 960x540 dp (1080p at 2x density), so 1 design px = 0.75 dp.
 * Writing sizes as `20.px` keeps them identical to the HTML's inline styles.
 */
private const val DESIGN_SCALE = 0.75f
val Int.px: Dp get() = (this * DESIGN_SCALE).dp
val Int.fs: TextUnit get() = (this * DESIGN_SCALE).sp

/** Colors from docs/designs. Green/red are ONLY for working/broken (SPEC §7). */
object FsColors {
    val Background = Color(0xFF0B0D11)
    val Accent = Color(0xFF3D9BFF)
    val OnAccent = Color(0xFF04172E)
    val Working = Color(0xFF2BD67B)
    val Broken = Color(0xFFF2555A)

    val Text = Color(0xFFE8EAED)
    val TextDim = Color(0xFF9AA3AE)     // body copy
    val TextNav = Color(0xFFB4BAC3)     // idle nav, secondary text
    val TextFaint = Color(0xFF7C8592)   // captions, metadata
    val RankDim = Color(0xFF5A616C)

    val Row = Color.White.copy(alpha = 0.03f)
    val Glass = Color.White.copy(alpha = 0.04f)
    val GlassHero = Color.White.copy(alpha = 0.05f)
    val Control = Color.White.copy(alpha = 0.06f)
    val GlassFocused = Color.White.copy(alpha = 0.07f)
    val GlassBorder = Color.White.copy(alpha = 0.08f)
    val HeroBorder = Color.White.copy(alpha = 0.09f)
    val ControlBorder = Color.White.copy(alpha = 0.12f)
    val Chip = Color(0xEB161A21)        // rgba(22,26,33,0.92)
}

// Variable fonts: the weight axis is set per weight (Android 8+; older TVs
// use the font's default weight).
@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

val SpaceGrotesk = FontFamily(listOf(500, 600, 700).map { variable(R.font.space_grotesk, it) })
val Inter = FontFamily(listOf(400, 500, 600, 700).map { variable(R.font.inter, it) })

fun grotesk(sizePx: Int, weight: Int = 700, color: Color = FsColors.Text, tracking: Float = 0f, lineHeight: Float? = null) =
    TextStyle(
        fontFamily = SpaceGrotesk, fontWeight = FontWeight(weight), fontSize = sizePx.fs, color = color, letterSpacing = tracking.em,
        lineHeight = lineHeight?.let { (sizePx * it * DESIGN_SCALE).sp } ?: TextUnit.Unspecified,
        // Trim the font's built-in top/bottom padding so line-height matches the HTML.
        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
    )

fun inter(sizePx: Int, weight: Int = 400, color: Color = FsColors.Text, lineHeight: Float? = null) =
    TextStyle(
        fontFamily = Inter, fontWeight = FontWeight(weight), fontSize = sizePx.fs, color = color,
        lineHeight = lineHeight?.let { (sizePx * it * DESIGN_SCALE).sp } ?: TextUnit.Unspecified,
    )

/** Shared styles for screens without their own design file (Browse, Enter code, My apps, setup). */
object FsType {
    val Title = grotesk(34, tracking = -0.02f)
    val Heading = inter(19, 600)
    val Body = inter(16, color = FsColors.TextDim, lineHeight = 1.5f)
    val Label = inter(15, 600)
    val Small = inter(13, color = FsColors.TextFaint)
    /** Uppercase accent line above big titles ("#1 THIS WEEK · MEDIA"). */
    val Eyebrow = inter(13, 600, FsColors.Accent).copy(letterSpacing = 0.08.em)
}

@Composable
fun FreeSailTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = FsColors.Accent,
            background = FsColors.Background,
            surface = FsColors.Background,
            onSurface = FsColors.Text,
            border = FsColors.GlassBorder,
        ),
        content = content,
    )
}
