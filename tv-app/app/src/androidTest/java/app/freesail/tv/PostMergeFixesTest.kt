package app.freesail.tv

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.platform.app.InstrumentationRegistry
import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.Version
import app.freesail.tv.install.InstallState
import app.freesail.tv.ui.DescriptionDialog
import app.freesail.tv.ui.EnterCodeScreen
import app.freesail.tv.ui.FreeSailTheme
import app.freesail.tv.ui.Loaded
import app.freesail.tv.ui.Sizing
import app.freesail.tv.ui.TrustCard
import app.freesail.tv.ui.appGone
import app.freesail.tv.ui.px
import app.freesail.tv.util.GoneException
import app.freesail.tv.util.Loader
import app.freesail.tv.util.t
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** The fixes taken up after the redesign was merged. */
@OptIn(ExperimentalTestApi::class)
class PostMergeFixesTest {
    @get:Rule val rule = createComposeRule()
    private val target = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun tvSize() { Sizing.update(960, 540) }
    @After fun reset() { Sizing.update(target.resources.configuration) }

    private fun SemanticsNodeInteraction.press(k: Key) { performKeyInput { pressKey(k) }; rule.waitForIdle() }
    private fun closeButton() = rule.onNodeWithText(t(R.string.close))
    private fun scrollNode() = rule.onNode(androidx.compose.ui.test.hasScrollAction())
    private fun scrolled() = scrollNode().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].let { it.value() to it.maxValue() }

    // ---- Long text in dialogs

    /** From Close: up into the text, down to its last line, and on to Close again. */
    private fun readsToTheEndAndBack() {
        rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
        closeButton().assertIsFocused()
        assertEquals(0f, scrolled().first)
        closeButton().press(Key.DirectionUp)
        scrollNode().assertIsFocused()
        var presses = 0
        while (scrolled().let { it.first < it.second }) {
            scrollNode().press(Key.DirectionDown)
            scrollNode().assertIsFocused()
            assertTrue("gets there", ++presses < 60)
        }
        assertTrue("it was longer than the dialog", presses > 1)
        scrollNode().press(Key.DirectionUp)
        assertTrue("up goes back", scrolled().let { it.first < it.second })
        scrollNode().press(Key.DirectionDown)
        scrollNode().press(Key.DirectionDown)
        closeButton().assertIsFocused()
    }

    @Test fun aLongDescriptionScrollsWithTheRemote() {
        rule.setContent { FreeSailTheme { DescriptionDialog("App", null, "Dev", (1..60).joinToString("\n") { "Line $it" }, {}) } }
        readsToTheEndAndBack()
    }

    @Test fun quickPressesAddUp() {
        rule.setContent { FreeSailTheme { DescriptionDialog("App", null, "Dev", (1..60).joinToString("\n") { "Line $it" }, {}) } }
        rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
        closeButton().press(Key.DirectionUp)
        scrollNode().press(Key.DirectionDown)
        val one = scrolled().first
        assertTrue("a press scrolls", one > 0f)
        scrollNode().performKeyInput { repeat(3) { pressKey(Key.DirectionDown, 10) } }
        rule.waitForIdle()
        assertEquals(one * 4, scrolled().first, 1f)
    }

    @Test fun aShortDescriptionLeavesFocusOnClose() {
        rule.setContent { FreeSailTheme { DescriptionDialog("App", null, "Dev", "Short.", {}) } }
        rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
        closeButton().assertIsFocused()
        closeButton().press(Key.DirectionUp)
        closeButton().assertIsFocused()
    }

    @Test fun longTrustDetailsScrollWithTheRemote() {
        val perms = listOf("RECORD_AUDIO", "CAMERA", "READ_CONTACTS", "ACCESS_FINE_LOCATION").map { "android.permission.$it" }
        val d = AppDetail(
            id = "a", name = "App", packageName = "p", certSha256 = "d".repeat(64), sourceType = "github",
            latest = Version(id = "v", versionCode = 1, versionName = "1.0-beta ".repeat(400), apkUrl = "https://github.com/a/b.apk", fileSha256 = "", certSha256 = "", scanStatus = "clean", permissions = perms),
        )
        rule.setContent {
            FreeSailTheme { Column(Modifier.width(400.px).height(400.px)) { TrustCard(d, InstallState.NotInstalled, null) } }
        }
        rule.onNodeWithText(t(R.string.details)).requestFocus()
        rule.onNodeWithText(t(R.string.details)).press(Key.DirectionCenter)
        readsToTheEndAndBack()
    }

    // ---- An app that was removed

    private fun page(failure: Exception, onBack: () -> Unit = {}) {
        val loader = Loader<String>(CoroutineScope(Dispatchers.Main), { "reason" }) { throw failure }
        rule.setContent { FreeSailTheme { Loaded(loader, skeleton = {}, goneRecovery = { appGone(onBack) }) {} } }
        rule.runOnIdle { loader.load() }
        rule.waitForIdle()
    }

    @Test fun aRemovedAppSaysSoAndOffersBack() {
        var back = 0
        page(GoneException()) { back++ }
        rule.onNodeWithText(t(R.string.app_unavailable)).assertIsDisplayed()
        rule.onNodeWithText(t(R.string.app_unavailable_body)).assertIsDisplayed()
        rule.onNodeWithText(t(R.string.recovery_offline_title)).assertDoesNotExist()
        rule.onNodeWithText(t(R.string.try_again)).assertDoesNotExist()
        rule.onNodeWithText(t(R.string.back_link)).assertIsFocused()
        rule.onNodeWithText(t(R.string.back_link)).press(Key.DirectionCenter)
        assertEquals(1, back)
    }

    @Test fun anUnreachableServerStillOffersTryAgain() {
        page(java.io.IOException())
        rule.onNodeWithText(t(R.string.recovery_offline_title)).assertIsDisplayed()
        rule.onNodeWithText(t(R.string.try_again)).assertIsFocused()
        rule.onNodeWithText(t(R.string.app_unavailable)).assertDoesNotExist()
    }

    // ---- Backspace

    @Test fun theBackspaceKeyHasAName() {
        rule.setContent { FreeSailTheme { EnterCodeScreen {} } }
        val backspace = rule.onNode(hasClickAction() and (hasContentDescription(t(R.string.code_delete)) or androidx.compose.ui.test.hasAnyDescendant(hasContentDescription(t(R.string.code_delete)))))
        backspace.assertIsDisplayed()
        backspace.requestFocus()
        backspace.assertIsFocused()
        rule.onNodeWithContentDescription(t(R.string.code_delete)).assertExists()
    }

    // ---- The name of debug builds

    @Test fun theAppIsCalledFreeSail() {
        assertEquals("FreeSail", target.applicationInfo.loadLabel(target.packageManager).toString())
    }

    private companion object {
        /** The inside of the card on a 960x540 dp TV, in design px: with a short description, and with a long one and "Read more". */
        const val CARD_W = 279
        val CARD_H = listOf(163, 126)
    }
}
