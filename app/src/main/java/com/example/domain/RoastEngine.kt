package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.model.AppCategory
import com.example.data.model.RoastTone
import java.util.Locale

@Immutable
data class RoastAlert(
    val tier: Int, // 1 = Over, 2 = Harsh, 3 = Critical
    val badgeTitle: String,
    val appName: String,
    val message: String,
    val overMinutes: Int,
    val annualDaysProjected: String
)

object RoastEngine {

    /**
     * Strictly data-driven: returns null unless daily wasted limit or an individual
     * WASTED app limit is exceeded. Never shames PRODUCTIVE apps.
     */
    fun evaluate(
        todayAggregate: UsageAggregate,
        dailyWastedLimitMinutes: Int,
        tone: RoastTone,
        variantIndex: Int = 0
    ): RoastAlert? {
        if (tone == RoastTone.OFF) return null

        val overDaily = todayAggregate.wastedMinutes - dailyWastedLimitMinutes

        var worstApp: AppUsageEntry? = null
        var worstRatio = 0f
        todayAggregate.appEntries.forEach { entry ->
            if (entry.app.category == AppCategory.WASTED && entry.app.dailyLimitMinutes > 0) {
                if (entry.minutes > entry.app.dailyLimitMinutes) {
                    val ratio = entry.minutes.toFloat() / entry.app.dailyLimitMinutes.toFloat()
                    if (ratio > worstRatio) {
                        worstRatio = ratio
                        worstApp = entry
                    }
                }
            }
        }

        if (worstApp == null && overDaily <= 0) return null

        val dailyRatio = if (dailyWastedLimitMinutes > 0) {
            todayAggregate.wastedMinutes.toFloat() / dailyWastedLimitMinutes.toFloat()
        } else 1.1f

        val peakRatio = maxOf(worstRatio, dailyRatio)
        val tier = when {
            peakRatio > 1.8f -> 3
            peakRatio > 1.3f -> 2
            else -> 1
        }

        val targetName = worstApp?.app?.appName ?: "Wasted Apps"
        val usedMin = worstApp?.minutes ?: todayAggregate.wastedMinutes
        val overMin = worstApp?.let { it.minutes - it.app.dailyLimitMinutes } ?: overDaily
        val annualDays = String.format(Locale.US, "%.1f", (usedMin * 365f) / 1440f)
        val totalAnnualDays = String.format(Locale.US, "%.1f", (todayAggregate.wastedMinutes * 365f) / 1440f)
        val usedFormatted = DurationFormatter.formatMinutes(usedMin)
        val overFormatted = DurationFormatter.formatMinutes(overMin)
        val unlocks = todayAggregate.unlocks

        val message = if (tone == RoastTone.SOFT) {
            "You're $overFormatted past your $targetName limit. Good moment to pause and step back."
        } else {
            val lower = targetName.lowercase()
            val pool = when {
                lower.contains("instagram") -> listOf(
                    "Congratulations. Instagram knows more about your daily routine than you do.",
                    "$usedFormatted on Instagram today. Strangers filmed their lives; you donated yours watching.",
                    "Unlocked $unlocks times just to scroll reels. At today's pace, Instagram alone burns $annualDays days/year."
                )
                lower.contains("youtube") -> listOf(
                    "You opened YouTube for one quick clip. Somehow it became a full-time shift.",
                    "$usedFormatted watched today. Your Watch Later queue grew faster than your real output.",
                    "Auto-play is burning $annualDays days/year at today's rate. Name three useful things you still remember."
                )
                lower.contains("netflix") -> listOf(
                    "Your next episode is waiting. So is your actual life.",
                    "Fictional characters just got $usedFormatted of your prime energy today.",
                    "Skip Intro takes two seconds. Skipping the binge costs you $annualDays days/year at this pace."
                )
                lower.contains("reddit") -> listOf(
                    "$usedFormatted reading strangers argue online. Nobody awarded you a trophy.",
                    "You traded $usedFormatted of focus for hot takes you will forget before tomorrow.",
                    "At this rate you hand Reddit threads $annualDays days/year. Your real goals got zero minutes."
                )
                lower.contains("twitter") || lower.contains("x ") || lower == "x" -> listOf(
                    "Doomscrolling breaking news didn't fix anything—it just broke your focus.",
                    "$usedFormatted refreshing outrage loops you won't remember next week.",
                    "That timeline is charging you $annualDays days/year in rent for zero return."
                )
                lower.contains("tiktok") -> listOf(
                    "Your thumb just ran a marathon while your real plans stayed parked.",
                    "$usedFormatted of 15-second hits. Attention spans don't recover for free.",
                    "At today's pace, short videos swallow $annualDays full days of your year."
                )
                else -> listOf(
                    "You said five minutes. Your usage history strongly disagrees.",
                    "${DurationFormatter.formatMinutes(todayAggregate.wastedMinutes)} vanished into distracting apps today. Your productive apps deserved that window.",
                    "Critical wake-up call: at today's pace, you're torching $totalAnnualDays full days every year on zero-return apps."
                )
            }
            pool[(tier - 1 + variantIndex.coerceAtLeast(0)) % pool.size]
        }

        val badgeTitle = when {
            tone == RoastTone.SOFT -> "Gentle Reminder"
            tier == 3 -> "Tier 3 · Critical"
            tier == 2 -> "Tier 2 · Harsh"
            else -> "Tier 1 · Over"
        }

        return RoastAlert(
            tier = tier,
            badgeTitle = badgeTitle,
            appName = targetName,
            message = message,
            overMinutes = overMin.coerceAtLeast(0),
            annualDaysProjected = if (worstApp != null) annualDays else totalAnnualDays
        )
    }
}
