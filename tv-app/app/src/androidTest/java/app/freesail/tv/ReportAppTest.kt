package app.freesail.tv

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import app.freesail.tv.data.AppReportReason
import app.freesail.tv.ui.ReportAppDialog
import app.freesail.tv.ui.FreeSailTheme
import app.freesail.tv.util.t
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Reporting an app: a failure can be tried again, and focus stays in the dialog when the reasons go. */
class ReportAppTest {
    @get:Rule val rule = createComposeRule()

    @Test fun sendsTheReasonAndKeepsFocus() {
        val sent = mutableListOf<AppReportReason>()
        var online = false
        var closed = false
        rule.setContent { FreeSailTheme { ReportAppDialog("An app", { sent += it; online }, onClose = { closed = true }) } }
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithTag("report-first").assertIsFocused() }.isSuccess }
        val fake = rule.onNodeWithTag("report-impersonation")
        fake.requestFocus()
        fake.performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNodeWithText(t(R.string.save_failed)).assertExists()
        fake.assertIsFocused()
        online = true
        fake.performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals(listOf(AppReportReason.Fake, AppReportReason.Fake), sent)
        rule.onNodeWithText(t(R.string.report_sent)).assertExists()
        rule.onNodeWithTag("report-first").assertIsFocused().performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals(true, closed)
        assertEquals(2, sent.size)
    }
}
