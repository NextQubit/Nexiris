package com.nextqubit.nexiris.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** One Reels/Shorts sitting, with what you said going in and how you felt coming out. */
@Entity(tableName = "session_notes", indices = [Index("startedAt")])
data class SessionNote(
    @PrimaryKey val id: String,
    val packageName: String,
    val surface: String,
    val startedAt: Long,
    val endedAt: Long?,
    /** INTENTION_* or null if not asked / skipped. */
    val intention: String?,
    /** -1 worse, 0 same, 1 better; null if not asked / skipped. */
    val mood: Int?,
) {
    companion object {
        const val INTENTION_BORED = "Bored"
        const val INTENTION_BREAK = "Taking a break"
        const val INTENTION_LOOKING = "Looking for something"
        val INTENTIONS = listOf(INTENTION_BORED, INTENTION_BREAK, INTENTION_LOOKING)
    }
}

/** A soft-block pause screen that was shown, and what you chose. */
@Entity(tableName = "nudge_events", indices = [Index("shownAt")])
data class NudgeEvent(
    @PrimaryKey val id: String,
    val kind: String, // KIND_*
    val surface: String,
    val shownAt: Long,
    val choice: String?, // CHOICE_* or null while showing
) {
    companion object {
        const val KIND_LIMIT = "limit"
        const val KIND_ZOMBIE = "zombie"
        const val KIND_BEDTIME = "bedtime"
        const val CHOICE_CONTINUE = "continue"
        const val CHOICE_CLOSE = "close"
    }
}

@Dao
interface WellbeingDao {
    @Upsert
    suspend fun upsertNote(note: SessionNote)

    @Upsert
    suspend fun upsertNudge(nudge: NudgeEvent)

    @Query("SELECT * FROM session_notes WHERE startedAt >= :from ORDER BY startedAt")
    fun notes(from: Long): Flow<List<SessionNote>>

    @Query("SELECT * FROM nudge_events WHERE shownAt >= :from ORDER BY shownAt")
    fun nudges(from: Long): Flow<List<NudgeEvent>>

    @Query("DELETE FROM session_notes WHERE startedAt < :cutoff")
    suspend fun deleteNotesOlderThan(cutoff: Long)

    @Query("DELETE FROM nudge_events WHERE shownAt < :cutoff")
    suspend fun deleteNudgesOlderThan(cutoff: Long)

    @Query("DELETE FROM session_notes")
    suspend fun deleteAllNotes()

    @Query("DELETE FROM nudge_events")
    suspend fun deleteAllNudges()
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `session_notes` (
                `id` TEXT NOT NULL,
                `packageName` TEXT NOT NULL,
                `surface` TEXT NOT NULL,
                `startedAt` INTEGER NOT NULL,
                `endedAt` INTEGER,
                `intention` TEXT,
                `mood` INTEGER,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_session_notes_startedAt` ON `session_notes` (`startedAt`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `nudge_events` (
                `id` TEXT NOT NULL,
                `kind` TEXT NOT NULL,
                `surface` TEXT NOT NULL,
                `shownAt` INTEGER NOT NULL,
                `choice` TEXT,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_nudge_events_shownAt` ON `nudge_events` (`shownAt`)")
    }
}
