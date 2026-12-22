package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateUtil {
    private val keyFormat: SimpleDateFormat
        get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private val shortDateFormat: SimpleDateFormat
        get() = SimpleDateFormat("MMM d", Locale.US)

    private val fullDateFormat: SimpleDateFormat
        get() = SimpleDateFormat("MMM d, yyyy", Locale.US)

    private val monthShortFormat: SimpleDateFormat
        get() = SimpleDateFormat("MMM", Locale.US)

    private val monthLongFormat: SimpleDateFormat
        get() = SimpleDateFormat("MMMM", Locale.US)

    private val timeStampFormat: SimpleDateFormat
        get() = SimpleDateFormat("MMM d, h:mm a", Locale.US)

    fun todayKey(): String = keyFormat.format(Date())

    fun dateKeyDaysAgo(daysAgo: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
        return keyFormat.format(cal.time)
    }

    fun startOfDayMillis(dateKey: String): Long {
        val parsed = runCatching { keyFormat.parse(dateKey) }.getOrNull() ?: Date()
        val cal = Calendar.getInstance()
        cal.time = parsed
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun endOfDayMillis(dateKey: String): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = startOfDayMillis(dateKey)
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        return cal.timeInMillis
    }

    fun formatShortDate(dateKey: String): String {
        val parsed = runCatching { keyFormat.parse(dateKey) }.getOrNull() ?: return dateKey
        return shortDateFormat.format(parsed)
    }

    fun formatFullDate(dateKey: String): String {
        val parsed = runCatching { keyFormat.parse(dateKey) }.getOrNull() ?: return dateKey
        return fullDateFormat.format(parsed)
    }

    fun dayOfMonth(dateKey: String): Int {
        val parsed = runCatching { keyFormat.parse(dateKey) }.getOrNull() ?: return 1
        val cal = Calendar.getInstance()
        cal.time = parsed
        return cal.get(Calendar.DAY_OF_MONTH)
    }

    fun monthShort(dateKey: String): String {
        val parsed = runCatching { keyFormat.parse(dateKey) }.getOrNull() ?: return ""
        return monthShortFormat.format(parsed)
    }

    fun currentMonthName(): String = monthLongFormat.format(Date())

    fun currentYear(): Int = Calendar.getInstance().get(Calendar.YEAR)

    fun currentHour(): Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

    fun formatHourLabel(hour: Int): String {
        val h = ((hour % 24) + 24) % 24
        return when (h) {
            0 -> "12a"
            12 -> "12p"
            in 1..11 -> "${h}a"
            else -> "${h - 12}p"
        }
    }

    fun formatTimestamp(millis: Long): String {
        if (millis <= 0L) return "Never"
        return timeStampFormat.format(Date(millis))
    }

    fun isWeekend(dateKey: String): Boolean {
        val parsed = runCatching { keyFormat.parse(dateKey) }.getOrNull() ?: return false
        val cal = Calendar.getInstance()
        cal.time = parsed
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        return dow == Calendar.SATURDAY || dow == Calendar.SUNDAY
    }

    fun formatKeyFromMillis(millis: Long): String = keyFormat.format(Date(millis))
}
