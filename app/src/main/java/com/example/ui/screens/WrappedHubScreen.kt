package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.DurationFormatter
import com.example.domain.UsageAggregate
import com.example.ui.MonthlyWrappedSummary
import com.example.ui.WrappedState
import com.example.ui.components.bouncyClickable
import com.example.ui.theme.WrappedEmerald
import com.example.ui.theme.WrappedForest
import com.example.ui.theme.WrappedMagenta
import com.example.ui.theme.WrappedOrange
import com.example.ui.theme.WrappedPurple
import com.example.ui.theme.WrappedSpotifyGreen
import com.example.util.DateUtil
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun WrappedHubScreen(
    wrappedState: WrappedState,
    yearAggregate: UsageAggregate,
    onClose: () -> Unit,
    onOpenMonthSlides: (yearMonth: String) -> Unit,
    onOpenAnnualSlides: () -> Unit
) {
    BackHandler { onClose() }

    var expandedYearMonth by remember(wrappedState.previousMonths) {
        mutableStateOf<String?>(null)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF080B12))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        // Abstract cosmic aurora backdrop
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(WrappedSpotifyGreen.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.86f, size.height * 0.14f),
                    radius = size.width * 0.65f
                ),
                center = Offset(size.width * 0.86f, size.height * 0.14f),
                radius = size.width * 0.65f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(WrappedMagenta.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.56f),
                    radius = size.width * 0.72f
                ),
                center = Offset(size.width * 0.12f, size.height * 0.56f),
                radius = size.width * 0.72f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF2563EB).copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.78f, size.height * 0.88f),
                    radius = size.width * 0.62f
                ),
                center = Offset(size.width * 0.78f, size.height * 0.88f),
                radius = size.width * 0.62f
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f))
                        .testTag("wrapped_hub_close_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = Color.White
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "REWIND WRAPPED",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.4.sp
                        ),
                        color = WrappedSpotifyGreen
                    )
                    Text(
                        text = "Your Screen Time Stories",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 21.sp
                        ),
                        color = Color.White
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!wrappedState.isUnlocked) {
                    item(key = "wrapped_countdown_card") {
                        MonthUnlockCountdownCard(daysTracked = wrappedState.daysTracked)
                    }
                } else {
                    // 1. Previous Wrapped Months List on Top (expandable with down arrow)
                    if (wrappedState.previousMonths.isNotEmpty()) {
                        item(key = "previous_months_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "PREVIOUS MONTHS",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.1.sp
                                    ),
                                    color = Color.White.copy(alpha = 0.68f)
                                )
                                Text(
                                    text = "${wrappedState.previousMonths.size} archive${if (wrappedState.previousMonths.size == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.55f)
                                )
                            }
                        }

                        items(
                            items = wrappedState.previousMonths,
                            key = { it.yearMonth }
                        ) { summary ->
                            PreviousMonthExpandableCard(
                                summary = summary,
                                expanded = expandedYearMonth == summary.yearMonth,
                                onToggleExpand = {
                                    expandedYearMonth = if (expandedYearMonth == summary.yearMonth) {
                                        null
                                    } else {
                                        summary.yearMonth
                                    }
                                },
                                onPlaySlides = { onOpenMonthSlides(summary.yearMonth) }
                            )
                        }
                    }

                    // 2. ONLY the Latest Ended Month as a 4x2 Full Hero Tile at the bottom
                    wrappedState.latestEndedMonth?.let { latest ->
                        item(key = "latest_ended_month_header") {
                            Text(
                                text = "LATEST COMPLETED MONTH",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.1.sp
                                ),
                                color = Color.White.copy(alpha = 0.68f),
                                modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                            )
                        }

                        item(key = "latest_ended_month_4x2_tile") {
                            LatestEndedMonthFullTile(
                                summary = latest,
                                onGetSlides = { onOpenMonthSlides(latest.yearMonth) }
                            )
                        }
                    }

                    // 3. Annual Wrapped appears ONLY after completing a full year
                    if (wrappedState.annualUnlocked) {
                        item(key = "annual_wrapped_header") {
                            Text(
                                text = "FULL YEAR EDITION",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.1.sp
                                ),
                                color = Color(0xFFFF8EC7),
                                modifier = Modifier.padding(top = 6.dp, start = 2.dp)
                            )
                        }

                        item(key = "annual_wrapped_tile") {
                            AnnualWrappedFullTile(
                                yearAggregate = yearAggregate,
                                onOpenAnnual = onOpenAnnualSlides
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthUnlockCountdownCard(daysTracked: Int) {
    val left = (30 - daysTracked).coerceAtLeast(0)
    val progressTarget = (daysTracked / 30f).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 340f),
        label = "monthCountdownProgress"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF131A26), Color(0xFF172620), Color(0xFF111822))
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(28.dp))
            .padding(22.dp)
            .testTag("wrapped_month_countdown_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(WrappedSpotifyGreen.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = WrappedSpotifyGreen,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = "FIRST MONTHLY WRAPPED",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        ),
                        color = WrappedSpotifyGreen
                    )
                    Text(
                        text = "$daysTracked of 30 days tracked",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = Color.White
                    )
                }
            }

            Text(
                text = "Your Monthly Wrapped story unlocks automatically once your first full month is tracked ($left day${if (left == 1) "" else "s"} left).",
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                color = Color.White.copy(alpha = 0.80f)
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Unlock countdown",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                    Text(
                        text = "$left day${if (left == 1) "" else "s"} remaining",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = WrappedSpotifyGreen
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedProgress)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(WrappedSpotifyGreen)
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviousMonthExpandableCard(
    summary: MonthlyWrappedSummary,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onPlaySlides: () -> Unit
) {
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(220),
        label = "prevMonthArrow"
    )
    val deltaText = summary.previousStats?.takeIf { it.wastedMinutes > 0 }?.let { prev ->
        val diff = summary.stats.wastedMinutes - prev.wastedMinutes
        val pct = ((abs(diff).toFloat() / prev.wastedMinutes) * 100f).roundToInt()
        when {
            diff < 0 -> "↓ $pct% vs prior mo"
            diff > 0 -> "↑ +$pct% vs prior mo"
            else -> "0% vs prior mo"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF131823))
            .border(
                width = 1.dp,
                color = if (expanded) WrappedSpotifyGreen.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(22.dp)
            )
            .clickable(onClick = onToggleExpand)
            .padding(16.dp)
            .testTag("wrapped_prev_month_${summary.yearMonth}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF1E3A2F), Color(0xFF28204B))
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = summary.shortTitle.take(3).uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp
                    ),
                    color = WrappedSpotifyGreen
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = summary.monthTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                Text(
                    text = "${DurationFormatter.formatMinutes(summary.stats.wastedMinutes)} wasted · ${summary.stats.wastedPercent}%",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = Color.White.copy(alpha = 0.68f)
                )
            }

            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse ${summary.monthTitle}" else "Expand ${summary.monthTitle}",
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer { rotationZ = arrowRotation }
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(180)) + expandVertically(tween(220)),
            exit = fadeOut(tween(130)) + shrinkVertically(tween(180))
        ) {
            Column(
                modifier = Modifier.padding(top = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HubStatTile(
                        label = "TOTAL TIME",
                        value = DurationFormatter.formatMinutes(summary.stats.totalMinutes),
                        modifier = Modifier.weight(1f)
                    )
                    HubStatTile(
                        label = "WASTED",
                        value = DurationFormatter.formatMinutes(summary.stats.wastedMinutes),
                        valueColor = Color(0xFFFF6D8A),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HubStatTile(
                        label = "PRODUCTIVE",
                        value = DurationFormatter.formatMinutes(summary.stats.productiveMinutes),
                        valueColor = WrappedSpotifyGreen,
                        modifier = Modifier.weight(1f)
                    )
                    HubStatTile(
                        label = "TOP DISTRACTION",
                        value = summary.stats.topWastedApp?.app?.appName ?: "None",
                        modifier = Modifier.weight(1f)
                    )
                }

                if (deltaText != null) {
                    Text(
                        text = deltaText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }

                Button(
                    onClick = onPlaySlides,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WrappedSpotifyGreen,
                        contentColor = Color(0xFF09140D)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("wrapped_play_month_${summary.yearMonth}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Play Slides",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                    )
                }
            }
        }
    }
}

@Composable
private fun HubStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = Color.White
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, letterSpacing = 0.7.sp),
            color = Color.White.copy(alpha = 0.58f)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                fontFeatureSettings = "tnum"
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LatestEndedMonthFullTile(
    summary: MonthlyWrappedSummary,
    onGetSlides: () -> Unit
) {
    // 4x2 Full Hero Tile exclusively for the latest completed month
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 182.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(WrappedForest, WrappedEmerald, Color(0xFF0F6B43))))
            .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(28.dp))
            .bouncyClickable(pressedScale = 0.97f, onClick = onGetSlides)
            .testTag("wrapped_latest_month_tile")
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val wave = Path().apply {
                moveTo(0f, size.height * 0.76f)
                cubicTo(
                    size.width * 0.30f, size.height * 0.42f,
                    size.width * 0.65f, size.height * 1.02f,
                    size.width, size.height * 0.54f
                )
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(wave, color = Color(0xFF091A12).copy(alpha = 0.34f))
            drawCircle(
                color = WrappedSpotifyGreen.copy(alpha = 0.28f),
                radius = size.width * 0.28f,
                center = Offset(size.width * 0.92f, size.height * 0.16f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.15f),
                radius = size.width * 0.18f,
                center = Offset(size.width * 0.88f, size.height * 0.86f),
                style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 182.dp)
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = summary.monthTitle.uppercase(),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.1.sp
                    ),
                    color = WrappedSpotifyGreen
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.26f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${summary.stats.daysCount}d tracked",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "${DurationFormatter.formatMinutes(summary.stats.wastedMinutes)} Lost",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Black,
                        fontSize = 28.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = Color.White
                )
                Text(
                    text = "Total ${DurationFormatter.formatMinutes(summary.stats.totalMinutes)} · Productive ${DurationFormatter.formatMinutes(summary.stats.productiveMinutes)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = Color.White.copy(alpha = 0.88f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Top sink: ${summary.stats.topWastedApp?.app?.appName ?: "None"}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.84f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )

                Button(
                    onClick = onGetSlides,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF09140D)
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Get Wrapped Slides",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                    )
                }
            }
        }
    }
}

@Composable
private fun AnnualWrappedFullTile(
    yearAggregate: UsageAggregate,
    onOpenAnnual: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 168.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(WrappedPurple, WrappedMagenta, WrappedOrange)))
            .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(28.dp))
            .bouncyClickable(pressedScale = 0.97f, onClick = onOpenAnnual)
            .testTag("wrapped_annual_hero_tile")
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.14f),
                radius = size.width * 0.26f,
                center = Offset(size.width * 0.90f, size.height * 0.20f)
            )
            drawCircle(
                color = Color(0xFF1B0938).copy(alpha = 0.30f),
                radius = size.width * 0.34f,
                center = Offset(size.width * 0.14f, size.height * 0.96f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 168.dp)
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Color(0xFFFFE066),
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "${DateUtil.currentYear()} ANNUAL WRAPPED",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.2.sp
                    ),
                    color = Color.White
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "${DurationFormatter.formatDaysHoursMinutes(yearAggregate.wastedMinutes)} Lost",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Black,
                        fontFeatureSettings = "tnum"
                    ),
                    color = Color.White
                )
                Text(
                    text = "${yearAggregate.daysCount} days in review · ${DurationFormatter.formatMinutes(yearAggregate.productiveMinutes)} productive",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.90f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = onOpenAnnual,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF121212)
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Play Annual Wrapped",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                    )
                }
            }
        }
    }
}
