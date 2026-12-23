package app.freesail.tv.data

import app.freesail.tv.data.repo.CatalogRepository
import android.content.Context
import android.os.Build
import app.freesail.tv.BuildConfig
import app.freesail.tv.install.InstallCoordinator
import app.freesail.tv.install.PendingInstalls.SendResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.PortUnreachableException
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException

open class ApiException(message: String) : Exception(message)

/** The server refused a like: too many too fast, the same app again and again, or a new account's cap (roadmap PR 11). */
class LikeLimitedException : Exception("like_limited")

/** Whether a server error is one of the like limits (like_rate_limited, like_churn, like_new_account_limit). */
fun isLikeLimit(message: String?): Boolean =
    message != null && Regex("\\blike_(rate_limited|churn|new_account_limit)\\b").containsMatchIn(message)

/** How this TV names itself in "Is it working?" reports. */
val DEVICE_MODEL: String = "${Build.MANUFACTURER} ${Build.MODEL}".take(100)

/** The server didn't accept the session (HTTP 401). */
class UnauthorizedException(message: String) : ApiException(message)

/** The columns of an [AppSummary]. */
private const val SUMMARY = "id,short_code,name,description,developer_name,icon_url,cover_url,like_count,working_pct,rating_avg,rating_count,package_name,cert_sha256,tags,latest:versions!apps_latest_version_fk(version_code)"

/** Whether a stored session can be used: not about to expire by this TV's clock, and not just [refused] by the server. */
internal fun sessionUsable(access: String, expiresAt: Long, now: Long, refused: String? = null): Boolean =
    access != refused && expiresAt - 60 > now

/** The server refused a rating: too many too fast, or a new account's cap. */
class RatingLimitedException : Exception("rating_limited")

/** A moderator hid this account's review of the app, so it can't be changed. */
class ReviewLockedException : Exception("review_locked")

/** Whether a server error is one of the rating limits. */
fun isRatingLimit(message: String?): Boolean =
    message != null && Regex("\\brating_(rate_limited|new_account_limit)\\b").containsMatchIn(message)

/**
 * Should a failed install record be sent again? Only when the request
 * certainly never reached the server (no connection, no DNS, TLS handshake
 * failed). Anything after the request may have been sent (timeouts, 5xx) is
 * unclear and dropped, so an install is never counted twice; a 4xx won't
 * succeed later either.
 */
fun sendResultFor(e: Throwable): SendResult = when (e) {
    is ConnectException, is UnknownHostException, is NoRouteToHostException,
    is PortUnreachableException, is SSLHandshakeException -> SendResult.RETRY
    else -> SendResult.DROP
}

/**
 * Talks to Supabase's REST API directly (PostgREST + Auth). All catalog data
 * comes from here; nothing is hardcoded in the app.
 *
 * Sign-in is a stub for phase 1: each TV gets an anonymous Supabase account
 * ("device account") so likes and reports work. QR sign-in replaces it later.
 */
class FreeSailApi(context: Context) : app.freesail.tv.data.repo.CatalogSource, app.freesail.tv.data.repo.AccountSource {
    private val base = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY
    private val prefs = context.getSharedPreferences("freesail", Context.MODE_PRIVATE)
    private val authLock = Mutex()

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /**
     * For install records: never resent by OkHttp itself (its automatic retry
     * could store a row twice), and the whole call is capped so a send can't
     * outlast the install receiver's wait (see InstallCoordinator). Shares
     * [http]'s connections.
     */
    private val recordHttp: OkHttpClient = http.newBuilder()
        .retryOnConnectionFailure(false)
        .callTimeout(InstallCoordinator.RECORD_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .build()

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        namingStrategy = JsonNamingStrategy.SnakeCase
        explicitNulls = false
    }
    private val jsonType = "application/json".toMediaType()

    /** Random id for this install (never a hardware id). */
    val deviceId: String
        get() = prefs.getString("device_id", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("device_id", it).apply()
        }

    /**
     * A second random id, used only for the daily active count (roadmap PR 12).
     * It is never sent with installs, likes or an account, so the count can't be
     * joined to anything else.
     */
    private val activityId: String
        get() = prefs.getString("activity_id", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("activity_id", it).apply()
        }

    /**
     * Counts this TV as active today (mark_active), at most once a UTC day.
     * Not signed in: only the day and [activityId] are sent. Failures are
     * ignored; the next opening tries again.
     */
    suspend fun markActive(now: Long = System.currentTimeMillis()) {
        val today = utcDay(now)
        if (!activeMarkDue(prefs.getString("active_day", null), today)) return
        try {
            call("/rest/v1/rpc/mark_active", "POST", buildJsonObject { put("p_device_id", activityId) }.toString())
            prefs.edit().putString("active_day", today).apply()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    // ---------------------------------------------------------------- auth

    private data class Session(val access: String, val refresh: String, val expiresAt: Long, val userId: String)

    private fun storedSession(): Session? {
        val access = prefs.getString("access", null) ?: return null
        return Session(access, prefs.getString("refresh", "")!!, prefs.getLong("expires_at", 0), prefs.getString("user_id", "")!!)
    }

    private fun store(body: String): Session {
        val o = Json.parseToJsonElement(body).jsonObject
        val s = Session(
            access = o["access_token"]!!.jsonPrimitive.content,
            refresh = o["refresh_token"]!!.jsonPrimitive.content,
            expiresAt = System.currentTimeMillis() / 1000 + o["expires_in"]!!.jsonPrimitive.long,
            userId = o["user"]!!.jsonObject["id"]!!.jsonPrimitive.content,
        )
        prefs.edit().putString("access", s.access).putString("refresh", s.refresh)
            .putLong("expires_at", s.expiresAt).putString("user_id", s.userId).apply()
        return s
    }

    /**
     * A valid session, creating the device account or refreshing as needed. [refused] is an access
     * token the server just turned down: it is replaced, whatever this TV's clock says.
     */
    private suspend fun session(refused: String? = null): Session = authLock.withLock {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis() / 1000
            storedSession()?.let { s ->
                if (sessionUsable(s.access, s.expiresAt, now, refused)) return@withContext s
                val res = http.newCall(
                    Request.Builder().url("$base/auth/v1/token?grant_type=refresh_token")
                        .header("apikey", anonKey)
                        .post(buildJsonObject { put("refresh_token", s.refresh) }.toString().toRequestBody(jsonType))
                        .build(),
                ).execute()
                res.use { if (it.isSuccessful) return@withContext store(it.body!!.string()) }
            }
            val res = http.newCall(
                Request.Builder().url("$base/auth/v1/signup").header("apikey", anonKey)
                    .post("{}".toRequestBody(jsonType)).build(),
            ).execute()
            res.use {
                if (!it.isSuccessful) throw ApiException("Couldn't create a device account (HTTP ${it.code}).")
                store(it.body!!.string())
            }
        }
    }

    // ---------------------------------------------------------------- plumbing

    private suspend fun call(
        path: String,
        method: String = "GET",
        body: String? = null,
        signedIn: Boolean = false,
        prefer: String? = null,
        client: OkHttpClient = http,
    ): String = withContext(Dispatchers.IO) {
        val token = if (signedIn) session().access else anonKey
        try {
            send(path, method, body, token, prefer, client)
        } catch (e: UnauthorizedException) {
            // A TV whose clock runs behind keeps an expired session. The request wasn't carried out, so it's safe to repeat.
            if (!signedIn) throw e
            send(path, method, body, session(refused = token).access, prefer, client)
        }
    }

    private fun send(path: String, method: String, body: String?, token: String, prefer: String?, client: OkHttpClient): String {
        val req = Request.Builder().url("$base$path")
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $token")
            .apply { prefer?.let { header("Prefer", it) } }
            .method(method, body?.toRequestBody(jsonType))
            .build()
        return client.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (res.code == 401) throw UnauthorizedException("Server error 401: ${text.take(200)}")
            if (!res.isSuccessful) throw ApiException("Server error ${res.code}: ${text.take(200)}")
            text
        }
    }

    private suspend inline fun <reified T> rpc(name: String, args: String): T =
        json.decodeFromString(call("/rest/v1/rpc/$name", "POST", args))

    /**
     * A read-only RPC over GET, arguments in the query (plan §3.7), so HTTP caching
     * is possible later. PostgREST allows GET only for `stable` functions:
     * leaderboard, lookup_code, recent_reports and app_source all are.
     */
    private suspend inline fun <reified T> rpcGet(name: String, vararg args: Pair<String, Any>): T {
        val url = "$base/rest/v1/rpc/$name".toHttpUrl().newBuilder()
            .apply { args.forEach { (k, v) -> addQueryParameter(k, v.toString()) } }.build()
        return json.decodeFromString(call(url.toString().removePrefix(base)))
    }

    // ---------------------------------------------------------------- catalog

    override suspend fun leaderboard(period: Period, limit: Int): List<LeaderRow> =
        rpcGet("leaderboard", "p_period" to period.api, "p_limit" to limit)

    override suspend fun communityPicks(limit: Int): List<LeaderRow> = rpcGet("community_picks", "p_limit" to limit)

    override suspend fun lookupCode(code: String): CodeHit? =
        rpcGet<List<CodeHit>>("lookup_code", "p_code" to code).firstOrNull()

    override suspend fun recentReports(appId: String): List<Report> =
        rpcGet("recent_reports", "p_app_id" to appId, "p_limit" to CatalogRepository.REPORTS) // enough to find those from this TV's model

    /** Written reviews, newest first; [after] is the last one of the page before. */
    override suspend fun reviews(appId: String, limit: Int, after: Review?): List<Review> =
        rpcGet("app_reviews", *listOfNotNull(
            "p_app_id" to appId, "p_limit" to limit,
            after?.let { "p_before" to it.updatedAt }, after?.let { "p_before_id" to it.id },
        ).toTypedArray())

    /** One page of Search or Browse (roadmap 0.10 items 16 and 17), over GET like the other read RPCs. */
    override suspend fun search(query: String, limit: Int, cursor: String?, category: String?, sort: String?): List<SearchHit> =
        rpcGet("search_apps", *listOfNotNull(
            "p_query" to query, "p_limit" to limit,
            cursor?.let { "p_cursor" to it }, category?.let { "p_category" to it }, sort?.let { "p_sort" to it },
        ).toTypedArray())

    /** The tracked source of a public app, if it has one (for the trust card). */
    override suspend fun appSource(appId: String): SourceInfo? =
        rpcGet<List<SourceInfo>>("app_source", "p_app_id" to appId).firstOrNull()

    /** Every app the server shows to this TV (RLS already hides 18+ and non-live). */
    override suspend fun allApps(): List<AppSummary> = json.decodeFromString(
        call("/rest/v1/apps?select=$SUMMARY&status=eq.live&order=name"),
    )

    /** The [limit] apps with the most reviews. */
    override suspend fun ratedApps(limit: Int): List<AppSummary> = json.decodeFromString(
        call("/rest/v1/apps?select=$SUMMARY&status=eq.live&rating_count=gt.0&order=rating_count.desc,rating_avg.desc,id&limit=$limit"),
    )

    override suspend fun app(id: String): AppDetail? {
        val select = "*,latest:versions!apps_latest_version_fk(*),modified_of:modified_of_app_id(name,short_code)"
        val url = "$base/rest/v1/apps".toHttpUrl().newBuilder()
            .addQueryParameter("select", select).addQueryParameter("id", "eq.$id").build()
        return json.decodeFromString<List<AppDetail>>(call(url.toString().removePrefix(base))).firstOrNull()
    }

    // ---------------------------------------------------------------- signed-in actions

    /** This account's likes, newest first. Filtered by user as well as by RLS: a moderator can read everyone's. */
    override suspend fun myLikes(): List<String> {
        val me = session().userId
        return json.decodeFromString<List<LikedApp>>(call("/rest/v1/likes?select=app_id&user_id=eq.$me&order=created_at.desc", signedIn = true))
            .map { it.appId }
    }

    override suspend fun setLiked(appId: String, liked: Boolean) {
        val me = session().userId
        if (liked) {
            try {
                call("/rest/v1/likes", "POST", buildJsonObject { put("user_id", me); put("app_id", appId) }.toString(),
                    signedIn = true, prefer = "resolution=ignore-duplicates")
            } catch (e: ApiException) {
                throw if (isLikeLimit(e.message)) LikeLimitedException() else e
            }
        } else {
            call("/rest/v1/likes?app_id=eq.$appId&user_id=eq.$me", "DELETE", signedIn = true)
        }
    }

    /**
     * "Is it working?" report. A new report replaces this TV's previous one for the
     * version: it's changed in place, so a note added from the phone stays when the
     * answer stays the same (the database clears it when Works flips to Broken).
     */
    override suspend fun report(appId: String, versionId: String, working: Boolean): MyReport {
        val me = session().userId
        val fields = buildJsonObject {
            put("kind", if (working) "working" else "broken")
            put("device_model", DEVICE_MODEL)
            put("android_sdk", Build.VERSION.SDK_INT)
        }
        val updated = json.decodeFromString<List<MyReport>>(call(
            "/rest/v1/reports?user_id=eq.$me&version_id=eq.$versionId&kind=in.(working,broken)&select=id,kind,note",
            "PATCH", fields.toString(), signedIn = true, prefer = "return=representation",
        ))
        updated.firstOrNull()?.let { return it }
        val row = buildJsonObject {
            put("user_id", me); put("app_id", appId); put("version_id", versionId)
            fields.forEach { (k, v) -> put(k, v) }
        }
        return json.decodeFromString<List<MyReport>>(call(
            "/rest/v1/reports?select=id,kind,note", "POST", row.toString(), signedIn = true, prefer = "return=representation",
        )).first()
    }

    /** This TV's own working/broken report on a version, with its note. */
    override suspend fun myReport(versionId: String): MyReport? {
        val me = session().userId
        return json.decodeFromString<List<MyReport>>(call(
            "/rest/v1/reports?user_id=eq.$me&version_id=eq.$versionId&kind=in.(working,broken)&select=id,kind,note",
            signedIn = true,
        )).firstOrNull()
    }

    /** QR/code hand-off for writing a note on [reportId] from a phone. */
    suspend fun startNotePairing(reportId: String): Pairing =
        json.decodeFromString<List<Pairing>>(call("/rest/v1/rpc/start_note_pairing", "POST",
            buildJsonObject { put("p_report_id", reportId) }.toString(), signedIn = true)).first()

    // ---------------------------------------------------------------- ratings and reviews

    /** This TV's own review of an app, or null. */
    override suspend fun myReview(appId: String): MyReview? =
        json.decodeFromString<List<MyReview>>(call("/rest/v1/rpc/my_review", "POST",
            buildJsonObject { put("p_app_id", appId) }.toString(), signedIn = true)).firstOrNull()

    /** Rates an app with the remote, or changes the stars; text written on the phone stays. */
    override suspend fun rate(appId: String, stars: Int): MyReview = try {
        json.decodeFromString<List<MyReview>>(call("/rest/v1/rpc/rate_app", "POST",
            buildJsonObject { put("p_app_id", appId); put("p_stars", stars) }.toString(), signedIn = true)).first()
    } catch (e: ApiException) {
        throw when {
            isRatingLimit(e.message) -> RatingLimitedException()
            e.message?.contains("review_locked") == true -> ReviewLockedException()
            else -> e
        }
    }

    /** Removes this TV's review: the stars and the text. */
    override suspend fun deleteReview(appId: String) {
        val me = session().userId
        call("/rest/v1/reviews?app_id=eq.$appId&user_id=eq.$me", "DELETE", signedIn = true)
    }

    override suspend fun reportReview(reviewId: String, reason: ReviewReportReason) {
        call("/rest/v1/rpc/report_review", "POST",
            buildJsonObject { put("p_review_id", reviewId); put("p_reason", reason.api) }.toString(), signedIn = true)
    }

    /** QR/code hand-off for reviewing [appId] from a phone: stars and text. */
    suspend fun startReviewPairing(appId: String): Pairing =
        json.decodeFromString<List<Pairing>>(call("/rest/v1/rpc/start_review_pairing", "POST",
            buildJsonObject { put("p_app_id", appId) }.toString(), signedIn = true)).first()

    // ---------------------------------------------------------------- sharing

    /** Counts a share and returns this TV's referral code for the link (SPEC §4.9). */
    suspend fun recordShare(code: String, channel: String = "tv_qr"): ShareResult? =
        json.decodeFromString<List<ShareResult>>(call("/rest/v1/rpc/record_share", "POST",
            buildJsonObject { put("p_code", code); put("p_channel", channel) }.toString(), signedIn = true)).firstOrNull()

    // ---------------------------------------------------------------- posting

    suspend fun startPostPairing(): Pairing =
        json.decodeFromString<List<Pairing>>(call("/rest/v1/rpc/start_post_pairing", "POST", "{}", signedIn = true)).first()

    suspend fun postPairingStatus(): PairingStatus? =
        json.decodeFromString<List<PairingStatus>>(call("/rest/v1/rpc/post_pairing_status", "POST", "{}", signedIn = true)).firstOrNull()

    /** Records one install. Same request as before; the result says whether it may be sent again ([sendResultFor]). */
    /**
     * The downloaded file didn't match [versionId]'s listing: asks the tracker to
     * check that app's source now (report_source_changed). Answers "queued",
     * "cooldown" (asked in the last 10 minutes) or "not_tracked".
     */
    suspend fun reportSourceChanged(versionId: String): String =
        json.decodeFromString<String>(call("/rest/v1/rpc/report_source_changed", "POST",
            buildJsonObject { put("p_version_id", versionId) }.toString(), signedIn = true))

    suspend fun recordInstall(appId: String, versionId: String): SendResult = try {
        call("/rest/v1/installs", "POST", buildJsonObject {
            put("device_id", deviceId); put("app_id", appId); put("version_id", versionId)
        }.toString(), client = recordHttp)
        SendResult.SENT
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        sendResultFor(e)
    }
}

/** "2026-12-17": the UTC day of [millis], as the server counts days. */
fun utcDay(millis: Long): String =
    java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date(millis))

/** Whether to mark the TV active: not yet on [today] (the last marked day was [lastDay]). */
fun activeMarkDue(lastDay: String?, today: String): Boolean = lastDay != today
