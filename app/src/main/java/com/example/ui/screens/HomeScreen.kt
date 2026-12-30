package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import com.example.domain.DurationFormatter
import com.example.ui.RewindUiState
import com.example.ui.components.AppBadgeIcon
import com.example.ui.components.HourlyTimelineChart
import com.example.ui.components.OneUiCard
import com.example.ui.components.RoastBannerCard
import com.example.ui.components.ScreenTimeDonutChart
import com.example.ui.components.StaggeredEntrance
import com.example.ui.components.bouncyClickable
import com.example.ui.components.rememberAppIcon
import com.example.ui.components.tactileRowClickable
import com.example.ui.theme.RewindTheme
import com.example.util.DateUtil
import com.example.util.PermissionHelper

@Composable
fun HomeScreen(
    state: RewindUiState,
    loadIcon: (String) -> Bitmap?,
    getCachedIcon: (String) -> Bitmap? = { null },
    onOpenAppDetail: (String) -> Unit,
    onManageApps: () -> Unit,
    onEnableDemo: () -> Unit,
    topContentPadding: Dp = 0.dp,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    val c = RewindTheme.colors
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val today = state.todayAggregate

    var selectedSlice by remember { mutableStateOf<AppCategory?>(null) }
    var selectedHour by remember { mutableIntStateOf(DateUtil.currentHour()) }

    val animUnlocks by animateIntAsState(
        targetValue = today.unlocks,
        animationSpec = tween(360),
        label = "animUnlocks"
    )

    val prodWastedTotal = (today.productiveMinutes + today.wastedMinutes).coerceAtLeast(1)
    val prodShareTarget = if (today.productiveMinutes + today.wastedMinutes > 0) {
        (today.productiveMinutes.toFloat() / prodWastedTotal.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val prodShareAnim by animateFloatAsState(
        targetValue = prodShareTarget,
        animationSpec = spring(dampingRatio = 0.85f),
        label = "focusBalanceAnim"
    )
    val focusDiffMinutes = today.productiveMinutes - today.wastedMinutes

    val appsByPkg = remember(state.apps) { state.apps.associateBy { it.packageName } }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topContentPadding, bottom = 106.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Permission prompt card if live mode & Usage Access missing
        if (!state.preferences.demoModeEnabled && (!state.permissions.usageAccessGranted || !state.permissions.accessibilityGranted)) {
            item(key = "home_permission_prompt") {
                val missingUsage = !state.permissions.usageAccessGranted
                StaggeredEntrance(0) {
                    OneUiCard(containerColor = c.accentSoft) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.QueryStats, contentDescription = null, tint = c.accentTeal)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (missingUsage) "Grant Usage Access" else "Enable Live Accessibility Tracker",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.textPrimary
                                )
                                Text(
                                    text = if (missingUsage) {
                                        "Enable Android Usage Access for 7-day history backfill & real screen time."
                                    } else {
                                        "Turn on REWIND Accessibility Service for exact real-time session tracking & Pop Timer Pill."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                val intent = if (missingUsage) {
                                    PermissionHelper.usageAccessSettingsIntent(context)
                                } else {
                                    PermissionHelper.accessibilitySettingsIntent(context)
                                }
                                PermissionHelper.launchSafely(context, intent)
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = c.accentTeal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_grant_tracking_button")
                        ) { Text("Open Settings", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge) }
                    }
                }
            }
        }

        // TODAY'S SCREEN TIME HERO CARD (Two-column: clean left rows, right interactive Donut Chart)
        item(key = "home_today_card") {
            StaggeredEntrance(1) {
                OneUiCard(modifier = Modifier.testTag("home_today_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val (comparisonText, comparisonColor) = remember(
                        today.totalMinutes,
                        state.yesterdayTotalMinutes,
                        c.productive,
                        c.wasted,
                        c.textTertiary
                    ) {
                        val yMin = state.yesterdayTotalMinutes
                        if (yMin == null) {
                            "Total screen time ≠ wasted time" to c.textTertiary
                        } else {
                            val diff = today.totalMinutes - yMin
                            when {
                                diff < 0 -> "${formatCompactDuration(-diff)} less than yesterday" to c.productive
                                diff > 0 -> "${formatCompactDuration(diff)} more than yesterday" to c.wasted
                                else -> "Same as yesterday" to c.textTertiary
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "TODAY'S SCREEN TIME",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.textSecondary
                            )
                            if (!state.preferences.demoModeEnabled && state.permissions.accessibilityGranted) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(c.productiveBg)
                                        .border(0.75.dp, c.productive.copy(alpha = 0.28f), CircleShape)
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (state.activeSession.appName != null) "LIVE · ${state.activeSession.appName}" else "LIVE",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                                        color = c.productive,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = comparisonText,
                            style = MaterialTheme.typography.bodySmall,
                            color = comparisonColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${today.wastedPercent}% wasted",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (today.wastedPercent >= 50) c.wasted else c.textSecondary
                    )
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Left Side: Clean rows directly on card surface (NO extra grey/colored tiles behind rows)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CleanLegendRow(
                            label = "Productive",
                            percent = today.productivePercent,
                            durationText = DurationFormatter.formatMinutes(today.productiveMinutes),
                            dotColor = c.productive,
                            valueColor = c.textPrimary,
                            isSelected = selectedSlice == AppCategory.PRODUCTIVE,
                            isDimmed = selectedSlice != null && selectedSlice != AppCategory.PRODUCTIVE,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedSlice = if (selectedSlice == AppCategory.PRODUCTIVE) null else AppCategory.PRODUCTIVE
                            }
                        )
                        CleanLegendRow(
                            label = "Normal",
                            percent = today.neutralPercent,
                            durationText = DurationFormatter.formatMinutes(today.neutralMinutes),
                            dotColor = c.neutral,
                            valueColor = c.textPrimary,
                            isSelected = selectedSlice == AppCategory.NEUTRAL,
                            isDimmed = selectedSlice != null && selectedSlice != AppCategory.NEUTRAL,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedSlice = if (selectedSlice == AppCategory.NEUTRAL) null else AppCategory.NEUTRAL
                            }
                        )
                        CleanLegendRow(
                            label = "Wasted",
                            percent = today.wastedPercent,
                            durationText = DurationFormatter.formatMinutes(today.wastedMinutes),
                            dotColor = c.wasted,
                            valueColor = c.wasted,
                            isSelected = selectedSlice == AppCategory.WASTED,
                            isDimmed = selectedSlice != null && selectedSlice != AppCategory.WASTED,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedSlice = if (selectedSlice == AppCategory.WASTED) null else AppCategory.WASTED
                            }
                        )
                    }

                    // Right Side: Interactive Donut Chart
                    ScreenTimeDonutChart(
                        productiveMinutes = today.productiveMinutes,
                        neutralMinutes = today.neutralMinutes,
                        wastedMinutes = today.wastedMinutes,
                        selectedCategory = selectedSlice,
                        onSelectCategory = { selectedSlice = it },
                        chartSize = 148.dp
                    )
                }
                }
            }
        }

        // Daily Accountability KPI Pair (Unlocks & Daily Wasted Limit)
        item(key = "home_kpi_pair") {
            StaggeredEntrance(2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OneUiCard(
                    modifier = Modifier.weight(1f),
                    cornerRadius = 22.dp,
                    padding = 14.dp
                ) {
                    Text("PHONE UNLOCKS", style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp), color = c.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "%,d".format(animUnlocks),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 26.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = c.textPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text("Today's wakeups", style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                }

                OneUiCard(
                    modifier = Modifier.weight(1f),
                    cornerRadius = 22.dp,
                    padding = 14.dp
                ) {
                    Text("FOCUS BALANCE", style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp), color = c.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    val focusText = when {
                        today.productiveMinutes == 0 && today.wastedMinutes == 0 -> "0m"
                        focusDiffMinutes >= 0 -> "+${DurationFormatter.formatMinutes(focusDiffMinutes)}"
                        else -> "-${DurationFormatter.formatMinutes(-focusDiffMinutes)}"
                    }
                    val focusColor = when {
                        today.productiveMinutes == 0 && today.wastedMinutes == 0 -> c.textPrimary
                        focusDiffMinutes >= 0 -> c.productive
                        else -> c.wasted
                    }
                    AnimatedContent(
                        targetState = focusText to focusColor,
                        transitionSpec = { (fadeIn(tween(180)) + slideInVertically { it / 5 }) togetherWith fadeOut(tween(110)) },
                        label = "focusBalanceValue"
                    ) { (txt, col) ->
                        Text(
                            text = txt,
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontSize = 22.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = col,
                            maxLines = 1
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${DurationFormatter.formatMinutes(today.productiveMinutes)} prod · ${DurationFormatter.formatMinutes(today.wastedMinutes)} wasted",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(8.dp))
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(CircleShape)
                    ) {
                        val radius = CornerRadius(size.height / 2f, size.height / 2f)
                        if (today.productiveMinutes == 0 && today.wastedMinutes == 0) {
                            drawRoundRect(color = c.surfaceMuted, size = size, cornerRadius = radius)
                        } else {
                            val gapPx = 3.dp.toPx()
                            val prodW = (size.width * prodShareAnim - gapPx * 0.5f).coerceAtLeast(0f)
                            val wastedX = (prodW + gapPx).coerceAtMost(size.width)
                            val wastedW = (size.width - wastedX).coerceAtLeast(0f)
                            if (prodW > 0f) {
                                drawRoundRect(
                                    color = c.productive,
                                    topLeft = Offset.Zero,
                                    size = Size(prodW, size.height),
                                    cornerRadius = radius
                                )
                            }
                            if (wastedW > 0f) {
                                drawRoundRect(
                                    color = c.wasted,
                                    topLeft = Offset(wastedX, 0f),
                                    size = Size(wastedW, size.height),
                                    cornerRadius = radius
                                )
                            }
                        }
                    }
                }
            }
        }
        }

        // Contextual Roast Banner
        state.roastAlert?.let { roast ->
            item(key = "home_roast_banner") {
                StaggeredEntrance(3) {
                    RoastBannerCard(roast = roast)
                }
            }
        }

        // 24-Hour Usage Timeline
        item(key = "home_hourly_timeline") {
            StaggeredEntrance(4) {
                OneUiCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("24-Hour Timeline", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        Text("Today's hourly screen activity", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    }
                    Text("Tap a bar", style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                }
                Spacer(Modifier.height(12.dp))
                HourlyTimelineChart(
                    buckets = state.todayHourly,
                    categoryForPackage = { pkg -> appsByPkg[pkg]?.category ?: AppCategory.NEUTRAL },
                    appNameForPackage = { pkg -> appsByPkg[pkg]?.appName ?: "App" },
                    selectedHour = selectedHour,
                    onSelectHour = { selectedHour = it }
                )
                }
            }
        }

        // Top Apps Today
        item(key = "home_top_apps") {
            StaggeredEntrance(5) {
                OneUiCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Top Apps Today", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    Text(
                        text = "Manage →",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                        color = c.accentTeal,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .bouncyClickable(pressedScale = 0.93f, onClick = onManageApps)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))

                val topEntries = remember(today.appEntries) { today.appEntries.filter { it.minutes > 0 }.take(5) }
                if (topEntries.isEmpty()) {
                    Text(
                        text = "No app activity recorded for today yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        modifier = Modifier.padding(vertical = 14.dp)
                    )
                } else {
                    topEntries.forEachIndexed { idx, entry ->
                        val iconBmp = rememberAppIcon(entry.app.packageName, loadIcon, getCachedIcon)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .tactileRowClickable { onOpenAppDetail(entry.app.packageName) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AppBadgeIcon(app = entry.app, iconBitmap = iconBmp, size = 40.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.app.appName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${entry.app.category.label} · ${entry.opens} opens",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary
                                )
                            }
                            Text(
                                text = DurationFormatter.formatMinutes(entry.minutes),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (entry.app.category == AppCategory.WASTED) c.wasted else c.textPrimary
                            )
                        }
                        if (idx < topEntries.lastIndex) {
                            HorizontalDivider(color = c.border)
                        }
                    }
                }
            }
        }
    }
}
}

@Composable
private fun CleanLegendRow(
    label: String,
    percent: Int,
    durationText: String,
    dotColor: Color,
    valueColor: Color,
    isSelected: Boolean,
    isDimmed: Boolean,
    onClick: () -> Unit
) {
    val alpha by animateFloatAsState(
        targetValue = if (isDimmed) 0.36f else 1f,
        animationSpec = tween(180),
        label = "legendAlpha"
    )
    val rowScale = animateFloatAsState(
        targetValue = when {
            isSelected -> 1.035f
            isDimmed -> 0.985f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.60f, stiffness = 450f),
        label = "legendScale"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val s = rowScale.value
                scaleX = s
                scaleY = s
            }
            .clip(RoundedCornerShape(10.dp))
            .bouncyClickable(pressedScale = 0.945f, withHaptics = false, onClick = onClick)
            .padding(vertical = 2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor.copy(alpha = alpha))
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "$label · $percent%",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                color = RewindTheme.colors.textSecondary.copy(alpha = alpha)
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = durationText,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFeatureSettings = "tnum"
            ),
            color = valueColor.copy(alpha = alpha),
            maxLines = 1
        )
    }
}

private fun formatCompactDuration(minutes: Int): String {
    val total = minutes.coerceAtLeast(0)
    val h = total / 60
    val m = total % 60
    return when {
        h == 0 -> "${m}m"
        m == 0 -> "${h}h"
        else -> "${h}h ${m}m"
    }
}
