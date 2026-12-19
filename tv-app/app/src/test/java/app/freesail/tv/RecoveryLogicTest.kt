package app.freesail.tv

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SearchOff
import app.freesail.tv.data.Period
import app.freesail.tv.ui.RecoveryAction
import app.freesail.tv.ui.RecoveryConfig
import app.freesail.tv.ui.fallbackPeriods
import app.freesail.tv.ui.searchRecoveryTerms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryLogicTest {
    @Test fun chartsEmptyPeriodOffersWorkingFallbacks() {
        assertEquals(listOf(Period.Month, Period.All), fallbackPeriods(Period.Week))
        assertEquals(listOf(Period.Month, Period.All), fallbackPeriods(Period.Rising))
        assertEquals(listOf(Period.All, Period.Week), fallbackPeriods(Period.Month))
        assertEquals(listOf(Period.Month, Period.Week), fallbackPeriods(Period.All))
    }

    @Test fun searchRecoveryIncludesPopularQueries() {
        val terms = searchRecoveryTerms()
        assertEquals(4, terms.size)
        assertTrue(terms.containsAll(listOf("Kodi", "YouTube", "Jellyfin")))
    }

    @Test fun recoveryConfigDefaultsRespectAutoFocusFlag() {
        val action = RecoveryAction(label = "Clear search", onClick = {})
        val searchConfig = RecoveryConfig(
            icon = Icons.Rounded.SearchOff,
            title = "No apps match",
            body = "Try a shorter name.",
            primaryAction = action,
            autoFocusPrimary = false,
        )
        assertFalse(searchConfig.autoFocusPrimary)
        assertFalse(searchConfig.registerTopBarDownTarget)
        assertFalse(searchConfig.isError)
        assertTrue(searchConfig.upToTopBar)

        val defaultConfig = RecoveryConfig(
            icon = Icons.Rounded.SearchOff,
            title = "Nothing here",
            body = "Install an app.",
            primaryAction = action,
        )
        assertTrue(defaultConfig.autoFocusPrimary)
        assertTrue(defaultConfig.registerTopBarDownTarget)
    }
}
