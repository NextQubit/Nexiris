package com.nextqubit.nexiris.reels

import android.content.Context
import androidx.core.content.edit

/**
 * Which apps the Reels reader may read. Nothing is read until you switch an app on here;
 * switching it off stops reading immediately (the service checks on every screen).
 */
class TrackedApps(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("reels", Context.MODE_PRIVATE)

    data class Entry(val packageName: String, val name: String, val installed: Boolean, val enabled: Boolean)

    fun isEnabled(packageName: String): Boolean =
        prefs.getStringSet(KEY, emptySet())?.contains(packageName) == true

    fun setEnabled(packageName: String, enabled: Boolean) {
        val current = prefs.getStringSet(KEY, emptySet()).orEmpty().toMutableSet()
        if (enabled) current += packageName else current -= packageName
        prefs.edit { putStringSet(KEY, current) }
    }

    fun entries(): List<Entry> = ReelParsers.all.map { parser ->
        Entry(
            packageName = parser.packageName,
            name = parser.displayName,
            installed = isInstalled(parser.packageName),
            enabled = isEnabled(parser.packageName),
        )
    }

    @Suppress("DEPRECATION")
    private fun isInstalled(pkg: String): Boolean =
        runCatching { appContext.packageManager.getPackageInfo(pkg, 0) }.isSuccess

    private companion object {
        const val KEY = "enabled_apps"
    }
}
