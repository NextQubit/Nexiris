package com.nextqubit.nexiris.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.util.concurrent.ConcurrentHashMap

/** Turns package names into human app names, cached. */
class AppLabels(context: Context) {
    private val pm: PackageManager = context.packageManager
    private val cache = ConcurrentHashMap<String, String>()

    fun label(packageName: String): String = cache.getOrPut(packageName) {
        runCatching {
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
    }

    /** The home-screen launcher: its "screen time" is just you looking at the home screen. */
    val launcherPackage: String? by lazy {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    }
}
