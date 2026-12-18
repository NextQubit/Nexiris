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
    // Engagement while this reel was on screen (v0.5). These are the strongest ranking signals.
    @ColumnInfo(defaultValue = "0") val liked: Boolean = false,
    @ColumnInfo(defaultValue = "0") val saved: Boolean = false,
    @ColumnInfo(defaultValue = "0") val commentsOpened: Boolean = false,
    @ColumnInfo(defaultValue = "0") val shareOpened: Boolean = false,
    @ColumnInfo(defaultValue = "0") val swipedBack: Boolean = false,
    /** FOLLOW_* : whether you follow / subscribe to the creator, as shown on screen. */
    @ColumnInfo(defaultValue = "-1") val following: Int = FOLLOW_UNKNOWN,
    /** Instagram's "AI-generated profile" label: the creator itself is an AI persona. */
    @ColumnInfo(defaultValue = "0") val aiProfile: Boolean = false,
    /** Topic picked by on-device AI for a reel keywords left in Other; "Other" = tried, no luck. */
    val aiTopic: String? = null,
) {
    val engaged: Boolean get() = liked || saved || commentsOpened || shareOpened || swipedBack

    companion object {
        const val FOLLOW_UNKNOWN = -1
        const val FOLLOW_NO = 0
        const val FOLLOW_YES = 1
    }
}

/** A topic you chose for a creator ("teach it"); applies to all of their reels. */
@Entity(tableName = "creator_topics", primaryKeys = ["packageName", "creator"])
data class CreatorTopic(
    val packageName: String,
    val creator: String,
    val topic: String,
    val updatedAt: Long,
)

data class EngagementTotals(
    val liked: Int,
    val saved: Int,
    val commentsOpened: Int,
    val shareOpened: Int,
    val swipedBack: Int,
    val notFollowing: Int,
    val followKnown: Int,
    val aiProfile: Int,
)

data class CreatorRef(val packageName: String, val creator: String, val reels: Int, val totalMs: Long)

/** Just what re-sorting topics needs. */
data class ReelTopicRow(
    val id: String,
    val packageName: String,
    val creator: String?,
    val caption: String?,
    val isAd: Boolean,
    val topic: String,
    val hashtags: String,
    val audio: String? = null,
    val aiTopic: String? = null,
)

/** A reel waiting for on-device AI to look at it. */
data class AiTopicRow(
    val id: String,
    val packageName: String,
    val creator: String?,
    val caption: String?,
    val hashtags: String,
    val audio: String?,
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
data class SurfaceTime(val surface: String, val totalMs: Long)
data class CreatorCount(val packageName: String, val label: String, val count: Int, val totalMs: Long)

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
        SELECT packageName, creator AS label, COUNT(*) AS count, SUM(dwellMs) AS totalMs FROM reel_views
        WHERE startedAt >= :from AND isAd = 0 AND creator IS NOT NULL
        GROUP BY packageName, creator ORDER BY totalMs DESC LIMIT :limit
        """
    )
    fun topCreators(from: Long, limit: Int = 10): Flow<List<CreatorCount>>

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

    @Query(
        """
        SELECT SUM(liked) AS liked, SUM(saved) AS saved, SUM(commentsOpened) AS commentsOpened,
            SUM(shareOpened) AS shareOpened, SUM(swipedBack) AS swipedBack,
            SUM(CASE WHEN following = 0 THEN 1 ELSE 0 END) AS notFollowing,
            SUM(CASE WHEN following >= 0 THEN 1 ELSE 0 END) AS followKnown,
            SUM(aiProfile) AS aiProfile
        FROM reel_views WHERE startedAt >= :from AND isAd = 0
        """
    )
    fun engagement(from: Long): Flow<EngagementTotals?>

    /** Creators whose reels you watched but whose topic is still unknown, most time first. */
    @Query(
        """
        SELECT packageName, creator, COUNT(*) AS reels, SUM(dwellMs) AS totalMs FROM reel_views
        WHERE startedAt >= :from AND isAd = 0 AND topic = 'Other' AND creator IS NOT NULL
        GROUP BY packageName, creator ORDER BY totalMs DESC LIMIT :limit
        """
    )
    fun unsortedCreators(from: Long, limit: Int = 8): Flow<List<CreatorRef>>

    @Query(
        """
        SELECT topic FROM reel_views
        WHERE packageName = :pkg AND creator = :creator AND topic != 'Other' AND isAd = 0
        GROUP BY topic ORDER BY COUNT(*) DESC LIMIT 1
        """
    )
    suspend fun dominantTopic(pkg: String, creator: String): String?

    @Query("SELECT id, packageName, creator, caption, isAd, topic, hashtags, audio, aiTopic FROM reel_views")
    suspend fun topicRows(): List<ReelTopicRow>

    @Query("UPDATE reel_views SET topic = :topic, hashtags = :hashtags WHERE id = :id")
    suspend fun updateTopic(id: String, topic: String, hashtags: String)

    @Query(
        """
        SELECT id, packageName, creator, caption, hashtags, audio FROM reel_views
        WHERE topic = 'Other' AND isAd = 0 AND aiTopic IS NULL
        ORDER BY startedAt DESC LIMIT :limit
        """
    )
    suspend fun awaitingAi(limit: Int): List<AiTopicRow>

    @Query("SELECT COUNT(*) FROM reel_views WHERE topic = 'Other' AND isAd = 0 AND aiTopic IS NULL")
    suspend fun awaitingAiCount(): Int

    @Query("SELECT COUNT(*) FROM reel_views WHERE aiTopic IS NOT NULL AND aiTopic != 'Other'")
    suspend fun aiSortedCount(): Int

    /** Saves the AI's pick for every reel of this creator still waiting; moves them out of Other. */
    @Query(
        """
        UPDATE reel_views SET aiTopic = :aiTopic,
            topic = CASE WHEN topic = 'Other' AND :aiTopic != 'Other' THEN :aiTopic ELSE topic END
        WHERE packageName = :pkg AND creator = :creator AND aiTopic IS NULL
        """
    )
    suspend fun setAiTopicForCreator(pkg: String, creator: String, aiTopic: String)

    @Query(
        """
        UPDATE reel_views SET aiTopic = :aiTopic,
            topic = CASE WHEN topic = 'Other' AND :aiTopic != 'Other' THEN :aiTopic ELSE topic END
        WHERE id = :id
        """
    )
    suspend fun setAiTopic(id: String, aiTopic: String)

    @Query("SELECT * FROM creator_topics")
    suspend fun creatorTopics(): List<CreatorTopic>

    @Query("SELECT topic FROM creator_topics WHERE packageName = :pkg AND creator = :creator")
    suspend fun creatorTopic(pkg: String, creator: String): String?

    @Upsert
    suspend fun setCreatorTopic(topic: CreatorTopic)

    /** Time per surface since [from]; the soft-limit engine reads this. */
    @Query("SELECT surface, SUM(dwellMs) AS totalMs FROM reel_views WHERE startedAt >= :from GROUP BY surface")
    suspend fun surfaceTimes(from: Long): List<SurfaceTime>

    @Query("DELETE FROM reel_views WHERE startedAt < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)

    @Query("DELETE FROM reel_views")
    suspend fun deleteAll()

    @Query("DELETE FROM creator_topics")
    suspend fun deleteCreatorTopics()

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

/**
 * v4 → v5: engagement, follow status and AI-profile columns; mic/camera audio details;
 * per-creator topics; ad types renamed so they don't look like content topics.
 * Every added NOT NULL column declares the same default as its @ColumnInfo.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        listOf("liked", "saved", "commentsOpened", "shareOpened", "swipedBack", "aiProfile").forEach {
            db.execSQL("ALTER TABLE `reel_views` ADD COLUMN `$it` INTEGER NOT NULL DEFAULT 0")
        }
        db.execSQL("ALTER TABLE `reel_views` ADD COLUMN `following` INTEGER NOT NULL DEFAULT -1")
        db.execSQL("ALTER TABLE `sensor_events` ADD COLUMN `audioSource` INTEGER")
        db.execSQL("ALTER TABLE `sensor_events` ADD COLUMN `deviceType` INTEGER")
        db.execSQL("ALTER TABLE `sensor_events` ADD COLUMN `silenced` INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `creator_topics` (
                `packageName` TEXT NOT NULL,
                `creator` TEXT NOT NULL,
                `topic` TEXT NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`packageName`, `creator`)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            UPDATE reel_views SET adFormat = CASE adFormat
                WHEN 'Shopping' THEN 'Buy / shop'
                WHEN 'Lead / sign-up' THEN 'Sign up / lead'
                WHEN 'Awareness / traffic' THEN 'Learn more'
                WHEN 'App install' THEN 'Install app'
                WHEN 'Unknown' THEN 'Boosted post'
                ELSE adFormat END
            WHERE isAd = 1
            """.trimIndent()
        )
    }
}

/** v8: on-device AI topic per reel. */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `reel_views` ADD COLUMN `aiTopic` TEXT")
    }
}
