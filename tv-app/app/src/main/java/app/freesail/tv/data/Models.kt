package app.freesail.tv.data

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
    val workingPct: Double? = null,
    val packageName: String = "",
    val certSha256: String = "",
    val tags: List<String> = emptyList(),
    @SerialName("latest") val latest: LatestCode? = null,
)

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
    val workingPct: Double? = null,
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
    val workingPct: Double? = null,
    val packageName: String,
    val certSha256: String,
    @SerialName("latest") val latest: Version? = null,
    @SerialName("modified_of") val modifiedOf: OriginalRef? = null,
)

@Serializable
data class Report(
    val kind: String,
    val note: String? = null,
    val deviceModel: String? = null,
    val androidSdk: Int? = null,
    val versionName: String? = null,
    val isLatest: Boolean? = null,
    val createdAt: String,
)

@Serializable
data class CodeHit(val kind: String, val id: String)

/** What record_share returns: the page path and this account's referral code. */
@Serializable
data class ShareResult(val path: String, val refCode: String)

/** "Post an app": a pairing the phone page uses to post as this TV. */
@Serializable
data class Pairing(val token: String, val code: String, val expiresAt: String)

@Serializable
data class MyReport(val id: String, val kind: String, val note: String? = null)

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
