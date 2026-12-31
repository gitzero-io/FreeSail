package app.freesail.tv.install

import android.os.ParcelFileDescriptor
import java.io.IOException
import kotlin.system.exitProcess

/**
 * Runs in a small process that Shizuku starts with its own rights (decision 0038), not in FreeSail's.
 * Kept as small as possible: it can only create, fill, finish or drop one of Android's install
 * sessions. What goes in was downloaded and checked by FreeSail (see [ApkInstaller]).
 *
 * It asks for nothing extra: no older versions over newer ones, no permissions granted
 * up front, no checks of Android's switched off.
 *
 * Shizuku makes it by class name, so R8 must not rename it (proguard-rules.pro).
 */
class ShellInstaller : IShellInstaller.Stub() {
    override fun destroy() = exitProcess(0)

    override fun create(size: Long, userId: Int, installer: String): String =
        pm("install-create", "--user", userId.toString(), "-r", "-i", installer, "-S", size.toString())

    override fun write(sessionId: Int, size: Long, apk: ParcelFileDescriptor): String =
        pm("install-write", "-S", size.toString(), sessionId.toString(), "base.apk", "-", input = apk)

    override fun commit(sessionId: Int): String = pm("install-commit", sessionId.toString())

    override fun abandon(sessionId: Int): String = pm("install-abandon", sessionId.toString())

    /** Arguments go to the tool as they are; no shell reads them. */
    private fun pm(vararg args: String, input: ParcelFileDescriptor? = null): String {
        val process = ProcessBuilder("/system/bin/pm", *args).redirectErrorStream(true).start()
        try {
            process.outputStream.use { out ->
                input?.let { ParcelFileDescriptor.AutoCloseInputStream(it).use { apk -> apk.copyTo(out, 64 * 1024) } }
            }
        } catch (_: IOException) {
            // The tool stopped reading; what it printed says why.
        }
        val text = process.inputStream.bufferedReader().readText().trim()
        process.waitFor()
        return text
    }
}
