package app.freesail.tv.util

/**
 * Categories shown on the Categories screen (and the web store). Apps carry
 * free-form tags ("media", "Live TV", "remote-play"...); each category gathers
 * the tags that mean the same thing. An app can be in several categories.
 * Tags are compared lowercased with spaces, dashes and "&" ignored.
 */
enum class Category(val label: String, val blurb: String, tags: List<String>) {
    Video("Video & players", "Play your own movies and shows", listOf("media", "video", "player", "players", "movies", "media center")),
    Music("Music & audio", "Music, radio and podcasts", listOf("music", "audio", "radio", "podcasts")),
    Games("Games", "Games, emulators and game streaming", listOf("games", "game", "emulator", "emulators", "remote play", "retro")),
    LiveTv("Live TV & sports", "Channels and sports from official sources", listOf("live tv", "sports", "news")),
    Browsers("Browsers", "The web on your TV", listOf("browser", "browsers", "web")),
    Network("VPN & network", "VPNs and reaching your own devices", listOf("vpn", "network", "networking", "remote access")),
    Launchers("Launchers & keyboards", "Change your home screen or keyboard", listOf("launcher", "launchers", "keyboard", "home screen")),
    Tools("Tools & utilities", "Files, settings and handy extras", listOf("tools", "tool", "utilities", "utility", "files")),
    Kids("Kids", "Made for children", listOf("kids", "children", "family"));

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
