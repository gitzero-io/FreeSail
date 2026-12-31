package app.freesail.tv.util

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Dark, light, or what the device says (decision 0036). Dark unless something else is chosen in Settings.
 * [light] is Compose state that FsColors reads, so every screen changes at once.
 */
object Look {
    enum class Choice(val key: String) { Dark("dark"), Light("light"), System("system") }

    private var app: Context? = null
    var chosen by mutableStateOf(Choice.Dark); private set
    var light by mutableStateOf(false); private set

    private fun prefs(c: Context) = c.getSharedPreferences("freesail", Context.MODE_PRIVATE)

    fun init(context: Context) {
        val c = context.applicationContext.also { app = it }
        val key = prefs(c).getString("look", null)
        chosen = Choice.entries.firstOrNull { it.key == key } ?: Choice.Dark
        refresh(c)
    }

    fun choose(choice: Choice) {
        chosen = choice
        app?.let { prefs(it).edit().putString("look", choice.key).apply(); refresh(it) }
    }

    /** Also called when a screen is recreated, which is what happens when the device's own setting changes. */
    fun refresh(context: Context) { light = isLight(chosen, context.resources.configuration.uiMode) }

    internal fun isLight(choice: Choice, uiMode: Int): Boolean = when (choice) {
        Choice.Dark -> false
        Choice.Light -> true
        // A TV that doesn't say stays dark.
        Choice.System -> uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_NO
    }

    /** For tests of the colours. */
    internal fun show(light: Boolean) { this.light = light }
}
