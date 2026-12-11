package app.freesail.tv.update

import app.freesail.tv.R
import app.freesail.tv.util.t
import app.freesail.tv.install.UserException
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.freesail.tv.BuildConfig
import app.freesail.tv.install.ApkInstaller
import app.freesail.tv.install.HashMismatchException
import app.freesail.tv.install.Installed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Keeps FreeSail itself up to date. Reads version.json from the website,
 * offers a newer version, and installs it only after the same checks as any
 * other app (hash) plus two of its own (it really is FreeSail, same signing key).
 *
 * The fields are Compose state, so the top bar and Settings update by themselves.
 */
class SelfUpdater(private val context: Context, private val http: OkHttpClient) {
    private val prefs = context.getSharedPreferences("freesail_update", Context.MODE_PRIVATE)
    private val installer = ApkInstaller(context, http)

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json { ignoreUnknownKeys = true; namingStrategy = JsonNamingStrategy.SnakeCase }

    val installedCode: Long = BuildConfig.VERSION_CODE.toLong()
    val installedName: String = BuildConfig.VERSION_NAME

    var available by mutableStateOf<UpdateInfo?>(null); private set
    var checking by mutableStateOf(false); private set
    var progress by mutableStateOf<Float?>(null); private set   // non-null while downloading
    var message by mutableStateOf<String?>(null); private set   // last result, for Settings
    var failed by mutableStateOf(false); private set            // is [message] an error?
    var dismissedCode by mutableStateOf(prefs.getLong("dismissed_code", 0)); private set
    var autoCheck by mutableStateOf(prefs.getBoolean("auto_check", true)); private set

    /** For the top bar: an update the user hasn't said "Later" to. */
    val highlight: Boolean get() = UpdateRules.highlight(available, dismissedCode)

    /** On launch: check if automatic checks are on and the last one was over a day ago. */
    suspend fun checkIfDue() {
        if (autoCheck && UpdateRules.shouldCheck(prefs.getLong("last_check", 0), System.currentTimeMillis())) check()
    }

    /** Fetches version.json. Failures are quiet on launch; Settings shows [message]. */
    suspend fun check(): Boolean {
        if (checking) return false
        checking = true; message = null; failed = false
        return try {
            val info = withContext(Dispatchers.IO) {
                val req = Request.Builder().url(BuildConfig.VERSION_URL).cacheControl(CacheControl.FORCE_NETWORK).build()
                http.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) throw Exception("HTTP ${res.code}")
                    json.decodeFromString<UpdateInfo>(res.body!!.string())
                }
            }
            prefs.edit().putLong("last_check", System.currentTimeMillis()).apply()
            available = UpdateRules.available(installedCode, info, BuildConfig.UPDATE_APK_PREFIX)
            if (available == null) message = t(R.string.latest_version)
            true
        } catch (_: Exception) {
            message = t(R.string.check_failed); failed = true
            false
        } finally {
            checking = false
        }
    }

    /** Downloads, verifies and hands the update to Android. FreeSail restarts once it's installed. */
    suspend fun update() {
        val u = available ?: return
        if (progress != null) return
        message = null; failed = false; progress = 0f
        try {
            val file = installer.download(u.url, u.sha256, u.size) { progress = it }
            val own = Installed.info(context, context.packageName)
            val got = Installed.archiveInfo(context, file)
            UpdateRules.verifyFile(u, context.packageName, own?.certSha256, got?.first, got?.second, got?.third)?.let {
                file.delete(); throw UserException(t(it))
            }
            // Android stops an app while it replaces it, and TVs don't let it reopen itself.
            message = t(R.string.upd_installing)
            installer.install(file, context.packageName)
        } catch (e: HashMismatchException) {
            message = e.message; failed = true
        } catch (e: Exception) {
            message = (e as? UserException)?.message ?: t(R.string.upd_failed); failed = true
        } finally {
            progress = null
        }
    }

    fun later() {
        val u = available ?: return
        dismissedCode = u.versionCode
        prefs.edit().putLong("dismissed_code", u.versionCode).apply()
    }

    fun changeAutoCheck(on: Boolean) {
        autoCheck = on
        prefs.edit().putBoolean("auto_check", on).apply()
    }
}
