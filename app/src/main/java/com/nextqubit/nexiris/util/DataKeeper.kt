package com.nextqubit.nexiris.util

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nextqubit.nexiris.container
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Retention and "Delete everything". */
object DataKeeper {

    /** Deletes everything older than the chosen retention period (nothing if "Forever"). */
    suspend fun applyRetention(context: Context) = withContext(Dispatchers.IO) {
        val c = context.container
        val days = c.settings.retentionDays.value
        if (days <= 0) return@withContext
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days.toLong())
        val db = c.database
        db.playbackDao().deleteOlderThan(cutoff)
        db.appUsageDao().deleteOlderThan(cutoff)
        db.reelDao().deleteOlderThan(cutoff)
        db.sensorDao().deleteOlderThan(cutoff)
        db.wellbeingDao().deleteNotesOlderThan(cutoff)
        db.wellbeingDao().deleteNudgesOlderThan(cutoff)
        db.notificationDao().deleteOlderThan(cutoff)
        db.notificationDao().deleteDeviceEventsOlderThan(cutoff)
    }

    /** Wipes all recorded history and the capture file. Settings and app switches are kept. */
    suspend fun deleteEverything(context: Context) = withContext(Dispatchers.IO) {
        val c = context.container
        val db = c.database
        db.playbackDao().deleteAll()
        db.appUsageDao().deleteAll()
        db.reelDao().deleteAll()
        db.reelDao().deleteCreatorTopics()
        db.sensorDao().deleteAll()
        db.wellbeingDao().deleteAllNotes()
        db.wellbeingDao().deleteAllNudges()
        db.notificationDao().deleteAll()
        db.notificationDao().deleteAllDeviceEvents()
        c.captureStore.clear()
        c.usageSync.resetCursor()
    }

    fun schedule(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "retention",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<RetentionWorker>(1, TimeUnit.DAYS).build(),
        )
    }
}

class RetentionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        DataKeeper.applyRetention(applicationContext)
        return Result.success()
    }
}
