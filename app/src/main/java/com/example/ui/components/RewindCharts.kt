package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppCategory
import com.example.data.model.HourlyBucket
import com.example.domain.DayAggregate
import com.example.domain.DurationFormatter
import com.example.domain.MonthlyTrendPoint
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.RewindTheme
import com.example.util.DateUtil
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.roundToInt

/** Interactive sweep-drawn Donut Chart with spring slice expansion and tap-to-highlight. */
@Composable
fun ScreenTimeDonutChart(
    productiveMinutes: Int,
    neutralMinutes: Int,
    wastedMinutes: Int,
    selectedCategory: AppCategory?,
    onSelectCategory: (AppCategory?) -> Unit,
    chartSize: Dp = 148.dp,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    val reduced = LocalReducedMotion.current
    val haptics = LocalHapticFeedback.current
    val total = (productiveMinutes + neutralMinutes + wastedMinutes).coerceAtLeast(0)
    val safeTotal = total.coerceAtLeast(1).toFloat()

    val sweepProgress = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(productiveMinutes, neutralMinutes, wastedMinutes) {
        if (reduced) sweepProgress.snapTo(1f)
        else {
            sweepProgress.snapTo(0.25f)
            sweepProgress.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
        }
    }

    val prodStroke by animateDpAsState(if (selectedCategory == AppCategory.PRODUCTIVE) 20.dp else 15.dp, spring(dampingRatio = 0.65f), label = "ps")
    val neutStroke by animateDpAsState(if (selectedCategory == AppCategory.NEUTRAL) 20.dp else 15.dp, spring(dampingRatio = 0.65f), label = "ns")
    val wastStroke by animateDpAsState(if (selectedCategory == AppCategory.WASTED) 20.dp else 15.dp, spring(dampingRatio = 0.65f), label = "ws")

    val prodSweep = (productiveMinutes / safeTotal) * 360f * sweepProgress.value
    val neutSweep = (neutralMinutes / safeTotal) * 360f * sweepProgress.value
    val wastSweep = (wastedMinutes / safeTotal) * 360f * sweepProgress.value

    val centerValue = when (selectedCategory) {
        AppCategory.PRODUCTIVE -> productiveMinutes
        AppCategory.NEUTRAL -> neutralMinutes
        AppCategory.WASTED -> wastedMinutes
        null -> total
    }
    val centerLabel = selectedCategory?.label ?: "Total"
    val centerColor = when (selectedCategory) {
        AppCategory.PRODUCTIVE -> c.productive
        AppCategory.NEUTRAL -> c.neutral
        AppCategory.WASTED -> c.wasted
        null -> c.textPrimary
    }

    Box(
        modifier = modifier.size(chartSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(productiveMinutes, neutralMinutes, wastedMinutes, selectedCategory) {
                    detectTapGestures { offset ->
                        if (total <= 0) return@detectTapGestures
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = offset.x - cx
                        val dy = offset.y - cy
                        val angle = ((atan2(dy, dx) * 180f / PI.toFloat()) + 450f) % 360f
                        val pEnd = (productiveMinutes / safeTotal) * 360f
                        val nEnd = pEnd + (neutralMinutes / safeTotal) * 360f
                        val tapped = when {
                            angle <= pEnd -> AppCategory.PRODUCTIVE
                            angle <= nEnd -> AppCategory.NEUTRAL
                            else -> AppCategory.WASTED
                        }
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectCategory(if (selectedCategory == tapped) null else tapped)
                    }
                }
        ) {
            val baseInset = 24f
            val arcSize = Size(size.width - baseInset * 2, size.height - baseInset * 2)
            val topLeft = Offset(baseInset, baseInset)

            // Track
            drawArc(
                color = c.surfaceMuted,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 15.dp.toPx(), cap = StrokeCap.Butt)
            )

            // Productive
            if (prodSweep > 0.5f) {
                drawArc(
                    color = c.productive.copy(alpha = if (selectedCategory == null || selectedCategory == AppCategory.PRODUCTIVE) 1f else 0.35f),
                    startAngle = -90f,
                    sweepAngle = prodSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = prodStroke.toPx(), cap = StrokeCap.Butt)
                )
            }
            // Neutral
            if (neutSweep > 0.5f) {
                drawArc(
                    color = c.neutral.copy(alpha = if (selectedCategory == null || selectedCategory == AppCategory.NEUTRAL) 1f else 0.35f),
                    startAngle = -90f + prodSweep,
                    sweepAngle = neutSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = neutStroke.toPx(), cap = StrokeCap.Butt)
                )
            }
            // Wasted
            if (wastSweep > 0.5f) {
                drawArc(
                    color = c.wasted.copy(alpha = if (selectedCategory == null || selectedCategory == AppCategory.WASTED) 1f else 0.35f),
                    startAngle = -90f + prodSweep + neutSweep,
                    sweepAngle = wastSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = wastStroke.toPx(), cap = StrokeCap.Butt)
                )
            }
        }

        AnimatedContent(
            targetState = Triple(DurationFormatter.formatMinutes(centerValue), centerLabel, centerColor),
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            label = "donutCenter"
        ) { (txt, lbl, col) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = txt,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = col,
                    maxLines = 1
                )
                Text(
                    text = lbl,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary
                )
            }
        }
    }
}

/** 24-Hour interactive usage timeline with animated rising bars & tap readout. */
@Composable
fun HourlyTimelineChart(
    buckets: List<HourlyBucket>,
    categoryForPackage: (String) -> AppCategory,
    appNameForPackage: (String) -> String,
    selectedHour: Int,
    onSelectHour: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    val reduced = LocalReducedMotion.current
    val haptics = LocalHapticFeedback.current
    val full24 = remember(buckets) {
        val byH = buckets.associateBy { it.hour }
        (0..23).map { h -> byH[h] ?: HourlyBucket("", h, 0, "") }
    }
    val maxMin = remember(full24) { max(1, full24.maxOfOrNull { it.activeMinutes } ?: 1) }

    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(full24) {
        if (reduced) progress.snapTo(1f)
        else {
            progress.snapTo(0.08f)
            progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessLow))
        }
    }

    val selBucket = full24.getOrNull(selectedHour.coerceIn(0, 23)) ?: HourlyBucket("", 0, 0, "")
    val selAppName = if (selBucket.dominantPackage.isNotBlank()) appNameForPackage(selBucket.dominantPackage) else "Idle"
    val selColor = if (selBucket.dominantPackage.isNotBlank()) {
        when (categoryForPackage(selBucket.dominantPackage)) {
            AppCategory.PRODUCTIVE -> c.productive
            AppCategory.WASTED -> c.wasted
            AppCategory.NEUTRAL -> c.neutral
        }
    } else c.textTertiary

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(94.dp)
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            full24.forEach { b ->
                val isSelected = b.hour == selectedHour
                val frac = (b.activeMinutes.toFloat() / maxMin.toFloat()).coerceIn(0f, 1f)
                val barFraction = max(0.05f, frac * progress.value)
                val isPeak = b.activeMinutes >= maxMin * 0.78f && b.activeMinutes > 0
                val barColor = when {
                    b.activeMinutes <= 0 -> c.surfaceMuted
                    categoryForPackage(b.dominantPackage) == AppCategory.WASTED -> c.wasted
                    categoryForPackage(b.dominantPackage) == AppCategory.PRODUCTIVE -> c.productive
                    isPeak -> c.harsh
                    else -> c.neutral
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectHour(b.hour)
                            }
                        ),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(barFraction)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                            .background(barColor.copy(alpha = if (isSelected) 1f else 0.78f))
                            .then(
                                if (isSelected) Modifier.border(
                                    1.dp,
                                    c.textPrimary.copy(alpha = 0.65f),
                                    RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 2.dp, bottomEnd = 2.dp)
                                ) else Modifier
                            )
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(c.border)
        )
        Spacer(Modifier.height(5.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("12a", "6a", "12p", "6p", "11p").forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
            }
        }
        Spacer(Modifier.height(9.dp))
        AnimatedContent(
            targetState = Triple(selectedHour, selBucket.activeMinutes, selAppName),
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) },
            label = "hourDetail"
        ) { (hr, min, name) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.surfaceMuted)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${DateUtil.formatHourLabel(hr)} – ${DateUtil.formatHourLabel(hr + 1)} · ${DurationFormatter.formatMinutes(min)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    color = c.textPrimary
                )
                Text(
                    text = "Top: $name",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = selColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** 12-Month 3-Series Trend Line Chart: Total (Blue/Teal), Productive (Green), Wasted (Red) with tap tooltip. */
@Composable
fun YearlyTrendLineChart(
    points: List<MonthlyTrendPoint>,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    val reduced = LocalReducedMotion.current
    val haptics = LocalHapticFeedback.current
    var selectedIdx by remember(points) { mutableIntStateOf((points.size - 1).coerceAtLeast(0)) }

    val drawProgress = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(points) {
        if (reduced) drawProgress.snapTo(1f)
        else {
            drawProgress.snapTo(0f)
            drawProgress.animateTo(1f, tween(820, easing = FastOutSlowInEasing))
        }
    }

    if (points.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(120.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Not enough history yet", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
        return
    }

    val maxVal = max(1, points.maxOf { it.totalMinutes }).toFloat()
    val selPoint = points.getOrNull(selectedIdx.coerceIn(0, points.lastIndex))

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        val stepX = size.width / max(1, points.size - 1).toFloat()
                        val idx = (offset.x / stepX).roundToInt().coerceIn(0, points.lastIndex)
                        selectedIdx = idx
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
        ) {
            val w = size.width
            val h = size.height - 16.dp.toPx()
            val topPad = 10.dp.toPx()
            val count = points.size
            val denom = max(1, count - 1).toFloat()
            val visibleCount = max(2, (count * drawProgress.value).roundToInt().coerceAtMost(count))

            fun xAt(i: Int) = (i / denom) * w
            fun yAt(v: Int) = topPad + h * (1f - (v / maxVal).coerceIn(0f, 1f))

            // Guide lines
            for (g in 0..2) {
                val gy = topPad + h * (g / 2f)
                drawLine(c.border, Offset(0f, gy), Offset(w, gy), strokeWidth = 1.dp.toPx())
            }

            fun drawSeries(values: (MonthlyTrendPoint) -> Int, color: Color) {
                val path = Path()
                for (i in 0 until visibleCount) {
                    val x = xAt(i)
                    val y = yAt(values(points[i]))
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            drawSeries({ it.totalMinutes }, c.accentBlue)
            drawSeries({ it.productiveMinutes }, c.productive)
            drawSeries({ it.wastedMinutes }, c.wasted)

            if (selPoint != null && selectedIdx < visibleCount) {
                val sx = xAt(selectedIdx)
                drawLine(c.textTertiary.copy(alpha = 0.5f), Offset(sx, 0f), Offset(sx, topPad + h), strokeWidth = 1.dp.toPx())
                drawCircle(c.accentBlue, 4.5.dp.toPx(), Offset(sx, yAt(selPoint.totalMinutes)))
                drawCircle(c.productive, 4.5.dp.toPx(), Offset(sx, yAt(selPoint.productiveMinutes)))
                drawCircle(c.wasted, 4.5.dp.toPx(), Offset(sx, yAt(selPoint.wastedMinutes)))
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(points.first().label, style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LegendDot("Total", c.accentBlue)
                LegendDot("Productive", c.productive)
                LegendDot("Wasted", c.wasted)
            }
            Text(points.last().label, style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
        }

        if (selPoint != null) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surfaceMuted)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(selPoint.yearMonth, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                Text("T ${DurationFormatter.formatMinutes(selPoint.totalMinutes)}", style = MaterialTheme.typography.labelSmall, color = c.accentBlue)
                Text("P ${DurationFormatter.formatMinutes(selPoint.productiveMinutes)}", style = MaterialTheme.typography.labelSmall, color = c.productive)
                Text("W ${DurationFormatter.formatMinutes(selPoint.wastedMinutes)}", style = MaterialTheme.typography.labelSmall, color = c.wasted)
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = RewindTheme.colors.textSecondary)
    }
}

/** Daily/Weekly/Monthly Comparison Bar Chart (Total muted + Wasted overlay). */
@Composable
fun DailyComparisonBarChart(
    days: List<DayAggregate>,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    val reduced = LocalReducedMotion.current
    val slice = remember(days) { days.takeLast(14) }
    val maxVal = remember(slice) { max(1, slice.maxOfOrNull { it.totalMinutes } ?: 1) }

    val anim = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(slice) {
        if (reduced) anim.snapTo(1f)
        else {
            anim.snapTo(0.08f)
            anim.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow))
        }
    }

    if (slice.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(116.dp)
        ) {
            val slotW = size.width / slice.size.toFloat()
            val barW = (slotW - 6.dp.toPx()).coerceAtLeast(4.dp.toPx())
            val maxH = size.height - 6.dp.toPx()

            slice.forEachIndexed { idx, d ->
                val x = idx * slotW + (slotW - barW) / 2f
                val totalH = max(4.dp.toPx(), (d.totalMinutes / maxVal.toFloat()) * maxH * anim.value)
                val wastedH = ((d.wastedMinutes / maxVal.toFloat()) * maxH * anim.value).coerceAtLeast(0f)

                drawRoundRect(
                    color = c.neutral.copy(alpha = 0.28f),
                    topLeft = Offset(x, size.height - totalH),
                    size = Size(barW, totalH),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                )
                if (wastedH > 1f) {
                    drawRoundRect(
                        color = c.wasted,
                        topLeft = Offset(x, size.height - wastedH),
                        size = Size(barW, wastedH),
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                    )
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(DateUtil.formatShortDate(slice.first().dateKey), style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
            Text("Total vs Wasted", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
            Text(DateUtil.formatShortDate(slice.last().dateKey), style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
        }
    }
}

/**
 * Interactive Usage History Bar Chart for App Detail Bottom Sheet.
 * - Defaults to 7-day view
 * - Smooth horizontal swipe scroll through entire tracked history
 * - 2-finger pinch-to-zoom (~3d close-up with value labels -> ~90d overview with thinned labels)
 * - Tap any bar to inspect + compact − / 7d / + reset/zoom controls
 */
@Composable
fun PinchZoomHistoryChart(
    history: List<Pair<String, Int>>, // (dateKey, minutes) sorted ascending
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    if (history.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(120.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("No tracked history for this app yet.", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
        return
    }

    var dayStepDp by remember { mutableFloatStateOf(46f) }
    var selectedIdx by remember(history) { mutableIntStateOf(history.lastIndex) }
    val maxMin = remember(history) { max(1, history.maxOfOrNull { it.second } ?: 1) }

    LaunchedEffect(history.size) {
        // Align initially to latest day (Today)
        scrollState.scrollTo(scrollState.maxValue)
    }

    val visibleDaysEstimate = (320f / dayStepDp).roundToInt().coerceIn(3, 90)
    val selectedItem = history.getOrNull(selectedIdx.coerceIn(0, history.lastIndex))

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "USAGE HISTORY · SWIPE & PINCH",
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
                color = c.textSecondary
            )
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(c.surfaceMuted)
                    .border(1.dp, c.border, CircleShape)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ZoomPillBtn("−") {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    dayStepDp = (dayStepDp / 1.35f).coerceIn(6f, 88f)
                }
                ZoomPillBtn("${visibleDaysEstimate}d") {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    dayStepDp = 46f
                    scope.launch { scrollState.animateScrollTo(scrollState.maxValue) }
                }
                ZoomPillBtn("+") {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    dayStepDp = (dayStepDp * 1.35f).coerceIn(6f, 88f)
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoom, _ ->
                        if (zoom != 1f) {
                            dayStepDp = (dayStepDp * zoom).coerceIn(6f, 88f)
                        }
                    }
                }
                .horizontalScroll(scrollState)
        ) {
            Row(
                modifier = Modifier.fillMaxHeight(),
                verticalAlignment = Alignment.Bottom
            ) {
                val gapDp = when {
                    dayStepDp < 10f -> 0.5.dp
                    dayStepDp < 18f -> 1.5.dp
                    dayStepDp < 34f -> 2.5.dp
                    else -> 3.5.dp
                }
                history.forEachIndexed { idx, (dateKey, min) ->
                    val isSel = idx == selectedIdx
                    val day = DateUtil.dayOfMonth(dateKey)
                    val isFirst = day == 1
                    val showVal = dayStepDp >= 54f && min > 0
                    val showLabel = when {
                        dayStepDp >= 30f -> true
                        dayStepDp >= 16f -> isFirst || day % 3 == 1
                        dayStepDp >= 9f -> isFirst || day == 8 || day == 15 || day == 22
                        else -> isFirst
                    }
                    val heightFrac = max(0.05f, min.toFloat() / maxMin.toFloat())
                    Column(
                        modifier = Modifier
                            .width(dayStepDp.dp)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    selectedIdx = idx
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            )
                            .padding(horizontal = gapDp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                if (showVal) {
                                    Text(
                                        text = DurationFormatter.formatMinutes(min),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                                        color = c.textSecondary,
                                        maxLines = 1
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(heightFrac * if (showVal) 0.78f else 0.90f)
                                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                        .background(barColor.copy(alpha = if (isSel) 1f else 0.80f))
                                        .then(
                                            if (isSel) Modifier.border(
                                                1.5.dp,
                                                c.textPrimary,
                                                RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 2.dp, bottomEnd = 2.dp)
                                            ) else Modifier
                                        )
                                )
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Box(modifier = Modifier.height(16.dp), contentAlignment = Alignment.Center) {
                            if (showLabel) {
                                Text(
                                    text = if (isFirst) "${DateUtil.monthShort(dateKey)} 1" else "$day",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.sp,
                                        fontWeight = if (isFirst || isSel) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isFirst || isSel) c.textPrimary else c.textTertiary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(c.border))
        Spacer(Modifier.height(7.dp))

        if (selectedItem != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${DateUtil.formatFullDate(selectedItem.first)} · ${DurationFormatter.formatMinutes(selectedItem.second)}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = c.textPrimary
                )
                Text(
                    text = "${history.size}d archive",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textTertiary
                )
            }
        }
        // Keep density referenced cleanly if future pixel anchoring tweaks are added
        val _ignored = density.density
    }
}

@Composable
private fun ZoomPillBtn(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
            color = RewindTheme.colors.textSecondary
        )
    }
}
