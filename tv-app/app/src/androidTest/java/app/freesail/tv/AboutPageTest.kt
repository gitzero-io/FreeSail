package app.freesail.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.Version
import app.freesail.tv.ui.AboutPage
import app.freesail.tv.ui.FreeSailTheme
import app.freesail.tv.util.ReleaseNotes
import app.freesail.tv.util.t
import org.junit.Rule
import org.junit.Test

/** The app page's last screenful: the remote reaches both cards, and only known facts are listed. */
@OptIn(ExperimentalTestApi::class)
class AboutPageTest {
    @get:Rule val rule = createComposeRule()

    private val app = AppDetail(
        id = "a", name = "An app", packageName = "org.an.app", certSha256 = "ab".repeat(32), developerName = "Someone",
        latest = Version("v", 1, "1.0", 24, "https://github.com/some/app/releases/download/v1/a.apk", "f", 5_000_000, "c"),
    )

    @Test fun notesOpenAndTheFactsAreReachable() {
        rule.setContent { FreeSailTheme { AboutPage(app, ReleaseNotes("Faster start", null)) } }
        val notes = rule.onNodeWithTag("notes-card")
        notes.requestFocus()
        notes.performKeyInput { pressKey(Key.DirectionRight) }
        rule.waitForIdle()
        rule.onNodeWithTag("information").assertIsFocused()
        for (fact in listOf("Someone", "5 MB", "github.com/some/app", "org.an.app")) rule.onNodeWithText(fact, useUnmergedTree = true).assertExists()
        rule.onNodeWithText(t(R.string.info_category), useUnmergedTree = true).assertDoesNotExist()
        notes.performSemanticsAction(SemanticsActions.OnClick)
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithText(t(R.string.close)).assertExists() }.isSuccess }
        rule.onNodeWithText(t(R.string.close)).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitUntil(5_000) { runCatching { notes.assertIsFocused() }.isSuccess }
    }

    @Test fun withoutNotesTheFactsStandAlone() {
        rule.setContent { FreeSailTheme { AboutPage(app, null) } }
        rule.onNodeWithTag("notes-card").assertDoesNotExist()
        rule.onNodeWithTag("information").requestFocus()
        rule.onNodeWithTag("information").assertIsFocused()
    }
}
