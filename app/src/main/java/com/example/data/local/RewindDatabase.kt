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
        SyncQueueEntity::class,
        TimeHolderRuleEntity::class,
        UsageSessionEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class RewindDatabase : RoomDatabase() {
    abstract fun appMetaDao(): AppMetaDao
    abstract fun usageDao(): UsageDao
    abstract fun syncQueueDao(): SyncQueueDao
    abstract fun timeHolderDao(): TimeHolderDao
    abstract fun usageSessionDao(): UsageSessionDao

    companion object {
        @Volatile
        private var INSTANCE: RewindDatabase? = null

        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE daily_usage ADD COLUMN archivedMinutes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_usage ADD COLUMN archivedOpens INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_usage ADD COLUMN lastProviderMinutes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_usage ADD COLUMN lastProviderOpens INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE daily_usage SET lastProviderMinutes = minutes, lastProviderOpens = openCount")
            }
        }

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `time_holders` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `label` TEXT NOT NULL,
                        `startMinutes` INTEGER NOT NULL,
                        `endMinutes` INTEGER NOT NULL,
                        `daysMask` INTEGER NOT NULL,
                        `targetMode` TEXT NOT NULL,
                        `targetPackagesCsv` TEXT NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `usage_sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `appName` TEXT NOT NULL,
                        `startTime` INTEGER NOT NULL,
                        `endTime` INTEGER NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `dateKey` TEXT NOT NULL,
                        `source` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_usage_sessions_dateKey` ON `usage_sessions` (`dateKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_usage_sessions_packageName_dateKey` ON `usage_sessions` (`packageName`, `dateKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_usage_sessions_startTime_endTime` ON `usage_sessions` (`startTime`, `endTime`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_usage_sessions_source` ON `usage_sessions` (`source`)")
            }
        }

        fun getInstance(context: Context): RewindDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RewindDatabase::class.java,
                    "rewind_screen_time.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
