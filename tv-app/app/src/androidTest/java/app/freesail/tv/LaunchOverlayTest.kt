package app.freesail.tv

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import app.freesail.tv.ui.LaunchOverlay
import app.freesail.tv.ui.theme.SystemMotion
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The launch logo: animated normally, still and without waits when animations are off. */
class LaunchOverlayTest {
    @get:Rule val rule = createComposeRule()
    private var finished = false

    private fun show(scale: Float) {
        SystemMotion.follow(scale)
        rule.mainClock.autoAdvance = false
        rule.setContent { LaunchOverlay(ready = true) { finished = true } }
        rule.mainClock.advanceTimeBy(100)
        rule.runOnIdle { }
    }

    @After fun reset() = SystemMotion.follow(1f)

    @Test fun animationsOffGoesStraightToHome() {
        show(0f)
        assertTrue(finished)
    }

    @Test fun theSloganIsUnderTheLogo() {
        show(0f)
        rule.onNodeWithTag("launch-slogan").assertIsDisplayed()
    }

    @Test fun animationsOnPlaysFirst() {
        show(1f)
        assertFalse(finished)
        rule.mainClock.advanceTimeBy(5_000)
        assertTrue(finished)
    }
}
