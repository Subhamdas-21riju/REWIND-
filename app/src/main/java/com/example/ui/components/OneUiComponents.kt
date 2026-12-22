package com.example.ui.components

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AppMeta
import com.example.data.model.NavTab
import com.example.domain.RoastAlert
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentTeal
import com.example.ui.theme.RewindTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ambient mesh background giving Samsung One UI cards gentle translucent depth. */
@Composable
fun RewindMeshBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val c = RewindTheme.colors
    val bg = MaterialTheme.colorScheme.background
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
            .drawWithCache {
                val r1 = size.width * 0.9f
                val c1 = Offset(size.width * 0.1f, size.height * 0.02f)
                val b1 = Brush.radialGradient(
                    colors = listOf(c.meshTopLeft, Color.Transparent),
                    center = c1,
                    radius = r1
                )
                val r2 = size.width * 0.8f
                val c2 = Offset(size.width * 0.94f, size.height * 0.10f)
                val b2 = Brush.radialGradient(
                    colors = listOf(c.meshTopRight, Color.Transparent),
                    center = c2,
                    radius = r2
                )
                onDrawBehind {
                    drawCircle(brush = b1, radius = r1, center = c1)
                    drawCircle(brush = b2, radius = r2, center = c2)
                }
            }
    ) {
        content()
    }
}

/** One UI continuous squircle frosted-glass card with subtle hairline border and press feel (skips press state on static cards). */
@Composable
fun OneUiCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    containerColor: Color = RewindTheme.colors.surfaceGlass,
    onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = RewindTheme.colors
    val shape = RoundedCornerShape(cornerRadius)
    val shadowAmbient = Color.Black.copy(alpha = if (c.isDark) 0.35f else 0.06f)
    val shadowSpot = Color.Black.copy(alpha = if (c.isDark) 0.35f else 0.08f)
    val elevation = if (c.isDark) 8.dp else 4.dp

    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val pressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (pressed) 0.972f else 1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
            label = "cardScale"
        )
        val haptics = LocalHapticFeedback.current
        Column(
            modifier = modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = shadowAmbient,
                    spotColor = shadowSpot
                )
                .clip(shape)
                .background(containerColor)
                .border(1.dp, c.border, shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                )
                .padding(padding),
            content = content
        )
    } else {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = shadowAmbient,
                    spotColor = shadowSpot
                )
                .clip(shape)
                .background(containerColor)
                .border(1.dp, c.border, shape)
                .padding(padding),
            content = content
        )
    }
}

/** Silky GPU-layer entrance animation for top-of-screen cards with zero scroll stutter. */
@Composable
fun StaggeredEntrance(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    if (index > 2) {
        Box(modifier = modifier) { content() }
        return
    }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
        )
    }
    Box(
        modifier = modifier.graphicsLayer {
            val p = progress.value
            alpha = 0.72f + (0.28f * p)
            translationY = (1f - p) * 10.dp.toPx()
        }
    ) {
        content()
    }
}

/** Top App Bar: Top-left REWIND mark acts as 360° counter-clockwise Sync button; top-right shows Demo badge ONLY when Demo active. */
@Composable
fun RewindTopBar(
    isDemoMode: Boolean,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    val rotation = remember { Animatable(0f) }
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val syncCd = stringResource(R.string.cd_sync_button)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("sync_brand_button")
                    .semantics { contentDescription = syncCd }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = androidx.compose.material3.ripple(bounded = false, radius = 26.dp),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            scope.launch {
                                launch {
                                    scale.animateTo(0.90f, tween(110))
                                    scale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 420f))
                                }
                                rotation.snapTo(0f)
                                rotation.animateTo(
                                    targetValue = -360f,
                                    animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing)
                                )
                            }
                            onSyncClick()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .graphicsLayer {
                            scaleX = scale.value
                            scaleY = scale.value
                        }
                        .shadow(6.dp, RoundedCornerShape(12.dp), ambientColor = AccentTeal.copy(alpha = 0.3f))
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(AccentTeal, AccentBlue))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .size(21.dp)
                            .graphicsLayer {
                                rotationZ = rotation.value
                            }
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    text = "REWIND",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 19.sp,
                        letterSpacing = (-0.4).sp
                    ),
                    color = c.textPrimary
                )
                Text(
                    text = stringResource(R.string.brand_subtitle),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = c.textSecondary
                )
            }
        }

        if (isDemoMode) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(c.accentSoft)
                    .border(1.dp, c.accentTeal.copy(alpha = 0.25f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("demo_mode_badge")
            ) {
                Text(
                    text = stringResource(R.string.demo_badge),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = c.accentTeal
                )
            }
        }
    }
}

/** Non-recomposing coordinate holder for 120fps clipped backdrop blur. */
class BackdropOffsetHolder {
    var rootOffset: Offset = Offset.Zero
    var rootReady: Boolean = false
}

/** Real frosted-glass blurred floating bottom navigation capsule (blurs ONLY the small 368x66dp pill region for 120fps). */
@Composable
fun FloatingGlassNavCapsule(
    activeTab: NavTab,
    onSelectTab: (NavTab) -> Unit,
    backdropLayer: GraphicsLayer? = null,
    backdropOffsets: BackdropOffsetHolder? = null,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    val tabs = remember { NavTab.entries }
    val activeIdx = tabs.indexOf(activeTab).coerceAtLeast(0)
    val haptics = LocalHapticFeedback.current
    val pillBlurLayer = rememberGraphicsLayer()
    val pillCoords = remember {
        object {
            var pos: Offset = Offset.Zero
            var ready: Boolean = false
        }
    }
    val supportsBackdropBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropLayer != null

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 14.dp, start = 16.dp, end = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        val surfaceColor = MaterialTheme.colorScheme.surface
        val glassFillBrush = remember(c.isDark, c.navGlass, surfaceColor, supportsBackdropBlur) {
            if (supportsBackdropBlur) {
                if (c.isDark) {
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.13f),
                            c.navGlass.copy(alpha = 0.56f),
                            surfaceColor.copy(alpha = 0.64f)
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.62f),
                            c.navGlass.copy(alpha = 0.52f),
                            surfaceColor.copy(alpha = 0.46f)
                        )
                    )
                }
            } else {
                if (c.isDark) {
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.14f),
                            c.navGlass.copy(alpha = 0.86f),
                            surfaceColor.copy(alpha = 0.92f)
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.92f),
                            c.navGlass.copy(alpha = 0.84f),
                            surfaceColor.copy(alpha = 0.78f)
                        )
                    )
                }
            }
        }
        val glassSheenBrush = remember(c.isDark) {
            Brush.linearGradient(
                colors = if (c.isDark) {
                    listOf(
                        Color.White.copy(alpha = 0.15f),
                        Color.White.copy(alpha = 0.03f),
                        Color.Transparent
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.52f),
                        Color.White.copy(alpha = 0.10f),
                        Color.Transparent
                    )
                }
            )
        }
        val glassRimBrush = remember(c.isDark, c.textPrimary) {
            Brush.verticalGradient(
                colors = if (c.isDark) {
                    listOf(
                        Color.White.copy(alpha = 0.36f),
                        Color.White.copy(alpha = 0.11f),
                        Color.White.copy(alpha = 0.18f)
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.96f),
                        c.textPrimary.copy(alpha = 0.09f),
                        c.textPrimary.copy(alpha = 0.16f)
                    )
                }
            )
        }
        val activePillBrush = remember(c.isDark, c.accentTeal) {
            if (c.isDark) {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.18f),
                        c.accentTeal.copy(alpha = 0.24f)
                    )
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.86f),
                        c.accentTeal.copy(alpha = 0.16f)
                    )
                )
            }
        }
        val activePillBorder = remember(c.isDark) {
            if (c.isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.92f)
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 368.dp)
                .height(66.dp)
                .onGloballyPositioned { coords ->
                    pillCoords.pos = coords.positionInRoot()
                    pillCoords.ready = true
                }
                .shadow(
                    elevation = if (c.isDark) 20.dp else 12.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = if (c.isDark) 0.50f else 0.14f),
                    spotColor = Color.Black.copy(alpha = if (c.isDark) 0.50f else 0.16f)
                )
                .clip(CircleShape)
                .drawWithCache {
                    val scaleFactor = 0.35f
                    val bw = (size.width * scaleFactor).toInt().coerceAtLeast(1)
                    val bh = (size.height * scaleFactor).toInt().coerceAtLeast(1)
                    val blurPx = 9.dp.toPx()
                    val cachedBlurEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        BlurEffect(
                            radiusX = blurPx,
                            radiusY = blurPx,
                            edgeTreatment = TileMode.Clamp
                        )
                    } else null
                    onDrawBehind {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            cachedBlurEffect != null &&
                            backdropLayer != null &&
                            backdropOffsets != null &&
                            backdropOffsets.rootReady &&
                            pillCoords.ready
                        ) {
                            val dx = pillCoords.pos.x - backdropOffsets.rootOffset.x
                            val dy = pillCoords.pos.y - backdropOffsets.rootOffset.y
                            pillBlurLayer.record(size = IntSize(bw, bh)) {
                                scale(scaleFactor, scaleFactor, pivot = Offset.Zero) {
                                    translate(left = -dx, top = -dy) {
                                        drawLayer(backdropLayer)
                                    }
                                }
                            }
                            if (pillBlurLayer.renderEffect !== cachedBlurEffect) {
                                pillBlurLayer.renderEffect = cachedBlurEffect
                            }
                            scale(1f / scaleFactor, 1f / scaleFactor, pivot = Offset.Zero) {
                                drawLayer(pillBlurLayer)
                            }
                        }
                    }
                }
                .background(glassFillBrush)
                .background(glassSheenBrush)
                .border(1.dp, glassRimBrush, CircleShape)
                .padding(5.dp)
        ) {
            val slotWidth = maxWidth / tabs.size
            val pillOffset by animateDpAsState(
                targetValue = slotWidth * activeIdx,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                label = "navPillOffset"
            )

            // Frosted gliding active lens indicator
            Box(
                modifier = Modifier
                    .offset(x = pillOffset)
                    .width(slotWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(activePillBrush)
                    .border(0.75.dp, activePillBorder, CircleShape)
            )

            Row(modifier = Modifier.fillMaxSize()) {
                tabs.forEach { tab ->
                    val selected = tab == activeTab
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.06f else 0.97f,
                        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
                        label = "navIconScale"
                    )
                    val icon = when (tab) {
                        NavTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
                        NavTab.ANALYTICS -> if (selected) Icons.Rounded.Analytics else Icons.Outlined.Analytics
                        NavTab.APPS -> if (selected) Icons.Rounded.GridView else Icons.Outlined.GridView
                        NavTab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
                    }
                    val itemTint by animateColorAsState(
                        targetValue = if (selected) c.accentTeal else c.textSecondary,
                        animationSpec = tween(140),
                        label = "navItemTint"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .testTag("nav_tab_${tab.name.lowercase()}")
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    if (!selected) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectTab(tab)
                                    }
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = tab.label,
                                tint = itemTint,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = itemTint,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Non-blocking icon loader: hits LruCache synchronously and decodes misses on Dispatchers.IO. */
@Composable
fun rememberAppIcon(
    packageName: String,
    loadIcon: (String) -> Bitmap?,
    getCachedIcon: (String) -> Bitmap? = { null }
): Bitmap? {
    val cached = remember(packageName) { getCachedIcon(packageName) }
    val bmp by produceState(initialValue = cached, key1 = packageName) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { loadIcon(packageName) }
        }
    }
    return bmp
}

/** Displays real Android app icon if loaded, otherwise a crisp stylized monogram/vector tile. */
@Composable
fun AppBadgeIcon(
    app: AppMeta,
    iconBitmap: Bitmap?,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(size * 0.31f)
    val c = RewindTheme.colors
    if (iconBitmap != null) {
        Image(
            bitmap = iconBitmap.asImageBitmap(),
            contentDescription = "${app.appName} icon",
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(shape)
                .border(0.75.dp, c.border, shape)
        )
    } else {
        val bgColor = Color(app.colorHex)
        val icon = when (app.iconKey) {
            "youtube" -> Icons.Rounded.PlayArrow
            "instagram" -> Icons.Rounded.PhotoCamera
            "netflix" -> Icons.Rounded.Movie
            "twitter" -> Icons.Rounded.Tag
            "reddit" -> Icons.Rounded.Forum
            "chrome" -> Icons.Rounded.Public
            "google" -> Icons.Rounded.Search
            "spotify" -> Icons.Rounded.MusicNote
            "whatsapp" -> Icons.Rounded.ChatBubble
            "chatgpt" -> Icons.Rounded.SmartToy
            "kindle" -> Icons.Rounded.MenuBook
            "keep" -> Icons.Rounded.Lightbulb
            else -> null
        }
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = "${app.appName} icon",
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.52f)
                )
            } else {
                Text(
                    text = app.appName.take(1).uppercase(),
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = (size.value * 0.42f).sp
                )
            }
        }
    }
}

/** Escalating 3-tier Roast Banner with pulsing dot on Tier 3 critical alerts. */
@Composable
fun RoastBannerCard(
    roast: RoastAlert,
    onRefreshRoast: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    val (bg, border, accent) = when (roast.tier) {
        3 -> Triple(c.wastedBg, c.wasted.copy(alpha = 0.38f), c.wasted)
        2 -> Triple(c.harshBg, c.harsh.copy(alpha = 0.34f), c.harsh)
        else -> Triple(c.warningBg, c.warning.copy(alpha = 0.30f), c.warning)
    }

    val infinite = rememberInfiniteTransition(label = "roastPulse")
    val pulseAlpha by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "pulseAlpha"
    )
    val shape = RoundedCornerShape(22.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(c.textPrimary.copy(alpha = 0.06f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                if (roast.tier == 3) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .graphicsLayer { alpha = pulseAlpha }
                            .clip(CircleShape)
                            .background(c.wasted)
                    )
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    text = "${roast.badgeTitle.uppercase()} · ${roast.appName.uppercase()}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.5.sp
                    ),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(7.dp))
            AnimatedContent(
                targetState = roast.message,
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInVertically { it / 5 }) togetherWith fadeOut(tween(140))
                },
                label = "roastText"
            ) { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 19.sp
                    ),
                    color = c.textPrimary
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Pace: ~${roast.annualDaysProjected} full days burned per year",
                style = MaterialTheme.typography.labelSmall,
                color = c.textSecondary
            )
        }

        Surface(
            onClick = onRefreshRoast,
            shape = CircleShape,
            color = c.surfaceGlass,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("refresh_roast_button")
        ) {
            Box(
                modifier = Modifier.padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "Next roast",
                    tint = c.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/** One UI Pill Filter Chip with >= 48.dp touch target. */
@Composable
fun OneUiFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val c = RewindTheme.colors
    val haptics = LocalHapticFeedback.current
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
            .clip(CircleShape)
            .then(
                if (selected) Modifier.background(Brush.linearGradient(listOf(c.accentTeal, c.accentBlue)))
                else Modifier
                    .background(c.surfaceMuted)
                    .border(1.dp, c.border, CircleShape)
            )
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
            color = if (selected) Color.White else c.textSecondary,
            maxLines = 1
        )
    }
}
