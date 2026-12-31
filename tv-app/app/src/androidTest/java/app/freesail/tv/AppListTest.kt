package app.freesail.tv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import app.freesail.tv.data.AppSummary
import app.freesail.tv.ui.AppListDialog
import app.freesail.tv.ui.AppListRows
import app.freesail.tv.ui.FreeSailTheme
import app.freesail.tv.util.t
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** This TV's apps as a code, and the list another TV gets from it (decision 0040). */
class AppListTest {
    @get:Rule val rule = createComposeRule()

    @Test fun getsACodeAndStopsWithoutLosingFocus() {
        var code by mutableStateOf<String?>(null)
        var online = false
        rule.setContent { FreeSailTheme { AppListDialog(code, start = { if (!online) error("offline"); code = "1234567" }, stop = { code = null }, onClose = {}) } }
        val first = rule.onNodeWithTag("app-list-first")
        rule.waitUntil(5_000) { runCatching { first.assertIsFocused() }.isSuccess }
        first.performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText(t(R.string.save_failed)).assertExists()
        online = true
        first.performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNodeWithText("1234567").assertExists()
        first.assertIsFocused()
        rule.onNodeWithTag("app-list-stop").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNodeWithText("1234567").assertDoesNotExist()
        first.assertIsFocused()
    }

    @Test fun missingAppsInstallAndTheOthersOpen() {
        val apps = listOf("Here", "Missing").map { AppSummary(id = it, name = it, packageName = it, certSha256 = "c") }
        val did = mutableListOf<String>()
        rule.setContent { FreeSailTheme { AppListRows(apps, isHere = { it.id == "Here" }, onOpenApp = { did += "open $it" }, onInstall = { did += "install $it" }) } }
        rule.onNodeWithText(t(R.string.app_list_count, 1, 2)).assertExists()
        listOf("Here", "Missing").forEach { rule.onNodeWithText(it, useUnmergedTree = false).performSemanticsAction(SemanticsActions.OnClick) }
        assertEquals(listOf("open Here", "install Missing"), did)
    }
}
