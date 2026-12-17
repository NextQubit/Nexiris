package com.nextqubit.nexiris.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * A stretch of time the microphone or a camera was in use by some app.
 * Android doesn't tell ordinary apps WHICH app is recording, so we note which app was on
 * screen when it started, and whether the screen was on at all.
 */
@Entity(tableName = "sensor_events", indices = [Index("startedAt")])
data class SensorEvent(
    @PrimaryKey val id: String,
    val sensor: String, // MICROPHONE or CAMERA
    val startedAt: Long,
    val endedAt: Long?, // null while still in use (or if tracking stopped mid-way)
    val foregroundPackage: String?,
    val screenOn: Boolean,
    /** MediaRecorder.AudioSource value of the capture, when Android reports it (mic only). */
    val audioSource: Int? = null,
    /** AudioDeviceInfo type the audio came from (built-in mic, headset, …), when reported. */
    val deviceType: Int? = null,
    /** Android had muted the recording app (e.g. it was in the background without mic access). */
    @ColumnInfo(defaultValue = "0") val silenced: Boolean = false,
) {
    companion object {
        const val MICROPHONE = "Microphone"
        const val CAMERA = "Camera"
    }
}

data class SensorAppSummary(
    val foregroundPackage: String?,
    val sensor: String,
    val realMic: Boolean,
    val times: Int,
    val totalMs: Long,
)

@Dao
interface SensorDao {
    @Upsert
    suspend fun upsert(event: SensorEvent)

    @Query("SELECT * FROM sensor_events WHERE startedAt >= :from ORDER BY startedAt DESC LIMIT :limit")
    fun recent(from: Long, limit: Int = 50): Flow<List<SensorEvent>>

    @Query(
        """
        SELECT foregroundPackage, sensor,
            (sensor = 'Microphone' AND silenced = 0 AND deviceType IN (3, 7, 15, 22, 26)) AS realMic,
            COUNT(*) AS times, SUM(COALESCE(endedAt, startedAt) - startedAt) AS totalMs
        FROM sensor_events WHERE startedAt >= :from
        GROUP BY foregroundPackage, sensor, realMic ORDER BY times DESC
        """
    )
    fun byApp(from: Long): Flow<List<SensorAppSummary>>

    @Query("DELETE FROM sensor_events WHERE startedAt < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)

    @Query("DELETE FROM sensor_events")
    suspend fun deleteAll()

    /** Closes events left open when tracking stopped unexpectedly. */
    @Query("UPDATE sensor_events SET endedAt = :now WHERE endedAt IS NULL")
    suspend fun closeOpen(now: Long)
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `sensor_events` (
                `id` TEXT NOT NULL,
                `sensor` TEXT NOT NULL,
                `startedAt` INTEGER NOT NULL,
                `endedAt` INTEGER,
                `foregroundPackage` TEXT,
                `screenOn` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sensor_events_startedAt` ON `sensor_events` (`startedAt`)")
    }
}
