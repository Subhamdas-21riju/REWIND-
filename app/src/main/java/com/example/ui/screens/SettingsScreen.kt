package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CapsuleCorner
import com.example.data.model.RoastTone
import com.example.data.model.ThemePreference
import com.example.domain.DurationFormatter
import com.example.domain.RoastEngine
import com.example.ui.RewindUiState
import com.example.ui.components.OneUiCard
import com.example.ui.components.OneUiFilterChip
import com.example.ui.components.RoastBannerCard
import com.example.ui.components.StaggeredEntrance
import com.example.ui.theme.RewindTheme
import com.example.util.DateUtil
import com.example.util.PermissionHelper
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: RewindUiState,
    onDailyLimitChange: (Int) -> Unit,
    onToggleCapsule: (Boolean) -> Unit,
    onCapsuleAutoSwitch: (Boolean) -> Unit,
    onCapsuleOpacity: (Float) -> Unit,
    onCapsuleScale: (Float) -> Unit,
    onCapsuleCorner: (CapsuleCorner) -> Unit,
    onRoastTone: (RoastTone) -> Unit,
    onTheme: (ThemePreference) -> Unit,
    onDemoMode: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onExportJson: suspend () -> String,
    onExportCsv: suspend () -> String,
    onImportBackup: (String, Boolean) -> Unit,
    onRefreshPermissions: () -> Unit,
    onResetDemoData: () -> Unit,
    onToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val prefs = state.preferences
    var limitSlider by remember(prefs.dailyWastedLimitMinutes) { mutableFloatStateOf(prefs.dailyWastedLimitMinutes.toFloat()) }
    var opacitySlider by remember(prefs.capsuleOpacity) { mutableFloatStateOf(prefs.capsuleOpacity) }
    var scaleSlider by remember(prefs.capsuleScale) { mutableFloatStateOf(prefs.capsuleScale) }
    var showRoastPreview by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onRefreshPermissions()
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

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Daily Accountability Limit
        StaggeredEntrance(0) {
            OneUiCard {
                Text("Accountability Limits", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Daily wasted-time limit", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    Text(
                        text = DurationFormatter.formatMinutes(limitSlider.roundToInt()),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"),
                        color = c.textPrimary
                    )
                }
                Slider(
                    value = limitSlider,
                    onValueChange = { limitSlider = ((it / 15f).roundToInt() * 15).toFloat() },
                    onValueChangeFinished = { onDailyLimitChange(limitSlider.roundToInt()) },
                    valueRange = 30f..360f,
                    colors = SliderDefaults.colors(thumbColor = c.accentTeal, activeTrackColor = c.accentTeal)
                )
            }
        }

        // Floating PiP Capsule Customization
        StaggeredEntrance(1) {
            OneUiCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Floating PiP Capsule", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        Text("Native system overlay live timer", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    }
                    Switch(
                        checked = prefs.capsuleEnabled,
                        onCheckedChange = onToggleCapsule,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.accentTeal),
                        modifier = Modifier.testTag("settings_capsule_switch")
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-switch to foreground app", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    Switch(
                        checked = prefs.capsuleAutoSwitch,
                        onCheckedChange = onCapsuleAutoSwitch,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.accentTeal)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Opacity", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    Text("${(opacitySlider * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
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
                    Text("${(scaleSlider * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                }
                Slider(
                    value = scaleSlider,
                    onValueChange = { scaleSlider = it },
                    onValueChangeFinished = { onCapsuleScale(scaleSlider) },
                    valueRange = 0.85f..1.20f,
                    colors = SliderDefaults.colors(thumbColor = c.accentTeal, activeTrackColor = c.accentTeal)
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CapsuleCorner.entries.forEach { corner ->
                        OneUiFilterChip(corner.label, prefs.capsuleCorner == corner, { onCapsuleCorner(corner) })
                    }
                }
            }
        }

        // Roast Engine & Theme
        StaggeredEntrance(2) {
            OneUiCard {
                Text("Roast Engine & Theme", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Spacer(Modifier.height(10.dp))
                Text("ROAST TONE", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                Spacer(Modifier.height(6.dp))
                SegmentedThreeRow(
                    items = RoastTone.entries.map { it.label },
                    selectedIndex = RoastTone.entries.indexOf(prefs.roastTone),
                    onSelect = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRoastTone(RoastTone.entries[it])
                    }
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
                SegmentedThreeRow(
                    items = ThemePreference.entries.map { it.label },
                    selectedIndex = ThemePreference.entries.indexOf(prefs.themePreference),
                    onSelect = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTheme(ThemePreference.entries[it])
                    }
                )
            }
        }

        // Data Import & Export (SAF)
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
                ) { Text("Import JSON / CSV Backup", color = Color.White, style = MaterialTheme.typography.labelLarge) }
                state.importStatusMessage?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                }
            }
        }

        // Offline Backup & Sync Hub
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
                    ) { Text("Sync Now", color = Color.White, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)) }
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

        // Permissions Hub
        StaggeredEntrance(5) {
            OneUiCard {
                Text("Permissions Hub", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Spacer(Modifier.height(10.dp))
                PermissionBadgeRow("Usage Access", state.permissions.usageAccessGranted) {
                    PermissionHelper.launchSafely(context, PermissionHelper.usageAccessSettingsIntent(context))
                }
                Spacer(Modifier.height(8.dp))
                PermissionBadgeRow("Display Over Other Apps", state.permissions.overlayGranted) {
                    PermissionHelper.launchSafely(context, PermissionHelper.overlaySettingsIntent(context))
                }
                Spacer(Modifier.height(8.dp))
                PermissionBadgeRow("Notifications", state.permissions.notificationsGranted) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else onRefreshPermissions()
                }
                Spacer(Modifier.height(8.dp))
                PermissionBadgeRow("Battery Unrestricted", state.permissions.batteryUnrestricted) {
                    PermissionHelper.launchSafely(context, PermissionHelper.batteryOptimizationIntent(context))
                }
            }
        }

        // Demo Mode Toggle & About REWIND
        StaggeredEntrance(6) {
            OneUiCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Demo Mode (380 Days)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                        Text("Switch between real UsageStats & simulated dataset", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    }
                    Switch(
                        checked = prefs.demoModeEnabled,
                        onCheckedChange = onDemoMode,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.accentTeal),
                        modifier = Modifier.testTag("settings_demo_mode_switch")
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("About REWIND", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                        Text("v1.0 · 100% on-device privacy commitment", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    }
                    TextButton(onClick = { showResetConfirm = true }) {
                        Text("Reset Demo", color = c.wasted, fontWeight = FontWeight.Bold)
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
                    RoastBannerCard(roast = preview, onRefreshRoast = {})
                } else {
                    Text("No wasted app usage yet today. Stay sharp!", style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset Demo Data?") },
            text = { Text("This restores the default 380-day simulated dataset, classifications, and app limits.") },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    onResetDemoData()
                }) { Text("Reset", color = c.wasted, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SegmentedThreeRow(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    val c = RewindTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(c.surfaceMuted)
            .border(1.dp, c.border, CircleShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEachIndexed { idx, label ->
            val sel = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(if (sel) MaterialTheme.colorScheme.surface else Color.Transparent)
                    .clickable { onSelect(idx) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                    color = if (sel) c.textPrimary else c.textSecondary
                )
            }
        }
    }
}

@Composable
private fun PermissionBadgeRow(
    title: String,
    granted: Boolean,
    onOpen: () -> Unit
) {
    val c = RewindTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.surfaceMuted)
            .clickable(onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary)
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (granted) c.productiveBg else c.warningBg)
                .padding(horizontal = 9.dp, vertical = 3.dp)
        ) {
            Text(
                text = if (granted) "Granted" else "Grant →",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (granted) c.productive else c.warning
            )
        }
    }
}
