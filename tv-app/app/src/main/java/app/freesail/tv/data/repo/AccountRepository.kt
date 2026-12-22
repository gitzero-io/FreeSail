package app.freesail.tv.data.repo

import app.freesail.tv.data.MyReport
import app.freesail.tv.data.MyReview
import app.freesail.tv.data.ReviewReportReason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The signed-in calls for this TV's own account (FreeSailApi; a fake in tests). */
interface AccountSource {
    /** The apps this account likes. */
    suspend fun myLikes(): Set<String>
    /** Throws LikeLimitedException when the server refuses (roadmap PR 11). */
    suspend fun setLiked(appId: String, liked: Boolean)
    suspend fun report(appId: String, versionId: String, working: Boolean): MyReport
    suspend fun myReport(versionId: String): MyReport?
    suspend fun myReview(appId: String): MyReview?
    /** Throws RatingLimitedException when the server refuses. */
    suspend fun rate(appId: String, stars: Int): MyReview
    suspend fun deleteReview(appId: String)
    suspend fun reportReview(reviewId: String, reason: ReviewReportReason)
}

/**
 * This TV's account (plan §3.7). Sign-in itself stays in FreeSailApi, which
 * signs in anonymously on first use and refreshes the session.
 *
 * "My likes" is one set, loaded once and kept up to date as the person likes and
 * unlikes, instead of a request per app shown. If loading it fails, the next
 * question tries again; until then screens keep what they show, as before.
 */
class AccountRepository(
    private val api: AccountSource,
    private val catalog: CatalogRepository? = null,
) {
    private val lock = Mutex()
    private var likes: MutableSet<String>? = null

    private suspend fun likeSet(): MutableSet<String> = lock.withLock {
        likes ?: api.myLikes().toMutableSet().also { likes = it }
    }

    /** Whether this account likes [appId]; null if that can't be found out right now. */
    suspend fun isLiked(appId: String): Boolean? = try {
        appId in likeSet()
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
            val set = likes
            val changed = if (set == null) true else if (liked) set.add(appId) else set.remove(appId)
            if (changed) catalog?.likeChanged(appId, if (liked) 1 else -1)
        }
    }

    suspend fun report(appId: String, versionId: String, working: Boolean): MyReport = api.report(appId, versionId, working)
    suspend fun myReport(versionId: String): MyReport? = api.myReport(versionId)

    suspend fun myReview(appId: String): MyReview? = api.myReview(appId)

    /** Rates [appId]; [old] is this account's rating until now. Every cached average follows. */
    suspend fun rate(appId: String, stars: Int, old: Int?): MyReview =
        api.rate(appId, stars).also { catalog?.ratingChanged(appId, old, it.stars) }

    suspend fun deleteReview(appId: String, old: Int) {
        api.deleteReview(appId)
        catalog?.ratingChanged(appId, old, null)
    }

    suspend fun reportReview(reviewId: String, reason: ReviewReportReason) = api.reportReview(reviewId, reason)
}
