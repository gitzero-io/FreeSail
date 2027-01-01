package app.freesail.tv.data

import app.freesail.tv.R
import androidx.annotation.StringRes
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Shapes of the JSON Supabase returns. Field names follow the database
// (snake_case); the Json config in FreeSailApi maps them to camelCase.

@Serializable
data class AppSummary(
    val id: String,
    val shortCode: String? = null,
    val name: String,
    val description: String = "",
    val developerName: String = "",
    val iconUrl: String? = null,
    val coverUrl: String? = null,
    val likeCount: Int = 0,
    val ratingAvg: Double? = null,
    val ratingCount: Int = 0,
    val packageName: String = "",
    val certSha256: String = "",
    val tags: List<String> = emptyList(),
    @SerialName("latest") val latest: LatestCode? = null,
    /** Marked 18+ in lists, and asks before it opens (decision 0020). */
    val isAdult: Boolean = false,
    /** Its one category (decision 0023): a key of Kind, or of Category for groups with only one. */
    val category: String? = null,
    /** False: checked, and only for phones. Null: not known. */
    val tvReady: Boolean? = null,
    /** When it went live; not known in search results. */
    val listedAt: String? = null,
)

/** Without apps that are only for phones (decision 0026). The server does this for every other list. */
fun List<AppSummary>.forTv(): List<AppSummary> = filter { it.tvReady != false }

@Serializable
data class LatestCode(val versionCode: Long)

@Serializable
data class LeaderRow(
    val rank: Long,
    val appId: String,
    val shortCode: String? = null,
    val name: String,
    val developerName: String = "",
    val iconUrl: String? = null,
    val coverUrl: String? = null,
    val likeCount: Int = 0,
    val periodLikes: Long = 0,
    val score: Double = 0.0,
    val ratingAvg: Double? = null,
    val ratingCount: Int = 0,
)

@Serializable
data class Version(
    val id: String,
    val versionCode: Long,
    val versionName: String? = null,
    val minSdk: Int? = null,
    val apkUrl: String,
    val fileSha256: String,
    val fileSize: Long? = null,
    val certSha256: String,
    val permissions: List<String> = emptyList(),
    val scanStatus: String = "unknown",
    val scanCheckedAt: String? = null,
    val createdAt: String? = null,
    /** Its files for other processors; only in [app.freesail.tv.data.repo.CatalogSource.versions]. */
    val builds: List<VersionBuild> = emptyList(),
)

/** A version's file for another processor (decision 0039), scanned like the listed one. */
@Serializable
data class VersionBuild(
    val abi: String,
    val apkUrl: String,
    val versionCode: Long,
    val minSdk: Int? = null,
    val fileSha256: String,
    val fileSize: Long? = null,
    val certSha256: String,
)

@Serializable
data class OriginalRef(val name: String, val shortCode: String? = null)

@Serializable
data class AppDetail(
    val id: String,
    val shortCode: String? = null,
    val name: String,
    val description: String = "",
    val tags: List<String> = emptyList(),
    val developerName: String = "",
    val iconUrl: String? = null,
    val coverUrl: String? = null,
    val previewUrls: List<String> = emptyList(),
    val likeCount: Int = 0,
    val ratingAvg: Double? = null,
    val ratingCount: Int = 0,
    val packageName: String,
    val certSha256: String,
    /** The account that posted it; null for apps FreeSail added. */
    val ownerId: String? = null,
    /** apk_url, github or upload: how it was posted. */
    val sourceType: String = "",
    @SerialName("latest") val latest: Version? = null,
    @SerialName("modified_of") val modifiedOf: OriginalRef? = null,
    /** Only from adult_app: the apps table never has these. */
    val isAdult: Boolean = false,
    val category: String? = null,
    /** What was checked about it (decision 0023); null when nobody knows. */
    val openSource: Boolean? = null,
    /** free, extras (paid extras) or paid. */
    val price: String? = null,
    val needsAccount: Boolean? = null,
    val listedAt: String? = null,
)

/** app_badge: what FreeSail knows about who posted an app (decision 0018). */
enum class PosterBadge {
    /** Signed in with an account. */
    User,
    /** Signed in, and confirmed as the developer of this app. */
    Developer;

    companion object {
        fun of(api: String?): PosterBadge? = when (api) { "user" -> User; "developer" -> Developer; else -> null }
    }
}

/** One UTC day of [PosterStats]. */
@Serializable
data class StatDay(val day: String, val devices: Int = 0, val installs: Int = 0, val views: Int = 0, val opens: Int = 0)

/** How an app this account posted is doing (my_app_stats): totals only. The prev values are null for an app too new to compare. */
@Serializable
data class PosterStats(
    val appId: String,
    val name: String,
    val iconUrl: String? = null,
    val devices: Int = 0,
    val newDevices: Int = 0,
    val prevDevices: Int? = null,
    val installs: Int = 0,
    val newInstalls: Int = 0,
    val prevInstalls: Int? = null,
    val views: Int = 0,
    val opens: Int = 0,
    val favorites: Int = 0,
    val ratingAvg: Double? = null,
    val ratingCount: Int = 0,
    val shares: Int = 0,
    val daily: List<StatDay> = emptyList(),
)

/** Where a tracked app's new versions come from (app_source): kind and domain only. */
@Serializable
data class SourceInfo(val kind: String, val domain: String)

/** What a typed number opens. [source] is "freesail", or "downloader" for a code of the Downloader app. */
@Serializable
data class CodeHit(val kind: String, val id: String, val source: String = "freesail", val name: String = "")

/** What record_share returns: the page path and this account's referral code. */
@Serializable
data class ShareResult(val path: String, val refCode: String)

/** "Post an app": a pairing the phone page uses to post as this TV. */
@Serializable
data class Pairing(val token: String, val code: String, val expiresAt: String)

/** What this TV's account earned for helping others (decision 0031). [nextRank] and [nextAt] are null at the highest rank. */
@Serializable
data class MyMiles(val total: Long, val rank: String, val nextRank: String? = null, val nextAt: Long? = null, val latest: List<MilesEntry> = emptyList())

/** One thing miles were earned for, newest first. The app is null when it's no longer on FreeSail. */
@Serializable
data class MilesEntry(val id: Long, val kind: String, val miles: Int, val earnedAt: String, val appId: String? = null, val app: String? = null)

/** "Send to my TV" (decision 0022): the code a phone or computer types to be linked to this TV. */
@Serializable
data class TvLinkCode(val code: String, val expiresAt: String)

/** A browser that may send apps to this TV, by the name it gave: "Chrome on Mac". */
@Serializable
data class TvLink(val id: String, val browser: String, val createdAt: String = "", val lastUsedAt: String? = null)

/** An app sent to this TV and not answered yet. An 18+ app comes without its name and icon. */
@Serializable
data class SentApp(val id: String, val appId: String, val name: String? = null, val iconUrl: String? = null, val isAdult: Boolean = false, val browser: String = "")

@Serializable
data class LikedApp(val appId: String, val createdAt: String? = null)

/** Message in a Bottle (decision 0033): a Verified Developer's note to the people who have the app. */
@Serializable
data class Bottle(val id: Long, val appId: String, val packageName: String, val app: String, val body: String, val sentAt: String)

/** One row of search_apps (roadmap 0.10 item 16): an app summary plus its paging cursor. */
@Serializable
data class SearchHit(
    val id: String,
    val shortCode: String? = null,
    val name: String,
    val description: String = "",
    val developerName: String = "",
    val iconUrl: String? = null,
    val coverUrl: String? = null,
    val likeCount: Int = 0,
    val ratingAvg: Double? = null,
    val ratingCount: Int = 0,
    val packageName: String = "",
    val certSha256: String = "",
    val tags: List<String> = emptyList(),
    val latestVersionCode: Long? = null,
    val cursor: String = "",
    val isAdult: Boolean = false,
) {
    fun toSummary() = AppSummary(
        id, shortCode, name, description, developerName, iconUrl, coverUrl, likeCount,
        ratingAvg, ratingCount, packageName, certSha256, tags, latestVersionCode?.let(::LatestCode), isAdult,
    )
}

/**
 * Someone's written review (app_reviews), with the name they gave, if any. [verified]: they're signed in with an account.
 * [reply]: the answer of whoever the app belongs to (decision 0043); [replyBy] says who that is, like app_badge.
 */
@Serializable
data class Review(
    val id: String, val stars: Int, val body: String, val updatedAt: String, val author: String? = null, val verified: Boolean = false,
    val reply: String? = null, val repliedAt: String? = null, val replyBy: String? = null,
)

/** How many reviews gave this many stars (review_breakdown). */
@Serializable
data class RatingCount(val stars: Int, val ratings: Int)

/** A GitHub release, as its API describes it. */
@Serializable
data class GithubRelease(val body: String? = null, val publishedAt: String? = null)

/** This TV's own review of an app (my_review, rate_app): stars, and text if it wrote any. [hidden]: a moderator hid the text. */
@Serializable
data class MyReview(val id: String, val stars: Int, val body: String? = null, val updatedAt: String = "", val hidden: Boolean = false)

/** Why a review is reported (review_report_reason). */
enum class ReviewReportReason(val api: String) { Spam("spam"), Abusive("abusive"), OffTopic("off_topic") }

@Serializable
data class PairingStatus(
    val claimed: Boolean,
    val expired: Boolean,
    val postStatus: String? = null,
    val appName: String? = null,
    val shortCode: String? = null,
)

enum class Period(val api: String, val label: String) {
    Week("week", "Week"), Month("month", "Month"), All("all", "All time"), Rising("rising", "Rising")
}

/** Why an app is reported (report_app), in the order shown. */
enum class AppReportReason(val api: String, @StringRes val label: Int) {
    NotWorking("not_working", R.string.report_app_not_working),
    Malware("malware", R.string.report_app_unsafe),
    Fake("impersonation", R.string.report_app_fake),
    Illegal("illegal_content", R.string.report_app_illegal),
    Other("other", R.string.report_app_other),
}
