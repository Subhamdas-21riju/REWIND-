package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.NavTab
import com.example.ui.RewindViewModel
import com.example.ui.components.FloatingGlassNavCapsule
import com.example.ui.components.LayerOriginHolder
import com.example.ui.components.RewindMeshBackground
import com.example.ui.components.RewindTopBar
import com.example.ui.components.rememberAppIcon
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AppDetailSheet
import com.example.ui.screens.AppsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WrappedStoryPlayer
import com.example.ui.theme.RewindTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val viewModel: RewindViewModel by viewModels {
        RewindViewModel.Factory(application as RewindApplication)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            var toastMessage by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(Unit) {
                viewModel.toastEvent.collect { msg ->
                    toastMessage = msg
                    delay(2600L)
                    if (toastMessage == msg) toastMessage = null
                }
            }

            LaunchedEffect(state.preferences.capsuleEnabled, state.permissions.overlayGranted) {
                viewModel.ensureCapsuleServiceRunning(
                    capsuleEnabled = state.preferences.capsuleEnabled,
                    overlayGranted = state.permissions.overlayGranted
                )
            }

            RewindTheme(themePreference = state.preferences.themePreference) {
                when {
                    state.isLoading -> {
                        RewindMeshBackground {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = RewindTheme.colors.accentTeal)
                            }
                        }
                    }
                    !state.preferences.onboardingCompleted -> {
                        RewindMeshBackground {
                            OnboardingScreen(
                                permissions = state.permissions,
                                onContinueLive = viewModel::completeOnboardingLive,
                                onExploreDemo = viewModel::startInDemoMode,
                                onRefreshPermissions = viewModel::refreshPermissions
                            )
                        }
                    }
                    else -> {
                        // Predictive Back: secondary tabs return to Home first
                        if (state.activeTab != NavTab.HOME && !state.wrappedState.isOpen && state.selectedAppForSheet == null) {
                            BackHandler { viewModel.selectTab(NavTab.HOME) }
                        }

                        val backdropLayer = rememberGraphicsLayer()
                        val backdropOrigin = remember { LayerOriginHolder() }
                        val saveableStateHolder = rememberSaveableStateHolder()

                        Box(modifier = Modifier.fillMaxSize()) {
                            RewindMeshBackground(
                                modifier = Modifier
                                    .onGloballyPositioned { backdropOrigin.offset = it.positionInRoot() }
                                    .drawWithContent {
                                        backdropLayer.record {
                                            this@drawWithContent.drawContent()
                                        }
                                        drawLayer(backdropLayer)
                                    }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .statusBarsPadding()
                                        .padding(horizontal = 14.dp)
                                        .widthIn(max = 560.dp)
                                        .align(Alignment.TopCenter)
                                ) {
                                    RewindTopBar(
                                        isDemoMode = state.preferences.demoModeEnabled,
                                        onSyncClick = viewModel::triggerSync
                                    )
                                    Spacer(Modifier.height(8.dp))

                                    Crossfade(
                                        targetState = state.activeTab,
                                        modifier = Modifier.weight(1f),
                                        animationSpec = tween(140),
                                        label = "tabCrossfade"
                                    ) { tab ->
                                        saveableStateHolder.SaveableStateProvider(tab.name) {
                                            when (tab) {
                                                NavTab.HOME -> HomeScreen(
                                                    state = state,
                                                    loadIcon = viewModel::loadAppIcon,
                                                    getCachedIcon = viewModel::getCachedAppIcon,
                                                    onOpenAppDetail = viewModel::openAppDetail,
                                                    onManageApps = { viewModel.selectTab(NavTab.APPS) },
                                                    onEnableDemo = { viewModel.setDemoMode(true) }
                                                )
                                                NavTab.ANALYTICS -> AnalyticsScreen(
                                                    state = state,
                                                    loadIcon = viewModel::loadAppIcon,
                                                    getCachedIcon = viewModel::getCachedAppIcon,
                                                    onSelectPreset = viewModel::selectAnalyticsPreset,
                                                    onApplyCustomRange = viewModel::applyCustomDateRange,
                                                    onToggleWrappedLockPreview = viewModel::toggleWrappedLockPreview,
                                                    onOpenWrapped = viewModel::openWrapped,
                                                    onOpenAppDetail = viewModel::openAppDetail
                                                )
                                                NavTab.APPS -> AppsScreen(
                                                    state = state,
                                                    loadIcon = viewModel::loadAppIcon,
                                                    getCachedIcon = viewModel::getCachedAppIcon,
                                                    onOpenAppDetail = viewModel::openAppDetail,
                                                    onToggleCapsule = viewModel::setCapsuleEnabled,
                                                    onUpdateAppCategory = viewModel::setAppCategory,
                                                    onUpdateAppLimit = viewModel::setAppLimit,
                                                    onToggleAppPin = viewModel::setAppPinned
                                                )
                                                NavTab.SETTINGS -> SettingsScreen(
                                                    state = state,
                                                    onToggleCapsule = viewModel::setCapsuleEnabled,
                                                    onCapsuleTimerMode = viewModel::setCapsuleTimerMode,
                                                    onCapsuleAutoSwitch = viewModel::setCapsuleAutoSwitch,
                                                    onCapsuleOpacity = viewModel::setCapsuleOpacity,
                                                    onCapsuleScale = viewModel::setCapsuleScale,
                                                    onManagePinnedApps = { viewModel.selectTab(NavTab.APPS) },
                                                    onRoastTone = viewModel::setRoastTone,
                                                    onTheme = viewModel::setTheme,
                                                    onDemoMode = viewModel::setDemoMode,
                                                    onSyncNow = viewModel::triggerSync,
                                                    onExportJson = viewModel::generateJsonBackup,
                                                    onExportCsv = viewModel::generateCsvBackup,
                                                    onImportBackup = viewModel::importBackup,
                                                    onRefreshPermissions = viewModel::refreshPermissions,
                                                    onResetDemoData = viewModel::resetDemoData,
                                                    onClearAllDemoData = viewModel::clearAllDemoData,
                                                    onToast = viewModel::emitToast
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Frosted Glass Floating Bottom Navigation Capsule with real-time backdrop blur
                            FloatingGlassNavCapsule(
                                activeTab = state.activeTab,
                                onSelectTab = viewModel::selectTab,
                                backdropLayer = backdropLayer,
                                backdropOrigin = backdropOrigin,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )

                            // Floating One UI Confirmation Toast Pill
                            AnimatedVisibility(
                                visible = toastMessage != null,
                                enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
                                exit = fadeOut(tween(180)) + slideOutVertically { it / 2 },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(bottom = 86.dp, start = 24.dp, end = 24.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .shadow(12.dp, CircleShape)
                                        .clip(CircleShape)
                                        .background(RewindTheme.colors.textPrimary)
                                        .padding(horizontal = 18.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = toastMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.background
                                    )
                                }
                            }

                            // App Detail Bottom Sheet
                            state.selectedAppForSheet?.let { app ->
                                val iconBmp = rememberAppIcon(
                                    packageName = app.packageName,
                                    loadIcon = viewModel::loadAppIcon,
                                    getCachedIcon = viewModel::getCachedAppIcon
                                )
                                AppDetailSheet(
                                    app = app,
                                    history = state.selectedAppHistory,
                                    iconBitmap = iconBmp,
                                        onDismiss = viewModel::closeAppDetail,
                                        onChangeCategory = { cat -> viewModel.setAppCategory(app.packageName, cat) },
                                        onChangeLimit = { lim -> viewModel.setAppLimit(app.packageName, lim) },
                                        onTogglePin = { pin -> viewModel.setAppPinned(app.packageName, pin) }
                                    )
                                }

                                // Full-Screen Spotify-Style Wrapped Story Player
                                AnimatedVisibility(
                                    visible = state.wrappedState.isOpen,
                                    enter = fadeIn(tween(220)),
                                    exit = fadeOut(tween(180))
                                ) {
                                    WrappedStoryPlayer(
                                        wrappedState = state.wrappedState,
                                        onClose = viewModel::closeWrapped,
                                        onShare = viewModel::shareWrappedCard
                                    )
                                }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }
}
