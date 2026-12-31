package app.freesail.tv.data.repo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.freesail.tv.data.AppReportReason
import app.freesail.tv.data.AppSummary
import app.freesail.tv.data.MyReview
import app.freesail.tv.data.ReviewReportReason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The signed-in calls for this TV's own account (FreeSailApi; a fake in tests). */
interface AccountSource {
    /** The apps this account likes. */
    /** Newest first. */
    suspend fun myLikes(): List<String>
    /** Throws LikeLimitedException when the server refuses (roadmap PR 11). */
    suspend fun setLiked(appId: String, liked: Boolean)
    suspend fun myReview(appId: String): MyReview?
    /** Throws RatingLimitedException or ReviewLockedException when the server refuses. */
    suspend fun rate(appId: String, stars: Int): MyReview
    suspend fun deleteReview(appId: String)
    suspend fun reportReview(reviewId: String, reason: ReviewReportReason)
    suspend fun reportApp(appId: String, reason: AppReportReason) {}
    /** Shares these apps under this account's code, which it returns (decision 0040). */
    suspend fun saveAppList(appIds: List<String>): String = error("not supported")
    suspend fun stopAppList() {}
}

/**
 * This TV's account (plan §3.7). Sign-in itself stays in FreeSailApi, which
 * signs in anonymously on first use and refreshes the session.
 *
 * "My likes" (also the Favorites collection) is one list, loaded once and kept up to date as the person likes and
 * unlikes, instead of a request per app shown. If loading it fails, the next
 * question tries again; until then screens keep what they show, as before.
 */
class AccountRepository(
    private val api: AccountSource,
    private val catalog: CatalogRepository? = null,
) {
    private val lock = Mutex()
    /** The apps this account likes, newest first (Compose state); null until they have loaded. */
    var likes by mutableStateOf<List<String>?>(null); private set

    suspend fun loadLikes(): List<String> = lock.withLock {
        likes ?: api.myLikes().also { likes = it }
    }

    /**
     * The liked apps that are still on FreeSail, newest like first. Null until both the
     * likes and the catalog have loaded once. Counts are the cached ones, so they follow likes.
     */
    fun favorites(): List<AppSummary>? {
        val ids = likes ?: return null
        val byId = catalog?.cachedApps()?.associateBy { it.id } ?: return null
        return ids.mapNotNull(byId::get)
    }

    /** Whether this account likes [appId]; null if that can't be found out right now. */
    suspend fun isLiked(appId: String): Boolean? = try {
        appId in loadLikes()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /**
     * Likes or unlikes [appId]. On success the set and every cached like count
     * follow; on failure (including "slow down") nothing changes and it throws.
     */
    suspend fun setLiked(appId: String, liked: Boolean) {
        api.setLiked(appId, liked)
        lock.withLock {
            val before = likes
            if (before != null && (appId in before) == liked) return@withLock
            catalog?.likeChanged(appId, if (liked) 1 else -1)
            if (before != null) likes = if (liked) listOf(appId) + before else before - appId
        }
    }


    suspend fun myReview(appId: String): MyReview? = api.myReview(appId)

    /** Rates [appId]; [old] is this account's rating until now. Every cached average follows. */
    suspend fun rate(appId: String, stars: Int, old: Int?): MyReview =
        api.rate(appId, stars).also { catalog?.ratingChanged(appId, old, it.stars) }

    /** The phone saved this account's review; [old] is its rating until now. Every cached average follows. */
    fun reviewed(appId: String, old: Int?, stars: Int) { catalog?.ratingChanged(appId, old, stars) }

    suspend fun deleteReview(appId: String, old: Int) {
        api.deleteReview(appId)
        catalog?.ratingChanged(appId, old, null)
    }

    suspend fun reportApp(appId: String, reason: AppReportReason) = api.reportApp(appId, reason)

    suspend fun reportReview(reviewId: String, reason: ReviewReportReason) = api.reportReview(reviewId, reason)
}
