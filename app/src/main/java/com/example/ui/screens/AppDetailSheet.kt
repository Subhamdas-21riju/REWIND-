package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import com.example.domain.DurationFormatter
import com.example.domain.TimeHolderEvaluator
import com.example.ui.components.AppBadgeIcon
import com.example.ui.components.PinchZoomHistoryChart
import com.example.ui.components.bouncyClickable
import com.example.ui.theme.RewindTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailSheet(
    app: AppMeta,
    history: List<Pair<String, Int>>,
    iconBitmap: Bitmap?,
    matchingTimeHolders: List<TimeHolderRule> = emptyList(),
    onDismiss: () -> Unit,
    onChangeCategory: (AppCategory) -> Unit,
    onChangeLimit: (Int) -> Unit,
    onTogglePin: (Boolean) -> Unit,
    onAddTimeHolderForApp: () -> Unit = {}
) {
    val c = RewindTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = LocalHapticFeedback.current

    val last7Total = remember(history) { history.takeLast(7).sumOf { it.second } }
    val avg7 = last7Total / 7f
    var sliderValue by remember(app.packageName, app.dailyLimitMinutes) {
        mutableFloatStateOf(app.dailyLimitMinutes.toFloat().coerceIn(0f, 180f))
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppBadgeIcon(app = app, iconBitmap = iconBitmap, size = 48.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = app.packageName,
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // 7-day & Avg KPIs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(c.surfaceMuted)
                        .padding(14.dp)
                ) {
                    Text("LAST 7 DAYS", style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp), color = c.textSecondary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = DurationFormatter.formatMinutes(last7Total),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"),
                        color = c.textPrimary
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(c.surfaceMuted)
                        .padding(14.dp)
                ) {
                    Text("DAILY AVG", style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp), color = c.textSecondary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = DurationFormatter.formatMinutes(avg7),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"),
                        color = c.textPrimary
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Interactive Pinch-Zoom & Horizontally Scrollable Usage History Bar Chart
            val historyBarColor = when (app.category) {
                AppCategory.PRODUCTIVE -> c.productive
                AppCategory.WASTED -> c.wasted
                AppCategory.NEUTRAL -> c.accentBlue
            }
            PinchZoomHistoryChart(
                history = history,
                barColor = historyBarColor
            )

            Spacer(Modifier.height(20.dp))

            // 3-way Classification selector with gliding spring pill + category color morph
            Text("CLASSIFICATION", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
            Spacer(Modifier.height(8.dp))
            val selectedCatIdx = AppCategory.entries.indexOf(app.category).coerceAtLeast(0)
            val glideCatIndex = animateFloatAsState(
                targetValue = selectedCatIdx.toFloat(),
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                label = "catGlideIdx"
            )
            val targetPillColor = when (app.category) {
                AppCategory.PRODUCTIVE -> c.productive
                AppCategory.NEUTRAL -> c.neutral
                AppCategory.WASTED -> c.wasted
            }
            val pillColor by animateColorAsState(
                targetValue = targetPillColor,
                animationSpec = tween(220),
                label = "catPillColor"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(c.surfaceMuted)
                    .border(1.dp, c.border, CircleShape)
                    .padding(4.dp)
                    .drawBehind {
                        val slotW = size.width / AppCategory.entries.size.toFloat()
                        val x = slotW * glideCatIndex.value
                        val r = size.height * 0.5f
                        drawRoundRect(
                            color = pillColor,
                            topLeft = Offset(x, 0f),
                            size = Size(slotW, size.height),
                            cornerRadius = CornerRadius(r, r)
                        )
                    }
            ) {
                AppCategory.entries.forEach { cat ->
                    val selected = app.category == cat
                    val textColor by animateColorAsState(
                        targetValue = if (selected) Color.White else c.textSecondary,
                        animationSpec = tween(160),
                        label = "catTextTint"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .testTag("detail_classify_${cat.name.lowercase()}")
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onChangeCategory(cat)
                                }
                            )
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = cat.label,
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                            color = textColor
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // Per-App Daily Limit Slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("DAILY LIMIT", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                AnimatedContent(
                    targetState = if (sliderValue.roundToInt() <= 0) "No limit" else DurationFormatter.formatMinutes(sliderValue.roundToInt()),
                    transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(80)) },
                    label = "dailyLimitReadout"
                ) { limitTxt ->
                    Text(
                        text = limitTxt,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                        color = c.textPrimary
                    )
                }
            }
            Slider(
                value = sliderValue,
                onValueChange = { sliderValue = (it / 5f).roundToInt() * 5f },
                onValueChangeFinished = { onChangeLimit(sliderValue.roundToInt()) },
                valueRange = 0f..180f,
                colors = SliderDefaults.colors(
                    thumbColor = c.accentTeal,
                    activeTrackColor = c.accentTeal,
                    inactiveTrackColor = c.surfaceMuted
                )
            )

            Spacer(Modifier.height(10.dp))

            // Pin to Floating PiP Capsule toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.surfaceMuted)
                    .bouncyClickable(pressedScale = 0.965f) { onTogglePin(!app.isPinnedToCapsule) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pin to Floating Capsule", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    Text("Track this app live in the overlay pill.", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                }
                Switch(
                    checked = app.isPinnedToCapsule,
                    onCheckedChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTogglePin(it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = c.accentTeal
                    ),
                    modifier = Modifier.testTag("detail_pin_capsule_switch")
                )
            }

            Spacer(Modifier.height(10.dp))

            val coveringCount = matchingTimeHolders.count {
                it.enabled && TimeHolderEvaluator.ruleTargetsPackage(it, app.packageName, app)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.surfaceMuted)
                    .bouncyClickable(pressedScale = 0.965f, onClick = onAddTimeHolderForApp)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
                    .testTag("detail_add_time_holder"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Time Holders", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    Text(
                        text = if (coveringCount == 0) {
                            "Lock this app during scheduled hours"
                        } else {
                            "Covered by $coveringCount active Time Holder${if (coveringCount == 1) "" else "s"}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary
                    )
                }
                Text(
                    text = "+ Add Hold",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = c.accentTeal
                )
            }
        }
    }
}
