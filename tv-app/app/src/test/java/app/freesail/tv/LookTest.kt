package app.freesail.tv

import android.content.res.Configuration.UI_MODE_NIGHT_NO
import android.content.res.Configuration.UI_MODE_NIGHT_YES
import android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.freesail.tv.ui.FsColors
import app.freesail.tv.util.Look
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The dark and the light look (decision 0036): which one shows, and that both can be read. */
class LookTest {
    @After fun reset() = Look.show(light = false)

    @Test fun theDeviceDecidesOnlyWhenAsked() {
        val day = UI_MODE_TYPE_TELEVISION or UI_MODE_NIGHT_NO
        val night = UI_MODE_TYPE_TELEVISION or UI_MODE_NIGHT_YES
        assertFalse(Look.isLight(Look.Choice.Dark, day))
        assertTrue(Look.isLight(Look.Choice.Light, night))
        assertTrue(Look.isLight(Look.Choice.System, day))
        assertFalse(Look.isLight(Look.Choice.System, night))
        assertFalse(Look.isLight(Look.Choice.System, UI_MODE_TYPE_TELEVISION)) // it doesn't say
    }

    private fun ratio(a: Color, b: Color): Double {
        val (x, y) = listOf(a.luminance() + 0.05, b.luminance() + 0.05).sorted()
        return y / x
    }

    @Test fun textCanBeReadInBothLooks() {
        for (light in listOf(false, true)) {
            Look.show(light)
            val c = FsColors
            fun check(name: String, text: Color, on: Color, least: Double = 4.5) = ratio(text, on).let { assertTrue("$name, light=$light: $it", it >= least) }
            for ((where, on) in listOf("page" to c.Background, "card" to c.SurfaceContainerLow, "control" to c.SurfaceContainer)) {
                for ((name, text) in listOf("Text" to c.Text, "TextNav" to c.TextNav, "TextDim" to c.TextDim, "TextFaint" to c.TextFaint, "Accent" to c.Accent,
                    "Working" to c.Working, "TrustClean" to c.TrustClean, "TrustWarn" to c.TrustWarn, "TrustFlagged" to c.TrustFlagged, "Warning" to c.Warning)) check("$name on $where", text, on)
                check("Broken on $where", c.Broken, on, 4.0)
                check("Star on $where", c.Star, on, 3.0)
            }
            check("focused card", c.Text, c.SurfaceContainerHigh); check("focused card, body", c.TextDim, c.SurfaceContainerHigh)
            check("filled button", c.OnAccent, c.Accent); check("tonal", c.OnPrimaryContainer, c.PrimaryContainer)
            check("18+ badge", c.DestructiveContainer, c.Destructive); check("error", c.OnDestructiveContainer, c.DestructiveContainer)
            check("focus ring", c.FocusRingOnAccent, c.Accent, 2.8)
        }
    }

    @Test fun darkIsWhatItAlwaysWas() {
        assertEquals(Color(0xFF0B0D11), FsColors.Background)
        assertEquals(Color(0xFF3D9BFF), FsColors.Accent)
    }
}
