package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.model.PillTimerMode
import com.example.data.model.RoastTone
import com.example.data.model.ThemePreference
import com.example.domain.DurationFormatter
import com.example.domain.RoastEngine
import com.example.service.CapsuleDiagnosticSnapshot
import com.example.ui.RewindUiState
import com.example.ui.components.GlidingSegmentedRow
import com.example.ui.components.OneUiCard
import com.example.ui.components.RoastBannerCard
import com.example.ui.components.StaggeredEntrance
import com.example.ui.components.bouncyClickable
import com.example.ui.theme.CapsuleGreen
import com.example.ui.theme.RewindTheme
import com.example.util.DateUtil
import com.example.util.PermissionHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: RewindUiState,
    capsuleDiagnostics: CapsuleDiagnosticSnapshot = CapsuleDiagnosticSnapshot(),
    onToggleCapsule: (Boolean) -> Unit,
    onCapsuleTimerMode: (PillTimerMode) -> Unit,
    onCapsuleAutoSwitch: (Boolean) -> Unit,
    onCapsuleAutoHide: (Boolean) -> Unit = {},
    onCapsuleOpacity: (Float) -> Unit,
    onCapsuleScale: (Float) -> Unit,
    onTestPill: () -> Unit = {},
    onManagePinnedApps: () -> Unit = {},
    onRoastTone: (RoastTone) -> Unit,
    onTheme: (ThemePreference) -> Unit,
    onDemoMode: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onExportJson: suspend () -> String,
    onExportCsv: suspend () -> String,
    onImportBackup: (String, Boolean) -> Unit,
    onRefreshPermissions: () -> Unit,
    onResetDemoData: () -> Unit,
    onClearAllDemoData: () -> Unit = {},
    onToast: (String) -> Unit,
    topContentPadding: Dp = 0.dp,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    val c = RewindTheme.colors
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val prefs = state.preferences
    var opacitySlider by remember(prefs.capsuleOpacity) { mutableFloatStateOf(prefs.capsuleOpacity) }
    var scaleSlider by remember(prefs.capsuleScale) { mutableFloatStateOf(prefs.capsuleScale) }
    var showRoastPreview by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var demoOptionsRevealed by remember(prefs.demoModeEnabled) { mutableStateOf(prefs.demoModeEnabled) }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onRefreshPermissions()
    }

    var minuteTick by remember { mutableLongStateOf(System.currentTimeMillis() / 60_000L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            val nowMin = System.currentTimeMillis() / 60_000L
            if (nowMin != minuteTick) minuteTick = nowMin
        }
    }

    // SAF Export JSON
    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = onExportJson()
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                onToast("Exported REWIND JSON backup")
            }.onFailure { onToast("Export failed: ${it.message}") }
        }
    }

    // SAF Export CSV
    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val csv = onExportCsv()
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
                onToast("Exported REWIND CSV log")
            }.onFailure { onToast("Export failed: ${it.message}") }
        }
    }

    // SAF Import JSON / CSV
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val mime = context.contentResolver.getType(uri).orEmpty()
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Could not read selected file.")
                val isJson = mime.contains("json", true) || text.trimStart().startsWith("{")
                onImportBackup(text, isJson)
            }.onFailure { onToast("Read error: ${it.message}") }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topContentPadding, bottom = 106.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Pop Timer Pill Section
        item(key = "settings_pop_pill") {
            StaggeredEntrance(0) {
            val pinnedApps = remember(state.apps) { state.apps.filter { it.isPinnedToCapsule } }
            val previewApp = pinnedApps.firstOrNull() ?: state.apps.firstOrNull()
            val previewTodayMinutes = remember(state.todayAggregate, previewApp) {
                if (previewApp == null) 0
                else state.todayAggregate.appEntries.firstOrNull { it.app.packageName == previewApp.packageName }?.minutes ?: 0
            }

            OneUiCard {
                // Header row with icon + title + master toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.accentTeal.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = c.accentTeal,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = "Pop Timer Pill",
                                style = MaterialTheme.typography.titleMedium,
                                color = c.textPrimary
                            )
                            Text(
                                text = "Pill & alert show only while an enabled app is open",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textSecondary
                            )
                        }
                    }
                    Switch(
                        checked = prefs.capsuleEnabled,
                        onCheckedChange = { checked ->
                            onToggleCapsule(checked)
                            if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !state.permissions.notificationsGranted) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = c.accentTeal
                        ),
                        modifier = Modifier.testTag("settings_capsule_switch")
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Live Preview Stage
                PopTimerPillPreview(
                    timerMode = prefs.capsuleTimerMode,
                    appName = previewApp?.appName ?: "Enabled app",
                    todayMinutes = previewTodayMinutes,
                    opacity = opacitySlider,
                    scale = scaleSlider,
                    enabled = prefs.capsuleEnabled
                )

                Spacer(Modifier.height(16.dp))

                // Timer Mode Selector
                Text(
                    text = "TIMER MODE",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textSecondary
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillTimerMode.entries.forEach { mode ->
                        val isSelected = prefs.capsuleTimerMode == mode
                        val sampleBadge = when (mode) {
                            PillTimerMode.CURRENT_SESSION -> "00:00"
                            PillTimerMode.TODAYS_TOTAL -> DurationFormatter.formatTimerSeconds(previewTodayMinutes * 60L)
                        }
                        val tag = when (mode) {
                            PillTimerMode.CURRENT_SESSION -> "pill_mode_current_session"
                            PillTimerMode.TODAYS_TOTAL -> "pill_mode_todays_total"
                        }
                        PillTimerModeOptionCard(
                            title = mode.label,
                            subtitle = mode.subtitle,
                            badgeText = sampleBadge,
                            selected = isSelected,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCapsuleTimerMode(mode)
                            },
                            modifier = Modifier.testTag(tag)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = c.border, thickness = 1.dp)
                Spacer(Modifier.height(14.dp))

                // Behavior & Appearance
                Text(
                    text = "APPEARANCE & BEHAVIOR",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textSecondary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Hides automatically when you leave an enabled app, return Home, open REWIND, or lock your screen. Drag the pill to snap to either edge.",
                    style = MaterialTheme.typography.labelSmall.copy(lineHeight = 17.sp),
                    color = c.textSecondary
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.surfaceMuted)
                        .border(1.dp, c.border, RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp)
                    ) {
                        Text(
                            text = "Auto Hide",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.textPrimary
                        )
                        Text(
                            text = "Hide from screenshots, screen recording & full-screen video",
                            style = MaterialTheme.typography.labelSmall.copy(lineHeight = 16.sp),
                            color = c.textSecondary
                        )
                    }
                    Switch(
                        checked = prefs.capsuleAutoHide,
                        onCheckedChange = onCapsuleAutoHide,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = c.accentTeal
                        ),
                        modifier = Modifier.testTag("settings_capsule_auto_hide_switch")
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Opacity", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    Text(
                        "${(opacitySlider * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                        color = c.textPrimary
                    )
                }
                Slider(
                    value = opacitySlider,
                    onValueChange = { opacitySlider = it },
                    onValueChangeFinished = { onCapsuleOpacity(opacitySlider) },
                    valueRange = 0.50f..1.0f,
                    colors = SliderDefaults.colors(thumbColor = c.accentTeal, activeTrackColor = c.accentTeal)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Size", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    Text(
                        "${(scaleSlider * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                        color = c.textPrimary
                    )
                }
                Slider(
                    value = scaleSlider,
                    onValueChange = { scaleSlider = it },
                    onValueChangeFinished = { onCapsuleScale(scaleSlider) },
                    valueRange = 0.85f..1.20f,
                    colors = SliderDefaults.colors(thumbColor = c.accentTeal, activeTrackColor = c.accentTeal)
                )

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = c.border, thickness = 1.dp)
                Spacer(Modifier.height(12.dp))

                // Enabled Apps Summary
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.surfaceMuted)
                        .bouncyClickable(onClick = onManagePinnedApps)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("settings_pill_manage_apps"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Enabled apps (${pinnedApps.size})",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = c.textPrimary
                        )
                        Text(
                            text = if (pinnedApps.isEmpty()) {
                                "No apps enabled — pin apps so the pill knows when to appear"
                            } else {
                                pinnedApps.joinToString(", ") { it.appName }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (pinnedApps.isEmpty()) c.warning else c.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Manage",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.accentTeal
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Manage enabled apps",
                            tint = c.accentTeal,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                PermissionBadgeRow(
                    title = when {
                        state.permissions.accessibilityConnected -> "Accessibility Live Engine · Connected"
                        state.permissions.accessibilityGranted -> "Accessibility Enabled · Needs Reconnect"
                        else -> "Enable Accessibility Live Engine (instant pill)"
                    },
                    subtitle = when {
                        state.permissions.accessibilityConnected -> "Instant pill & alert active with zero idle notification"
                        state.permissions.accessibilityGranted -> "Toggle REWIND OFF then ON in Accessibility Settings"
                        else -> "Required for reliable full-screen pill detection"
                    },
                    granted = state.permissions.accessibilityConnected
                ) {
                    PermissionHelper.launchSafely(context, PermissionHelper.accessibilitySettingsIntent(context))
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !state.permissions.notificationsGranted) {
                    Spacer(Modifier.height(8.dp))
                    PermissionBadgeRow(
                        title = "Allow Pill Notification",
                        subtitle = "Appears when enabled app opens; clears on close",
                        granted = false
                    ) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (capsuleDiagnostics.lastOverlayError != null) c.wastedBg.copy(alpha = 0.55f)
                            else c.surfaceMuted
                        )
                        .border(
                            0.85.dp,
                            if (capsuleDiagnostics.lastOverlayError != null) c.wasted.copy(alpha = 0.35f)
                            else c.border,
                            RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            val engineLabel = when (capsuleDiagnostics.activeEngine) {
                                CapsuleDiagnosticSnapshot.ENGINE_ACCESSIBILITY -> "Engine: Accessibility (Live)"
                                CapsuleDiagnosticSnapshot.ENGINE_FALLBACK -> "Engine: Overlay Fallback"
                                else -> "Engine: Not connected"
                            }
                            Text(
                                text = engineLabel,
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                color = when (capsuleDiagnostics.activeEngine) {
                                    CapsuleDiagnosticSnapshot.ENGINE_ACCESSIBILITY -> c.productive
                                    CapsuleDiagnosticSnapshot.ENGINE_FALLBACK -> c.warning
                                    else -> c.wasted
                                }
                            )
                            Text(
                                text = capsuleDiagnostics.lastOverlayError ?: capsuleDiagnostics.lastDecision,
                                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 15.sp),
                                color = if (capsuleDiagnostics.lastOverlayError != null) c.wasted else c.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onTestPill()
                            },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, c.accentTeal.copy(alpha = 0.45f)),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_test_pill_button")
                        ) {
                            Text(
                                text = "Test Pill",
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = c.accentTeal
                            )
                        }
                    }
                    if (!state.permissions.overlayGranted) {
                        Text(
                            text = "Overlay permission is OFF — tap Display Over Other Apps in Permissions Hub below.",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.warning
                        )
                    }
                }
            }
            }
        }

        // Time Holders Summary Shortcut
        item(key = "settings_time_holders") {
            StaggeredEntrance(1) {
                val activeHoldCount = remember(state.timeHolders, minuteTick) {
                    state.timeHolders.count { com.example.domain.TimeHolderEvaluator.isRuleActiveAt(it) }
                }
                val enabledCount = state.timeHolders.count { it.enabled }
                OneUiCard(
                    modifier = Modifier.testTag("settings_time_holders_card"),
                    onClick = onManagePinnedApps
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Time Holders", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                            Text(
                                text = when {
                                    activeHoldCount > 0 -> "$activeHoldCount active now · $enabledCount schedule${if (enabledCount == 1) "" else "s"} enabled"
                                    enabledCount > 0 -> "$enabledCount scheduled daily hold${if (enabledCount == 1) "" else "s"}"
                                    else -> "Lock distracting apps across multiple daily windows"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (activeHoldCount > 0) c.wasted else c.textSecondary
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Schedules",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = c.accentTeal
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Open Time Holders",
                                tint = c.accentTeal,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Roast Engine & Theme
        item(key = "settings_roast_theme") {
            StaggeredEntrance(2) {
            OneUiCard {
                Text("Roast Engine & Theme", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Spacer(Modifier.height(10.dp))
                Text("ROAST TONE", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                Spacer(Modifier.height(6.dp))
                GlidingSegmentedRow(
                    items = RoastTone.entries.map { it.label },
                    selectedIndex = RoastTone.entries.indexOf(prefs.roastTone),
                    onSelect = { onRoastTone(RoastTone.entries[it]) },
                    testTags = RoastTone.entries.map { "roast_tone_${it.name.lowercase()}" }
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showRoastPreview = true },
                    shape = CircleShape
                ) {
                    Text("Preview Contextual Roast", style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp), color = c.textPrimary)
                }

                Spacer(Modifier.height(14.dp))
                Text("THEME", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                Spacer(Modifier.height(6.dp))
                GlidingSegmentedRow(
                    items = ThemePreference.entries.map { it.label },
                    selectedIndex = ThemePreference.entries.indexOf(prefs.themePreference),
                    onSelect = { onTheme(ThemePreference.entries[it]) },
                    fontSizeSp = 11.5f,
                    testTags = ThemePreference.entries.map { "theme_${it.name.lowercase()}" }
                )
                }
            }
        }

        // Data Import & Export (SAF)
        item(key = "settings_import_export") {
            StaggeredEntrance(3) {
            OneUiCard {
                Text("Data Import & Export", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { exportJsonLauncher.launch("rewind-backup.json") },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) { Text("Export JSON", style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp), color = c.textPrimary) }
                    OutlinedButton(
                        onClick = { exportCsvLauncher.launch("rewind-usage.csv") },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) { Text("Export CSV", style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp), color = c.textPrimary) }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/csv", "text/*")) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = c.accentTeal),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Import JSON / CSV Backup", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge) }
                state.importStatusMessage?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                }
                }
            }
        }

        // Offline Backup & Sync Hub
        item(key = "settings_sync_hub") {
            StaggeredEntrance(4) {
            OneUiCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Offline Backup & Sync", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        Text("100% local Room SQLite archive", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    }
                    Button(
                        onClick = onSyncNow,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = c.accentTeal),
                        modifier = Modifier.testTag("settings_sync_now_button")
                    ) { Text("Sync Now", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)) }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Local records: ${state.syncStatus.localRecordCount}\n" +
                        "Pending queue: ${state.syncStatus.pendingQueueCount} changes\n" +
                        "Last synced: ${DateUtil.formatTimestamp(state.syncStatus.lastSyncedAt)}\n" +
                        "Policy: ${state.syncStatus.conflictPolicy}",
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                    color = c.textSecondary
                )
                }
            }
        }

        // Permissions Hub
        item(key = "settings_permissions_hub") {
            StaggeredEntrance(5) {
            val isSamsung = remember { PermissionHelper.isSamsungDevice() }
            val needsRestrictedHint = remember { PermissionHelper.needsRestrictedSettingsHint() }
            OneUiCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Permissions Hub", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    val readyCore = listOf(
                        state.permissions.usageAccessGranted,
                        state.permissions.accessibilityGranted,
                        state.permissions.overlayGranted,
                        state.permissions.batteryUnrestricted
                    ).count { it }
                    Text(
                        text = "$readyCore/4 ready",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (readyCore == 4) c.productive else c.accentTeal
                    )
                }
                Spacer(Modifier.height(10.dp))
                PermissionBadgeRow(
                    title = "1. Usage Access",
                    subtitle = "7-day event backfill & daily unlock counts",
                    granted = state.permissions.usageAccessGranted
                ) {
                    PermissionHelper.launchSafely(context, PermissionHelper.usageAccessSettingsIntent(context))
                }
                Spacer(Modifier.height(8.dp))
                PermissionBadgeRow(
                    title = "2. Accessibility Service",
                    subtitle = when {
                        state.permissions.accessibilityConnected -> "Connected · Real-time tracker, Pop Timer Pill & Time Holders"
                        state.permissions.accessibilityGranted -> "Enabled in Settings but disconnected — toggle OFF then ON"
                        else -> "Real-time foreground tracker, Pop Timer Pill & Time Holders"
                    },
                    granted = state.permissions.accessibilityConnected
                ) {
                    PermissionHelper.launchSafely(context, PermissionHelper.accessibilitySettingsIntent(context))
                }
                if (!state.permissions.accessibilityGranted && needsRestrictedHint) {
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.accentSoft)
                            .border(1.dp, c.accentTeal.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                            .padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = c.accentTeal,
                                modifier = Modifier.size(16.dp).padding(top = 1.dp)
                            )
                            Text(
                                text = "Android 13+ sideloaded APK: tap App Info → ⋮ (top right) → Allow restricted settings before turning Accessibility on.",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                                color = c.textPrimary
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                PermissionHelper.launchSafely(context, PermissionHelper.appDetailsIntent(context))
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_restricted_app_info_button")
                        ) {
                            Text(
                                text = "Open App Info",
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = c.accentTeal
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                PermissionBadgeRow(
                    title = "3. Display Over Other Apps",
                    subtitle = "Floating Pop Timer Pill & Time Holders lock shield",
                    granted = state.permissions.overlayGranted
                ) {
                    PermissionHelper.launchSafely(context, PermissionHelper.overlaySettingsIntent(context))
                }
                Spacer(Modifier.height(8.dp))
                PermissionBadgeRow(
                    title = "4. Battery Unrestricted",
                    subtitle = "Keeps live tracking & Time Holders active in background",
                    granted = state.permissions.batteryUnrestricted
                ) {
                    PermissionHelper.launchSafely(context, PermissionHelper.batteryOptimizationIntent(context))
                }
                if (isSamsung || !state.permissions.batteryUnrestricted) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.warningBg)
                            .border(1.dp, c.warning.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = c.warning,
                            modifier = Modifier.size(16.dp).padding(top = 1.dp)
                        )
                        Text(
                            text = if (isSamsung) {
                                "Samsung One UI: disable Sleeping & Deep sleeping apps for REWIND in Device Care → Battery → Background usage limits."
                            } else {
                                "Samsung One UI tip: remove REWIND from Sleeping / Deep sleeping apps so the system won't pause live tracking."
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                            color = c.textPrimary
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                PermissionBadgeRow(
                    title = "Pop Timer Pill Notifications",
                    subtitle = "Appears while enabled app is open; clears on close",
                    granted = state.permissions.notificationsGranted
                ) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else onRefreshPermissions()
                }
                }
            }
        }

        // About REWIND (tap to reveal hidden Demo options)
        item(key = "settings_demo_about") {
            StaggeredEntrance(6) {
            OneUiCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            onClick = {
                                if (!demoOptionsRevealed) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    demoOptionsRevealed = true
                                }
                            }
                        )
                        .padding(vertical = 4.dp)
                        .testTag("settings_about_rewind_row"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "About REWIND",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.textPrimary
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} · Stable · 100% on-device privacy",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary
                        )
                    }
                    if (demoOptionsRevealed && !prefs.demoModeEnabled) {
                        Text(
                            text = "Hide",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.textTertiary,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(c.surfaceMuted)
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    demoOptionsRevealed = false
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("settings_hide_demo_options")
                        )
                    }
                }

                AnimatedVisibility(
                    visible = demoOptionsRevealed,
                    enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                    exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = c.border)
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Demo Mode (380 Days)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.textPrimary
                                )
                                Text(
                                    text = "Switch between real UsageStats & simulated dataset",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary
                                )
                            }
                            Switch(
                                checked = prefs.demoModeEnabled,
                                onCheckedChange = onDemoMode,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = c.accentTeal
                                ),
                                modifier = Modifier.testTag("settings_demo_mode_switch")
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { showResetConfirm = true },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, c.wasted.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_reset_demo_data_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = c.wasted,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Reset Demo Data",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = c.wasted
                            )
                        }
                    }
                }
                }
            }
        }

        // Developer Credit Tile (redirects to GitHub profile)
        item(key = "settings_developer_credit") {
            StaggeredEntrance(7) {
                val githubUrl = "https://github.com/Subhamdas-21riju"
                OneUiCard(
                    modifier = Modifier.testTag("settings_developer_tile"),
                    padding = 16.dp,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        runCatching { uriHandler.openUri(githubUrl) }.onFailure {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(githubUrl))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }.onFailure {
                                onToast("Could not open GitHub link")
                            }
                        }
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.accentTeal.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Code,
                                    contentDescription = null,
                                    tint = c.accentTeal,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = "Build by Subham Das",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = c.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open Subham Das GitHub profile",
                            tint = c.textTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showRoastPreview) {
        val preview = state.roastAlert ?: RoastEngine.evaluate(
            todayAggregate = state.todayAggregate,
            dailyWastedLimitMinutes = 30,
            tone = if (prefs.roastTone == RoastTone.OFF) RoastTone.BRUTAL else prefs.roastTone
        )
        ModalBottomSheet(
            onDismissRequest = { showRoastPreview = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp).padding(bottom = 28.dp)) {
                Text("Roast Preview", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                Spacer(Modifier.height(12.dp))
                if (preview != null) {
                    RoastBannerCard(roast = preview)
                } else {
                    Text("No wasted app usage yet today. Stay sharp!", style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Reset Demo Data", color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Restore a clean 380-day demo dataset and enable Demo Mode, or clear all cached usage and app settings completely.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                    Button(
                        onClick = {
                            showResetConfirm = false
                            onResetDemoData()
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = c.accentTeal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("confirm_restore_demo_data")
                    ) {
                        Text(
                            text = "Restore Fresh 380d Demo",
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            showResetConfirm = false
                            onClearAllDemoData()
                        },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, c.wasted.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("confirm_clear_demo_data")
                    ) {
                        Text(
                            text = "Clear All Usage Data",
                            color = c.wasted,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel", color = c.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun PopTimerPillPreview(
    timerMode: PillTimerMode,
    appName: String,
    todayMinutes: Int,
    opacity: Float,
    scale: Float,
    enabled: Boolean
) {
    val c = RewindTheme.colors
    val animatedScale by animateFloatAsState(
        targetValue = scale.coerceIn(0.85f, 1.2f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "pillPreviewScale"
    )
    val animatedAlpha by animateFloatAsState(
        targetValue = opacity.coerceIn(0.5f, 1f),
        animationSpec = tween(180),
        label = "pillPreviewAlpha"
    )
    val modeChip = when (timerMode) {
        PillTimerMode.CURRENT_SESSION -> "Current Session"
        PillTimerMode.TODAYS_TOTAL -> "Today's Total"
    }
    val pillBg = if (c.isAmoled) Color.Black else MaterialTheme.colorScheme.surface
    val pillBorder = if (c.isAmoled) Color.White.copy(alpha = 0.22f) else c.borderStrong

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.surfaceMuted)
            .border(0.85.dp, c.border, RoundedCornerShape(18.dp))
            .padding(vertical = 16.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (enabled) "LIVE PREVIEW" else "PREVIEW · OFF",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, fontWeight = FontWeight.Bold),
            color = c.textSecondary
        )
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .scale(animatedScale)
                .shadow(8.dp, CircleShape, ambientColor = c.textPrimary.copy(alpha = 0.16f))
                .clip(CircleShape)
                .background(pillBg.copy(alpha = animatedAlpha))
                .border(1.dp, pillBorder, CircleShape)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            AnimatedContent(
                targetState = timerMode,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "pillPreviewContent"
            ) { mode ->
                val timeText = when (mode) {
                    PillTimerMode.CURRENT_SESSION -> "00:00"
                    PillTimerMode.TODAYS_TOTAL -> DurationFormatter.formatTimerSeconds(todayMinutes * 60L)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (enabled) CapsuleGreen else c.textSecondary.copy(alpha = 0.5f))
                    )
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = c.textPrimary
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "$modeChip · $appName · Matches app theme",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = c.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PillTimerModeOptionCard(
    title: String,
    subtitle: String,
    badgeText: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    val containerColor by animateColorAsState(
        targetValue = if (selected) c.accentTeal.copy(alpha = 0.12f) else c.surfaceMuted,
        animationSpec = tween(180),
        label = "pillModeContainer"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) c.accentTeal else c.border,
        animationSpec = tween(180),
        label = "pillModeBorder"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(containerColor)
            .border(width = if (selected) 1.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(18.dp))
            .bouncyClickable(pressedScale = 0.975f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = if (selected) "$title selected" else "Select $title",
            tint = if (selected) c.accentTeal else c.textSecondary,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = c.textPrimary
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) MaterialTheme.colorScheme.surface else c.border.copy(alpha = 0.45f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = if (selected) c.accentTeal else c.textSecondary
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 16.sp),
                color = c.textSecondary
            )
        }
    }
}

@Composable
private fun PermissionBadgeRow(
    title: String,
    granted: Boolean,
    subtitle: String? = null,
    onOpen: () -> Unit
) {
    val c = RewindTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(c.surfaceMuted)
            .border(0.85.dp, c.border, RoundedCornerShape(14.dp))
            .bouncyClickable(onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = c.textSecondary)
            }
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (granted) c.productiveBg else c.warningBg)
                .padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (granted) "Granted" else "Grant →",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (granted) c.productive else c.warning
            )
        }
    }
}
