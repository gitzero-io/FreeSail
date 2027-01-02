package app.freesail.tv.util

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.freesail.tv.data.AppSummary
import app.freesail.tv.install.InstallState
import app.freesail.tv.install.InstalledInfo
import app.freesail.tv.install.installState

/** Something on this TV that has an update. [key] is one text per app and version, so each version is announced once. */
data class AppUpdate(val key: String, val name: String)

/** The catalog's apps that are on this TV in an older version, from the same developer. */
fun updatesOnTv(apps: List<AppSummary>, onTv: Map<String, InstalledInfo>): List<AppUpdate> = apps.mapNotNull { a ->
    val latest = a.latest?.versionCode ?: return@mapNotNull null
    AppUpdate("${a.packageName} $latest", a.name).takeIf { installState(onTv[a.packageName], latest, a.certSha256) == InstallState.UpdateAvailable }
}

/** The first names, and a sign that there are more. */
fun noticeText(names: List<String>, most: Int = 3): String = names.take(most).joinToString(", ") + if (names.size > most) ", …" else ""

/**
 * Android's notification about updates, for while FreeSail is closed (decision 0045). The check runs once a day
 * (UpdateCheckJob). An update that was announced, or seen in FreeSail, isn't announced again.
 */
class UpdateNotices(
    private val store: LockStore,
    private val show: (List<String>) -> Unit,
    private val hide: () -> Unit,
    /** Starts or stops the daily check. */
    private val schedule: (Boolean) -> Unit,
) {
    /** The switch in Settings. Android may still not allow it. */
    var on by mutableStateOf(store.read(OFF) == null); private set

    /** What the daily check found, while FreeSail isn't on screen. */
    fun found(updates: List<AppUpdate>) {
        val new = remember(updates)
        if (updates.isEmpty()) hide() else if (on && new) show(updates.map { it.name })
    }

    /** FreeSail is open and shows these itself. */
    fun seen(updates: List<AppUpdate>) { remember(updates); hide() }

    fun change(on: Boolean) {
        this.on = on
        store.write(mapOf(OFF to if (on) null else "1"))
        schedule(on)
        if (!on) hide()
    }

    /** Android's own question is asked once, when there is a first update to tell about. After that only from Settings. */
    fun mayAsk(): Boolean {
        if (!on || store.read(ASKED) != null) return false
        store.write(mapOf(ASKED to "1"))
        return true
    }

    /** True if one of them wasn't there before. */
    private fun remember(updates: List<AppUpdate>): Boolean {
        val known = store.read(KNOWN)?.split('\n')?.toSet().orEmpty()
        val now = updates.map { it.key }.toSet()
        if (now != known) store.write(mapOf(KNOWN to now.joinToString("\n").ifEmpty { null }))
        return !known.containsAll(now)
    }

    private companion object {
        const val OFF = "off"
        const val ASKED = "asked"
        const val KNOWN = "known"
    }
}
