package com.nextqubit.nexiris.util

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalTime

/** App-wide settings, observable so the UI, the lock and the limit engine react immediately. */
class AppSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** A setting backed by SharedPreferences and exposed as a StateFlow. */
    inner class Setting<T>(
        private val key: String,
        default: T,
        read: SharedPreferences.(String, T) -> T,
        private val write: SharedPreferences.Editor.(String, T) -> Unit,
    ) {
        private val state = MutableStateFlow(prefs.read(key, default))
        val flow: StateFlow<T> = state.asStateFlow()
        val value: T get() = state.value
        fun set(v: T) {
            prefs.edit { write(key, v) }
            state.value = v
        }
    }

    private fun bool(key: String, default: Boolean) =
        Setting(key, default, { k, d -> getBoolean(k, d) }, { k, v -> putBoolean(k, v) })

    private fun int(key: String, default: Int) =
        Setting(key, default, { k, d -> getInt(k, d) }, { k, v -> putInt(k, v) })

    // Privacy & look
    val lock = bool("lock_enabled", false)
    val retentionDaysSetting = int("retention_days", 0) // 0 = forever
    val wallpaper = bool("wallpaper_colors", false)
    /** The first-start explainer was read and accepted. */
    val onboarded = bool("onboarded", false)
    /** Sort reels keywords miss with Gemini Nano on the phone. Off until you switch it on. */
    val aiTopics = bool("ai_topics", false)

    // Soft limits (minutes per day; 0 = no limit)
    val reelsLimit = int("limit_reels_min", 0)
    val shortsLimit = int("limit_shorts_min", 0)
    val zombieNudge = bool("zombie_nudge", true)
    /** A see-through pill over Reels/Shorts: session time, reel count, what this reel is. */
    val floatingCounter = bool("floating_counter", true)
    val intentionPrompt = bool("intention_prompt", false)
    val moodCheckIn = bool("mood_check_in", true)
    val bedtime = bool("bedtime_enabled", false)
    val bedtimeStartHour = int("bedtime_start_hour", 23)
    val bedtimeEndHour = int("bedtime_end_hour", 6)
    val bedtimeLimit = int("bedtime_limit_min", 10)

    // Kept for existing callers.
    val lockEnabled: StateFlow<Boolean> get() = lock.flow
    val retentionDays: StateFlow<Int> get() = retentionDaysSetting.flow
    val wallpaperColors: StateFlow<Boolean> get() = wallpaper.flow
    fun setLockEnabled(value: Boolean) = lock.set(value)
    fun setRetentionDays(days: Int) = retentionDaysSetting.set(days)
    fun setWallpaperColors(value: Boolean) = wallpaper.set(value)

    /** The daily limit for a surface ("Instagram Reels", "YouTube Shorts"/"YouTube Live"), 0 = none. Reddit has none yet. */
    fun limitFor(surface: String): Int = when {
        surface.startsWith("Instagram") -> reelsLimit.value
        surface.startsWith("YouTube") -> shortsLimit.value
        else -> 0
    }

    fun isBedtime(now: LocalTime = LocalTime.now()): Boolean {
        if (!bedtime.value) return false
        val h = now.hour
        val start = bedtimeStartHour.value
        val end = bedtimeEndHour.value
        return if (start <= end) h in start until end else h >= start || h < end
    }

    companion object {
        val RETENTION_OPTIONS = listOf(30, 90, 180, 365, 0)
        val LIMIT_OPTIONS = listOf(0, 15, 30, 45, 60, 90)
        val BEDTIME_OPTIONS = listOf(21, 22, 23, 0)

        fun retentionLabel(days: Int) = if (days == 0) "Forever" else "$days days"
        fun limitLabel(min: Int) = if (min == 0) "Off" else "${min}m"
    }
}
