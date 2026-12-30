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
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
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
import com.example.data.model.TimeHolderRule
import com.example.data.model.UserPreferences
import com.example.domain.ActiveTimeHolderMatch
import com.example.domain.DurationFormatter
import com.example.domain.TimeHolderDays
import com.example.domain.TimeHolderEvaluator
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

    // Floating Pop Timer Pill overlay
    private var rootView: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var dotView: View? = null
    private var timerView: TextView? = null
    private var isPillAttachedToWm = false

    // Full-screen Time Holder blocking shield overlay (attached only while actively blocking)
    private var shieldView: FrameLayout? = null
    private var shieldCardView: LinearLayout? = null
    private var shieldLayoutParams: WindowManager.LayoutParams? = null
    private var shieldRuleBadgeView: TextView? = null
    private var shieldTitleView: TextView? = null
    private var shieldWindowView: TextView? = null
    private var shieldUnlockView: TextView? = null
    private var shieldHomeBtn: TextView? = null
    private var shieldManageBtn: TextView? = null
    private var isShieldVisible = false
    private var isShieldAttachedToWm = false
    private var lastShieldThemeSig: String? = null

    var pinnedApps: List<AppMeta> = emptyList()
        private set
    var timeHolders: List<TimeHolderRule> = emptyList()
        private set
    var currentPrefs: UserPreferences = UserPreferences()
        private set

    var allAppsByPackage: Map<String, AppMeta> = emptyMap()
        private set
    private var usageByPackage: Map<String, Int> = emptyMap()
    private var activeApp: AppMeta? = null
    private var activeBlockMatch: ActiveTimeHolderMatch? = null
    private var activeBlockedPkg: String? = null
    private var isPillVisible = false
    private var isScreenInteractive = true
    private var lastAppliedCorner: CapsuleCorner? = null
    private var lastDateKey: String = DateUtil.todayKey()
    private var lastVisualSignature: String? = null
    private var lastTimerText: String? = null
    private var lastDotColor: Int? = null
    private var lastNotifiedPkg: String? = null
    private var suppressedPackage: String? = null
    private var captureHideUntilElapsedMs: Long = 0L

    // Prevent shield flicker while transitioning to Home or REWIND after tapping exit
    private var homeExitCooldownPkg: String? = null
    private var homeExitCooldownUntilElapsedMs: Long = 0L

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
        override fun onDisplayAdded(displayId: Int) = onAutoHideConditionChanged()
        override fun onDisplayChanged(displayId: Int) = onAutoHideConditionChanged()
        override fun onDisplayRemoved(displayId: Int) = onAutoHideConditionChanged()
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    suppressedPackage = null
                    captureHideUntilElapsedMs = 0L
                    clearHomeExitCooldown()
                    hideShieldImmediately()
                    clearActiveSession(hideImmediately = true)
                    (context.applicationContext as? RewindApplication)?.container?.repository?.resetForegroundTracking()
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = checkDeviceUnlockedAndAwake()
                    if (isScreenInteractive) {
                        onAutoHideConditionChanged()
                        onStateUpdatedCallback?.invoke()
                    }
                }
            }
        }
    }

    var onStateUpdatedCallback: (() -> Unit)? = null
    var onRequestHome: (() -> Boolean)? = null
    var onShieldExitRequested: (() -> Unit)? = null

    fun attach() {
        windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        isScreenInteractive = checkDeviceUnlockedAndAwake()
        registerScreenReceiver()
        registerDisplayWatcher()
        if (rootView == null) {
            createOverlay()
        }
        if (shieldView == null) {
            buildShieldViews()
        }
        observeState()
    }

    fun detach() {
        observerJob?.cancel()
        observerJob = null
        clearHomeExitCooldown()
        hideShieldImmediately()
        clearActiveSession(hideImmediately = true)
        if (displayListenerRegistered) {
            runCatching { context.getSystemService(DisplayManager::class.java)?.unregisterDisplayListener(displayListener) }
            displayListenerRegistered = false
        }
        if (screenReceiverRegistered) {
            runCatching { context.unregisterReceiver(screenReceiver) }
            screenReceiverRegistered = false
        }
        if (isPillAttachedToWm) {
            rootView?.let { runCatching { windowManager?.removeViewImmediate(it) } }
            isPillAttachedToWm = false
        }
        rootView = null
        layoutParams = null
        dotView = null
        timerView = null

        shieldView = null
        shieldCardView = null
        shieldLayoutParams = null
        shieldRuleBadgeView = null
        shieldTitleView = null
        shieldWindowView = null
        shieldUnlockView = null
        shieldHomeBtn = null
        shieldManageBtn = null
        lastShieldThemeSig = null
    }

    fun onConfigurationChanged() {
        applyVisualPreferences(forceCorner = false)
        clampPillIntoScreenBounds()
        refreshDisplay()
        onAutoHideConditionChanged()
        if (isShieldVisible) {
            applyShieldTheme()
        }
    }

    fun hasActiveApp(): Boolean = activeApp != null

    fun hasEnabledTimeHolders(): Boolean = timeHolders.any { it.enabled }

    fun isBlockingApp(): Boolean = activeBlockMatch != null || isShieldVisible

    fun shouldKeepWatcherActive(): Boolean =
        (currentPrefs.capsuleEnabled && pinnedApps.isNotEmpty()) || hasEnabledTimeHolders()

    fun dismissCurrentSession() {
        suppressedPackage = activeTrackedPackage
        clearActiveSession(hideImmediately = true)
    }

    fun onAutoHideConditionChanged() {
        if (activeApp == null || isShieldVisible) return
        if (shouldAutoHideOverlay()) {
            hidePillImmediately()
        } else if (!isPillVisible && suppressedPackage != activeTrackedPackage) {
            showPillAnimated()
        }
    }

    suspend fun evaluateObservedPackage(
        fg: String?,
        forceCaptureHidden: Boolean = false,
        allowTransientGrace: Boolean = !useAccessibilityOverlay
    ) {
        val repo = (context.applicationContext as? RewindApplication)?.container?.repository ?: return
        val awakeAndUnlocked = checkDeviceUnlockedAndAwake()
        isScreenInteractive = awakeAndUnlocked
        if (!awakeAndUnlocked) {
            suppressedPackage = null
            clearHomeExitCooldown()
            hideShieldImmediately()
            clearActiveSession(hideImmediately = true)
            return
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        if (forceCaptureHidden) {
            captureHideUntilElapsedMs = nowElapsed + 2_200L
        } else if (fg != null && captureHideUntilElapsedMs > 0L && nowElapsed >= captureHideUntilElapsedMs) {
            captureHideUntilElapsedMs = 0L
        }

        // Switching to Home or another package clears any prior Home-exit shield cooldown immediately
        // so tapping the held app again right away triggers the shield with zero delay.
        if (fg != homeExitCooldownPkg) {
            clearHomeExitCooldown()
        }

        // 1. Check Time Holders enforcement first (blocks access during scheduled windows)
        val inExitCooldown = fg != null &&
            fg == homeExitCooldownPkg &&
            nowElapsed < homeExitCooldownUntilElapsedMs

        val matchedHold = if (fg != null && !inExitCooldown && hasEnabledTimeHolders()) {
            val meta = allAppsByPackage[fg]
            val fallbackCategory = if (meta == null) repo.inferCategory(fg) else null
            TimeHolderEvaluator.findActiveMatch(
                rules = timeHolders,
                packageName = fg,
                appMeta = meta,
                selfPackageName = context.packageName,
                inferredCategory = fallbackCategory
            )
        } else {
            null
        }

        if (matchedHold != null && fg != null) {
            val appDisplayName = allAppsByPackage[fg]?.appName ?: resolveLabelQuick(fg)
            clearActiveSession(hideImmediately = true)
            showShield(appDisplayName, fg, matchedHold)
            return
        } else {
            hideShieldImmediately()
        }

        // 2. Evaluate Pop Timer Pill if enabled and at least one app is pinned
        if (!currentPrefs.capsuleEnabled || pinnedApps.isEmpty()) {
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

        if (matchedApp == null) {
            suppressedPackage = null
            if (isCaptureForceHidden(nowElapsed)) {
                hidePillImmediately()
                return
            }
            val shouldKeepTransient = allowTransientGrace &&
                activeTrackedPackage != null &&
                (nowElapsed - lastMatchedForegroundMs) < 1_400L
            if (shouldKeepTransient) {
                if (shouldAutoHideOverlay()) hidePillImmediately() else refreshDisplay()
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
        val liveSnap = repo.liveSessionTracker.activeSessionFlow.value
        val useLiveStateFlow = liveSnap.isAccessibilityTracking &&
            liveSnap.packageName == matchedApp.packageName &&
            !currentPrefs.demoModeEnabled

        if (useLiveStateFlow) {
            val baseSec = (liveSnap.baseTodayDurationMs / 1000L).coerceAtLeast(0L)
            liveSyncedTodaySeconds[matchedApp.packageName] = baseSec
            liveSyncedAtElapsedMs[matchedApp.packageName] = nowElapsed
            elapsedExtraSeconds[matchedApp.packageName] = 0L
        } else {
            val lastLiveSync = liveSyncedAtElapsedMs[matchedApp.packageName] ?: 0L
            val alreadyHasLiveBase = liveSyncedTodaySeconds.containsKey(matchedApp.packageName)

            if (!alreadyHasLiveBase || nowElapsed - lastLiveSync >= 12_000L) {
                val demoMode = currentPrefs.demoModeEnabled
                val liveSec = withContext(Dispatchers.IO) {
                    repo.getLiveTodayPackageSeconds(matchedApp.packageName, demoMode)
                }
                val syncedAt = SystemClock.elapsedRealtime()
                liveSyncedAtElapsedMs[matchedApp.packageName] = syncedAt
                val roomBaseSec = (usageByPackage[matchedApp.packageName] ?: 0) * 60L
                val currentShownTotal = (liveSyncedTodaySeconds[matchedApp.packageName] ?: roomBaseSec) +
                    (elapsedExtraSeconds[matchedApp.packageName] ?: 0L)

                if (!alreadyHasLiveBase) {
                    liveSyncedTodaySeconds[matchedApp.packageName] = if (demoMode) {
                        roomBaseSec
                    } else {
                        maxOf(liveSec, roomBaseSec)
                    }
                    elapsedExtraSeconds[matchedApp.packageName] = 0L
                    lastTickElapsedMs = syncedAt
                } else if (!demoMode && liveSec > currentShownTotal) {
                    liveSyncedTodaySeconds[matchedApp.packageName] = liveSec
                    elapsedExtraSeconds[matchedApp.packageName] = 0L
                    lastTickElapsedMs = syncedAt
                }
            }
        }

        val autoHidden = isCaptureForceHidden(nowElapsed) || shouldAutoHideOverlay()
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
            } else if (!isPillVisible || rootView?.visibility != View.VISIBLE) {
                showPillAnimated()
            }
        }
    }

    fun refreshActiveTick() {
        if (!checkDeviceUnlockedAndAwake()) {
            isScreenInteractive = false
            clearHomeExitCooldown()
            hideShieldImmediately()
            clearActiveSession(hideImmediately = true)
            return
        }
        val active = activeApp ?: return
        val nowElapsed = SystemClock.elapsedRealtime()
        val deltaSec = (nowElapsed - lastTickElapsedMs) / 1000L
        if (deltaSec >= 1L) {
            elapsedExtraSeconds[active.packageName] =
                (elapsedExtraSeconds[active.packageName] ?: 0L) + deltaSec
            lastTickElapsedMs += deltaSec * 1000L
        }
        refreshDisplay()
        if (isCaptureForceHidden(nowElapsed) || shouldAutoHideOverlay()) {
            hidePillImmediately()
        } else if ((!isPillVisible || rootView?.visibility != View.VISIBLE) && suppressedPackage != active.packageName) {
            showPillAnimated()
        }
    }

    private fun isCaptureForceHidden(nowElapsed: Long): Boolean {
        if (captureHideUntilElapsedMs <= 0L) return false
        if (nowElapsed < captureHideUntilElapsedMs) return true
        captureHideUntilElapsedMs = 0L
        return false
    }

    private fun clearHomeExitCooldown() {
        homeExitCooldownPkg = null
        homeExitCooldownUntilElapsedMs = 0L
    }

    fun clearActiveSession(hideImmediately: Boolean) {
        val hadActiveOrNotif = activeTrackedPackage != null || activeApp != null || lastNotifiedPkg != null
        activeTrackedPackage = null
        activeApp = null
        sessionStartElapsedMs = 0L
        lastTickElapsedMs = 0L
        lastMatchedForegroundMs = 0L
        if (hideImmediately) {
            hidePillImmediately()
        }
        lastNotifiedPkg = null
        if (hadActiveOrNotif) {
            onClearNotification()
        } else {
            cancelNotification(context)
        }
    }

    private fun notifyActiveAppIfNeeded(app: AppMeta) {
        if (isShieldVisible) return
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
                repo.preferencesFlow,
                repo.timeHoldersFlow
            ) { apps, usage, prefs, holders ->
                val today = DateUtil.todayKey()
                val todayMap = usage.filter { it.dateKey == today }.associate { it.packageName to it.minutes }
                ObservedServiceState(apps, todayMap, prefs, holders)
            }.collect { observed ->
                val todayKey = DateUtil.todayKey()
                if (todayKey != lastDateKey) {
                    lastDateKey = todayKey
                    elapsedExtraSeconds.clear()
                    liveSyncedTodaySeconds.clear()
                    liveSyncedAtElapsedMs.clear()
                }

                val prefs = observed.prefs
                val modeChangedToSession =
                    previousTimerMode != null &&
                        previousTimerMode != prefs.capsuleTimerMode &&
                        prefs.capsuleTimerMode == PillTimerMode.CURRENT_SESSION
                previousTimerMode = prefs.capsuleTimerMode

                allAppsByPackage = observed.apps.associateBy { it.packageName }
                pinnedApps = observed.apps.filter { it.isPinnedToCapsule }
                timeHolders = observed.holders

                val previousUsage = usageByPackage
                observed.todayUsage.forEach { (pkg, newMin) ->
                    val oldMin = previousUsage[pkg] ?: 0
                    if (newMin > oldMin && !liveSyncedTodaySeconds.containsKey(pkg)) {
                        val currentExtra = elapsedExtraSeconds[pkg] ?: 0L
                        val reconciled = (currentExtra - (newMin - oldMin) * 60L).coerceAtLeast(0L)
                        elapsedExtraSeconds[pkg] = reconciled
                    }
                }
                usageByPackage = observed.todayUsage
                currentPrefs = prefs

                if (!shouldKeepWatcherActive()) {
                    clearHomeExitCooldown()
                    hideShieldImmediately()
                    clearActiveSession(hideImmediately = true)
                    onDisabledOrStopped()
                    return@collect
                }

                if (!prefs.capsuleEnabled || pinnedApps.isEmpty()) {
                    clearActiveSession(hideImmediately = true)
                } else {
                    if (modeChangedToSession && activeTrackedPackage != null) {
                        sessionStartElapsedMs = SystemClock.elapsedRealtime()
                    }
                    val stillEnabled = activeTrackedPackage?.let { pkg -> pinnedApps.firstOrNull { it.packageName == pkg } }
                    if (activeTrackedPackage != null && stillEnabled == null) {
                        clearActiveSession(hideImmediately = true)
                    } else if (stillEnabled != null) {
                        activeApp = stillEnabled
                    }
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

    private fun screenSizePx(): Pair<Int, Int> {
        val wm = windowManager ?: (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = runCatching { wm.currentWindowMetrics.bounds }.getOrNull()
            if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                return bounds.width() to bounds.height()
            }
        }
        val dm = context.resources.displayMetrics
        return dm.widthPixels.coerceAtLeast(320) to dm.heightPixels.coerceAtLeast(480)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createOverlay() {
        val wm = windowManager ?: (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).also {
            windowManager = it
        }
        val (screenW, _) = screenSizePx()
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
            x = (screenW - dp(96) - marginPx).coerceAtLeast(marginPx)
            y = dp(120)
        }
        layoutParams = lp

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            background = createPillBackground(dark = isDarkTheme(), amoled = isAmoledTheme(), alpha = 240)
            setPadding(dp(13), dp(7), dp(13), dp(7))
            elevation = dp(8).toFloat()
        }

        val dot = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                marginEnd = dp(7)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#0D9468"))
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
            val (curW, curH) = screenSizePx()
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
                        val w = container.width.coerceAtLeast(dp(72))
                        val h = container.height.coerceAtLeast(dp(36))
                        currentLp.x = (origX + dx).coerceIn(dp(6), (curW - w - dp(6)).coerceAtLeast(dp(6)))
                        currentLp.y = (origY + dy).coerceIn(dp(28), (curH - h - dp(44)).coerceAtLeast(dp(28)))
                        if (isPillAttachedToWm) {
                            runCatching { wm.updateViewLayout(container, currentLp) }
                        }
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
        attachPillToWindowManager()
    }

    private fun attachPillToWindowManager() {
        val container = rootView ?: return
        val lp = layoutParams ?: return
        val wm = windowManager ?: return
        if (isPillAttachedToWm) return
        val attached = runCatching { wm.addView(container, lp) }.isSuccess
        if (attached) {
            isPillAttachedToWm = true
        } else if (useAccessibilityOverlay && lp.type != WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) {
            lp.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            if (runCatching { wm.addView(container, lp) }.isSuccess) {
                isPillAttachedToWm = true
            }
        }
    }

    private fun buildShieldViews() {
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        shieldLayoutParams = lp

        val backdrop = FrameLayout(context).apply {
            isClickable = true
            isFocusable = true
            isFocusableInTouchMode = true
            setPadding(dp(20), dp(36), dp(20), dp(36))
            setOnKeyListener { _, keyCode, event ->
                if ((keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) &&
                    event.action == KeyEvent.ACTION_UP
                ) {
                    navigateToHome()
                    true
                } else false
            }
        }

        val scrollWrapper = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val centerBox = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(26), dp(28), dp(26), dp(24))
            elevation = dp(18).toFloat()
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }
        shieldCardView = card

        val badge = TextView(context).apply {
            text = "TIME HOLDER · ACTIVE"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            letterSpacing = 0.09f
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        shieldRuleBadgeView = badge

        val title = TextView(context).apply {
            text = "App is held right now"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(8))
        }
        shieldTitleView = title

        val windowText = TextView(context).apply {
            text = "Focus block · 9:00 AM – 12:00 PM"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            gravity = Gravity.CENTER
        }
        shieldWindowView = windowText

        val unlockText = TextView(context).apply {
            text = "Unlocks at 12:00 PM"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(22))
        }
        shieldUnlockView = unlockText

        val homeBtn = TextView(context).apply {
            text = "Return Home"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            minHeight = dp(50)
            setPadding(dp(22), dp(14), dp(22), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { navigateToHome() }
        }
        shieldHomeBtn = homeBtn

        val manageBtn = TextView(context).apply {
            text = "Manage Time Holders in REWIND"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            minHeight = dp(48)
            setPadding(dp(16), dp(12), dp(16), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
            setOnClickListener { openRewindTimeHolders() }
        }
        shieldManageBtn = manageBtn

        card.addView(badge)
        card.addView(title)
        card.addView(windowText)
        card.addView(unlockText)
        card.addView(homeBtn)
        card.addView(manageBtn)

        centerBox.addView(card)
        scrollWrapper.addView(centerBox)
        backdrop.addView(scrollWrapper)
        shieldView = backdrop
        applyShieldTheme()
    }

    private fun applyShieldTheme() {
        val dark = isDarkTheme()
        val amoled = isAmoledTheme()
        val sig = "$dark:$amoled"
        if (sig == lastShieldThemeSig) return
        lastShieldThemeSig = sig

        val backdrop = shieldView ?: return
        backdrop.setBackgroundColor(
            when {
                amoled -> Color.argb(248, 0, 0, 0)
                dark -> Color.argb(242, 11, 12, 14)
                else -> Color.argb(236, 240, 245, 252)
            }
        )

        shieldCardView?.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(28).toFloat()
            setColor(
                when {
                    amoled -> Color.parseColor("#0B0C0F")
                    dark -> Color.parseColor("#16181D")
                    else -> Color.parseColor("#FFFFFF")
                }
            )
            setStroke(
                dp(1),
                when {
                    amoled -> Color.argb(42, 255, 255, 255)
                    dark -> Color.argb(34, 255, 255, 255)
                    else -> Color.argb(32, 13, 23, 38)
                }
            )
        }

        shieldRuleBadgeView?.apply {
            setTextColor(Color.parseColor(if (dark) "#FB7185" else "#E11D48"))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(if (dark) Color.argb(40, 244, 67, 105) else Color.argb(24, 225, 29, 72))
                setStroke(dp(1), if (dark) Color.argb(80, 244, 67, 105) else Color.argb(56, 225, 29, 72))
            }
        }

        shieldTitleView?.setTextColor(Color.parseColor(if (dark) "#F4F4F5" else "#0D1726"))
        shieldWindowView?.setTextColor(Color.parseColor(if (dark) "#A1A1AA" else "#4E5E75"))
        shieldUnlockView?.setTextColor(Color.parseColor(if (dark) "#3B82F6" else "#0066E0"))
        shieldHomeBtn?.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(999).toFloat()
            setColor(Color.parseColor(if (dark) "#2563EB" else "#0066E0"))
        }
        shieldManageBtn?.setTextColor(Color.parseColor(if (dark) "#A1A1AA" else "#4E5E75"))
    }

    private fun showShield(appName: String, pkg: String, match: ActiveTimeHolderMatch) {
        if (shieldView == null) {
            buildShieldViews()
        }
        val view = shieldView ?: return
        val lp = shieldLayoutParams ?: return
        val wm = windowManager ?: return

        applyShieldTheme()
        activeBlockMatch = match
        activeBlockedPkg = pkg

        shieldRuleBadgeView?.text = "${match.rule.label.uppercase()} · TIME HOLDER"
        shieldTitleView?.text = "$appName is held right now"
        shieldWindowView?.text = "${match.windowFormatted} · ${TimeHolderDays.formatDays(match.rule.daysMask)}"
        shieldUnlockView?.text = match.unlocksAtFormatted

        if (!isShieldAttachedToWm) {
            view.visibility = View.VISIBLE
            view.alpha = 0f
            val added = runCatching { wm.addView(view, lp) }.isSuccess
            if (!added && useAccessibilityOverlay && lp.type != WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) {
                lp.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                if (runCatching { wm.addView(view, lp) }.isSuccess) {
                    isShieldAttachedToWm = true
                }
            } else if (added) {
                isShieldAttachedToWm = true
            }
            if (isShieldAttachedToWm) {
                isShieldVisible = true
                view.animate().cancel()
                view.animate()
                    .alpha(1f)
                    .setDuration(150L)
                    .setInterpolator(DecelerateInterpolator(1.4f))
                    .start()
                view.requestFocus()
            }
        } else if (!isShieldVisible || view.visibility != View.VISIBLE) {
            isShieldVisible = true
            view.visibility = View.VISIBLE
            view.alpha = 1f
            view.requestFocus()
        }
    }

    private fun hideShieldImmediately() {
        activeBlockMatch = null
        activeBlockedPkg = null
        isShieldVisible = false
        val view = shieldView ?: return
        view.animate().cancel()
        if (isShieldAttachedToWm) {
            runCatching { windowManager?.removeViewImmediate(view) }.onFailure {
                runCatching { windowManager?.removeView(view) }
            }
            isShieldAttachedToWm = false
        }
        view.visibility = View.GONE
    }

    private fun navigateToHome() {
        val blockedPkg = activeBlockedPkg
        homeExitCooldownPkg = blockedPkg
        homeExitCooldownUntilElapsedMs = SystemClock.elapsedRealtime() + 900L
        hideShieldImmediately()
        onShieldExitRequested?.invoke()
        val handledGlobally = onRequestHome?.invoke() == true
        if (!handledGlobally) {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(homeIntent) }
        }
    }

    private fun openRewindTimeHolders() {
        val blockedPkg = activeBlockedPkg
        homeExitCooldownPkg = blockedPkg
        homeExitCooldownUntilElapsedMs = SystemClock.elapsedRealtime() + 900L
        hideShieldImmediately()
        onShieldExitRequested?.invoke()
        val openIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { context.startActivity(openIntent) }
    }

    private fun resolveLabelQuick(pkg: String): String {
        return runCatching {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(info)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
        }.getOrDefault(pkg)
    }

    private fun clampPillIntoScreenBounds() {
        val container = rootView ?: return
        val lp = layoutParams ?: return
        val (curW, curH) = screenSizePx()
        val estW = container.width.takeIf { it > 0 } ?: dp(92)
        val estH = container.height.takeIf { it > 0 } ?: dp(36)
        lp.x = lp.x.coerceIn(dp(6), (curW - estW - dp(6)).coerceAtLeast(dp(6)))
        lp.y = lp.y.coerceIn(dp(28), (curH - estH - dp(44)).coerceAtLeast(dp(28)))
        if (isPillAttachedToWm) {
            runCatching { windowManager?.updateViewLayout(container, lp) }
        }
    }

    private fun snapToNearestEdge(view: View, lp: WindowManager.LayoutParams) {
        val (curW, _) = screenSizePx()
        val margin = dp(12)
        val mid = curW / 2
        val targetX = if (lp.x + view.width / 2 < mid) {
            margin
        } else {
            (curW - view.width - margin).coerceAtLeast(margin)
        }
        ValueAnimator.ofInt(lp.x, targetX).apply {
            duration = 220L
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { anim ->
                lp.x = anim.animatedValue as Int
                if (isPillAttachedToWm) {
                    runCatching { windowManager?.updateViewLayout(view, lp) }
                }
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
        container.setPadding(dp(13), dp(7), dp(13), dp(7))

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
            val (curW, curH) = screenSizePx()
            val estWidth = container.width.takeIf { it > 0 } ?: dp(92)
            when (currentPrefs.capsuleCorner) {
                CapsuleCorner.TOP_LEFT -> {
                    lp.x = dp(12)
                    lp.y = dp(96)
                }
                CapsuleCorner.TOP_RIGHT -> {
                    lp.x = (curW - estWidth - dp(12)).coerceAtLeast(dp(12))
                    lp.y = dp(96)
                }
                CapsuleCorner.BOTTOM_LEFT -> {
                    lp.x = dp(12)
                    lp.y = (curH - dp(190)).coerceAtLeast(dp(120))
                }
                CapsuleCorner.BOTTOM_RIGHT -> {
                    lp.x = (curW - estWidth - dp(12)).coerceAtLeast(dp(12))
                    lp.y = (curH - dp(190)).coerceAtLeast(dp(120))
                }
            }
        }
        if ((cornerChanged || flagsChanged) && isPillAttachedToWm) {
            runCatching { windowManager?.updateViewLayout(container, lp) }
        }
    }

    private fun shouldAutoHideOverlay(): Boolean {
        if (!currentPrefs.capsuleAutoHide) return false
        if (context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return true
        // When Accessibility is active, never read stale UsageStatsProvider capture/fullscreen flags
        if (!useAccessibilityOverlay) {
            val repo = (context.applicationContext as? RewindApplication)?.container?.repository
            if (repo?.isForegroundCaptureOrShadeActive() == true) return true
            if (repo?.isForegroundFullscreenPlayer() == true) return true
        }
        val am = context.getSystemService(AudioManager::class.java)
        if (am?.isMusicActive == true && context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return true
        val dm = context.getSystemService(DisplayManager::class.java)
        return dm?.displays?.any { d ->
            if (d.displayId == Display.DEFAULT_DISPLAY || d.state == Display.STATE_OFF) return@any false
            if ((d.flags and Display.FLAG_PRESENTATION) != 0) return@any false
            val lowerName = d.name?.lowercase().orEmpty()
            val isPhysicalOrSystemUi = lowerName.contains("built-in") ||
                lowerName.contains("cover") ||
                lowerName.contains("aod") ||
                lowerName.contains("edge")
            !isPhysicalOrSystemUi && (
                lowerName.contains("screenrecord") ||
                    lowerName.contains("screencapture") ||
                    lowerName.contains("screen_capture") ||
                    lowerName.contains("mediaprojection") ||
                    lowerName.contains("wifidisplay") ||
                    lowerName.contains("scrcpy") ||
                    lowerName.contains("cast") ||
                    lowerName.contains("mirror")
                )
        } == true
    }

    private fun showPillAnimated() {
        val container = rootView ?: return
        attachPillToWindowManager()
        if (isPillVisible && container.visibility == View.VISIBLE && container.alpha >= 0.99f) return
        isPillVisible = true
        val targetScale = currentPrefs.capsuleScale.coerceIn(0.85f, 1.2f)
        container.animate().cancel()
        if (container.visibility != View.VISIBLE) {
            container.alpha = 0f
            container.scaleX = targetScale * 0.88f
            container.scaleY = targetScale * 0.88f
            container.visibility = View.VISIBLE
        }
        container.animate()
            .alpha(1f)
            .scaleX(targetScale)
            .scaleY(targetScale)
            .setDuration(170L)
            .setInterpolator(DecelerateInterpolator(1.5f))
            .start()
        layoutParams?.let { lp ->
            if (isPillAttachedToWm) {
                runCatching { windowManager?.updateViewLayout(container, lp) }
            }
        }
    }

    private fun hidePillImmediately() {
        val container = rootView ?: return
        isPillVisible = false
        container.animate().cancel()
        container.alpha = 0f
        if (container.visibility != View.GONE) {
            container.visibility = View.GONE
        }
    }

    private fun refreshDisplay() {
        val active = activeApp ?: return
        val repo = (context.applicationContext as? RewindApplication)?.container?.repository
        val liveSnap = repo?.liveSessionTracker?.activeSessionFlow?.value
        val useLiveStateFlow = liveSnap != null &&
            liveSnap.isAccessibilityTracking &&
            liveSnap.packageName == active.packageName &&
            !currentPrefs.demoModeEnabled

        val sessionSeconds: Long
        val totalSeconds: Long
        if (useLiveStateFlow && liveSnap != null) {
            val nowMs = System.currentTimeMillis()
            sessionSeconds = liveSnap.currentSessionElapsedSeconds(nowMs)
            totalSeconds = liveSnap.todayTotalSeconds(nowMs)
        } else {
            val extraSec = elapsedExtraSeconds[active.packageName] ?: 0L
            val baseSec = if (!currentPrefs.demoModeEnabled && liveSyncedTodaySeconds.containsKey(active.packageName)) {
                liveSyncedTodaySeconds[active.packageName] ?: 0L
            } else {
                (usageByPackage[active.packageName] ?: 0) * 60L
            }
            totalSeconds = baseSec + extraSec
            sessionSeconds = if (sessionStartElapsedMs > 0L) {
                ((SystemClock.elapsedRealtime() - sessionStartElapsedMs) / 1000L).coerceAtLeast(0L)
            } else 0L
        }
        val totalMin = totalSeconds / 60f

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
            else -> Color.argb(alpha, 250, 252, 255)
        }
        val borderColor = when {
            amoled -> Color.argb(60, 255, 255, 255)
            dark -> Color.argb(46, 255, 255, 255)
            else -> Color.argb(48, 0, 102, 224)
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

    private data class ObservedServiceState(
        val apps: List<AppMeta>,
        val todayUsage: Map<String, Int>,
        val prefs: UserPreferences,
        val holders: List<TimeHolderRule>
    )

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
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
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
