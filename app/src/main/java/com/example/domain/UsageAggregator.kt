package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.model.AppCategory
import com.example.data.model.AppMeta
import com.example.data.model.CapsuleHealth
import com.example.data.model.DailyAppUsage
import com.example.data.model.DailySummary
import com.example.data.model.DateRangePreset
import com.example.util.DateUtil

@Immutable
data class AppUsageEntry(
    val app: AppMeta,
    val minutes: Int,
    val opens: Int
)

@Immutable
data class DayAggregate(
    val dateKey: String,
    val totalMinutes: Int,
    val productiveMinutes: Int,
    val neutralMinutes: Int,
    val wastedMinutes: Int,
    val unlocks: Int
)

@Immutable
data class MonthlyTrendPoint(
    val yearMonth: String,
    val label: String,
    val totalMinutes: Int,
    val productiveMinutes: Int,
    val wastedMinutes: Int
)

@Immutable
data class UsageAggregate(
    val daysCount: Int,
    val totalMinutes: Int,
    val productiveMinutes: Int,
    val neutralMinutes: Int,
    val wastedMinutes: Int,
    val unlocks: Int,
    val avgDailyTotal: Float,
    val avgDailyWasted: Float,
    val worstDayKey: String,
    val worstDayWastedMinutes: Int,
    val topApp: AppUsageEntry?,
    val topWastedApp: AppUsageEntry?,
    val appEntries: List<AppUsageEntry>,
    val dailySeries: List<DayAggregate>
) {
    val wastedPercent: Int
        get() = if (totalMinutes <= 0) 0 else ((wastedMinutes.toFloat() / totalMinutes) * 100f).toInt()
    val productivePercent: Int
        get() = if (totalMinutes <= 0) 0 else ((productiveMinutes.toFloat() / totalMinutes) * 100f).toInt()
    val neutralPercent: Int
        get() = if (totalMinutes <= 0) 0 else ((neutralMinutes.toFloat() / totalMinutes) * 100f).toInt()
}

@Immutable
data class RegretSummary(
    val todayWasted: Int,
    val weekWasted: Int,
    val previousWeekWasted: Int,
    val weekOverWeekDeltaPercent: Int?,
    val monthWasted: Int,
    val yearWasted: Int,
    val lifetimeWasted: Int,
    val lifetimeDaysTracked: Int,
    val avgDailyWasted: Float,
    val avgWeeklyWasted: Float,
    val mostWastefulAppName: String,
    val mostWastefulDayKey: String,
    val mostWastefulDayMinutes: Int,
    val wastedSharePercent: Int
)

object UsageAggregator {

    fun filterKeys(
        allSortedKeys: List<String>,
        preset: DateRangePreset,
        customStart: String? = null,
        customEnd: String? = null
    ): List<String> {
        if (allSortedKeys.isEmpty()) return emptyList()
        return when (preset) {
            DateRangePreset.TODAY -> listOf(allSortedKeys.last())
            DateRangePreset.WEEK -> allSortedKeys.takeLast(7)
            DateRangePreset.MONTH -> allSortedKeys.takeLast(30)
            DateRangePreset.QUARTER -> allSortedKeys.takeLast(90)
            DateRangePreset.YEAR -> allSortedKeys.takeLast(365)
            DateRangePreset.ALL -> allSortedKeys
            DateRangePreset.CUSTOM -> {
                if (customStart.isNullOrBlank() || customEnd.isNullOrBlank()) {
                    allSortedKeys.takeLast(7)
                } else {
                    val s = minOf(customStart, customEnd)
                    val e = maxOf(customStart, customEnd)
                    allSortedKeys.filter { it in s..e }.ifEmpty { listOf(allSortedKeys.last()) }
                }
            }
        }
    }

    fun aggregate(
        apps: List<AppMeta>,
        usageRows: List<DailyAppUsage>,
        summaries: List<DailySummary>,
        dateKeys: List<String>
    ): UsageAggregate {
        val appMap = apps.associateBy { it.packageName }
        val unlocksMap = summaries.associate { it.dateKey to it.unlocks }
        val keySet = dateKeys.toHashSet()
        val usageByDate = usageRows.filter { it.dateKey in keySet }.groupBy { it.dateKey }
        return aggregatePreGrouped(apps, appMap, unlocksMap, usageByDate, dateKeys)
    }

    fun aggregatePreGrouped(
        apps: List<AppMeta>,
        appMap: Map<String, AppMeta>,
        unlocksMap: Map<String, Int>,
        usageByDate: Map<String, List<DailyAppUsage>>,
        dateKeys: List<String>
    ): UsageAggregate {
        val appMinutes = HashMap<String, Int>(apps.size * 2)
        val appOpens = HashMap<String, Int>(apps.size * 2)

        var totalMin = 0
        var prodMin = 0
        var neutralMin = 0
        var wastedMin = 0
        var totalUnlocks = 0
        var worstDayKey = dateKeys.lastOrNull() ?: DateUtil.todayKey()
        var worstDayWasted = 0
        val dailyList = ArrayList<DayAggregate>(dateKeys.size)

        dateKeys.forEach { dk ->
            val rows = usageByDate[dk].orEmpty()
            var dTotal = 0
            var dProd = 0
            var dNeut = 0
            var dWast = 0
            rows.forEach { r ->
                val meta = appMap[r.packageName] ?: return@forEach
                val min = r.minutes.coerceAtLeast(0)
                appMinutes[r.packageName] = (appMinutes[r.packageName] ?: 0) + min
                appOpens[r.packageName] = (appOpens[r.packageName] ?: 0) + r.openCount.coerceAtLeast(0)
                dTotal += min
                when (meta.category) {
                    AppCategory.PRODUCTIVE -> dProd += min
                    AppCategory.NEUTRAL -> dNeut += min
                    AppCategory.WASTED -> dWast += min
                }
            }
            val u = unlocksMap[dk] ?: 0
            totalMin += dTotal
            prodMin += dProd
            neutralMin += dNeut
            wastedMin += dWast
            totalUnlocks += u
            if (dWast >= worstDayWasted) {
                worstDayWasted = dWast
                worstDayKey = dk
            }
            dailyList.add(DayAggregate(dk, dTotal, dProd, dNeut, dWast, u))
        }

        val entries = apps.map {
            AppUsageEntry(
                app = it,
                minutes = appMinutes[it.packageName] ?: 0,
                opens = appOpens[it.packageName] ?: 0
            )
        }.sortedByDescending { it.minutes }

        val daysCount = dateKeys.size.coerceAtLeast(1)
        return UsageAggregate(
            daysCount = daysCount,
            totalMinutes = totalMin,
            productiveMinutes = prodMin,
            neutralMinutes = neutralMin,
            wastedMinutes = wastedMin,
            unlocks = totalUnlocks,
            avgDailyTotal = totalMin.toFloat() / daysCount,
            avgDailyWasted = wastedMin.toFloat() / daysCount,
            worstDayKey = worstDayKey,
            worstDayWastedMinutes = worstDayWasted,
            topApp = entries.firstOrNull(),
            topWastedApp = entries.firstOrNull { it.app.category == AppCategory.WASTED && it.minutes > 0 },
            appEntries = entries,
            dailySeries = dailyList
        )
    }

    fun monthlyTrend(
        apps: List<AppMeta>,
        usageRows: List<DailyAppUsage>,
        monthsBack: Int = 12
    ): List<MonthlyTrendPoint> {
        val appMap = apps.associateBy { it.packageName }
        val buckets = sortedMapOf<String, Triple<Int, Int, Int>>() // ym -> (total, prod, wasted)
        usageRows.forEach { r ->
            val meta = appMap[r.packageName] ?: return@forEach
            if (r.dateKey.length < 7) return@forEach
            val ym = r.dateKey.substring(0, 7)
            val prev = buckets[ym] ?: Triple(0, 0, 0)
            val min = r.minutes.coerceAtLeast(0)
            buckets[ym] = Triple(
                prev.first + min,
                prev.second + if (meta.category == AppCategory.PRODUCTIVE) min else 0,
                prev.third + if (meta.category == AppCategory.WASTED) min else 0
            )
        }
        return buckets.entries.toList().takeLast(monthsBack).map { (ym, t) ->
            MonthlyTrendPoint(
                yearMonth = ym,
                label = DateUtil.monthShort("$ym-01"),
                totalMinutes = t.first,
                productiveMinutes = t.second,
                wastedMinutes = t.third
            )
        }
    }

    fun buildRegretSummaryFromAggregates(
        today: UsageAggregate,
        week: UsageAggregate,
        previousWeek: UsageAggregate?,
        month: UsageAggregate,
        year: UsageAggregate,
        all: UsageAggregate,
        totalDaysTracked: Int
    ): RegretSummary {
        val prevWasted = previousWeek?.wastedMinutes ?: 0
        val wowDelta = if (previousWeek != null && prevWasted > 0 && totalDaysTracked >= 8) {
            kotlin.math.round(((week.wastedMinutes - prevWasted).toFloat() / prevWasted.toFloat()) * 100f).toInt()
        } else {
            null
        }
        return RegretSummary(
            todayWasted = today.wastedMinutes,
            weekWasted = week.wastedMinutes,
            previousWeekWasted = prevWasted,
            weekOverWeekDeltaPercent = wowDelta,
            monthWasted = month.wastedMinutes,
            yearWasted = year.wastedMinutes,
            lifetimeWasted = all.wastedMinutes,
            lifetimeDaysTracked = totalDaysTracked.coerceAtLeast(1),
            avgDailyWasted = year.avgDailyWasted,
            avgWeeklyWasted = year.avgDailyWasted * 7f,
            mostWastefulAppName = year.topWastedApp?.app?.appName ?: "None",
            mostWastefulDayKey = year.worstDayKey,
            mostWastefulDayMinutes = year.worstDayWastedMinutes,
            wastedSharePercent = year.wastedPercent
        )
    }

    fun buildRegretSummary(
        apps: List<AppMeta>,
        usageRows: List<DailyAppUsage>,
        summaries: List<DailySummary>,
        sortedKeys: List<String>
    ): RegretSummary {
        val today = aggregate(apps, usageRows, summaries, filterKeys(sortedKeys, DateRangePreset.TODAY))
        val week = aggregate(apps, usageRows, summaries, filterKeys(sortedKeys, DateRangePreset.WEEK))
        val prevWeekKeys = if (sortedKeys.size > 7) sortedKeys.dropLast(7).takeLast(7) else emptyList()
        val prevWeek = if (prevWeekKeys.isNotEmpty()) aggregate(apps, usageRows, summaries, prevWeekKeys) else null
        val month = aggregate(apps, usageRows, summaries, filterKeys(sortedKeys, DateRangePreset.MONTH))
        val year = aggregate(apps, usageRows, summaries, filterKeys(sortedKeys, DateRangePreset.YEAR))
        val all = aggregate(apps, usageRows, summaries, filterKeys(sortedKeys, DateRangePreset.ALL))
        return buildRegretSummaryFromAggregates(today, week, prevWeek, month, year, all, sortedKeys.size)
    }

    fun capsuleHealth(usedMinutes: Float, limitMinutes: Int): Pair<CapsuleHealth, String> {
        if (limitMinutes <= 0) return CapsuleHealth.TRACKING to "Tracking"
        val ratio = usedMinutes / limitMinutes.toFloat()
        return when {
            ratio < 0.60f -> CapsuleHealth.SAFE to "Safe"
            ratio < 0.85f -> CapsuleHealth.APPROACHING to "Approaching"
            ratio <= 1.00f -> CapsuleHealth.NEAR_LIMIT to "Near limit"
            else -> CapsuleHealth.EXCEEDED to "Exceeded"
        }
    }
}
