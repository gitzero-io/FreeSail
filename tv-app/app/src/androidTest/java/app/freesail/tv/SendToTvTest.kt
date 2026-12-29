package app.freesail.tv

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.test.platform.app.InstrumentationRegistry
import app.freesail.tv.data.SentApp
import app.freesail.tv.data.TvLink
import app.freesail.tv.ui.FreeSailTheme
import app.freesail.tv.ui.FsColors
import app.freesail.tv.ui.SentAppDialog
import app.freesail.tv.ui.TvLinkContent
import app.freesail.tv.ui.px
import app.freesail.tv.util.t
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

/** "Send to my TV" (decision 0022): the code, unlinking, and the question about a sent app. */
class SendToTvTest {
    @get:Rule val rule = createComposeRule()

    @Test fun showsTheCodeThenTheLinkAndUnlinks() {
        val mac = TvLink("l1", "Chrome on Mac")
        var code by mutableStateOf<String?>(null)
        var linked by mutableStateOf<TvLink?>(null)
        var links by mutableStateOf(emptyList<TvLink>())
        rule.setContent {
            FreeSailTheme {
                Box(Modifier.fillMaxSize().background(FsColors.Background).padding(40.px)) {
                    TvLinkContent(code, linked, failed = false, links, onNew = {}, onUnlink = { gone -> links = links - gone })
                }
            }
        }
        rule.onNodeWithText(t(R.string.tv_link_none)).assertExists()
        code = "12345678"
        rule.waitForIdle()
        rule.onNodeWithText("1234 5678").assertExists()
        shot("tv-link-code")
        linked = mac; links = listOf(mac)
        rule.waitForIdle()
        rule.onNodeWithText(t(R.string.tv_link_done, "Chrome on Mac")).assertExists()
        shot("tv-link-done")
        rule.onNodeWithTag("unlink-l1").requestFocus()
        rule.onNodeWithTag("unlink-l1").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNodeWithText(t(R.string.tv_link_none)).assertExists()
        rule.onNodeWithText(t(R.string.tv_link_another)).assertIsFocused() // the remote isn't lost with the button
    }

    @Test fun startsOnNotNow() {
        var answer by mutableStateOf("")
        rule.setContent {
            FreeSailTheme { SentAppDialog(SentApp("s", "a", "Kodi", browser = "Chrome on Mac"), { answer = "install" }, { answer = "not now" }) }
        }
        rule.waitUntil(3_000) { runCatching { rule.onNodeWithTag("sent-not-now").assertIsFocused() }.isSuccess }
        rule.onNodeWithTag("sent-install").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals("install", answer)
    }

    @Test fun anAdultAppHasNoName() {
        rule.setContent { FreeSailTheme { SentAppDialog(SentApp("s", "a", isAdult = true, browser = "Safari on iPhone"), {}, {}) } }
        rule.onNodeWithText(t(R.string.tv_sent_adult)).assertExists()
    }

    private fun shot(name: String) =
        File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "$name.png").outputStream()
            .use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
}
