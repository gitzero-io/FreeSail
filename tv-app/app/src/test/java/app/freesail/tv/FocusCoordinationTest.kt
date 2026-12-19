package app.freesail.tv

import app.freesail.tv.data.AppSummary
import app.freesail.tv.ui.FocusSlotState
import app.freesail.tv.ui.SearchSubmitFocusState
import app.freesail.tv.util.SearchState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusCoordinationTest {

    // ------------------------------------------------------------ FocusSlotState

    @Test
    fun focusSlotDoesNotRestoreWhenContainerNeverHeldFocus() {
        val slot = FocusSlotState("idle")
        slot.onKeyChanged("downloading")
        assertFalse(slot.pendingRestore)

        slot.onKeyChanged("installing")
        assertFalse(slot.pendingRestore)

        slot.onKeyChanged("upToDate")
        assertFalse(slot.pendingRestore)
    }

    @Test
    fun focusSlotRestoresAcrossStateTransitionsWhenContainerHeldFocus() {
        val slot = FocusSlotState("idle")
        slot.onFocusChanged(true)

        // State changes while button inside container is focused.
        slot.onKeyChanged("downloading")
        assertTrue(slot.pendingRestore)

        // Old button detaches before next-frame restore runs.
        slot.onFocusChanged(false)
        assertTrue(slot.pendingRestore)

        // Replacement button receives focus on next frame.
        slot.consumeRestore(succeeded = true)
        assertFalse(slot.pendingRestore)
        slot.onFocusChanged(true)

        // Subsequent transition also preserves focus.
        slot.onKeyChanged("installing")
        assertTrue(slot.pendingRestore)
    }

    @Test
    fun focusSlotDoesNotStealFocusAfterUserMovesElsewhere() {
        val slot = FocusSlotState("downloading")
        slot.onFocusChanged(true)

        // User moves focus down to Screenshots or up to TopBar.
        slot.onFocusChanged(false)

        // Background install transitions happen while user is elsewhere.
        slot.onKeyChanged("installing")
        assertFalse(slot.pendingRestore)

        slot.onKeyChanged("upToDate")
        assertFalse(slot.pendingRestore)
    }

    @Test
    fun focusSlotCarriesPendingRestoreAcrossEmptyLoadingPhaseUnlessTopBarFocused() {
        val slot = FocusSlotState("qr-1")
        slot.onFocusChanged(true)

        // User clicks "New code" -> intermediate loading phase has no focusable button.
        slot.onKeyChanged("loading")
        assertTrue(slot.pendingRestore)
        slot.onFocusChanged(false)
        slot.consumeRestore(succeeded = false)
        assertTrue(slot.pendingRestore)

        // New QR code arrives -> still pending restore.
        slot.onKeyChanged("qr-2")
        assertTrue(slot.pendingRestore)
        slot.consumeRestore(succeeded = true)
        assertFalse(slot.pendingRestore)
    }

    @Test
    fun focusSlotCancelsPendingRestoreWhenTopBarTakesFocus() {
        val slot = FocusSlotState("qr-1")
        slot.onFocusChanged(true)
        slot.onKeyChanged("loading")
        slot.onFocusChanged(false)
        slot.consumeRestore(succeeded = false)
        assertTrue(slot.pendingRestore)

        // User navigates up to TopBar during loading.
        slot.onTopBarFocusChanged(true)
        assertFalse(slot.pendingRestore)

        // New QR code arrives -> must NOT pull focus out of TopBar.
        slot.onKeyChanged("qr-2")
        assertFalse(slot.pendingRestore)
    }

    // ------------------------------------------------------------ SearchSubmitFocusState

    private val sampleResults = SearchState.Results(
        query = "kodi",
        apps = listOf(AppSummary(id = "app-1", name = "Kodi")),
        next = null,
    )

    @Test
    fun searchSubmitAdvancesOnceWhenResultsRenderWhileUserStaysOnPill() {
        val focus = SearchSubmitFocusState()
        focus.onSubmitted(pillCurrentlyFocused = false)
        focus.onPillFocusChanged(pillFocused = true, editing = false)

        // Still loading -> do not advance yet.
        assertFalse(focus.shouldAdvance(SearchState.Loading, pillFocused = true, editing = false))

        // Results arrive while pill still holds focus -> advance once.
        assertTrue(focus.shouldAdvance(sampleResults, pillFocused = true, editing = false))
        focus.onAdvanced()
        assertFalse(focus.shouldAdvance(sampleResults, pillFocused = true, editing = false))
    }

    @Test
    fun searchSubmitDoesNotStealFocusIfUserNavigatedAwayFromPill() {
        val focus = SearchSubmitFocusState()
        focus.onSubmitted(pillCurrentlyFocused = true)

        // User moves up to TopBar or right to VoiceButton while loading.
        focus.onPillFocusChanged(pillFocused = false, editing = false)

        // Results arrive -> must stay where the user moved.
        assertFalse(focus.shouldAdvance(sampleResults, pillFocused = false, editing = false))
        // Even if the user later returns to the pill, do not unexpectedly bounce down.
        assertFalse(focus.shouldAdvance(sampleResults, pillFocused = true, editing = false))
    }

    @Test
    fun searchSubmitAdvancesWhenResultsAlreadyLoadedOnSubmit() {
        val focus = SearchSubmitFocusState()
        focus.onSubmitted(pillCurrentlyFocused = true)

        assertTrue(focus.shouldAdvance(sampleResults, pillFocused = true, editing = false))
        focus.onAdvanced()
        assertFalse(focus.pendingAdvance)
    }

    @Test
    fun searchSubmitCancelsOnEmptyOrFailedStatesOrReEditing() {
        val focus = SearchSubmitFocusState()
        focus.onSubmitted(pillCurrentlyFocused = true)
        focus.onSearchStateChanged(SearchState.NoResults("zzz"))
        assertFalse(focus.pendingAdvance)

        focus.onSubmitted(pillCurrentlyFocused = true)
        focus.onSearchStateChanged(SearchState.Failed("offline"))
        assertFalse(focus.pendingAdvance)

        focus.onSubmitted(pillCurrentlyFocused = true)
        focus.onEditingChanged(editing = true)
        assertFalse(focus.pendingAdvance)
    }
}
