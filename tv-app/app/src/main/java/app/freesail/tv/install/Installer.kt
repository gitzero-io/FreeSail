package app.freesail.tv.install

import app.freesail.tv.R
import app.freesail.tv.util.t
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import app.freesail.tv.Services
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** A problem explained in words the user can read, in their language. */
open class UserException(message: String) : Exception(message)

class HashMismatchException : UserException(t(R.string.hash_mismatch))
/** The person stopped the download ([ApkInstaller.cancelDownload]). */
class DownloadCancelledException : UserException(t(R.string.download_cancelled))

object Installed {
    private val certFlags =
        if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES

    /**
     * For APK files: Android 9 and 10 only read an archive's signers when
     * GET_SIGNATURES is asked for (GET_SIGNING_CERTIFICATES alone leaves them
     * empty; checked on an Android 9 emulator), so ask for both there.
     */
    @Suppress("DEPRECATION")
    private val archiveFlags =
        if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES else PackageManager.GET_SIGNATURES

    /** Version code and signing-cert SHA-256 of an installed package, or null. */
    fun info(context: Context, packageName: String): InstalledInfo? {
        val info: PackageInfo = try {
            context.packageManager.getPackageInfo(packageName, certFlags)
        } catch (_: PackageManager.NameNotFoundException) {
            return null
        }
        return InstalledInfo(versionCodeOf(info), (signers(info) as? Signers.One)?.certSha256, info.versionName, info.firstInstallTime)
    }

    /**
     * Every installed package with its version code and signer, in one call
     * (InstalledApps). Same rules as [info].
     */
    fun all(context: Context): Map<String, InstalledInfo> =
        context.packageManager.getInstalledPackages(certFlags).associate { info ->
            info.packageName to InstalledInfo(versionCodeOf(info), (signers(info) as? Signers.One)?.certSha256, info.versionName, info.firstInstallTime)
        }

    /** Package name, version code and signer(s) of an APK file that isn't installed; null if it isn't an APK. */
    fun archiveInfo(context: Context, file: java.io.File): ApkIdentity? {
        val info = context.packageManager.getPackageArchiveInfo(file.path, archiveFlags) ?: return null
        return ApkIdentity(info.packageName, versionCodeOf(info), signers(info))
    }

    private fun versionCodeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()

    /**
     * Who signed it. Several signers are kept apart from "couldn't read", so
     * they can be refused everywhere. With one signer and a rotated key, the
     * current (newest) certificate counts.
     */
    private fun signers(info: PackageInfo): Signers {
        // signingInfo exists only from Android 9: never touch it below that.
        val certs: List<Signature>? = (if (Build.VERSION.SDK_INT >= 28) info.signingInfo else null)?.let { si ->
            if (si.hasMultipleSigners()) si.apkContentsSigners?.toList()
            else si.signingCertificateHistory?.lastOrNull()?.let(::listOf)
        } ?: @Suppress("DEPRECATION") info.signatures?.toList()
        return when {
            certs.isNullOrEmpty() -> Signers.Unreadable
            certs.size > 1 -> Signers.Several
            else -> Signers.One(MessageDigest.getInstance("SHA-256").digest(certs[0].toByteArray()).joinToString("") { "%02x".format(it) })
        }
    }

    fun launchIntent(context: Context, packageName: String): Intent? =
        context.packageManager.getLeanbackLaunchIntentForPackage(packageName)
            ?: context.packageManager.getLaunchIntentForPackage(packageName)
}

object UnknownSources {
    /** Has the user allowed FreeSail to install apps? */
    fun allowed(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 26) context.packageManager.canRequestPackageInstalls()
        else @Suppress("DEPRECATION") Settings.Secure.getInt(context.contentResolver, Settings.Secure.INSTALL_NON_MARKET_APPS, 0) == 1

    /** Opens the right settings screen. Some TV builds lack the per-app screen, so fall back. */
    fun openSettings(context: Context): Boolean {
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= 26) {
                add(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            }
            add(Intent(Settings.ACTION_SECURITY_SETTINGS))
            add(Intent(Settings.ACTION_SETTINGS))
        }
        for (intent in candidates) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: Exception) { /* try the next one */ }
        }
        return false
    }
}

/** [PendingInstalls] storage: its own SharedPreferences file, saved synchronously. */
fun pendingInstallsStore(context: Context): PendingInstalls.Store {
    val prefs = context.getSharedPreferences("freesail_installs", Context.MODE_PRIVATE)
    return object : PendingInstalls.Store {
        override fun read(): String? = prefs.getString("records", null)
        override fun write(value: String): Boolean = prefs.edit().putString("records", value).commit()
    }
}

/** Words for an install that Android reports as failed, in the person's language. */
fun installFailureText(status: Int, message: String?): String = when (status) {
    PackageInstaller.STATUS_FAILURE_ABORTED -> t(R.string.inst_cancelled)
    PackageInstaller.STATUS_FAILURE_CONFLICT -> t(R.string.inst_conflict)
    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> t(R.string.inst_incompatible)
    PackageInstaller.STATUS_FAILURE_STORAGE -> t(R.string.inst_storage)
    else -> message?.let { t(R.string.inst_failed_why, it) } ?: t(R.string.inst_failed)
}

/** A download whose bytes matched the listing's SHA-256, waiting in its own file (see [ApkFiles]). */
class VerifiedApk(val file: File, val sha256: String)

class ApkInstaller(
    private val context: Context,
    private val http: OkHttpClient,
    private val pending: PendingInstalls,
    private val files: ApkFiles,
    /** Set for app installs, not for FreeSail's own update, which closes FreeSail and so keeps Android's question. */
    private val shizuku: ShizukuInstalls? = null,
) {

    @Volatile private var call: Call? = null
    @Volatile private var cancelled = false

    /** Stops the download in progress, if any: [download] then throws [DownloadCancelledException]. */
    fun cancelDownload() {
        cancelled = true
        call?.cancel() // also wakes a read that is waiting on a stalled connection
    }

    /**
     * Downloads to a file of its own in app-private cache while hashing, then
     * checks the hash against the listing. On mismatch the file is deleted
     * (SPEC §4.7). Other downloads, running or waiting to install, are never
     * touched. [onProgress] gets the fraction done, or null while bytes arrive
     * but the size is unknown.
     */
    suspend fun download(
        kind: PendingInstalls.Kind,
        packageName: String,
        url: String,
        expectedSha256: String,
        expectedSize: Long?,
        onProgress: (Float?) -> Unit,
    ): VerifiedApk = withContext(Dispatchers.IO) {
        cancelled = false
        val call = http.newCall(Request.Builder().url(url).build()).also { this@ApkInstaller.call = it }
        val file = try { call.execute().use { res ->
            if (!res.isSuccessful) throw UserException(t(R.string.download_failed_http, res.code))
            val body = res.body ?: throw UserException(t(R.string.download_failed))
            val total = expectedSize ?: body.contentLength().takeIf { it > 0 }
            body.byteStream().use { input ->
                files.save(kind.name.lowercase(), packageName, input, expectedSha256) { done ->
                    onProgress(total?.let { (done.toFloat() / it).coerceIn(0f, 1f) })
                }
            }
        } } catch (e: IOException) {
            throw if (cancelled) DownloadCancelledException() else e
        } finally {
            this@ApkInstaller.call = null
        }
        if (cancelled) { file?.let(files::release); throw DownloadCancelledException() }
        if (file == null) throw HashMismatchException()
        VerifiedApk(file, expectedSha256)
    }

    /**
     * Is the downloaded APK the package, version and signer the listing promised?
     * Reads the file with Android's package manager; see [verifyApk] for the rules.
     * Anything but [ApkCheck.OK] deletes the file.
     */
    fun check(apk: VerifiedApk, expectedPackage: String, expectedVersionCode: Long, expectedCert: String?): ApkCheck {
        var result = ApkCheck.UNVERIFIABLE
        try {
            result = verifyApk(expectedPackage, expectedVersionCode, expectedCert, Installed.archiveInfo(context, apk.file), Build.VERSION.SDK_INT)
            return result
        } finally {
            if (result != ApkCheck.OK) discard(apk) // also if reading the file threw
        }
    }

    /** Deletes a download that won't be installed. */
    fun discard(apk: VerifiedApk) = files.release(apk.file)

    /**
     * Hands the verified file to Android's installer (call [check] first) and returns the session id.
     * The install is saved in [PendingInstalls] BEFORE the session is committed,
     * so its result can be matched even if this process is gone by then; the
     * result arrives at [InstallReceiver] and goes to [InstallCoordinator].
     *
     * With Shizuku on and ready it goes through [ShizukuInstalls] instead, without Android's
     * question. If that fails before Android was told to install, this way is used after all.
     */
    suspend fun install(
        apk: VerifiedApk,
        packageName: String,
        kind: PendingInstalls.Kind,
        appId: String? = null,
        versionId: String? = null,
    ): Int = withContext(Dispatchers.IO) {
        if (shizuku?.ready == true) {
            try {
                return@withContext installWithShizuku(shizuku, apk, packageName, kind, appId, versionId).also { files.release(apk.file) }
            } catch (e: CancellationException) {
                if (e !is TimeoutCancellationException) { files.release(apk.file); throw e }
            } catch (e: HashMismatchException) {
                files.release(apk.file)
                throw e
            } catch (e: Exception) {
                Log.w("FreeSail", "Shizuku install didn't start; using Android's installer", e)
                shizuku.refresh()
            }
        }
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(packageName)
        val sessionId = installer.createSession(params)
        var committed = false
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite("base.apk", 0, apk.file.length()).use { out ->
                    // Hash again on the way in: Android gets exactly the bytes that were verified.
                    val same = apk.file.inputStream().use { copyVerifying(it, out, apk.sha256) }
                    if (!same) throw HashMismatchException()
                    session.fsync(out)
                }
                val record = PendingInstalls.Record(sessionId, kind, packageName, appId, versionId, startedAt = 0)
                if (!pending.add(record)) throw UserException(t(R.string.inst_failed))
                session.commit(resultIntent(sessionId, packageName).intentSender)
                committed = true
            }
        } catch (e: Exception) {
            if (!committed) runCatching { installer.abandonSession(sessionId) }
            throw e
        } finally {
            files.release(apk.file)
        }
        sessionId
    }

    private suspend fun installWithShizuku(
        shizuku: ShizukuInstalls, apk: VerifiedApk, packageName: String,
        kind: PendingInstalls.Kind, appId: String?, versionId: String?,
    ): Int {
        val version = Installed.archiveInfo(context, apk.file)?.versionCode
        val (sessionId, result) = shizuku.install(apk) { id ->
            pending.add(PendingInstalls.Record(id, kind, packageName, appId, versionId, startedAt = 0))
        }
        // The answer got lost (Shizuku stopped): see whether the app is there.
        val success = result?.success ?: (version != null && Installed.info(context, packageName)?.versionCode == version)
        Services.installs.onResult(sessionId, success, result?.status ?: PackageInstaller.STATUS_FAILURE, packageName, result?.message)
        return sessionId
    }

    /**
     * One PendingIntent per session: the request code AND the data URI carry the
     * session id, so two sessions never share (or overwrite) a PendingIntent.
     * Mutable so Android can add its result extras; the intent is explicit.
     */
    private fun resultIntent(sessionId: Int, packageName: String): PendingIntent {
        val intent = Intent(context, InstallReceiver::class.java)
            .setData(Uri.parse("freesail-install://session/$sessionId"))
            .putExtra(InstallReceiver.EXTRA_SESSION, sessionId)
            .putExtra(InstallReceiver.EXTRA_PACKAGE, packageName)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        return PendingIntent.getBroadcast(context, sessionId, intent, flags)
    }
}

/**
 * Receives the installer's answer. "Pending user action" = show Android's
 * confirm dialog. Final answers go to [InstallCoordinator] by session id. If
 * FreeSail was killed meanwhile, Android starts it again to deliver this
 * (FreeSailApplication sets everything up first).
 */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let(context::startActivity)
            return
        }
        // Our own session id must be there, and agree with Android's when Android sends one.
        val ours = intent.getIntExtra(EXTRA_SESSION, -1)
        val system = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        if (ours < 0 || (system >= 0 && system != ours)) return
        val packageName = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME) ?: intent.getStringExtra(EXTRA_PACKAGE)
        val send = Services.installs.onResult(
            ours, status == PackageInstaller.STATUS_SUCCESS, status, packageName,
            intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE),
        ) ?: return
        // Keep the process alive while the install record is sent. [send] is the shared
        // sender job, which ends only after a pass that claimed this record; waiting is
        // bounded (InstallCoordinator.RECEIVER_WAIT_MS, under the 60 s Android allows this
        // background broadcast). If Android still ends the process mid-request, the
        // record is dropped at the next start, never resent (at most once).
        val result = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try { Services.installs.awaitSend(send) } finally { result.finish() }
        }
    }

    companion object {
        const val EXTRA_SESSION = "app.freesail.tv.extra.SESSION"
        const val EXTRA_PACKAGE = "app.freesail.tv.extra.PACKAGE"
    }
}
