package app.freesail.tv

import app.freesail.tv.ui.FsSpacing
import app.freesail.tv.ui.Sizing
import app.freesail.tv.ui.isHomeScrolled
import app.freesail.tv.ui.px
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeTopBarScrimTest {
    @After fun reset() = Sizing.update(960, 540)

    @Test fun homeScrolledActivatesImmediatelyPastZeroOffset() {
        assertFalse(isHomeScrolled(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 0))
        assertTrue(isHomeScrolled(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 1))
        assertTrue(isHomeScrolled(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 36))
        assertTrue(isHomeScrolled(firstVisibleItemIndex = 1, firstVisibleItemScrollOffset = 0))
    }

    @Test fun scrimCoversFullTopBarBandPlusBufferBeforeFading() {
        Sizing.update(1280, 720)
        val topBarBottom = FsSpacing.ScreenTop + 60.px
        val spec = homeTopBarScrimSpec()

        assertTrue(spec.solidHeight > topBarBottom)
        assertTrue(spec.fadeHeight.value > 0f)
        assertEquals(spec.solidHeight + spec.fadeHeight, spec.totalHeight)
        assertTrue(spec.solidStop in 0f..1f)
        assertTrue(spec.midFadeStop > spec.solidStop && spec.midFadeStop < 1f)
    }

    @Test fun scrimScalesWithSizing() {
        Sizing.update(960, 540)
        val standard = homeTopBarScrimSpec()
        Sizing.update(1280, 720)
        val hd = homeTopBarScrimSpec()

        assertTrue(hd.totalHeight > standard.totalHeight)
        assertEquals(standard.solidStop, hd.solidStop, 0.0001f)
    }
}
