package com.nextqubit.nexiris.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PlaybackEntry::class, AppUsageEntry::class],
    version = 1,
    exportSchema = false,
)
abstract class NexirisDatabase : RoomDatabase() {
    abstract fun playbackDao(): PlaybackDao
    abstract fun appUsageDao(): AppUsageDao

    companion object {
        fun create(context: Context): NexirisDatabase =
            Room.databaseBuilder(context, NexirisDatabase::class.java, "nexiris.db").build()
    }
}
