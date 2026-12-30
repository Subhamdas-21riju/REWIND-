package com.example.ui.screens

import android.Manifest
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppCategory
import com.example.data.model.TimeHolderRule
import com.example.data.model.TimeHolderTargetMode
import com.example.domain.DurationFormatter
import com.example.domain.TimeHolderDays
import com.example.domain.TimeHolderEvaluator
import com.example.service.CapsuleDiagnosticSnapshot
import com.example.ui.RewindUiState
import com.example.ui.components.AppBadgeIcon
import com.example.ui.components.OneUiCard
import com.example.ui.components.OneUiFilterChip
import com.example.ui.components.StaggeredEntrance
import com.example.ui.components.bouncyClickable
import com.example.ui.components.rememberAppIcon
import com.example.ui.components.tactileRowClickable
import com.example.ui.theme.RewindTheme
import com.example.util.PermissionHelper
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private enum class AppsFilterMode { ALL, WASTED, PRODUCTIVE, NORMAL, CAPSULE, TIME_HOLDERS }

@Composable
fun AppsScreen(
    state: RewindUiState,
    capsuleDiagnostics: CapsuleDiagnosticSnapshot = CapsuleDiagnosticSnapshot(),
    loadIcon: (String) -> Bitmap?,
    getCachedIcon: (String) -> Bitmap? = { null },
    onOpenAppDetail: (String) -> Unit,
    onToggleCapsule: (Boolean) -> Unit,
    onToggleCapsuleAutoHide: (Boolean) -> Unit = {},
    onTestPill: () -> Unit = {},
    onUpdateAppCategory: (String, AppCategory) -> Unit,
    onUpdateAppLimit: (String, Int) -> Unit,
    onToggleAppPin: (String, Boolean) -> Unit,
    onSaveTimeHolder: (TimeHolderRule) -> Unit = {},
    onToggleTimeHolder: (Long, Boolean) -> Unit = { _, _ -> },
    onDeleteTimeHolder: (Long) -> Unit = {},
    onRefreshPermissions: () -> Unit = {},
    topContentPadding: Dp = 0.dp,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    val c = RewindTheme.colors
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf(AppsFilterMode.ALL) }
    var editorRule by remember { mutableStateOf<TimeHolderRule?>(null) }
    var showCreateEditor by remember { mutableStateOf(false) }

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

    val today = state.todayAggregate
    val prodCount = remember(state.apps) { state.apps.count { it.category == AppCategory.PRODUCTIVE } }
    val wastedCount = remember(state.apps) { state.apps.count { it.category == AppCategory.WASTED } }
    val normalCount = remember(state.apps) { state.apps.count { it.category == AppCategory.NEUTRAL } }

    val filteredEntries = remember(today.appEntries, searchQuery, filterMode) {
        val q = searchQuery.trim().lowercase()
        today.appEntries.filter { entry ->
            val matchesSearch = q.isEmpty() || entry.app.appName.lowercase().contains(q)
            val matchesFilter = when (filterMode) {
                AppsFilterMode.ALL -> true
                AppsFilterMode.WASTED -> entry.app.category == AppCategory.WASTED
                AppsFilterMode.PRODUCTIVE -> entry.app.category == AppCategory.PRODUCTIVE
                AppsFilterMode.NORMAL -> entry.app.category == AppCategory.NEUTRAL
                AppsFilterMode.CAPSULE -> entry.app.isPinnedToCapsule
                AppsFilterMode.TIME_HOLDERS -> false
            }
            matchesSearch && matchesFilter
        }
    }
    val activeHoldCount = remember(state.timeHolders, minuteTick) {
        state.timeHolders.count { TimeHolderEvaluator.isRuleActiveAt(it) }
    }
    val sortedHolders = remember(state.timeHolders, minuteTick) {
        state.timeHolders.sortedWith(
            compareByDescending<TimeHolderRule> { TimeHolderEvaluator.isRuleActiveAt(it) }
                .thenByDescending { it.enabled }
                .thenBy { it.startMinutes }
        )
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topContentPadding, bottom = 106.dp)
    ) {
        // Live Search Bar
        item(key = "apps_search") {
            StaggeredEntrance(0) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search installed apps...", style = MaterialTheme.typography.bodyMedium, color = c.textTertiary) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = c.textTertiary) },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = c.surfaceGlass,
                        unfocusedContainerColor = c.surfaceGlass,
                        focusedBorderColor = c.accentTeal,
                        unfocusedBorderColor = c.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .testTag("apps_search_input")
                )
            }
        }

        // Filter Chips Row
        item(key = "apps_chips") {
            StaggeredEntrance(1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OneUiFilterChip("All Apps", filterMode == AppsFilterMode.ALL, { filterMode = AppsFilterMode.ALL }, testTag = "chip_all_apps")
                    OneUiFilterChip(
                        label = if (activeHoldCount > 0) "Time Holders · $activeHoldCount" else "Time Holders",
                        selected = filterMode == AppsFilterMode.TIME_HOLDERS,
                        onClick = { filterMode = AppsFilterMode.TIME_HOLDERS },
                        testTag = "chip_time_holders"
                    )
                    OneUiFilterChip("Wasted Apps", filterMode == AppsFilterMode.WASTED, { filterMode = AppsFilterMode.WASTED }, testTag = "chip_wasted_apps")
                    OneUiFilterChip("Productive Apps", filterMode == AppsFilterMode.PRODUCTIVE, { filterMode = AppsFilterMode.PRODUCTIVE }, testTag = "chip_productive_apps")
                    OneUiFilterChip("Floating Capsule", filterMode == AppsFilterMode.CAPSULE, { filterMode = AppsFilterMode.CAPSULE }, testTag = "chip_floating_capsule")
                }
            }
        }

        // 3 Interactive Category Summary Tiles (Productive, Wasted, Normal)
        item(key = "apps_summary_tiles") {
            StaggeredEntrance(2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CategorySummaryTile(
                        label = "Productive",
                        duration = DurationFormatter.formatMinutes(today.productiveMinutes),
                        count = prodCount,
                        dotColor = c.productive,
                        selected = filterMode == AppsFilterMode.PRODUCTIVE,
                        activeBg = c.productiveBg,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            filterMode = if (filterMode == AppsFilterMode.PRODUCTIVE) AppsFilterMode.ALL else AppsFilterMode.PRODUCTIVE
                        },
                        modifier = Modifier.weight(1f)
                    )
                    CategorySummaryTile(
                        label = "Wasted",
                        duration = DurationFormatter.formatMinutes(today.wastedMinutes),
                        count = wastedCount,
                        dotColor = c.wasted,
                        selected = filterMode == AppsFilterMode.WASTED,
                        activeBg = c.wastedBg,
                        valueColor = c.wasted,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            filterMode = if (filterMode == AppsFilterMode.WASTED) AppsFilterMode.ALL else AppsFilterMode.WASTED
                        },
                        modifier = Modifier.weight(1f)
                    )
                    CategorySummaryTile(
                        label = "Normal",
                        duration = DurationFormatter.formatMinutes(today.neutralMinutes),
                        count = normalCount,
                        dotColor = c.neutral,
                        selected = filterMode == AppsFilterMode.NORMAL,
                        activeBg = c.surfaceMuted,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            filterMode = if (filterMode == AppsFilterMode.NORMAL) AppsFilterMode.ALL else AppsFilterMode.NORMAL
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Compact Time Holders quick banner on main app tabs
        if (filterMode != AppsFilterMode.TIME_HOLDERS && filterMode != AppsFilterMode.CAPSULE) {
            item(key = "apps_time_holders_banner") {
                val enabledTotal = state.timeHolders.count { it.enabled }
                OneUiCard(
                    modifier = Modifier
                        .padding(bottom = 10.dp)
                        .testTag("apps_time_holders_banner"),
                    padding = 14.dp,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        filterMode = AppsFilterMode.TIME_HOLDERS
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (activeHoldCount > 0) c.wasted.copy(alpha = 0.16f)
                                    else c.accentTeal.copy(alpha = 0.14f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LockClock,
                                contentDescription = null,
                                tint = if (activeHoldCount > 0) c.wasted else c.accentTeal,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Time Holders",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = c.textPrimary
                            )
                            Text(
                                text = when {
                                    activeHoldCount > 0 -> "$activeHoldCount active now · ${state.timeHolders.size} schedule${if (state.timeHolders.size == 1) "" else "s"}"
                                    enabledTotal > 0 -> "$enabledTotal active schedule${if (enabledTotal == 1) "" else "s"} configured"
                                    else -> "Lock distracting apps across multiple hours per day"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (activeHoldCount > 0) c.wasted else c.textSecondary
                            )
                        }
                        Text(
                            text = if (state.timeHolders.isEmpty()) "Set up →" else "Manage →",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.accentTeal
                        )
                    }
                }
            }
        }

        // Floating Capsule Controls Panel when Floating Capsule chip is selected
        if (filterMode == AppsFilterMode.CAPSULE) {
            item(key = "apps_capsule_controls") {
                OneUiCard(modifier = Modifier.padding(bottom = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("Floating Capsule Controls", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                            Text("Live overlay pill & drawer alert while a pinned app is open", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                        }
                        Switch(
                            checked = state.preferences.capsuleEnabled,
                            onCheckedChange = { checked ->
                                onToggleCapsule(checked)
                                if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !state.permissions.notificationsGranted) {
                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = c.accentTeal
                            )
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = c.border, thickness = 0.85.dp)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("Auto Hide", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                            Text("Hide from screenshots, recording & full-screen video", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                        }
                        Switch(
                            checked = state.preferences.capsuleAutoHide,
                            onCheckedChange = onToggleCapsuleAutoHide,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = c.accentTeal
                            )
                        )
                    }
                    if (!state.permissions.accessibilityConnected) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.warningBg)
                                .border(0.85.dp, c.warning.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                                .bouncyClickable {
                                    PermissionHelper.launchSafely(context, PermissionHelper.accessibilitySettingsIntent(context))
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = if (state.permissions.accessibilityGranted) {
                                        "Reconnect Smart App Trigger"
                                    } else {
                                        "Enable Smart App Trigger"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = c.warning
                                )
                                Text(
                                    text = if (state.permissions.accessibilityGranted) {
                                        "Toggle REWIND OFF then ON in Accessibility Settings"
                                    } else {
                                        "Instant full-screen app detection with zero idle notification"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary
                                )
                            }
                            Text(
                                text = if (state.permissions.accessibilityGranted) "Fix →" else "Enable →",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = c.warning
                            )
                        }
                    }
                    if (state.preferences.capsuleEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !state.permissions.notificationsGranted) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.accentSoft)
                                .border(0.85.dp, c.accentTeal.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                                .bouncyClickable {
                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("Allow Pill Notification", style = MaterialTheme.typography.labelLarge, color = c.accentTeal)
                                Text("Shows in notification drawer only when an enabled app opens", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                            }
                            Text("Grant →", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.accentTeal)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (capsuleDiagnostics.lastOverlayError != null) c.wastedBg.copy(alpha = 0.55f)
                                else c.surfaceMuted
                            )
                            .border(0.85.dp, c.border, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = when (capsuleDiagnostics.activeEngine) {
                                    CapsuleDiagnosticSnapshot.ENGINE_ACCESSIBILITY -> "Live engine connected"
                                    CapsuleDiagnosticSnapshot.ENGINE_FALLBACK -> "Overlay fallback active"
                                    else -> "Engine not connected"
                                },
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                color = when (capsuleDiagnostics.activeEngine) {
                                    CapsuleDiagnosticSnapshot.ENGINE_ACCESSIBILITY -> c.productive
                                    CapsuleDiagnosticSnapshot.ENGINE_FALLBACK -> c.warning
                                    else -> c.wasted
                                }
                            )
                            Text(
                                text = capsuleDiagnostics.lastOverlayError ?: capsuleDiagnostics.lastDecision,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (capsuleDiagnostics.lastOverlayError != null) c.wasted else c.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onTestPill()
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = c.accentTeal),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("apps_test_pill_button")
                        ) {
                            Text(
                                text = "Test Pill",
                                color = MaterialTheme.colorScheme.onPrimary,
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp)
                            )
                        }
                    }
                }
            }
        }

        if (filterMode == AppsFilterMode.TIME_HOLDERS) {
            item(key = "time_holders_header") {
                OneUiCard(modifier = Modifier.padding(bottom = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("Time Holders", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                            Text(
                                text = "Add multiple daily windows to lock selected or Wasted apps from opening.",
                                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 16.sp),
                                color = c.textSecondary
                            )
                        }
                        Button(
                            onClick = { showCreateEditor = true },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = c.accentTeal),
                            modifier = Modifier.testTag("add_time_holder_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(4.dp))
                            Text("Add Hold", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    if (!state.permissions.accessibilityConnected && !state.permissions.overlayGranted) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.warningBg)
                                .bouncyClickable {
                                    PermissionHelper.launchSafely(context, PermissionHelper.accessibilitySettingsIntent(context))
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = if (state.permissions.accessibilityGranted) "Reconnect Smart App Trigger" else "Smart App Trigger needed",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = c.warning
                                )
                                Text(
                                    text = if (state.permissions.accessibilityGranted) {
                                        "Toggle REWIND OFF then ON in Accessibility Settings"
                                    } else {
                                        "Tap to allow REWIND to detect & hold blocked apps immediately"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary
                                )
                            }
                            Text(if (state.permissions.accessibilityGranted) "Fix →" else "Grant →", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.warning)
                        }
                    } else if (!state.permissions.accessibilityConnected) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.surfaceMuted)
                                .bouncyClickable {
                                    PermissionHelper.launchSafely(context, PermissionHelper.accessibilitySettingsIntent(context))
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = if (state.permissions.accessibilityGranted) "Reconnect Smart App Trigger" else "Enable Smart App Trigger",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = c.accentTeal
                                )
                                Text(
                                    text = if (state.permissions.accessibilityGranted) {
                                        "Toggle REWIND OFF then ON in Accessibility Settings"
                                    } else {
                                        "Recommended for instant app blocking with zero background battery drain"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary
                                )
                            }
                            Text(if (state.permissions.accessibilityGranted) "Fix →" else "Enable →", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.accentTeal)
                        }
                    }
                }
            }

            if (sortedHolders.isEmpty()) {
                item(key = "time_holders_empty") {
                    OneUiCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LockClock,
                                contentDescription = null,
                                tint = c.textTertiary,
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "No Time Holders yet",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = c.textPrimary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Create multiple windows per day (like Morning Work 9a–12p, Study 2p–5p, or Sleep Curfew 11p–7a).",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary
                            )
                        }
                    }
                }
            } else {
                items(
                    items = sortedHolders,
                    key = { "holder_${it.id}" }
                ) { rule ->
                    val isActiveNow = TimeHolderEvaluator.isRuleActiveAt(rule)
                    val targetCount = TimeHolderEvaluator.targetAppCount(rule, state.apps)
                    val targetText = when (rule.targetMode) {
                        TimeHolderTargetMode.ALL_WASTED -> "All Wasted Apps ($targetCount)"
                        TimeHolderTargetMode.CUSTOM_APPS -> {
                            val names = rule.targetPackages.mapNotNull { pkg ->
                                state.apps.firstOrNull { it.packageName == pkg }?.appName
                            }
                            when {
                                names.isEmpty() -> "$targetCount selected app(s)"
                                names.size <= 2 -> names.joinToString(", ")
                                else -> "${names.take(2).joinToString(", ")} +${names.size - 2}"
                            }
                        }
                    }
                    OneUiCard(
                        modifier = Modifier
                            .padding(bottom = 10.dp)
                            .then(
                                if (isActiveNow) {
                                    Modifier.border(1.dp, c.wasted.copy(alpha = 0.35f), RoundedCornerShape(26.dp))
                                } else Modifier
                            )
                            .testTag("time_holder_card_${rule.id}"),
                        containerColor = if (isActiveNow) c.wastedBg.copy(alpha = 0.35f) else c.surfaceGlass,
                        onClick = { editorRule = rule }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    isActiveNow -> c.wasted
                                                    rule.enabled -> c.accentTeal
                                                    else -> c.textTertiary
                                                }
                                            )
                                    )
                                    Text(
                                        text = rule.label,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = c.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    val (badgeText, badgeFg, badgeBg) = when {
                                        isActiveNow -> Triple("ACTIVE NOW", c.wasted, c.wastedBg)
                                        !rule.enabled -> Triple("PAUSED", c.textTertiary, c.surfaceMuted)
                                        else -> Triple("SCHEDULED", c.accentTeal, c.accentSoft)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(badgeBg)
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = badgeText,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = 0.4.sp
                                            ),
                                            color = badgeFg
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "${TimeHolderEvaluator.formatWindow(rule.startMinutes, rule.endMinutes)} · ${TimeHolderDays.formatDays(rule.daysMask)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                    color = c.textPrimary
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = targetText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onDeleteTimeHolder(rule.id) },
                                    modifier = Modifier.testTag("time_holder_delete_${rule.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete ${rule.label}",
                                        tint = c.textTertiary
                                    )
                                }
                                Switch(
                                    checked = rule.enabled,
                                    onCheckedChange = { onToggleTimeHolder(rule.id, it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                        checkedTrackColor = if (isActiveNow) c.wasted else c.accentTeal
                                    ),
                                    modifier = Modifier.testTag("time_holder_toggle_${rule.id}")
                                )
                            }
                        }
                    }
                }
            }
        } else if (filteredEntries.isEmpty()) {
            item(key = "apps_empty") {
                OneUiCard {
                    Text(
                        text = if (filterMode == AppsFilterMode.CAPSULE)
                            "No apps pinned yet. Tap any app in All Apps to pin it to the Floating Capsule."
                        else "No matching apps.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        modifier = Modifier.padding(vertical = 18.dp)
                    )
                }
            }
        } else {
            itemsIndexed(
                items = filteredEntries,
                key = { _, entry -> entry.app.packageName },
                contentType = { _, _ -> if (filterMode == AppsFilterMode.CAPSULE) "capsule_row" else "app_row" }
            ) { idx, entry ->
                val bmp = rememberAppIcon(entry.app.packageName, loadIcon, getCachedIcon)

                Column(modifier = Modifier.fillMaxWidth()) {
                    if (filterMode == AppsFilterMode.CAPSULE) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AppBadgeIcon(app = entry.app, iconBitmap = bmp, size = 40.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.app.appName,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = c.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Today: ${DurationFormatter.formatMinutes(entry.minutes)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = c.textSecondary
                                    )
                                }
                                TextButton(onClick = { onToggleAppPin(entry.app.packageName, false) }) {
                                    Text("Unpin", color = c.wasted)
                                }
                            }
                            Slider(
                                value = entry.app.dailyLimitMinutes.toFloat().coerceIn(0f, 180f),
                                onValueChange = { onUpdateAppLimit(entry.app.packageName, ((it / 5f).roundToInt() * 5)) },
                                valueRange = 0f..180f,
                                colors = SliderDefaults.colors(thumbColor = c.accentTeal, activeTrackColor = c.accentTeal)
                            )
                        }
                    } else {
                        val (catText, catBg) = when (entry.app.category) {
                            AppCategory.PRODUCTIVE -> c.productive to c.productiveBg
                            AppCategory.WASTED -> c.wasted to c.wastedBg
                            AppCategory.NEUTRAL -> c.neutral to c.neutralBg
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .testTag("app_row_${entry.app.appName.lowercase().replace(" ", "_")}")
                                .tactileRowClickable { onOpenAppDetail(entry.app.packageName) }
                                .padding(horizontal = 4.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AppBadgeIcon(app = entry.app, iconBitmap = bmp, size = 40.dp)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = entry.app.appName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(catBg)
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = entry.app.category.label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = catText,
                                            maxLines = 1
                                        )
                                    }
                                    if (entry.app.isPinnedToCapsule) {
                                        Icon(
                                            imageVector = Icons.Outlined.Timer,
                                            contentDescription = null,
                                            tint = c.textTertiary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = DurationFormatter.formatMinutes(entry.minutes),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (entry.app.category == AppCategory.WASTED) c.wasted else c.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                    if (idx < filteredEntries.lastIndex) {
                        HorizontalDivider(color = c.border)
                    }
                }
            }
        }
    }

    if (showCreateEditor || editorRule != null) {
        TimeHolderEditorSheet(
            initialRule = editorRule,
            apps = state.apps,
            loadIcon = loadIcon,
            getCachedIcon = getCachedIcon,
            onDismiss = {
                showCreateEditor = false
                editorRule = null
            },
            onSave = { saved ->
                onSaveTimeHolder(saved)
                showCreateEditor = false
                editorRule = null
            },
            onDelete = if (editorRule != null) { id ->
                onDeleteTimeHolder(id)
                editorRule = null
            } else null
        )
    }
}

@Composable
private fun CategorySummaryTile(
    label: String,
    duration: String,
    count: Int,
    dotColor: Color,
    selected: Boolean,
    activeBg: Color,
    valueColor: Color = RewindTheme.colors.textPrimary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    val bgColor by animateColorAsState(
        targetValue = if (selected) activeBg else c.surfaceGlass,
        animationSpec = tween(180),
        label = "tileBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) dotColor else c.border,
        animationSpec = tween(180),
        label = "tileBorder"
    )
    val selectScale = animateFloatAsState(
        targetValue = if (selected) 1.025f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 460f),
        label = "tileScale"
    )
    Column(
        modifier = modifier
            .graphicsLayer {
                val s = selectScale.value
                scaleX = s
                scaleY = s
            }
            .clip(RoundedCornerShape(20.dp))
            .background(bgColor)
            .border(0.85.dp, borderColor, RoundedCornerShape(20.dp))
            .bouncyClickable(pressedScale = 0.945f, withHaptics = false, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor))
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.textSecondary, maxLines = 1)
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = duration,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text("$count app${if (count == 1) "" else "s"}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = c.textTertiary)
    }
}
