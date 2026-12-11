package app.freesail.tv.util

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.freesail.tv.R
import java.util.Locale

/**
 * The app's language: the TV's, unless one is chosen in Settings. The strings
 * are Compose state, so every screen redraws in the new language at once.
 */
object Lang {
    /** Language tag to its own name, in Settings order. Each has a res/values-xx folder. */
    val CHOICES = listOf(
        "en" to "English", "es" to "Español", "pt" to "Português", "fr" to "Français", "de" to "Deutsch", "it" to "Italiano",
    )

    private lateinit var app: Context
    private var res by mutableStateOf<Resources?>(null)
    /** Chosen language tag, or null to follow the TV. */
    var chosen by mutableStateOf<String?>(null); private set
    /** For number formats and capitals; matches the language actually shown. */
    var locale: Locale by mutableStateOf(Locale.US); private set

    val strings: Resources get() = res!!

    private fun prefs() = app.getSharedPreferences("freesail", Context.MODE_PRIVATE)

    fun init(context: Context) {
        app = context.applicationContext
        chosen = prefs().getString("lang", null)?.takeIf { tag -> CHOICES.any { it.first == tag } }
        refresh()
    }

    fun choose(tag: String?) {
        prefs().edit().putString("lang", tag).apply()
        chosen = tag
        refresh()
    }

    /** Also called when a screen is recreated, in case the TV's language changed. */
    fun refresh() {
        val config = Configuration(app.resources.configuration)
        chosen?.let { config.setLocale(Locale.forLanguageTag(it)) }
        val r = app.createConfigurationContext(config).resources
        res = r
        // English is en-US, as before; unsupported TV languages fall back to English too.
        locale = r.getString(R.string.lang_tag).let { if (it == "en") Locale.US else Locale.forLanguageTag(it) }
    }
}

/** A string in the app's language. */
fun t(@StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) Lang.strings.getString(id) else Lang.strings.getString(id, *args)

/** A string that depends on a count ("1 like", "2 likes"). */
fun tn(@PluralsRes id: Int, count: Int): String = Lang.strings.getQuantityString(id, count, formatCount(count))
