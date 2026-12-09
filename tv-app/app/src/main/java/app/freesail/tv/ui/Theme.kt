package app.freesail.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import app.freesail.tv.R

/** Design tokens from SPEC §7. Green/red are ONLY for working/broken. */
object FsColors {
    val Background = Color(0xFF0B0D11)
    val Glass = Color.White.copy(alpha = 0.05f)
    val GlassFocused = Color.White.copy(alpha = 0.07f)
    val GlassBorder = Color.White.copy(alpha = 0.08f)
    val Accent = Color(0xFF3D9BFF)
    val Working = Color(0xFF2BD67B)
    val Broken = Color(0xFFF2555A)
    val Text = Color.White
    val TextDim = Color.White.copy(alpha = 0.70f)
    val TextFaint = Color.White.copy(alpha = 0.45f)
}

// Variable fonts: the weight axis is set per style (Android 8+; older TVs
// fall back to the font's default weight).
@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

val SpaceGrotesk = FontFamily(variable(R.font.space_grotesk, 500), variable(R.font.space_grotesk, 700))
val Inter = FontFamily(variable(R.font.inter, 400), variable(R.font.inter, 600))

object FsType {
    val Hero = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight(700), fontSize = 30.sp, color = FsColors.Text)
    val Title = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight(700), fontSize = 20.sp, color = FsColors.Text)
    val Heading = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight(500), fontSize = 16.sp, color = FsColors.Text)
    val Rank = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight(700), fontSize = 26.sp, color = FsColors.TextFaint)
    val Number = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight(700), fontSize = 14.sp, color = FsColors.Text)
    val Code = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight(700), fontSize = 14.sp, color = FsColors.Accent, letterSpacing = 2.sp)
    val Body = TextStyle(fontFamily = Inter, fontWeight = FontWeight(400), fontSize = 13.sp, color = FsColors.TextDim, lineHeight = 18.sp)
    val Label = TextStyle(fontFamily = Inter, fontWeight = FontWeight(600), fontSize = 12.sp, color = FsColors.Text)
    val Small = TextStyle(fontFamily = Inter, fontWeight = FontWeight(400), fontSize = 11.sp, color = FsColors.TextFaint)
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
