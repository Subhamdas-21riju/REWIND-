package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AppMetaEntity::class,
        DailyUsageEntity::class,
        DailySummaryEntity::class,
        HourlyUsageEntity::class,
        SyncQueueEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class RewindDatabase : RoomDatabase() {
    abstract fun appMetaDao(): AppMetaDao
    abstract fun usageDao(): UsageDao
    abstract fun syncQueueDao(): SyncQueueDao

    companion object {
        @Volatile
        private var INSTANCE: RewindDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE daily_usage ADD COLUMN archivedMinutes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_usage ADD COLUMN archivedOpens INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_usage ADD COLUMN lastProviderMinutes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_usage ADD COLUMN lastProviderOpens INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE daily_usage SET lastProviderMinutes = minutes, lastProviderOpens = openCount")
            }
        }

        fun getInstance(context: Context): RewindDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RewindDatabase::class.java,
                    "rewind_screen_time.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
