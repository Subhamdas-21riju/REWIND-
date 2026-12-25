package com.example.ui.screens

import android.app.DatePickerDialog
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppCategory
import com.example.data.model.DateRangePreset
import com.example.domain.DurationFormatter
import com.example.ui.RewindUiState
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
import com.example.ui.theme.RewindTheme
import com.example.ui.theme.WrappedEmerald
import com.example.ui.theme.WrappedForest
import com.example.ui.theme.WrappedMagenta
import com.example.ui.theme.WrappedOrange
import com.example.ui.theme.WrappedPink
import com.example.ui.theme.WrappedPurple
import com.example.ui.theme.WrappedSpotifyGreen
import com.example.ui.theme.WrappedSurfaceDark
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
    onToggleWrappedLockPreview: () -> Unit,
    onOpenWrapped: (isAnnual: Boolean) -> Unit,
    onOpenAppDetail: (String) -> Unit,
    onNavigateToApps: () -> Unit = {},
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
        contentPadding = PaddingValues(bottom = 106.dp),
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
                    .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(26.dp))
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
                            delta > 0 -> Triple("↑ +$delta% vs last wk", Color(0xFFF07B78), Color(0x2AF07B78))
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
                        color = Color(0xFFF07B78)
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

        // SPOTIFY-STYLE REWIND WRAPPED TILE (30-Day Unlock Gate)
        item(key = "analytics_wrapped_tile") {
            StaggeredEntrance(2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(WrappedSurfaceDark)
                    .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(26.dp))
            ) {
                // Decorative geometric blobs
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawCircle(
                        color = WrappedSpotifyGreen.copy(alpha = 0.22f),
                        radius = size.width * 0.34f,
                        center = Offset(size.width * 0.90f, size.height * 0.12f)
                    )
                    drawCircle(
                        color = WrappedPink.copy(alpha = 0.24f),
                        radius = size.width * 0.36f,
                        center = Offset(size.width * 0.12f, size.height * 0.95f)
                    )
                }

                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "REWIND WRAPPED",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 10.5.sp,
                                    letterSpacing = 1.2.sp,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = WrappedSpotifyGreen
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Your Screen Time Story",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold),
                                color = Color.White
                            )
                        }

                        // Lock / Unlock toggle pill (allows testing lock state in Demo Mode)
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(
                                    if (wState.isUnlocked) WrappedSpotifyGreen.copy(alpha = 0.18f)
                                    else Color.White.copy(alpha = 0.14f)
                                )
                                .border(
                                    1.dp,
                                    if (wState.isUnlocked) WrappedSpotifyGreen.copy(alpha = 0.35f)
                                    else Color.White.copy(alpha = 0.18f),
                                    CircleShape
                                )
                                .bouncyClickable(pressedScale = 0.92f) { onToggleWrappedLockPreview() }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (wState.isUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                contentDescription = "Toggle Wrapped lock preview",
                                tint = if (wState.isUnlocked) WrappedSpotifyGreen else Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (wState.isUnlocked) "Unlocked" else "${wState.daysTracked}/30d",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (wState.isUnlocked) WrappedSpotifyGreen else Color.White
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (wState.isUnlocked) "Tap a story card to launch your full-screen recap."
                        else "Unlocks automatically after 30 days of tracked usage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.75f)
                    )

                    if (!wState.isUnlocked) {
                        val left = (30 - wState.daysTracked).coerceAtLeast(0)
                        val pctTarget = (wState.daysTracked / 30f).coerceIn(0f, 1f)
                        val pctAnim by animateFloatAsState(
                            targetValue = pctTarget,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
                            label = "wrappedUnlockPct"
                        )
                        Spacer(Modifier.height(10.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .padding(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("1-Month Unlock Progress", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                                Text("$left day${if (left == 1) "" else "s"} left", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = WrappedSpotifyGreen)
                            }
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(pctAnim)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(WrappedSpotifyGreen)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WrappedPosterCard(
                            eyebrow = DateUtil.currentMonthName().uppercase(),
                            title = "Monthly\nWrapped",
                            stat = if (wState.isUnlocked) "${DurationFormatter.formatMinutes(state.monthAggregate.wastedMinutes)} lost" else "Locked",
                            brush = Brush.linearGradient(listOf(WrappedForest, WrappedEmerald, WrappedSpotifyGreen)),
                            fabBg = WrappedSpotifyGreen,
                            fabTint = Color(0xFF09140D),
                            unlocked = wState.isUnlocked,
                            onClick = { onOpenWrapped(false) },
                            modifier = Modifier.weight(1f).testTag("wrapped_monthly_poster")
                        )
                        WrappedPosterCard(
                            eyebrow = "${DateUtil.currentYear()} EDITION",
                            title = "Annual\nWrapped",
                            stat = if (wState.isUnlocked) "${DurationFormatter.formatMinutes(state.yearAggregate.wastedMinutes)} lost" else "Locked",
                            brush = Brush.linearGradient(listOf(WrappedPurple, WrappedMagenta, WrappedOrange)),
                            fabBg = Color.White,
                            fabTint = Color(0xFF121212),
                            unlocked = wState.isUnlocked,
                            onClick = { onOpenWrapped(true) },
                            modifier = Modifier.weight(1f).testTag("wrapped_annual_poster")
                        )
                    }
                }
            }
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
                        .animateItem()
                        .clip(rowShape)
                        .background(c.surfaceGlass)
                        .border(1.dp, c.border, rowShape)
                        .bouncyClickable(pressedScale = 0.965f) { onOpenAppDetail(entry.app.packageName) }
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
                            .border(1.dp, c.border, CircleShape)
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
private fun WrappedPosterCard(
    eyebrow: String,
    title: String,
    stat: String,
    brush: Brush,
    fabBg: Color,
    fabTint: Color,
    unlocked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(142.dp)
            .graphicsLayer { alpha = if (unlocked) 1f else 0.72f }
            .clip(RoundedCornerShape(20.dp))
            .background(brush)
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
            .bouncyClickable(pressedScale = 0.96f, onClick = onClick)
            .padding(13.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.16f),
                radius = 44.dp.toPx(),
                center = Offset(size.width * 0.92f, size.height * 0.88f),
                style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = eyebrow,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp),
                    color = Color.White.copy(alpha = 0.88f)
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold, lineHeight = 19.sp),
                    color = Color.White
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stat,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    color = Color.White
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(if (unlocked) fabBg else Color.White.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (unlocked) Icons.Rounded.PlayArrow else Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = if (unlocked) fabTint else Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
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
