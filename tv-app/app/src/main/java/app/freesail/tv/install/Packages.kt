package app.freesail.tv.install

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat

/** Counts up whenever an app is installed, updated or removed, so screens reading it re-check. */
object PackageChanges {
    var count by mutableIntStateOf(0); private set

    fun watch(context: Context) {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { count++ }
        }, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }
}

object Uninstall {
    /** Installed, not FreeSail itself, and not part of the TV's own system. */
    fun possible(context: Context, packageName: String): Boolean {
        if (packageName == context.packageName) return false
        return try {
            context.packageManager.getApplicationInfo(packageName, 0).flags and ApplicationInfo.FLAG_SYSTEM == 0
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    /** Android asks the user to confirm. TVs without that dialog get the app's settings page. */
    fun start(context: Context, packageName: String) {
        val uri = Uri.fromParts("package", packageName, null)
        for (action in listOf(Intent.ACTION_DELETE, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)) {
            try {
                context.startActivity(Intent(action, uri))
                return
            } catch (_: Exception) { /* try the next one */ }
        }
    }
}
