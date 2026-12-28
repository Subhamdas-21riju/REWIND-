package com.example.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.RewindApplication
import com.example.data.model.AppMeta
import com.example.data.model.CapsuleCorner
import com.example.data.model.CapsuleHealth
import com.example.data.model.PillTimerMode
import com.example.data.model.ThemePreference
import com.example.data.model.UserPreferences
import com.example.domain.DurationFormatter
import com.example.domain.UsageAggregator
import com.example.util.DateUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

class CapsuleOverlayController(
    private val context: Context,
    private val overlayWindowType: Int,
    private val useAccessibilityOverlay: Boolean = false,
    private val scope: CoroutineScope,
    private val buildHidePendingIntent: () -> PendingIntent,
    private val onActiveNotification: (AppMeta, Notification) -> Unit,
    private val onClearNotification: () -> Unit,
    private val onDisabledOrStopped: () -> Unit = {}
) {
    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var dotView: View? = null
    private var timerView: TextView? = null

    var pinnedApps: List<AppMeta> = emptyList()
        private set
    var currentPrefs: UserPreferences = UserPreferences()
        private set

    private var usageByPackage: Map<String, Int> = emptyMap()
    private var activeApp: AppMeta? = null
    private var isPillVisible = false
    private var isScreenInteractive = true
    private var lastAppliedCorner: CapsuleCorner? = null
    private var lastDateKey: String = DateUtil.todayKey()
    private var lastVisualSignature: String? = null
    private var lastTimerText: String? = null
    private var lastDotColor: Int? = null
    private var lastNotifiedPkg: String? = null
    private var suppressedPackage: String? = null

    private val elapsedExtraSeconds = mutableMapOf<String, Long>()
    private val liveSyncedTodaySeconds = mutableMapOf<String, Long>()
    private val liveSyncedAtElapsedMs = mutableMapOf<String, Long>()
    private var sessionStartElapsedMs: Long = 0L
    private var lastTickElapsedMs: Long = 0L
    private var lastMatchedForegroundMs: Long = 0L
    private var previousTimerMode: PillTimerMode? = null
    private var activeTrackedPackage: String? = null

    private var observerJob: Job? = null
    private var screenReceiverRegistered = false
    private var displayListenerRegistered = false

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {
            onAutoHideConditionChanged()
        }

        override fun onDisplayChanged(displayId: Int) {
            onAutoHideConditionChanged()
        }

        override fun onDisplayRemoved(displayId: Int) {
            onAutoHideConditionChanged()
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    suppressedPackage = null
                    clearActiveSession(hideImmediately = true)
                    (context.applicationContext as? RewindApplication)?.container?.repository?.resetForegroundTracking()
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = checkDeviceUnlockedAndAwake()
                    if (isScreenInteractive) {
                        onAutoHideConditionChanged()
                    }
                }
            }
        }
    }

    var onStateUpdatedCallback: (() -> Unit)? = null

    fun attach() {
        isScreenInteractive = checkDeviceUnlockedAndAwake()
        registerScreenReceiver()
        registerDisplayWatcher()
        if (rootView == null) {
            createOverlay()
        }
        observeState()
    }

    fun detach() {
        observerJob?.cancel()
        observerJob = null
        clearActiveSession(hideImmediately = true)
        if (displayListenerRegistered) {
            runCatching { context.getSystemService(DisplayManager::class.java)?.unregisterDisplayListener(displayListener) }
            displayListenerRegistered = false
        }
        if (screenReceiverRegistered) {
            runCatching { context.unregisterReceiver(screenReceiver) }
            screenReceiverRegistered = false
        }
        rootView?.let { runCatching { windowManager?.removeView(it) } }
        rootView = null
        layoutParams = null
        dotView = null
        timerView = null
    }

    fun onConfigurationChanged() {
        applyVisualPreferences(forceCorner = false)
        refreshDisplay()
        onAutoHideConditionChanged()
    }

    fun hasActiveApp(): Boolean = activeApp != null

    fun dismissCurrentSession() {
        suppressedPackage = activeTrackedPackage
        clearActiveSession(hideImmediately = true)
    }

    fun onAutoHideConditionChanged() {
        if (activeApp == null) return
        if (shouldAutoHideOverlay()) {
            hidePillImmediately()
        } else if (!isPillVisible && suppressedPackage != activeTrackedPackage) {
            showPillAnimated()
        }
    }

    suspend fun evaluateObservedPackage(fg: String?, forceCaptureHidden: Boolean = false) {
        val repo = (context.applicationContext as? RewindApplication)?.container?.repository ?: return
        if (!currentPrefs.capsuleEnabled || !isScreenInteractive || !checkDeviceUnlockedAndAwake() || pinnedApps.isEmpty()) {
            suppressedPackage = null
            clearActiveSession(hideImmediately = true)
            return
        }

        if (fg == context.packageName) {
            suppressedPackage = null
            clearActiveSession(hideImmediately = true)
            return
        }

        val matchedApp = if (fg != null) {
            pinnedApps.firstOrNull { it.packageName == fg }
        } else {
            null
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        if (matchedApp == null) {
            suppressedPackage = null
            if (forceCaptureHidden || shouldAutoHideOverlay()) {
                hidePillImmediately()
                return
            }
            val shouldKeepTransient = activeTrackedPackage != null &&
                (nowElapsed - lastMatchedForegroundMs) < 1_600L
            if (shouldKeepTransient) {
                refreshDisplay()
            } else {
                clearActiveSession(hideImmediately = true)
            }
            return
        }

        if (suppressedPackage == matchedApp.packageName) {
            hidePillImmediately()
            return
        }
        if (suppressedPackage != null && suppressedPackage != matchedApp.packageName) {
            suppressedPackage = null
        }

        lastMatchedForegroundMs = nowElapsed
        val isNewPackage = activeTrackedPackage != matchedApp.packageName
        val lastLiveSync = liveSyncedAtElapsedMs[matchedApp.packageName] ?: 0L
        if (isNewPackage || nowElapsed - lastLiveSync >= 12_000L) {
            val demoMode = currentPrefs.demoModeEnabled
            val liveSec = withContext(Dispatchers.IO) {
                repo.getLiveTodayPackageSeconds(matchedApp.packageName, demoMode)
            }
            if (liveSec > 0L) {
                liveSyncedTodaySeconds[matchedApp.packageName] = liveSec
                liveSyncedAtElapsedMs[matchedApp.packageName] = SystemClock.elapsedRealtime()
                elapsedExtraSeconds[matchedApp.packageName] = 0L
                lastTickElapsedMs = SystemClock.elapsedRealtime()
            }
        }

        val autoHidden = forceCaptureHidden || shouldAutoHideOverlay()
        if (isNewPackage) {
            activeTrackedPackage = matchedApp.packageName
            activeApp = matchedApp
            sessionStartElapsedMs = nowElapsed
            lastTickElapsedMs = SystemClock.elapsedRealtime()
            refreshDisplay()
            notifyActiveAppIfNeeded(matchedApp)
            if (autoHidden) hidePillImmediately() else showPillAnimated()
        } else {
            activeApp = matchedApp
            val deltaSec = (nowElapsed - lastTickElapsedMs) / 1000L
            if (deltaSec >= 1L) {
                elapsedExtraSeconds[matchedApp.packageName] =
                    (elapsedExtraSeconds[matchedApp.packageName] ?: 0L) + deltaSec
                lastTickElapsedMs += deltaSec * 1000L
            }
            refreshDisplay()
            notifyActiveAppIfNeeded(matchedApp)
            if (autoHidden) {
                hidePillImmediately()
            } else if (!isPillVisible) {
                showPillAnimated()
            }
        }
    }

    fun refreshActiveTick() {
        val active = activeApp ?: return
        if (!isScreenInteractive || !checkDeviceUnlockedAndAwake()) {
            clearActiveSession(hideImmediately = true)
            return
        }
        val nowElapsed = SystemClock.elapsedRealtime()
        val deltaSec = (nowElapsed - lastTickElapsedMs) / 1000L
        if (deltaSec >= 1L) {
            elapsedExtraSeconds[active.packageName] =
                (elapsedExtraSeconds[active.packageName] ?: 0L) + deltaSec
            lastTickElapsedMs += deltaSec * 1000L
        }
        refreshDisplay()
        if (shouldAutoHideOverlay()) {
            hidePillImmediately()
        } else if (!isPillVisible && suppressedPackage != active.packageName) {
            showPillAnimated()
        }
    }

    fun clearActiveSession(hideImmediately: Boolean) {
        activeTrackedPackage = null
        activeApp = null
        sessionStartElapsedMs = 0L
        lastTickElapsedMs = 0L
        lastMatchedForegroundMs = 0L
        if (hideImmediately) {
            hidePillImmediately()
        }
        if (lastNotifiedPkg != null) {
            lastNotifiedPkg = null
            onClearNotification()
        } else {
            onClearNotification()
        }
    }

    private fun notifyActiveAppIfNeeded(app: AppMeta) {
        if (lastNotifiedPkg == app.packageName) return
        lastNotifiedPkg = app.packageName
        onActiveNotification(app, buildActiveNotification(context, app, buildHidePendingIntent()))
    }

    private fun observeState() {
        val repo = (context.applicationContext as? RewindApplication)?.container?.repository ?: return
        observerJob?.cancel()
        observerJob = scope.launch {
            combine(
                repo.appsFlow,
                repo.dailyUsageFlow,
                repo.preferencesFlow
            ) { apps, usage, prefs ->
                val today = DateUtil.todayKey()
                val pinned = apps.filter { it.isPinnedToCapsule }
                val todayMap = usage.filter { it.dateKey == today }.associate { it.packageName to it.minutes }
                Triple(pinned, todayMap, prefs)
            }.collect { (pinned, todayMap, prefs) ->
                val todayKey = DateUtil.todayKey()
                if (todayKey != lastDateKey) {
                    lastDateKey = todayKey
                    elapsedExtraSeconds.clear()
                    liveSyncedTodaySeconds.clear()
                    liveSyncedAtElapsedMs.clear()
                }

                val modeChangedToSession =
                    previousTimerMode != null &&
                        previousTimerMode != prefs.capsuleTimerMode &&
                        prefs.capsuleTimerMode == PillTimerMode.CURRENT_SESSION
                previousTimerMode = prefs.capsuleTimerMode

                pinnedApps = pinned
                val previousUsage = usageByPackage
                todayMap.forEach { (pkg, newMin) ->
                    val oldMin = previousUsage[pkg] ?: 0
                    if (newMin > oldMin) {
                        val currentExtra = elapsedExtraSeconds[pkg] ?: 0L
                        val reconciled = (currentExtra - (newMin - oldMin) * 60L).coerceAtLeast(0L)
                        elapsedExtraSeconds[pkg] = reconciled
                    }
                }
                usageByPackage = todayMap
                currentPrefs = prefs

                if (!prefs.capsuleEnabled) {
                    clearActiveSession(hideImmediately = true)
                    onDisabledOrStopped()
                    return@collect
                }

                if (modeChangedToSession && activeTrackedPackage != null) {
                    sessionStartElapsedMs = SystemClock.elapsedRealtime()
                }

                val stillEnabled = activeTrackedPackage?.let { pkg -> pinnedApps.firstOrNull { it.packageName == pkg } }
                if (activeTrackedPackage != null && stillEnabled == null) {
                    clearActiveSession(hideImmediately = true)
                } else if (stillEnabled != null) {
                    activeApp = stillEnabled
                }

                applyVisualPreferences(forceCorner = false)
                onStateUpdatedCallback?.invoke()
            }
        }
    }

    private fun registerDisplayWatcher() {
        if (displayListenerRegistered) return
        val dm = context.getSystemService(DisplayManager::class.java) ?: return
        dm.registerDisplayListener(displayListener, null)
        displayListenerRegistered = true
    }

    private fun registerScreenReceiver() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        context.registerReceiver(screenReceiver, filter)
        screenReceiverRegistered = true
    }

    fun checkDeviceUnlockedAndAwake(): Boolean {
        val pm = context.getSystemService(PowerManager::class.java)
        val awake = pm?.isInteractive ?: true
        if (!awake) return false
        val km = context.getSystemService(KeyguardManager::class.java)
        return km?.isKeyguardLocked != true
    }

    private fun isAmoledTheme(): Boolean = currentPrefs.themePreference == ThemePreference.AMOLED

    private fun isDarkTheme(): Boolean {
        return when (currentPrefs.themePreference) {
            ThemePreference.DARK, ThemePreference.AMOLED -> true
            ThemePreference.LIGHT -> false
            ThemePreference.SYSTEM -> {
                val mode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                mode == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createOverlay() {
        windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = context.resources.displayMetrics
        val marginPx = dp(12)
        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType,
            baseFlags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dm.widthPixels - dp(96) - marginPx
            y = dp(200)
        }
        layoutParams = lp

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            background = createPillBackground(dark = isDarkTheme(), amoled = isAmoledTheme(), alpha = 236)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            elevation = dp(6).toFloat()
        }

        val dot = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                marginEnd = dp(7)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#0F9D76"))
            }
        }
        dotView = dot

        val timer = TextView(context).apply {
            text = "00:00"
            setTextColor(Color.parseColor("#0D1726"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            fontFeatureSettings = "tnum"
            includeFontPadding = false
        }
        timerView = timer

        container.addView(dot)
        container.addView(timer)

        var downX = 0f
        var downY = 0f
        var origX = 0
        var origY = 0
        var moved = false

        container.setOnTouchListener { _, ev ->
            val currentLp = layoutParams ?: return@setOnTouchListener false
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX
                    downY = ev.rawY
                    origX = currentLp.x
                    origY = currentLp.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - downX).toInt()
                    val dy = (ev.rawY - downY).toInt()
                    if (abs(dx) > dp(4) || abs(dy) > dp(4)) moved = true
                    if (moved) {
                        currentLp.x = (origX + dx).coerceIn(
                            dp(6),
                            dm.widthPixels - container.width.coerceAtLeast(dp(72)) - dp(6)
                        )
                        currentLp.y = (origY + dy).coerceIn(
                            dp(24),
                            dm.heightPixels - container.height.coerceAtLeast(dp(36)) - dp(40)
                        )
                        runCatching { windowManager?.updateViewLayout(container, currentLp) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        snapToNearestEdge(container, currentLp)
                    }
                    true
                }
                else -> false
            }
        }

        rootView = container
        runCatching { windowManager?.addView(container, lp) }.onFailure {
            // Accessibility fallback if SYSTEM_ALERT_WINDOW wasn't granted yet
            if (useAccessibilityOverlay && overlayWindowType != WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) {
                lp.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                runCatching { windowManager?.addView(container, lp) }
            }
        }
    }

    private fun snapToNearestEdge(view: View, lp: WindowManager.LayoutParams) {
        val dm = context.resources.displayMetrics
        val margin = dp(12)
        val mid = dm.widthPixels / 2
        val targetX = if (lp.x + view.width / 2 < mid) {
            margin
        } else {
            (dm.widthPixels - view.width - margin).coerceAtLeast(margin)
        }
        ValueAnimator.ofInt(lp.x, targetX).apply {
            duration = 240L
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { anim ->
                lp.x = anim.animatedValue as Int
                runCatching { windowManager?.updateViewLayout(view, lp) }
            }
            start()
        }
    }

    private fun applyVisualPreferences(forceCorner: Boolean) {
        val container = rootView ?: return
        val dark = isDarkTheme()
        val amoled = isAmoledTheme()
        val alphaInt = (currentPrefs.capsuleOpacity.coerceIn(0.5f, 1f) * 255).toInt()
        val targetScale = currentPrefs.capsuleScale.coerceIn(0.85f, 1.2f)
        val autoHide = currentPrefs.capsuleAutoHide
        val cornerChanged = forceCorner || lastAppliedCorner != currentPrefs.capsuleCorner
        val sig = "$dark:$amoled:$alphaInt:$targetScale:${currentPrefs.capsuleCorner}:$autoHide"
        if (sig == lastVisualSignature && !cornerChanged) return
        lastVisualSignature = sig

        container.background = createPillBackground(dark = dark, amoled = amoled, alpha = alphaInt)
        container.setPadding(dp(12), dp(6), dp(12), dp(6))

        val primaryTextColor = when {
            amoled -> Color.parseColor("#FFFFFF")
            dark -> Color.parseColor("#F4F4F5")
            else -> Color.parseColor("#0D1726")
        }
        timerView?.setTextColor(primaryTextColor)

        if (isPillVisible) {
            container.scaleX = targetScale
            container.scaleY = targetScale
        }

        val lp = layoutParams ?: return
        val desiredFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        val flagsChanged = lp.flags != desiredFlags
        if (flagsChanged) lp.flags = desiredFlags
        if (cornerChanged) {
            lastAppliedCorner = currentPrefs.capsuleCorner
            val dm = context.resources.displayMetrics
            val estWidth = container.width.takeIf { it > 0 } ?: dp(92)
            when (currentPrefs.capsuleCorner) {
                CapsuleCorner.TOP_LEFT -> { lp.x = dp(12); lp.y = dp(96) }
                CapsuleCorner.TOP_RIGHT -> { lp.x = (dm.widthPixels - estWidth - dp(12)).coerceAtLeast(dp(12)); lp.y = dp(96) }
                CapsuleCorner.BOTTOM_LEFT -> { lp.x = dp(12); lp.y = (dm.heightPixels - dp(190)).coerceAtLeast(dp(120)) }
                CapsuleCorner.BOTTOM_RIGHT -> { lp.x = (dm.widthPixels - estWidth - dp(12)).coerceAtLeast(dp(12)); lp.y = (dm.heightPixels - dp(190)).coerceAtLeast(dp(120)) }
            }
        }
        if (cornerChanged || flagsChanged) {
            runCatching { windowManager?.updateViewLayout(container, lp) }
        }
    }

    private fun shouldAutoHideOverlay(): Boolean {
        if (!currentPrefs.capsuleAutoHide) return false
        if (context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return true
        val repo = (context.applicationContext as? RewindApplication)?.container?.repository
        if (repo?.isForegroundCaptureOrShadeActive() == true) return true
        if (repo?.isForegroundFullscreenPlayer() == true) return true
        val am = context.getSystemService(AudioManager::class.java)
        if (am?.isMusicActive == true && context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return true
        val dm = context.getSystemService(DisplayManager::class.java)
        return dm?.displays?.any { d ->
            if (d.displayId == Display.DEFAULT_DISPLAY || d.state == Display.STATE_OFF) return@any false
            if ((d.flags and Display.FLAG_PRESENTATION) != 0) return@any false
            val lowerName = d.name?.lowercase().orEmpty()
            val isPhysicalSubDisplay = lowerName.contains("built-in") || lowerName.contains("cover")
            !isPhysicalSubDisplay && (
                lowerName.contains("record") ||
                    lowerName.contains("projection") ||
                    lowerName.contains("cast") ||
                    lowerName.contains("mirror") ||
                    lowerName.contains("virtual") ||
                    lowerName.contains("screen") ||
                    (d.flags and Display.FLAG_PRIVATE) != 0
                )
        } == true
    }

    private fun showPillAnimated() {
        val container = rootView ?: return
        if (isPillVisible && container.visibility == View.VISIBLE) return
        isPillVisible = true
        val targetScale = currentPrefs.capsuleScale.coerceIn(0.85f, 1.2f)
        container.animate().cancel()
        container.alpha = 0f
        container.scaleX = targetScale * 0.85f
        container.scaleY = targetScale * 0.85f
        container.visibility = View.VISIBLE
        container.animate()
            .alpha(1f)
            .scaleX(targetScale)
            .scaleY(targetScale)
            .setDuration(180L)
            .setInterpolator(DecelerateInterpolator(1.5f))
            .start()
        layoutParams?.let { lp ->
            runCatching { windowManager?.updateViewLayout(container, lp) }
        }
    }

    private fun hidePillImmediately() {
        val container = rootView ?: return
        isPillVisible = false
        container.animate().cancel()
        if (container.visibility != View.GONE) {
            container.visibility = View.GONE
        }
    }

    private fun refreshDisplay() {
        val active = activeApp ?: return
        val extraSec = elapsedExtraSeconds[active.packageName] ?: 0L
        val baseSec = if (!currentPrefs.demoModeEnabled && liveSyncedTodaySeconds.containsKey(active.packageName)) {
            liveSyncedTodaySeconds[active.packageName] ?: 0L
        } else {
            (usageByPackage[active.packageName] ?: 0) * 60L
        }
        val totalSeconds = baseSec + extraSec
        val totalMin = totalSeconds / 60f

        val sessionSeconds = if (sessionStartElapsedMs > 0L) {
            ((SystemClock.elapsedRealtime() - sessionStartElapsedMs) / 1000L).coerceAtLeast(0L)
        } else 0L

        val nextText = when (currentPrefs.capsuleTimerMode) {
            PillTimerMode.CURRENT_SESSION -> DurationFormatter.formatSessionSeconds(sessionSeconds)
            PillTimerMode.TODAYS_TOTAL -> DurationFormatter.formatTimerSeconds(totalSeconds)
        }
        if (nextText != lastTimerText) {
            lastTimerText = nextText
            timerView?.text = nextText
        }

        val (health, _) = UsageAggregator.capsuleHealth(totalMin, active.dailyLimitMinutes)
        val dotColor = when (health) {
            CapsuleHealth.TRACKING -> Color.parseColor("#2563EB")
            CapsuleHealth.SAFE -> Color.parseColor(if (isDarkTheme()) "#22C58B" else "#0D9468")
            CapsuleHealth.APPROACHING -> Color.parseColor("#D97706")
            CapsuleHealth.NEAR_LIMIT -> Color.parseColor("#EA580C")
            CapsuleHealth.EXCEEDED -> Color.parseColor(if (isDarkTheme()) "#F44369" else "#E11D48")
        }
        if (dotColor != lastDotColor) {
            lastDotColor = dotColor
            (dotView?.background as? GradientDrawable)?.setColor(dotColor)
        }
    }

    private fun createPillBackground(dark: Boolean, amoled: Boolean = false, alpha: Int): GradientDrawable {
        val bgColor = when {
            amoled -> Color.argb(alpha, 0, 0, 0)
            dark -> Color.argb(alpha, 21, 23, 27)
            else -> Color.argb(alpha, 245, 249, 255)
        }
        val borderColor = when {
            amoled -> Color.argb(56, 255, 255, 255)
            dark -> Color.argb(44, 255, 255, 255)
            else -> Color.argb(46, 0, 102, 224)
        }
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(999).toFloat()
            setColor(bgColor)
            setStroke(dp(1), borderColor)
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics).toInt()

    companion object {
        const val CHANNEL_ID = "rewind_floating_capsule"
        const val NOTIF_ID = 4109

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java)
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.capsule_notification_channel),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    setShowBadge(false)
                }
                nm?.createNotificationChannel(channel)
            }
        }

        fun buildActiveNotification(
            context: Context,
            activeApp: AppMeta?,
            hidePendingIntent: PendingIntent
        ): Notification {
            ensureNotificationChannel(context)
            val openIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val title = if (activeApp != null) {
                context.getString(R.string.capsule_notification_title_app, activeApp.appName)
            } else {
                context.getString(R.string.capsule_notification_title)
            }
            val body = if (activeApp != null) {
                context.getString(R.string.capsule_notification_text_app)
            } else {
                context.getString(R.string.capsule_notification_text)
            }
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(openIntent)
                .addAction(0, "Hide", hidePendingIntent)
                .build()
        }

        fun cancelNotification(context: Context) {
            runCatching {
                context.getSystemService(NotificationManager::class.java)?.cancel(NOTIF_ID)
            }
        }
    }
}
