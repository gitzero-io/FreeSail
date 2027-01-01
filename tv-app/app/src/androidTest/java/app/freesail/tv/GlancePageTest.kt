package app.freesail.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.PosterBadge
import app.freesail.tv.data.Review
import app.freesail.tv.data.Version
import app.freesail.tv.ui.AboutPage
import app.freesail.tv.ui.FreeSailTheme
import app.freesail.tv.ui.MoreByPage
import app.freesail.tv.ui.ReadReviewDialog
import app.freesail.tv.ui.glanceFacts
import app.freesail.tv.util.t
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The row of facts, the developer's other apps and replies to reviews (decision 0043). */
@OptIn(ExperimentalTestApi::class)
class GlancePageTest {
    @get:Rule val rule = createComposeRule()

    private val app = AppDetail(
        id = "a", name = "An app", packageName = "org.an.app", certSha256 = "ab".repeat(32), developerName = "Someone", category = "players",
        ratingAvg = 4.3, ratingCount = 9, latest = Version("v", 1, "1.0", 24, "https://example.org/a.apk", "f", 34_000_000, "c"),
    )

    @Test fun theRowSaysEachFactOnceAndTheRestIsReachable() {
        rule.setContent { FreeSailTheme { AboutPage(app, null, glance = glanceFacts(app, 153, 4, PosterBadge.Developer)) } }
        for (x in listOf("4.3", "153", t(R.string.glance_place, 4), t(R.string.kind_players), "Someone", "34", "MB")) rule.onNodeWithText(x, useUnmergedTree = true).assertExists()
        rule.onNodeWithText("34 MB", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("org.an.app", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("information").requestFocus()
        rule.onNodeWithTag("information").assertIsFocused()
    }

    @Test fun unknownFactsAreLeftOut() {
        val none = app.copy(ratingAvg = null, ratingCount = 0)
        assertEquals(listOf(R.string.glance_ratings, R.string.info_category, R.string.info_developer, R.string.glance_size).map { t(it) }, glanceFacts(none, null, null, null).map { it.label })
        assertEquals(t(R.string.info_category), glanceFacts(none.copy(isAdult = true), null, null, null).first().label)
        assertTrue(glanceFacts(AppDetail(id = "x", name = "x", packageName = "x", certSha256 = "x", isAdult = true), null, null, null).isEmpty())
    }

    @Test fun theDevelopersOtherAppsOpen() {
        var opened = ""
        rule.setContent { FreeSailTheme { MoreByPage("Someone", listOf(AppSummary("b", name = "Bee"), AppSummary("c", name = "Sea")), { opened = it }) } }
        // The card's picture takes the focus; the tag is on the whole card.
        val first = rule.onNode(hasClickAction() and hasAnyAncestor(hasTestTag("more-b")))
        first.requestFocus()
        first.performKeyInput { pressKey(Key.DirectionRight) }
        rule.waitForIdle()
        rule.onNode(hasClickAction() and hasAnyAncestor(hasTestTag("more-c"))).assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        rule.waitForIdle()
        assertEquals("c", opened)
    }

    @Test fun aReviewShowsWhoAnswered() {
        val r = Review("r", 4, "Subtitles are late", "2026-12-30T10:00:00Z", reply = "Fixed in 2.1", repliedAt = "2026-12-31T10:00:00Z", replyBy = "developer")
        rule.setContent { FreeSailTheme { ReadReviewDialog(r, { true }, {}) } }
        rule.onNodeWithText("Fixed in 2.1").assertExists()
        rule.onNodeWithText(t(R.string.reply_developer)).assertExists()
        rule.onNodeWithText(t(R.string.reply_poster)).assertDoesNotExist()
    }
}
