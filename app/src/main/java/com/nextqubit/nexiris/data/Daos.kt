package com.nextqubit.nexiris.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaybackDao {
    @Upsert
    suspend fun upsert(entry: PlaybackEntry)

    @Query("DELETE FROM playback WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query(
        """
        SELECT packageName, SUM(playedMs) AS totalMs FROM playback
        WHERE startedAt >= :from AND playedMs > 0
        GROUP BY packageName ORDER BY totalMs DESC
        """
    )
    fun totalsByApp(from: Long): Flow<List<PackageTotal>>

    @Query(
        """
        SELECT packageName, title, artist, SUM(playedMs) AS totalMs, COUNT(*) AS plays FROM playback
        WHERE startedAt >= :from AND playedMs > 0
        GROUP BY packageName, title, artist ORDER BY totalMs DESC LIMIT :limit
        """
    )
    fun topTitles(from: Long, limit: Int = 15): Flow<List<TitleTotal>>

    @Query(
        """
        SELECT * FROM playback WHERE playedMs > 0
        ORDER BY lastUpdatedAt DESC LIMIT :limit
        """
    )
    fun recent(limit: Int = 30): Flow<List<PlaybackEntry>>

    @Query("SELECT * FROM playback WHERE startedAt >= :from AND playedMs > 0 ORDER BY startedAt")
    fun inRange(from: Long): Flow<List<PlaybackEntry>>

    @Query("DELETE FROM playback WHERE startedAt < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)

    @Query("DELETE FROM playback")
    suspend fun deleteAll()
}

@Dao
interface AppUsageDao {
    /** REPLACE: an entry re-read later with a corrected end time overwrites the old one. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<AppUsageEntry>)

    @Query(
        """
        SELECT packageName, SUM(endedAt - startedAt) AS totalMs FROM app_usage
        WHERE startedAt >= :from
        GROUP BY packageName ORDER BY totalMs DESC
        """
    )
    fun totalsByApp(from: Long): Flow<List<PackageTotal>>

    @Query("DELETE FROM app_usage WHERE startedAt < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)

    @Query("DELETE FROM app_usage")
    suspend fun deleteAll()
}
