package com.nextqubit.nexiris.privacy

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Process
import com.nextqubit.nexiris.util.AppLabels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Per-app data use, split into foreground (you were using the app) and background. */
data class AppData(
    val label: String,
    val packageName: String?,
    val foregroundBytes: Long,
    val backgroundBytes: Long,
    val mobileBytes: Long,
    val wifiBytes: Long,
) {
    val totalBytes: Long get() = foregroundBytes + backgroundBytes
}

/**
 * Reads Android's own per-app network accounting (NetworkStatsManager). Needs usage access,
 * which Nexiris already asks for. Buckets come split by uid and by foreground/background state.
 */
class DataUsage(context: Context, private val labels: AppLabels) {
    private val appContext = context.applicationContext
    private val stats = appContext.getSystemService(NetworkStatsManager::class.java)
    private val pm = appContext.packageManager

    private class Acc(var fg: Long = 0, var bg: Long = 0, var mobile: Long = 0, var wifi: Long = 0)

    @Suppress("DEPRECATION") // TYPE_MOBILE / TYPE_WIFI are still what querySummary takes
    suspend fun byApp(from: Long, to: Long = System.currentTimeMillis()): List<AppData> = withContext(Dispatchers.IO) {
        val perUid = HashMap<Int, Acc>()
        for (type in listOf(ConnectivityManager.TYPE_MOBILE, ConnectivityManager.TYPE_WIFI)) {
            val result: NetworkStats = runCatching { stats.querySummary(type, null, from, to) }.getOrNull() ?: continue
            val bucket = NetworkStats.Bucket()
            result.use { s ->
                while (s.hasNextBucket()) {
                    s.getNextBucket(bucket)
                    val bytes = bucket.rxBytes + bucket.txBytes
                    if (bytes <= 0) continue
                    val acc = perUid.getOrPut(bucket.uid) { Acc() }
                    if (bucket.state == NetworkStats.Bucket.STATE_FOREGROUND) acc.fg += bytes else acc.bg += bytes
                    if (type == ConnectivityManager.TYPE_MOBILE) acc.mobile += bytes else acc.wifi += bytes
                }
            }
        }
        perUid.map { (uid, a) ->
            val pkg = pm.getPackagesForUid(uid)?.firstOrNull()
            AppData(
                label = labelFor(uid, pkg),
                packageName = pkg,
                foregroundBytes = a.fg,
                backgroundBytes = a.bg,
                mobileBytes = a.mobile,
                wifiBytes = a.wifi,
            )
        }.sortedByDescending { it.backgroundBytes }
    }

    private fun labelFor(uid: Int, pkg: String?): String = when {
        uid == NetworkStats.Bucket.UID_REMOVED -> "Uninstalled apps"
        uid == NetworkStats.Bucket.UID_TETHERING -> "Hotspot / tethering"
        uid == Process.SYSTEM_UID -> "Android system"
        pkg != null -> labels.label(pkg)
        else -> "Unknown (uid $uid)"
    }
}

fun formatBytes(bytes: Long): String {
    val kb = 1024.0
    return when {
        bytes >= kb * kb * kb -> "%.1f GB".format(bytes / (kb * kb * kb))
        bytes >= kb * kb -> "%.0f MB".format(bytes / (kb * kb))
        bytes >= kb -> "%.0f KB".format(bytes / kb)
        else -> "$bytes B"
    }
}
