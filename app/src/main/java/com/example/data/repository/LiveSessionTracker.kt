package com.example.data.repository

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Immutable
data class ActiveSessionSnapshot(
    val packageName: String? = null,
    val appName: String? = null,
    val sessionStartTimeMs: Long = 0L,
    val baseTodayDurationMs: Long = 0L,
    val dailyLimitMinutes: Int = 0,
    val isAccessibilityTracking: Boolean = false
) {
    fun currentSessionElapsedSeconds(nowMs: Long = System.currentTimeMillis()): Long {
        if (packageName == null || sessionStartTimeMs <= 0L) return 0L
        return ((nowMs - sessionStartTimeMs) / 1000L).coerceAtLeast(0L)
    }

    fun todayTotalSeconds(nowMs: Long = System.currentTimeMillis()): Long {
        if (packageName == null) return 0L
        val baseSec = (baseTodayDurationMs / 1000L).coerceAtLeast(0L)
        return baseSec + currentSessionElapsedSeconds(nowMs)
    }
}

/**
 * Process-wide reactive hub exposing the live foreground package and active session clock
 * from RewindAccessibilityService so UI screens and the floating WindowManager pill stay
 * synchronized in real time without polling UsageStatsManager every second.
 */
class LiveSessionTracker {

    private val _activeSessionFlow = MutableStateFlow(ActiveSessionSnapshot())
    val activeSessionFlow: StateFlow<ActiveSessionSnapshot> = _activeSessionFlow.asStateFlow()

    fun startSession(
        packageName: String,
        appName: String,
        sessionStartTimeMs: Long,
        baseTodayDurationMs: Long,
        dailyLimitMinutes: Int = 0,
        isAccessibilityTracking: Boolean = true
    ) {
        _activeSessionFlow.value = ActiveSessionSnapshot(
            packageName = packageName,
            appName = appName,
            sessionStartTimeMs = sessionStartTimeMs,
            baseTodayDurationMs = baseTodayDurationMs.coerceAtLeast(0L),
            dailyLimitMinutes = dailyLimitMinutes.coerceAtLeast(0),
            isAccessibilityTracking = isAccessibilityTracking
        )
    }

    fun updateBaseDuration(
        packageName: String,
        baseTodayDurationMs: Long,
        dailyLimitMinutes: Int? = null
    ) {
        _activeSessionFlow.update { current ->
            if (current.packageName != packageName) current
            else current.copy(
                baseTodayDurationMs = baseTodayDurationMs.coerceAtLeast(0L),
                dailyLimitMinutes = dailyLimitMinutes ?: current.dailyLimitMinutes
            )
        }
    }

    fun setAccessibilityTracking(connected: Boolean) {
        _activeSessionFlow.update { current ->
            if (!connected && current.isAccessibilityTracking) {
                ActiveSessionSnapshot(isAccessibilityTracking = false)
            } else {
                current.copy(isAccessibilityTracking = connected)
            }
        }
    }

    fun stopSession(keepAccessibilityFlag: Boolean = true) {
        _activeSessionFlow.update { current ->
            ActiveSessionSnapshot(
                isAccessibilityTracking = if (keepAccessibilityFlag) current.isAccessibilityTracking else false
            )
        }
    }
}
