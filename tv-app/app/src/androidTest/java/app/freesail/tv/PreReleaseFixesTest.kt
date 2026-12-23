package app.freesail.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.LeaderRow
import app.freesail.tv.data.Period
import app.freesail.tv.data.Version
import app.freesail.tv.install.InstallState
import app.freesail.tv.ui.FreeSailTheme
import app.freesail.tv.ui.FsButton
import app.freesail.tv.ui.FsColors
import app.freesail.tv.ui.LeaderPanel
import app.freesail.tv.ui.LeaderboardContent
import app.freesail.tv.ui.Loaded
import app.freesail.tv.ui.LocalDownTargets
import app.freesail.tv.ui.LocalTopBarHasFocus
import app.freesail.tv.ui.RecoveryAction
import app.freesail.tv.ui.RecoveryConfig
import app.freesail.tv.ui.Segmented
import app.freesail.tv.ui.Sizing
import app.freesail.tv.ui.TrustCard
import app.freesail.tv.ui.launchScreenKeys
import app.freesail.tv.ui.px
import app.freesail.tv.ui.topBarDownTarget
import app.freesail.tv.util.Lang
import app.freesail.tv.util.Loader
import app.freesail.tv.util.t
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** The six corrections from the independent review before release. */
@OptIn(ExperimentalTestApi::class)
class PreReleaseFixesTest {
    @get:Rule val rule = createComposeRule()

    @Before fun tvSize() { Sizing.update(960, 540) }
    @After fun reset() { Sizing.update(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration) }

    private fun button(text: String) = rule.onNodeWithText(text)
    private fun press(text: String) { button(text).requestFocus(); button(text).performKeyInput { pressKey(Key.DirectionCenter) } }

    // ---- 1. Charts: the panel's buttons

    private val row = LeaderRow(rank = 100, appId = "a", name = "An app with quite a long name", developerName = "Dev", likeCount = 12345, periodLikes = 1234, shortCode = "58535")
    private val app = AppSummary(id = "a", name = "A", packageName = "not.installed")

    /** The panel at its height on a 960x540 dp TV: 720 design px, less what is above the list. */
    @Composable private fun Panel(app: AppSummary?, loading: Boolean, period: Period, fontScale: Float) {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            FreeSailTheme { Box(Modifier.height(PANEL.px)) { LeaderPanel(row, app, loading, period, liked = true, onOpen = {}, onInstall = {}, onLike = {}) } }
        }
    }

    @Test fun everyChartsActionFitsInEveryLanguageAndState() {
        var app by mutableStateOf<AppSummary?>(null)
        var fontScale by mutableStateOf(1f)
        var period by mutableStateOf(Period.Month)
        var words by mutableStateOf(0)
        rule.setContent { androidx.compose.runtime.key(words) { Panel(app, loading = true, period, fontScale) } }
        val before = Lang.chosen
        try {
            for (lang in listOf("en", "de", "es", "fr", "it", "pt")) for (big in listOf(1f, 1.3f)) for (a in listOf(null, this.app)) {
                rule.runOnIdle {
                    Lang.choose(lang)
                    words++; fontScale = big; app = a
                }
                rule.waitForIdle()
                val main = t(if (a == null) R.string.details else R.string.install)
                val labels = listOf(main, t(R.string.liked), t(R.string.share))
                for (l in labels) {
                    val node = button(l)
                    node.assertIsDisplayed()
                    val bounds = node.getBoundsInRoot()
                    // Inside the card (its bottom space and padding), and whole.
                    assertTrue("$lang x$big: '$l' ends at ${bounds.bottom}", bounds.bottom <= (PANEL - 36 - 26 + 1).px)
                    assertTrue("$lang x$big: '$l' is only ${bounds.bottom - bounds.top} high", bounds.bottom - bounds.top >= 47.px)
                }
            }
        } finally {
            rule.runOnIdle { Lang.choose(before) }
        }
    }

    @Test fun rightFromAnyChartRowGoesToThatAppsButtons() {
        val rows = (1..12).map { row.copy(rank = it.toLong(), appId = "$it", name = "App $it") }
        var focused by mutableStateOf<LeaderRow?>(rows[0])
        var known by mutableStateOf(true)
        var period by mutableStateOf("all")
        rule.setContent {
            FreeSailTheme {
                Column(Modifier.size(960.dp, 440.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { Segmented(listOf("week", "month", "all"), period, { it }, { period = it }) }
                    LeaderboardContent(
                        rows, Period.All, focused, { focused = it }, app = { app.takeIf { known } }, appsLoading = false, liked = false,
                        onOpen = {}, onInstall = {}, onLike = {},
                    )
                }
            }
        }
        fun rowNode(n: Int) = rule.onNode(hasText("App $n") and isFocusable())
        rowNode(1).requestFocus()
        for (n in 1..12) {
            rule.waitForIdle()
            rowNode(n).assertIsFocused()
            known = n % 2 == 1 // without the app's details, the panel has Details instead of Install
            rule.waitForIdle()
            rowNode(n).performKeyInput { pressKey(Key.DirectionRight) }
            val main = button(t(if (known) R.string.install else R.string.details))
            main.assertIsFocused()
            assertEquals("App $n", focused?.name)
            main.performKeyInput { pressKey(Key.DirectionLeft) } // and back to the same row
            rowNode(n).assertIsFocused()
            if (n < 12) rowNode(n).performKeyInput { pressKey(Key.DirectionDown) }
        }
        assertEquals("all", period) // the chart never changed on the way
    }

    // ---- 2. Error and empty screens don't take focus

    private var answer = CompletableDeferred<List<String>>()
    private val loader = Loader(CoroutineScope(Dispatchers.Main), { "offline" }) { answer.await() }

    /** A top bar, period tabs, and a page under them, as in Charts. */
    private fun charts(autoFocus: Boolean) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val topBar = remember { mutableStateOf(false) }
            CompositionLocalProvider(LocalTopBarHasFocus provides topBar, LocalDownTargets provides remember { mutableStateMapOf<String, FocusRequester>() }) {
                FreeSailTheme {
                    Column {
                        Row(Modifier.onFocusChanged { topBar.value = it.hasFocus }) { FsButton("Home", {}); FsButton("Charts", {}) }
                        Segmented(listOf("week", "month"), "week", { it }, {}, {})
                        Loaded(
                            loader, skeleton = {}, isEmpty = { it.isEmpty() }, autoFocusPrimary = autoFocus,
                            emptyRecovery = { RecoveryConfig(Icons.Rounded.Refresh, "Nothing", "", RecoveryAction("All time", onClick = {})) },
                        ) { rows -> Column(Modifier.topBarDownTarget()) { rows.forEach { FsButton(it, {}) } } }
                    }
                }
            }
        }
        rule.runOnIdle { loader.load() }
        settle()
    }
    private fun settle() { rule.mainClock.advanceTimeBy(500); rule.runOnIdle {}; rule.mainClock.advanceTimeBy(500); rule.runOnIdle {} }
    private fun answer(rows: List<String>?) {
        val a = answer; answer = CompletableDeferred()
        rule.runOnIdle { if (rows == null) a.completeExceptionally(java.io.IOException()) else a.complete(rows) }
        settle()
    }

    @Test fun anErrorLeavesTheTopBarAlone() {
        charts(autoFocus = true)
        button("Charts").requestFocus(); settle()
        answer(null)
        button(t(R.string.try_again)).assertExists()
        button("Charts").assertIsFocused()
    }

    @Test fun anEmptyPageLeavesTheTopBarAlone() {
        charts(autoFocus = true)
        button("Charts").requestFocus(); settle()
        answer(emptyList())
        button("All time").assertExists()
        button("Charts").assertIsFocused()
    }

    @Test fun errorAndEmptyChartsLeaveThePeriodTabsAlone() {
        charts(autoFocus = false)
        button("month").requestFocus(); settle()
        answer(null)
        button(t(R.string.try_again)).assertExists()
        button("month").assertIsFocused()
        rule.runOnIdle { loader.retry() }; settle()
        answer(emptyList())
        button("All time").assertExists()
        button("month").assertIsFocused()
    }

    @Test fun tryAgainKeepsFocusInThePage() {
        charts(autoFocus = false)
        answer(null)
        press(t(R.string.try_again)); settle()
        rule.onNodeWithTag("page-loading").assertIsFocused()
        answer(null) // failed again: ready for another press
        button(t(R.string.try_again)).assertIsFocused()
        press(t(R.string.try_again)); settle()
        answer(listOf("First", "Second"))
        button("First").assertIsFocused()
    }

    @Test fun leavingWhileItLoadsIsLeftAlone() {
        charts(autoFocus = false)
        answer(null)
        press(t(R.string.try_again)); settle()
        button("Home").requestFocus(); settle()
        answer(listOf("First"))
        button("Home").assertIsFocused()
    }

    @Test fun anErrorStillTakesFocusWhenTheTopBarHasNone() {
        charts(autoFocus = true)
        rule.runOnIdle {}
        answer(null)
        button(t(R.string.try_again)).assertIsFocused()
    }

    // ---- 4 and 5. Trust check

    private val perms = listOf("RECORD_AUDIO", "CAMERA", "READ_CONTACTS", "ACCESS_FINE_LOCATION").map { "android.permission.$it" }
    private fun trust(count: Int, state: InstallState = InstallState.NotInstalled) {
        val detail = AppDetail(
            id = "a", name = "App", packageName = "p", certSha256 = "d6ce3a4df15060fe488fe52441a549dee4ba199b36e2cb1ed9085cca8bfa1aca", sourceType = "github",
            latest = Version(id = "v", versionCode = 1, versionName = "1.0", apkUrl = "https://github.com/a/b.apk", fileSha256 = "", certSha256 = "", scanStatus = "clean", permissions = perms.take(count)),
        )
        // Plenty of room, so nothing but the number of permissions can bring Details up.
        rule.setContent { FreeSailTheme { Column(Modifier.width(400.px).height(400.px)) { TrustCard(detail, state, null) } } }
    }

    @Test fun twoSensitivePermissionsNeedNoDetails() { trust(2); button(t(R.string.details)).assertDoesNotExist() }
    @Test fun threeSensitivePermissionsOfferDetails() = detailsLists(3)
    @Test fun moreSensitivePermissionsOfferDetails() = detailsLists(4)
    private fun detailsLists(count: Int) {
        trust(count)
        press(t(R.string.details))
        rule.waitForIdle()
        button(t(R.string.close)).assertIsDisplayed()
        listOf(R.string.perm_microphone, R.string.perm_camera, R.string.perm_contacts, R.string.perm_precise_location).take(count)
            .forEach { name -> assertTrue(t(name), rule.onAllNodesWithText(t(name), substring = true).fetchSemanticsNodes().isNotEmpty()) }
    }

    @Test fun aSignerWarningHasTheWarningColorInTheCardAndInDetails() {
        trust(3, InstallState.SignedDifferently)
        press(t(R.string.details))
        rule.waitForIdle()
        val lines = rule.onAllNodesWithText(t(R.string.trust_signer_differs), substring = true)
        lines.assertCountEquals(2)
        lines.fetchSemanticsNodes().forEach { n ->
            assertEquals(FsColors.TrustWarn, n.config[SemanticsProperties.Text].single().spanStyles.last().item.color)
        }
    }

    // ---- 6. The launch logo

    @Test fun theKeyThatSkipsTheLogoDoesNothingElse() {
        var showing by mutableStateOf(true)
        var clicks = 0
        rule.setContent {
            FreeSailTheme { Box(Modifier.size(400.dp).launchScreenKeys(showing) { showing = false }) { Row { FsButton("Under", { clicks++ }); FsButton("Next", {}) } } }
        }
        button("Under").requestFocus()
        button("Under").performKeyInput { pressKey(Key.DirectionCenter) }
        rule.runOnIdle { assertEquals(false, showing); assertEquals(0, clicks) }
        button("Under").performKeyInput { pressKey(Key.DirectionCenter) } // the next press works
        rule.runOnIdle { assertEquals(1, clicks); showing = true }
        button("Under").performKeyInput { pressKey(Key.DirectionRight) }
        rule.runOnIdle { assertEquals(false, showing) }
        button("Under").assertIsFocused() // it didn't move on either
        // Held down: the repeats belong to the same press.
        rule.runOnIdle { showing = true }
        button("Under").performKeyInput { keyDown(Key.DirectionCenter); advanceEventTime(2_000); keyUp(Key.DirectionCenter) }
        rule.runOnIdle { assertEquals(1, clicks) }
    }

    private companion object { const val PANEL = 520 }
}
