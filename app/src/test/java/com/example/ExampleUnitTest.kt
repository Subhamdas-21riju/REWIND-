package com.example

import com.example.data.model.AppCategory
import com.example.data.model.AppMeta
import com.example.data.model.TimeHolderRule
import com.example.data.model.TimeHolderTargetMode
import com.example.data.provider.AndroidUsageDataProvider
import com.example.data.provider.RawForegroundSession
import com.example.data.provider.UsageBackfillManager
import com.example.data.repository.LiveSessionTracker
import com.example.domain.DurationFormatter
import com.example.domain.TimeHolderDays
import com.example.domain.TimeHolderEvaluator
import com.example.domain.UsageSessionSplitter
import com.example.widget.RewindWidgetRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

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

    @Test
    fun timeHolderEvaluator_handlesMultipleWindowsAndOvernightWrapAround() {
        val wastedApp = AppMeta("com.instagram.android", "Instagram", AppCategory.WASTED, 30, false, 0L)
        val prodApp = AppMeta("com.github.android", "GitHub", AppCategory.PRODUCTIVE, 0, false, 0L)

        val morningRule = TimeHolderRule(
            id = 1,
            label = "Morning Focus",
            startMinutes = 9 * 60,
            endMinutes = 12 * 60,
            daysMask = TimeHolderDays.WEEKDAYS_MASK,
            targetMode = TimeHolderTargetMode.ALL_WASTED
        )
        val curfewRule = TimeHolderRule(
            id = 2,
            label = "Sleep Curfew",
            startMinutes = 23 * 60,
            endMinutes = 7 * 60,
            daysMask = TimeHolderDays.ALL_DAYS_MASK,
            targetMode = TimeHolderTargetMode.CUSTOM_APPS,
            targetPackages = setOf("com.instagram.android")
        )
        val rules = listOf(morningRule, curfewRule)

        // Monday (dayIndex = 1) at 10:30 AM -> matches Morning Focus on wastedApp, NOT prodApp
        val m1 = TimeHolderEvaluator.findActiveMatch(rules, wastedApp.packageName, wastedApp, "com.aistudio.rewind", 1, 10 * 60 + 30)
        assertNotNull(m1)
        assertEquals("Morning Focus", m1?.rule?.label)
        assertNull(TimeHolderEvaluator.findActiveMatch(rules, prodApp.packageName, prodApp, "com.aistudio.rewind", 1, 10 * 60 + 30))

        // Monday at 1:30 PM (outside both windows) -> null
        assertNull(TimeHolderEvaluator.findActiveMatch(rules, wastedApp.packageName, wastedApp, "com.aistudio.rewind", 1, 13 * 60 + 30))

        // Sunday at 2:00 AM -> overnight Sleep Curfew from Saturday night still active!
        val nightMatch = TimeHolderEvaluator.findActiveMatch(rules, wastedApp.packageName, wastedApp, "com.aistudio.rewind", 0, 2 * 60)
        assertNotNull(nightMatch)
        assertEquals("Sleep Curfew", nightMatch?.rule?.label)
        assertEquals("Unlocks at 7:00 AM", nightMatch?.unlocksAtFormatted)

        // Never block REWIND itself
        assertNull(TimeHolderEvaluator.findActiveMatch(rules, "com.aistudio.rewind", wastedApp, "com.aistudio.rewind", 1, 10 * 60 + 30))

        // Unseen app (appMeta == null) still matches ALL_WASTED via inferredCategory fallback
        val unseenWasted = TimeHolderEvaluator.findActiveMatch(
            rules = rules,
            packageName = "com.zhiliaoapp.musically",
            appMeta = null,
            selfPackageName = "com.aistudio.rewind",
            dayIndexSun0 = 1,
            minuteOfDay = 10 * 60 + 30,
            inferredCategory = AppCategory.WASTED
        )
        assertNotNull(unseenWasted)
        assertEquals("Morning Focus", unseenWasted?.rule?.label)

        // Unseen neutral app does NOT match ALL_WASTED
        assertNull(
            TimeHolderEvaluator.findActiveMatch(
                rules = rules,
                packageName = "com.android.calculator2",
                appMeta = null,
                selfPackageName = "com.aistudio.rewind",
                dayIndexSun0 = 1,
                minuteOfDay = 10 * 60 + 30,
                inferredCategory = AppCategory.NEUTRAL
            )
        )
    }

    @Test
    fun usageSessionSplitter_splitsMidnightSessionIntoExactDailyRecords() {
        val utc = TimeZone.getTimeZone("UTC")
        val cal = Calendar.getInstance(utc).apply {
            set(2026, Calendar.DECEMBER, 27, 23, 50, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        val end = start + 25 * 60_000L // 23:50 Dec 27 -> 00:15 Dec 28 (10m + 15m)

        val splits = UsageSessionSplitter.splitByMidnight(
            packageName = "com.instagram.android",
            appName = "Instagram",
            startTime = start,
            endTime = end,
            source = UsageSessionSplitter.SOURCE_ACCESSIBILITY,
            timeZone = utc
        )

        assertEquals(2, splits.size)
        assertEquals("2026-12-27", splits[0].dateKey)
        assertEquals(10 * 60_000L, splits[0].durationMs)
        assertEquals("2026-12-28", splits[1].dateKey)
        assertEquals(15 * 60_000L, splits[1].durationMs)
        assertEquals(25 * 60_000L, splits.sumOf { it.durationMs })
    }

    @Test
    fun usageBackfillManager_carvesOutAccessibilityIntervalsWithoutDoubleCounting() {
        val t0 = 1_766_900_000_000L
        val raw = listOf(
            RawForegroundSession(
                packageName = "com.youtube.android",
                appName = "YouTube",
                startTime = t0,
                endTime = t0 + 100_000L
            )
        )
        // Accessibility already tracked [t0 + 20s, t0 + 70s]
        val accessibility = listOf((t0 + 20_000L) to (t0 + 70_000L))

        val backfill = UsageBackfillManager.extractNonOverlappingSessions(raw, accessibility)
        assertEquals(2, backfill.size)
        assertEquals(20_000L, backfill[0].durationMs)
        assertEquals(30_000L, backfill[1].durationMs)
        assertTrue(backfill.all { it.source == UsageSessionSplitter.SOURCE_USAGE_STATS_BACKFILL })
    }

    @Test
    fun liveSessionTracker_exposesLiveElapsedAndTodayTotal() {
        val tracker = LiveSessionTracker()
        val t0 = 1_766_900_000_000L
        tracker.startSession(
            packageName = "com.instagram.android",
            appName = "Instagram",
            sessionStartTimeMs = t0,
            baseTodayDurationMs = 120_000L, // 2m earlier today
            dailyLimitMinutes = 30,
            isAccessibilityTracking = true
        )

        val active = tracker.activeSessionFlow.value
        assertTrue(active.isAccessibilityTracking)
        assertEquals("com.instagram.android", active.packageName)
        assertEquals(45L, active.currentSessionElapsedSeconds(t0 + 45_000L))
        assertEquals(165L, active.todayTotalSeconds(t0 + 45_000L))

        tracker.stopSession()
        val stopped = tracker.activeSessionFlow.value
        assertNull(stopped.packageName)
        assertTrue(stopped.isAccessibilityTracking)

        tracker.setAccessibilityTracking(false)
        assertFalse(tracker.activeSessionFlow.value.isAccessibilityTracking)
    }

    @Test
    fun transientFilter_keepsRealAppsAndIgnoresSystemOverlaysAndKeyboards() {
        val realApps = listOf(
            "com.instagram.android",
            "com.google.android.youtube",
            "com.android.chrome",
            "com.whatsapp",
            "com.zhiliaoapp.musically",
            "com.netflix.mediaclient"
        )
        realApps.forEach { pkg ->
            assertFalse(
                "Expected real app $pkg not to be filtered",
                UsageSessionSplitter.isTransientOverlayOrKeyboard(pkg, "MainActivity")
            )
        }

        val transient = listOf(
            "com.android.systemui" to "ShadeWindow",
            "com.samsung.android.honeyboard" to "SoftInputWindow",
            "com.google.android.inputmethod.latin" to "LatinIME",
            "com.android.permissioncontroller" to "GrantPermissionsActivity",
            "android" to "VolumeDialog"
        )
        transient.forEach { (pkg, cls) ->
            assertTrue(
                "Expected transient $pkg/$cls to be filtered",
                UsageSessionSplitter.isTransientOverlayOrKeyboard(pkg, cls)
            )
        }
    }

    @Test
    fun capsuleDiagnostics_tracksEngineDecisionsAndOverlayFailures() {
        com.example.service.CapsuleDiagnostics.setEngine(com.example.service.CapsuleDiagnosticSnapshot.ENGINE_ACCESSIBILITY)
        com.example.service.CapsuleDiagnostics.recordForegroundEvent("com.instagram.android", "Shown for Instagram")
        com.example.service.CapsuleDiagnostics.recordOverlayAttached("TYPE_ACCESSIBILITY_OVERLAY")

        var snap = com.example.service.CapsuleDiagnostics.state.value
        assertEquals(com.example.service.CapsuleDiagnosticSnapshot.ENGINE_ACCESSIBILITY, snap.activeEngine)
        assertEquals("com.instagram.android", snap.lastDetectedPackage)
        assertEquals("Shown for Instagram", snap.lastDecision)
        assertEquals(com.example.service.CapsuleDiagnosticSnapshot.STATUS_ATTACHED, snap.lastOverlayStatus)
        assertNull(snap.lastOverlayError)

        com.example.service.CapsuleDiagnostics.recordOverlayFailure("TYPE_APPLICATION_OVERLAY", SecurityException("denied"))
        snap = com.example.service.CapsuleDiagnostics.state.value
        assertEquals(com.example.service.CapsuleDiagnosticSnapshot.STATUS_FAILED, snap.lastOverlayStatus)
        assertTrue(snap.lastOverlayError?.contains("SecurityException") == true)

        com.example.service.CapsuleDiagnostics.clearError()
        assertNull(com.example.service.CapsuleDiagnostics.state.value.lastOverlayError)
    }
}
