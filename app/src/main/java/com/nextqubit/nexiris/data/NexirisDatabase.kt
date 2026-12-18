package com.nextqubit.nexiris.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PlaybackEntry::class, AppUsageEntry::class, ReelView::class, SensorEvent::class, CreatorTopic::class, SessionNote::class, NudgeEvent::class,
        NotificationRecord::class, DeviceEvent::class,
    ],
    version = 8,
    exportSchema = false,
)
abstract class NexirisDatabase : RoomDatabase() {
    abstract fun playbackDao(): PlaybackDao
    abstract fun appUsageDao(): AppUsageDao
    abstract fun reelDao(): ReelDao
    abstract fun sensorDao(): SensorDao
    abstract fun wellbeingDao(): WellbeingDao
    abstract fun notificationDao(): NotificationDao

    companion object {
        fun create(context: Context): NexirisDatabase =
            Room.databaseBuilder(context, NexirisDatabase::class.java, "nexiris.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                .build()
    }
}
