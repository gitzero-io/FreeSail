package app.freesail.tv.util

import app.freesail.tv.data.AppSummary
import kotlin.math.roundToLong

/** An app's average (null while nobody has rated it) and how many ratings it's from. */
data class Rating(val avg: Double?, val count: Int)

/**
 * The average after one account's rating goes from [old] to [new] stars (null: no rating).
 * Only for what's on screen until the next fetch: the server keeps the exact sum.
 */
fun ratingAfter(avg: Double?, count: Int, old: Int?, new: Int?): Rating {
    val sum = ((avg ?: 0.0) * count).roundToLong() - (old ?: 0) + (new ?: 0)
    val n = count - (if (old != null) 1 else 0) + (if (new != null) 1 else 0)
    return if (n <= 0) Rating(null, 0) else Rating((sum.toDouble() / n).coerceIn(1.0, 5.0), n)
}

/** "4.6", with the language's decimal mark. */
fun formatRating(avg: Double): String = String.format(Lang.locale, "%.1f", avg)

/**
 * The best rated apps: a high average counts for more the more reviews it comes from.
 * Every app starts from [START_REVIEWS] made-up reviews of [START_STARS] stars, so 4.7 from 40
 * people beats 5.0 from one. Apps under [TOP_RATED_MIN] stars stay out.
 */
fun topRated(apps: List<AppSummary>, limit: Int): List<AppSummary> = apps
    .filter { it.ratingCount > 0 && (it.ratingAvg ?: 0.0) >= TOP_RATED_MIN }
    .sortedWith(compareByDescending<AppSummary> { (it.ratingAvg!! * it.ratingCount + START_STARS * START_REVIEWS) / (it.ratingCount + START_REVIEWS) }
        .thenByDescending { it.ratingCount }.thenByDescending { it.likeCount }.thenBy { it.name })
    .take(limit)

private const val TOP_RATED_MIN = 3.5
private const val START_STARS = 3.5
private const val START_REVIEWS = 5
