package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "app_meta")
data class AppMetaEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val category: String, // PRODUCTIVE | NEUTRAL | WASTED
    val dailyLimitMinutes: Int,
    val isPinnedToCapsule: Boolean,
    val colorHex: Long,
    val iconKey: String,
    val updatedAt: Long
)

@Entity(
    tableName = "daily_usage",
    primaryKeys = ["dateKey", "packageName", "source"]
)
data class DailyUsageEntity(
    val dateKey: String,
    val packageName: String,
    val source: String, // LIVE | DEMO
    val minutes: Int,
    val openCount: Int,
    val updatedAt: Long,
    val archivedMinutes: Int = 0,
    val archivedOpens: Int = 0,
    val lastProviderMinutes: Int = 0,
    val lastProviderOpens: Int = 0
)

@Entity(
    tableName = "daily_summary",
    primaryKeys = ["dateKey", "source"]
)
data class DailySummaryEntity(
    val dateKey: String,
    val source: String,
    val unlocks: Int,
    val updatedAt: Long
)

@Entity(
    tableName = "hourly_usage",
    primaryKeys = ["dateKey", "hour", "source"]
)
data class HourlyUsageEntity(
    val dateKey: String,
    val hour: Int,
    val source: String,
    val activeMinutes: Int,
    val dominantPackage: String,
    val updatedAt: Long
)

@Entity(tableName = "sync_queue")
data class SyncQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entityType: String,
    val entityKey: String,
    val action: String,
    val timestamp: Long,
    val synced: Boolean = false
)

@Entity(tableName = "time_holders")
data class TimeHolderRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val label: String,
    val startMinutes: Int, // 0..1439
    val endMinutes: Int,   // 0..1439 (endMinutes < startMinutes = overnight)
    val daysMask: Int,     // bitmask Sun=1 .. Sat=64 (127 = every day)
    val targetMode: String, // ALL_WASTED | CUSTOM_APPS
    val targetPackagesCsv: String,
    val enabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "usage_sessions",
    indices = [
        Index(value = ["dateKey"], name = "index_usage_sessions_dateKey"),
        Index(value = ["packageName", "dateKey"], name = "index_usage_sessions_packageName_dateKey"),
        Index(value = ["startTime", "endTime"], name = "index_usage_sessions_startTime_endTime"),
        Index(value = ["source"], name = "index_usage_sessions_source")
    ]
)
data class UsageSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val packageName: String,
    val appName: String,
    val startTime: Long,
    val endTime: Long,
    val durationMs: Long,
    val dateKey: String, // YYYY-MM-DD in local timezone
    val source: String   // "ACCESSIBILITY" | "USAGE_STATS_BACKFILL"
)
