package app.freesail.tv.util

import androidx.annotation.StringRes
import app.freesail.tv.R

/**
 * The categories shown as chips on Browse and Search. Which apps are in one is
 * decided by the server (search_apps, decision 0023): these are its groups, and
 * [key] is the name it knows the group by.
 */
enum class Category(val key: String, @StringRes val label: Int) {
    Video("video", R.string.cat_video),
    Music("music", R.string.cat_music),
    Games("games", R.string.cat_games),
    LiveTv("live_tv", R.string.cat_live),
    Browsers("browsers", R.string.cat_browsers),
    Network("network", R.string.cat_network),
    Launchers("launchers", R.string.cat_launchers),
    Tools("tools", R.string.cat_tools),
    Kids("kids", R.string.cat_kids),
}

/** How Browse orders apps; [key] is search_apps' p_sort. */
enum class BrowseSort(val key: String, @StringRes val label: Int) {
    Popular("popular", R.string.sort_popular),
    New("new", R.string.sort_new),
    Updated("updated", R.string.sort_updated),
    Name("name", R.string.sort_name),
}

/** The categories inside the bigger groups. The other groups are one category, with the group's key. */
enum class Kind(val key: String, val group: Category, @StringRes val label: Int) {
    Streaming("streaming", Category.Video, R.string.kind_streaming),
    Players("players", Category.Video, R.string.kind_players),
    Servers("servers", Category.Video, R.string.kind_servers),
    Photos("photos", Category.Video, R.string.kind_photos),
    Files("files", Category.Tools, R.string.kind_files),
    Privacy("privacy", Category.Tools, R.string.kind_privacy),
    SmartHome("smart_home", Category.Tools, R.string.kind_smart_home),
    Screensavers("screensavers", Category.Tools, R.string.kind_screensavers),
    AppStores("app_stores", Category.Tools, R.string.kind_app_stores),
    Everyday("everyday", Category.Tools, R.string.kind_everyday),
    Utilities("utilities", Category.Tools, R.string.kind_utilities);

    companion object {
        fun of(category: Category?): List<Kind> = entries.filter { it.group == category }
    }
}

/** Show only apps known to be this; [key] is one of search_apps' p_only. */
enum class AppFilter(val key: String, @StringRes val label: Int) {
    Tv("tv", R.string.only_tv),
    Open("open", R.string.only_open),
    Free("free", R.string.only_free),
    NoAccount("noaccount", R.string.only_noaccount),
}

/** Everything chosen on the Apps page. */
data class BrowseChoice(
    val category: Category? = null,
    val sort: BrowseSort = BrowseSort.Popular,
    /** Null: everything in [category]. */
    val kind: Kind? = null,
    val only: Set<AppFilter> = emptySet(),
) {
    val categoryKey: String? get() = kind?.key ?: category?.key
    val filterKeys: List<String> get() = AppFilter.entries.filter { it in only }.map { it.key }

    /** What Apps shows when another page opens it: everything in [category] without filters, the newest first if [newest]. */
    fun openedOn(category: Category?, newest: Boolean) = BrowseChoice(category, if (newest) BrowseSort.New else sort)
}

/** The group an app's category is in; null for one this version doesn't know. */
fun groupOf(category: String?): Category? =
    Kind.entries.firstOrNull { it.key == category }?.group ?: Category.entries.firstOrNull { it.key == category }

/** The name of an app's category. */
@StringRes fun categoryLabel(category: String?): Int? =
    Kind.entries.firstOrNull { it.key == category }?.label ?: Category.entries.firstOrNull { it.key == category }?.label

/** Each group with its items; empty ones are omitted. */
fun <T> byCategory(items: List<T>, categoryOf: (T) -> String?): List<Pair<Category, List<T>>> {
    val groups = items.groupBy { groupOf(categoryOf(it)) }
    return Category.entries.mapNotNull { c -> groups[c]?.let { c to it } }
}
