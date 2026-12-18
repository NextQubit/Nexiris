package com.nextqubit.nexiris

import android.app.Application
import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.nextqubit.nexiris.data.NexirisDatabase
import com.nextqubit.nexiris.privacy.DataUsage
import com.nextqubit.nexiris.reels.AiTopics
import com.nextqubit.nexiris.reels.CaptureStore
import com.nextqubit.nexiris.reels.ReaderHealthStore
import com.nextqubit.nexiris.reels.RetopicWorker
import com.nextqubit.nexiris.reels.TrackedApps
import com.nextqubit.nexiris.tracking.UsageSync
import com.nextqubit.nexiris.tracking.UsageSyncWorker
import com.nextqubit.nexiris.util.AppLabels
import com.nextqubit.nexiris.util.AppSettings
import com.nextqubit.nexiris.util.CrashLog
import com.nextqubit.nexiris.util.DataKeeper
import java.util.concurrent.TimeUnit

/** Hand-rolled dependency container; small enough that Hilt isn't worth it yet. */
class AppContainer(context: Context) {
    val database: NexirisDatabase = NexirisDatabase.create(context)
    val usageSync = UsageSync(context, database.appUsageDao(), database.notificationDao())
    val appLabels = AppLabels(context)
    val captureStore = CaptureStore(context)
    val trackedApps = TrackedApps(context)
    val dataUsage = DataUsage(context, appLabels)
    val settings = AppSettings(context)
    val aiTopics = AiTopics(database.reelDao())
    val readerHealth = ReaderHealthStore(context)
}

class NexirisApp : Application() {
    lateinit var container: AppContainer
        private set

    /** Errors kept on this phone for "Share crash report". Ready before anything else runs. */
    lateinit var crashLog: CrashLog
        private set

    override fun onCreate() {
        super.onCreate()
        crashLog = CrashLog(this).also { it.installHandler() }
        container = AppContainer(this)

        // Usage events are kept by Android for several days, so an hourly pull is plenty.
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "usage-sync",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<UsageSyncWorker>(1, TimeUnit.HOURS).build(),
        )
        DataKeeper.schedule(this)
        // Re-sort stored reels once whenever the topic/hashtag rules improve.
        RetopicWorker.enqueueIfRulesChanged(this)
    }
}

val Context.container: AppContainer
    get() = (applicationContext as NexirisApp).container

val Context.crashLog: CrashLog
    get() = (applicationContext as NexirisApp).crashLog
