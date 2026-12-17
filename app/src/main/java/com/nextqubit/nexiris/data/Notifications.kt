package com.nextqubit.nexiris.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * One notification another app posted. Content-free by design: never the title or text,
 * only which app, which channel, when, and what you did with it.
 */
@Entity(tableName = "notifications", indices = [Index("postedAt"), Index("packageName")])
data class NotificationRecord(
    @PrimaryKey val id: String, // notification key + first post time
    val packageName: String,
    val channelId: String?,
    val channelName: String?,
    val category: String?,
    val postedAt: Long,
    val screenOn: Boolean,
    val removedAt: Long?,
    /** NotificationListenerService.REASON_* when removed (1 = tapped, 2/3 = swiped away). */
    val removalReason: Int?,
)

/** Screen-on / unlock moments, from Android's usage events. */
@Entity(tableName = "device_events", indices = [Index("time")])
data class DeviceEvent(
    @PrimaryKey val id: String, // "type@time"
    val type: String, // TYPE_*
    val time: Long,
) {
    companion object {
        const val TYPE_UNLOCK = "unlock"
        const val TYPE_SCREEN_ON = "screen_on"
    }
}

@Dao
interface NotificationDao {
    @Upsert
    suspend fun upsert(record: NotificationRecord)

    @Query("SELECT * FROM notifications WHERE id = :id")
    suspend fun byId(id: String): NotificationRecord?

    /** The still-open record for a notification key (after a restart we only know the key). */
    @Query("SELECT * FROM notifications WHERE id LIKE :key || '|%' AND removedAt IS NULL ORDER BY postedAt DESC LIMIT 1")
    suspend fun openByKey(key: String): NotificationRecord?

    @Query("SELECT * FROM notifications WHERE postedAt >= :from ORDER BY postedAt")
    fun inRange(from: Long): Flow<List<NotificationRecord>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDeviceEvents(events: List<DeviceEvent>)

    @Query("SELECT * FROM device_events WHERE time >= :from ORDER BY time")
    fun deviceEvents(from: Long): Flow<List<DeviceEvent>>

    @Query("DELETE FROM notifications WHERE postedAt < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)

    @Query("DELETE FROM device_events WHERE time < :cutoff")
    suspend fun deleteDeviceEventsOlderThan(cutoff: Long)

    @Query("DELETE FROM notifications")
    suspend fun deleteAll()

    @Query("DELETE FROM device_events")
    suspend fun deleteAllDeviceEvents()
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `notifications` (
                `id` TEXT NOT NULL,
                `packageName` TEXT NOT NULL,
                `channelId` TEXT,
                `channelName` TEXT,
                `category` TEXT,
                `postedAt` INTEGER NOT NULL,
                `screenOn` INTEGER NOT NULL,
                `removedAt` INTEGER,
                `removalReason` INTEGER,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_postedAt` ON `notifications` (`postedAt`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_packageName` ON `notifications` (`packageName`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `device_events` (
                `id` TEXT NOT NULL,
                `type` TEXT NOT NULL,
                `time` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_device_events_time` ON `device_events` (`time`)")
    }
}
