package app.freesail.tv

import app.freesail.tv.ui.heroReturnFocusKey
import app.freesail.tv.ui.heroReturnSlideIndex
import app.freesail.tv.ui.shouldSuppressHomeBringIntoView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFocusLogicTest {

    @Test
    fun heroReturnFocusKeyUsesHeroPrefix() {
        assertEquals("hero-app-42", heroReturnFocusKey("app-42"))
    }

    @Test
    fun heroReturnSlideIndexMatchesFeaturedAppOrFallsBackToZero() {
        val featured = listOf("app-1", "app-2", "app-3")
        assertEquals(0, heroReturnSlideIndex(null, featured))
        assertEquals(0, heroReturnSlideIndex("app-2", featured))
        assertEquals(1, heroReturnSlideIndex("hero-app-2", featured))
        assertEquals(2, heroReturnSlideIndex("hero-app-3", featured))
        assertEquals(0, heroReturnSlideIndex("hero-missing", featured))
        assertEquals(0, heroReturnSlideIndex("hero-app-1", emptyList()))
    }

    @Test
    fun suppressBringIntoViewOnlyForHeroOrUnscrolledPopularRow() {
        // Hero focused: always suppress bring-into-view.
        assertTrue(shouldSuppressHomeBringIntoView(carouselHasFocus = true, popularRowHasFocus = false, firstVisibleItemIndex = 0))
        assertTrue(shouldSuppressHomeBringIntoView(carouselHasFocus = true, popularRowHasFocus = false, firstVisibleItemIndex = 1))

        // Popular row focused while hero is still unscrolled at top: suppress competing scroll jump.
        assertTrue(shouldSuppressHomeBringIntoView(carouselHasFocus = false, popularRowHasFocus = true, firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 0))

        // Popular row focused while hero is partially scrolled (returning up from below): allow scrolling so row clears top bar.
        assertFalse(shouldSuppressHomeBringIntoView(carouselHasFocus = false, popularRowHasFocus = true, firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 120))

        // Popular row focused after hero scrolled off-screen: allow normal scrolling.
        assertFalse(shouldSuppressHomeBringIntoView(carouselHasFocus = false, popularRowHasFocus = true, firstVisibleItemIndex = 1, firstVisibleItemScrollOffset = 0))

        // Categories and lower rows: always allow default scrolling so scrim triggers.
        assertFalse(shouldSuppressHomeBringIntoView(carouselHasFocus = false, popularRowHasFocus = false, firstVisibleItemIndex = 0))
        assertFalse(shouldSuppressHomeBringIntoView(carouselHasFocus = false, popularRowHasFocus = false, firstVisibleItemIndex = 2))
    }
}
