package app.freesail.tv.install

import androidx.compose.runtime.mutableStateMapOf
import app.freesail.tv.R
import app.freesail.tv.install.PendingInstalls.Kind
import app.freesail.tv.install.PendingInstalls.SendResult
import app.freesail.tv.install.PendingInstalls.SuccessOutcome
import app.freesail.tv.util.t
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/** Where an app's install button is in its journey. */
sealed interface Progress {
    data object Idle : Progress
    /** [fraction] is null while the size is unknown. */
    data class Downloading(val fraction: Float?) : Progress
    data object Installing : Progress
    data class Failed(val message: String) : Progress
}

/**
 * The one owner of app installs for the whole process.
 *
 * App pages come and go (their view models are cleared on Back); the download
 * and install keep running here, and a page reads [progress] for its package.
 * Android's results arrive by install session ([onResult]) and go only to the
 * install they belong to: app installs to that package's progress (and one
 * install record), self-updates only to [onSelfFailure].
 *
 * Install records are sent AT MOST ONCE, with retries only when the request
 * certainly wasn't sent; see [PendingInstalls].
 */
class InstallCoordinator(
    private val pending: PendingInstalls,
    private val recorder: suspend (appId: String, versionId: String) -> SendResult,
    private val sessionExists: (Int) -> Boolean,
    private val failureText: (status: Int, message: String?) -> String,
    private val scope: CoroutineScope,
    private val newInstaller: () -> ApkInstaller,
    /** report_source_changed for a version whose file didn't match: "queued", "cooldown" or "not_tracked". */
    private val reportChanged: suspend (versionId: String) -> String = { error("not set") },
    /** A string resource in the app's language ([t]; tests pass their own). */
    private val text: (Int) -> String = { t(it) },
) {
    private val states = mutableStateMapOf<String, Progress>()
    private val running = ConcurrentHashMap<String, ApkInstaller>()

    /** Where a self-update failure goes (FreeSail's own updater, shown in Settings). */
    var onSelfFailure: (String) -> Unit = {}

    /** An app's file has arrived and passed its checks; Android's install question comes next. */
    var onDownloaded: () -> Unit = {}

    /** The install state of [packageName]; Compose state, so pages update by themselves. */
    fun progress(packageName: String): Progress = states[packageName] ?: Progress.Idle

    private fun busy(packageName: String) = states[packageName].let { it is Progress.Downloading || it is Progress.Installing }

    /**
     * Downloads, verifies and hands an app to Android. Does nothing if that app is
     * already on its way. Verified = the listing's file hash, then the APK's own
     * package name, version code and signer ([verifyApk]; [certSha256] from [listingCert]).
     */
    fun install(
        appId: String, versionId: String, url: String, sha256: String, size: Long?,
        packageName: String, versionCode: Long, certSha256: String?,
    ) {
        if (busy(packageName)) return
        val installer = newInstaller()
        running[packageName] = installer
        states[packageName] = Progress.Downloading(0f)
        scope.launch {
            try {
                val apk = installer.download(Kind.APP, packageName, url, sha256, size) { states[packageName] = Progress.Downloading(it) }
                appCheckMessage(installer.check(apk, packageName, versionCode, certSha256))?.let { throw UserException(t(it)) }
                onDownloaded()
                states[packageName] = Progress.Installing
                installer.install(apk, packageName, Kind.APP, appId, versionId)
            } catch (e: HashMismatchException) {
                fileChanged(packageName, versionId)
            } catch (e: Exception) {
                states[packageName] = Progress.Failed((e as? UserException)?.message ?: t(R.string.download_failed))
            } finally {
                running.remove(packageName, installer) // only this install's handle, never a newer one's
            }
        }
    }

    /**
     * The file at the link isn't the one that was listed (most often a developer
     * replaced it). It was deleted unchecked; ask FreeSail to look at the source
     * now, and say what happens next. Offline or refused: the plain message.
     */
    internal suspend fun fileChanged(packageName: String, versionId: String) {
        val answer = try {
            withTimeoutOrNull(REPORT_TIMEOUT_MS) { reportChanged(versionId) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        states[packageName] = Progress.Failed(text(fileChangedMessage(answer)))
    }

    /** Stops a download in progress; [install] then reports "Download cancelled." */
    fun cancel(packageName: String) {
        if (states[packageName] is Progress.Downloading) running[packageName]?.cancelDownload()
    }

    /**
     * Android's final answer for [sessionId]. Safe to receive twice. Returns
     * the send job when an install record became due, so the receiver can
     * keep the process alive briefly while it's sent.
     */
    fun onResult(sessionId: Int, success: Boolean, status: Int, packageName: String?, message: String?): Job? {
        if (success) {
            val (outcome, record) = pending.onSuccess(sessionId, packageName)
            if (record?.kind == Kind.APP && states[record.packageName] == Progress.Installing) states.remove(record.packageName)
            return if (outcome == SuccessOutcome.RECORD_DUE) sendDue() else null
        }
        val record = pending.onFailure(sessionId, status, message) ?: return null // unknown or already handled
        val text = failureText(status, message)
        when (record.kind) {
            Kind.APP -> states[record.packageName] = Progress.Failed(text)
            Kind.SELF -> onSelfFailure(text)
        }
        return null
    }

    private val senderLock = Any()
    private var sender: Job? = null   // the one job sending install records, if any
    private var again = false         // asked to send again while [sender] was running

    /**
     * Sends every due install record, in the ONE shared sender job, and
     * returns that job. If the sender is already running, it is asked for one
     * more pass and returned, so whoever waits on the returned job waits for
     * a pass that starts after their record became due: the job that really
     * sends it. A pass sends its records side by side, so it lasts at most
     * [RECORD_TIMEOUT_MS]; a caller waits at most two passes ([RECEIVER_WAIT_MS]).
     */
    fun sendDue(): Job = synchronized(senderLock) {
        sender?.let { again = true; return it }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val self = coroutineContext[Job]
            try {
                while (true) {
                    sendPass()
                    synchronized(senderLock) {
                        if (!again) { sender = null; return@launch }
                        again = false
                    }
                }
            } finally {
                // However this job ends, it must not stay registered (or nothing would ever send again).
                synchronized(senderLock) { if (sender === self) { sender = null; again = false } }
            }
        }
        sender = job
        job.start()
        job
    }

    /** One pass: claims what's due (DUE -> SENDING) and sends it. Every claimed record leaves SENDING, whatever happens. */
    private suspend fun sendPass() = coroutineScope {
        for (r in pending.claimDue()) launch { sendOne(r) }
    }

    private suspend fun sendOne(r: PendingInstalls.Record) {
        var result = SendResult.DROP // cancelled or crashed mid-request: unclear, so never resent
        try {
            val appId = r.appId
            val versionId = r.versionId
            if (appId != null && versionId != null) result = recorder(appId, versionId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            result = SendResult.DROP
        } finally {
            pending.finishSend(r.sessionId, result)
        }
    }

    /**
     * For [InstallReceiver]: waits (bounded) for the shared sender job that
     * [onResult] returned. True if it finished. Past the bound the send goes
     * on unwatched; if Android then ends the process mid-request the record is
     * dropped at the next start (at most once).
     */
    suspend fun awaitSend(job: Job, timeoutMs: Long = RECEIVER_WAIT_MS): Boolean =
        withTimeoutOrNull(timeoutMs) { job.join() } != null

    /** Once per process, before anything else runs: drop leftovers, then retry what's due. */
    fun onProcessStart(): Job {
        pending.sweep(processStart = true, sessionExists = sessionExists)
        return sendDue()
    }

    /** FreeSail came to the foreground: expire stale records and retry what's due. */
    fun onForeground(): Job {
        pending.sweep(processStart = false, sessionExists = sessionExists)
        return sendDue()
    }

    /** An app page opened: show a failure that arrived while no page was there (e.g. after the process was killed). */
    fun restoreFailure(packageName: String) {
        if (busy(packageName)) return
        pending.unseenFailure(Kind.APP, packageName)?.let {
            states[packageName] = Progress.Failed(failureText(it.failureStatus ?: 1, it.failureMessage))
        }
    }

    /** A page has shown [packageName]'s failure: don't show it again after a restart. */
    fun acknowledgeFailure(packageName: String) = pending.acknowledge(Kind.APP, packageName)

    companion object {
        /** Whole-call limit for one install-record request (OkHttp callTimeout in FreeSailApi). */
        const val RECORD_TIMEOUT_MS = 10_000L
        /** How long a changed file's recheck request may take before the plain message is shown. */
        const val REPORT_TIMEOUT_MS = 8_000L
        /**
         * How long [InstallReceiver] keeps the process alive for a send: the pass
         * already running plus the pass that sends this result, plus a margin.
         * The install result is a background broadcast (its intent has no
         * FLAG_RECEIVER_FOREGROUND), which Android allows 60 s.
         */
        const val RECEIVER_WAIT_MS = 2 * RECORD_TIMEOUT_MS + 5_000L
    }
}

/**
 * What to say when the downloaded file didn't match the listing, given the
 * answer to report_source_changed (null: offline, signed out, or no answer).
 */
fun fileChangedMessage(answer: String?): Int = when (answer) {
    // A recheck is on its way (or one was asked for in the last 10 minutes).
    "queued", "cooldown" -> R.string.file_changed_rechecking
    "not_tracked" -> R.string.file_changed_untracked
    else -> R.string.hash_mismatch
}
