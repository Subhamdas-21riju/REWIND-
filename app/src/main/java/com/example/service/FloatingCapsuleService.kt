package com.example.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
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
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

class FloatingCapsuleService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var dotView: View? = null
    private var timerView: TextView? = null

    private var pinnedApps: List<AppMeta> = emptyList()
    private var usageByPackage: Map<String, Int> = emptyMap()
    private var currentPrefs: UserPreferences = UserPreferences()
    private var activeApp: AppMeta? = null
    private var isPillVisible = false
    private var isScreenInteractive = true
    private var lastAppliedCorner: CapsuleCorner? = null
    private var lastDateKey: String = DateUtil.todayKey()
    private var lastVisualSignature: String? = null
    private var lastTimerText: String? = null
    private var lastDotColor: Int? = null

    // Session & today's live tracking anchored to elapsedRealtime to avoid drift
    private val elapsedExtraSeconds = mutableMapOf<String, Long>()
    private val liveSyncedTodaySeconds = mutableMapOf<String, Long>()
    private val liveSyncedAtElapsedMs = mutableMapOf<String, Long>()
    private var sessionStartElapsedMs: Long = 0L
    private var lastTickElapsedMs: Long = 0L
    private var lastMatchedForegroundMs: Long = 0L
    private var previousTimerMode: PillTimerMode? = null
    private var activeTrackedPackage: String? = null

    private var tickJob: Job? = null
    private var observerJob: Job? = null
    private var screenReceiverRegistered = false
    private var displayListenerRegistered = false

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {
            serviceScope.launch { evaluateForegroundAsync() }
        }

        override fun onDisplayChanged(displayId: Int) {
            serviceScope.launch { evaluateForegroundAsync() }
        }

        override fun onDisplayRemoved(displayId: Int) {
            serviceScope.launch { evaluateForegroundAsync() }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    clearActiveSession(hideImmediately = true)
                    (application as? RewindApplication)?.container?.repository?.resetForegroundTracking()
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = checkDeviceUnlockedAndAwake()
                    if (isScreenInteractive) {
                        serviceScope.launch { evaluateForegroundAsync() }
                    }
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        startAsForeground()
        if (rootView == null) {
            isScreenInteractive = checkDeviceUnlockedAndAwake()
            registerScreenReceiver()
            registerDisplayWatcher()
            createOverlay()
            observeState()
            startWatcher()
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyVisualPreferences(forceCorner = false)
        refreshDisplay()
        serviceScope.launch { evaluateForegroundAsync() }
    }

    private fun registerDisplayWatcher() {
        if (displayListenerRegistered) return
        val dm = getSystemService(DisplayManager::class.java) ?: return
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
        registerReceiver(screenReceiver, filter)
        screenReceiverRegistered = true
    }

    private fun checkDeviceUnlockedAndAwake(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        val awake = pm?.isInteractive ?: true
        if (!awake) return false
        val km = getSystemService(KeyguardManager::class.java)
        return km?.isKeyguardLocked != true
    }

    private fun startAsForeground() {
        createNotificationChannel()
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, FloatingCapsuleService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.capsule_notification_title))
            .setContentText(getString(R.string.capsule_notification_text))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .addAction(0, "Hide", stopIntent)
            .build()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIF_ID, notification)
            }
        }.onFailure {
            stopSelf()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.capsule_notification_channel),
                NotificationManager.IMPORTANCE_LOW
            )
            nm?.createNotificationChannel(channel)
        }
    }

    private fun isAmoledTheme(): Boolean = currentPrefs.themePreference == ThemePreference.AMOLED

    private fun isDarkTheme(): Boolean {
        return when (currentPrefs.themePreference) {
            ThemePreference.DARK, ThemePreference.AMOLED -> true
            ThemePreference.LIGHT -> false
            ThemePreference.SYSTEM -> {
                val mode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                mode == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createOverlay() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val dm = resources.displayMetrics
        val marginPx = dp(12)
        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            baseFlags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dm.widthPixels - dp(96) - marginPx
            y = dp(200)
        }
        layoutParams = lp

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            // Hidden by default until an enabled app opens; stays compact with zero tap expansion
            visibility = View.GONE
            background = createPillBackground(dark = isDarkTheme(), alpha = 236)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            elevation = dp(6).toFloat()
        }

        val dot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                marginEnd = dp(7)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#0F9D76"))
            }
        }
        dotView = dot

        val timer = TextView(this).apply {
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
                    // Tapping does nothing (stays compact with no expansion or reaction); dragging snaps to nearest edge
                    if (moved) {
                        snapToNearestEdge(container, currentLp)
                    }
                    true
                }
                else -> false
            }
        }

        rootView = container
        runCatching { windowManager?.addView(container, lp) }
    }

    private fun snapToNearestEdge(view: View, lp: WindowManager.LayoutParams) {
        val dm = resources.displayMetrics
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

    private fun observeState() {
        val repo = (application as? RewindApplication)?.container?.repository ?: return
        observerJob = serviceScope.launch {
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
                    stopSelf()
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
                evaluateForegroundAsync()
            }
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
        if (flagsChanged) {
            lp.flags = desiredFlags
        }
        if (cornerChanged) {
            lastAppliedCorner = currentPrefs.capsuleCorner
            val dm = resources.displayMetrics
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
        if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return true
        val repo = (application as? RewindApplication)?.container?.repository
        if (repo?.isForegroundCaptureOrShadeActive() == true) return true
        if (repo?.isForegroundFullscreenPlayer() == true) return true
        val am = getSystemService(AudioManager::class.java)
        if (am?.isMusicActive == true && resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return true
        val dm = getSystemService(DisplayManager::class.java)
        val hasCaptureDisplay = dm?.displays?.any { d ->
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
        return hasCaptureDisplay
    }

    private fun startWatcher() {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            while (isActive) {
                if (isScreenInteractive) {
                    evaluateForegroundAsync()
                } else {
                    clearActiveSession(hideImmediately = true)
                }
                delay(650L)
            }
        }
    }

    private suspend fun evaluateForegroundAsync() {
        val repo = (application as? RewindApplication)?.container?.repository ?: return
        if (!isScreenInteractive || !checkDeviceUnlockedAndAwake() || pinnedApps.isEmpty()) {
            clearActiveSession(hideImmediately = true)
            return
        }

        val demoMode = currentPrefs.demoModeEnabled
        val fg = withContext(Dispatchers.IO) {
            repo.getForegroundPackage(demoMode)
        }

        // Hide immediately when user opens REWIND itself
        if (fg == packageName) {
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
            if (shouldAutoHideOverlay()) {
                hidePillImmediately()
                return
            }
            // Brief 1.6s grace period prevents transient overlays/popups from hiding an active pill
            val shouldKeepTransient = activeTrackedPackage != null &&
                (nowElapsed - lastMatchedForegroundMs) < 1_600L
            if (shouldKeepTransient) {
                refreshDisplay()
            } else {
                clearActiveSession(hideImmediately = true)
            }
            return
        }

        lastMatchedForegroundMs = nowElapsed
        val isNewPackage = activeTrackedPackage != matchedApp.packageName
        val lastLiveSync = liveSyncedAtElapsedMs[matchedApp.packageName] ?: 0L
        if (isNewPackage || nowElapsed - lastLiveSync >= 12_000L) {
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

        val autoHidden = shouldAutoHideOverlay()
        if (isNewPackage) {
            activeTrackedPackage = matchedApp.packageName
            activeApp = matchedApp
            sessionStartElapsedMs = nowElapsed
            lastTickElapsedMs = SystemClock.elapsedRealtime()
            refreshDisplay()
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
            if (autoHidden) {
                hidePillImmediately()
            } else if (!isPillVisible) {
                showPillAnimated()
            }
        }
    }

    private fun clearActiveSession(hideImmediately: Boolean) {
        activeTrackedPackage = null
        activeApp = null
        sessionStartElapsedMs = 0L
        lastTickElapsedMs = 0L
        lastMatchedForegroundMs = 0L
        if (hideImmediately) {
            hidePillImmediately()
        }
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
        } else {
            0L
        }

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
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    override fun onDestroy() {
        tickJob?.cancel()
        observerJob?.cancel()
        if (displayListenerRegistered) {
            runCatching { getSystemService(DisplayManager::class.java)?.unregisterDisplayListener(displayListener) }
            displayListenerRegistered = false
        }
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            screenReceiverRegistered = false
        }
        rootView?.let { runCatching { windowManager?.removeView(it) } }
        rootView = null
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "rewind_floating_capsule"
        const val NOTIF_ID = 4109
        const val ACTION_STOP = "com.example.action.STOP_CAPSULE"

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, FloatingCapsuleService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, FloatingCapsuleService::class.java))
            }
        }
    }
}
