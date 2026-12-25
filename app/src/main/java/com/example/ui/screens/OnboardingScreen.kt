package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.example.R
import com.example.ui.components.OneUiCard
import com.example.ui.components.StaggeredEntrance
import com.example.ui.theme.CapsuleGreen
import com.example.ui.theme.RewindTheme
import com.example.util.PermissionHelper
import com.example.util.PermissionStatusSnapshot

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
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onRefreshPermissions() }

    val readyCount = listOf(
        permissions.usageAccessGranted,
        permissions.overlayGranted,
        permissions.notificationsGranted
    ).count { it }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .widthIn(max = 540.dp)
                .align(Alignment.TopCenter)
        ) {
            // Editorial Hero Banner Card
            StaggeredEntrance(0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(238.dp)
                        .shadow(
                            elevation = if (c.isDark) 20.dp else 12.dp,
                            shape = RoundedCornerShape(28.dp),
                            ambientColor = c.accentTeal.copy(alpha = 0.25f)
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

                    // Rich scrim for crisp legibility over the artwork
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x660B0C0E),
                                        Color(0x280B0C0E),
                                        Color(0xDE0B0C0E)
                                    )
                                )
                            )
                    )

                    // Top row: Brand pill + Pop Timer Pill teaser
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .align(Alignment.TopCenter),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "REWIND",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.6.sp
                                ),
                                color = Color.White
                            )
                        }

                        // Compact Pop Timer Pill teaser matching the real floating pill
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xCC141821))
                                .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(CapsuleGreen)
                            )
                            Text(
                                text = "00:00",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = Color.White
                            )
                        }
                    }

                    // Bottom hero typography
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 20.dp, vertical = 18.dp)
                    ) {
                        Text(
                            text = "Own your time,\nwithout guesswork.",
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontSize = 29.sp,
                                lineHeight = 33.sp,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = Color.White
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Track Productive vs. Wasted hours and keep your history even across reinstalls.",
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                            color = Color.White.copy(alpha = 0.84f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Horizontal Feature Highlights Strip
            StaggeredEntrance(1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FeatureHighlightPill(Icons.Rounded.AutoGraph, "Smart Categories")
                    FeatureHighlightPill(Icons.Rounded.Timer, "Pop Timer Pill")
                    FeatureHighlightPill(Icons.Rounded.Lock, "100% On-Device")
                }
            }

            Spacer(Modifier.height(14.dp))

            // Quick Setup Permissions Card
            StaggeredEntrance(2) {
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
                                    if (permissions.usageAccessGranted) c.productiveBg
                                    else c.accentTeal.copy(alpha = 0.14f)
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (permissions.usageAccessGranted) "Ready · $readyCount/3" else "$readyCount of 3 granted",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (permissions.usageAccessGranted) c.productive else c.accentTeal
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    PermissionActionRow(
                        icon = Icons.Rounded.QueryStats,
                        title = "Usage Access",
                        subtitle = "Required for live screen time, unlocks & continuous app history.",
                        requiredBadge = "Required",
                        granted = permissions.usageAccessGranted,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            PermissionHelper.launchSafely(
                                context,
                                PermissionHelper.usageAccessSettingsIntent(context)
                            )
                        }
                    )
                    Spacer(Modifier.height(10.dp))
                    PermissionActionRow(
                        icon = Icons.Rounded.PictureInPictureAlt,
                        title = "Display Over Other Apps",
                        subtitle = "Powers the Pop Timer Pill inside enabled apps.",
                        requiredBadge = null,
                        granted = permissions.overlayGranted,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            PermissionHelper.launchSafely(
                                context,
                                PermissionHelper.overlaySettingsIntent(context)
                            )
                        }
                    )
                    Spacer(Modifier.height(10.dp))
                    PermissionActionRow(
                        icon = Icons.Rounded.Notifications,
                        title = "Notifications",
                        subtitle = "Keeps the Pop Timer Pill watcher active reliably.",
                        requiredBadge = null,
                        granted = permissions.notificationsGranted,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onRefreshPermissions()
                            }
                        }
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Primary & Secondary CTAs
            StaggeredEntrance(3) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onContinueLive()
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = c.accentTeal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .testTag("onboarding_continue_live_button")
                    ) {
                        Text(
                            text = if (permissions.usageAccessGranted) "Start Live Tracking" else "Continue to REWIND",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onExploreDemo()
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("onboarding_demo_button")
                    ) {
                        Text(
                            text = "Explore 380-Day Demo Data",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                            color = c.textPrimary
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun FeatureHighlightPill(
    icon: ImageVector,
    label: String
) {
    val c = RewindTheme.colors
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(c.surfaceGlass)
            .border(1.dp, c.border, CircleShape)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = c.accentTeal,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = c.textPrimary
        )
    }
}

@Composable
private fun PermissionActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    requiredBadge: String?,
    granted: Boolean,
    onClick: () -> Unit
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
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(rowBg)
            .border(1.dp, rowBorder, RoundedCornerShape(18.dp))
            .clickable(enabled = !granted, onClick = onClick)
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
