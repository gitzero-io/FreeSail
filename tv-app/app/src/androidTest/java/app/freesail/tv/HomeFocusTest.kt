package app.freesail.tv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.zIndex
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.tv.material3.CarouselState
import androidx.tv.material3.ExperimentalTvMaterial3Api
import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.LeaderRow
import app.freesail.tv.ui.FreeSailTheme
import app.freesail.tv.ui.FsSpacing
import app.freesail.tv.ui.HomeContent
import app.freesail.tv.ui.LocalDownTargets
import app.freesail.tv.ui.LocalReturnFocus
import app.freesail.tv.ui.LocalScreenKey
import app.freesail.tv.ui.LocalTopBarFocus
import app.freesail.tv.ui.Tab
import app.freesail.tv.ui.TopBar
import app.freesail.tv.ui.heroReturnFocusKey
import app.freesail.tv.util.RateAsk
import app.freesail.tv.util.t
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class HomeFocusTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val featuredApps = listOf(
        AppDetail(
            id = "app-1",
            name = "Alpha Player",
            description = "Fast media player for TV",
            tags = listOf("video"), category = "players",
            developerName = "Dev One",
            likeCount = 120,
            packageName = "com.example.alpha",
            certSha256 = "cert-1",
        ),
        AppDetail(
            id = "app-2",
            name = "Beta Music",
            description = "Clean audio player",
            tags = listOf("music"), category = "music",
            developerName = "Dev Two",
            likeCount = 90,
            packageName = "com.example.beta",
            certSha256 = "cert-2",
        ),
        AppDetail(
            id = "app-3",
            name = "Gamma Tools",
            description = "Handy TV utilities",
            tags = listOf("tools"), category = "files",
            developerName = "Dev Three",
            likeCount = 75,
            packageName = "com.example.gamma",
            certSha256 = "cert-3",
        ),
    )

    private val leaderRows = featuredApps.mapIndexed { index, app ->
        LeaderRow(
            rank = (index + 1).toLong(),
            appId = app.id,
            name = app.name,
            developerName = app.developerName,
            likeCount = app.likeCount,
            periodLikes = app.likeCount.toLong(),
        )
    }

    private val catalogApps = featuredApps.map { app ->
        AppSummary(
            id = app.id,
            name = app.name,
            description = app.description,
            developerName = app.developerName,
            likeCount = app.likeCount,
            packageName = app.packageName,
            certSha256 = app.certSha256,
            tags = app.tags, category = app.category,
        )
    }

    /** The part of a card that takes focus; the tag is on the card around it, with its text. */
    private fun card(id: String) = composeRule.onNode(hasAnyAncestor(hasTestTag("popular-card-$id")) and isFocusable())

    @Test
    fun slideTransitionKeepsFocusOnActiveSlide() {
        val carouselState = CarouselState(initialActiveItemIndex = 0)
        composeRule.setContent {
            FreeSailTheme {
                HomeContent(
                    featured = featuredApps,
                    rows = leaderRows,
                    allApps = catalogApps,
                    likedIds = emptySet(),
                    weekly = true,
                    onToggleLike = {},
                    onOpenApp = {},
                    onInstall = {},
                    onSeeAll = {},
                    onChooseCategory = {},
                    carouselState = carouselState,
                    autoScrollDurationMillis = 60_000L,
                )
            }
        }

        composeRule.onNodeWithTag("hero-action-app-1").requestFocus()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hero-action-app-1").assertIsFocused()

        // Navigate right past the action buttons (Install -> Details -> Like -> next slide).
        repeat(4) {
            if (carouselState.activeItemIndex == 0) {
                composeRule.onNodeWithTag("hero-carousel").performKeyInput {
                    pressKey(Key.DirectionRight)
                }
                composeRule.waitForIdle()
            }
        }

        assertEquals(1, carouselState.activeItemIndex)
        composeRule.onNodeWithTag("hero-action-app-2").assertIsFocused()
    }

    @Test
    fun movingDownToPopularRowKeepsListUnscrolled() {
        val listState = LazyListState()
        composeRule.setContent {
            FreeSailTheme {
                HomeContent(
                    featured = featuredApps,
                    rows = leaderRows,
                    allApps = catalogApps,
                    likedIds = emptySet(),
                    weekly = true,
                    onToggleLike = {},
                    onOpenApp = {},
                    onInstall = {},
                    onSeeAll = {},
                    onChooseCategory = {},
                    listState = listState,
                    autoScrollDurationMillis = 60_000L,
                )
            }
        }

        composeRule.onNodeWithTag("hero-action-app-1").requestFocus()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hero-action-app-1").assertIsFocused()

        composeRule.onNodeWithTag("hero-action-app-1").performKeyInput {
            pressKey(Key.DirectionDown)
        }
        composeRule.waitForIdle()

        card("app-1").assertIsFocused()
        assertEquals(0, listState.firstVisibleItemIndex)
        assertEquals(0, listState.firstVisibleItemScrollOffset)
    }

    @Test
    fun topRatedSitsBetweenTheBannersAndTheFavorites() {
        val listState = LazyListState()
        composeRule.setContent {
            FreeSailTheme {
                HomeContent(
                    featured = featuredApps,
                    rows = leaderRows,
                    topRated = catalogApps,
                    allApps = catalogApps,
                    likedIds = emptySet(),
                    weekly = true,
                    onToggleLike = {},
                    onOpenApp = {},
                    onInstall = {},
                    onSeeAll = {},
                    onChooseCategory = {},
                    listState = listState,
                    autoScrollDurationMillis = 60_000L,
                )
            }
        }

        composeRule.onNodeWithTag("hero-action-app-1").requestFocus()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hero-action-app-1").assertIsFocused()

        composeRule.onNodeWithTag("hero-action-app-1").performKeyInput {
            pressKey(Key.DirectionDown)
        }
        composeRule.waitForIdle()

        fun rated(id: String) = composeRule.onNode(hasAnyAncestor(hasTestTag("rated-$id")) and isFocusable())
        rated("app-1").assertIsFocused()
        assertEquals(0, listState.firstVisibleItemIndex)
        assertEquals(0, listState.firstVisibleItemScrollOffset)

        rated("app-1").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.waitForIdle()
        card("app-1").assertIsFocused()
        card("app-1").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.waitForIdle()
        rated("app-1").assertIsFocused()
        rated("app-1").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hero-action-app-1").assertIsFocused()
    }

    @Test
    fun recentlyAddedIsTheFirstRowUnderTheBanners() {
        val listState = LazyListState()
        composeRule.setContent {
            FreeSailTheme {
                HomeContent(
                    featured = featuredApps,
                    rows = leaderRows,
                    recent = catalogApps,
                    topRated = catalogApps,
                    allApps = catalogApps,
                    likedIds = emptySet(),
                    weekly = true,
                    onToggleLike = {},
                    onOpenApp = {},
                    onInstall = {},
                    onSeeAll = {},
                    onChooseCategory = {},
                    listState = listState,
                    autoScrollDurationMillis = 60_000L,
                )
            }
        }

        composeRule.onNodeWithTag("hero-action-app-1").requestFocus()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hero-action-app-1").assertIsFocused()

        composeRule.onNodeWithTag("hero-action-app-1").performKeyInput {
            pressKey(Key.DirectionDown)
        }
        composeRule.waitForIdle()

        fun recent(id: String) = composeRule.onNode(hasAnyAncestor(hasTestTag("recent-$id")) and isFocusable())
        fun rated(id: String) = composeRule.onNode(hasAnyAncestor(hasTestTag("rated-$id")) and isFocusable())
        recent("app-1").assertIsFocused()
        assertEquals(0, listState.firstVisibleItemIndex)
        assertEquals(0, listState.firstVisibleItemScrollOffset)

        recent("app-1").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.waitForIdle()
        rated("app-1").assertIsFocused()
        rated("app-1").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.waitForIdle()
        recent("app-1").assertIsFocused()
        recent("app-1").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hero-action-app-1").assertIsFocused()
    }

    @Test
    fun pressingDownFromTopBarRestoresFocusedRow() {
        val topBarFocus = FocusRequester()
        composeRule.setContent {
            FreeSailTheme {
                val returnFocus = remember { mutableStateOf<String?>(null) }
                val downTargets = remember { mutableStateMapOf<String, FocusRequester>() }
                CompositionLocalProvider(
                    LocalReturnFocus provides returnFocus,
                    LocalTopBarFocus provides topBarFocus,
                    LocalDownTargets provides downTargets,
                    LocalScreenKey provides "tab-Home",
                ) {
                    Box(Modifier.fillMaxSize()) {
                        HomeContent(
                            featured = featuredApps,
                            rows = leaderRows,
                            allApps = catalogApps,
                            likedIds = emptySet(),
                            weekly = true,
                            onToggleLike = {},
                            onOpenApp = {},
                            onInstall = {},
                            onSeeAll = {},
                            onChooseCategory = {},
                            autoScrollDurationMillis = 60_000L,
                        )
                        TopBar(
                            current = Tab.Home,
                            onSelect = {},
                            onSearch = {},
                            searchSelected = false,
                            onCode = {},
                            codeSelected = false,
                            onPost = {},
                            postSelected = false,
                            onSettings = {},
                            settingsSelected = false,
                            updateReady = false,
                            overlay = true,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(
                                    start = FsSpacing.ScreenHorizontal,
                                    end = FsSpacing.ScreenHorizontal,
                                    top = FsSpacing.ScreenTop,
                                )
                                .zIndex(2f),
                        )
                    }
                }
            }
        }

        card("app-1").requestFocus()
        composeRule.waitForIdle()
        card("app-1").assertIsFocused()

        composeRule.runOnUiThread { topBarFocus.requestFocus() }
        composeRule.waitForIdle()

        val homeTabLabel = t(Tab.Home.label)
        composeRule.onNodeWithText(homeTabLabel).assertIsFocused()
        composeRule.onNodeWithText(homeTabLabel).performKeyInput {
            pressKey(Key.DirectionDown)
        }
        composeRule.waitForIdle()

        card("app-1").assertIsFocused()
    }

    @Test
    fun backFromAnAppOpenedWithTheBannersDetailsReturnsToDetails() = backFromBanner("hero-details-app-1", heroReturnFocusKey("app-1", details = true))

    @Test
    fun backFromAnAppOpenedWithTheBannersMainButtonReturnsToIt() = backFromBanner("hero-action-app-1", heroReturnFocusKey("app-1"))

    private fun backFromBanner(pressed: String, key: String) {
        var showHome by mutableStateOf(true)
        val returnFocus = mutableStateOf<String?>(null)
        val open: (String) -> Unit = { id ->
            // Mirrors MainActivity's open handler before hero overrides with hero-scoped key.
            returnFocus.value = id
            showHome = false
        }

        composeRule.setContent {
            FreeSailTheme {
                val topBarFocus = remember { FocusRequester() }
                val downTargets = remember { mutableStateMapOf<String, FocusRequester>() }
                CompositionLocalProvider(
                    LocalReturnFocus provides returnFocus,
                    LocalTopBarFocus provides topBarFocus,
                    LocalDownTargets provides downTargets,
                    LocalScreenKey provides "tab-Home",
                ) {
                    if (showHome) {
                        HomeContent(
                            featured = featuredApps,
                            rows = leaderRows,
                            allApps = catalogApps,
                            likedIds = emptySet(),
                            weekly = true,
                            onToggleLike = {},
                            onOpenApp = open,
                            onInstall = open,
                            onSeeAll = {},
                            onChooseCategory = {},
                            autoScrollDurationMillis = 60_000L,
                        )
                    } else {
                        Box(Modifier.fillMaxSize())
                    }
                }
            }
        }

        // By the remote, from the main button: focus asked for directly is sent on to that button.
        composeRule.onNodeWithTag("hero-action-app-1").requestFocus()
        composeRule.waitForIdle()
        if (pressed != "hero-action-app-1") composeRule.onNodeWithTag("hero-action-app-1").performKeyInput { pressKey(Key.DirectionRight) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(pressed).assertIsFocused()
        composeRule.onNodeWithTag(pressed).performKeyInput { pressKey(Key.DirectionCenter) }
        composeRule.waitForIdle()

        assertEquals(key, returnFocus.value)
        assertEquals(false, showHome)

        // Simulate pressing Back from AppScreen back to HomeScreen.
        composeRule.runOnUiThread { showHome = true }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(pressed).assertIsFocused()
        card("app-1").assertIsNotFocused()
    }

    // ---- The question for a rating, under the banners (decision 0024)

    @Test
    fun theQuestionIsOneDownFromTheBannerAndNotNowGoesBackThere() {
        var ask by mutableStateOf<RateAsk?>(RateAsk(catalogApps[1]))
        var rated = 0
        composeRule.setContent {
            FreeSailTheme {
                HomeContent(
                    featured = featuredApps, rows = leaderRows, allApps = catalogApps, likedIds = emptySet(), weekly = true,
                    onToggleLike = {}, onOpenApp = {}, onInstall = {}, onSeeAll = {}, onChooseCategory = {},
                    ask = ask, onRate = { rated = it; ask = ask?.copy(stars = it, note = RateAsk.Note.Saved) }, onRateLater = { ask = null },
                    carouselState = CarouselState(initialActiveItemIndex = 0), autoScrollDurationMillis = 60_000L,
                )
            }
        }
        composeRule.onNodeWithText(t(R.string.ask_title, catalogApps[1].name)).assertExists()
        composeRule.onNodeWithTag("hero-action-app-1").requestFocus()
        composeRule.waitForIdle()
        fun press(key: Key) { composeRule.onNodeWithTag("hero-carousel").performKeyInput { pressKey(key) }; composeRule.waitForIdle() }
        press(Key.DirectionDown)
        composeRule.onNodeWithTag("ask-star-3").assertIsFocused()
        press(Key.DirectionRight)
        press(Key.DirectionCenter)
        assertEquals(4, rated)
        composeRule.onNodeWithTag("ask-star-4").assertIsFocused() // the stars stay for a change of mind
        press(Key.DirectionRight); press(Key.DirectionRight)
        composeRule.onNodeWithTag("ask-later").assertIsFocused()
        press(Key.DirectionCenter)
        composeRule.onNodeWithTag("rate-card").assertDoesNotExist()
        composeRule.onNodeWithTag("hero-action-app-1").assertIsFocused()
        press(Key.DirectionDown)
        card("app-1").assertIsFocused() // the next row is reachable again
    }
}
