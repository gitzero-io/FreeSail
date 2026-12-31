package app.freesail.tv

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import app.freesail.tv.install.InstallFile
import app.freesail.tv.ui.VersionsDialog
import app.freesail.tv.ui.FreeSailTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The list of builds and older versions on an app's page (decision 0039). */
class VersionsDialogTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun file(name: String, code: Long, abi: String?) =
        InstallFile("v$code", name, code, code, abi, "https://example.org/$code.apk", "a".repeat(64), 5_000_000, 23, "c".repeat(64))

    @Test fun picksAFileAndHoldsBackOlderOnes() {
        val files = listOf(file("2.0", 20, "universal"), file("2.0", 21, "arm64-v8a"), file("1.0", 10, null))
        var chosen: InstallFile? = null
        rule.setContent { FreeSailTheme { VersionsDialog("Some App", files, files[0], installedCode = 20, onInstall = { chosen = it }, onClose = {}) } }
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithText("Close").assertIsFocused() }.isSuccess }
        rule.onNodeWithText("Recommended", substring = true).assertExists()
        rule.onNodeWithText("uninstall the app first", substring = true).assertExists()
        rule.onNodeWithTag("version-2").performClick() // older than the installed one: nothing happens
        assertEquals(null, chosen)
        rule.onNodeWithTag("version-1").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(files[1], chosen)
    }
}
