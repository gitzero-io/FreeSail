package app.freesail.tv.install

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.freesail.tv.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku
import java.io.File
import java.io.IOException

/**
 * Installing through Shizuku (decision 0038): a separate app the person starts themselves, which lets
 * FreeSail install without Android's question each time. Off until it's turned on in Settings.
 * Whenever it isn't [ready], or fails before Android has the file, the normal installer is used.
 */
class ShizukuInstalls(private val context: Context) {
    enum class Status { MISSING, STOPPED, NOT_ALLOWED, READY }

    private val prefs = context.getSharedPreferences("freesail", Context.MODE_PRIVATE)
    private val oneAtATime = Mutex()

    /** Not in the Google Play build, where Play's own rules for installing apply. */
    val offered: Boolean = BuildConfig.SHIZUKU

    var on by mutableStateOf(offered && prefs.getBoolean("shizuku", false)); private set
    var status by mutableStateOf(Status.MISSING); private set

    val ready: Boolean get() = on && status == Status.READY

    init {
        if (offered) {
            Shizuku.addBinderReceivedListenerSticky { refresh() }
            Shizuku.addBinderDeadListener { refresh() }
            Shizuku.addRequestPermissionResultListener { _, _ -> refresh() }
            refresh()
        }
    }

    fun refresh() {
        if (!offered) return
        status = try {
            shizukuStatus(
                running = Shizuku.pingBinder() && !Shizuku.isPreV11(),
                allowed = { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED },
                installed = { Installed.info(context, SHIZUKU_PACKAGE) != null },
            )
        } catch (_: Exception) { // it stopped while being asked
            Status.STOPPED
        }
    }

    fun change(value: Boolean) {
        on = value
        prefs.edit().putBoolean("shizuku", value).apply()
        refresh()
        if (value && status == Status.NOT_ALLOWED) ask()
    }

    /** Shizuku's own question, or Shizuku itself if it was told not to ask again. */
    fun ask() {
        try {
            if (Shizuku.shouldShowRequestPermissionRationale()) open() else Shizuku.requestPermission(1)
        } catch (_: Exception) {
            refresh()
        }
    }

    fun open() {
        // Shizuku isn't shown on a TV's home screen, so this is the easiest way in.
        val intent = Installed.launchIntent(context, SHIZUKU_PACKAGE) ?: return
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** What Android's tool answered at the end; [status] is one of PackageInstaller's. */
    class Result(val success: Boolean, val status: Int, val message: String?)

    /**
     * Installs [apk], whose bytes are hashed again on the way in, as in the normal install.
     * [beforeCommit] saves the install; false stops it. Throws if anything goes wrong before
     * Android was told to install: nothing has happened then, and the normal installer can take over.
     * Null when the answer got lost afterwards: it may or may not have been installed.
     */
    suspend fun install(apk: VerifiedApk, beforeCommit: (sessionId: Int) -> Boolean): Pair<Int, Result?> = oneAtATime.withLock {
        val args = Shizuku.UserServiceArgs(ComponentName(context.packageName, ShellInstaller::class.java.name))
            .daemon(false).processNameSuffix("installer").tag("installer").version(BuildConfig.VERSION_CODE).debuggable(BuildConfig.DEBUG)
        val connected = CompletableDeferred<IShellInstaller>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                if (binder != null && binder.pingBinder()) connected.complete(IShellInstaller.Stub.asInterface(binder))
                else connected.completeExceptionally(IOException("no helper"))
            }
            override fun onServiceDisconnected(name: ComponentName?) {
                connected.completeExceptionally(IOException("helper stopped"))
            }
        }
        try {
            Shizuku.bindUserService(args, connection)
            val helper = withTimeout(CONNECT_MS) { connected.await() }
            val size = apk.file.length()
            val sessionId = shellSessionId(helper.create(size, Process.myUid() / 100_000, context.packageName))
                ?: throw IOException("no session")
            try {
                send(helper, sessionId, apk, size)
                if (!beforeCommit(sessionId)) throw IOException("not saved")
            } catch (e: Exception) {
                runCatching { helper.abandon(sessionId) }
                throw e
            }
            sessionId to runCatching { helper.commit(sessionId) }.getOrNull()?.let { said ->
                Result(shellSucceeded(said), shellInstallStatus(said), shellReason(said))
            }
        } finally {
            runCatching { Shizuku.unbindUserService(args, connection, true) }
        }
    }

    /** The helper can't open FreeSail's own files, so the bytes go through a pipe. */
    private suspend fun send(helper: IShellInstaller, sessionId: Int, apk: VerifiedApk, size: Long) = coroutineScope {
        val (read, write) = ParcelFileDescriptor.createPipe()
        val same = async(Dispatchers.IO) {
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(write).use { out -> apk.file.inputStream().use { copyVerifying(it, out, apk.sha256) } }
            } catch (_: IOException) { null } // the helper stopped reading
        }
        val said = read.use { helper.write(sessionId, size, it) }
        when (same.await()) {
            false -> throw HashMismatchException()
            null -> throw IOException(said)
            true -> if (!shellSucceeded(said)) throw IOException(said)
        }
    }

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val CONNECT_MS = 10_000L
    }
}
