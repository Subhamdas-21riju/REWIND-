package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.example.R
import com.example.ui.components.OneUiCard
import com.example.ui.components.bouncyClickable
import com.example.ui.theme.CapsuleGreen
import com.example.ui.theme.CapsuleRed
import com.example.ui.theme.CapsuleYellow
import com.example.ui.theme.RewindTheme
import com.example.ui.theme.WrappedEmerald
import com.example.ui.theme.WrappedForest
import com.example.ui.theme.WrappedMagenta
import com.example.ui.theme.WrappedOrange
import com.example.ui.theme.WrappedPurple
import com.example.ui.theme.WrappedSpotifyGreen
import com.example.util.PermissionHelper
import com.example.util.PermissionStatusSnapshot
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

@Composable
fun OnboardingScreen(
    permissions: PermissionStatusSnapshot,
    onContinueLive: () -> Unit,
    onExploreDemo: () -> Unit,
    onRefreshPermissions: () -> Unit
) {
    val c = RewindTheme.colors
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { 4 })

    val readyCount = listOf(
        permissions.usageAccessGranted,
        permissions.accessibilityGranted,
        permissions.overlayGranted,
        permissions.batteryUnrestricted
    ).count { it }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Top Brand + Skip Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.surfaceGlass)
                            .border(1.dp, c.border, CircleShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "REWIND",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.6.sp
                            ),
                            color = c.textPrimary
                        )
                    }
                    Text(
                        text = "${pagerState.currentPage + 1} / 4",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = c.textTertiary
                    )
                }

                AnimatedVisibility(
                    visible = pagerState.currentPage < 3,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(140))
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(c.surfaceMuted)
                            .border(1.dp, c.border, CircleShape)
                            .bouncyClickable(pressedScale = 0.93f) {
                                scope.launch { pagerState.animateScrollToPage(3) }
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                            .testTag("onboarding_skip_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Skip",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                            color = c.textSecondary
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Interactive 4-Slide App Presentation Pager
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                pageSpacing = 14.dp
            ) { page ->
                val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                val pageScale = lerp(0.955f, 1f, 1f - pageOffset)
                val pageAlpha = lerp(0.72f, 1f, 1f - pageOffset)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = pageScale
                            scaleY = pageScale
                            alpha = pageAlpha
                        }
                ) {
                    when (page) {
                        0 -> SlideWelcomeOverview()
                        1 -> SlidePopTimerShowcase()
                        2 -> SlideTrendsAndWrappedShowcase()
                        else -> SlideQuickSetup(
                            permissions = permissions,
                            readyCount = readyCount,
                            onRequestUsage = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                PermissionHelper.launchSafely(
                                    context,
                                    PermissionHelper.usageAccessSettingsIntent(context)
                                )
                            },
                            onRequestAccessibility = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                PermissionHelper.launchSafely(
                                    context,
                                    PermissionHelper.accessibilitySettingsIntent(context)
                                )
                            },
                            onOpenAppInfoRestricted = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                PermissionHelper.launchSafely(
                                    context,
                                    PermissionHelper.appDetailsIntent(context)
                                )
                            },
                            onRequestOverlay = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                PermissionHelper.launchSafely(
                                    context,
                                    PermissionHelper.overlaySettingsIntent(context)
                                )
                            },
                            onRequestBattery = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                PermissionHelper.launchSafely(
                                    context,
                                    PermissionHelper.batteryOptimizationIntent(context)
                                )
                            },
                            onContinueLive = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onContinueLive()
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Animated Page Dots + Next / Setup Footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(4) { idx ->
                        val active = idx == pagerState.currentPage
                        val dotWidth by animateDpAsState(
                            targetValue = if (active) 24.dp else 7.dp,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                            label = "pagerDotW"
                        )
                        val dotColor by animateColorAsState(
                            targetValue = if (active) c.accentTeal else c.textTertiary.copy(alpha = 0.35f),
                            animationSpec = tween(180),
                            label = "pagerDotC"
                        )
                        Box(
                            modifier = Modifier
                                .height(7.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(dotColor)
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    scope.launch { pagerState.animateScrollToPage(idx) }
                                }
                        )
                    }
                }

                if (pagerState.currentPage < 3) {
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = c.accentTeal),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("onboarding_next_button")
                    ) {
                        Text(
                            text = if (pagerState.currentPage == 2) "Setup" else "Next",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                } else {
                    Text(
                        text = "Swipe back to review",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textTertiary
                    )
                }
            }
        }
    }
}

@Composable
private fun SlideWelcomeOverview() {
    val c = RewindTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(248.dp)
                .then(
                    if (!c.isDark) {
                        Modifier.shadow(12.dp, RoundedCornerShape(28.dp), ambientColor = c.accentTeal.copy(alpha = 0.22f))
                    } else Modifier
                )
                .clip(RoundedCornerShape(28.dp))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(28.dp))
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_onboarding_hero_1797970725812),
                contentDescription = "REWIND focus illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0x550B0C0E), Color(0x220B0C0E), Color(0xE00B0C0E))
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .padding(20.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "SCREEN TIME ACCOUNTABILITY",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Own your time,\nwithout guesswork.",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 28.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = Color.White
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Separate intentional Productive hours from endless scrolling and keep every day archived safely on your phone.",
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                    color = Color.White.copy(alpha = 0.84f)
                )
            }
        }

        OneUiCard {
            Text("HOW REWIND SCORES YOUR DAY", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CategoryPreviewChip("Productive", "Study · Work", c.productive, c.productiveBg, Modifier.weight(1f))
                CategoryPreviewChip("Normal", "Utility · Chat", c.neutral, c.neutralBg, Modifier.weight(1f))
                CategoryPreviewChip("Wasted", "Feeds · Reels", c.wasted, c.wastedBg, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(CircleShape)
            ) {
                val gap = 4.dp.toPx()
                val w1 = size.width * 0.44f
                val w2 = size.width * 0.24f
                val w3 = (size.width - w1 - w2 - gap * 2).coerceAtLeast(0f)
                drawRoundRect(c.productive, Offset.Zero, Size(w1, size.height), CornerRadius(size.height / 2f))
                drawRoundRect(c.neutral, Offset(w1 + gap, 0f), Size(w2, size.height), CornerRadius(size.height / 2f))
                drawRoundRect(c.wasted, Offset(w1 + w2 + gap * 2, 0f), Size(w3, size.height), CornerRadius(size.height / 2f))
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FeatureMiniTag("Red Vanished Clock", Color(0xFFFF4567), Modifier.weight(1f))
                FeatureMiniTag("7×24 Peak Grid", c.accentTeal, Modifier.weight(1f))
                FeatureMiniTag("380d Offline", c.productive, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Tap any app anytime to reclassify it or pin a daily limit.",
                style = MaterialTheme.typography.labelSmall,
                color = c.textSecondary
            )
        }
    }
}

@Composable
private fun FeatureMiniTag(
    text: String,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(c.surfaceMuted)
            .border(1.dp, c.border, CircleShape)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
            color = c.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun SlidePopTimerShowcase() {
    val c = RewindTheme.colors
    var demoStage by remember { mutableIntStateOf(0) }
    val stages = remember {
        listOf(
            Triple("Focused", "04:12", "Inside daily goal · silent green pulse"),
            Triple("Approaching", "18:45", "80%+ of limit reached · amber dot shift"),
            Triple("Over Limit", "31:20", "Limit crossed · silent crimson indicator")
        )
    }
    val dotColor by animateColorAsState(
        targetValue = when (demoStage) {
            0 -> CapsuleGreen
            1 -> CapsuleYellow
            else -> CapsuleRed
        },
        animationSpec = tween(220),
        label = "demoPillDot"
    )
    val pillScale by animateFloatAsState(
        targetValue = if (demoStage == 2) 1.07f else 1f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 400f),
        label = "demoPillScale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OneUiCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = c.accentTeal, modifier = Modifier.size(19.dp))
                Text("LIVE POP TIMER PILL", style = MaterialTheme.typography.labelMedium, color = c.accentTeal)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Gentle awareness,\nright where you scroll.",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = c.textPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "A lightweight floating pill appears only inside pinned apps. No annoying popups—just a silent color-shifting dot.",
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                color = c.textSecondary
            )

            Spacer(Modifier.height(16.dp))

            // Interactive Pill Demo Stage
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(c.surfaceMuted)
                    .border(1.dp, c.border, RoundedCornerShape(22.dp))
                    .bouncyClickable(pressedScale = 0.975f) { demoStage = (demoStage + 1) % 3 }
                    .padding(vertical = 24.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val stage = stages[demoStage]
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = pillScale
                            scaleY = pillScale
                        }
                        .clip(CircleShape)
                        .background(if (c.isAmoled) Color.Black else MaterialTheme.colorScheme.surface)
                        .border(1.dp, c.borderStrong, CircleShape)
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                ) {
                    AnimatedContent(
                        targetState = stage.second,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                        label = "demoTimeAnim"
                    ) { timeStr ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Text(
                                text = timeStr,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = c.textPrimary
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stage.third,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = c.textSecondary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Tap preview to cycle states",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = c.accentTeal
                )
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                stages.forEachIndexed { idx, (label, _, _) ->
                    val active = idx == demoStage
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(if (active) c.accentSoft else c.surfaceMuted)
                            .border(1.dp, if (active) c.accentTeal else c.border, CircleShape)
                            .bouncyClickable(pressedScale = 0.94f) { demoStage = idx }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (active) c.accentTeal else c.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SlideTrendsAndWrappedShowcase() {
    val c = RewindTheme.colors
    val heatmapRamp = remember(c.isDark) {
        if (c.isDark) {
            listOf(
                Color(0xFF1D212B),
                Color(0xFF1B355F),
                Color(0xFF285AA8),
                Color(0xFF3B82F6),
                Color(0xFF60A5FA)
            )
        } else {
            listOf(
                Color(0xFFF1F4F9),
                Color(0xFFD6E6FF),
                Color(0xFF8DB9FE),
                Color(0xFF2E7CF6),
                Color(0xFF0057E7)
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OneUiCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.AutoGraph, contentDescription = null, tint = c.accentTeal, modifier = Modifier.size(19.dp))
                Text("ANALYTICS, HEATMAP & WRAPPED", style = MaterialTheme.typography.labelMedium, color = c.accentTeal)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Spot your leaks.\nSee every peak hour.",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = c.textPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Track Time You Vanished in red, swipe weekly comparisons, inspect your 7×24 hourly rhythm with Peak hour detection, and unlock Monthly & Annual Wrapped.",
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                color = c.textSecondary
            )

            Spacer(Modifier.height(14.dp))

            // 7x24 Hourly Activity Heatmap Preview Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(c.surfaceMuted)
                    .border(1.dp, c.border, RoundedCornerShape(20.dp))
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "WEEKLY HOURLY RHYTHM",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.7.sp, fontWeight = FontWeight.Bold),
                        color = c.textSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(c.accentSoft)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "W52",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = c.accentTeal
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (c.isDark) Color(0xFF2B3140) else Color(0xFF9CA3AF))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Peak",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                val sampleGrid = remember {
                    listOf(
                        intArrayOf(4, 3, 2, 0, 0, 0, 1, 2, 3, 2, 4, 4, 3, 4, 3, 2, 1, 2, 3, 4, 4, 3, 4, 4),
                        intArrayOf(3, 1, 0, 0, 0, 0, 0, 1, 3, 3, 4, 3, 2, 3, 4, 4, 3, 4, 4, 3, 4, 4, 4, 3),
                        intArrayOf(2, 2, 0, 0, 0, 0, 1, 1, 2, 3, 2, 4, 3, 3, 2, 1, 3, 4, 4, 4, 3, 4, 4, 2),
                        intArrayOf(4, 3, 1, 0, 0, 0, 0, 2, 3, 4, 2, 2, 3, 2, 3, 4, 3, 4, 4, 4, 3, 3, 4, 3)
                    )
                }
                val cellPath = remember { Path() }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    val gapX = 1.6.dp.toPx()
                    val slotW = size.width / 24f
                    val cellW = (slotW - gapX).coerceAtLeast(2f)
                    val rowH = 8.dp.toPx()
                    val rowStep = 13.dp.toPx()
                    val smallR = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                    val endR = CornerRadius(rowH * 0.5f, rowH * 0.5f)
                    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f)
                    val peakX = (22.5f / 24f) * size.width
                    drawLine(
                        color = c.textTertiary.copy(alpha = 0.45f),
                        start = Offset(peakX, 0f),
                        end = Offset(peakX, size.height),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dash
                    )
                    for (r in 0..3) {
                        val top = r * rowStep + 2.dp.toPx()
                        for (h in 0..23) {
                            val lvl = sampleGrid[r][h]
                            val left = h * slotW + gapX * 0.5f
                            val tl = if (h == 0) endR else smallR
                            val tr = if (h == 23) endR else smallR
                            cellPath.reset()
                            cellPath.addRoundRect(
                                RoundRect(
                                    left = left,
                                    top = top,
                                    right = left + cellW,
                                    bottom = top + rowH,
                                    topLeftCornerRadius = tl,
                                    topRightCornerRadius = tr,
                                    bottomRightCornerRadius = tr,
                                    bottomLeftCornerRadius = tl
                                )
                            )
                            drawPath(path = cellPath, color = heatmapRamp[lvl])
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf("0", "6", "12", "18", "24(h)").forEach {
                        Text(it, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = c.textTertiary)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Time You Vanished red spotlight strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF14161B))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "TIME YOU VANISHED · WEEK",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, letterSpacing = 0.7.sp),
                        color = Color.White.copy(alpha = 0.65f)
                    )
                    Text(
                        text = "08 hrs 36 min",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"),
                        color = Color(0xFFFF4567)
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0x283CC2B2))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "↓ 18% vs last wk",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = Color(0xFF3CC2B2)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Wrapped Duo Mini Posters
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(WrappedForest, WrappedEmerald, WrappedSpotifyGreen)))
                        .padding(12.dp)
                ) {
                    Column {
                        Text("MONTHLY", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.ExtraBold), color = Color.White.copy(alpha = 0.85f))
                        Text("Wrapped\nStory", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold, lineHeight = 17.sp), color = Color.White)
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(WrappedPurple, WrappedMagenta, WrappedOrange)))
                        .padding(12.dp)
                ) {
                    Column {
                        Text("ANNUAL", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.ExtraBold), color = Color.White.copy(alpha = 0.85f))
                        Text("Year in\nReview", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold, lineHeight = 17.sp), color = Color.White)
                    }
                }
            }
        }

        OneUiCard(padding = 14.dp) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.accentTeal, modifier = Modifier.size(18.dp))
                Text(
                    text = "100% On-Device Privacy · JSON & CSV export anytime",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = c.textPrimary
                )
            }
        }
    }
}

@Composable
private fun SlideQuickSetup(
    permissions: PermissionStatusSnapshot,
    readyCount: Int,
    onRequestUsage: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onOpenAppInfoRestricted: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestBattery: () -> Unit,
    onContinueLive: () -> Unit
) {
    val c = RewindTheme.colors
    val coreReady = permissions.usageAccessGranted && permissions.accessibilityGranted
    val isSamsung = remember { PermissionHelper.isSamsungDevice() }
    val needsRestrictedHint = remember { PermissionHelper.needsRestrictedSettingsHint() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OneUiCard(padding = 16.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = c.accentTeal,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "QUICK SETUP",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.accentTeal
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (coreReady) c.productiveBg
                            else c.accentTeal.copy(alpha = 0.14f)
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (readyCount == 4) "All 4 Ready" else "$readyCount of 4 granted",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (coreReady) c.productive else c.accentTeal
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "Enable these 4 permissions for real-time second-by-second tracking, 7-day history backfill, and instant Pop Timer Pill.",
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                color = c.textSecondary
            )

            Spacer(Modifier.height(14.dp))

            PermissionActionRow(
                icon = Icons.Rounded.QueryStats,
                title = "1. Usage Access",
                subtitle = "Backfills the past 7 days of app history & daily unlock counts.",
                requiredBadge = "Backfill",
                granted = permissions.usageAccessGranted,
                onClick = onRequestUsage,
                modifier = Modifier.testTag("onboarding_perm_usage")
            )

            Spacer(Modifier.height(10.dp))

            PermissionActionRow(
                icon = Icons.Rounded.AccessibilityNew,
                title = "2. Accessibility Service",
                subtitle = "Tracks exact foreground app sessions live, drives Pop Timer Pill & Time Holders.",
                requiredBadge = "Live Engine",
                granted = permissions.accessibilityGranted,
                onClick = onRequestAccessibility,
                modifier = Modifier.testTag("onboarding_perm_accessibility")
            )

            AnimatedVisibility(visible = !permissions.accessibilityGranted && needsRestrictedHint) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.accentSoft)
                        .border(1.dp, c.accentTeal.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = c.accentTeal,
                            modifier = Modifier.size(16.dp).padding(top = 1.dp)
                        )
                        Text(
                            text = "Android 13+ APK sideload note: if Accessibility toggle is greyed out, open App Info → tap ⋮ (top right) → Allow restricted settings first.",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                            color = c.textPrimary
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenAppInfoRestricted,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("onboarding_app_info_restricted_button")
                    ) {
                        Text(
                            text = "Open App Info (Allow restricted settings)",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            color = c.accentTeal
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            PermissionActionRow(
                icon = Icons.Rounded.PictureInPictureAlt,
                title = "3. Display Over Other Apps",
                subtitle = "Draws the live floating Pop Timer Pill & Time Holders lock shield.",
                requiredBadge = "Pill",
                granted = permissions.overlayGranted,
                onClick = onRequestOverlay,
                modifier = Modifier.testTag("onboarding_perm_overlay")
            )

            Spacer(Modifier.height(10.dp))

            PermissionActionRow(
                icon = Icons.Rounded.BatteryChargingFull,
                title = "4. Battery Unrestricted",
                subtitle = "Prevents Android from pausing background tracking or Time Holders.",
                requiredBadge = if (isSamsung) "One UI" else null,
                granted = permissions.batteryUnrestricted,
                onClick = onRequestBattery,
                modifier = Modifier.testTag("onboarding_perm_battery")
            )

            if (isSamsung || !permissions.batteryUnrestricted) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.warningBg)
                        .border(1.dp, c.warning.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = c.warning,
                        modifier = Modifier.size(16.dp).padding(top = 1.dp)
                    )
                    Text(
                        text = if (isSamsung) {
                            "Samsung One UI detected: set Battery to Unrestricted AND remove REWIND from Sleeping / Deep sleeping apps in Device Care."
                        } else {
                            "Samsung One UI & OEM tip: disable Sleeping / Deep sleeping apps and set Battery to Unrestricted so tracking stays exact."
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                        color = c.textPrimary
                    )
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onContinueLive,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = c.accentTeal),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .testTag("onboarding_continue_live_button")
            ) {
                Text(
                    text = if (coreReady) "Start Live Hybrid Tracking" else "Continue to REWIND",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun CategoryPreviewChip(
    title: String,
    subtitle: String,
    accent: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        Text(title, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold), color = accent, maxLines = 1)
        Text(subtitle, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = RewindTheme.colors.textSecondary, maxLines = 1)
    }
}

@Composable
private fun PermissionActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    requiredBadge: String?,
    granted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    val rowBg by animateColorAsState(
        targetValue = if (granted) c.productiveBg else c.surfaceMuted,
        animationSpec = tween(220),
        label = "permRowBg"
    )
    val rowBorder by animateColorAsState(
        targetValue = if (granted) c.productive.copy(alpha = 0.38f) else c.border,
        animationSpec = tween(220),
        label = "permRowBorder"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(rowBg)
            .border(1.dp, rowBorder, RoundedCornerShape(18.dp))
            .bouncyClickable(enabled = !granted, pressedScale = 0.975f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (granted) MaterialTheme.colorScheme.surface else c.surfaceGlass),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                contentDescription = null,
                tint = if (granted) c.productive else c.accentTeal,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                if (requiredBadge != null && !granted) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.accentTeal.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = requiredBadge,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                            color = c.accentTeal
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                color = c.textSecondary
            )
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (granted) c.productiveBg else c.accentTeal)
                .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Text(
                text = if (granted) "Granted" else "Allow",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (granted) c.productive else MaterialTheme.colorScheme.onPrimary
            )
        }
    }
}
