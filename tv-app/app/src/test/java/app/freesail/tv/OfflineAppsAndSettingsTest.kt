package app.freesail.tv

import app.freesail.tv.ui.OfflineInstalledApp
import app.freesail.tv.ui.OfflineInstalledCandidate
import app.freesail.tv.ui.UpdateMessagePresentation
import app.freesail.tv.ui.UpdateMessageTone
import app.freesail.tv.ui.filterOfflineInstalledApps
import app.freesail.tv.ui.updateMessagePresentation
import app.freesail.tv.update.UpdateInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OfflineAppsAndSettingsTest {
    private val sampleUpdate = UpdateInfo(
        versionCode = 12,
        versionName = "0.5.0",
        url = "https://github.com/gitzero-io/FreeSail/releases/download/v0.5.0/FreeSail.apk",
        sha256 = "a".repeat(64),
        size = 8_000_000,
        notes = "Bug fixes",
    )

    @Test fun offlineFilterExcludesSystemAppsSelfAndNonLaunchable() {
        val candidates = listOf(
            OfflineInstalledCandidate("app.freesail.tv", "FreeSail", isSystemApp = false, isLaunchable = true),
            OfflineInstalledCandidate("com.android.tv.settings", "Settings", isSystemApp = true, isLaunchable = true),
            OfflineInstalledCandidate("org.videolan.vlc", "VLC for Android", isSystemApp = false, isLaunchable = true),
            OfflineInstalledCandidate("com.example.background", "Background Service", isSystemApp = false, isLaunchable = false),
            OfflineInstalledCandidate("org.xbmc.kodi", "Kodi", isSystemApp = false, isLaunchable = true),
            OfflineInstalledCandidate("com.example.blanklabel", "   ", isSystemApp = false, isLaunchable = true),
        )

        val result = filterOfflineInstalledApps(candidates, ownPackageName = "app.freesail.tv")

        assertEquals(
            listOf(
                OfflineInstalledApp("com.example.blanklabel", "com.example.blanklabel"),
                OfflineInstalledApp("org.xbmc.kodi", "Kodi"),
                OfflineInstalledApp("org.videolan.vlc", "VLC for Android"),
            ),
            result,
        )
    }

    @Test fun offlineFilterHandlesEmptyInput() {
        assertEquals(emptyList<OfflineInstalledApp>(), filterOfflineInstalledApps(emptyList(), ownPackageName = "app.freesail.tv"))
    }

    @Test fun updateMessageFlagsErrorsWhenAvailableIsNull() {
        assertEquals(
            UpdateMessagePresentation("Update check failed. Check your connection.", UpdateMessageTone.Error),
            updateMessagePresentation(
                available = null,
                message = "Update check failed. Check your connection.",
                failed = true,
            ),
        )
    }

    @Test fun updateMessageFlagsErrorsWhenAvailableIsPresent() {
        assertEquals(
            UpdateMessagePresentation("The update didn't download. Try again.", UpdateMessageTone.Error),
            updateMessagePresentation(
                available = sampleUpdate,
                message = "The update didn't download. Try again.",
                failed = true,
            ),
        )
    }

    @Test fun updateMessageKeepsNonErrorMessagesNeutral() {
        assertEquals(
            UpdateMessagePresentation("You have the latest version.", UpdateMessageTone.Neutral),
            updateMessagePresentation(
                available = null,
                message = "You have the latest version.",
                failed = false,
            ),
        )
        assertEquals(
            UpdateMessagePresentation("Download cancelled.", UpdateMessageTone.Neutral),
            updateMessagePresentation(
                available = sampleUpdate,
                message = "Download cancelled.",
                failed = false,
            ),
        )
    }

    @Test fun updateMessageReturnsNullWhenEmptyOrMissing() {
        assertNull(updateMessagePresentation(available = null, message = null, failed = false))
        assertNull(updateMessagePresentation(available = null, message = "   ", failed = true))
    }
}
