package app.freesail.tv.util

import app.freesail.tv.R
import app.freesail.tv.data.Report
import app.freesail.tv.install.InstallState
import app.freesail.tv.install.InstalledInfo

// The app page's Version card: this TV's copy against the listing's, and whether
// the app suits this TV. Pure functions returning string resources, like Trust.kt.

/** "v29.4"; null when the version has no name. */
fun versionLabel(name: String?): String? =
    name?.trim()?.takeIf { it.isNotEmpty() }?.let { if (it.startsWith("v", ignoreCase = true)) it else "v$it" }

/** This TV's copy, compared with the listing's version. */
fun installedLine(state: InstallState, installed: InstalledInfo?, listingVersionCode: Long): TrustLine {
    val mine = installed?.let { versionLabel(it.versionName) ?: it.versionCode.toString() }
    return when {
        mine == null || state == InstallState.NotInstalled -> TrustLine(R.string.ver_not_installed)
        state == InstallState.UpdateAvailable -> TrustLine(R.string.ver_update, listOf(mine), Tone.Good)
        state == InstallState.SignedDifferently -> TrustLine(R.string.ver_other_source, listOf(mine), Tone.Warn)
        installed.versionCode > listingVersionCode -> TrustLine(R.string.ver_newer, listOf(mine))
        else -> TrustLine(R.string.latest_version, tone = Tone.Good)
    }
}

/** Whether this TV's Android is new enough. Says nothing about the rest of the TV, which FreeSail can't know. */
fun androidLine(minSdk: Int?, tvSdk: Int): TrustLine? = when {
    minSdk == null -> null
    minSdk > tvSdk -> TrustLine(R.string.ver_android_old, listOf(androidVersionName(minSdk), androidVersionName(tvSdk)), Tone.Warn)
    else -> TrustLine(R.string.ver_android_ok, listOf(androidVersionName(minSdk), androidVersionName(tvSdk)), Tone.Good)
}

/** What people with this TV's model reported about the latest version. */
fun sameModelLine(reports: List<Report>, model: String): TrustLine {
    val same = reports.filter { it.isLatest != false && it.deviceModel?.trim().equals(model.trim(), ignoreCase = true) }
    if (same.isEmpty()) return TrustLine(R.string.ver_model_none)
    val working = same.count { it.kind == "working" }
    return TrustLine(R.string.ver_model, listOf(working.toString(), (same.size - working).toString()))
}

/**
 * The share of [reports] that say it works, as the server counts it (private.recompute_working_pct):
 * on the latest version, from the last 30 days. Null when there are none.
 */
fun workingPct(reports: List<Report>, nowMillis: Long = System.currentTimeMillis()): Double? {
    val since = nowMillis - 30L * 24 * 60 * 60 * 1000
    val counted = reports.filter { r -> r.isLatest == true && (isoMillis(r.createdAt) ?: 0) > since }
    return if (counted.isEmpty()) null else 100.0 * counted.count { it.kind == "working" } / counted.size
}
