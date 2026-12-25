package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AppMetaDao {
    @Query("SELECT * FROM app_meta ORDER BY appName ASC")
    fun observeAll(): Flow<List<AppMetaEntity>>

    @Query("SELECT * FROM app_meta")
    suspend fun getAll(): List<AppMetaEntity>

    @Query("SELECT * FROM app_meta WHERE packageName = :packageName LIMIT 1")
    suspend fun getByPackage(packageName: String): AppMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<AppMetaEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: AppMetaEntity)

    @Query("UPDATE app_meta SET category = :category, updatedAt = :updatedAt WHERE packageName = :packageName")
    suspend fun updateCategory(packageName: String, category: String, updatedAt: Long)

    @Query("UPDATE app_meta SET dailyLimitMinutes = :limitMinutes, updatedAt = :updatedAt WHERE packageName = :packageName")
    suspend fun updateLimit(packageName: String, limitMinutes: Int, updatedAt: Long)

    @Query("UPDATE app_meta SET isPinnedToCapsule = :pinned, updatedAt = :updatedAt WHERE packageName = :packageName")
    suspend fun updatePinned(packageName: String, pinned: Boolean, updatedAt: Long)

    @Query("DELETE FROM app_meta WHERE packageName NOT IN (SELECT DISTINCT packageName FROM daily_usage WHERE source = 'LIVE')")
    suspend fun clearNonLiveApps()

    @Query("DELETE FROM app_meta")
    suspend fun clearAll()
}

@Dao
interface UsageDao {
    @Query("SELECT * FROM daily_usage WHERE source = :source ORDER BY dateKey ASC")
    fun observeDailyUsage(source: String): Flow<List<DailyUsageEntity>>

    @Query("SELECT * FROM daily_usage WHERE source = :source")
    suspend fun getDailyUsage(source: String): List<DailyUsageEntity>

    @Query("SELECT * FROM daily_summary WHERE source = :source ORDER BY dateKey ASC")
    fun observeDailySummaries(source: String): Flow<List<DailySummaryEntity>>

    @Query("SELECT * FROM daily_summary WHERE source = :source")
    suspend fun getDailySummaries(source: String): List<DailySummaryEntity>

    @Query("SELECT * FROM hourly_usage WHERE source = :source AND dateKey = :dateKey ORDER BY hour ASC")
    fun observeHourlyUsage(source: String, dateKey: String): Flow<List<HourlyUsageEntity>>

    @Query("SELECT * FROM hourly_usage WHERE source = :source ORDER BY dateKey ASC, hour ASC")
    fun observeAllHourlyUsage(source: String): Flow<List<HourlyUsageEntity>>

    @Query("SELECT * FROM hourly_usage WHERE source = :source")
    suspend fun getAllHourlyUsage(source: String): List<HourlyUsageEntity>

    @Query("SELECT COUNT(*) FROM daily_usage")
    fun observeTotalUsageRows(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyUsage(items: List<DailyUsageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailySummaries(items: List<DailySummaryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHourlyUsage(items: List<HourlyUsageEntity>)

    @Transaction
    suspend fun upsertSnapshot(
        dailyUsage: List<DailyUsageEntity>,
        dailySummaries: List<DailySummaryEntity>,
        hourlyUsage: List<HourlyUsageEntity>
    ) {
        if (dailyUsage.isNotEmpty()) upsertDailyUsage(dailyUsage)
        if (dailySummaries.isNotEmpty()) upsertDailySummaries(dailySummaries)
        if (hourlyUsage.isNotEmpty()) upsertHourlyUsage(hourlyUsage)
    }

    @Transaction
    suspend fun replaceSourceSnapshot(
        source: String,
        forceClear: Boolean,
        dailyUsage: List<DailyUsageEntity>,
        dailySummaries: List<DailySummaryEntity>,
        hourlyUsage: List<HourlyUsageEntity>
    ) {
        if (forceClear) {
            clearDailyUsage(source)
            clearDailySummaries(source)
            clearHourlyUsage(source)
        }
        upsertSnapshot(dailyUsage, dailySummaries, hourlyUsage)
    }

    @Query("DELETE FROM daily_usage WHERE source = :source")
    suspend fun clearDailyUsage(source: String)

    @Query("DELETE FROM daily_summary WHERE source = :source")
    suspend fun clearDailySummaries(source: String)

    @Query("DELETE FROM hourly_usage WHERE source = :source")
    suspend fun clearHourlyUsage(source: String)
}

@Dao
interface SyncQueueDao {
    @Query("SELECT COUNT(*) FROM sync_queue WHERE synced = 0")
    fun observePendingCount(): Flow<Int>

    @Insert
    suspend fun enqueue(item: SyncQueueEntity)

    @Query("UPDATE sync_queue SET synced = 1 WHERE synced = 0")
    suspend fun markAllSynced()

    @Query("DELETE FROM sync_queue WHERE synced = 1 AND timestamp < :olderThan")
    suspend fun pruneOldSynced(olderThan: Long)

    @Query("DELETE FROM sync_queue")
    suspend fun clearAll()
}
