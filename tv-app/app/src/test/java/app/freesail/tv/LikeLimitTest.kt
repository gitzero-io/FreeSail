package app.freesail.tv

import app.freesail.tv.data.isLikeLimit
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A refused like becomes "slow down" on the TV (roadmap PR 11). */
class LikeLimitTest {
    private fun postgrest(key: String) = """Server error 400: {"code":"P0001","details":null,"hint":null,"message":"$key"}"""

    @Test fun theThreeLimits() {
        assertTrue(isLikeLimit(postgrest("like_rate_limited")))
        assertTrue(isLikeLimit(postgrest("like_churn")))
        assertTrue(isLikeLimit(postgrest("like_new_account_limit")))
    }

    @Test fun otherErrorsAreNot() {
        assertFalse(isLikeLimit(null))
        assertFalse(isLikeLimit(postgrest("rate_limited")))     // posting, not liking
        assertFalse(isLikeLimit(postgrest("like_rate_limited_x")))
        assertFalse(isLikeLimit("Server error 409: duplicate key value violates unique constraint \"likes_pkey\""))
    }

    /** A TV whose clock is days behind thinks its session is still good; the server's answer decides. */
    @Test fun aRefusedSessionIsReplacedWhateverTheClockSays() {
        assertTrue(app.freesail.tv.data.sessionUsable("token", expiresAt = 5_000, now = 1_000))
        assertFalse(app.freesail.tv.data.sessionUsable("token", expiresAt = 5_000, now = 4_950))
        assertFalse(app.freesail.tv.data.sessionUsable("token", expiresAt = 5_000, now = 1_000, refused = "token"))
        assertTrue(app.freesail.tv.data.sessionUsable("new", expiresAt = 5_000, now = 1_000, refused = "token"))
    }
}
