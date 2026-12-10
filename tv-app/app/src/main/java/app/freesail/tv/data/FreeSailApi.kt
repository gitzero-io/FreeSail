package app.freesail.tv.data

import android.content.Context
import android.os.Build
import app.freesail.tv.BuildConfig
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
import java.util.UUID
import java.util.concurrent.TimeUnit

class ApiException(message: String) : Exception(message)

/**
 * Talks to Supabase's REST API directly (PostgREST + Auth). All catalog data
 * comes from here; nothing is hardcoded in the app.
 *
 * Sign-in is a stub for phase 1: each TV gets an anonymous Supabase account
 * ("device account") so likes and reports work. QR sign-in replaces it later.
 */
class FreeSailApi(context: Context) {
    private val base = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY
    private val prefs = context.getSharedPreferences("freesail", Context.MODE_PRIVATE)
    private val authLock = Mutex()

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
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

    /** A valid session, creating the device account or refreshing as needed. */
    private suspend fun session(): Session = authLock.withLock {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis() / 1000
            storedSession()?.let { s ->
                if (s.expiresAt - 60 > now) return@withContext s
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
    ): String = withContext(Dispatchers.IO) {
        val token = if (signedIn) session().access else anonKey
        val req = Request.Builder().url("$base$path")
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $token")
            .apply { prefer?.let { header("Prefer", it) } }
            .method(method, body?.toRequestBody(jsonType))
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw ApiException("Server error ${res.code}: ${text.take(200)}")
            text
        }
    }

    private suspend inline fun <reified T> rpc(name: String, args: String): T =
        json.decodeFromString(call("/rest/v1/rpc/$name", "POST", args))

    // ---------------------------------------------------------------- catalog

    suspend fun leaderboard(period: Period, limit: Int = 50): List<LeaderRow> =
        rpc("leaderboard", buildJsonObject { put("p_period", period.api); put("p_limit", limit) }.toString())

    suspend fun lookupCode(code: String): CodeHit? =
        rpc<List<CodeHit>>("lookup_code", buildJsonObject { put("p_code", code) }.toString()).firstOrNull()

    suspend fun recentReports(appId: String): List<Report> =
        rpc("recent_reports", buildJsonObject { put("p_app_id", appId); put("p_limit", 8) }.toString())

    /** Every app the server shows to this TV (RLS already hides 18+ and non-live). */
    suspend fun allApps(): List<AppSummary> = json.decodeFromString(
        call("/rest/v1/apps?select=id,short_code,name,description,developer_name,icon_url,cover_url,like_count,working_pct,package_name,cert_sha256,tags,latest:versions!apps_latest_version_fk(version_code)&status=eq.live&order=name"),
    )

    suspend fun app(id: String): AppDetail? {
        val select = "*,latest:versions!apps_latest_version_fk(*),modified_of:modified_of_app_id(name,short_code)"
        val url = "$base/rest/v1/apps".toHttpUrl().newBuilder()
            .addQueryParameter("select", select).addQueryParameter("id", "eq.$id").build()
        return json.decodeFromString<List<AppDetail>>(call(url.toString().removePrefix(base))).firstOrNull()
    }

    // ---------------------------------------------------------------- signed-in actions

    suspend fun isLiked(appId: String): Boolean =
        call("/rest/v1/likes?select=app_id&app_id=eq.$appId", signedIn = true).trim() != "[]"

    suspend fun setLiked(appId: String, liked: Boolean) {
        val me = session().userId
        if (liked) {
            call("/rest/v1/likes", "POST", buildJsonObject { put("user_id", me); put("app_id", appId) }.toString(),
                signedIn = true, prefer = "resolution=ignore-duplicates")
        } else {
            call("/rest/v1/likes?app_id=eq.$appId&user_id=eq.$me", "DELETE", signedIn = true)
        }
    }

    /**
     * "Is it working?" report. A new report replaces this TV's previous one for the
     * version: it's changed in place, so a note added from the phone stays when the
     * answer stays the same (the database clears it when Works flips to Broken).
     */
    suspend fun report(appId: String, versionId: String, working: Boolean): MyReport {
        val me = session().userId
        val fields = buildJsonObject {
            put("kind", if (working) "working" else "broken")
            put("device_model", "${Build.MANUFACTURER} ${Build.MODEL}".take(100))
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
    suspend fun myReport(versionId: String): MyReport? {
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

    suspend fun recordInstall(appId: String, versionId: String) {
        runCatching {
            call("/rest/v1/installs", "POST", buildJsonObject {
                put("device_id", deviceId); put("app_id", appId); put("version_id", versionId)
            }.toString())
        }
    }
}
