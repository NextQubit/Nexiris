package com.nextqubit.nexiris.tracking

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nextqubit.nexiris.container
import com.nextqubit.nexiris.data.AppUsageDao
import com.nextqubit.nexiris.data.AppUsageEntry
import com.nextqubit.nexiris.data.DeviceEvent
import com.nextqubit.nexiris.data.NotificationDao
import com.nextqubit.nexiris.util.Permissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Pulls foreground/background events from UsageStatsManager and turns them into
 * [AppUsageEntry] rows (one per stretch an app's screen was on top).
 *
 * The cursor is moved only up to the oldest still-open stretch, so a stretch that is
 * in progress during one sync is read again, complete, on the next one. Deterministic
 * ids make that re-read harmless.
 */
class UsageSync(
    context: Context,
    private val dao: AppUsageDao,
    private val deviceEvents: NotificationDao,
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("usage_sync", Context.MODE_PRIVATE)
    private val mutex = Mutex()

    suspend fun sync() = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!Permissions.hasUsageAccess(appContext)) return@withContext

            val usm = appContext.getSystemService(UsageStatsManager::class.java)
            val now = System.currentTimeMillis()
            val earliest = now - MAX_LOOKBACK_MS
            val from = prefs.getLong(KEY_CURSOR, earliest).coerceAtLeast(earliest)

            backfillDeviceEventsOnce(usm, now)
            val events = usm.queryEvents(from, now)
            val event = UsageEvents.Event()
            val open = HashMap<String, Pair<String, Long>>() // "pkg/class" -> (pkg, start)
            val out = ArrayList<AppUsageEntry>()
            val device = ArrayList<DeviceEvent>()

            fun close(key: String, end: Long) {
                val (pkg, start) = open.remove(key) ?: return
                if (end > start) out += AppUsageEntry("$key@$start", pkg, start, end)
            }

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val key = "${event.packageName}/${event.className}"
                when (event.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED ->
                        open[key] = event.packageName to event.timeStamp

                    UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.ACTIVITY_STOPPED -> close(key, event.timeStamp)

                    // Screen off ends whatever was on top.
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE ->
                        open.keys.toList().forEach { close(it, event.timeStamp) }

                    UsageEvents.Event.SCREEN_INTERACTIVE ->
                        device += DeviceEvent("${DeviceEvent.TYPE_SCREEN_ON}@${event.timeStamp}", DeviceEvent.TYPE_SCREEN_ON, event.timeStamp)

                    UsageEvents.Event.KEYGUARD_HIDDEN ->
                        device += DeviceEvent("${DeviceEvent.TYPE_UNLOCK}@${event.timeStamp}", DeviceEvent.TYPE_UNLOCK, event.timeStamp)
                }
            }

            if (out.isNotEmpty()) dao.insertAll(out)
            if (device.isNotEmpty()) deviceEvents.insertDeviceEvents(device)
            val nextCursor = open.values.minOfOrNull { it.second } ?: now
            prefs.edit { putLong(KEY_CURSOR, nextCursor) }
        }
    }

    /** Once, on the first sync after updating: import the last 7 days of unlocks Android still keeps. */
    private suspend fun backfillDeviceEventsOnce(usm: UsageStatsManager, now: Long) {
        if (prefs.getBoolean(KEY_DEVICE_BACKFILL, false)) return
        val events = usm.queryEvents(now - MAX_LOOKBACK_MS, now)
        val e = UsageEvents.Event()
        val out = ArrayList<DeviceEvent>()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            when (e.eventType) {
                UsageEvents.Event.SCREEN_INTERACTIVE ->
                    out += DeviceEvent("${DeviceEvent.TYPE_SCREEN_ON}@${e.timeStamp}", DeviceEvent.TYPE_SCREEN_ON, e.timeStamp)
                UsageEvents.Event.KEYGUARD_HIDDEN ->
                    out += DeviceEvent("${DeviceEvent.TYPE_UNLOCK}@${e.timeStamp}", DeviceEvent.TYPE_UNLOCK, e.timeStamp)
            }
        }
        if (out.isNotEmpty()) deviceEvents.insertDeviceEvents(out)
        prefs.edit { putBoolean(KEY_DEVICE_BACKFILL, true) }
    }

    /**
     * After "Delete everything": start again from now, so already-deleted screen time isn't
     * immediately re-imported from Android's own (multi-day) usage history.
     */
    fun resetCursor() = prefs.edit { putLong(KEY_CURSOR, System.currentTimeMillis()) }

    private companion object {
        const val KEY_CURSOR = "cursor"
        const val KEY_DEVICE_BACKFILL = "device_backfill_done"
        val MAX_LOOKBACK_MS = TimeUnit.DAYS.toMillis(7)
    }
}

class UsageSyncWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        applicationContext.container.usageSync.sync()
        return Result.success()
    }
}
