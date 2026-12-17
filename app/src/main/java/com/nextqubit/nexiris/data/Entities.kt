package com.nextqubit.nexiris.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One continuous "item" played in a media app: a song, a video, a podcast episode.
 * [playedMs] counts only time spent in the PLAYING state, so pauses don't inflate it.
 */
@Entity(
    tableName = "playback",
    indices = [Index("startedAt"), Index("packageName"), Index("lastUpdatedAt")],
)
data class PlaybackEntry(
    @PrimaryKey val id: String,
    val packageName: String,
    val title: String,
    val artist: String?,
    val album: String?,
    val mediaDurationMs: Long?,
    val startedAt: Long,
    val lastUpdatedAt: Long,
    val playedMs: Long,
)

/**
 * One stretch of an app's activity being in the foreground, from UsageStatsManager events.
 * [id] is "package/class@start" so re-reading the same events never creates duplicates.
 */
@Entity(
    tableName = "app_usage",
    indices = [Index("startedAt"), Index("packageName")],
)
data class AppUsageEntry(
    @PrimaryKey val id: String,
    val packageName: String,
    val startedAt: Long,
    val endedAt: Long,
)

/** Query result rows. */
data class PackageTotal(val packageName: String, val totalMs: Long)

data class TitleTotal(
    val packageName: String,
    val title: String,
    val artist: String?,
    val totalMs: Long,
    val plays: Int,
)
