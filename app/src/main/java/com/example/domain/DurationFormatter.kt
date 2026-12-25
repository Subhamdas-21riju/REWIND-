package com.example.domain

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Global duration formatting rule:
 * Any duration >= 24 hours (1440 minutes / 86400 seconds) MUST automatically show days.
 */
object DurationFormatter {

    fun formatMinutes(rawMinutes: Number): String {
        val total = max(0, rawMinutes.toDouble().roundToInt())
        if (total >= 1440) {
            val d = total / 1440
            val rem = total % 1440
            val h = rem / 60
            val m = rem % 60
            return when {
                h == 0 && m == 0 -> "${d}d"
                h == 0 -> "${d}d ${pad2(m)}m"
                m == 0 -> "${d}d ${h}h"
                else -> "${d}d ${h}h ${pad2(m)}m"
            }
        }
        val h = total / 60
        val m = total % 60
        return if (h == 0) "${m}m" else "${h}h ${pad2(m)}m"
    }

    fun formatTimerSeconds(rawSeconds: Long): String {
        val total = max(0L, rawSeconds)
        val d = total / 86_400L
        val rem = total % 86_400L
        val h = rem / 3_600L
        val m = (rem % 3_600L) / 60L
        val s = rem % 60L
        return when {
            d > 0L -> "${d}d ${pad2(h.toInt())}:${pad2(m.toInt())}:${pad2(s.toInt())}"
            h > 0L -> "${pad2(h.toInt())}:${pad2(m.toInt())}:${pad2(s.toInt())}"
            else -> "${pad2(m.toInt())}:${pad2(s.toInt())}"
        }
    }

    fun formatSessionSeconds(rawSeconds: Long): String = formatTimerSeconds(rawSeconds)

    fun formatDaysHoursMinutes(rawMinutes: Number): String {
        val total = max(0, rawMinutes.toDouble().roundToInt())
        val d = total / 1440
        val h = (total % 1440) / 60
        val m = total % 60
        val dUnit = if (d == 1) "day" else "days"
        val hUnit = if (h == 1) "hr" else "hrs"
        return when {
            d > 0 -> "$d $dUnit ${pad2(h)} $hUnit ${pad2(m)} min"
            h > 0 -> "${pad2(h)} $hUnit ${pad2(m)} min"
            else -> "$m min"
        }
    }

    fun formatWidgetCompact(rawMinutes: Number): String {
        val total = max(0, rawMinutes.toDouble().roundToInt())
        if (total >= 1440) {
            val d = total / 1440
            val h = (total % 1440) / 60
            return "${d}d ${pad2(h)}h"
        }
        val h = total / 60
        val m = total % 60
        return if (h == 0) "${m}m" else "${h}h ${pad2(m)}m"
    }

    private fun pad2(v: Int): String = v.coerceAtLeast(0).toString().padStart(2, '0')
}
