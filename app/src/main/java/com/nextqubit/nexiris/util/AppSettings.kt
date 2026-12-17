package com.nextqubit.nexiris.util

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** App-wide settings, observable so the UI (and the lock) react immediately. */
class AppSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _lockEnabled = MutableStateFlow(prefs.getBoolean(KEY_LOCK, false))
    val lockEnabled: StateFlow<Boolean> = _lockEnabled.asStateFlow()

    /** 0 = keep forever. */
    private val _retentionDays = MutableStateFlow(prefs.getInt(KEY_RETENTION, 0))
    val retentionDays: StateFlow<Int> = _retentionDays.asStateFlow()

    private val _wallpaperColors = MutableStateFlow(prefs.getBoolean(KEY_WALLPAPER, false))
    val wallpaperColors: StateFlow<Boolean> = _wallpaperColors.asStateFlow()

    fun setLockEnabled(value: Boolean) {
        prefs.edit { putBoolean(KEY_LOCK, value) }
        _lockEnabled.value = value
    }

    fun setRetentionDays(days: Int) {
        prefs.edit { putInt(KEY_RETENTION, days) }
        _retentionDays.value = days
    }

    fun setWallpaperColors(value: Boolean) {
        prefs.edit { putBoolean(KEY_WALLPAPER, value) }
        _wallpaperColors.value = value
    }

    companion object {
        private const val KEY_LOCK = "lock_enabled"
        private const val KEY_RETENTION = "retention_days"
        private const val KEY_WALLPAPER = "wallpaper_colors"
        val RETENTION_OPTIONS = listOf(30, 90, 180, 365, 0)

        fun retentionLabel(days: Int) = if (days == 0) "Forever" else "$days days"
    }
}
