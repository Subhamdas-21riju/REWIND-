package com.example.ui.screens

import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppCategory
import com.example.domain.DurationFormatter
import com.example.ui.RewindUiState
import com.example.ui.components.AppBadgeIcon
import com.example.ui.components.OneUiCard
import com.example.ui.components.OneUiFilterChip
import com.example.ui.components.StaggeredEntrance
import com.example.ui.components.bouncyClickable
import com.example.ui.components.rememberAppIcon
import com.example.ui.components.tactileRowClickable
import com.example.ui.theme.RewindTheme
import kotlin.math.roundToInt

private enum class AppsFilterMode { ALL, WASTED, PRODUCTIVE, NORMAL, CAPSULE }

@Composable
fun AppsScreen(
    state: RewindUiState,
    loadIcon: (String) -> Bitmap?,
    getCachedIcon: (String) -> Bitmap? = { null },
    onOpenAppDetail: (String) -> Unit,
    onToggleCapsule: (Boolean) -> Unit,
    onToggleCapsuleAutoHide: (Boolean) -> Unit = {},
    onUpdateAppCategory: (String, AppCategory) -> Unit,
    onUpdateAppLimit: (String, Int) -> Unit,
    onToggleAppPin: (String, Boolean) -> Unit,
    topContentPadding: Dp = 0.dp,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    val c = RewindTheme.colors
    val haptics = LocalHapticFeedback.current
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf(AppsFilterMode.ALL) }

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
            }
            matchesSearch && matchesFilter
        }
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

        // Floating Capsule Controls Panel when Floating Capsule chip is selected
        if (filterMode == AppsFilterMode.CAPSULE) {
            item(key = "apps_capsule_controls") {
                OneUiCard(modifier = Modifier.padding(bottom = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Floating Capsule Controls", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                            Text("Live overlay timer for pinned apps", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                        }
                        Switch(
                            checked = state.preferences.capsuleEnabled,
                            onCheckedChange = onToggleCapsule,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = c.accentTeal
                            )
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = c.border)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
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
                }
            }
        }

        if (filteredEntries.isEmpty()) {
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
            .border(1.dp, borderColor, RoundedCornerShape(20.dp))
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
