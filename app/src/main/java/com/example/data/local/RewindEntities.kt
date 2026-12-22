package com.example.data.local

import androidx.room.Entity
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
