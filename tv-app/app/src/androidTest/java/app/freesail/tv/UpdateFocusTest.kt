package app.freesail.tv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.test.junit4.createComposeRule
import app.freesail.tv.ui.FreeSailTheme
import app.freesail.tv.ui.FsButton
import app.freesail.tv.ui.UpdateActions
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Settings, "Check for updates": where the remote's focus is after each answer. */
class UpdateFocusTest {
    @get:Rule val rule = createComposeRule()
    private var available by mutableStateOf(false)
    private var highlight by mutableStateOf(false)
    private var checking by mutableStateOf(false)
    private var downloading by mutableStateOf(false)
    private var where = ""
    private val main = FocusRequester()
    private val below = FocusRequester()

    // "Tab" comes first, like the top bar: that's where lost focus ends up.
    @Before fun show() = rule.setContent {
        FreeSailTheme {
            Column {
                Box(Modifier.onFocusChanged { if (it.hasFocus) where = "tab" }) {
                    FsButton("Tab", {}, Modifier.focusRequester(remember { FocusRequester() }))
                }
                Box(Modifier.onFocusChanged { if (it.hasFocus) where = "update" }) {
                    UpdateActions(available, highlight, downloading, checking, main, {}, {}, {}, {})
                }
                Box(Modifier.onFocusChanged { if (it.hasFocus) where = "below" }) {
                    FsButton("Below", {}, Modifier.focusRequester(below))
                }
            }
        }
    }

    private fun focus(target: FocusRequester) {
        rule.runOnIdle { target.requestFocus() }
        rule.waitForIdle()
    }

    private fun change(block: () -> Unit) {
        rule.runOnIdle { where = if (where == "below") "below" else ""; block() }
        rule.waitForIdle()
    }

    /** "" means focus never left the button (no new focus event). */
    private fun assertOnUpdate() = assertEquals(true, where == "update" || where == "")

    @Test fun updateFoundFocusesUpdateNow() {
        focus(main)
        change { checking = true }
        assertOnUpdate()
        change { checking = false; available = true; highlight = true }
        assertEquals("update", where)
    }

    @Test fun noUpdateOrAnErrorKeepsFocusOnTheButton() {
        focus(main)
        change { checking = true }
        change { checking = false } // both answers leave the buttons as they were
        assertOnUpdate()
    }

    @Test fun pressingLaterMovesToUpdateNow() {
        available = true; highlight = true
        rule.waitForIdle()
        focus(main)
        change { highlight = false }
        assertOnUpdate()
    }

    @Test fun focusElsewhereIsNotTaken() {
        focus(main)
        change { checking = true }
        focus(below)
        change { checking = false; available = true; highlight = true }
        assertEquals("below", where)
        change { highlight = false }
        assertEquals("below", where)
    }

    @Test fun downloadingKeepsFocusOnTheButton() {
        available = true
        rule.waitForIdle()
        focus(main)
        change { downloading = true }
        assertOnUpdate()
        change { downloading = false }
        assertOnUpdate()
    }
}
