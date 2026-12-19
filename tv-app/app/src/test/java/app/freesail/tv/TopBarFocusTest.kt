package app.freesail.tv

import app.freesail.tv.ui.Tab
import app.freesail.tv.ui.TopBarFocusTarget
import app.freesail.tv.ui.resolveTopBarFocusTarget
import org.junit.Assert.assertEquals
import org.junit.Test

class TopBarFocusTest {

    @Test
    fun topLevelTabsTargetTabRow() {
        for (tab in Tab.entries) {
            assertEquals(
                TopBarFocusTarget.Tab,
                resolveTopBarFocusTarget(
                    current = tab,
                    searchSelected = false,
                    codeSelected = false,
                    settingsSelected = false,
                    postSelected = false,
                ),
            )
        }
    }

    @Test
    fun quickActionRoutesTargetMatchingButton() {
        assertEquals(
            TopBarFocusTarget.Search,
            resolveTopBarFocusTarget(null, searchSelected = true, codeSelected = false, settingsSelected = false, postSelected = false),
        )
        assertEquals(
            TopBarFocusTarget.Code,
            resolveTopBarFocusTarget(null, searchSelected = false, codeSelected = true, settingsSelected = false, postSelected = false),
        )
        assertEquals(
            TopBarFocusTarget.Settings,
            resolveTopBarFocusTarget(null, searchSelected = false, codeSelected = false, settingsSelected = true, postSelected = false),
        )
        assertEquals(
            TopBarFocusTarget.Post,
            resolveTopBarFocusTarget(null, searchSelected = false, codeSelected = false, settingsSelected = false, postSelected = true),
        )
    }

    @Test
    fun pushedRoutesWithoutTopBarSelectionFallBackToTabRow() {
        // Route.App and Route.Setup pass current = null and all quick-action flags false.
        assertEquals(
            TopBarFocusTarget.Tab,
            resolveTopBarFocusTarget(null, searchSelected = false, codeSelected = false, settingsSelected = false, postSelected = false),
        )
    }

    @Test
    fun selectedTabTakesPrecedenceOverQuickActionFlags() {
        assertEquals(
            TopBarFocusTarget.Tab,
            resolveTopBarFocusTarget(Tab.Home, searchSelected = true, codeSelected = true, settingsSelected = true, postSelected = true),
        )
    }
}
