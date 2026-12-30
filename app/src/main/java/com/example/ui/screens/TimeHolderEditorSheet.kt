package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppCategory
import com.example.data.model.AppMeta
import com.example.data.model.TimeHolderRule
import com.example.data.model.TimeHolderTargetMode
import com.example.domain.TimeHolderDays
import com.example.domain.TimeHolderEvaluator
import com.example.ui.components.AppBadgeIcon
import com.example.ui.components.GlidingSegmentedRow
import com.example.ui.components.bouncyClickable
import com.example.ui.components.rememberAppIcon
import com.example.ui.theme.RewindTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeHolderEditorSheet(
    initialRule: TimeHolderRule?,
    preselectedPackage: String? = null,
    apps: List<AppMeta>,
    loadIcon: (String) -> Bitmap?,
    getCachedIcon: (String) -> Bitmap? = { null },
    onDismiss: () -> Unit,
    onSave: (TimeHolderRule) -> Unit,
    onDelete: ((Long) -> Unit)? = null
) {
    val c = RewindTheme.colors
    val haptics = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var label by remember(initialRule, preselectedPackage) {
        mutableStateOf(
            initialRule?.label ?: when {
                preselectedPackage != null -> {
                    val appName = apps.firstOrNull { it.packageName == preselectedPackage }?.appName
                    if (appName != null) "$appName Hold" else "App Hold"
                }
                else -> "Deep Work"
            }
        )
    }
    var startMinutes by remember(initialRule) {
        mutableIntStateOf(initialRule?.startMinutes ?: (9 * 60))
    }
    var endMinutes by remember(initialRule) {
        mutableIntStateOf(initialRule?.endMinutes ?: (12 * 60))
    }
    var daysMask by remember(initialRule) {
        mutableIntStateOf(initialRule?.daysMask ?: TimeHolderDays.ALL_DAYS_MASK)
    }
    var targetMode by remember(initialRule, preselectedPackage) {
        mutableStateOf(
            initialRule?.targetMode ?: if (preselectedPackage != null) {
                TimeHolderTargetMode.CUSTOM_APPS
            } else {
                TimeHolderTargetMode.ALL_WASTED
            }
        )
    }
    var selectedPackages by remember(initialRule, preselectedPackage) {
        mutableStateOf(
            initialRule?.targetPackages ?: if (preselectedPackage != null) {
                setOf(preselectedPackage)
            } else {
                apps.filter { it.category == AppCategory.WASTED }.map { it.packageName }.toSet()
            }
        )
    }
    var appSearch by remember { mutableStateOf("") }
    var editingStartTime by remember { mutableStateOf<Boolean?>(null) }

    val filteredApps = remember(apps, appSearch, selectedPackages) {
        val q = appSearch.trim().lowercase()
        apps
            .filter { q.isEmpty() || it.appName.lowercase().contains(q) }
            .sortedWith(
                compareByDescending<AppMeta> { it.packageName in selectedPackages }
                    .thenBy { it.category != AppCategory.WASTED }
                    .thenBy { it.appName.lowercase() }
            )
    }

    val isOvernight = endMinutes < startMinutes
    val targetSummary = when (targetMode) {
        TimeHolderTargetMode.ALL_WASTED -> {
            val count = apps.count { it.category == AppCategory.WASTED }
            "Holds $count Wasted app${if (count == 1) "" else "s"}"
        }
        TimeHolderTargetMode.CUSTOM_APPS -> {
            val count = selectedPackages.size
            "Holds $count selected app${if (count == 1) "" else "s"}"
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.wasted.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LockClock,
                            contentDescription = null,
                            tint = c.wasted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (initialRule == null) "New Time Holder" else "Edit Time Holder",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.textPrimary
                        )
                        Text(
                            text = "Block distracting apps during this window",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary
                        )
                    }
                }
                if (isOvernight) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.accentBlue.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Overnight",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.accentBlue
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Label input + quick preset chips
            Text("HOLDER NAME", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = label,
                onValueChange = { if (it.length <= 36) label = it },
                placeholder = { Text("e.g. Morning Focus", color = c.textTertiary) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = c.surfaceMuted,
                    unfocusedContainerColor = c.surfaceMuted,
                    focusedBorderColor = c.accentTeal,
                    unfocusedBorderColor = c.border
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("time_holder_label_input")
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Deep Work", "Study Block", "Afternoon Hold", "Sleep Curfew").forEach { preset ->
                    Box(
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(CircleShape)
                            .background(if (label == preset) c.accentTeal.copy(alpha = 0.16f) else c.surfaceMuted)
                            .border(
                                width = 1.dp,
                                color = if (label == preset) c.accentTeal else c.border,
                                shape = CircleShape
                            )
                            .bouncyClickable { label = preset }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = preset,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (label == preset) c.accentTeal else c.textSecondary
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Time Window (Start -> End)
            Text("RESTRICTED TIME WINDOW", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TimeSlotCard(
                    title = "FROM",
                    timeText = TimeHolderEvaluator.formatTimeMinutes(startMinutes),
                    onClick = { editingStartTime = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("time_holder_start_btn")
                )
                TimeSlotCard(
                    title = "UNTIL",
                    timeText = TimeHolderEvaluator.formatTimeMinutes(endMinutes),
                    onClick = { editingStartTime = false },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("time_holder_end_btn")
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple("9a – 12p", 9 * 60, 12 * 60),
                    Triple("2p – 5p", 14 * 60, 17 * 60),
                    Triple("8p – 10p", 20 * 60, 22 * 60),
                    Triple("11p – 7a", 23 * 60, 7 * 60)
                ).forEach { (chipLabel, s, e) ->
                    val selected = startMinutes == s && endMinutes == e
                    Box(
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(CircleShape)
                            .background(if (selected) c.accentTeal.copy(alpha = 0.16f) else c.surfaceMuted)
                            .border(1.dp, if (selected) c.accentTeal else c.border, CircleShape)
                            .bouncyClickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                startMinutes = s
                                endMinutes = e
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = chipLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (selected) c.accentTeal else c.textSecondary
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Repeat Days
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("REPEAT DAYS", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                Text(
                    text = TimeHolderDays.formatDays(daysMask),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = c.accentTeal
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TimeHolderDays.shortLabels.forEachIndexed { idx, letter ->
                    val active = TimeHolderDays.isDayEnabled(daysMask, idx)
                    val bg by animateColorAsState(
                        targetValue = if (active) c.accentTeal else c.surfaceMuted,
                        animationSpec = tween(150),
                        label = "dayBg$idx"
                    )
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(bg)
                            .border(1.dp, if (active) c.accentTeal else c.border, CircleShape)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                daysMask = TimeHolderDays.toggleDay(daysMask, idx)
                            }
                            .testTag("time_holder_day_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = letter,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (active) Color.White else c.textSecondary
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "Every day" to TimeHolderDays.ALL_DAYS_MASK,
                    "Weekdays" to TimeHolderDays.WEEKDAYS_MASK,
                    "Weekends" to TimeHolderDays.WEEKENDS_MASK
                ).forEach { (txt, mask) ->
                    val selected = daysMask == mask
                    Box(
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(CircleShape)
                            .background(if (selected) c.accentTeal.copy(alpha = 0.14f) else c.surfaceMuted)
                            .border(1.dp, if (selected) c.accentTeal else c.border, CircleShape)
                            .bouncyClickable { daysMask = mask }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = txt,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (selected) c.accentTeal else c.textSecondary
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Apps Target Mode
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("APPS TO HOLD", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                if (targetMode == TimeHolderTargetMode.CUSTOM_APPS && selectedPackages.isNotEmpty()) {
                    Text(
                        text = "${selectedPackages.size} selected · Clear",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = c.accentTeal,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { selectedPackages = emptySet() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            GlidingSegmentedRow(
                items = TimeHolderTargetMode.entries.map { it.label },
                selectedIndex = TimeHolderTargetMode.entries.indexOf(targetMode),
                onSelect = { targetMode = TimeHolderTargetMode.entries[it] },
                testTags = listOf("time_holder_target_wasted", "time_holder_target_custom")
            )

            AnimatedVisibility(
                visible = targetMode == TimeHolderTargetMode.CUSTOM_APPS,
                enter = fadeIn(tween(160)) + expandVertically(tween(200)),
                exit = fadeOut(tween(120)) + shrinkVertically(tween(160))
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    OutlinedTextField(
                        value = appSearch,
                        onValueChange = { appSearch = it },
                        placeholder = { Text("Filter apps...", style = MaterialTheme.typography.bodySmall, color = c.textTertiary) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = c.textTertiary, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = c.surfaceMuted,
                            unfocusedContainerColor = c.surfaceMuted,
                            focusedBorderColor = c.accentTeal,
                            unfocusedBorderColor = c.border
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(c.surfaceMuted)
                            .border(1.dp, c.border, RoundedCornerShape(18.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 4.dp)
                    ) {
                        filteredApps.take(40).forEach { app ->
                            val checked = app.packageName in selectedPackages
                            val bmp = rememberAppIcon(app.packageName, loadIcon, getCachedIcon)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .clickable {
                                        selectedPackages = if (checked) {
                                            selectedPackages - app.packageName
                                        } else {
                                            selectedPackages + app.packageName
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AppBadgeIcon(app = app, iconBitmap = bmp, size = 32.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = c.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = app.category.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = if (app.category == AppCategory.WASTED) c.wasted else c.textTertiary
                                    )
                                }
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        selectedPackages = if (isChecked) {
                                            selectedPackages + app.packageName
                                        } else {
                                            selectedPackages - app.packageName
                                        }
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = c.accentTeal)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Preview summary pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surfaceMuted)
                    .border(1.dp, c.border, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "$targetSummary · ${TimeHolderEvaluator.formatWindow(startMinutes, endMinutes)} · ${TimeHolderDays.formatDays(daysMask)}",
                    style = MaterialTheme.typography.labelSmall.copy(lineHeight = 18.sp),
                    color = c.textSecondary
                )
            }

            Spacer(Modifier.height(16.dp))

            val canSave = targetMode == TimeHolderTargetMode.ALL_WASTED || selectedPackages.isNotEmpty()
            Button(
                onClick = {
                    val cleanRule = TimeHolderRule(
                        id = initialRule?.id ?: 0L,
                        label = label.trim().ifBlank { "Time Holder" },
                        startMinutes = startMinutes,
                        endMinutes = endMinutes,
                        daysMask = daysMask,
                        targetMode = targetMode,
                        targetPackages = if (targetMode == TimeHolderTargetMode.CUSTOM_APPS) selectedPackages else emptySet(),
                        enabled = initialRule?.enabled ?: true
                    )
                    onSave(cleanRule)
                },
                enabled = canSave,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = c.accentTeal),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("time_holder_save_button")
            ) {
                Text(
                    text = if (initialRule == null) "Save Time Holder" else "Update Time Holder",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }

            if (initialRule != null && onDelete != null) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onDelete(initialRule.id) },
                    shape = CircleShape,
                    border = BorderStroke(1.dp, c.wasted.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("time_holder_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = c.wasted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Delete Time Holder",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = c.wasted
                    )
                }
            }
        }
    }

    editingStartTime?.let { isStart ->
        val currentMin = if (isStart) startMinutes else endMinutes
        val pickerState = rememberTimePickerState(
            initialHour = currentMin / 60,
            initialMinute = currentMin % 60,
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { editingStartTime = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = if (isStart) "Select Start Time" else "Select Unlock Time",
                    color = c.textPrimary
                )
            },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = pickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val total = pickerState.hour * 60 + pickerState.minute
                        if (isStart) startMinutes = total else endMinutes = total
                        editingStartTime = null
                    }
                ) {
                    Text("Set Time", color = c.accentTeal, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingStartTime = null }) {
                    Text("Cancel", color = c.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun TimeSlotCard(
    title: String,
    timeText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    Column(
        modifier = modifier
            .heightIn(min = 66.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(c.surfaceMuted)
            .border(1.dp, c.border, RoundedCornerShape(18.dp))
            .bouncyClickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(
                imageVector = Icons.Rounded.AccessTime,
                contentDescription = null,
                tint = c.accentTeal,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                color = c.textSecondary
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = timeText,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                fontFeatureSettings = "tnum"
            ),
            color = c.textPrimary
        )
    }
}
