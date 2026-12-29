package com.example.domain

import com.example.data.local.UsageSessionEntity
import com.example.data.model.HourlyBucket
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure utilities for midnight-splitting usage sessions, subtracting already-tracked
 * Accessibility intervals during UsageEvents backfill, and aggregating hourly activity.
 */
object UsageSessionSplitter {

    const val SOURCE_ACCESSIBILITY = "ACCESSIBILITY"
    const val SOURCE_USAGE_STATS_BACKFILL = "USAGE_STATS_BACKFILL"

    /**
     * Splits a single foreground session [startTime, endTime] across local midnight (00:00) boundaries
     * so every resulting UsageSessionEntity maps cleanly to a single local yyyy-MM-dd dateKey.
     */
    fun splitByMidnight(
        packageName: String,
        appName: String,
        startTime: Long,
        endTime: Long,
        source: String,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<UsageSessionEntity> {
        if (packageName.isBlank() || endTime <= startTime) return emptyList()

        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            this.timeZone = timeZone
        }
        val cal = Calendar.getInstance(timeZone)
        val result = mutableListOf<UsageSessionEntity>()

        var cursor = startTime
        var guard = 0
        while (cursor < endTime && guard < 400) {
            guard++
            cal.timeInMillis = cursor
            val dateKey = keyFmt.format(Date(cursor))

            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.add(Calendar.DAY_OF_YEAR, 1)
            val nextMidnight = cal.timeInMillis

            val sliceEnd = minOf(endTime, nextMidnight)
            val durationMs = (sliceEnd - cursor).coerceAtLeast(0L)
            if (durationMs > 0L) {
                result.add(
                    UsageSessionEntity(
                        packageName = packageName,
                        appName = appName.ifBlank { packageName },
                        startTime = cursor,
                        endTime = sliceEnd,
                        durationMs = durationMs,
                        dateKey = dateKey,
                        source = source
                    )
                )
            }
            cursor = sliceEnd
        }
        return result
    }

    /**
     * Subtracts any blocking intervals (e.g. already-recorded ACCESSIBILITY sessions) from
     * [candidateStart, candidateEnd] so backfill sessions never double-count tracked time.
     */
    fun subtractOverlaps(
        candidateStart: Long,
        candidateEnd: Long,
        blockingIntervals: List<Pair<Long, Long>>
    ): List<Pair<Long, Long>> {
        if (candidateEnd <= candidateStart) return emptyList()
        if (blockingIntervals.isEmpty()) return listOf(candidateStart to candidateEnd)

        val clipped = blockingIntervals
            .asSequence()
            .filter { (s, e) -> e > candidateStart && s < candidateEnd }
            .map { (s, e) -> maxOf(candidateStart, s) to minOf(candidateEnd, e) }
            .sortedBy { it.first }
            .toList()

        if (clipped.isEmpty()) return listOf(candidateStart to candidateEnd)

        val merged = mutableListOf<Pair<Long, Long>>()
        for (interval in clipped) {
            val prev = merged.lastOrNull()
            if (prev == null || interval.first > prev.second) {
                merged.add(interval)
            } else {
                merged[merged.lastIndex] = prev.first to maxOf(prev.second, interval.second)
            }
        }

        val out = mutableListOf<Pair<Long, Long>>()
        var cursor = candidateStart
        for ((bStart, bEnd) in merged) {
            if (bStart > cursor) {
                out.add(cursor to bStart)
            }
            if (bEnd > cursor) {
                cursor = bEnd
            }
        }
        if (cursor < candidateEnd) {
            out.add(cursor to candidateEnd)
        }
        return out
    }

    /**
     * Computes 24 hourly buckets (0..23) per dateKey from exact UsageSessionEntity intervals.
     */
    fun buildHourlyBucketsByDate(
        sessions: List<UsageSessionEntity>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Map<String, List<HourlyBucket>> {
        if (sessions.isEmpty()) return emptyMap()
        val cal = Calendar.getInstance(timeZone)
        val byDateHourPkg = HashMap<String, Array<MutableMap<String, Long>>>()

        sessions.forEach { session ->
            val hourArr = byDateHourPkg.getOrPut(session.dateKey) { Array(24) { mutableMapOf() } }
            var cursor = session.startTime
            val targetEnd = session.endTime
            var guard = 0
            while (cursor < targetEnd && guard < 28) {
                guard++
                cal.timeInMillis = cursor
                val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
                cal.set(Calendar.MINUTE, 59)
                cal.set(Calendar.SECOND, 59)
                cal.set(Calendar.MILLISECOND, 999)
                val sliceEnd = minOf(targetEnd, cal.timeInMillis + 1L)
                val sliceMs = (sliceEnd - cursor).coerceAtLeast(0L)
                if (sliceMs > 0L) {
                    hourArr[hour][session.packageName] =
                        (hourArr[hour][session.packageName] ?: 0L) + sliceMs
                }
                cursor = sliceEnd
            }
        }

        val result = LinkedHashMap<String, List<HourlyBucket>>(byDateHourPkg.size)
        byDateHourPkg.forEach { (dateKey, hourArr) ->
            result[dateKey] = List(24) { h ->
                val map = hourArr[h]
                val totalMs = map.values.sum()
                val activeMin = ((totalMs + 30_000L) / 60_000L).toInt().coerceIn(0, 60)
                val dominantPkg = map.maxByOrNull { it.value }?.key ?: ""
                HourlyBucket(
                    dateKey = dateKey,
                    hour = h,
                    activeMinutes = activeMin,
                    dominantPackage = dominantPkg
                )
            }
        }
        return result
    }

    /**
     * Filters transient OS overlays, system dialogs, permission prompts, and soft keyboards
     * that appear over an active app without ending that app's real foreground session.
     */
    fun isTransientOverlayOrKeyboard(
        packageName: String,
        className: String? = null,
        extraImePackages: Set<String> = emptySet()
    ): Boolean {
        if (packageName in extraImePackages) return true
        if (packageName == "android" ||
            packageName == "com.android.systemui" ||
            packageName == "com.android.permissioncontroller" ||
            packageName == "com.google.android.permissioncontroller" ||
            packageName == "com.android.intentresolver" ||
            packageName == "com.samsung.android.app.sharesheet" ||
            packageName == "com.samsung.android.app.cocktailbarservice" ||
            packageName == "com.samsung.android.app.smartcapture" ||
            packageName == "com.samsung.android.game.gametools" ||
            packageName == "com.google.android.gms"
        ) return true

        val lowerPkg = packageName.lowercase(Locale.US)
        val lowerCls = className?.lowercase(Locale.US).orEmpty()
        return lowerPkg.contains("inputmethod") ||
            lowerPkg.contains("honeyboard") ||
            lowerPkg.contains("gboard") ||
            lowerPkg.contains("swiftkey") ||
            lowerPkg.contains("biometrics") ||
            lowerCls.contains("inputmethod") ||
            lowerCls.contains("volume") ||
            lowerCls.contains("toast")
    }
}
