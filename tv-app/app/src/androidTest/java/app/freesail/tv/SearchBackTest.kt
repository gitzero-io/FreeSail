package app.freesail.tv

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.requestFocus
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.freesail.tv.ui.Welcome
import app.freesail.tv.util.t
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Back from Search, in the real app: Search is a tab, so it goes to the top bar first, then Home, then out. */
@OptIn(ExperimentalTestApi::class)
class SearchBackTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before fun start() {
        Welcome.markSeen(instrumentation.targetContext)
        MainActivity.hasPlayedLaunchReveal = true // no logo
        instrumentation.setInTouchMode(false)
        rule.mainClock.autoAdvance = false
        scenario = ActivityScenario.launch(MainActivity::class.java)
        settle()
        rule.waitUntil(10_000) { var f = false; scenario.onActivity { f = it.hasWindowFocus() }; f }
        rule.onNodeWithText(t(R.string.tab_apps)).requestFocus() // from Apps, so "Home" isn't just where it came from
        settle()
        rule.onNodeWithText(t(R.string.tab_search)).requestFocus()
        settle()
        assertTrue("Search is open", field())
    }

    @After fun end() { scenario.close() }

    private fun field() = rule.onAllNodesWithText(t(R.string.search_hint)).fetchSemanticsNodes().isNotEmpty()
    private fun settle(ms: Long = 1_500) {
        instrumentation.waitForIdleSync()
        rule.mainClock.advanceTimeBy(ms)
        rule.runOnIdle { }
        instrumentation.waitForIdleSync()
    }
    private fun press(key: Int) {
        val down = SystemClock.uptimeMillis()
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            val event = KeyEvent(down, SystemClock.uptimeMillis(), action, key, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD)
            assertTrue("key delivered", instrumentation.uiAutomation.injectInputEvent(event, true))
        }
        settle()
    }

    @Test fun backGoesToTheTabThenHomeThenOut() {
        press(KeyEvent.KEYCODE_DPAD_DOWN) // into the page
        rule.onNodeWithText(t(R.string.tab_search)).assertIsNotFocused()
        press(KeyEvent.KEYCODE_BACK)
        assertTrue("still on Search", field())
        rule.onNodeWithText(t(R.string.tab_search)).assertIsFocused()
        press(KeyEvent.KEYCODE_BACK)
        assertFalse("Search is closed", field())
        rule.onNodeWithText(t(R.string.tab_home)).assertIsFocused()
        rule.onNodeWithText(t(R.string.tab_home)).assertIsSelected()
        assertEquals(Lifecycle.State.RESUMED, scenario.state)
        press(KeyEvent.KEYCODE_BACK)
        rule.waitUntil(5_000) { scenario.state != Lifecycle.State.RESUMED }
    }

    @Test fun backFromAnotherTabLandsOnHomesTab() {
        rule.onNodeWithText(t(R.string.tab_apps)).requestFocus()
        settle()
        press(KeyEvent.KEYCODE_BACK)
        rule.onNodeWithText(t(R.string.tab_home)).assertIsFocused()
        rule.onNodeWithText(t(R.string.tab_home)).assertIsSelected()
        assertEquals(Lifecycle.State.RESUMED, scenario.state)
    }
}
