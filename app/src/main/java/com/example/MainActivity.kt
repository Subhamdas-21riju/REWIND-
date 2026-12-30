package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.ui.components.FrostedBottomBlurOverlay
import com.example.ui.components.FrostedTopHeaderOverlay
import com.example.ui.components.LayerOriginHolder
import com.example.ui.components.RewindMeshBackground
import com.example.ui.components.rememberAppIcon
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AppDetailSheet
import com.example.ui.screens.AppsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WrappedHubScreen
import com.example.ui.screens.WrappedStoryPlayer
import com.example.ui.theme.RewindTheme
import com.example.widget.RewindWidgetDestinations
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val viewModel: RewindViewModel by viewModels {
        RewindViewModel.Factory(application as RewindApplication)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleWidgetLaunchIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val capsuleDiagnostics by viewModel.capsuleDiagnostics.collectAsStateWithLifecycle()
            var toastMessage by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(Unit) {
                viewModel.toastEvent.collect { msg ->
                    toastMessage = msg
                    delay(2600L)
                    if (toastMessage == msg) toastMessage = null
                }
            }

            val hasPinnedApps = remember(state.apps) { state.apps.any { it.isPinnedToCapsule } }
            val hasEnabledTimeHolders = remember(state.timeHolders) { state.timeHolders.any { it.enabled } }
            var timeHolderQuickPkg by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(
                state.preferences.capsuleEnabled,
                state.permissions.overlayGranted,
                state.permissions.accessibilityGranted,
                state.permissions.accessibilityConnected,
                hasPinnedApps,
                hasEnabledTimeHolders
            ) {
                viewModel.ensureCapsuleServiceRunning(
                    capsuleEnabled = state.preferences.capsuleEnabled,
                    overlayGranted = state.permissions.overlayGranted,
                    hasPinnedApps = hasPinnedApps,
                    hasEnabledTimeHolders = hasEnabledTimeHolders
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
                        if (state.activeTab != NavTab.HOME && !state.wrappedState.isHubOpen && !state.wrappedState.isOpen && state.selectedAppForSheet == null) {
                            BackHandler { viewModel.selectTab(NavTab.HOME) }
                        }

                        val backdropLayer = rememberGraphicsLayer()
                        val backdropOrigin = remember { LayerOriginHolder() }
                        val homeListState = rememberLazyListState()
                        val analyticsListState = rememberLazyListState()
                        val appsListState = rememberLazyListState()
                        val settingsListState = rememberLazyListState()
                        val topContentPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 68.dp

                        val overlayActive = state.wrappedState.isHubOpen || state.wrappedState.isOpen

                        Box(modifier = Modifier.fillMaxSize()) {
                            RewindMeshBackground(
                                modifier = Modifier
                                    .onGloballyPositioned { backdropOrigin.offset = it.positionInRoot() }
                                    .drawWithContent {
                                        if (!overlayActive) {
                                            backdropLayer.record {
                                                this@drawWithContent.drawContent()
                                            }
                                            drawLayer(backdropLayer)
                                        } else {
                                            drawContent()
                                        }
                                    }
                            ) {
                                AnimatedContent(
                                    targetState = state.activeTab,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 14.dp)
                                        .widthIn(max = 560.dp)
                                        .align(Alignment.TopCenter),
                                    transitionSpec = {
                                        val forward = NavTab.entries.indexOf(targetState) >= NavTab.entries.indexOf(initialState)
                                        val slideIn = slideInHorizontally(
                                            animationSpec = tween(165, easing = FastOutSlowInEasing)
                                        ) { fullWidth -> if (forward) fullWidth / 10 else -fullWidth / 10 }
                                        val slideOut = slideOutHorizontally(
                                            animationSpec = tween(105, easing = FastOutSlowInEasing)
                                        ) { fullWidth -> if (forward) -fullWidth / 12 else fullWidth / 12 }
                                        (slideIn + fadeIn(tween(150))) togetherWith (slideOut + fadeOut(tween(100)))
                                    },
                                    label = "tabDirectionalTransition"
                                ) { tab ->
                                    when (tab) {
                                        NavTab.HOME -> HomeScreen(
                                            state = state,
                                            loadIcon = viewModel::loadAppIcon,
                                            getCachedIcon = viewModel::getCachedAppIcon,
                                            onOpenAppDetail = viewModel::openAppDetail,
                                            onManageApps = { viewModel.selectTab(NavTab.APPS) },
                                            onEnableDemo = { viewModel.setDemoMode(true) },
                                            topContentPadding = topContentPadding,
                                            listState = homeListState
                                        )
                                        NavTab.ANALYTICS -> AnalyticsScreen(
                                            state = state,
                                            loadIcon = viewModel::loadAppIcon,
                                            getCachedIcon = viewModel::getCachedAppIcon,
                                            onSelectPreset = viewModel::selectAnalyticsPreset,
                                            onApplyCustomRange = viewModel::applyCustomDateRange,
                                            onOpenWrappedHub = viewModel::openWrappedHub,
                                            onOpenAppDetail = viewModel::openAppDetail,
                                            onNavigateToApps = { viewModel.selectTab(NavTab.APPS) },
                                            topContentPadding = topContentPadding,
                                            listState = analyticsListState
                                        )
                                        NavTab.APPS -> AppsScreen(
                                            state = state,
                                            capsuleDiagnostics = capsuleDiagnostics,
                                            loadIcon = viewModel::loadAppIcon,
                                            getCachedIcon = viewModel::getCachedAppIcon,
                                            onOpenAppDetail = viewModel::openAppDetail,
                                            onToggleCapsule = viewModel::setCapsuleEnabled,
                                            onToggleCapsuleAutoHide = viewModel::setCapsuleAutoHide,
                                            onTestPill = viewModel::testPopTimerPill,
                                            onUpdateAppCategory = viewModel::setAppCategory,
                                            onUpdateAppLimit = viewModel::setAppLimit,
                                            onToggleAppPin = viewModel::setAppPinned,
                                            onSaveTimeHolder = viewModel::saveTimeHolder,
                                            onToggleTimeHolder = viewModel::toggleTimeHolder,
                                            onDeleteTimeHolder = viewModel::deleteTimeHolder,
                                            onRefreshPermissions = viewModel::refreshPermissions,
                                            topContentPadding = topContentPadding,
                                            listState = appsListState
                                        )
                                        NavTab.SETTINGS -> SettingsScreen(
                                            state = state,
                                            capsuleDiagnostics = capsuleDiagnostics,
                                            onToggleCapsule = viewModel::setCapsuleEnabled,
                                            onCapsuleTimerMode = viewModel::setCapsuleTimerMode,
                                            onCapsuleAutoSwitch = viewModel::setCapsuleAutoSwitch,
                                            onCapsuleAutoHide = viewModel::setCapsuleAutoHide,
                                            onCapsuleOpacity = viewModel::setCapsuleOpacity,
                                            onCapsuleScale = viewModel::setCapsuleScale,
                                            onTestPill = viewModel::testPopTimerPill,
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
                                            onToast = viewModel::emitToast,
                                            topContentPadding = topContentPadding,
                                            listState = settingsListState
                                        )
                                    }
                                }
                            }

                            // Frosted Top Header with feathered bottom blur blending seamlessly into scrolled content
                            FrostedTopHeaderOverlay(
                                isDemoMode = state.preferences.demoModeEnabled,
                                onSyncClick = viewModel::triggerSync,
                                backdropLayer = backdropLayer,
                                backdropOrigin = backdropOrigin,
                                blurEnabled = !overlayActive,
                                modifier = Modifier.align(Alignment.TopCenter)
                            )

                            // Frosted Bottom Veil with feathered top blur blending smoothly under the floating nav pill
                            FrostedBottomBlurOverlay(
                                backdropLayer = backdropLayer,
                                backdropOrigin = backdropOrigin,
                                blurEnabled = !overlayActive,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )

                            // Frosted Glass Floating Bottom Navigation Capsule with real-time backdrop blur
                            FloatingGlassNavCapsule(
                                activeTab = state.activeTab,
                                onSelectTab = viewModel::selectTab,
                                backdropLayer = backdropLayer,
                                backdropOrigin = backdropOrigin,
                                blurEnabled = !overlayActive,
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
                                    matchingTimeHolders = state.timeHolders,
                                    onDismiss = viewModel::closeAppDetail,
                                    onChangeCategory = { cat -> viewModel.setAppCategory(app.packageName, cat) },
                                    onChangeLimit = { lim -> viewModel.setAppLimit(app.packageName, lim) },
                                    onTogglePin = { pin -> viewModel.setAppPinned(app.packageName, pin) },
                                    onAddTimeHolderForApp = {
                                        val pkg = app.packageName
                                        viewModel.closeAppDetail()
                                        timeHolderQuickPkg = pkg
                                    }
                                )
                            }

                            timeHolderQuickPkg?.let { pkg ->
                                com.example.ui.screens.TimeHolderEditorSheet(
                                    initialRule = null,
                                    preselectedPackage = pkg,
                                    apps = state.apps,
                                    loadIcon = viewModel::loadAppIcon,
                                    getCachedIcon = viewModel::getCachedAppIcon,
                                    onDismiss = { timeHolderQuickPkg = null },
                                    onSave = { saved ->
                                        viewModel.saveTimeHolder(saved)
                                        timeHolderQuickPkg = null
                                    }
                                )
                            }

                                // Full-Screen Wrapped Hub (Archive + Latest Completed Month)
                                AnimatedVisibility(
                                    visible = state.wrappedState.isHubOpen,
                                    enter = fadeIn(tween(220)) + slideInVertically(tween(240)) { it / 10 },
                                    exit = fadeOut(tween(180))
                                ) {
                                    WrappedHubScreen(
                                        wrappedState = state.wrappedState,
                                        yearAggregate = state.yearAggregate,
                                        onClose = viewModel::closeWrappedHub,
                                        onOpenMonthSlides = viewModel::openMonthWrapped,
                                        onOpenAnnualSlides = { viewModel.openWrapped(true) }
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetLaunchIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }

    private fun handleWidgetLaunchIntent(launchIntent: Intent?) {
        val dest = launchIntent?.getStringExtra(RewindWidgetDestinations.EXTRA_WIDGET_DESTINATION) ?: return
        launchIntent.removeExtra(RewindWidgetDestinations.EXTRA_WIDGET_DESTINATION)
        when (dest) {
            RewindWidgetDestinations.DEST_HOME -> viewModel.selectTab(NavTab.HOME)
            RewindWidgetDestinations.DEST_ANALYTICS_YEAR -> viewModel.openYearAnalyticsFromWidget()
        }
    }
}
