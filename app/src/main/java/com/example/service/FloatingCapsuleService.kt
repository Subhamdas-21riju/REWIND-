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
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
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
import kotlin.math.abs

class FloatingCapsuleService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var dotView: View? = null
    private var timerView: TextView? = null
    private var appLabelView: TextView? = null
    private var expandedPanel: LinearLayout? = null
    private var statusBadgeView: TextView? = null
    private var openBtnView: TextView? = null
    private var hideBtnView: TextView? = null

    private var pinnedApps: List<AppMeta> = emptyList()
    private var usageByPackage: Map<String, Int> = emptyMap()
    private var currentPrefs: UserPreferences = UserPreferences()
    private var activeApp: AppMeta? = null
    private var isExpanded = false
    private var isPillVisible = false
    private var isScreenInteractive = true
    private var lastAppliedCorner: CapsuleCorner? = null
    private var lastDateKey: String = DateUtil.todayKey()

    // Session & today's live tracking anchored to elapsedRealtime to avoid drift
    private val elapsedExtraSeconds = mutableMapOf<String, Long>()
    private var sessionStartElapsedMs: Long = 0L
    private var lastTickElapsedMs: Long = 0L
    private var previousTimerMode: PillTimerMode? = null
    private var activeTrackedPackage: String? = null

    private var tickJob: Job? = null
    private var observerJob: Job? = null
    private var screenReceiverRegistered = false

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
                        evaluateForegroundNow()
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

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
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

    private fun isDarkTheme(): Boolean {
        return when (currentPrefs.themePreference) {
            ThemePreference.DARK -> true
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
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dm.widthPixels - dp(96) - marginPx
            y = dp(200)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                blurBehindRadius = dp(12)
            }
        }
        layoutParams = lp

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // Hidden by default so the pill never flashes until an enabled app is open
            visibility = View.GONE
            background = createPillBackground(dark = isDarkTheme(), alpha = 224, expanded = false)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            elevation = dp(6).toFloat()
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val dot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                marginEnd = dp(7)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#16A34A"))
            }
        }
        dotView = dot

        val timer = TextView(this).apply {
            text = "00:00"
            setTextColor(Color.parseColor("#F3F5F8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            fontFeatureSettings = "tnum"
            includeFontPadding = false
        }
        timerView = timer

        val appLbl = TextView(this).apply {
            text = ""
            setTextColor(Color.parseColor("#9BA4B2"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            visibility = View.GONE
            setPadding(dp(8), 0, 0, 0)
            includeFontPadding = false
        }
        appLabelView = appLbl

        headerRow.addView(dot)
        headerRow.addView(timer)
        headerRow.addView(appLbl)
        container.addView(headerRow)

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(8), 0, dp(2))
        }

        val badge = TextView(this).apply {
            text = "Session"
            setTextColor(Color.parseColor("#9BA4B2"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, 0, 0, dp(8))
            includeFontPadding = false
        }
        statusBadgeView = badge
        panel.addView(badge)

        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val openBtn = createPillButton("Open") {
            val openIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            runCatching { startActivity(openIntent) }
            collapseExpanded()
        }
        val hideBtn = createPillButton("Hide") {
            val app = application as? RewindApplication
            serviceScope.launch { app?.container?.repository?.setCapsuleEnabled(false) }
            stopSelf()
        }
        openBtnView = openBtn
        hideBtnView = hideBtn
        actionsRow.addView(openBtn)
        actionsRow.addView(hideBtn)
        panel.addView(actionsRow)

        expandedPanel = panel
        container.addView(panel)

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
                    currentLp.x = (origX + dx).coerceIn(
                        dp(6),
                        dm.widthPixels - container.width.coerceAtLeast(dp(72)) - dp(6)
                    )
                    currentLp.y = (origY + dy).coerceIn(
                        dp(24),
                        dm.heightPixels - container.height.coerceAtLeast(dp(36)) - dp(40)
                    )
                    runCatching { windowManager?.updateViewLayout(container, currentLp) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        toggleExpanded()
                    } else {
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

    private fun createPillButton(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(11), dp(5), dp(11), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) }
            setOnClickListener { onClick() }
        }
    }

    private fun toggleExpanded() {
        isExpanded = !isExpanded
        expandedPanel?.visibility = if (isExpanded) View.VISIBLE else View.GONE
        appLabelView?.visibility = if (isExpanded) View.VISIBLE else View.GONE
        applyVisualPreferences(forceCorner = false)
        val targetScale = currentPrefs.capsuleScale.coerceIn(0.85f, 1.2f)
        rootView?.let { v ->
            v.animate()
                .scaleX(targetScale * 1.04f).scaleY(targetScale * 1.04f)
                .setDuration(85L)
                .withEndAction {
                    v.animate().scaleX(targetScale).scaleY(targetScale).setDuration(140L).start()
                }.start()
        }
        refreshDisplay()
    }

    private fun collapseExpanded() {
        if (!isExpanded) return
        isExpanded = false
        expandedPanel?.visibility = View.GONE
        appLabelView?.visibility = View.GONE
        applyVisualPreferences(forceCorner = false)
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
                // Strict allowlist: ONLY apps explicitly pinned/enabled for Pop Timer Pill
                val pinned = apps.filter { it.isPinnedToCapsule }
                val todayMap = usage.filter { it.dateKey == today }.associate { it.packageName to it.minutes }
                Triple(pinned, todayMap, prefs)
            }.collect { (pinned, todayMap, prefs) ->
                val todayKey = DateUtil.todayKey()
                if (todayKey != lastDateKey) {
                    lastDateKey = todayKey
                    elapsedExtraSeconds.clear()
                }

                val modeChangedToSession =
                    previousTimerMode != null &&
                        previousTimerMode != prefs.capsuleTimerMode &&
                        prefs.capsuleTimerMode == PillTimerMode.CURRENT_SESSION
                previousTimerMode = prefs.capsuleTimerMode

                pinnedApps = pinned
                usageByPackage = todayMap
                currentPrefs = prefs

                if (modeChangedToSession && activeTrackedPackage != null) {
                    sessionStartElapsedMs = SystemClock.elapsedRealtime()
                }

                // If the currently active app was unpinned, hide immediately
                val stillEnabled = activeTrackedPackage?.let { pkg -> pinnedApps.firstOrNull { it.packageName == pkg } }
                if (activeTrackedPackage != null && stillEnabled == null) {
                    clearActiveSession(hideImmediately = true)
                } else if (stillEnabled != null) {
                    activeApp = stillEnabled
                }

                applyVisualPreferences(forceCorner = false)
                evaluateForegroundNow()
            }
        }
    }

    private fun applyVisualPreferences(forceCorner: Boolean) {
        val container = rootView ?: return
        val dark = isDarkTheme()
        val alphaInt = (currentPrefs.capsuleOpacity.coerceIn(0.5f, 1f) * 255).toInt()
        container.background = createPillBackground(dark = dark, alpha = alphaInt, expanded = isExpanded)
        if (isExpanded) {
            container.setPadding(dp(12), dp(10), dp(12), dp(10))
        } else {
            container.setPadding(dp(12), dp(6), dp(12), dp(6))
        }

        val primaryTextColor = if (dark) Color.parseColor("#F3F5F8") else Color.parseColor("#14171C")
        val secondaryTextColor = if (dark) Color.parseColor("#9BA4B2") else Color.parseColor("#5D6673")
        val buttonBgColor = if (dark) Color.parseColor("#2A2E38") else Color.parseColor("#EBEFF4")

        timerView?.setTextColor(primaryTextColor)
        appLabelView?.setTextColor(secondaryTextColor)
        statusBadgeView?.setTextColor(secondaryTextColor)

        listOfNotNull(openBtnView, hideBtnView).forEach { btn ->
            btn.setTextColor(primaryTextColor)
            btn.background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(buttonBgColor)
            }
        }

        val targetScale = currentPrefs.capsuleScale.coerceIn(0.85f, 1.2f)
        if (isPillVisible) {
            container.scaleX = targetScale
            container.scaleY = targetScale
        }

        val lp = layoutParams ?: return
        // Only snap to default corner on initial placement or when the user changes the corner setting
        if (forceCorner || lastAppliedCorner != currentPrefs.capsuleCorner) {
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
        runCatching { windowManager?.updateViewLayout(container, lp) }
    }

    private fun startWatcher() {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            while (isActive) {
                if (isScreenInteractive) {
                    evaluateForegroundNow()
                } else {
                    clearActiveSession(hideImmediately = true)
                }
                delay(750L)
            }
        }
    }

    private fun evaluateForegroundNow() {
        val repo = (application as? RewindApplication)?.container?.repository ?: return
        if (!isScreenInteractive || !checkDeviceUnlockedAndAwake() || pinnedApps.isEmpty()) {
            clearActiveSession(hideImmediately = true)
            return
        }

        val fg = repo.getForegroundPackage(currentPrefs.demoModeEnabled)
        // Never show the floating pill over REWIND itself
        val matchedApp = if (fg != null && fg != packageName) {
            pinnedApps.firstOrNull { it.packageName == fg }
        } else {
            null
        }

        if (matchedApp == null) {
            // Leaving enabled app -> immediately hide & reset session counter for next reopen
            clearActiveSession(hideImmediately = true)
            return
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        if (activeTrackedPackage != matchedApp.packageName) {
            // Fresh open of an enabled app -> reset session timer immediately to 00:00
            activeTrackedPackage = matchedApp.packageName
            activeApp = matchedApp
            sessionStartElapsedMs = nowElapsed
            lastTickElapsedMs = nowElapsed
            collapseExpanded()
            refreshDisplay()
            showPillAnimated()
        } else {
            activeApp = matchedApp
            val deltaSec = (nowElapsed - lastTickElapsedMs) / 1000L
            if (deltaSec >= 1L) {
                elapsedExtraSeconds[matchedApp.packageName] =
                    (elapsedExtraSeconds[matchedApp.packageName] ?: 0L) + deltaSec
                lastTickElapsedMs += deltaSec * 1000L
            }
            refreshDisplay()
            if (!isPillVisible) {
                showPillAnimated()
            }
        }
    }

    private fun clearActiveSession(hideImmediately: Boolean) {
        activeTrackedPackage = null
        activeApp = null
        sessionStartElapsedMs = 0L
        lastTickElapsedMs = 0L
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
        collapseExpanded()
        isPillVisible = false
        container.animate().cancel()
        if (container.visibility != View.GONE) {
            container.visibility = View.GONE
        }
    }

    private fun refreshDisplay() {
        val active = activeApp ?: return
        val baseMin = usageByPackage[active.packageName] ?: 0
        val extraSec = elapsedExtraSeconds[active.packageName] ?: 0L
        val totalSeconds = baseMin * 60L + extraSec
        val totalMin = totalSeconds / 60f

        val sessionSeconds = if (sessionStartElapsedMs > 0L) {
            ((SystemClock.elapsedRealtime() - sessionStartElapsedMs) / 1000L).coerceAtLeast(0L)
        } else {
            0L
        }

        timerView?.text = when (currentPrefs.capsuleTimerMode) {
            PillTimerMode.CURRENT_SESSION -> DurationFormatter.formatSessionSeconds(sessionSeconds)
            PillTimerMode.TODAYS_TOTAL -> DurationFormatter.formatTimerSeconds(totalSeconds)
        }
        appLabelView?.text = active.appName

        val (health, label) = UsageAggregator.capsuleHealth(totalMin, active.dailyLimitMinutes)
        val dotColor = when (health) {
            CapsuleHealth.TRACKING -> Color.parseColor("#2563EB")
            CapsuleHealth.SAFE -> Color.parseColor("#16A34A")
            CapsuleHealth.APPROACHING -> Color.parseColor("#CA8A04")
            CapsuleHealth.NEAR_LIMIT -> Color.parseColor("#EA580C")
            CapsuleHealth.EXCEEDED -> Color.parseColor("#DC2626")
        }
        (dotView?.background as? GradientDrawable)?.setColor(dotColor)

        val modeTag = when (currentPrefs.capsuleTimerMode) {
            PillTimerMode.CURRENT_SESSION -> "Session"
            PillTimerMode.TODAYS_TOTAL -> "Today"
        }
        val capText = if (active.dailyLimitMinutes > 0) {
            "Cap ${DurationFormatter.formatMinutes(active.dailyLimitMinutes)}"
        } else {
            "No limit"
        }
        statusBadgeView?.text = "$modeTag · $label · $capText"
    }

    private fun createPillBackground(dark: Boolean, alpha: Int, expanded: Boolean): GradientDrawable {
        val bgColor = if (dark) {
            Color.argb(alpha, 23, 25, 30) // OLED charcoal smoked glass matching screenshot
        } else {
            Color.argb(alpha, 255, 255, 255) // Frosted One UI white glass
        }
        val borderColor = if (dark) {
            Color.argb(38, 255, 255, 255)
        } else {
            Color.argb(32, 20, 23, 28)
        }
        val cornerPx = if (expanded) dp(18).toFloat() else dp(999).toFloat()
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = cornerPx
            setColor(bgColor)
            setStroke(dp(1), borderColor)
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    override fun onDestroy() {
        tickJob?.cancel()
        observerJob?.cancel()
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, FloatingCapsuleService::class.java))
            }
        }
    }
}
