package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AppMetaEntity::class,
        DailyUsageEntity::class,
        DailySummaryEntity::class,
        HourlyUsageEntity::class,
        SyncQueueEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class RewindDatabase : RoomDatabase() {
    abstract fun appMetaDao(): AppMetaDao
    abstract fun usageDao(): UsageDao
    abstract fun syncQueueDao(): SyncQueueDao

    companion object {
        @Volatile
        private var INSTANCE: RewindDatabase? = null

        fun getInstance(context: Context): RewindDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RewindDatabase::class.java,
                    "rewind_screen_time.db"
                ).fallbackToDestructiveMigration(dropAllTables = true).build().also { INSTANCE = it }
            }
        }
    }
}
