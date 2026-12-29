package app.freesail.tv

import android.util.TypedValue
import android.view.ContextThemeWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.LeaderRow
import app.freesail.tv.data.Period
import app.freesail.tv.data.Version
import app.freesail.tv.install.InstallState
import app.freesail.tv.ui.AppsContent
import app.freesail.tv.ui.FreeSailTheme
import app.freesail.tv.ui.FsButton
import app.freesail.tv.ui.FsColors
import app.freesail.tv.ui.FsContainedLoadingIndicator
import app.freesail.tv.ui.HeroBadges
import app.freesail.tv.ui.HomeContent
import app.freesail.tv.ui.InstallPermission
import app.freesail.tv.ui.LeaderboardContent
import app.freesail.tv.ui.Sizing
import app.freesail.tv.ui.TrustCard
import app.freesail.tv.ui.px
import app.freesail.tv.util.BrowseChoice
import app.freesail.tv.util.BrowseState
import app.freesail.tv.util.Category
import app.freesail.tv.util.Lang
import app.freesail.tv.util.t
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** The last parts of the redesign (PR #25), one by one. Back from Search is in [SearchBackTest]. */
@OptIn(ExperimentalTestApi::class, androidx.tv.material3.ExperimentalTvMaterial3Api::class)
class Pr25RemainingTest {
    @get:Rule val rule = createComposeRule()
    private val target = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun tvSize() { Sizing.update(960, 540) }
    @After fun reset() { Sizing.update(target.resources.configuration) }

    private val rows = (1..3).map {
        LeaderRow(rank = it.toLong(), appId = "app-$it", name = "App $it", developerName = "Dev", likeCount = 5000 + it, periodLikes = 1230L + it, ratingAvg = 4.6, ratingCount = 12)
    }

    private fun layout(node: SemanticsNodeInteraction): TextLayoutResult {
        val out = mutableListOf<TextLayoutResult>()
        node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(out)
        return out.single()
    }
    private fun text(s: String) = rule.onNode(hasText(s) and !isFocusable(), useUnmergedTree = true)

    // ---- Cards show ratings; Charts show favorites, with a plus for those of this week or month

    private fun home(weekly: Boolean, listState: LazyListState = LazyListState(), barHeight: () -> Dp = { 60.px }) = rule.setContent {
        FreeSailTheme {
            HomeContent(
                featured = listOf(AppDetail(id = "app-1", name = "App 1", packageName = "p", certSha256 = "c")),
                rows = rows, allApps = listOf(AppSummary(id = "x", name = "X", tags = listOf("video"), category = "players")), likedIds = emptySet(), weekly = weekly,
                onToggleLike = {}, onOpenApp = {}, onInstall = {}, onSeeAll = {}, onChooseCategory = {},
                topBarHeight = barHeight(), listState = listState, autoScrollDurationMillis = 60_000L,
            )
        }
    }
    private fun inCard(id: String, s: String) = rule.onNode(hasText(s) and hasAnyAncestor(hasTestTag("popular-card-$id")), useUnmergedTree = true)

    @Test fun homeCardsShowTheRatingAndReviewsNotFavorites() {
        home(weekly = true)
        inCard("app-2", "4.6").assertExists()
        inCard("app-2", "(12)").assertExists()
        for (count in listOf("+1,232", "1,232", "5,002")) inCard("app-2", count).assertDoesNotExist()
    }

    private fun charts(period: Period, refreshing: () -> Boolean = { false }) = rule.setContent {
        FreeSailTheme {
            Box(Modifier.size(960.dp, 440.dp).background(FsColors.Background)) {
                LeaderboardContent(
                    rows.map { it.copy(periodLikes = 88_888) }, period, null, {}, app = { null }, appsLoading = false, liked = false,
                    onOpen = {}, onInstall = {}, onLike = {}, refreshing = refreshing(),
                )
            }
        }
    }
    @Test fun likesOfAPeriodInChartsHaveAPlusAndFit() {
        charts(Period.Month)
        val count = rule.onAllNodes(hasText("+88,888"), useUnmergedTree = true)
        assertEquals(3, count.fetchSemanticsNodes().size)
        assertFalse("shown whole", layout(count[0]).hasVisualOverflow)
    }
    @Test fun allTimeLikesInChartsHaveNone() { charts(Period.All); text("5,001").assertExists() }

    // ---- Charts dim while another period loads

    @Test fun chartRowsDimWhileAnotherPeriodLoads() {
        var refreshing by mutableStateOf(false)
        charts(Period.All) { refreshing }
        fun brightest(): Float = rule.onNodeWithTag("chart-rows").captureToImage().toPixelMap().let { p ->
            (0 until p.width step 2).maxOf { x -> (0 until p.height / 4).maxOf { y -> p[x, y].green } }
        }
        val before = brightest()
        rule.runOnIdle { refreshing = true }
        assertTrue("dimmed", brightest() < before * 0.75f)
        rule.runOnIdle { refreshing = false }
        assertEquals(before, brightest(), 0.02f)
    }

    // ---- Home's rows stop below the top bar, however tall it is

    @Test fun aRowBroughtIntoViewStopsBelowTheTopBar() {
        var bar by mutableStateOf(60)
        val list = LazyListState(firstVisibleItemIndex = 1, firstVisibleItemScrollOffset = 120)
        home(weekly = true, listState = list) { bar.px }
        val card = rule.onNode(hasAnyAncestor(hasTestTag("popular-card-app-1")) and isFocusable())
        for (h in listOf(60, 110)) {
            rule.runOnIdle { bar = h; list.requestScrollToItem(1, 120) }
            rule.waitForIdle()
            rule.onNode(hasText(t(Category.Video.label)) and isFocusable()).requestFocus()
            rule.runOnIdle { list.requestScrollToItem(1, 120) }
            rule.waitForIdle()
            card.requestFocus()
            rule.waitForIdle()
            assertTrue("bar $h: card at ${card.getBoundsInRoot().top}", card.getBoundsInRoot().top >= h.px)
        }
    }

    // ---- Tags on the app page

    @Test fun tagsAreBadges() {
        rule.setContent { FreeSailTheme { Column(Modifier.width(300.px).testTag("column")) { HeroBadges("Modified version of a very long application name indeed", listOf("video player", "TOOLS", "third")) } } }
        text("Video player").assertIsDisplayed()
        text("Tools").assertIsDisplayed()
        rule.onNodeWithText("Third").assertDoesNotExist() // two at most, as before
        val column = rule.onNodeWithTag("column").getBoundsInRoot()
        val modified = rule.onNode(hasText("Modified version", substring = true), useUnmergedTree = true).getBoundsInRoot()
        assertTrue("stays inside", modified.right <= column.right)
        assertTrue("the rest goes below it", text("Video player").getBoundsInRoot().top >= modified.bottom)
    }

    @Test fun noTagsTakeNoRoom() {
        rule.setContent { FreeSailTheme { Column(Modifier.testTag("column")) { HeroBadges(null, listOf(" ")) } } }
        assertEquals(0.dp, rule.onNodeWithTag("column").getBoundsInRoot().let { it.bottom - it.top })
    }

    // ---- Trust

    @Test fun trustDetailsShowTheResultsIconInTheFlaggedColor() {
        val d = AppDetail(
            id = "a", name = "App", packageName = "p", certSha256 = "d".repeat(64), sourceType = "github",
            latest = Version(id = "v", versionCode = 1, versionName = "1.0", apkUrl = "https://github.com/a/b.apk", fileSha256 = "", certSha256 = "", scanStatus = "flagged",
                permissions = listOf("RECORD_AUDIO", "CAMERA", "READ_CONTACTS", "ACCESS_FINE_LOCATION").map { "android.permission.$it" }),
        )
        rule.setContent { FreeSailTheme { Column(Modifier.width(400.px).size(400.px)) { TrustCard(d, InstallState.NotInstalled, null) } } }
        rule.onNodeWithText(t(R.string.details)).requestFocus()
        rule.onNodeWithText(t(R.string.details)).performKeyInput { pressKey(Key.DirectionCenter) }
        rule.waitForIdle()
        val icon = rule.onNodeWithTag("trust-details-icon", useUnmergedTree = true)
        icon.assertIsDisplayed()
        assertTrue("orange", has(icon, Color(0xFFFF9447)))
    }

    private fun has(node: SemanticsNodeInteraction, c: Color): Boolean {
        val p = node.captureToImage().toPixelMap()
        fun near(a: Float, b: Float) = kotlin.math.abs(a - b) < 0.03f
        return (0 until p.width).any { x -> (0 until p.height).any { y -> p[x, y].let { near(it.red, c.red) && near(it.green, c.green) && near(it.blue, c.blue) } } }
    }

    // ---- Settings: "not allowed yet" is a sentence

    @Test fun theInstallPermissionSentenceShowsWholeInEveryLanguage() {
        var lang by mutableStateOf("en")
        rule.setContent { FreeSailTheme { androidx.compose.runtime.key(lang) { Column(Modifier.width(420.px)) { InstallPermission(allowed = false) } } } }
        val before = Lang.chosen
        try {
            for (l in listOf("en", "de", "es", "fr", "it", "pt")) {
                rule.runOnIdle { Lang.choose(l); lang = l }
                rule.waitForIdle()
                val sentence = layout(rule.onNodeWithText(t(R.string.allowed_no)))
                assertFalse("$l is cut", sentence.hasVisualOverflow || (0 until sentence.lineCount).any(sentence::isLineEllipsized))
                assertTrue("$l wraps", sentence.lineCount > 1)
            }
        } finally { rule.runOnIdle { Lang.choose(before) } }
    }

    // ---- Buttons

    @Test fun aDisabledButtonSaysSoAndKeepsTheFocus() {
        var enabled by mutableStateOf(true)
        var clicks = 0
        rule.setContent { FreeSailTheme { Column { FsButton("Check", { clicks++ }, enabled = enabled); FsButton("Other", {}) } } }
        val b = rule.onNodeWithText("Check")
        b.requestFocus()
        rule.runOnIdle { enabled = false }
        b.assertIsNotEnabled()
        b.assertIsFocused()
        b.performKeyInput { pressKey(Key.DirectionCenter) }
        rule.runOnIdle { assertEquals(0, clicks); enabled = true }
        b.assertIsEnabled()
        b.assertIsFocused()
        b.performKeyInput { pressKey(Key.DirectionCenter) }
        rule.runOnIdle { assertEquals(1, clicks) }
    }

    @Test fun theLoadingIndicatorTakesTheColorsOfItsKey() {
        rule.mainClock.autoAdvance = false
        rule.setContent { FreeSailTheme { Box(Modifier.testTag("key")) { FsContainedLoadingIndicator(size = 64.px, containerColor = Color.Yellow, indicatorColor = Color.Magenta) } } }
        rule.mainClock.advanceTimeBy(100)
        assertTrue(has(rule.onNodeWithTag("key"), Color.Yellow))
        assertTrue(has(rule.onNodeWithTag("key"), Color.Magenta))
    }

    // ---- A category without apps

    @Test fun anEmptyCategoryLeadsBackToAllApps() {
        var category by mutableStateOf<Category?>(Category.entries.last())
        rule.setContent {
            FreeSailTheme {
                AppsContent(
                    state = BrowseState.Loaded(if (category == null) listOf(AppSummary(id = "x", name = "X")) else emptyList(), null),
                    choice = BrowseChoice(category), counts = emptyMap(), grid = LazyGridState(),
                    onCategory = { category = it }, onChoice = {}, onRetry = {}, onEnd = {}, onOpenApp = {},
                )
            }
        }
        rule.onNodeWithText(t(R.string.browse_empty)).assertIsDisplayed()
        val all = rule.onNodeWithText(t(R.string.recovery_browse_all))
        all.requestFocus()
        all.performKeyInput { pressKey(Key.DirectionCenter) }
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(null, category) }
        rule.onNodeWithText(t(R.string.browse_empty)).assertDoesNotExist()
        rule.onNode(hasText(t(R.string.filter_all)) and isFocusable()).assertIsFocused() // not lost
    }

    // ---- The system's splash is as black as the logo screen after it

    @Test fun theSplashIsBlack() {
        val themed = ContextThemeWrapper(target, R.style.Theme_FreeSail_Splash)
        val v = TypedValue()
        assertTrue(themed.theme.resolveAttribute(androidx.core.splashscreen.R.attr.windowSplashScreenBackground, v, true))
        assertEquals(Color.Black.toArgb(), v.data)
    }
}
