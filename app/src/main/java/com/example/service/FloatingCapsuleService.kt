package com.example.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.WindowManager
import com.example.RewindApplication
import com.example.data.model.AppMeta
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Fallback UsageStats-based capsule service when Smart App Trigger (Accessibility) is not enabled.
 * Removes its foreground notification immediately whenever no enabled (pinned) app is open,
 * and shows the notification ONLY while an enabled app is active.
 */
class FloatingCapsuleService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: CapsuleOverlayController? = null
    private var tickJob: Job? = null
    private var isInForeground = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                demoteNotification()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_DISMISS_ACTIVE -> {
                controller?.dismissCurrentSession()
                demoteNotification()
                return START_STICKY
            }
        }

        if (RewindAccessibilityService.isConnected || !Settings.canDrawOverlays(this)) {
            demoteNotification()
            stopSelf()
            return START_NOT_STICKY
        }

        // Only satisfy Android's startForegroundService promise if launched via startForegroundService
        if (intent?.getBooleanExtra(EXTRA_STARTED_AS_FGS, false) == true && !isInForeground) {
            promoteToForeground(null)
        }

        if (controller == null) {
            val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            val hideIntent = PendingIntent.getService(
                this,
                1,
                Intent(this, FloatingCapsuleService::class.java).apply { action = ACTION_DISMISS_ACTIVE },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val ctrl = CapsuleOverlayController(
                context = this,
                overlayWindowType = overlayType,
                useAccessibilityOverlay = false,
                scope = serviceScope,
                buildHidePendingIntent = { hideIntent },
                onActiveNotification = { app, notification ->
                    promoteToForeground(app, notification)
                },
                onClearNotification = {
                    demoteNotification()
                },
                onDisabledOrStopped = {
                    demoteNotification()
                    stopSelf()
                }
            )
            ctrl.onStateUpdatedCallback = {
                serviceScope.launch { evaluateForegroundAsync() }
            }
            ctrl.attach()
            controller = ctrl
            CapsuleDiagnostics.setEngine(CapsuleDiagnosticSnapshot.ENGINE_FALLBACK)
            startWatcher()
        } else {
            CapsuleDiagnostics.setEngine(CapsuleDiagnosticSnapshot.ENGINE_FALLBACK)
            serviceScope.launch { evaluateForegroundAsync() }
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        controller?.onConfigurationChanged()
        serviceScope.launch { evaluateForegroundAsync() }
    }

    private fun promoteToForeground(activeApp: AppMeta?, prebuilt: android.app.Notification? = null) {
        val hideIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingCapsuleService::class.java).apply { action = ACTION_DISMISS_ACTIVE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = prebuilt ?: CapsuleOverlayController.buildActiveNotification(this, activeApp, hideIntent)
        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    CapsuleOverlayController.NOTIF_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(CapsuleOverlayController.NOTIF_ID, notification)
            }
            isInForeground = true
        }.isSuccess

        // If OS blocks background startForeground promotion (no battery exemption + no Accessibility),
        // post the active notification normally ONLY while the enabled app is open.
        if (!started && activeApp != null) {
            runCatching {
                CapsuleOverlayController.ensureNotificationChannel(this)
                getSystemService(NotificationManager::class.java)?.notify(
                    CapsuleOverlayController.NOTIF_ID,
                    notification
                )
            }
        }
    }

    private fun demoteNotification() {
        if (isInForeground) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } else {
                    @Suppress("DEPRECATION")
                    stopForeground(true)
                }
            }
            isInForeground = false
        }
        CapsuleOverlayController.cancelNotification(this)
    }

    private fun startWatcher() {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            while (isActive) {
                if (RewindAccessibilityService.isConnected) {
                    demoteNotification()
                    stopSelf()
                    break
                }
                val ctrl = controller
                if (ctrl != null && ctrl.checkDeviceUnlockedAndAwake()) {
                    evaluateForegroundAsync()
                } else {
                    ctrl?.clearActiveSession(hideImmediately = true)
                    demoteNotification()
                }
                delay(650L)
            }
        }
    }

    private suspend fun evaluateForegroundAsync() {
        val ctrl = controller ?: return
        if (!ctrl.hasLoadedState) return
        val repo = (application as? RewindApplication)?.container?.repository ?: return
        if (!ctrl.shouldKeepWatcherActive() || !ctrl.checkDeviceUnlockedAndAwake()) {
            ctrl.clearActiveSession(hideImmediately = true)
            demoteNotification()
            return
        }
        val fg = withContext(Dispatchers.IO) {
            // Always query real device foreground package for the overlay pill
            repo.getForegroundPackage(demoMode = false)
        }
        ctrl.evaluateObservedPackage(fg, forceCaptureHidden = false, allowTransientGrace = true)
        if (!ctrl.hasActiveApp()) {
            demoteNotification()
        }
    }

    override fun onDestroy() {
        tickJob?.cancel()
        controller?.detach()
        controller = null
        if (!RewindAccessibilityService.isConnected) {
            CapsuleDiagnostics.setEngine(CapsuleDiagnosticSnapshot.ENGINE_NONE)
        }
        demoteNotification()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.example.action.STOP_CAPSULE"
        private const val ACTION_DISMISS_ACTIVE = "com.example.action.DISMISS_CAPSULE_ACTIVE"
        private const val EXTRA_STARTED_AS_FGS = "extra_started_as_fgs"

        fun start(context: Context) {
            if (RewindAccessibilityService.isConnected || !Settings.canDrawOverlays(context)) return
            val intent = Intent(context, FloatingCapsuleService::class.java)
            // Prefer foreground startService from active UI so NO idle notification flashes in panel;
            // fall back to startForegroundService only if called from background.
            val startedNormal = runCatching {
                context.startService(intent)
            }.isSuccess
            if (!startedNormal) {
                val fgsIntent = Intent(context, FloatingCapsuleService::class.java).apply {
                    putExtra(EXTRA_STARTED_AS_FGS, true)
                }
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(fgsIntent)
                    } else {
                        context.startService(fgsIntent)
                    }
                }
            }
        }

        fun stop(context: Context) {
            CapsuleOverlayController.cancelNotification(context)
            runCatching {
                context.stopService(Intent(context, FloatingCapsuleService::class.java))
            }
        }
    }
}
