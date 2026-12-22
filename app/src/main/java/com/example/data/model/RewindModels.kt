package com.example.data.model

import androidx.compose.runtime.Immutable

enum class AppCategory(val label: String) {
    PRODUCTIVE("Productive"),
    NEUTRAL("Normal"),
    WASTED("Wasted")
}

enum class RoastTone(val label: String) {
    BRUTAL("Brutal"),
    SOFT("Soft"),
    OFF("Off")
}

enum class ThemePreference(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class CapsuleCorner(val label: String) {
    TOP_LEFT("Top left"),
    TOP_RIGHT("Top right"),
    BOTTOM_LEFT("Bottom left"),
    BOTTOM_RIGHT("Bottom right")
}

enum class CapsuleHealth {
    TRACKING, SAFE, APPROACHING, NEAR_LIMIT, EXCEEDED
}

enum class DateRangePreset(val label: String) {
    TODAY("Today"),
    WEEK("Week"),
    MONTH("Month"),
    QUARTER("90d"),
    YEAR("Year"),
    ALL("All"),
    CUSTOM("Custom")
}

enum class NavTab(val label: String) {
    HOME("Home"),
    ANALYTICS("Analytics"),
    APPS("Apps"),
    SETTINGS("Settings")
}

@Immutable
data class AppMeta(
    val packageName: String,
    val appName: String,
    val category: AppCategory,
    val dailyLimitMinutes: Int,
    val isPinnedToCapsule: Boolean,
    val colorHex: Long,
    val iconKey: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Immutable
data class DailyAppUsage(
    val dateKey: String,
    val packageName: String,
    val minutes: Int,
    val openCount: Int
)

@Immutable
data class DailySummary(
    val dateKey: String,
    val unlocks: Int,
    val source: String // "LIVE" or "DEMO"
)

@Immutable
data class HourlyBucket(
    val dateKey: String,
    val hour: Int, // 0..23
    val activeMinutes: Int,
    val dominantPackage: String
)

@Immutable
data class UserPreferences(
    val dailyWastedLimitMinutes: Int = 120,
    val roastTone: RoastTone = RoastTone.BRUTAL,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val demoModeEnabled: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val capsuleEnabled: Boolean = false,
    val capsuleAutoSwitch: Boolean = true,
    val capsuleOpacity: Float = 0.88f,
    val capsuleScale: Float = 1.0f,
    val capsuleCorner: CapsuleCorner = CapsuleCorner.TOP_RIGHT,
    val lastSyncedAt: Long = 0L
)

@Immutable
data class SyncStatus(
    val localRecordCount: Int = 0,
    val pendingQueueCount: Int = 0,
    val lastSyncedAt: Long = 0L,
    val conflictPolicy: String = "Last-write-wins per day snapshot"
)
