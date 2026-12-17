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

/** One reel/short that was on screen, from the moment it appeared until you swiped away. */
@Entity(
    tableName = "reel_views",
    indices = [Index("startedAt"), Index("packageName"), Index("creator")],
)
data class ReelView(
    @PrimaryKey val id: String,
    val packageName: String,
    val surface: String,
    val creator: String?,
    val caption: String?,
    val audio: String?,
    val hashtags: String, // space-separated, lower case
    val topic: String,
    val isAd: Boolean,
    val adLabel: String?,
    val adCta: String?,
    val adFormat: String?,
    val adCategory: String?,
    val startedAt: Long,
    val endedAt: Long,
    val dwellMs: Long,
    @ColumnInfo(defaultValue = "0") val aiContent: Boolean = false,
)

data class SurfaceSummary(
    val surface: String,
    val reels: Int,
    val ads: Int,
    val promos: Int, // paid partnerships + affiliate product tags
    val aiContent: Int,
    val totalMs: Long,
)
data class LabelCount(val label: String, val count: Int, val totalMs: Long)

@Dao
interface ReelDao {
    @Upsert
    suspend fun upsert(view: ReelView)

    @Query(
        """
        SELECT surface, COUNT(*) AS reels, SUM(isAd) AS ads,
            SUM(CASE WHEN adLabel IN ('Paid partnership', 'Affiliate') THEN 1 ELSE 0 END) AS promos,
            SUM(aiContent) AS aiContent, SUM(dwellMs) AS totalMs
        FROM reel_views WHERE startedAt >= :from GROUP BY surface ORDER BY reels DESC
        """
    )
    fun summary(from: Long): Flow<List<SurfaceSummary>>

    @Query(
        """
        SELECT creator AS label, COUNT(*) AS count, SUM(dwellMs) AS totalMs FROM reel_views
        WHERE startedAt >= :from AND isAd = 0 AND creator IS NOT NULL
        GROUP BY creator ORDER BY totalMs DESC LIMIT :limit
        """
    )
    fun topCreators(from: Long, limit: Int = 10): Flow<List<LabelCount>>

    @Query(
        """
        SELECT topic AS label, COUNT(*) AS count, SUM(dwellMs) AS totalMs FROM reel_views
        WHERE startedAt >= :from AND isAd = 0
        GROUP BY topic ORDER BY totalMs DESC
        """
    )
    fun topics(from: Long): Flow<List<LabelCount>>

    @Query("SELECT hashtags FROM reel_views WHERE startedAt >= :from AND isAd = 0 AND hashtags != ''")
    fun hashtagStrings(from: Long): Flow<List<String>>

    @Query(
        """
        SELECT COALESCE(adFormat, 'Unknown') AS label, COUNT(*) AS count, SUM(dwellMs) AS totalMs
        FROM reel_views WHERE startedAt >= :from AND isAd = 1
        GROUP BY label ORDER BY count DESC
        """
    )
    fun adFormats(from: Long): Flow<List<LabelCount>>

    @Query(
        """
        SELECT COALESCE(adCategory, 'General') AS label, COUNT(*) AS count, SUM(dwellMs) AS totalMs
        FROM reel_views WHERE startedAt >= :from AND isAd = 1
        GROUP BY label ORDER BY count DESC
        """
    )
    fun adCategories(from: Long): Flow<List<LabelCount>>

    @Query(
        """
        SELECT creator AS label, COUNT(*) AS count, SUM(dwellMs) AS totalMs FROM reel_views
        WHERE startedAt >= :from AND isAd = 1 AND creator IS NOT NULL
        GROUP BY creator ORDER BY count DESC LIMIT :limit
        """
    )
    fun topAdvertisers(from: Long, limit: Int = 10): Flow<List<LabelCount>>

    @Query("SELECT * FROM reel_views WHERE startedAt >= :from ORDER BY startedAt")
    fun inRange(from: Long): Flow<List<ReelView>>

    @Query("SELECT * FROM reel_views ORDER BY startedAt DESC LIMIT :limit")
    fun recent(limit: Int = 40): Flow<List<ReelView>>
}

/** v1 → v2: adds reel_views. Column types and indices must match what Room expects exactly. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `reel_views` (
                `id` TEXT NOT NULL,
                `packageName` TEXT NOT NULL,
                `surface` TEXT NOT NULL,
                `creator` TEXT,
                `caption` TEXT,
                `audio` TEXT,
                `hashtags` TEXT NOT NULL,
                `topic` TEXT NOT NULL,
                `isAd` INTEGER NOT NULL,
                `adLabel` TEXT,
                `adCta` TEXT,
                `adFormat` TEXT,
                `adCategory` TEXT,
                `startedAt` INTEGER NOT NULL,
                `endedAt` INTEGER NOT NULL,
                `dwellMs` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_reel_views_startedAt` ON `reel_views` (`startedAt`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_reel_views_packageName` ON `reel_views` (`packageName`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_reel_views_creator` ON `reel_views` (`creator`)")
    }
}

/**
 * v2 → v3: adds aiContent, and cleans creator names that v0.2.0 saved with Instagram's
 * avatar label ("Profile picture of alice", 19 characters of prefix).
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `reel_views` ADD COLUMN `aiContent` INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            "UPDATE reel_views SET creator = substr(creator, 20) WHERE creator LIKE 'Profile picture of %'"
        )
    }
}
