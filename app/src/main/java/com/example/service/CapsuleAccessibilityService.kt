package com.example.service

import android.accessibilityservice.AccessibilityService
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.res.Configuration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lightweight event-driven watcher bound by Android Accessibility when enabled.
 * Keeps ZERO notification and ZERO polling running while idle; only activates the
 * Pop Timer Pill + notification strictly while an enabled (pinned) app is open.
 */
class CapsuleAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: CapsuleOverlayController? = null
    private var activeTickJob: Job? = null
    private var lastObservedPackage: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        isConnected = true
        // Stop the fallback polling service so there is never a duplicate controller or idle notification
        FloatingCapsuleService.stop(this)

        val hideIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, CapsuleAccessibilityService::class.java).apply { action = ACTION_DISMISS_SESSION },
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
                stopTickJob()
                CapsuleOverlayController.cancelNotification(this)
            },
            onDisabledOrStopped = {
                stopTickJob()
                CapsuleOverlayController.cancelNotification(this)
            }
        )
        ctrl.onStateUpdatedCallback = {
            lastObservedPackage?.let { pkg ->
                serviceScope.launch { evaluatePackage(pkg) }
            }
        }
        ctrl.attach()
        controller = ctrl
        CapsuleOverlayController.cancelNotification(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISMISS_SESSION) {
            controller?.dismissCurrentSession()
            stopTickJob()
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
        val ctrl = controller ?: return

        if (isCaptureOrSystemUiPackage(pkg, cls)) {
            if (ctrl.hasActiveApp()) {
                serviceScope.launch {
                    ctrl.evaluateObservedPackage(lastObservedPackage, forceCaptureHidden = true)
                }
            }
            return
        }

        if (isTransientOverlayPackage(pkg)) {
            return
        }

        lastObservedPackage = pkg
        serviceScope.launch {
            evaluatePackage(pkg)
        }
    }

    private suspend fun evaluatePackage(pkg: String) {
        val ctrl = controller ?: return
        ctrl.evaluateObservedPackage(pkg, forceCaptureHidden = false)
        if (ctrl.hasActiveApp()) {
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
                if (!ctrl.hasActiveApp()) break
                ctrl.refreshActiveTick()
            }
        }
    }

    private fun stopTickJob() {
        activeTickJob?.cancel()
        activeTickJob = null
    }

    override fun onInterrupt() {
        stopTickJob()
        controller?.clearActiveSession(hideImmediately = true)
        CapsuleOverlayController.cancelNotification(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        isConnected = false
        stopTickJob()
        controller?.detach()
        controller = null
        CapsuleOverlayController.cancelNotification(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        isConnected = false
        stopTickJob()
        controller?.detach()
        controller = null
        CapsuleOverlayController.cancelNotification(this)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun isCaptureOrSystemUiPackage(pkg: String, cls: String?): Boolean {
        val lowerPkg = pkg.lowercase()
        val lowerCls = cls?.lowercase().orEmpty()
        if (lowerPkg == "com.android.systemui") return true
        return lowerPkg.contains("screenshot") ||
            lowerPkg.contains("smartcapture") ||
            lowerPkg.contains("screenrecord") ||
            lowerCls.contains("screenshot") ||
            lowerCls.contains("smartcapture") ||
            lowerCls.contains("screenrecord") ||
            lowerCls.contains("mediaprojection")
    }

    private fun isTransientOverlayPackage(pkg: String): Boolean {
        if (pkg == "android" ||
            pkg == "com.android.permissioncontroller" ||
            pkg == "com.google.android.permissioncontroller" ||
            pkg == "com.android.intentresolver" ||
            pkg == "com.samsung.android.app.sharesheet" ||
            pkg == "com.samsung.android.app.cocktailbarservice" ||
            pkg == "com.samsung.android.game.gametools" ||
            pkg == "com.google.android.gms"
        ) return true
        val lower = pkg.lowercase()
        return lower.contains("inputmethod") ||
            lower.contains("honeyboard") ||
            lower.contains("gboard") ||
            lower.contains("swiftkey") ||
            lower.contains("biometrics")
    }

    companion object {
        @Volatile
        var isConnected: Boolean = false
            private set

        private const val ACTION_DISMISS_SESSION = "com.example.action.ACCESSIBILITY_DISMISS_CAPSULE"
    }
}
