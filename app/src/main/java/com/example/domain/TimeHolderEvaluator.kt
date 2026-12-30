package com.example.domain

import com.example.data.model.AppCategory
import com.example.data.model.AppMeta
import com.example.data.model.TimeHolderRule
import com.example.data.model.TimeHolderTargetMode
import java.util.Calendar
import java.util.Locale

data class ActiveTimeHolderMatch(
    val rule: TimeHolderRule,
    val windowFormatted: String,
    val unlocksAtFormatted: String,
    val isOvernight: Boolean
)

object TimeHolderDays {
    const val ALL_DAYS_MASK = 0b1111111 // 127 (Sun=1, Mon=2, ..., Sat=64)
    const val WEEKDAYS_MASK = 0b0111110 // Mon..Fri
    const val WEEKENDS_MASK = 0b1000001 // Sun + Sat

    val shortLabels = listOf("S", "M", "T", "W", "T", "F", "S")
    val dayNames = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

    fun isDayEnabled(daysMask: Int, dayIndexSun0: Int): Boolean {
        if (dayIndexSun0 !in 0..6) return false
        return (daysMask and (1 shl dayIndexSun0)) != 0
    }

    fun toggleDay(daysMask: Int, dayIndexSun0: Int): Int {
        if (dayIndexSun0 !in 0..6) return daysMask
        val toggled = daysMask xor (1 shl dayIndexSun0)
        // Always keep at least 1 day selected so a schedule isn't silently dead
        return if (toggled == 0) daysMask else toggled
    }

    fun formatDays(daysMask: Int): String {
        val normalized = daysMask and ALL_DAYS_MASK
        return when (normalized) {
            0 -> "No days"
            ALL_DAYS_MASK -> "Every day"
            WEEKDAYS_MASK -> "Weekdays"
            WEEKENDS_MASK -> "Weekends"
            else -> (0..6)
                .filter { isDayEnabled(normalized, it) }
                .joinToString(", ") { dayNames[it] }
        }
    }
}

object TimeHolderEvaluator {

    fun isRuleActiveAt(rule: TimeHolderRule, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val dayIndex = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return isRuleActiveAt(rule, dayIndex, minuteOfDay)
    }

    fun isRuleActiveAt(rule: TimeHolderRule, dayIndexSun0: Int, minuteOfDay: Int): Boolean {
        if (!rule.enabled || rule.daysMask == 0) return false
        val start = rule.startMinutes.coerceIn(0, 1439)
        val end = rule.endMinutes.coerceIn(0, 1439)
        val nowMin = minuteOfDay.coerceIn(0, 1439)

        return when {
            start == end -> TimeHolderDays.isDayEnabled(rule.daysMask, dayIndexSun0)
            start < end -> {
                TimeHolderDays.isDayEnabled(rule.daysMask, dayIndexSun0) &&
                    nowMin in start until end
            }
            else -> {
                // Overnight window (e.g., 23:00 -> 07:00)
                val yesterdayIndex = (dayIndexSun0 + 6) % 7
                val activeFromToday = TimeHolderDays.isDayEnabled(rule.daysMask, dayIndexSun0) && nowMin >= start
                val activeFromYesterday = TimeHolderDays.isDayEnabled(rule.daysMask, yesterdayIndex) && nowMin < end
                activeFromToday || activeFromYesterday
            }
        }
    }

    fun ruleTargetsPackage(
        rule: TimeHolderRule,
        packageName: String,
        appMeta: AppMeta?,
        inferredCategory: AppCategory? = null
    ): Boolean {
        return when (rule.targetMode) {
            TimeHolderTargetMode.ALL_WASTED -> (appMeta?.category ?: inferredCategory) == AppCategory.WASTED
            TimeHolderTargetMode.CUSTOM_APPS -> packageName in rule.targetPackages
        }
    }

    fun findActiveMatch(
        rules: List<TimeHolderRule>,
        packageName: String?,
        appMeta: AppMeta?,
        selfPackageName: String,
        nowMillis: Long = System.currentTimeMillis(),
        inferredCategory: AppCategory? = null
    ): ActiveTimeHolderMatch? {
        if (packageName.isNullOrBlank() || packageName == selfPackageName) return null
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val dayIndex = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return findActiveMatch(rules, packageName, appMeta, selfPackageName, dayIndex, minuteOfDay, inferredCategory)
    }

    fun findActiveMatch(
        rules: List<TimeHolderRule>,
        packageName: String?,
        appMeta: AppMeta?,
        selfPackageName: String,
        dayIndexSun0: Int,
        minuteOfDay: Int,
        inferredCategory: AppCategory? = null
    ): ActiveTimeHolderMatch? {
        if (packageName.isNullOrBlank() || packageName == selfPackageName) return null
        val matching = rules.firstOrNull { rule ->
            ruleTargetsPackage(rule, packageName, appMeta, inferredCategory) &&
                isRuleActiveAt(rule, dayIndexSun0, minuteOfDay)
        } ?: return null

        val isOvernight = matching.endMinutes < matching.startMinutes
        return ActiveTimeHolderMatch(
            rule = matching,
            windowFormatted = formatWindow(matching.startMinutes, matching.endMinutes),
            unlocksAtFormatted = if (matching.startMinutes == matching.endMinutes) {
                "24-hour hold active"
            } else {
                "Unlocks at ${formatTimeMinutes(matching.endMinutes)}"
            },
            isOvernight = isOvernight
        )
    }

    fun targetAppCount(rule: TimeHolderRule, apps: List<AppMeta>): Int {
        return when (rule.targetMode) {
            TimeHolderTargetMode.ALL_WASTED -> apps.count { it.category == AppCategory.WASTED }
            TimeHolderTargetMode.CUSTOM_APPS -> rule.targetPackages.size
        }
    }

    fun formatTimeMinutes(minuteOfDay: Int): String {
        val m = minuteOfDay.coerceIn(0, 1439)
        val h24 = m / 60
        val min = m % 60
        val period = if (h24 < 12) "AM" else "PM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return String.format(Locale.US, "%d:%02d %s", h12, min, period)
    }

    fun formatWindow(startMinutes: Int, endMinutes: Int): String {
        return if (startMinutes == endMinutes) {
            "All day (24h)"
        } else {
            "${formatTimeMinutes(startMinutes)} – ${formatTimeMinutes(endMinutes)}"
        }
    }
}
