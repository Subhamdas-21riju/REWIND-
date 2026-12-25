package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.util.DateUtil
import kotlin.math.max
import kotlin.math.roundToInt

@Immutable
data class WrappedSlide(
    val kicker: String,
    val headline: String,
    val copy: String,
    val gradientStartHex: Long,
    val gradientMidHex: Long,
    val gradientEndHex: Long,
    val accentHex: Long
)

object WrappedGenerator {

    fun generate(
        isAnnual: Boolean,
        stats: UsageAggregate,
        previousStats: UsageAggregate? = null,
        periodTitle: String? = null
    ): List<WrappedSlide> {
        val periodLabel = if (isAnnual) "Year" else "Month"
        val wastedDays = stats.wastedMinutes / 1440f
        val hours = max(1, (stats.wastedMinutes / 60f).roundToInt())
        val topWasted = stats.topWastedApp
        val topWastedName = topWasted?.app?.appName ?: "None"
        val topWastedMin = topWasted?.minutes ?: 0
        val topWastedShare = if (stats.wastedMinutes <= 0) 0
            else ((topWastedMin.toFloat() / stats.wastedMinutes) * 100f).roundToInt()

        val deltaCopy = previousStats?.takeIf { it.wastedMinutes > 0 }?.let { prev ->
            val diff = stats.wastedMinutes - prev.wastedMinutes
            val pct = ((kotlin.math.abs(diff).toFloat() / prev.wastedMinutes) * 100f).roundToInt()
            if (diff > 0) " Up $pct% compared to the prior ${periodLabel.lowercase()}."
            else if (diff < 0) " Down $pct% compared to the prior ${periodLabel.lowercase()}—nice pushback."
            else " Identical pace to the prior ${periodLabel.lowercase()}."
        } ?: ""

        val persona = when {
            topWastedName.contains("Instagram", true) -> "Infinite Reels Victim"
            topWastedName.contains("Netflix", true) -> "Netflix Employee of the Month"
            topWastedName.contains("YouTube", true) -> "Tutorial-to-Rabbit-Hole Explorer"
            topWastedName.contains("Reddit", true) -> "Comment Section Archaeologist"
            stats.wastedPercent > 55 -> "CEO of Procrastination"
            stats.wastedPercent < 25 -> "Focused Minimalist"
            else -> "Productivity Impostor"
        }

        val realityHeadline = if (stats.wastedMinutes >= 1440) {
            val dLabel = if (wastedDays >= 10f) "${wastedDays.roundToInt()}" else String.format("%.1f", wastedDays)
            "$dLabel Days"
        } else {
            "$hours Hour${if (hours == 1) "" else "s"}"
        }

        val trimReclaimDays = String.format("%.1f", (30f * 365f) / 1440f)
        val slide1Kicker = periodTitle?.takeIf { it.isNotBlank() }?.let { "Slide 1 · $it Wrapped" }
            ?: "Slide 1 · Your Digital $periodLabel"

        return listOf(
            WrappedSlide(
                kicker = slide1Kicker,
                headline = DurationFormatter.formatMinutes(stats.totalMinutes),
                copy = "Total screen time across ${stats.daysCount} days. ${DurationFormatter.formatMinutes(stats.wastedMinutes)} (${stats.wastedPercent}%) went to wasted apps, while ${DurationFormatter.formatMinutes(stats.productiveMinutes)} stayed productive.",
                gradientStartHex = 0xFF0D0D0D,
                gradientMidHex = 0xFF0B3B24,
                gradientEndHex = 0xFF1ED760,
                accentHex = 0xFF1ED760
            ),
            WrappedSlide(
                kicker = "Slide 2 · Time You Lost",
                headline = DurationFormatter.formatDaysHoursMinutes(stats.wastedMinutes),
                copy = "Pulled directly from apps you marked as distractions.$deltaCopy",
                gradientStartHex = 0xFF16050B,
                gradientMidHex = 0xFF8F124D,
                gradientEndHex = 0xFFFF2E93,
                accentHex = 0xFFFF8EC7
            ),
            WrappedSlide(
                kicker = "Slide 3 · Biggest Distraction",
                headline = topWastedName,
                copy = "Absorbed ${DurationFormatter.formatMinutes(topWastedMin)} of wasted time ($topWastedShare% of your lost hours).",
                gradientStartHex = 0xFF0E1647,
                gradientMidHex = 0xFF2D46B9,
                gradientEndHex = 0xFF509BF5,
                accentHex = 0xFFCDF564
            ),
            WrappedSlide(
                kicker = "Slide 4 · Your Worst Day",
                headline = DateUtil.formatShortDate(stats.worstDayKey),
                copy = "Peak wasted usage hit ${DurationFormatter.formatMinutes(stats.worstDayWastedMinutes)} in one day. Definitely promised yourself just five minutes.",
                gradientStartHex = 0xFF1C1008,
                gradientMidHex = 0xFFC94A12,
                gradientEndHex = 0xFFFF8C2B,
                accentHex = 0xFFFFE066
            ),
            WrappedSlide(
                kicker = "Slide 5 · Digital Personality",
                headline = persona,
                copy = "Assigned from ${stats.unlocks} unlocks and your top time sink: $topWastedName.",
                gradientStartHex = 0xFF1B0938,
                gradientMidHex = 0xFF6B1FB1,
                gradientEndHex = 0xFFFF4FD8,
                accentHex = 0xFF00F0FF
            ),
            WrappedSlide(
                kicker = "Slide 6 · Reality Check",
                headline = realityHeadline,
                copy = "Based on ~$hours wasted hours: roughly ~${max(1, hours / 6)} books read (6h each), ~$hours workouts (1h each), or ~${max(1, hours / 20)} project sprints.",
                gradientStartHex = 0xFF0A1F18,
                gradientMidHex = 0xFF156649,
                gradientEndHex = 0xFF1ED760,
                accentHex = 0xFFFACC15
            ),
            WrappedSlide(
                kicker = "Slide 7 · Final Verdict",
                headline = when {
                    stats.wastedPercent < 35 -> "Solid Control"
                    stats.wastedPercent < 55 -> "Watch Your Drift"
                    else -> "Time for a Reset"
                },
                copy = "Not all screen time was wasted—${DurationFormatter.formatMinutes(stats.productiveMinutes)} went to growth. Cut 30m/day of $topWastedName to reclaim ~$trimReclaimDays days next year.",
                gradientStartHex = 0xFF101216,
                gradientMidHex = 0xFF0D4B57,
                gradientEndHex = 0xFF1ED760,
                accentHex = 0xFF1ED760
            )
        )
    }
}
