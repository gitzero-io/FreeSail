package app.freesail.tv.update

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.freesail.tv.MainActivity
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.install.Installed
import app.freesail.tv.util.AppUpdate
import app.freesail.tv.util.Lang
import app.freesail.tv.util.noticeText
import app.freesail.tv.util.t
import app.freesail.tv.util.tn
import app.freesail.tv.util.updatesOnTv
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Once a day, also while FreeSail is closed: is there an update for something on this TV? Downloads and installs nothing. */
class UpdateCheckJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartJob(params: JobParameters): Boolean {
        // Open: FreeSail shows its updates itself.
        if (Services.bells.onScreen || !Services.notices.on || !UpdateNotification.allowed(this)) return false
        scope.launch {
            val failed = try { check(); false } catch (e: CancellationException) { throw e } catch (_: Exception) { true }
            jobFinished(params, failed) // after a failure Android tries again, later each time
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean { scope.cancel(); return true }

    private suspend fun check() {
        val apps = Services.api.allApps() // not the cache: this process may be days old
        val onTv = withContext(Dispatchers.IO) { Installed.all(this@UpdateCheckJob).mapValues { (pkg, info) -> Services.buildCodes.asListed(pkg, info) } }
        Services.updates.checkIfDue()
        val own = Services.updates.available?.takeIf { Services.updates.highlight }
        if (!Services.bells.onScreen) Services.notices.found(updatesOnTv(apps, onTv) + listOfNotNull(own?.asUpdate()))
    }

    companion object {
        private const val ID = 1

        /** Called while FreeSail starts: a TV that refuses the job goes without notifications, but FreeSail must open. */
        fun schedule(context: Context, on: Boolean) {
            try { plan(context, on) } catch (e: RuntimeException) { Log.w("FreeSail", "No daily update check", e) }
        }

        private fun plan(context: Context, on: Boolean) {
            val jobs = context.getSystemService(JobScheduler::class.java)
            if (!on) return jobs.cancel(ID)
            if (jobs.getPendingJob(ID) != null) return // scheduling it again would start the day over
            jobs.schedule(
                JobInfo.Builder(ID, ComponentName(context, UpdateCheckJob::class.java))
                    .setPeriodic(UpdateRules.CHECK_INTERVAL_MS)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true) // also after the TV restarts
                    .build(),
            )
        }
    }
}

/** FreeSail's own update, next to those of the apps. */
fun UpdateInfo.asUpdate() = AppUpdate("freesail $versionCode", "FreeSail")

object UpdateNotification {
    /** On the intent of the notification: open the installed apps, where the updates are. */
    const val OPEN_UPDATES = "app.freesail.tv.OPEN_UPDATES"
    private const val CHANNEL = "updates"
    private const val ID = 1

    fun allowed(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    @SuppressLint("MissingPermission") // [allowed] asks the same
    fun show(context: Context, names: List<String>) {
        if (!allowed(context)) return
        Lang.refresh() // the TV's language may have changed since this process began
        if (Build.VERSION.SDK_INT >= 26) {
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CHANNEL, t(R.string.notices_channel), NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null) })
        }
        val open = Intent(context, MainActivity::class.java).putExtra(OPEN_UPDATES, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        NotificationManagerCompat.from(context).notify(
            ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notice)
                .setContentTitle(tn(R.plurals.notices_title, names.size))
                .setContentText(noticeText(names))
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .setSilent(true)
                .build(),
        )
    }

    fun hide(context: Context) = NotificationManagerCompat.from(context).cancel(ID)
}
