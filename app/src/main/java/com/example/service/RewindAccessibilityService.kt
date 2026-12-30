package com.example.service

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.PowerManager
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import com.example.RewindApplication
import com.example.domain.UsageSessionSplitter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Real-time Accessibility foreground tracker & overlay host.
 *
 * - Listens to TYPE_WINDOW_STATE_CHANGED to detect exact foreground app switches.
 * - Filters out SystemUI, keyboards, permission prompts, and transient overlays so active sessions stay unbroken.
 * - Immediately closes & persists sessions (split across 00:00 midnight) on app switch, Home return,
 *   or ACTION_SCREEN_OFF / lock screen.
 * - Shows Pop Timer Pill + active notification ONLY while an enabled (pinned) app is foregrounded,
 *   and clears both immediately upon leaving, locking, or returning Home.
 * - Enforces Time Holders immediately and uses GLOBAL_ACTION_HOME for instant glitch-free blocking exits.
 */
class RewindAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: CapsuleOverlayController? = null
    private var activeTickJob: Job? = null
    private var overlayEvalJob: Job? = null

    private var activePackage: String? = null
    private var activeAppName: String? = null
    private var activeSessionStartMs: Long = 0L

    private val labelCache = ConcurrentHashMap<String, String>()
    @Volatile
    private var cachedLauncherPackages: Set<String> = emptySet()
    @Volatile
    private var cachedImePackages: Set<String> = emptySet()
    private var screenReceiverRegistered = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    val now = System.currentTimeMillis()
                    overlayEvalJob?.cancel()
                    closeActiveSession(now)
                    stopTickJob()
                    controller?.clearActiveSession(hideImmediately = true)
                    CapsuleOverlayController.cancelNotification(this@RewindAccessibilityService)
                }
                Intent.ACTION_USER_PRESENT,
                Intent.ACTION_SCREEN_ON -> {
                    if (!isDeviceAwakeAndUnlocked()) {
                        overlayEvalJob?.cancel()
                        closeActiveSession(System.currentTimeMillis())
                        stopTickJob()
                        controller?.clearActiveSession(hideImmediately = true)
                        CapsuleOverlayController.cancelNotification(this@RewindAccessibilityService)
                    } else {
                        controller?.onAutoHideConditionChanged()
                        val currentPkg = activePackage
                        if (currentPkg != null) {
                            launchOverlayEval(currentPkg)
                        } else {
                            probeForegroundFallbackAndSync()
                        }
                    }
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isConnected = true
        FloatingCapsuleService.stop(this)
        refreshPackageCaches()
        registerScreenStateReceiver()

        val container = (application as? RewindApplication)?.container
        container?.repository?.resetForegroundTracking()
        container?.liveSessionTracker?.setAccessibilityTracking(true)

        val hideIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, RewindAccessibilityService::class.java).apply { action = ACTION_DISMISS_SESSION },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val ctrl = CapsuleOverlayController(
            context = this,
            overlayWindowType = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            useAccessibilityOverlay = true,
            scope = serviceScope,
            buildHidePendingIntent = { hideIntent },
            onActiveNotification = { _, notification ->
                runCatching {
                    CapsuleOverlayController.ensureNotificationChannel(this)
                    getSystemService(NotificationManager::class.java)?.notify(
                        CapsuleOverlayController.NOTIF_ID,
                        notification
                    )
                }
            },
            onClearNotification = {
                if (controller?.hasEnabledTimeHolders() != true) {
                    stopTickJob()
                }
                CapsuleOverlayController.cancelNotification(this)
            },
            onDisabledOrStopped = {
                stopTickJob()
                CapsuleOverlayController.cancelNotification(this)
            }
        )
        ctrl.onRequestHome = {
            runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }.getOrDefault(false)
        }
        ctrl.onShieldExitRequested = {
            closeActiveSession(System.currentTimeMillis())
        }
        ctrl.onStateUpdatedCallback = {
            val targetPkg = activePackage
            if (!targetPkg.isNullOrBlank() && isDeviceAwakeAndUnlocked()) {
                launchOverlayEval(targetPkg)
            } else if (targetPkg == null && isDeviceAwakeAndUnlocked()) {
                probeForegroundFallbackAndSync()
            } else {
                launchClearOverlay()
            }
        }
        ctrl.attach()
        controller = ctrl
        CapsuleOverlayController.cancelNotification(this)
        if (isDeviceAwakeAndUnlocked()) {
            probeForegroundFallbackAndSync()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISMISS_SESSION) {
            controller?.dismissCurrentSession()
            if (controller?.hasEnabledTimeHolders() != true) {
                stopTickJob()
            }
            CapsuleOverlayController.cancelNotification(this)
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        controller?.onConfigurationChanged()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return
        val cls = event.className?.toString()
        val now = System.currentTimeMillis()
        val ctrl = controller

        // 1. Screenshot / Screen-recording capture UI -> hide pill briefly without ending app session
        if (isCapturePackage(pkg, cls)) {
            if (ctrl?.hasActiveApp() == true && activePackage != null) {
                val trackedPkg = activePackage
                overlayEvalJob?.cancel()
                overlayEvalJob = serviceScope.launch {
                    ctrl.evaluateObservedPackage(trackedPkg, forceCaptureHidden = true, allowTransientGrace = false)
                }
            }
            return
        }

        // 2. Ignore SystemUI shade, keyboards, permission prompts, biometrics & transient overlays
        if (UsageSessionSplitter.isTransientOverlayOrKeyboard(pkg, cls, cachedImePackages)) {
            return
        }

        // 3. If screen is off or locked, stop any running session cleanly
        if (!isDeviceAwakeAndUnlocked()) {
            overlayEvalJob?.cancel()
            closeActiveSession(now)
            stopTickJob()
            ctrl?.clearActiveSession(hideImmediately = true)
            CapsuleOverlayController.cancelNotification(this)
            return
        }

        // 4. Returning to Home/Launcher closes the foreground app session and clears pill + notification immediately
        if (pkg in cachedLauncherPackages) {
            closeActiveSession(now)
            stopTickJob()
            launchClearOverlay()
            return
        }

        // 5. Real foreground app change
        if (pkg != activePackage) {
            closeActiveSession(now)
            startNewSession(pkg, now)
        } else if (activeSessionStartMs == 0L) {
            startNewSession(pkg, now)
        }

        launchOverlayEval(pkg)
    }

    private fun launchOverlayEval(pkg: String) {
        overlayEvalJob?.cancel()
        overlayEvalJob = serviceScope.launch {
            evaluatePackageOverlay(pkg)
        }
    }

    private fun launchClearOverlay() {
        overlayEvalJob?.cancel()
        overlayEvalJob = serviceScope.launch {
            controller?.evaluateObservedPackage(null, forceCaptureHidden = false, allowTransientGrace = false)
        }
    }

    private fun probeForegroundFallbackAndSync() {
        val container = (application as? RewindApplication)?.container ?: return
        val repo = container.repository
        overlayEvalJob?.cancel()
        overlayEvalJob = serviceScope.launch {
            val fg = withContext(Dispatchers.IO) {
                val ctrl = controller
                repo.getForegroundPackage(ctrl?.currentPrefs?.demoModeEnabled == true)
            }
            // Only seed if Accessibility hasn't already received a direct foreground event while probing
            if (activePackage == null && !fg.isNullOrBlank() && fg !in cachedLauncherPackages && isDeviceAwakeAndUnlocked()) {
                startNewSession(fg, System.currentTimeMillis())
                evaluatePackageOverlay(fg)
            } else if (activePackage == null) {
                controller?.evaluateObservedPackage(null, forceCaptureHidden = false, allowTransientGrace = false)
            }
        }
    }

    private fun startNewSession(pkg: String, startMs: Long) {
        val appName = resolvePackageLabel(pkg)
        activePackage = pkg
        activeAppName = appName
        activeSessionStartMs = startMs

        val app = application as? RewindApplication ?: return
        val repo = app.container.repository
        val limitMin = controller?.allAppsByPackage?.get(pkg)?.dailyLimitMinutes ?: 0

        repo.liveSessionTracker.startSession(
            packageName = pkg,
            appName = appName,
            sessionStartTimeMs = startMs,
            baseTodayDurationMs = 0L,
            dailyLimitMinutes = limitMin,
            isAccessibilityTracking = true
        )

        serviceScope.launch {
            val baseTodayMs = repo.getTodayPackageDurationMs(pkg)
            if (activePackage == pkg) {
                repo.liveSessionTracker.updateBaseDuration(
                    packageName = pkg,
                    baseTodayDurationMs = baseTodayMs,
                    dailyLimitMinutes = controller?.allAppsByPackage?.get(pkg)?.dailyLimitMinutes ?: limitMin
                )
                controller?.refreshActiveTick()
            }
        }
    }

    private fun closeActiveSession(endMs: Long) {
        val pkg = activePackage
        val name = activeAppName
        val startMs = activeSessionStartMs

        activePackage = null
        activeAppName = null
        activeSessionStartMs = 0L

        val container = (application as? RewindApplication)?.container
        container?.liveSessionTracker?.stopSession(keepAccessibilityFlag = isConnected)

        if (pkg != null && startMs > 0L && endMs > startMs) {
            val repo = container?.repository ?: return
            serviceScope.launch(NonCancellable) {
                repo.recordAccessibilitySession(
                    packageName = pkg,
                    appName = name ?: pkg,
                    startTimeMs = startMs,
                    endTimeMs = endMs
                )
            }
        }
    }

    private suspend fun evaluatePackageOverlay(pkg: String) {
        val ctrl = controller ?: return
        ctrl.evaluateObservedPackage(pkg, forceCaptureHidden = false, allowTransientGrace = false)
        if (ctrl.hasActiveApp() || (ctrl.hasEnabledTimeHolders() && isDeviceAwakeAndUnlocked() && pkg != packageName)) {
            ensureTickJobRunning()
        } else {
            stopTickJob()
        }
    }

    private fun ensureTickJobRunning() {
        if (activeTickJob?.isActive == true) return
        activeTickJob = serviceScope.launch {
            while (isActive) {
                delay(800L)
                val ctrl = controller ?: break
                if (!isDeviceAwakeAndUnlocked()) {
                    closeActiveSession(System.currentTimeMillis())
                    ctrl.clearActiveSession(hideImmediately = true)
                    break
                }
                val currentPkg = activePackage
                if (currentPkg == null || currentPkg in cachedLauncherPackages) {
                    ctrl.evaluateObservedPackage(null, forceCaptureHidden = false, allowTransientGrace = false)
                    break
                }
                val watchHolders = ctrl.hasEnabledTimeHolders() && currentPkg != packageName
                if (!ctrl.hasActiveApp() && !watchHolders) break

                if (ctrl.hasActiveApp()) {
                    ctrl.refreshActiveTick()
                }
                if (watchHolders) {
                    ctrl.evaluateObservedPackage(currentPkg, forceCaptureHidden = false, allowTransientGrace = false)
                }
            }
        }
    }

    private fun stopTickJob() {
        activeTickJob?.cancel()
        activeTickJob = null
    }

    private fun isDeviceAwakeAndUnlocked(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        val awake = pm?.isInteractive ?: true
        if (!awake) return false
        val km = getSystemService(KeyguardManager::class.java)
        return km?.isKeyguardLocked != true
    }

    private fun registerScreenStateReceiver() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenReceiver, filter)
        screenReceiverRegistered = true
    }

    private fun unregisterScreenStateReceiver() {
        if (!screenReceiverRegistered) return
        runCatching { unregisterReceiver(screenReceiver) }
        screenReceiverRegistered = false
    }

    private fun refreshPackageCaches() {
        serviceScope.launch(Dispatchers.IO) {
            val pm = packageManager
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val homeInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(homeIntent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(homeIntent, 0)
            }
            cachedLauncherPackages = homeInfos.mapNotNull { it.activityInfo?.packageName }.toSet()

            val imm = getSystemService(InputMethodManager::class.java)
            cachedImePackages = imm?.enabledInputMethodList?.map { it.packageName }.orEmpty().toSet()
        }
    }

    private fun resolvePackageLabel(pkg: String): String {
        if (pkg == packageName) return "REWIND"
        controller?.allAppsByPackage?.get(pkg)?.appName?.let { return it }
        labelCache[pkg]?.let { return it }
        return runCatching {
            val pm = packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(pkg, 0)
            }
            (pm.getApplicationLabel(info).toString().takeIf { it.isNotBlank() } ?: pkg).also {
                labelCache[pkg] = it
            }
        }.getOrDefault(pkg)
    }

    private fun isCapturePackage(pkg: String, cls: String?): Boolean {
        val lowerPkg = pkg.lowercase()
        val lowerCls = cls?.lowercase().orEmpty()
        return lowerPkg.contains("screenshot") ||
            lowerPkg.contains("smartcapture") ||
            lowerPkg.contains("screenrecord") ||
            lowerCls.contains("screenshot") ||
            lowerCls.contains("smartcapture") ||
            lowerCls.contains("screenrecord") ||
            lowerCls.contains("mediaprojection")
    }

    override fun onInterrupt() {
        overlayEvalJob?.cancel()
        closeActiveSession(System.currentTimeMillis())
        stopTickJob()
        controller?.clearActiveSession(hideImmediately = true)
        CapsuleOverlayController.cancelNotification(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        isConnected = false
        overlayEvalJob?.cancel()
        closeActiveSession(System.currentTimeMillis())
        (application as? RewindApplication)?.container?.liveSessionTracker
            ?.setAccessibilityTracking(false)
        stopTickJob()
        unregisterScreenStateReceiver()
        controller?.detach()
        controller = null
        CapsuleOverlayController.cancelNotification(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        isConnected = false
        overlayEvalJob?.cancel()
        closeActiveSession(System.currentTimeMillis())
        (application as? RewindApplication)?.container?.liveSessionTracker
            ?.setAccessibilityTracking(false)
        stopTickJob()
        unregisterScreenStateReceiver()
        controller?.detach()
        controller = null
        CapsuleOverlayController.cancelNotification(this)
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        @Volatile
        var isConnected: Boolean = false
            private set

        private const val ACTION_DISMISS_SESSION = "com.example.action.REWIND_DISMISS_CAPSULE"
    }
}
