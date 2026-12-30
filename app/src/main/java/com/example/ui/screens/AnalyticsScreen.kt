package com.example.ui.screens

import android.app.DatePickerDialog
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppCategory
import com.example.data.model.DateRangePreset
import com.example.domain.DurationFormatter
import com.example.ui.RewindUiState
import com.example.ui.WrappedState
import com.example.ui.components.AppBadgeIcon
import com.example.ui.components.DailyComparisonBarChart
import com.example.ui.components.GlidingSegmentedRow
import com.example.ui.components.OneUiCard
import com.example.ui.components.ScreenTimeDonutChart
import com.example.ui.components.StaggeredEntrance
import com.example.ui.components.WeeklyHourlyHeatmapCard
import com.example.ui.components.YearlyTrendLineChart
import com.example.ui.components.bouncyClickable
import com.example.ui.components.rememberAppIcon
import com.example.ui.components.tactileRowClickable
import com.example.ui.theme.RewindTheme
import com.example.ui.theme.WrappedMagenta
import com.example.ui.theme.WrappedPurple
import com.example.ui.theme.WrappedSpotifyGreen
import com.example.util.DateUtil
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    state: RewindUiState,
    loadIcon: (String) -> Bitmap?,
    getCachedIcon: (String) -> Bitmap? = { null },
    onSelectPreset: (DateRangePreset) -> Unit,
    onApplyCustomRange: (String, String) -> Unit,
    onOpenWrappedHub: () -> Unit,
    onOpenAppDetail: (String) -> Unit,
    onNavigateToApps: () -> Unit = {},
    topContentPadding: Dp = 0.dp,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    val c = RewindTheme.colors
    var showMoreSheet by remember { mutableStateOf(false) }
    var donutFilter by remember { mutableStateOf<AppCategory?>(null) }
    var focusedDailyBarDateKey by remember(state.allSortedDates.lastOrNull()) {
        mutableStateOf(state.allSortedDates.lastOrNull() ?: DateUtil.todayKey())
    }
    val appsByPkg = remember(state.apps) { state.apps.associateBy { it.packageName } }
    val syncedWeekKeys = remember(focusedDailyBarDateKey) { DateUtil.weekDayKeysSundayFirst(focusedDailyBarDateKey) }
    val syncedWeekLabel = remember(focusedDailyBarDateKey) { DateUtil.weekLabel(focusedDailyBarDateKey) }

    val stats = state.analyticsAggregate
    val regret = state.regretSummary
    val wState = state.wrappedState
    val presetDisplayLabel = when (state.analyticsPreset) {
        DateRangePreset.TODAY -> "Today"
        DateRangePreset.WEEK -> "Week"
        DateRangePreset.MONTH -> "Month"
        DateRangePreset.QUARTER -> "90d"
        DateRangePreset.YEAR -> "Year"
        DateRangePreset.ALL -> "All Time"
        DateRangePreset.CUSTOM -> "Custom"
    }
    val moreLabel = when (state.analyticsPreset) {
        DateRangePreset.QUARTER -> "90d ▾"
        DateRangePreset.YEAR -> "Year ▾"
        DateRangePreset.ALL -> "All ▾"
        DateRangePreset.CUSTOM -> "Custom ▾"
        else -> "More ▾"
    }

    val breakdownEntries = remember(stats.appEntries) { stats.appEntries.filter { it.minutes > 0 } }
    val topBreakdownEntries = remember(breakdownEntries) { breakdownEntries.take(5) }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topContentPadding, bottom = 106.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top Segmented Date Filter Bar: Today | Week | Month | More ▾
        item(key = "analytics_preset_bar") {
            StaggeredEntrance(0) {
                val presetBarIndex = when (state.analyticsPreset) {
                    DateRangePreset.TODAY -> 0
                    DateRangePreset.WEEK -> 1
                    DateRangePreset.MONTH -> 2
                    else -> 3
                }
                GlidingSegmentedRow(
                    items = listOf(
                        DateRangePreset.TODAY.label,
                        DateRangePreset.WEEK.label,
                        DateRangePreset.MONTH.label,
                        moreLabel
                    ),
                    selectedIndex = presetBarIndex,
                    onSelect = { idx ->
                        when (idx) {
                            0 -> onSelectPreset(DateRangePreset.TODAY)
                            1 -> onSelectPreset(DateRangePreset.WEEK)
                            2 -> onSelectPreset(DateRangePreset.MONTH)
                            else -> showMoreSheet = true
                        }
                    },
                    verticalPadding = 10.dp,
                    testTags = listOf(
                        "analytics_preset_today",
                        "analytics_preset_week",
                        "analytics_preset_month",
                        "analytics_preset_more"
                    )
                )
            }
        }

        // TIME YOU VANISHED — Red Regret Calculator Hero Card Synced to Top Filter
        item(key = "analytics_regret_hero") {
            StaggeredEntrance(1) {
            val activeRegretMinutes = stats.wastedMinutes
            val regretDays = activeRegretMinutes / 1440

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF14161B), Color(0xFF1E222A))))
                    .border(0.85.dp, Color(0x2EFFFFFF), RoundedCornerShape(26.dp))
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TIME YOU VANISHED · ${presetDisplayLabel.uppercase()}",
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.5.sp, letterSpacing = 0.8.sp),
                        color = Color.White.copy(alpha = 0.65f)
                    )
                    regret.weekOverWeekDeltaPercent?.let { delta ->
                        val (trendLabel, trendTextColor, trendBgColor) = when {
                            delta < 0 -> Triple("↓ ${-delta}% vs last wk", Color(0xFF3CC2B2), Color(0x283CC2B2))
                            delta > 0 -> Triple("↑ +$delta% vs last wk", Color(0xFFFF5C77), Color(0x2AFF5C77))
                            else -> Triple("0% vs last wk", Color(0xFFB0B6C2), Color(0x1EFFFFFF))
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(trendBgColor)
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                                .testTag("analytics_wow_trend_pill")
                        ) {
                            Text(
                                text = trendLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = trendTextColor,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                AnimatedContent(
                    targetState = DurationFormatter.formatDaysHoursMinutes(activeRegretMinutes),
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(110)) },
                    label = "regretDuration"
                ) { durationText ->
                    Text(
                        text = durationText,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 26.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = Color(0xFFFF4567)
                    )
                }
                Spacer(Modifier.height(6.dp))
                val wowSubtext = if (state.analyticsPreset == DateRangePreset.WEEK && regret.previousWeekWasted > 0) {
                    "7d wasted: ${DurationFormatter.formatMinutes(regret.weekWasted)} vs ${DurationFormatter.formatMinutes(regret.previousWeekWasted)} prior week."
                } else {
                    if (regretDays >= 1) "That's $regretDays full day${if (regretDays == 1) "" else "s"} lost in this view. What did you get in return?"
                    else "Keep an eye on the clock—small daily leaks compound into weeks per year."
                }
                Text(
                    text = wowSubtext,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                    color = Color.White.copy(alpha = 0.80f)
                )

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RegretStatCell("Daily Avg", DurationFormatter.formatMinutes(stats.avgDailyWasted), Modifier.weight(1f))
                    RegretStatCell("Weekly Avg", DurationFormatter.formatMinutes(stats.avgDailyWasted * 7f), Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RegretStatCell("Most Wasteful", stats.topWastedApp?.app?.appName ?: "None", Modifier.weight(1f))
                    RegretStatCell("Wasted (Est.)", "${stats.wastedPercent}%", Modifier.weight(1f))
                }
            }
        }
        }

        // REWIND WRAPPED CAPSULE BAR (Navigation capsule silhouette with abstract generative design)
        item(key = "analytics_wrapped_bar") {
            StaggeredEntrance(2) {
                WrappedCapsuleBar(
                    wrappedState = wState,
                    onClick = onOpenWrappedHub
                )
            }
        }

        // Classification Balance Donut
        item(key = "analytics_donut") {
            StaggeredEntrance(3) {
            OneUiCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Classification Balance", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        Text("Based on app categories · $presetDisplayLabel", style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    ScreenTimeDonutChart(
                        productiveMinutes = stats.productiveMinutes,
                        neutralMinutes = stats.neutralMinutes,
                        wastedMinutes = stats.wastedMinutes,
                        selectedCategory = donutFilter,
                        onSelectCategory = { donutFilter = it },
                        chartSize = 128.dp
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompactStatLine("Productive", DurationFormatter.formatMinutes(stats.productiveMinutes), c.productive)
                        CompactStatLine("Normal", DurationFormatter.formatMinutes(stats.neutralMinutes), c.neutral)
                        CompactStatLine("Wasted", DurationFormatter.formatMinutes(stats.wastedMinutes), c.wasted)
                        Text(
                            text = "Daily avg total: ${DurationFormatter.formatMinutes(stats.avgDailyTotal)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textTertiary
                        )
                    }
                }
            }
        }
        }

        // Daily Comparison Bar Chart (Card-free horizontally swipeable timeline with live Wxx week badge)
        item(key = "analytics_daily_bars") {
            StaggeredEntrance(4) {
                DailyComparisonBarChart(
                    days = state.allTimePreview.dailySeries,
                    headerTitle = "Daily Usage Comparison",
                    onVisibleDateChanged = { focusedDailyBarDateKey = it },
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }
        }

        // Weekly Hourly Activity Heatmap Card synced to the swiped week
        item(key = "analytics_weekly_hourly_heatmap") {
            StaggeredEntrance(4) {
                OneUiCard {
                    WeeklyHourlyHeatmapCard(
                        weekDayKeys = syncedWeekKeys,
                        weekLabel = syncedWeekLabel,
                        hourlyByDate = state.hourlyByDate,
                        appNameForPackage = { pkg -> appsByPkg[pkg]?.appName ?: "App" }
                    )
                }
            }
        }

        // 12-Month 3-Series Yearly Trend Line Chart
        item(key = "analytics_yearly_trend") {
            StaggeredEntrance(5) {
            OneUiCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("12-Month Yearly Trend", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    Text("Tap to inspect", style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                }
                Spacer(Modifier.height(10.dp))
                YearlyTrendLineChart(points = state.trend12Months)
            }
        }
        }

        // App-Wise Breakdown (Top 5 + More option transferring to Apps tab)
        item(key = "analytics_breakdown_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "App-Wise Breakdown",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary
                )
                Text(
                    text = "More →",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                    color = c.accentTeal,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .bouncyClickable(pressedScale = 0.92f, onClick = onNavigateToApps)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("analytics_breakdown_more_button")
                )
            }
        }
        if (topBreakdownEntries.isEmpty()) {
            item(key = "analytics_breakdown_empty") {
                OneUiCard {
                    Text("No app usage found in this date range.", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
            }
        } else {
            itemsIndexed(
                items = topBreakdownEntries,
                key = { _, entry -> entry.app.packageName },
                contentType = { _, _ -> "analytics_app_row" }
            ) { idx, entry ->
                val bmp = rememberAppIcon(entry.app.packageName, loadIcon, getCachedIcon)
                val rowShape = when {
                    topBreakdownEntries.size == 1 -> RoundedCornerShape(24.dp)
                    idx == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 12.dp, bottomEnd = 12.dp)
                    idx == topBreakdownEntries.lastIndex -> RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
                    else -> RoundedCornerShape(14.dp)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(rowShape)
                        .background(c.surfaceGlass)
                        .border(0.85.dp, c.border, rowShape)
                        .tactileRowClickable { onOpenAppDetail(entry.app.packageName) }
                        .padding(vertical = 11.dp, horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AppBadgeIcon(app = entry.app, iconBitmap = bmp, size = 38.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.app.appName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${entry.app.category.label} · ${entry.opens} opens", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    }
                    Text(
                        text = DurationFormatter.formatMinutes(entry.minutes),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                        color = if (entry.app.category == AppCategory.WASTED) c.wasted else c.textPrimary
                    )
                }
            }
            if (breakdownEntries.size > 5) {
                item(key = "analytics_breakdown_more_footer") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(c.surfaceMuted)
                            .border(0.85.dp, c.border, CircleShape)
                            .bouncyClickable(pressedScale = 0.96f, onClick = onNavigateToApps)
                            .padding(vertical = 12.dp, horizontal = 16.dp)
                            .testTag("analytics_breakdown_view_all"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "More (${breakdownEntries.size - 5} more apps in Apps) →",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
                            color = c.accentTeal
                        )
                    }
                }
            }
        }
    }

    if (showMoreSheet) {
        MoreDateRangesSheet(
            state = state,
            onDismiss = { showMoreSheet = false },
            onSelectPreset = {
                onSelectPreset(it)
                showMoreSheet = false
            },
            onApplyCustom = { s, e ->
                onApplyCustomRange(s, e)
                showMoreSheet = false
            }
        )
    }
}

@Composable
private fun RegretStatCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.75.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.62f))
        Spacer(Modifier.height(2.dp))
        AnimatedContent(
            targetState = value,
            transitionSpec = { (fadeIn(tween(180)) + slideInVertically { it / 4 }) togetherWith fadeOut(tween(110)) },
            label = "regretCell"
        ) { v ->
            Text(
                text = v,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun WrappedCapsuleBar(
    wrappedState: WrappedState,
    onClick: () -> Unit
) {
    val subtitleText = if (wrappedState.isUnlocked) {
        val latestName = wrappedState.latestEndedMonth?.monthTitle ?: DateUtil.currentMonthName()
        "$latestName ready · Tap for archive"
    } else {
        "Unlock countdown · ${wrappedState.daysTracked}/30d"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clip(CircleShape)
            .background(Color(0xFF0C1018))
            .border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape)
            .bouncyClickable(pressedScale = 0.965f, onClick = onClick)
            .testTag("analytics_wrapped_bar")
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            // Abstract layered aurora waves inside the capsule silhouette
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(WrappedPurple.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(size.width * 0.16f, size.height * 0.20f),
                    radius = size.width * 0.34f
                ),
                center = Offset(size.width * 0.16f, size.height * 0.20f),
                radius = size.width * 0.34f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(WrappedMagenta.copy(alpha = 0.42f), Color.Transparent),
                    center = Offset(size.width * 0.56f, size.height * 0.95f),
                    radius = size.width * 0.32f
                ),
                center = Offset(size.width * 0.56f, size.height * 0.95f),
                radius = size.width * 0.32f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(WrappedSpotifyGreen.copy(alpha = 0.45f), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.15f),
                    radius = size.width * 0.30f
                ),
                center = Offset(size.width * 0.88f, size.height * 0.15f),
                radius = size.width * 0.30f
            )

            val wave = Path().apply {
                moveTo(0f, size.height * 0.72f)
                cubicTo(
                    size.width * 0.28f, size.height * 0.12f,
                    size.width * 0.62f, size.height * 1.10f,
                    size.width, size.height * 0.34f
                )
            }
            drawPath(
                path = wave,
                brush = Brush.horizontalGradient(
                    listOf(
                        WrappedSpotifyGreen.copy(alpha = 0.55f),
                        Color(0xFF38BDF8).copy(alpha = 0.48f),
                        WrappedMagenta.copy(alpha = 0.55f)
                    )
                ),
                style = Stroke(width = 3.dp.toPx())
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(WrappedSpotifyGreen, Color(0xFF2563EB), WrappedMagenta)
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "REWIND WRAPPED",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    ),
                    color = Color.White
                )
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = Color.White.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    .padding(start = 11.dp, end = 7.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (wrappedState.isUnlocked) "Open" else "${wrappedState.daysTracked}/30d",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (wrappedState.isUnlocked) WrappedSpotifyGreen else Color.White
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = if (wrappedState.isUnlocked) WrappedSpotifyGreen else Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun CompactStatLine(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
            Text(label, style = MaterialTheme.typography.bodySmall, color = RewindTheme.colors.textSecondary)
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = if (label == "Wasted") color else RewindTheme.colors.textPrimary
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoreDateRangesSheet(
    state: RewindUiState,
    onDismiss: () -> Unit,
    onSelectPreset: (DateRangePreset) -> Unit,
    onApplyCustom: (String, String) -> Unit
) {
    val c = RewindTheme.colors
    val context = LocalContext.current
    var startDate by remember {
        mutableStateOf(state.customStartDate ?: state.allSortedDates.takeLast(14).firstOrNull() ?: DateUtil.todayKey())
    }
    var endDate by remember {
        mutableStateOf(state.customEndDate ?: state.allSortedDates.lastOrNull() ?: DateUtil.todayKey())
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("More Date Ranges", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
            Text("Preview totals from your archived usage history", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)

            PresetPreviewRow(
                title = "Last 90 Days (Quarter)",
                wasted = DurationFormatter.formatMinutes(state.quarterPreview.wastedMinutes),
                total = DurationFormatter.formatMinutes(state.quarterPreview.totalMinutes),
                selected = state.analyticsPreset == DateRangePreset.QUARTER,
                onClick = { onSelectPreset(DateRangePreset.QUARTER) }
            )
            PresetPreviewRow(
                title = "Last 12 Months (Year)",
                wasted = DurationFormatter.formatMinutes(state.yearPreview.wastedMinutes),
                total = DurationFormatter.formatMinutes(state.yearPreview.totalMinutes),
                selected = state.analyticsPreset == DateRangePreset.YEAR,
                onClick = { onSelectPreset(DateRangePreset.YEAR) }
            )
            PresetPreviewRow(
                title = "All Time (${state.allTimePreview.daysCount} days)",
                wasted = DurationFormatter.formatMinutes(state.allTimePreview.wastedMinutes),
                total = DurationFormatter.formatMinutes(state.allTimePreview.totalMinutes),
                selected = state.analyticsPreset == DateRangePreset.ALL,
                onClick = { onSelectPreset(DateRangePreset.ALL) }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(c.surfaceMuted)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Custom Date Range", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val cal = Calendar.getInstance()
                            DatePickerDialog(context, { _, y, m, d ->
                                startDate = "%04d-%02d-%02d".format(y, m + 1, d)
                            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text(startDate, style = MaterialTheme.typography.labelSmall, color = c.textPrimary) }
                    OutlinedButton(
                        onClick = {
                            val cal = Calendar.getInstance()
                            DatePickerDialog(context, { _, y, m, d ->
                                endDate = "%04d-%02d-%02d".format(y, m + 1, d)
                            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text(endDate, style = MaterialTheme.typography.labelSmall, color = c.textPrimary) }
                }
                Button(
                    onClick = { onApplyCustom(startDate, endDate) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = c.accentTeal),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Apply Custom Range", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

@Composable
private fun PresetPreviewRow(
    title: String,
    wasted: String,
    total: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val c = RewindTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) c.accentSoft else c.surfaceMuted)
            .border(1.dp, if (selected) c.accentTeal else Color.Transparent, RoundedCornerShape(18.dp))
            .bouncyClickable(pressedScale = 0.975f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
            Text("Wasted: $wasted", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
        }
        Text(total, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"), color = c.textPrimary)
    }
}
