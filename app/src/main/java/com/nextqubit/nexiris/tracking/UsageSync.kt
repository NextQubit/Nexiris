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
class UsageSync(context: Context, private val dao: AppUsageDao) {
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

            val events = usm.queryEvents(from, now)
            val event = UsageEvents.Event()
            val open = HashMap<String, Pair<String, Long>>() // "pkg/class" -> (pkg, start)
            val out = ArrayList<AppUsageEntry>()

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
                }
            }

            if (out.isNotEmpty()) dao.insertAll(out)
            val nextCursor = open.values.minOfOrNull { it.second } ?: now
            prefs.edit { putLong(KEY_CURSOR, nextCursor) }
        }
    }

    /**
     * After "Delete everything": start again from now, so already-deleted screen time isn't
     * immediately re-imported from Android's own (multi-day) usage history.
     */
    fun resetCursor() = prefs.edit { putLong(KEY_CURSOR, System.currentTimeMillis()) }

    private companion object {
        const val KEY_CURSOR = "cursor"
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
