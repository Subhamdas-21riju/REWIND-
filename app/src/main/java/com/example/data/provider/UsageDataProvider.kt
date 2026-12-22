package com.example.data.provider

import com.example.data.model.AppMeta
import com.example.data.model.DailyAppUsage
import com.example.data.model.DailySummary
import com.example.data.model.HourlyBucket

data class UsageSnapshotPayload(
    val source: String, // "LIVE" or "DEMO"
    val apps: List<AppMeta>,
    val dailyUsage: List<DailyAppUsage>,
    val dailySummaries: List<DailySummary>,
    val hourlyBuckets: List<HourlyBucket>
)

interface UsageDataProvider {
    val sourceId: String
    suspend fun fetchHistory(daysBack: Int, knownApps: Map<String, String> = emptyMap()): UsageSnapshotPayload
    fun getForegroundPackage(): String?
}
