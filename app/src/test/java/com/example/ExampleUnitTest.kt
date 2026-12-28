package com.example

import com.example.data.provider.AndroidUsageDataProvider
import com.example.domain.DurationFormatter
import com.example.widget.RewindWidgetRenderer
import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun widgetCompactFormatting_formatsMinutesHoursAndDaysCorrectly() {
        assertEquals("0m", DurationFormatter.formatWidgetCompact(0))
        assertEquals("42m", DurationFormatter.formatWidgetCompact(42))
        assertEquals("4h 05m", DurationFormatter.formatWidgetCompact(245))
        assertEquals("1d 00h", DurationFormatter.formatWidgetCompact(1440))
        assertEquals("18d 06h", DurationFormatter.formatWidgetCompact(18 * 1440 + 6 * 60 + 25))
    }

    @Test
    fun widgetSharePercent_clampsAndHandlesZeroTotal() {
        assertEquals(0, RewindWidgetRenderer.computePercent(30, 0))
        assertEquals(44, RewindWidgetRenderer.computePercent(44, 100))
        assertEquals(100, RewindWidgetRenderer.computePercent(120, 100))
    }

    @Test
    fun allocateRoundedMinutes_preservesExactTotalWithoutDroppingSub30sSessions() {
        val alloc = AndroidUsageDataProvider.allocateRoundedMinutes(
            mapOf(
                "com.a" to 25_000L, // 25s
                "com.b" to 25_000L, // 25s
                "com.c" to 25_000L, // 25s
                "com.d" to 15_000L  // 15s -> total = 90s = 2m rounded
            )
        )
        assertEquals(2, alloc.values.sum())
    }
}

