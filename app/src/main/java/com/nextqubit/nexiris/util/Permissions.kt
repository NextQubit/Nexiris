package com.nextqubit.nexiris.util

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.nextqubit.nexiris.reels.ReelsAccessibilityService
import com.nextqubit.nexiris.tracking.MediaListenerService

data class PermissionState(
    val mediaAccess: Boolean,
    val usageAccess: Boolean,
    val batteryUnrestricted: Boolean,
    val reelsAccess: Boolean,
) {
    val trackingReady: Boolean get() = mediaAccess && usageAccess
    val allDone: Boolean get() = trackingReady && batteryUnrestricted && reelsAccess
}

object Permissions {

    fun state(context: Context) = PermissionState(
        mediaAccess = hasNotificationListener(context),
        usageAccess = hasUsageAccess(context),
        batteryUnrestricted = isIgnoringBatteryOptimizations(context),
        reelsAccess = hasReelsAccessibility(context),
    )

    private fun reelsComponent(context: Context) =
        ComponentName(context, ReelsAccessibilityService::class.java)

    fun hasReelsAccessibility(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        val me = reelsComponent(context)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    fun openReelsAccessibilitySettings(context: Context) {
        val direct = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
            .putExtra(Intent.EXTRA_COMPONENT_NAME, reelsComponent(context).flattenToString())
        context.launch(direct, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun hasNotificationListener(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java)
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(context.packageName)

    fun openNotificationListenerSettings(context: Context) {
        val direct = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(context, MediaListenerService::class.java).flattenToString(),
            )
        } else {
            null
        }
        context.launch(direct, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    fun openUsageAccessSettings(context: Context) {
        context.launch(
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, context.packageUri()),
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
        )
    }

    fun requestBatteryUnrestricted(context: Context) {
        context.launch(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, context.packageUri()),
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        )
    }

    /** "Allow restricted settings" lives in this screen's ⋮ menu for sideloaded apps (Android 13+). */
    fun openAppInfo(context: Context) {
        context.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, context.packageUri()), null)
    }

    private fun Context.packageUri(): Uri = Uri.fromParts("package", packageName, null)

    private fun Context.launch(primary: Intent?, fallback: Intent?) {
        for (intent in listOfNotNull(primary, fallback)) {
            val ok = runCatching {
                startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            if (ok) return
        }
    }
}
