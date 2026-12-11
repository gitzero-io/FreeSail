package app.freesail.tv.util

import androidx.annotation.StringRes
import app.freesail.tv.R

/**
 * Categories shown on the Categories screen (and the web store). Apps carry
 * free-form tags ("media", "Live TV", "remote-play"...); each category gathers
 * the tags that mean the same thing. An app can be in several categories.
 * Tags are compared lowercased with spaces, dashes and "&" ignored.
 */
enum class Category(@StringRes val label: Int, @StringRes val blurb: Int, tags: List<String>) {
    Video(R.string.cat_video, R.string.cat_video_b, listOf("media", "video", "player", "players", "movies", "media center")),
    Music(R.string.cat_music, R.string.cat_music_b, listOf("music", "audio", "radio", "podcasts")),
    Games(R.string.cat_games, R.string.cat_games_b, listOf("games", "game", "emulator", "emulators", "remote play", "retro")),
    LiveTv(R.string.cat_live, R.string.cat_live_b, listOf("live tv", "sports", "news")),
    Browsers(R.string.cat_browsers, R.string.cat_browsers_b, listOf("browser", "browsers", "web")),
    Network(R.string.cat_network, R.string.cat_network_b, listOf("vpn", "network", "networking", "remote access")),
    Launchers(R.string.cat_launchers, R.string.cat_launchers_b, listOf("launcher", "launchers", "keyboard", "home screen")),
    Tools(R.string.cat_tools, R.string.cat_tools_b, listOf("tools", "tool", "utilities", "utility", "files")),
    Kids(R.string.cat_kids, R.string.cat_kids_b, listOf("kids", "children", "family"));

    val keys: Set<String> = tags.map(::tagKey).toSet()
}

fun tagKey(tag: String): String = tag.lowercase().filter { it.isLetterOrDigit() }

/** The categories an app's tags put it in, in [Category] order. */
fun categoriesOf(tags: List<String>): List<Category> {
    val k = tags.map(::tagKey).toSet()
    return Category.entries.filter { c -> c.keys.any { it in k } }
}

/** Each category with the items in it; empty categories are left out. */
fun <T> byCategory(items: List<T>, tagsOf: (T) -> List<String>): List<Pair<Category, List<T>>> {
    val cats = items.map { it to categoriesOf(tagsOf(it)) }
    return Category.entries.mapNotNull { c -> cats.filter { c in it.second }.map { it.first }.takeIf { it.isNotEmpty() }?.let { c to it } }
}
