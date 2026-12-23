package app.freesail.tv

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.test.platform.app.InstrumentationRegistry
import app.freesail.tv.data.PosterStats
import app.freesail.tv.data.StatDay
import app.freesail.tv.ui.FreeSailTheme
import app.freesail.tv.ui.FsColors
import app.freesail.tv.ui.PostedList
import app.freesail.tv.ui.px
import app.freesail.tv.util.t
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

/** My apps, Posted: the numbers, the period and the chart can be chosen, and OK opens the app. */
class PostedScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun app(id: String, name: String, quiet: Boolean = false) = PosterStats(
        appId = id, name = name, devices = 1481, newDevices = if (quiet) 0 else 281, prevDevices = if (quiet) null else 264,
        installs = 2310, newInstalls = if (quiet) 0 else 402, prevInstalls = if (quiet) null else 402, views = 940, opens = 1204,
        favorites = 23, ratingAvg = if (quiet) null else 4.4, ratingCount = if (quiet) 0 else 9, shares = 6,
        daily = (1..30).map { d -> StatDay("2026-12-%02d".format(d), if (quiet) 0 else 3 + d * 7 % 13, 5 + d % 9, 20 + d, d * 3 % 40) },
    )

    @Test fun choosesPeriodAndChartAndOpensAnApp() {
        var span by mutableIntStateOf(30)
        var opened by mutableStateOf("")
        rule.setContent {
            FreeSailTheme {
                Box(Modifier.fillMaxSize().background(FsColors.Background).padding(40.px)) {
                    PostedList(listOf(app("a", "Sample Player"), app("b", "Quiet App", quiet = true)), span, { span = it }, { opened = it })
                }
            }
        }
        rule.onNodeWithText(t(R.string.stat_none)).assertExists() // no new devices for the quiet one
        rule.onNodeWithTag("posted-a").requestFocus()
        rule.onNodeWithTag("posted-a").assertIsFocused()
        rule.waitForIdle()
        val shot = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "posted.png")
        shot.outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        rule.onNodeWithTag("posted-a").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals("a", opened)
        rule.onNode(hasText(t(R.string.stat_days, "7"))).requestFocus()
        rule.waitForIdle()
        assertEquals(7, span)
    }
}
