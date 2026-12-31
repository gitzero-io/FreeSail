package app.freesail.tv.update

import app.freesail.tv.R
import app.freesail.tv.util.androidVersionName
import app.freesail.tv.util.t
import app.freesail.tv.install.UserException
import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.freesail.tv.BuildConfig
import app.freesail.tv.install.ApkFiles
import app.freesail.tv.install.ApkInstaller
import app.freesail.tv.install.DownloadCancelledException
import app.freesail.tv.install.HashMismatchException
import app.freesail.tv.install.Installed
import app.freesail.tv.install.PendingInstalls
import app.freesail.tv.install.installFailureText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Keeps FreeSail itself up to date. Reads updates.json from the website,
 * offers a newer version, and installs it only after the same checks as any
 * other app (hash) plus two of its own (it really is FreeSail, same signing key).
 *
 * The fields are Compose state, so the top bar and Settings update by themselves.
 */
class SelfUpdater(
    private val context: Context,
    private val http: OkHttpClient,
    private val pending: PendingInstalls,
    files: ApkFiles,
    /** This TV's Android version (API level); tests pass others. */
    private val sdkInt: Int = Build.VERSION.SDK_INT,
) {
    private val prefs = context.getSharedPreferences("freesail_update", Context.MODE_PRIVATE)
    private val installer = ApkInstaller(context, http, pending, files)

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

    /** The update has arrived and passed its checks; Android's install question comes next. */
    var onDownloaded: () -> Unit = {}

    init {
        // A self-update that failed while FreeSail wasn't running (e.g. killed during Android's dialog).
        pending.unseenFailure(PendingInstalls.Kind.SELF, null)?.let {
            message = installFailureText(it.failureStatus ?: 1, it.failureMessage); failed = true
        }
    }

    /** Android said the self-update failed or was cancelled. Only self-update results come here. */
    fun installFailed(text: String) {
        message = text; failed = true
    }

    /** Settings has shown the failure: don't show it again after a restart. */
    fun failureShown() {
        if (failed) pending.acknowledge(PendingInstalls.Kind.SELF, null)
    }

    /** For the top bar: an update the user hasn't said "Later" to. */
    val highlight: Boolean get() = UpdateRules.highlight(available, dismissedCode)

    /**
     * On launch: check if automatic checks are on and the last one was over a day ago, or was made by
     * another version (so a TV that just updated hears at once about the next one).
     */
    suspend fun checkIfDue() {
        if (autoCheck && UpdateRules.shouldCheck(prefs.getLong("last_check", 0), System.currentTimeMillis(), installedCode, prefs.getLong("checked_by", 0))) check()
    }

    /** Fetches updates.json. Failures are quiet on launch; Settings shows [message]. */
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
            prefs.edit().putLong("last_check", System.currentTimeMillis()).putLong("checked_by", installedCode).apply()
            available = UpdateRules.available(installedCode, info, BuildConfig.UPDATE_APK_PREFIX, sdkInt)
            val tooNew = UpdateRules.tooNew(installedCode, info, BuildConfig.UPDATE_APK_PREFIX, sdkInt)
            message = when {
                available != null -> null
                tooNew != null -> needsAndroid(tooNew) // not a failure: this version keeps working
                else -> t(R.string.latest_version)
            }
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
        if (!UpdateRules.runsOn(u, sdkInt)) { // [check] never offers one like this; nothing is downloaded either way
            available = null; message = needsAndroid(u); failed = false
            return
        }
        message = null; failed = false; progress = 0f
        try {
            val apk = installer.download(PendingInstalls.Kind.SELF, context.packageName, u.url, u.sha256, u.size) { progress = it ?: 0f }
            val own = Installed.info(context, context.packageName)
            UpdateRules.checkMessage(installer.check(apk, context.packageName, u.versionCode, own?.certSha256))?.let {
                throw UserException(t(it))
            }
            onDownloaded()
            // Android stops an app while it replaces it, and TVs don't let it reopen itself.
            message = t(R.string.upd_installing)
            installer.install(apk, context.packageName, PendingInstalls.Kind.SELF)
        } catch (e: HashMismatchException) {
            message = e.message; failed = true
        } catch (e: DownloadCancelledException) {
            message = e.message; failed = false
        } catch (e: Exception) {
            message = (e as? UserException)?.message ?: t(R.string.upd_failed); failed = true
        } finally {
            progress = null
        }
    }

    private fun needsAndroid(u: UpdateInfo): String =
        t(R.string.upd_needs_android, u.versionName, androidVersionName(UpdateRules.minSdkOf(u)))

    /** Stops the update download, if one is running. */
    fun cancel() {
        if (progress != null) installer.cancelDownload()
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
