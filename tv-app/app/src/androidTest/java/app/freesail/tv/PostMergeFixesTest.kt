package app.freesail.tv

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.platform.app.InstrumentationRegistry
import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.MyReport
import app.freesail.tv.data.Report
import app.freesail.tv.data.Version
import app.freesail.tv.install.InstallState
import app.freesail.tv.ui.DescriptionDialog
import app.freesail.tv.ui.EnterCodeScreen
import app.freesail.tv.ui.FreeSailTheme
import app.freesail.tv.ui.Loaded
import app.freesail.tv.ui.Sizing
import app.freesail.tv.ui.TrustCard
import app.freesail.tv.ui.WorkingCard
import app.freesail.tv.ui.appGone
import app.freesail.tv.ui.px
import app.freesail.tv.util.GoneException
import app.freesail.tv.util.Lang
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

    // ---- Report buttons

    @Test fun reportButtonsAreWholeInEveryLanguageAndState() {
        val note = "It plays, but the subtitles stay behind and the remote's Back key closes it."
        val reports = listOf(1, 2).map { Report(kind = if (it == 1) "working" else "broken", note = note, deviceModel = "Chromecast with Google TV", createdAt = "2026-12-18T10:00:00Z") }
        val states = listOf(
            null to null,
            MyReport(id = "m", kind = "working", note = null) to null,
            MyReport(id = "m", kind = "broken", note = "n") to null,
            MyReport(id = "m", kind = "broken", note = null) to R.string.save_failed,
        )
        var round by mutableStateOf(0)
        var big by mutableStateOf(1f)
        var state by mutableStateOf(states[0])
        var height by mutableStateOf(0)
        rule.setContent {
            key(round) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, big)) {
                    FreeSailTheme {
                        Column(Modifier.width(CARD_W.px).height(height.px).testTag("card")) {
                            WorkingCard(62.0, reports, canReport = true, mine = state.first, problem = state.second?.let { t(it) }, onReport = {}, onNote = {}, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        val before = Lang.chosen
        val wrong = mutableListOf<String>()
        try {
            for (lang in listOf("en", "de", "es", "fr", "it", "pt")) for (b in listOf(1f, 1.3f)) for (h in CARD_H) for (s in states) {
                rule.runOnIdle { Lang.choose(lang); big = b; height = h; state = s; round++ }
                rule.waitForIdle()
                val card = rule.onNodeWithTag("card").getBoundsInRoot()
                val labels = listOfNotNull(R.string.it_works, R.string.its_broken, s.first?.let { if (it.note == null) R.string.add_note else R.string.edit_note }).map { t(it) }
                for (l in labels) {
                    val button = rule.onNode(hasText(l) and hasClickAction())
                    val at = button.getBoundsInRoot()
                    val text = rule.onNode(hasText(l) and !hasClickAction(), useUnmergedTree = true)
                    val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                    text.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
                    val where = "$lang x$b h$h ${states.indexOf(s)} '$l'"
                    if (at.right > card.right + 1.px || at.bottom > card.bottom + 1.px) wrong += "$where ends at ${at.right},${at.bottom} of ${card.right},${card.bottom}"
                    if (layouts.single().lineCount > 1 || layouts.single().hasVisualOverflow) wrong += "$where doesn't show its text whole"
                    if (at.height < 30.px) wrong += "$where is only ${at.height} high"
                }
                s.second?.let { m -> if (rule.onAllNodesWithText(t(m)).fetchSemanticsNodes().isEmpty()) wrong += "$lang x$b: no problem text" }
            }
        } finally {
            rule.runOnIdle { Lang.choose(before) }
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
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
