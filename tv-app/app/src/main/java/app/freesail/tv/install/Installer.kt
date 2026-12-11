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
import android.net.Uri
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.DigestOutputStream
import java.security.MessageDigest

/** A problem explained in words the user can read, in their language. */
open class UserException(message: String) : Exception(message)

class HashMismatchException : UserException(t(R.string.hash_mismatch))

object Installed {
    private val certFlags =
        if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES

    /** Version code and signing-cert SHA-256 of an installed package, or null. */
    fun info(context: Context, packageName: String): InstalledInfo? {
        val info: PackageInfo = try {
            context.packageManager.getPackageInfo(packageName, certFlags)
        } catch (_: PackageManager.NameNotFoundException) {
            return null
        }
        return InstalledInfo(versionCodeOf(info), certSha256(info))
    }

    /** Package name, version code and signer of an APK file that isn't installed (null cert if unreadable). */
    fun archiveInfo(context: Context, file: java.io.File): Triple<String, Long, String?>? {
        val info = context.packageManager.getPackageArchiveInfo(file.path, certFlags) ?: return null
        return Triple(info.packageName, versionCodeOf(info), certSha256(info))
    }

    private fun versionCodeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()

    private fun certSha256(info: PackageInfo): String? {
        val cert = if (Build.VERSION.SDK_INT >= 28) {
            val si = info.signingInfo
            // Current signer: the only content signer, or the newest in a rotation history.
            (if (si?.hasMultipleSigners() == true) si.apkContentsSigners?.singleOrNull() else si?.signingCertificateHistory?.lastOrNull())
        } else {
            @Suppress("DEPRECATION")
            info.signatures?.singleOrNull()
        }
        return cert?.toByteArray()?.let { bytes ->
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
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

sealed interface InstallResult {
    data object Success : InstallResult
    data class Failure(val message: String) : InstallResult
}

object InstallEvents {
    internal val events = MutableSharedFlow<InstallResult>(extraBufferCapacity = 4)
    val results: SharedFlow<InstallResult> = events
}

class ApkInstaller(private val context: Context, private val http: OkHttpClient) {

    /**
     * Downloads to app-private cache while hashing, then checks the hash
     * against the listing. On mismatch the file is deleted (SPEC §4.7).
     */
    suspend fun download(url: String, expectedSha256: String, expectedSize: Long?, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "apks").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val file = File(dir, "download.apk")
            val digest = MessageDigest.getInstance("SHA-256")
            http.newCall(Request.Builder().url(url).build()).execute().use { res ->
                if (!res.isSuccessful) throw UserException(t(R.string.download_failed_http, res.code))
                val body = res.body ?: throw UserException(t(R.string.download_failed))
                val total = expectedSize ?: body.contentLength().takeIf { it > 0 }
                DigestOutputStream(file.outputStream(), digest).use { out ->
                    body.byteStream().use { input ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total != null) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!hashMatches(actual, expectedSha256)) {
                file.delete()
                throw HashMismatchException()
            }
            file
        }

    /** Hands the verified file to Android's installer; the result arrives on [InstallEvents]. */
    suspend fun install(file: File, packageName: String) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(packageName)
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("base.apk", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(context, InstallReceiver::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(context, sessionId, intent, flags)
            session.commit(pending.intentSender)
        }
        file.delete()
    }
}

/** Receives the installer's answer. "Pending user action" = show Android's confirm dialog. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let(context::startActivity)
            }
            PackageInstaller.STATUS_SUCCESS -> InstallEvents.events.tryEmit(InstallResult.Success)
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                val text = when (status) {
                    PackageInstaller.STATUS_FAILURE_ABORTED -> t(R.string.inst_cancelled)
                    PackageInstaller.STATUS_FAILURE_CONFLICT -> t(R.string.inst_conflict)
                    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> t(R.string.inst_incompatible)
                    PackageInstaller.STATUS_FAILURE_STORAGE -> t(R.string.inst_storage)
                    else -> msg?.let { t(R.string.inst_failed_why, it) } ?: t(R.string.inst_failed)
                }
                InstallEvents.events.tryEmit(InstallResult.Failure(text))
            }
        }
    }
}
