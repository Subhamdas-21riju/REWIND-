package com.example.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class CapsuleDiagnosticSnapshot(
    val activeEngine: String = ENGINE_NONE,
    val lastDetectedPackage: String = "",
    val lastEventTimeMs: Long = 0L,
    val lastDecision: String = "Idle — open an enabled app to trigger",
    val lastOverlayStatus: String = STATUS_IDLE,
    val lastOverlayType: String = "",
    val lastOverlayError: String? = null
) {
    companion object {
        const val ENGINE_NONE = "NONE"
        const val ENGINE_ACCESSIBILITY = "ACCESSIBILITY"
        const val ENGINE_FALLBACK = "FALLBACK"

        const val STATUS_IDLE = "IDLE"
        const val STATUS_ATTACHED = "ATTACHED"
        const val STATUS_TEST = "TEST_VISIBLE"
        const val STATUS_FAILED = "FAILED"
    }
}

data class TestPillResult(
    val success: Boolean,
    val windowType: String,
    val message: String
)

/**
 * Shared real-time telemetry and standalone 5-second overlay test runner for the Pop Timer Pill.
 * Exposes exact WindowManager errors and foreground decisions so on-device issues are never silent.
 */
object CapsuleDiagnostics {

    private val _state = MutableStateFlow(CapsuleDiagnosticSnapshot())
    val state: StateFlow<CapsuleDiagnosticSnapshot> = _state.asStateFlow()

    private val mainHandler: Handler by lazy { Handler(Looper.getMainLooper()) }
    private var activeTestView: View? = null
    private var activeTestWm: WindowManager? = null
    private var activeTestTick: Runnable? = null

    fun setEngine(engine: String) {
        _state.update { current ->
            if (current.activeEngine == engine) current
            else current.copy(activeEngine = engine)
        }
    }

    fun recordForegroundEvent(pkg: String?, decision: String) {
        val now = System.currentTimeMillis()
        _state.update {
            it.copy(
                lastDetectedPackage = pkg.orEmpty(),
                lastEventTimeMs = now,
                lastDecision = decision
            )
        }
    }

    fun recordOverlayAttached(windowTypeName: String, isTest: Boolean = false) {
        _state.update {
            it.copy(
                lastOverlayStatus = if (isTest) {
                    CapsuleDiagnosticSnapshot.STATUS_TEST
                } else {
                    CapsuleDiagnosticSnapshot.STATUS_ATTACHED
                },
                lastOverlayType = windowTypeName,
                lastOverlayError = null
            )
        }
    }

    fun recordOverlayDetached(reason: String? = null) {
        _state.update {
            it.copy(
                lastOverlayStatus = CapsuleDiagnosticSnapshot.STATUS_IDLE,
                lastDecision = reason ?: it.lastDecision
            )
        }
    }

    fun recordOverlayFailure(windowTypeName: String, error: Throwable?) {
        val detail = if (error != null) {
            "${error.javaClass.simpleName}: ${error.message ?: "no detail"}"
        } else {
            "WindowManager rejected overlay attachment"
        }
        _state.update {
            it.copy(
                lastOverlayStatus = CapsuleDiagnosticSnapshot.STATUS_FAILED,
                lastOverlayType = windowTypeName,
                lastOverlayError = detail,
                lastDecision = "Overlay failed ($windowTypeName)"
            )
        }
    }

    fun clearError() {
        _state.update { it.copy(lastOverlayError = null) }
    }

    fun describeWindowType(type: Int): String = when (type) {
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY -> "TYPE_ACCESSIBILITY_OVERLAY"
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY -> "TYPE_APPLICATION_OVERLAY"
        else -> "TYPE_$type"
    }

    /**
     * Shows a real native overlay pill for [durationSeconds] so the user can immediately verify
     * rendering on their phone. Prefers Accessibility overlay when connected, otherwise uses
     * SYSTEM_ALERT_WINDOW directly via WindowManager.
     */
    fun showTestPill(context: Context, durationSeconds: Int = 5): TestPillResult {
        val appCtx = context.applicationContext
        val a11yService = RewindAccessibilityService.activeInstance()
        if (a11yService != null) {
            val res = a11yService.showTestPill(durationSeconds)
            if (res.success) return res
        }

        if (!Settings.canDrawOverlays(appCtx)) {
            val msg = if (a11yService != null) {
                "Accessibility overlay failed and Display Over Other Apps is OFF"
            } else {
                "Grant Display Over Other Apps or enable Accessibility first"
            }
            recordOverlayFailure("TYPE_APPLICATION_OVERLAY", SecurityException(msg))
            return TestPillResult(success = false, windowType = "NONE", message = msg)
        }

        return showStandaloneOverlayTestPill(
            context = appCtx,
            windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            durationSeconds = durationSeconds
        )
    }

    fun showStandaloneOverlayTestPill(
        context: Context,
        windowType: Int,
        durationSeconds: Int = 5
    ): TestPillResult {
        dismissStandaloneTestPill()
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            ?: return TestPillResult(false, describeWindowType(windowType), "WindowManager unavailable")

        fun dp(v: Int): Int = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            v.toFloat(),
            context.resources.displayMetrics
        ).toInt()

        val label = TextView(context).apply {
            text = "TEST 00:0$durationSeconds"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            fontFeatureSettings = "tnum"
            includeFontPadding = false
        }

        val dot = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                marginEnd = dp(7)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#22C58B"))
            }
        }

        val pill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(8))
            elevation = dp(10).toFloat()
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(Color.argb(242, 17, 22, 30))
                setStroke(dp(1), Color.argb(120, 34, 197, 139))
            }
            addView(dot)
            addView(label)
            setOnClickListener { dismissStandaloneTestPill() }
        }

        val screenW = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { wm.currentWindowMetrics.bounds.width() }.getOrDefault(context.resources.displayMetrics.widthPixels)
        } else {
            context.resources.displayMetrics.widthPixels
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (screenW - dp(126) - dp(12)).coerceAtLeast(dp(12))
            y = dp(120)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val typeName = describeWindowType(windowType)
        return try {
            wm.addView(pill, lp)
            activeTestView = pill
            activeTestWm = wm
            recordOverlayAttached(typeName, isTest = true)
            recordForegroundEvent("test.pill", "Test pill shown ($typeName)")

            var remaining = durationSeconds.coerceIn(1, 10)
            val tick = object : Runnable {
                override fun run() {
                    remaining -= 1
                    if (remaining <= 0) {
                        dismissStandaloneTestPill()
                        recordOverlayDetached("Test pill finished OK ($typeName)")
                    } else {
                        label.text = "TEST 00:0$remaining"
                        mainHandler.postDelayed(this, 1_000L)
                    }
                }
            }
            activeTestTick = tick
            mainHandler.postDelayed(tick, 1_000L)

            TestPillResult(
                success = true,
                windowType = typeName,
                message = "Test pill visible for ${durationSeconds}s ($typeName)"
            )
        } catch (t: Throwable) {
            recordOverlayFailure(typeName, t)
            TestPillResult(
                success = false,
                windowType = typeName,
                message = "Failed ($typeName): ${t.javaClass.simpleName}: ${t.message ?: "rejected"}"
            )
        }
    }

    fun dismissStandaloneTestPill() {
        activeTestTick?.let { mainHandler.removeCallbacks(it) }
        activeTestTick = null
        val v = activeTestView
        val wm = activeTestWm
        activeTestView = null
        activeTestWm = null
        if (v != null && wm != null) {
            runCatching { wm.removeViewImmediate(v) }.onFailure {
                runCatching { wm.removeView(v) }
            }
        }
    }
}
