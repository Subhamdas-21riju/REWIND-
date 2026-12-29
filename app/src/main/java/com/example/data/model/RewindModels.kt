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
    DARK("Dark"),
    AMOLED("AMOLED")
}

enum class CapsuleCorner(val label: String) {
    TOP_LEFT("Top left"),
    TOP_RIGHT("Top right"),
    BOTTOM_LEFT("Bottom left"),
    BOTTOM_RIGHT("Bottom right")
}

enum class PillTimerMode(val label: String, val subtitle: String) {
    CURRENT_SESSION(
        label = "Current Session",
        subtitle = "Resets to 00:00 each time you open an enabled app"
    ),
    TODAYS_TOTAL(
        label = "Today's Total",
        subtitle = "Shows cumulative time spent in that app today"
    )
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
    val capsuleAutoHide: Boolean = true,
    val capsuleOpacity: Float = 0.88f,
    val capsuleScale: Float = 1.0f,
    val capsuleCorner: CapsuleCorner = CapsuleCorner.TOP_RIGHT,
    val capsuleTimerMode: PillTimerMode = PillTimerMode.TODAYS_TOTAL,
    val lastSyncedAt: Long = 0L,
    val wrappedUnlockShown: Boolean = false
)

@Immutable
data class SyncStatus(
    val localRecordCount: Int = 0,
    val pendingQueueCount: Int = 0,
    val lastSyncedAt: Long = 0L,
    val conflictPolicy: String = "Last-write-wins per day snapshot"
)

enum class TimeHolderTargetMode(val label: String) {
    ALL_WASTED("All Wasted Apps"),
    CUSTOM_APPS("Selected Apps")
}

@Immutable
data class TimeHolderRule(
    val id: Long = 0L,
    val label: String,
    val startMinutes: Int,
    val endMinutes: Int,
    val daysMask: Int = 127,
    val targetMode: TimeHolderTargetMode = TimeHolderTargetMode.ALL_WASTED,
    val targetPackages: Set<String> = emptySet(),
    val enabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)
