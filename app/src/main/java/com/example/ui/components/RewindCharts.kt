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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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

    var hasAnimated by rememberSaveable { mutableStateOf(false) }
    val sweepProgress = remember { Animatable(if (reduced || hasAnimated) 1f else 0f) }
    LaunchedEffect(reduced, hasAnimated) {
        if (reduced || hasAnimated) sweepProgress.snapTo(1f)
        else {
            sweepProgress.snapTo(0.25f)
            sweepProgress.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
            hasAnimated = true
        }
    }

    val prodStroke by animateDpAsState(if (selectedCategory == AppCategory.PRODUCTIVE) 22.dp else 15.dp, spring(dampingRatio = 0.56f, stiffness = 420f), label = "ps")
    val neutStroke by animateDpAsState(if (selectedCategory == AppCategory.NEUTRAL) 22.dp else 15.dp, spring(dampingRatio = 0.56f, stiffness = 420f), label = "ns")
    val wastStroke by animateDpAsState(if (selectedCategory == AppCategory.WASTED) 22.dp else 15.dp, spring(dampingRatio = 0.56f, stiffness = 420f), label = "ws")
    val chartPulse by animateFloatAsState(if (selectedCategory != null) 1.045f else 1f, spring(dampingRatio = 0.56f, stiffness = 440f), label = "donutPulse")

    val prodAlpha by animateFloatAsState(if (selectedCategory == null || selectedCategory == AppCategory.PRODUCTIVE) 1f else 0.24f, tween(180), label = "pa")
    val neutAlpha by animateFloatAsState(if (selectedCategory == null || selectedCategory == AppCategory.NEUTRAL) 1f else 0.24f, tween(180), label = "na")
    val wastAlpha by animateFloatAsState(if (selectedCategory == null || selectedCategory == AppCategory.WASTED) 1f else 0.24f, tween(180), label = "wa")
    val prodHalo by animateFloatAsState(if (selectedCategory == AppCategory.PRODUCTIVE) 0.24f else 0f, tween(180), label = "ph")
    val neutHalo by animateFloatAsState(if (selectedCategory == AppCategory.NEUTRAL) 0.24f else 0f, tween(180), label = "nh")
    val wastHalo by animateFloatAsState(if (selectedCategory == AppCategory.WASTED) 0.24f else 0f, tween(180), label = "wh")

    val prodBrush = remember(c.chartGradientProd) {
        Brush.linearGradient(listOf(c.chartGradientProd.first, c.chartGradientProd.second))
    }
    val neutBrush = remember(c.chartGradientNeutral) {
        Brush.linearGradient(listOf(c.chartGradientNeutral.first, c.chartGradientNeutral.second))
    }
    val wastBrush = remember(c.chartGradientWasted) {
        Brush.linearGradient(listOf(c.chartGradientWasted.first, c.chartGradientWasted.second))
    }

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
        modifier = modifier
            .size(chartSize)
            .graphicsLayer {
                scaleX = chartPulse
                scaleY = chartPulse
            },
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
            val baseInset = 14.dp.toPx()
            val arcSize = Size(size.width - baseInset * 2, size.height - baseInset * 2)
            val topLeft = Offset(baseInset, baseInset)
            val progress = sweepProgress.value
            val rawProdSweep = (productiveMinutes / safeTotal) * 360f * progress
            val rawNeutSweep = (neutralMinutes / safeTotal) * 360f * progress
            val rawWastSweep = (wastedMinutes / safeTotal) * 360f * progress
            val activeSlices = listOf(rawProdSweep, rawNeutSweep, rawWastSweep).count { it > 4f }
            val gap = if (activeSlices > 1) 4.0f else 0f

            // Subtle architectural ring track
            drawArc(
                color = c.surfaceMuted.copy(alpha = 0.72f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 15.dp.toPx(), cap = StrokeCap.Butt)
            )
            // Delicate inner hairline ring
            drawCircle(
                color = c.border,
                radius = (arcSize.width / 2f) - 11.dp.toPx(),
                style = Stroke(width = 1.dp.toPx())
            )

            // Productive (Emerald Gradient)
            if (rawProdSweep > 0.5f) {
                val drawSweep = (rawProdSweep - gap).coerceAtLeast(1.5f)
                if (prodHalo > 0.01f) {
                    drawArc(
                        color = c.productive.copy(alpha = prodHalo),
                        startAngle = -90f + gap * 0.5f,
                        sweepAngle = drawSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 27.dp.toPx(), cap = StrokeCap.Butt)
                    )
                }
                drawArc(
                    brush = prodBrush,
                    alpha = prodAlpha,
                    startAngle = -90f + gap * 0.5f,
                    sweepAngle = drawSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = prodStroke.toPx(), cap = StrokeCap.Butt)
                )
            }
            // Normal (Quartz Slate Gradient)
            if (rawNeutSweep > 0.5f) {
                val drawSweep = (rawNeutSweep - gap).coerceAtLeast(1.5f)
                if (neutHalo > 0.01f) {
                    drawArc(
                        color = c.neutral.copy(alpha = neutHalo),
                        startAngle = -90f + rawProdSweep + gap * 0.5f,
                        sweepAngle = drawSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 27.dp.toPx(), cap = StrokeCap.Butt)
                    )
                }
                drawArc(
                    brush = neutBrush,
                    alpha = neutAlpha,
                    startAngle = -90f + rawProdSweep + gap * 0.5f,
                    sweepAngle = drawSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = neutStroke.toPx(), cap = StrokeCap.Butt)
                )
            }
            // Wasted (Crimson Rose Gradient)
            if (rawWastSweep > 0.5f) {
                val drawSweep = (rawWastSweep - gap).coerceAtLeast(1.5f)
                if (wastHalo > 0.01f) {
                    drawArc(
                        color = c.wasted.copy(alpha = wastHalo),
                        startAngle = -90f + rawProdSweep + rawNeutSweep + gap * 0.5f,
                        sweepAngle = drawSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 27.dp.toPx(), cap = StrokeCap.Butt)
                    )
                }
                drawArc(
                    brush = wastBrush,
                    alpha = wastAlpha,
                    startAngle = -90f + rawProdSweep + rawNeutSweep + gap * 0.5f,
                    sweepAngle = drawSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = wastStroke.toPx(), cap = StrokeCap.Butt)
                )
            }
        }

        val innerMaxWidth = (chartSize - 56.dp).coerceAtLeast(60.dp)
        AnimatedContent(
            targetState = Triple(DurationFormatter.formatMinutes(centerValue), centerLabel, centerColor),
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(110)) },
            label = "donutCenter"
        ) { (txt, lbl, col) ->
            val fittedSp = when {
                chartSize < 135.dp -> when {
                    txt.length >= 10 -> 10.5f
                    txt.length >= 8 -> 11.5f
                    txt.length >= 6 -> 12.5f
                    else -> 13.5f
                }
                else -> when {
                    txt.length >= 10 -> 12.0f
                    txt.length >= 8 -> 13.0f
                    else -> 15.0f
                }
            }
            Column(
                modifier = Modifier
                    .widthIn(max = innerMaxWidth)
                    .padding(horizontal = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = txt,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = fittedSp.sp,
                        lineHeight = (fittedSp + 2f).sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = col,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = lbl,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = if (chartSize < 135.dp) 10.sp else 11.sp
                    ),
                    color = c.textSecondary,
                    maxLines = 1,
                    softWrap = false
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

    var hasAnimated by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (reduced || hasAnimated) 1f else 0f) }
    LaunchedEffect(reduced, hasAnimated) {
        if (reduced || hasAnimated) progress.snapTo(1f)
        else {
            progress.snapTo(0.18f)
            progress.animateTo(1f, spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMedium))
            hasAnimated = true
        }
    }

    val activeBarBrush = remember(c.accentTeal, c.accentBlue) {
        Brush.verticalGradient(listOf(c.accentTeal, c.accentBlue.copy(alpha = 0.78f)))
    }
    val idleBarBrush = remember(c.surfaceMuted) {
        Brush.verticalGradient(listOf(c.surfaceMuted, c.surfaceMuted))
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

    val animatedHour by animateFloatAsState(
        targetValue = selectedHour.coerceIn(0, 23).toFloat(),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "hourlySelectorGlide"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(94.dp)
                .padding(horizontal = 2.dp)
                .pointerInput(full24) {
                    detectTapGestures { offset ->
                        val slotW = size.width / 24f
                        val tappedHour = (offset.x / slotW).toInt().coerceIn(0, 23)
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectHour(tappedHour)
                    }
                }
        ) {
            val slotW = size.width / 24f
            val gap = 3.dp.toPx()
            val barW = (slotW - gap).coerceAtLeast(2.dp.toPx())
            val anim = progress.value
            val minH = size.height * 0.05f
            val radius = 4.dp.toPx()
            val strokeW = 1.25.dp.toPx()
            val selOutlineColor = if (c.isDark) Color.White.copy(alpha = 0.85f) else Color(0xFF0D1726).copy(alpha = 0.75f)

            // Gliding subtle highlight beam behind the selected hour slot
            val beamX = animatedHour * slotW
            drawRoundRect(
                color = c.accentTeal.copy(alpha = 0.12f),
                topLeft = Offset(beamX, 0f),
                size = Size(slotW, size.height),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )

            for (i in 0..23) {
                val b = full24[i]
                val frac = (b.activeMinutes.toFloat() / maxMin.toFloat()).coerceIn(0f, 1f)
                val barH = max(minH, size.height * frac * anim)
                val isSelected = b.hour == selectedHour
                val x = i * slotW + gap * 0.5f
                val y = size.height - barH

                drawRoundRect(
                    brush = if (b.activeMinutes <= 0) idleBarBrush else activeBarBrush,
                    alpha = if (isSelected) 1f else 0.82f,
                    topLeft = Offset(x, y),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(radius, radius)
                )
                if (isSelected) {
                    drawRoundRect(
                        color = selOutlineColor,
                        topLeft = Offset(x, y),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(radius, radius),
                        style = Stroke(width = strokeW)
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

    var hasAnimated by rememberSaveable { mutableStateOf(false) }
    val drawProgress = remember { Animatable(if (reduced || hasAnimated) 1f else 0f) }
    LaunchedEffect(reduced, hasAnimated) {
        if (reduced || hasAnimated) drawProgress.snapTo(1f)
        else {
            drawProgress.snapTo(0f)
            drawProgress.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
            hasAnimated = true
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

    val maxVal = remember(points) { max(1, points.maxOf { it.totalMinutes }).toFloat() }
    val clampedSel = selectedIdx.coerceIn(0, points.lastIndex)
    val selPoint = points[clampedSel]
    val animatedSelFloat by animateFloatAsState(
        targetValue = clampedSel.toFloat(),
        animationSpec = spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMedium),
        label = "trendMarkerGlide"
    )
    val reusablePaths = remember { Array(3) { Path() } }
    val totalAreaPath = remember { Path() }
    val totalAreaBrush = remember(c.accentBlue) {
        Brush.verticalGradient(listOf(c.accentBlue.copy(alpha = 0.16f), Color.Transparent))
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        selectedIdx = if (points.size <= 1) {
                            0
                        } else {
                            val stepX = size.width / (points.size - 1).toFloat()
                            (offset.x / stepX).roundToInt().coerceIn(0, points.lastIndex)
                        }
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
        ) {
            val w = size.width
            val h = size.height - 16.dp.toPx()
            val topPad = 10.dp.toPx()
            val baseBottom = topPad + h
            val count = points.size
            val denom = max(1, count - 1).toFloat()
            val visibleCount = (count * drawProgress.value).roundToInt().coerceIn(1, count)

            fun xAt(i: Int) = if (count == 1) w * 0.5f else (i / denom) * w
            fun yAt(v: Int) = topPad + h * (1f - (v / maxVal).coerceIn(0f, 1f))

            // Guide lines
            for (g in 0..2) {
                val gy = topPad + h * (g / 2f)
                drawLine(c.border.copy(alpha = 0.7f), Offset(0f, gy), Offset(w, gy), strokeWidth = 1.dp.toPx())
            }

            if (count > 1 && visibleCount > 1) {
                totalAreaPath.reset()
                for (i in 0 until visibleCount) {
                    val x = xAt(i)
                    val y = yAt(points[i].totalMinutes)
                    if (i == 0) totalAreaPath.moveTo(x, y) else totalAreaPath.lineTo(x, y)
                }
                totalAreaPath.lineTo(xAt(visibleCount - 1), baseBottom)
                totalAreaPath.lineTo(xAt(0), baseBottom)
                totalAreaPath.close()
                drawPath(path = totalAreaPath, brush = totalAreaBrush)
            }

            fun drawSeries(path: Path, values: (MonthlyTrendPoint) -> Int, color: Color) {
                if (count == 1) {
                    val y = yAt(values(points[0]))
                    drawLine(
                        color = color.copy(alpha = 0.45f),
                        start = Offset(0f, y),
                        end = Offset(w * drawProgress.value, y),
                        strokeWidth = 2.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = color,
                        radius = 4.5.dp.toPx() * drawProgress.value,
                        center = Offset(xAt(0), y)
                    )
                    return
                }
                path.reset()
                for (i in 0 until visibleCount) {
                    val x = xAt(i)
                    val y = yAt(values(points[i]))
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            drawSeries(reusablePaths[0], { it.totalMinutes }, c.accentBlue)
            drawSeries(reusablePaths[1], { it.productiveMinutes }, c.productive)
            drawSeries(reusablePaths[2], { it.wastedMinutes }, c.wasted)

            if (clampedSel < visibleCount) {
                val glideX = if (count == 1) w * 0.5f else (animatedSelFloat / denom).coerceIn(0f, 1f) * w
                drawLine(c.neutral.copy(alpha = 0.48f), Offset(glideX, 0f), Offset(glideX, baseBottom), strokeWidth = 1.2.dp.toPx())
                val sx = xAt(clampedSel)
                listOf(
                    selPoint.totalMinutes to c.accentBlue,
                    selPoint.productiveMinutes to c.productive,
                    selPoint.wastedMinutes to c.wasted
                ).forEach { (value, col) ->
                    val center = Offset(sx, yAt(value))
                    drawCircle(c.surfaceGlass, 6.2.dp.toPx(), center)
                    drawCircle(col, 4.3.dp.toPx(), center)
                }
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
            AnimatedContent(
                targetState = selPoint,
                transitionSpec = { (fadeIn(tween(150)) + slideInVertically { it / 5 }) togetherWith fadeOut(tween(100)) },
                label = "trendPointReadout"
            ) { pt ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surfaceMuted)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(pt.yearMonth, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                    Text("T ${DurationFormatter.formatMinutes(pt.totalMinutes)}", style = MaterialTheme.typography.labelSmall, color = c.accentBlue)
                    Text("P ${DurationFormatter.formatMinutes(pt.productiveMinutes)}", style = MaterialTheme.typography.labelSmall, color = c.productive)
                    Text("W ${DurationFormatter.formatMinutes(pt.wastedMinutes)}", style = MaterialTheme.typography.labelSmall, color = c.wasted)
                }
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

private data class VisibleBarFocus(
    val weekLabel: String,
    val startKey: String,
    val endKey: String,
    val focusKey: String
)

/** Horizontally swipeable Daily Usage Comparison Bar Chart across full history with live ISO week number (Wxx). */
@Composable
fun DailyComparisonBarChart(
    days: List<DayAggregate>,
    headerTitle: String? = null,
    onVisibleDateChanged: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    val reduced = LocalReducedMotion.current
    val haptics = LocalHapticFeedback.current

    if (days.isEmpty()) {
        Column(modifier = modifier.fillMaxWidth()) {
            if (headerTitle != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(headerTitle, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    Text("W1", style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                }
                Spacer(Modifier.height(10.dp))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("No daily usage history recorded yet.", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            }
        }
        return
    }

    val todayKey = days.last().dateKey
    val weekPages = remember(days) {
        val byKey = days.associateBy { it.dateKey }
        val seenWeekStarts = LinkedHashSet<String>()
        val pages = ArrayList<List<DayAggregate>>()
        for (day in days) {
            val weekKeys = DateUtil.weekDayKeysSundayFirst(day.dateKey)
            if (seenWeekStarts.add(weekKeys.first())) {
                pages += weekKeys.map { key ->
                    byKey[key] ?: DayAggregate(
                        dateKey = key,
                        totalMinutes = 0,
                        productiveMinutes = 0,
                        neutralMinutes = 0,
                        wastedMinutes = 0,
                        unlocks = 0
                    )
                }
            }
        }
        pages
    }

    val pagerState = rememberPagerState(
        initialPage = (weekPages.size - 1).coerceAtLeast(0),
        pageCount = { weekPages.size }
    )
    var selectedDateKey by remember(days.lastOrNull()?.dateKey) { mutableStateOf<String?>(null) }

    LaunchedEffect(weekPages.size) {
        if (weekPages.isNotEmpty()) {
            pagerState.scrollToPage(weekPages.lastIndex)
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        selectedDateKey = null
    }

    val maxVal = remember(days) { max(1, days.maxOfOrNull { it.totalMinutes } ?: 1) }

    var hasAnimated by rememberSaveable { mutableStateOf(false) }
    val anim = remember { Animatable(if (reduced || hasAnimated) 1f else 0f) }
    LaunchedEffect(reduced, hasAnimated) {
        if (reduced || hasAnimated) anim.snapTo(1f)
        else {
            anim.snapTo(0.22f)
            anim.animateTo(1f, spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium))
            hasAnimated = true
        }
    }

    val visibleRange by remember(weekPages, pagerState) {
        derivedStateOf {
            val page = weekPages.getOrElse(pagerState.currentPage) { weekPages.last() }
            val startKey = page.first().dateKey
            val endKey = page.last().dateKey
            val focusKey = page[3].dateKey
            VisibleBarFocus(
                DateUtil.weekLabel(focusKey),
                startKey,
                endKey,
                focusKey
            )
        }
    }

    LaunchedEffect(visibleRange.focusKey) {
        onVisibleDateChanged(visibleRange.focusKey)
    }

    val wastedBrush = remember(c.wasted) {
        Brush.verticalGradient(listOf(c.wasted, c.wasted.copy(alpha = 0.72f)))
    }
    val totalBackdropBrush = remember(c.neutral, c.surfaceMuted) {
        Brush.verticalGradient(listOf(c.neutral.copy(alpha = 0.28f), c.neutral.copy(alpha = 0.14f)))
    }
    val idleRecordedBrush = remember(c.neutral) {
        Brush.verticalGradient(listOf(c.neutral.copy(alpha = 0.18f), c.neutral.copy(alpha = 0.10f)))
    }
    val idleFutureBrush = remember(c.neutral) {
        Brush.verticalGradient(listOf(c.neutral.copy(alpha = 0.08f), c.neutral.copy(alpha = 0.05f)))
    }
    val barShape = remember { RoundedCornerShape(6.dp) }
    val selectedDay = remember(weekPages, pagerState.currentPage, selectedDateKey) {
        val page = weekPages.getOrNull(pagerState.currentPage).orEmpty()
        selectedDateKey?.let { key -> page.firstOrNull { it.dateKey == key } ?: days.firstOrNull { it.dateKey == key } }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (headerTitle != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(headerTitle, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(c.surfaceMuted)
                        .border(1.dp, c.border, CircleShape)
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    AnimatedContent(
                        targetState = visibleRange.weekLabel,
                        transitionSpec = {
                            (fadeIn(tween(150)) + slideInVertically { it / 4 }) togetherWith fadeOut(tween(100))
                        },
                        label = "dailyWeekNumber"
                    ) { weekLabel ->
                        Text(
                            text = weekLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = c.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            pageSpacing = 12.dp,
            key = { pageIdx -> weekPages.getOrNull(pageIdx)?.firstOrNull()?.dateKey ?: pageIdx },
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
        ) { pageIdx ->
            val weekDays = weekPages[pageIdx]
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                weekDays.forEach { d ->
                    val isSelected = selectedDateKey == d.dateKey
                    val isToday = d.dateKey == todayKey
                    val hasRecordedData = d.totalMinutes > 0 || d.dateKey <= todayKey
                    val totalFrac = if (d.totalMinutes > 0) {
                        (d.totalMinutes / maxVal.toFloat()).coerceIn(0.05f, 1f) * anim.value
                    } else {
                        0.04f
                    }
                    val wastedFrac = if (d.totalMinutes > 0) {
                        (d.wastedMinutes / d.totalMinutes.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val dayNum = DateUtil.dayOfMonth(d.dateKey)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .then(
                                if (isSelected) {
                                    Modifier.graphicsLayer {
                                        scaleX = 1.04f
                                        scaleY = 1.04f
                                    }
                                } else Modifier
                            )
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(
                                enabled = hasRecordedData,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedDateKey = if (isSelected) null else d.dateKey
                                }
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(totalFrac)
                                    .clip(barShape)
                                    .background(
                                        when {
                                            d.totalMinutes > 0 -> totalBackdropBrush
                                            hasRecordedData -> idleRecordedBrush
                                            else -> idleFutureBrush
                                        }
                                    )
                                    .then(
                                        if (isSelected) Modifier.border(1.5.dp, c.accentTeal, barShape)
                                        else Modifier
                                    ),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                if (wastedFrac > 0.01f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .fillMaxHeight(wastedFrac)
                                            .clip(barShape)
                                            .background(wastedBrush)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = if (dayNum == 1) "${DateUtil.monthShort(d.dateKey)} 1" else "$dayNum",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            color = when {
                                isSelected -> c.accentTeal
                                isToday -> c.textPrimary
                                !hasRecordedData -> c.textTertiary.copy(alpha = 0.45f)
                                else -> c.textTertiary
                            },
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(5.dp))
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(c.border))
        Spacer(Modifier.height(6.dp))

        AnimatedContent(
            targetState = selectedDay,
            transitionSpec = { (fadeIn(tween(150)) + slideInVertically { it / 5 }) togetherWith fadeOut(tween(100)) },
            label = "dailyComparisonFooter"
        ) { sel ->
            if (sel != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surfaceMuted)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = DateUtil.formatShortDate(sel.dateKey),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.textPrimary
                    )
                    Text(
                        text = "Total ${DurationFormatter.formatMinutes(sel.totalMinutes)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = c.textSecondary
                    )
                    Text(
                        text = "Wasted ${DurationFormatter.formatMinutes(sel.wastedMinutes)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                        color = c.wasted
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(DateUtil.formatShortDate(visibleRange.startKey), style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                    Text("Total vs Wasted · Swipe", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    Text(DateUtil.formatShortDate(visibleRange.endKey), style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                }
            }
        }
    }
}

/**
 * Digital Wellbeing style 7x24 Weekly Hourly Activity Heatmap synced to the swiped week.
 * - 7 rows (S M T W T F S on the right) x 24 hour columns (0, 6, 12, 18, 24(h))
 * - Rounded pill ends on hours 0 and 23
 * - 4-step Blue intensity ramp (0-15, 15-30, 30-45, 45-60) + muted 0m slots
 * - Vertical dashed Peak line + Peak badge positioned dynamically at the week's peak hour
 * - Tap any cell to inspect day, hour range, active minutes & dominant app
 */
@Composable
fun WeeklyHourlyHeatmapCard(
    weekDayKeys: List<String>, // Expected 7 dateKeys [Sun..Sat]
    weekLabel: String,
    hourlyByDate: Map<String, List<HourlyBucket>>,
    appNameForPackage: (String) -> String,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    val haptics = LocalHapticFeedback.current
    val dayLetters = remember { listOf("S", "M", "T", "W", "T", "F", "S") }

    val safeKeys = remember(weekDayKeys) {
        if (weekDayKeys.size == 7) weekDayKeys else DateUtil.weekDayKeysSundayFirst(DateUtil.todayKey())
    }

    // Build 7x24 lookup matrix
    val matrix = remember(safeKeys, hourlyByDate) {
        safeKeys.map { dk ->
            val byHour = hourlyByDate[dk].orEmpty().associateBy { it.hour }
            Array(24) { h -> byHour[h] ?: HourlyBucket(dk, h, 0, "") }
        }
    }

    val peakHour = remember(matrix) {
        val colSums = IntArray(24) { h -> matrix.sumOf { row -> row[h].activeMinutes } }
        var bestH = 22
        var bestSum = -1
        for (h in 0..23) {
            if (colSums[h] > bestSum) {
                bestSum = colSums[h]
                bestH = h
            }
        }
        if (bestSum <= 0) 22 else bestH
    }

    var selectedCell by remember(safeKeys.firstOrNull()) { mutableStateOf<Pair<Int, Int>?>(null) }

    val tierColors = remember(c.isDark) {
        if (c.isDark) {
            listOf(
                Color(0xFF1D212B), // 0m idle
                Color(0xFF1B355F), // 1-15m
                Color(0xFF285AA8), // 15-30m
                Color(0xFF3B82F6), // 30-45m
                Color(0xFF60A5FA)  // 45-60m
            )
        } else {
            listOf(
                Color(0xFFF1F4F9), // 0m idle
                Color(0xFFD6E6FF), // 1-15m
                Color(0xFF8DB9FE), // 15-30m
                Color(0xFF2E7CF6), // 30-45m
                Color(0xFF0057E7)  // 45-60m
            )
        }
    }

    val animatedPeakHour by animateFloatAsState(
        targetValue = peakHour.toFloat(),
        animationSpec = spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMedium),
        label = "peakHourGlide"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Daily screen time",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary
                )
                Text(
                    text = "Hourly rhythm · ${DateUtil.formatShortDate(safeKeys.first())} – ${DateUtil.formatShortDate(safeKeys.last())}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textTertiary
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(c.accentSoft)
                    .border(1.dp, c.accentTeal.copy(alpha = 0.28f), CircleShape)
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(
                    text = weekLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = c.accentTeal
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val rightLabelWidth = 20.dp
            val gridWidth = (maxWidth - rightLabelWidth).coerceAtLeast(180.dp)
            val peakPillWidth = 46.dp
            val colFrac = (animatedPeakHour + 0.5f) / 24f
            val rawPeakX = (gridWidth * colFrac) - (peakPillWidth / 2f)
            val clampedPeakX = rawPeakX.coerceIn(0.dp, (gridWidth - peakPillWidth).coerceAtLeast(0.dp))

            Column(modifier = Modifier.fillMaxWidth()) {
                // Floating Peak badge aligned over Peak hour column
                Box(
                    modifier = Modifier
                        .width(gridWidth)
                        .height(26.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .offset(x = clampedPeakX)
                            .width(peakPillWidth)
                            .height(23.dp)
                            .shadow(
                                elevation = if (c.isDark) 0.dp else 3.dp,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (c.isDark) Color(0xFF2B3140) else Color(0xFF9CA3AF))
                            .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Peak",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .width(gridWidth)
                        .height(1.dp)
                        .background(c.border)
                )
                Spacer(Modifier.height(9.dp))

                // 7x24 Grid + Right Weekday Letters
                val rowHeight = 14.dp
                val rowSpacing = 11.dp
                val totalGridHeight = (rowHeight * 7) + (rowSpacing * 6)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val cellPath = remember { Path() }
                    val density = LocalDensity.current
                    val dashEffect = remember(density) {
                        with(density) { PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()), 0f) }
                    }
                    val selRow = selectedCell?.first ?: -1
                    val selCol = selectedCell?.second ?: -1
                    val selStrokeColor = if (c.isDark) Color.White else Color(0xFF0D1726)
                    Canvas(
                        modifier = Modifier
                            .width(gridWidth)
                            .height(totalGridHeight)
                            .pointerInput(safeKeys, matrix) {
                                detectTapGestures { offset ->
                                    val cellW = size.width / 24f
                                    val rowStepPx = (rowHeight + rowSpacing).toPx()
                                    val col = (offset.x / cellW).toInt().coerceIn(0, 23)
                                    val row = (offset.y / rowStepPx).toInt().coerceIn(0, 6)
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val next = row to col
                                    selectedCell = if (selectedCell == next) null else next
                                }
                            }
                    ) {
                        val gapX = 1.6.dp.toPx()
                        val slotW = size.width / 24f
                        val cellW = (slotW - gapX).coerceAtLeast(2f)
                        val rowH = rowHeight.toPx()
                        val rowStep = (rowHeight + rowSpacing).toPx()
                        val smallRadius = CornerRadius(1.8.dp.toPx(), 1.8.dp.toPx())
                        val endRadius = CornerRadius(rowH * 0.5f, rowH * 0.5f)
                        val strokeWidthPx = 1.6.dp.toPx()

                        // Vertical dashed Peak line behind/across all 7 rows
                        val peakLineX = ((animatedPeakHour + 0.5f) / 24f) * size.width
                        drawLine(
                            color = c.textTertiary.copy(alpha = 0.45f),
                            start = Offset(peakLineX, -6.dp.toPx()),
                            end = Offset(peakLineX, size.height + 6.dp.toPx()),
                            strokeWidth = 1.1.dp.toPx(),
                            pathEffect = dashEffect
                        )

                        for (r in 0..6) {
                            val top = r * rowStep
                            val rowBuckets = matrix[r]
                            for (h in 0..23) {
                                val mins = rowBuckets[h].activeMinutes
                                val color = when {
                                    mins <= 0 -> tierColors[0]
                                    mins <= 15 -> tierColors[1]
                                    mins <= 30 -> tierColors[2]
                                    mins <= 45 -> tierColors[3]
                                    else -> tierColors[4]
                                }
                                val left = h * slotW + gapX * 0.5f
                                val tl = if (h == 0) endRadius else smallRadius
                                val bl = if (h == 0) endRadius else smallRadius
                                val tr = if (h == 23) endRadius else smallRadius
                                val br = if (h == 23) endRadius else smallRadius

                                cellPath.reset()
                                cellPath.addRoundRect(
                                    RoundRect(
                                        left = left,
                                        top = top,
                                        right = left + cellW,
                                        bottom = top + rowH,
                                        topLeftCornerRadius = tl,
                                        topRightCornerRadius = tr,
                                        bottomRightCornerRadius = br,
                                        bottomLeftCornerRadius = bl
                                    )
                                )
                                drawPath(path = cellPath, color = color)

                                if (r == selRow && h == selCol) {
                                    drawPath(
                                        path = cellPath,
                                        color = selStrokeColor,
                                        style = Stroke(width = strokeWidthPx)
                                    )
                                }
                            }
                        }
                    }

                    // Right-side weekday axis: S M T W T F S
                    Column(
                        modifier = Modifier
                            .width(rightLabelWidth)
                            .height(totalGridHeight),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        dayLetters.forEachIndexed { r, letter ->
                            val isRowSel = selectedCell?.first == r
                            Box(
                                modifier = Modifier.height(rowHeight),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = letter,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = if (isRowSel) FontWeight.ExtraBold else FontWeight.SemiBold
                                    ),
                                    color = if (isRowSel) c.accentTeal else c.textSecondary
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(9.dp))
                Box(
                    modifier = Modifier
                        .width(gridWidth)
                        .height(1.dp)
                        .background(c.border)
                )
                Spacer(Modifier.height(6.dp))

                // Bottom hour ticks: 0, 6, 12, 18, 24(h)
                Row(
                    modifier = Modifier.width(gridWidth + 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf("0", "6", "12", "18", "24(h)").forEach { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            color = c.textSecondary
                        )
                    }
                }
            }
        }

        // Animated tap-to-inspect detail strip
        AnimatedContent(
            targetState = selectedCell,
            transitionSpec = { (fadeIn(tween(150)) + slideInVertically { it / 5 }) togetherWith fadeOut(tween(100)) },
            label = "heatmapCellInspect"
        ) { sel ->
            if (sel != null) {
                val (rowIdx, hr) = sel
                val dk = safeKeys[rowIdx]
                val bucket = matrix[rowIdx][hr]
                val topApp = if (bucket.dominantPackage.isNotBlank()) appNameForPackage(bucket.dominantPackage) else "Idle"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.surfaceMuted)
                        .border(1.dp, c.border, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${DateUtil.weekdayShortName(dk)} (${DateUtil.formatShortDate(dk)}) · ${DateUtil.formatClockHour(hr)} · ${bucket.activeMinutes}m",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (bucket.activeMinutes > 0) "Top: $topApp" else "No activity",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (bucket.activeMinutes > 0) c.accentTeal else c.textTertiary,
                        maxLines = 1
                    )
                }
            } else {
                Spacer(Modifier.height(10.dp))
            }
        }

        Spacer(Modifier.height(6.dp))

        // 4-step Blue Legend matching screenshot: 0 - 15, 15 - 30, 30 - 45, 45 - 60
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeatmapLegendItem("0 - 15", tierColors[1])
            HeatmapLegendItem("15 - 30", tierColors[2])
            HeatmapLegendItem("30 - 45", tierColors[3])
            HeatmapLegendItem("45 - 60", tierColors[4])
        }
    }
}

@Composable
private fun HeatmapLegendItem(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum"
            ),
            color = RewindTheme.colors.textSecondary,
            maxLines = 1
        )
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
    val haptics = LocalHapticFeedback.current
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

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (history.size - 1).coerceAtLeast(0))
    var dayStepDp by remember { mutableFloatStateOf(46f) }
    var selectedIdx by remember(history) { mutableIntStateOf(history.lastIndex) }
    val maxMin = remember(history) { max(1, history.maxOfOrNull { it.second } ?: 1) }

    LaunchedEffect(history.size) {
        listState.scrollToItem((history.size - 1).coerceAtLeast(0))
    }

    val visibleDaysEstimate = (320f / dayStepDp).roundToInt().coerceIn(3, 90)
    val selectedItem = history.getOrNull(selectedIdx.coerceIn(0, history.lastIndex))
    val gapDp = when {
        dayStepDp < 10f -> 0.5.dp
        dayStepDp < 18f -> 1.5.dp
        dayStepDp < 34f -> 2.5.dp
        else -> 3.5.dp
    }
    val barShape = remember { RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 2.dp, bottomEnd = 2.dp) }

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
                    scope.launch { listState.animateScrollToItem((history.size - 1).coerceAtLeast(0)) }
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
        ) {
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.Bottom
            ) {
                itemsIndexed(
                    items = history,
                    key = { _, item -> item.first }
                ) { idx, (dateKey, min) ->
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
                                        .clip(barShape)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    barColor.copy(alpha = if (isSel) 1f else 0.86f),
                                                    barColor.copy(alpha = if (isSel) 0.80f else 0.56f)
                                                )
                                            )
                                        )
                                        .then(
                                            if (isSel) Modifier.border(1.5.dp, c.accentTeal, barShape) else Modifier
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
            AnimatedContent(
                targetState = selectedItem,
                transitionSpec = { (fadeIn(tween(150)) + slideInVertically { it / 5 }) togetherWith fadeOut(tween(100)) },
                label = "historyPointReadout"
            ) { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${DateUtil.formatFullDate(item.first)} · ${DurationFormatter.formatMinutes(item.second)}",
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
        }
    }
}

@Composable
private fun ZoomPillBtn(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .bouncyClickable(pressedScale = 0.90f, withHaptics = false, onClick = onClick)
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
