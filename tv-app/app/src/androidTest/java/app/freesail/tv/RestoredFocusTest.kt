package app.freesail.tv

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.lifecycle.ViewModel
import androidx.test.core.app.ApplicationProvider
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.Pairing
import app.freesail.tv.ui.AppsContent
import app.freesail.tv.ui.FreeSailTheme
import app.freesail.tv.ui.FsButton
import app.freesail.tv.ui.FsSpacing
import app.freesail.tv.ui.LoadFailed
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import app.freesail.tv.ui.LocalTopBarHasFocus
import app.freesail.tv.ui.PostCard
import app.freesail.tv.ui.PostContent
import app.freesail.tv.ui.ResetActions
import app.freesail.tv.ui.ReturnFocusScope
import app.freesail.tv.ui.RouteOwner
import app.freesail.tv.ui.RouteStack
import app.freesail.tv.ui.TrustFacts
import app.freesail.tv.ui.homeRecoveryInsets
import app.freesail.tv.ui.pageViewModel
import app.freesail.tv.ui.px
import app.freesail.tv.ui.returnFocusTarget
import app.freesail.tv.util.AppFilter
import app.freesail.tv.util.BrowseChoice
import app.freesail.tv.util.BrowseSort
import app.freesail.tv.util.BrowseState
import app.freesail.tv.util.Category
import app.freesail.tv.util.Kind
import app.freesail.tv.util.Tone
import app.freesail.tv.util.TrustLine
import app.freesail.tv.util.t
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** What the redesign had dropped: sorting, paging and empty categories in Apps, and where focus and lines go. */
@OptIn(ExperimentalTestApi::class)
class RestoredFocusTest {
    @get:Rule val rule = createComposeRule()

    private fun button(text: String) = rule.onNodeWithText(text)
    private fun press(text: String) {
        button(text).requestFocus()
        rule.waitForIdle()
        button(text).performKeyInput { pressKey(Key.DirectionCenter) }
        rule.waitForIdle()
    }

    // ---- Settings: Reset app data

    @Test fun resetGoesToCancelAndCancelGoesBackToReset() {
        var erased = 0
        rule.setContent { FreeSailTheme { Column { FsButton("Tab", {}); ResetActions { erased++ } } } }
        press(t(R.string.reset_data))
        button(t(R.string.cancel)).assertIsFocused() // the safe answer
        button(t(R.string.cancel)).performKeyInput { pressKey(Key.DirectionCenter) }
        rule.waitForIdle()
        button(t(R.string.reset_data)).assertIsFocused()
        assertEquals(0, erased)
    }

    // ---- Post: New code

    @Test fun newCodeKeepsFocusInTheCardAndEndsOnTheNewButton() {
        var pairing by mutableStateOf<Pairing?>(Pairing("t1", "123456", "2030-01-01T00:00:00Z"))
        var error by mutableStateOf<String?>(null)
        var tabFocused = false
        rule.mainClock.autoAdvance = false // the loading animation never rests
        rule.setContent {
            FreeSailTheme {
                Column {
                    Box(Modifier.onFocusChanged { if (it.hasFocus) tabFocused = true }) { FsButton("Tab", {}) }
                    PostCard(pairing, null, error) { pairing = null; error = null }
                }
            }
        }
        fun settle() { rule.mainClock.advanceTimeBy(600); rule.runOnIdle {} }
        settle()
        button(t(R.string.new_code)).requestFocus(); settle()
        tabFocused = false
        button(t(R.string.new_code)).performKeyInput { pressKey(Key.DirectionCenter) }; settle()
        rule.onNodeWithTag("post-loading").assertIsFocused()
        rule.runOnIdle { pairing = Pairing("t2", "654321", "2030-01-01T00:00:00Z") }; settle()
        button(t(R.string.new_code)).assertIsFocused()
        // The same when there is no answer.
        button(t(R.string.new_code)).performKeyInput { pressKey(Key.DirectionCenter) }; settle()
        rule.runOnIdle { error = "offline" }; settle()
        button(t(R.string.try_again)).assertIsFocused()
        assertEquals(false, tabFocused)
    }

    /** The server often answers within a frame or two, while the old card is still fading out. */
    @Test fun aQuickNewCodeKeepsFocusToo() {
        var pairing by mutableStateOf<Pairing?>(Pairing("t0", "123456", "2030-01-01T00:00:00Z"))
        var tabFocused = false
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val topBarHasFocus = remember { mutableStateOf(false) }
            CompositionLocalProvider(LocalTopBarHasFocus provides topBarHasFocus) {
                FreeSailTheme {
                    Column {
                        Box(Modifier.onFocusChanged { topBarHasFocus.value = it.hasFocus; if (it.hasFocus) tabFocused = true }) { FsButton("Tab", {}) }
                        PostCard(pairing, null, null) { pairing = null }
                    }
                }
            }
        }
        fun settle() { rule.mainClock.advanceTimeBy(600); rule.runOnIdle {} }
        settle()
        button(t(R.string.new_code)).requestFocus(); settle()
        tabFocused = false
        for (frames in listOf(0, 1, 2, 3, 5, 8, 12)) {
            button(t(R.string.new_code)).performKeyInput { pressKey(Key.DirectionCenter) }
            repeat(frames) { rule.mainClock.advanceTimeByFrame(); rule.runOnIdle {} }
            rule.runOnIdle { pairing = Pairing("t$frames-new", "654321", "2030-01-01T00:00:00Z") }
            settle()
            assertEquals("after $frames frames", false, tabFocused)
            button(t(R.string.new_code)).assertIsFocused()
        }
    }

    // ---- Back to the app you came from

    @Test fun backReturnsToTheCardThatWasOpened() {
        val returnFocus = mutableStateOf<String?>(null)
        var page by mutableStateOf("list")
        rule.setContent {
            FreeSailTheme {
                // As in MainActivity: the page that is left stays a moment while it fades out.
                AnimatedContent(page, label = "pages") { shown ->
                    ReturnFocusScope(shown == page, returnFocus) {
                        if (shown == "list") Column {
                            listOf("a", "b", "c").forEach { FsButton(it, { returnFocus.value = it; page = "app" }, Modifier.returnFocusTarget(it)) }
                        } else FsButton("App page", {})
                    }
                }
            }
        }
        press("b")
        assertEquals("b", returnFocus.value) // the list fading out must not use it up
        button("App page").requestFocus()
        rule.runOnIdle { page = "list" }
        rule.waitForIdle()
        button("b").assertIsFocused()
        assertEquals(null, returnFocus.value)
    }

    class PageVm : ViewModel() { init { made++ } companion object { var made = 0 } }

    @Test fun aPageFadingOutAfterBackIsNotStartedAgain() {
        PageVm.made = 0
        val nav = RouteStack<String> { true }.apply { push("app") }
        var tick by mutableStateOf(0)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            AnimatedContent(nav.top, label = "pages") { entry ->
                if (entry != null) RouteOwner(nav, entry, ApplicationProvider.getApplicationContext()) {
                    pageViewModel<PageVm>("app")
                    BasicText("page $tick")
                }
            }
        }
        rule.mainClock.advanceTimeBy(1_000)
        rule.runOnIdle { nav.pop() }
        repeat(3) { rule.mainClock.advanceTimeByFrame(); rule.runOnIdle { tick++ } } // composed again on its way out
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithText("page", substring = true).assertExists()
        assertEquals(1, PageVm.made)
    }

    // ---- Apps

    private var state by mutableStateOf<BrowseState>(BrowseState.Loading)
    private var choice by mutableStateOf(BrowseChoice())
    private var ends = 0
    private var retries = 0
    private fun apps(n: Int) = BrowseState.Loaded((1..n).map { AppSummary(id = "$it", name = "App $it", packageName = "p$it") }, "next")

    private fun showApps(focusFirst: Boolean = false) = rule.setContent {
        FreeSailTheme {
            Column {
                FsButton("Tab", {})
                AppsContent(
                    state, choice, mapOf("games" to 2, "servers" to 1), LazyGridState(),
                    onCategory = { choice = BrowseChoice(it, choice.sort, only = choice.only) }, onChoice = { choice = it }, onRetry = { retries++ }, onEnd = { ends++ },
                    onOpenApp = {}, focusFirstCard = focusFirst,
                )
            }
        }
    }

    private fun card(id: String) = rule.onNode((hasTestTag("app-$id") or hasAnyAncestor(hasTestTag("app-$id"))) and isFocusable())

    @Test fun everySortCanBeChosen() {
        state = apps(8)
        showApps()
        BrowseSort.entries.reversed().forEach {
            press(t(it.label))
            assertEquals(it, choice.sort)
        }
    }

    @Test fun aGroupOpensItsKindsAndFiltersStay() {
        state = apps(8)
        choice = BrowseChoice(Category.Video)
        showApps()
        press(t(AppFilter.Open.label))
        press(t(Kind.Servers.label) + " · 1")
        assertEquals(BrowseChoice(Category.Video, kind = Kind.Servers, only = setOf(AppFilter.Open)), choice)
        press(t(AppFilter.Open.label)) // off again
        assertEquals(emptySet<AppFilter>(), choice.only)
        rule.runOnIdle { choice = BrowseChoice(Category.Games) }
        rule.onNodeWithText(t(Kind.Servers.label), substring = true).assertDoesNotExist()
    }

    @Test fun nearTheEndTheNextPageIsAskedFor() {
        state = apps(30)
        showApps()
        rule.waitForIdle()
        assertEquals(0, ends)
        rule.onNodeWithTag("apps-grid").performScrollToIndex(29)
        rule.waitForIdle()
        assertTrue(ends > 0)
    }

    @Test fun anEmptyCategorySaysSoAndShowsNoApps() {
        choice = BrowseChoice(Category.Kids)
        state = BrowseState.Loaded(emptyList(), null)
        showApps(focusFirst = true)
        rule.waitForIdle()
        button(t(R.string.browse_empty)).assertIsDisplayed()
        rule.onNodeWithTag("apps-grid").assertDoesNotExist()
        button(t(Category.Kids.label)).assertIsFocused()
    }

    @Test fun aCategoryPickedElsewhereLandsOnItsFirstApp() {
        choice = BrowseChoice(Category.Games)
        state = apps(8)
        showApps(focusFirst = true)
        rule.waitForIdle()
        card("1").assertIsFocused()
    }

    @Test fun tryAgainLeavesFocusOnTheCategoryNotTheTopBar() {
        choice = BrowseChoice(Category.Games)
        state = BrowseState.Failed("offline")
        showApps()
        press(t(R.string.try_again))
        assertEquals(1, retries)
        rule.mainClock.autoAdvance = false
        rule.runOnIdle { state = BrowseState.Loading }
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("${t(Category.Games.label)} · 2").assertIsFocused()
    }

    // ---- App page: what it can access, and where it comes from

    @Test fun permissionsAndSourceShowInALowCard() {
        var room by mutableStateOf(110)
        rule.setContent {
            FreeSailTheme {
                Box(Modifier.width(283.px).height(room.px)) {
                    TrustFacts(
                        TrustLine(R.string.trust_scan_clean, tone = Tone.Good), TrustLine(R.string.trust_scan_none),
                        "Can access the microphone, your contacts and 2 more.", "Downloaded from github.com/someone/something",
                    )
                }
            }
        }
        for (r in listOf(200, 110, 80, 75)) {
            rule.runOnIdle { room = r }
            rule.waitForIdle()
            listOf("Can access", "Downloaded from").forEach {
                val node = rule.onNodeWithText(it, substring = true)
                node.assertIsDisplayed()
                assertTrue("$it is cut off at $r", node.getBoundsInRoot().bottom <= r.px)
            }
        }
    }

    // ---- Home: the offline screen

    @Test fun homesErrorStartsBelowTheTopBar() {
        rule.setContent { FreeSailTheme { LoadFailed("offline", {}, homeRecoveryInsets()) } }
        assertTrue(button(t(R.string.recovery_offline_title)).getBoundsInRoot().top >= FsSpacing.ScreenTop + 60.px)
        button(t(R.string.try_again)).assertIsDisplayed()
    }

    @Test fun leftFromThePostCardReachesBackUnderTheTopBar() {
        var backs = 0
        rule.setContent {
            FreeSailTheme {
                Column {
                    FsButton("My apps", {}, Modifier.height(60.px).padding(start = 1040.px))
                    PostContent(Pairing("t1", "123456", "2030-01-01T00:00:00Z"), null, null, {}, { backs++ })
                }
            }
        }
        val card = button(t(R.string.new_code))
        card.requestFocus()
        rule.waitForIdle()
        card.performKeyInput { pressKey(Key.DirectionLeft) }
        rule.waitForIdle()
        rule.onNodeWithTag("post-back").assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        rule.waitForIdle()
        assertEquals(1, backs)
        rule.onNodeWithTag("post-back").performKeyInput { pressKey(Key.DirectionRight) }
        rule.waitForIdle()
        card.assertIsFocused()
    }
}
