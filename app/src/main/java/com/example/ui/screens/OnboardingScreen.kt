package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.OneUiCard
import com.example.ui.components.StaggeredEntrance
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentTeal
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
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onRefreshPermissions() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 20.dp)
    ) {
        // One UI generous viewing area
        Spacer(Modifier.height(22.dp))
        StaggeredEntrance(0) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(listOf(AccentTeal, AccentBlue))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "REWIND logo",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        StaggeredEntrance(1) {
            Text(
                text = "Screen time\n≠ wasted time.",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 36.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = c.textPrimary
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Classify your apps as Productive, Normal, or Wasted. REWIND runs 100% locally on your device—zero cloud tracking.",
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 22.sp),
                color = c.textSecondary
            )
        }

        Spacer(Modifier.height(24.dp))

        StaggeredEntrance(2) {
            OneUiCard(padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = c.accentTeal, modifier = Modifier.size(18.dp))
                    Text(
                        text = "LIVE ANDROID PERMISSIONS",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.accentTeal
                    )
                }
                Spacer(Modifier.height(14.dp))

                PermissionActionRow(
                    icon = Icons.Rounded.QueryStats,
                    title = "Usage Access",
                    subtitle = "Required for live screen time, unlocks & hourly history.",
                    granted = permissions.usageAccessGranted,
                    onClick = { PermissionHelper.launchSafely(context, PermissionHelper.usageAccessSettingsIntent(context)) }
                )
                Spacer(Modifier.height(10.dp))
                PermissionActionRow(
                    icon = Icons.Rounded.PictureInPictureAlt,
                    title = "Display Over Other Apps",
                    subtitle = "Optional. Powers the floating PiP capsule timer.",
                    granted = permissions.overlayGranted,
                    onClick = { PermissionHelper.launchSafely(context, PermissionHelper.overlaySettingsIntent(context)) }
                )
                Spacer(Modifier.height(10.dp))
                PermissionActionRow(
                    icon = Icons.Rounded.Notifications,
                    title = "Notifications",
                    subtitle = "Optional. Keeps the capsule timer active reliably.",
                    granted = permissions.notificationsGranted,
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onRefreshPermissions()
                        }
                    }
                )
            }
        }

        Spacer(Modifier.height(24.dp))

        StaggeredEntrance(3) {
            Button(
                onClick = onContinueLive,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = c.accentTeal),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("onboarding_continue_live_button")
            ) {
                Text(
                    text = if (permissions.usageAccessGranted) "Start Live Tracking" else "Continue with Live Setup",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                    color = Color.White
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onExploreDemo,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("onboarding_demo_button")
            ) {
                Text(
                    text = "Preview with 380-Day Demo Data",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                    color = c.textPrimary
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PermissionActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    val c = RewindTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.surfaceMuted)
            .border(1.dp, if (granted) c.productive.copy(alpha = 0.35f) else c.border, RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (granted) c.productiveBg else c.surfaceGlass),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                contentDescription = null,
                tint = if (granted) c.productive else c.textPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = c.textSecondary)
        }
        if (!granted) {
            Button(
                onClick = onClick,
                shape = CircleShape,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.textPrimary),
                modifier = Modifier.height(36.dp)
            ) {
                Text("Allow", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.background)
            }
        } else {
            Text("Granted", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.productive)
        }
    }
}
