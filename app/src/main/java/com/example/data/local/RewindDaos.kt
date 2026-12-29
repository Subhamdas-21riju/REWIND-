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

    @Query("DELETE FROM daily_usage WHERE source = :source AND dateKey = :dateKey")
    suspend fun clearDailyUsageForDate(source: String, dateKey: String)

    @Query("DELETE FROM daily_summary WHERE source = :source")
    suspend fun clearDailySummaries(source: String)

    @Query("DELETE FROM hourly_usage WHERE source = :source")
    suspend fun clearHourlyUsage(source: String)

    @Query("DELETE FROM hourly_usage WHERE source = :source AND dateKey = :dateKey")
    suspend fun clearHourlyUsageForDate(source: String, dateKey: String)

    @Transaction
    suspend fun replaceLiveDayFromSessions(
        dateKey: String,
        dailyUsage: List<DailyUsageEntity>,
        hourlyUsage: List<HourlyUsageEntity>
    ) {
        clearDailyUsageForDate("LIVE", dateKey)
        clearHourlyUsageForDate("LIVE", dateKey)
        if (dailyUsage.isNotEmpty()) upsertDailyUsage(dailyUsage)
        if (hourlyUsage.isNotEmpty()) upsertHourlyUsage(hourlyUsage)
    }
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

@Dao
interface TimeHolderDao {
    @Query("SELECT * FROM time_holders ORDER BY startMinutes ASC, id ASC")
    fun observeAll(): Flow<List<TimeHolderRuleEntity>>

    @Query("SELECT * FROM time_holders ORDER BY startMinutes ASC, id ASC")
    suspend fun getAll(): List<TimeHolderRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: TimeHolderRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rules: List<TimeHolderRuleEntity>)

    @Query("UPDATE time_holders SET enabled = :enabled, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean, updatedAt: Long)

    @Query("DELETE FROM time_holders WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM time_holders")
    suspend fun clearAll()
}

data class AppDurationAggregate(
    val packageName: String,
    val appName: String,
    val totalDurationMs: Long,
    val sessionCount: Int
)

data class SessionInterval(
    val startTime: Long,
    val endTime: Long
)

@Dao
interface UsageSessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: UsageSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sessions: List<UsageSessionEntity>)

    @Query("SELECT * FROM usage_sessions ORDER BY startTime DESC")
    fun observeAll(): Flow<List<UsageSessionEntity>>

    @Query("SELECT * FROM usage_sessions ORDER BY startTime ASC")
    suspend fun getAll(): List<UsageSessionEntity>

    @Query("SELECT * FROM usage_sessions WHERE dateKey = :dateKey ORDER BY startTime ASC")
    suspend fun getSessionsForDate(dateKey: String): List<UsageSessionEntity>

    @Query("SELECT * FROM usage_sessions WHERE dateKey >= :fromDateKey ORDER BY startTime ASC")
    suspend fun getSessionsFromDate(fromDateKey: String): List<UsageSessionEntity>

    @Query("SELECT DISTINCT dateKey FROM usage_sessions ORDER BY dateKey ASC")
    suspend fun getDistinctDateKeys(): List<String>

    // Exact date queries
    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM usage_sessions WHERE dateKey = :dateKey")
    suspend fun getTotalDurationForDate(dateKey: String): Long

    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM usage_sessions WHERE dateKey = :dateKey")
    fun observeTotalDurationForDate(dateKey: String): Flow<Long>

    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM usage_sessions WHERE packageName = :packageName AND dateKey = :dateKey")
    suspend fun getPackageDurationForDate(packageName: String, dateKey: String): Long

    @Query(
        """
        SELECT packageName, MAX(appName) AS appName, COALESCE(SUM(durationMs), 0) AS totalDurationMs, COUNT(*) AS sessionCount
        FROM usage_sessions
        WHERE dateKey = :dateKey
        GROUP BY packageName
        ORDER BY totalDurationMs DESC
        """
    )
    suspend fun getPerAppDurationForDate(dateKey: String): List<AppDurationAggregate>

    @Query(
        """
        SELECT packageName, MAX(appName) AS appName, COALESCE(SUM(durationMs), 0) AS totalDurationMs, COUNT(*) AS sessionCount
        FROM usage_sessions
        WHERE dateKey = :dateKey
        GROUP BY packageName
        ORDER BY totalDurationMs DESC
        """
    )
    fun observePerAppDurationForDate(dateKey: String): Flow<List<AppDurationAggregate>>

    // Date range queries (week / custom)
    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM usage_sessions WHERE dateKey BETWEEN :startDateKey AND :endDateKey")
    suspend fun getTotalDurationInRange(startDateKey: String, endDateKey: String): Long

    @Query(
        """
        SELECT packageName, MAX(appName) AS appName, COALESCE(SUM(durationMs), 0) AS totalDurationMs, COUNT(*) AS sessionCount
        FROM usage_sessions
        WHERE dateKey BETWEEN :startDateKey AND :endDateKey
        GROUP BY packageName
        ORDER BY totalDurationMs DESC
        """
    )
    suspend fun getPerAppDurationInRange(startDateKey: String, endDateKey: String): List<AppDurationAggregate>

    // Month queries (yearMonthPrefix = "yyyy-MM")
    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM usage_sessions WHERE dateKey LIKE :yearMonthPrefix || '%'")
    suspend fun getTotalDurationForMonth(yearMonthPrefix: String): Long

    @Query(
        """
        SELECT packageName, MAX(appName) AS appName, COALESCE(SUM(durationMs), 0) AS totalDurationMs, COUNT(*) AS sessionCount
        FROM usage_sessions
        WHERE dateKey LIKE :yearMonthPrefix || '%'
        GROUP BY packageName
        ORDER BY totalDurationMs DESC
        """
    )
    suspend fun getPerAppDurationForMonth(yearMonthPrefix: String): List<AppDurationAggregate>

    // Quarter queries (startDateKey..endDateKey)
    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM usage_sessions WHERE dateKey BETWEEN :startDateKey AND :endDateKey")
    suspend fun getTotalDurationForQuarter(startDateKey: String, endDateKey: String): Long

    @Query(
        """
        SELECT packageName, MAX(appName) AS appName, COALESCE(SUM(durationMs), 0) AS totalDurationMs, COUNT(*) AS sessionCount
        FROM usage_sessions
        WHERE dateKey BETWEEN :startDateKey AND :endDateKey
        GROUP BY packageName
        ORDER BY totalDurationMs DESC
        """
    )
    suspend fun getPerAppDurationForQuarter(startDateKey: String, endDateKey: String): List<AppDurationAggregate>

    // Year queries (yearPrefix = "yyyy")
    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM usage_sessions WHERE dateKey LIKE :yearPrefix || '%'")
    suspend fun getTotalDurationForYear(yearPrefix: String): Long

    @Query(
        """
        SELECT packageName, MAX(appName) AS appName, COALESCE(SUM(durationMs), 0) AS totalDurationMs, COUNT(*) AS sessionCount
        FROM usage_sessions
        WHERE dateKey LIKE :yearPrefix || '%'
        GROUP BY packageName
        ORDER BY totalDurationMs DESC
        """
    )
    suspend fun getPerAppDurationForYear(yearPrefix: String): List<AppDurationAggregate>

    // Overlap check & atomic backfill replacement (never touches ACCESSIBILITY rows)
    @Query(
        """
        SELECT startTime, endTime FROM usage_sessions
        WHERE source = :source AND endTime > :fromMs AND startTime < :toMs
        ORDER BY startTime ASC
        """
    )
    suspend fun getIntervalsForSource(source: String, fromMs: Long, toMs: Long): List<SessionInterval>

    @Query("DELETE FROM usage_sessions WHERE source = 'USAGE_STATS_BACKFILL' AND dateKey >= :fromDateKey")
    suspend fun deleteBackfillFromDate(fromDateKey: String)

    @Transaction
    suspend fun replaceBackfillFromDate(fromDateKey: String, sessions: List<UsageSessionEntity>) {
        deleteBackfillFromDate(fromDateKey)
        if (sessions.isNotEmpty()) {
            insertAll(sessions)
        }
    }

    @Query("DELETE FROM usage_sessions")
    suspend fun clearAll()
}
