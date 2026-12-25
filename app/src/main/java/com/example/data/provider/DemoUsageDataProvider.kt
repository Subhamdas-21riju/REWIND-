package com.example.data.provider

import com.example.data.model.AppCategory
import com.example.data.model.AppMeta
import com.example.data.model.DailyAppUsage
import com.example.data.model.DailySummary
import com.example.data.model.HourlyBucket
import com.example.util.DateUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class DemoUsageDataProvider : UsageDataProvider {

    override val sourceId: String = "DEMO"

    private data class SeedSpec(
        val meta: AppMeta,
        val baseMin: Int,
        val baseOpens: Int,
        val todayMin: Int,
        val todayOpens: Int
    )

    private val seedApps = listOf(
        SeedSpec(
            AppMeta("com.google.android.youtube", "YouTube", AppCategory.WASTED, 60, true, 0xFFDC2626, "youtube"),
            baseMin = 74, baseOpens = 11, todayMin = 98, todayOpens = 14
        ),
        SeedSpec(
            AppMeta("com.instagram.android", "Instagram", AppCategory.WASTED, 40, true, 0xFFD946EF, "instagram"),
            baseMin = 58, baseOpens = 19, todayMin = 74, todayOpens = 23
        ),
        SeedSpec(
            AppMeta("com.netflix.mediaclient", "Netflix", AppCategory.WASTED, 45, true, 0xFFB91C1C, "netflix"),
            baseMin = 36, baseOpens = 3, todayMin = 42, todayOpens = 4
        ),
        SeedSpec(
            AppMeta("com.twitter.android", "X / Twitter", AppCategory.WASTED, 25, false, 0xFF334155, "twitter"),
            baseMin = 24, baseOpens = 14, todayMin = 31, todayOpens = 16
        ),
        SeedSpec(
            AppMeta("com.reddit.frontpage", "Reddit", AppCategory.WASTED, 25, false, 0xFFEA580C, "reddit"),
            baseMin = 19, baseOpens = 8, todayMin = 22, todayOpens = 9
        ),
        SeedSpec(
            AppMeta("com.android.chrome", "Chrome", AppCategory.NEUTRAL, 0, false, 0xFF2563EB, "chrome"),
            baseMin = 42, baseOpens = 16, todayMin = 48, todayOpens = 18
        ),
        SeedSpec(
            AppMeta("com.google.android.googlequicksearchbox", "Google", AppCategory.NEUTRAL, 0, false, 0xFF0284C7, "google"),
            baseMin = 18, baseOpens = 12, todayMin = 21, todayOpens = 13
        ),
        SeedSpec(
            AppMeta("com.spotify.music", "Spotify", AppCategory.NEUTRAL, 0, false, 0xFF16A34A, "spotify"),
            baseMin = 34, baseOpens = 5, todayMin = 39, todayOpens = 6
        ),
        SeedSpec(
            AppMeta("com.whatsapp", "WhatsApp", AppCategory.NEUTRAL, 0, false, 0xFF059669, "whatsapp"),
            baseMin = 31, baseOpens = 24, todayMin = 34, todayOpens = 27
        ),
        SeedSpec(
            AppMeta("com.openai.chatgpt", "ChatGPT", AppCategory.PRODUCTIVE, 0, false, 0xFF0D9488, "chatgpt"),
            baseMin = 38, baseOpens = 9, todayMin = 54, todayOpens = 12
        ),
        SeedSpec(
            AppMeta("com.amazon.kindle", "Kindle", AppCategory.PRODUCTIVE, 0, false, 0xFFCA8A04, "kindle"),
            baseMin = 32, baseOpens = 3, todayMin = 41, todayOpens = 4
        ),
        SeedSpec(
            AppMeta("com.google.android.keep", "Google Keep", AppCategory.PRODUCTIVE, 0, false, 0xFFD97706, "keep"),
            baseMin = 14, baseOpens = 7, todayMin = 16, todayOpens = 8
        )
    )

    private class DeterministicRng(seed: Long) {
        private var state = seed
        fun nextFloat(): Float {
            state = (state * 1664525L + 1013904223L) and 0xFFFFFFFFL
            return state.toFloat() / 4294967296f
        }
    }

    override suspend fun fetchHistory(daysBack: Int, knownApps: Map<String, String>): UsageSnapshotPayload = withContext(Dispatchers.Default) {
        val days = daysBack.coerceAtLeast(365)
        val rng = DeterministicRng(20261222L)
        val dailyUsage = mutableListOf<DailyAppUsage>()
        val dailySummaries = mutableListOf<DailySummary>()
        val hourlyBuckets = mutableListOf<HourlyBucket>()

        val hourWeights = floatArrayOf(
            0.25f, 0.12f, 0.04f, 0.02f, 0.02f, 0.06f,
            0.25f, 0.55f, 0.85f, 1.05f, 0.95f, 1.10f,
            1.25f, 1.15f, 0.90f, 0.88f, 1.02f, 1.20f,
            1.45f, 1.55f, 1.65f, 1.50f, 1.20f, 0.72f
        )

        val dominantCycle = listOf(
            "com.instagram.android", "com.google.android.youtube", "com.openai.chatgpt",
            "com.android.chrome", "com.whatsapp", "com.amazon.kindle",
            "com.netflix.mediaclient", "com.twitter.android", "com.spotify.music",
            "com.reddit.frontpage"
        )

        for (i in days - 1 downTo 0) {
            val dateKey = DateUtil.dateKeyDaysAgo(i)
            val isWeekend = DateUtil.isWeekend(dateKey)
            val dayFactor = if (isWeekend) 1.24f else 0.94f
            val unlocks = if (i == 0) 79 else ((46f + rng.nextFloat() * 28f) * if (isWeekend) 1.15f else 1f).roundToInt()

            var dayTotalMin = 0
            seedApps.forEach { spec ->
                val jitter = 0.52f + rng.nextFloat() * 0.98f
                val minutes = if (i == 0) {
                    spec.todayMin
                } else {
                    var m = (spec.baseMin * dayFactor * jitter).roundToInt()
                    if (spec.meta.iconKey == "netflix" && isWeekend) m = (m * 1.45f).roundToInt()
                    if (spec.meta.iconKey == "kindle" && isWeekend) m = (m * 1.2f).roundToInt()
                    m.coerceAtLeast(0)
                }
                val opens = if (i == 0) spec.todayOpens else (spec.baseOpens * jitter).roundToInt().coerceAtLeast(0)
                dayTotalMin += minutes
                dailyUsage.add(
                    DailyAppUsage(
                        dateKey = dateKey,
                        packageName = spec.meta.packageName,
                        minutes = minutes,
                        openCount = opens
                    )
                )
            }

            dailySummaries.add(DailySummary(dateKey = dateKey, unlocks = unlocks, source = sourceId))

            val weekShift = (i / 7) % 4
            val peakCenterHour = when (weekShift) {
                0 -> 22
                1 -> 21
                2 -> 20
                else -> 23
            }
            val wSum = hourWeights.sum()
            for (h in 0..23) {
                val isSleepingHour = h in 2..5
                val sleepChance = if (isWeekend) 0.14f else 0.04f
                val activeMin = if (isSleepingHour && rng.nextFloat() > sleepChance) {
                    0
                } else {
                    val peakBoost = when {
                        h == peakCenterHour -> 1.62f
                        kotlin.math.abs(h - peakCenterHour) == 1 -> 1.28f
                        else -> 1f
                    }
                    val weekendMorningShift = if (isWeekend && h in 7..9) 0.65f else 1f
                    val hourJitter = 0.55f + rng.nextFloat() * 0.95f
                    val raw = ((hourWeights[h] / wSum) * dayTotalMin * peakBoost * weekendMorningShift * hourJitter).roundToInt()
                    raw.coerceIn(0, 59)
                }
                val dominant = when {
                    activeMin == 0 -> ""
                    h >= 21 -> if ((h + i) % 2 == 0) "com.netflix.mediaclient" else "com.instagram.android"
                    h in 9..12 -> if ((h + i) % 2 == 0) "com.openai.chatgpt" else "com.android.chrome"
                    else -> dominantCycle[(h + i) % dominantCycle.size]
                }
                hourlyBuckets.add(
                    HourlyBucket(
                        dateKey = dateKey,
                        hour = h,
                        activeMinutes = activeMin,
                        dominantPackage = dominant
                    )
                )
            }
        }

        UsageSnapshotPayload(
            source = sourceId,
            apps = seedApps.map { it.meta },
            dailyUsage = dailyUsage,
            dailySummaries = dailySummaries,
            hourlyBuckets = hourlyBuckets
        )
    }

    override fun getForegroundPackage(): String = "com.google.android.youtube"
}
