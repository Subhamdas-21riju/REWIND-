package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupSerializer
import com.example.data.local.AppMetaEntity
import com.example.data.local.DailySummaryEntity
import com.example.data.local.DailyUsageEntity
import com.example.data.local.HourlyUsageEntity
import com.example.data.local.RewindDatabase
import com.example.data.local.TimeHolderRuleEntity
import com.example.data.local.UsageSessionEntity
import com.example.data.model.UserPreferences
import com.example.domain.UsageSessionSplitter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun jsonBackupRoundTrip_preservesHourlyUsageAndTimeHolders() {
    val apps = listOf(
      AppMetaEntity("com.instagram.android", "Instagram", "WASTED", 45, true, 0xFFDC2626, "", 100L)
    )
    val usage = listOf(
      DailyUsageEntity("2026-12-27", "com.instagram.android", "LIVE", 52, 4, 100L)
    )
    val summaries = listOf(
      DailySummaryEntity("2026-12-27", "LIVE", 18, 100L)
    )
    val hourly = listOf(
      HourlyUsageEntity("2026-12-27", 21, "LIVE", 38, "com.instagram.android", 100L),
      HourlyUsageEntity("2026-12-28", 9, "LIVE", 14, "com.instagram.android", 200L)
    )
    val holders = listOf(
      TimeHolderRuleEntity(1L, "Deep Work", 540, 720, 62, "ALL_WASTED", "", true, 100L)
    )
    val sessions = listOf(
      UsageSessionEntity(1L, "com.instagram.android", "Instagram", 1000L, 61000L, 60000L, "2026-12-27", UsageSessionSplitter.SOURCE_ACCESSIBILITY)
    )
    val json = BackupSerializer.exportToJson(apps, usage, summaries, UserPreferences(), hourly, holders, sessions)
    val imported = BackupSerializer.importFromJson(json).getOrThrow()
    assertEquals(2, imported.hourlyUsage.size)
    assertEquals("2026-12-27", imported.hourlyUsage[0].dateKey)
    assertEquals(21, imported.hourlyUsage[0].hour)
    assertEquals(38, imported.hourlyUsage[0].activeMinutes)
    assertEquals("com.instagram.android", imported.hourlyUsage[0].dominantPackage)
    assertEquals(1, imported.timeHolders.size)
    assertEquals("Deep Work", imported.timeHolders[0].label)
    assertEquals(540, imported.timeHolders[0].startMinutes)
    assertEquals(720, imported.timeHolders[0].endMinutes)
    assertEquals(1, imported.usageSessions.size)
    assertEquals(60000L, imported.usageSessions[0].durationMs)
    assertEquals(UsageSessionSplitter.SOURCE_ACCESSIBILITY, imported.usageSessions[0].source)
  }

  @Test
  fun roomMigration2To3_preservesExistingDataAndCreatesTimeHoldersTable(): Unit = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_2_3_test.db"
    context.deleteDatabase(dbName)

    // Create v2 schema manually and insert existing user row
    val helper = FrameworkSQLiteOpenHelperFactory().create(
      SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(dbName)
        .callback(object : SupportSQLiteOpenHelper.Callback(2) {
          override fun onCreate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS app_meta (packageName TEXT NOT NULL PRIMARY KEY, appName TEXT NOT NULL, category TEXT NOT NULL, dailyLimitMinutes INTEGER NOT NULL, isPinnedToCapsule INTEGER NOT NULL, colorHex INTEGER NOT NULL, iconKey TEXT NOT NULL, updatedAt INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS daily_usage (dateKey TEXT NOT NULL, packageName TEXT NOT NULL, source TEXT NOT NULL, minutes INTEGER NOT NULL, openCount INTEGER NOT NULL, updatedAt INTEGER NOT NULL, archivedMinutes INTEGER NOT NULL DEFAULT 0, archivedOpens INTEGER NOT NULL DEFAULT 0, lastProviderMinutes INTEGER NOT NULL DEFAULT 0, lastProviderOpens INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(dateKey, packageName, source))")
            db.execSQL("CREATE TABLE IF NOT EXISTS daily_summary (dateKey TEXT NOT NULL, source TEXT NOT NULL, unlocks INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(dateKey, source))")
            db.execSQL("CREATE TABLE IF NOT EXISTS hourly_usage (dateKey TEXT NOT NULL, hour INTEGER NOT NULL, source TEXT NOT NULL, activeMinutes INTEGER NOT NULL, dominantPackage TEXT NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(dateKey, hour, source))")
            db.execSQL("CREATE TABLE IF NOT EXISTS sync_queue (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, entityType TEXT NOT NULL, entityKey TEXT NOT NULL, action TEXT NOT NULL, timestamp INTEGER NOT NULL, synced INTEGER NOT NULL)")
            db.execSQL("INSERT INTO app_meta VALUES ('com.instagram.android', 'Instagram', 'WASTED', 45, 1, 0, '', 100)")
          }
          override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        })
        .build()
    )
    helper.writableDatabase.close()

    val migratedDb = Room.databaseBuilder(context, RewindDatabase::class.java, dbName)
      .addMigrations(
        RewindDatabase.MIGRATION_1_2,
        RewindDatabase.MIGRATION_2_3,
        RewindDatabase.MIGRATION_3_4
      )
      .allowMainThreadQueries()
      .build()

    val existingApps = migratedDb.appMetaDao().getAll()
    assertEquals(1, existingApps.size)
    assertEquals("Instagram", existingApps[0].appName)

    migratedDb.timeHolderDao().upsert(
      TimeHolderRuleEntity(0L, "Evening Lock", 1200, 1320, 127, "ALL_WASTED", "", true, 500L)
    )
    val inserted = migratedDb.timeHolderDao().getAll()
    assertEquals(1, inserted.size)
    assertEquals("Evening Lock", inserted[0].label)

    migratedDb.close()
    context.deleteDatabase(dbName)
  }

  @Test
  fun roomMigration3To4_preservesDataAndSupportsSessionQueries(): Unit = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_3_4_test.db"
    context.deleteDatabase(dbName)

    val helper = FrameworkSQLiteOpenHelperFactory().create(
      SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(dbName)
        .callback(object : SupportSQLiteOpenHelper.Callback(3) {
          override fun onCreate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS app_meta (packageName TEXT NOT NULL PRIMARY KEY, appName TEXT NOT NULL, category TEXT NOT NULL, dailyLimitMinutes INTEGER NOT NULL, isPinnedToCapsule INTEGER NOT NULL, colorHex INTEGER NOT NULL, iconKey TEXT NOT NULL, updatedAt INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS daily_usage (dateKey TEXT NOT NULL, packageName TEXT NOT NULL, source TEXT NOT NULL, minutes INTEGER NOT NULL, openCount INTEGER NOT NULL, updatedAt INTEGER NOT NULL, archivedMinutes INTEGER NOT NULL DEFAULT 0, archivedOpens INTEGER NOT NULL DEFAULT 0, lastProviderMinutes INTEGER NOT NULL DEFAULT 0, lastProviderOpens INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(dateKey, packageName, source))")
            db.execSQL("CREATE TABLE IF NOT EXISTS daily_summary (dateKey TEXT NOT NULL, source TEXT NOT NULL, unlocks INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(dateKey, source))")
            db.execSQL("CREATE TABLE IF NOT EXISTS hourly_usage (dateKey TEXT NOT NULL, hour INTEGER NOT NULL, source TEXT NOT NULL, activeMinutes INTEGER NOT NULL, dominantPackage TEXT NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(dateKey, hour, source))")
            db.execSQL("CREATE TABLE IF NOT EXISTS sync_queue (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, entityType TEXT NOT NULL, entityKey TEXT NOT NULL, action TEXT NOT NULL, timestamp INTEGER NOT NULL, synced INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `time_holders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `label` TEXT NOT NULL, `startMinutes` INTEGER NOT NULL, `endMinutes` INTEGER NOT NULL, `daysMask` INTEGER NOT NULL, `targetMode` TEXT NOT NULL, `targetPackagesCsv` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
            db.execSQL("INSERT INTO app_meta VALUES ('com.github.android', 'GitHub', 'PRODUCTIVE', 0, 1, 0, '', 100)")
          }
          override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        })
        .build()
    )
    helper.writableDatabase.close()

    val migratedDb = Room.databaseBuilder(context, RewindDatabase::class.java, dbName)
      .addMigrations(
        RewindDatabase.MIGRATION_1_2,
        RewindDatabase.MIGRATION_2_3,
        RewindDatabase.MIGRATION_3_4
      )
      .allowMainThreadQueries()
      .build()

    assertEquals(1, migratedDb.appMetaDao().getAll().size)

    val sessionDao = migratedDb.usageSessionDao()
    sessionDao.insertAll(
      listOf(
        UsageSessionEntity(0L, "com.github.android", "GitHub", 1_000L, 61_000L, 60_000L, "2026-12-27", UsageSessionSplitter.SOURCE_ACCESSIBILITY),
        UsageSessionEntity(0L, "com.instagram.android", "Instagram", 70_000L, 190_000L, 120_000L, "2026-12-27", UsageSessionSplitter.SOURCE_USAGE_STATS_BACKFILL),
        UsageSessionEntity(0L, "com.github.android", "GitHub", 200_000L, 245_000L, 45_000L, "2026-12-28", UsageSessionSplitter.SOURCE_ACCESSIBILITY)
      )
    )

    assertEquals(180_000L, sessionDao.getTotalDurationForDate("2026-12-27"))
    assertEquals(225_000L, sessionDao.getTotalDurationInRange("2026-12-27", "2026-12-28"))
    assertEquals(225_000L, sessionDao.getTotalDurationForMonth("2026-12"))
    assertEquals(225_000L, sessionDao.getTotalDurationForQuarter("2026-10-01", "2026-12-31"))
    assertEquals(225_000L, sessionDao.getTotalDurationForYear("2026"))

    val perAppDec27 = sessionDao.getPerAppDurationForDate("2026-12-27")
    assertEquals(2, perAppDec27.size)
    assertEquals("com.instagram.android", perAppDec27[0].packageName)
    assertEquals(120_000L, perAppDec27[0].totalDurationMs)

    // Replacing backfill from 2026-12-27 must preserve ACCESSIBILITY sessions untouched
    sessionDao.replaceBackfillFromDate(
      fromDateKey = "2026-12-27",
      sessions = listOf(
        UsageSessionEntity(0L, "com.youtube.android", "YouTube", 300_000L, 330_000L, 30_000L, "2026-12-28", UsageSessionSplitter.SOURCE_USAGE_STATS_BACKFILL)
      )
    )
    assertEquals(60_000L, sessionDao.getTotalDurationForDate("2026-12-27"))
    assertEquals(75_000L, sessionDao.getTotalDurationForDate("2026-12-28"))
    assertEquals(1, sessionDao.getIntervalsForSource(UsageSessionSplitter.SOURCE_ACCESSIBILITY, 0L, 100_000L).size)

    migratedDb.close()
    context.deleteDatabase(dbName)
  }
}

