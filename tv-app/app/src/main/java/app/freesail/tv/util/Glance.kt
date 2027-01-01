package app.freesail.tv.util

import app.freesail.tv.data.AppDetail
import app.freesail.tv.data.AppSummary

/** From how many ratings an app gets a place in its category; the website's rule too (decision 0043). */
const val PLACE_FROM = 3

/**
 * The app's place among the apps of its category, by rating (never by downloads, which can be faked).
 * Null under [PLACE_FROM] ratings, and for 18+ apps, whose ratings don't exist. [apps] may be a little
 * older than [d]: the app counts with the rating its page shows.
 */
fun placeInCategory(d: AppDetail, apps: List<AppSummary>): Int? {
    if (d.isAdult || d.category == null || d.ratingCount < PLACE_FROM) return null
    val place = apps.filter { !it.isAdult && it.category == d.category }
        .map { if (it.id == d.id) it.copy(ratingAvg = d.ratingAvg, ratingCount = d.ratingCount) else it }
        .sortedWith(BY_RATING).indexOfFirst { it.id == d.id }
    return (place + 1).takeIf { it > 0 }
}

/**
 * Other apps with the same developer's name, best rated first. "user-1a2b3c4d" is someone who posted
 * without a name, not a developer. 18+ apps only show under another 18+ app.
 */
fun moreBy(d: AppDetail, apps: List<AppSummary>): List<AppSummary> {
    val who = d.developerName.trim().lowercase()
    if (who.isEmpty() || NO_NAME.matches(who)) return emptyList()
    return apps.filter { it.id != d.id && it.developerName.trim().lowercase() == who && (d.isAdult || !it.isAdult) }
        .sortedWith(BY_RATING).take(MORE_BY)
}

private val NO_NAME = Regex("user-[0-9a-f]{8}")
private const val MORE_BY = 8
