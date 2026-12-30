package com.example.ui.components

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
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
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AppMeta
import com.example.data.model.NavTab
import com.example.domain.RoastAlert
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.RewindTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LayerOriginHolder {
    var offset: Offset = Offset.Zero
}

/** Tactile spring press + haptics using deferred GPU graphicsLayer reads (zero recompositions). */
fun Modifier.bouncyClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    withHaptics: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val reduced = LocalReducedMotion.current
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (pressed && enabled && !reduced) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
        label = "bouncyScale"
    )
    this
        .graphicsLayer {
            val s = scaleState.value
            if (s != 1f) {
                scaleX = s
                scaleY = s
            }
        }
        .clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = androidx.compose.material3.ripple(),
            onClick = {
                if (withHaptics) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
        )
}

/** Ultra-lightweight ripple + optional haptic click modifier for scrolling LazyColumn rows (zero animation allocations). */
fun Modifier.tactileRowClickable(
    enabled: Boolean = true,
    withHaptics: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val haptics = LocalHapticFeedback.current
    this.clickable(
        enabled = enabled,
        onClick = {
            if (withHaptics) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
    )
}

/** Gliding spring-animated segmented control pill using zero SubcomposeLayout/IntrinsicSize for crash-free 120fps motion. */
@Composable
fun GlidingSegmentedRow(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = RewindTheme.colors.surfaceMuted,
    borderColor: Color = RewindTheme.colors.border,
    indicatorColor: Color = MaterialTheme.colorScheme.surface,
    selectedTextColor: Color = RewindTheme.colors.textPrimary,
    unselectedTextColor: Color = RewindTheme.colors.textSecondary,
    verticalPadding: Dp = 9.dp,
    fontSizeSp: Float = 12.5f,
    testTags: List<String> = emptyList()
) {
    if (items.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    val safeIndex = selectedIndex.coerceIn(0, items.lastIndex)
    val animatedIndex = animateFloatAsState(
        targetValue = safeIndex.toFloat(),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "segmentGlideIndex"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(containerColor)
            .border(1.dp, borderColor, CircleShape)
            .padding(4.dp)
            .drawBehind {
                val count = items.size.coerceAtLeast(1)
                val slotW = size.width / count.toFloat()
                val glideX = slotW * animatedIndex.value
                drawRoundRect(
                    color = indicatorColor,
                    topLeft = androidx.compose.ui.geometry.Offset(glideX, 0f),
                    size = androidx.compose.ui.geometry.Size(slotW, size.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height * 0.5f, size.height * 0.5f)
                )
            }
    ) {
        items.forEachIndexed { idx, label ->
            val selected = idx == safeIndex
            val textColor by animateColorAsState(
                targetValue = if (selected) selectedTextColor else unselectedTextColor,
                animationSpec = tween(140),
                label = "segmentTextTint"
            )
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val textScaleState = animateFloatAsState(
                targetValue = if (pressed) 0.94f else 1f,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
                label = "segmentTextScale"
            )
            val tag = testTags.getOrNull(idx).orEmpty()
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(idx)
                        }
                    )
                    .padding(vertical = verticalPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = fontSizeSp.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = textColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.graphicsLayer {
                        val s = textScaleState.value
                        scaleX = s
                        scaleY = s
                    }
                )
            }
        }
    }
}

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
                    if (c.meshTopLeft != Color.Transparent) {
                        drawCircle(brush = b1, radius = r1, center = c1)
                    }
                    if (c.meshTopRight != Color.Transparent) {
                        drawCircle(brush = b2, radius = r2, center = c2)
                    }
                }
            }
    ) {
        content()
    }
}

/** One UI continuous squircle frosted-glass card with subtle hairline border and press feel (0dp dark shadow for butter scroll). */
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
    val elevation = if (c.isDark) 0.dp else 1.5.dp
    val shadowMod = if (elevation > 0.dp) {
        Modifier.shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.05f),
            spotColor = Color.Black.copy(alpha = 0.06f)
        )
    } else Modifier

    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val pressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (pressed) 0.972f else 1f,
            animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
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
                .then(shadowMod)
                .clip(shape)
                .background(containerColor)
                .border(0.85.dp, c.border, shape)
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
                .then(shadowMod)
                .clip(shape)
                .background(containerColor)
                .border(0.85.dp, c.border, shape)
                .padding(padding),
            content = content
        )
    }
}

/** Lightweight GPU entrance micro-animation for top cards on initial reveal; drops graphicsLayer once settled for zero scroll overhead. */
@Composable
fun StaggeredEntrance(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val reduced = LocalReducedMotion.current
    var hasPlayed by rememberSaveable(index) { mutableStateOf(false) }
    if (index > 4 || reduced || hasPlayed) {
        Box(modifier = modifier) { content() }
        return
    }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(index) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 190, delayMillis = index * 24, easing = FastOutSlowInEasing)
        )
        hasPlayed = true
    }
    Box(
        modifier = modifier.graphicsLayer {
            val p = progress.value
            alpha = 0.45f + (0.55f * p)
            translationY = (1f - p) * 14.dp.toPx()
            val s = 0.988f + (0.012f * p)
            scaleX = s
            scaleY = s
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
                        .shadow(4.dp, RoundedCornerShape(12.dp), ambientColor = c.accentTeal.copy(alpha = 0.25f))
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(c.accentTeal, c.accentBlue))),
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

/** Pinned frosted-glass top header whose hardware blur and translucent veil feather seamlessly into the scroll area below. */
@Composable
fun FrostedTopHeaderOverlay(
    isDemoMode: Boolean,
    onSyncClick: () -> Unit,
    backdropLayer: GraphicsLayer? = null,
    backdropOrigin: LayerOriginHolder? = null,
    blurEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    val bg = MaterialTheme.colorScheme.background
    val headerOrigin = remember { LayerOriginHolder() }
    val canHardwareBlur = blurEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropLayer != null && backdropOrigin != null
    val blurPx = with(LocalDensity.current) { 12.dp.toPx() }
    val glassBlurEffect = remember(blurPx, canHardwareBlur) {
        if (canHardwareBlur) BlurEffect(blurPx, blurPx, TileMode.Clamp) else null
    }
    val featherMaskBrush = remember {
        Brush.verticalGradient(
            0.00f to Color.Black,
            0.60f to Color.Black,
            0.85f to Color(0x55000000),
            1.00f to Color.Transparent
        )
    }
    val headerTintBrush = remember(c.isDark, c.isAmoled, bg, canHardwareBlur) {
        val topAlpha = if (canHardwareBlur) 0.72f else 0.94f
        val midAlpha = if (canHardwareBlur) 0.50f else 0.80f
        Brush.verticalGradient(
            0.00f to bg.copy(alpha = topAlpha),
            0.58f to bg.copy(alpha = midAlpha),
            0.85f to bg.copy(alpha = midAlpha * 0.25f),
            1.00f to Color.Transparent
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { headerOrigin.offset = it.positionInRoot() }
    ) {
        if (canHardwareBlur && glassBlurEffect != null && backdropLayer != null && backdropOrigin != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(brush = featherMaskBrush, blendMode = BlendMode.DstIn)
                    }
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clipToBounds()
                        .graphicsLayer { renderEffect = glassBlurEffect }
                        .drawBehind {
                            val dx = backdropOrigin.offset.x - headerOrigin.offset.x
                            val dy = backdropOrigin.offset.y - headerOrigin.offset.y
                            translate(left = dx, top = dy) {
                                drawLayer(backdropLayer)
                            }
                        }
                )
            }
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .background(headerTintBrush)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp)
                .padding(bottom = 18.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            RewindTopBar(
                isDemoMode = isDemoMode,
                onSyncClick = onSyncClick,
                modifier = Modifier.widthIn(max = 560.dp)
            )
        }
    }
}

/** Pinned frosted-glass bottom veil whose hardware blur and gradient feather seamlessly above the floating nav bar. */
@Composable
fun FrostedBottomBlurOverlay(
    backdropLayer: GraphicsLayer? = null,
    backdropOrigin: LayerOriginHolder? = null,
    blurEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    val bg = MaterialTheme.colorScheme.background
    val overlayOrigin = remember { LayerOriginHolder() }
    val canHardwareBlur = blurEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropLayer != null && backdropOrigin != null
    val blurPx = with(LocalDensity.current) { 12.dp.toPx() }
    val glassBlurEffect = remember(blurPx, canHardwareBlur) {
        if (canHardwareBlur) BlurEffect(blurPx, blurPx, TileMode.Clamp) else null
    }
    val featherMaskBrush = remember {
        Brush.verticalGradient(
            0.00f to Color.Transparent,
            0.18f to Color(0x66000000),
            0.38f to Color.Black,
            1.00f to Color.Black
        )
    }
    val bottomTintBrush = remember(c.isDark, c.isAmoled, bg, canHardwareBlur) {
        val bottomAlpha = if (canHardwareBlur) 0.72f else 0.94f
        val midAlpha = if (canHardwareBlur) 0.48f else 0.78f
        Brush.verticalGradient(
            0.00f to Color.Transparent,
            0.16f to bg.copy(alpha = midAlpha * 0.25f),
            0.40f to bg.copy(alpha = midAlpha),
            1.00f to bg.copy(alpha = bottomAlpha)
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { overlayOrigin.offset = it.positionInRoot() }
    ) {
        if (canHardwareBlur && glassBlurEffect != null && backdropLayer != null && backdropOrigin != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(brush = featherMaskBrush, blendMode = BlendMode.DstIn)
                    }
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clipToBounds()
                        .graphicsLayer { renderEffect = glassBlurEffect }
                        .drawBehind {
                            val dx = backdropOrigin.offset.x - overlayOrigin.offset.x
                            val dy = backdropOrigin.offset.y - overlayOrigin.offset.y
                            translate(left = dx, top = dy) {
                                drawLayer(backdropLayer)
                            }
                        }
                )
            }
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .background(bottomTintBrush)
        )

        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(106.dp)
        )
    }
}

/** Real-time frosted-glass floating bottom navigation capsule with isolated Android 12+ BlurEffect and gliding lens. */
@Composable
fun FloatingGlassNavCapsule(
    activeTab: NavTab,
    onSelectTab: (NavTab) -> Unit,
    backdropLayer: GraphicsLayer? = null,
    backdropOrigin: LayerOriginHolder? = null,
    blurEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    val tabs = remember { NavTab.entries }
    val activeIdx = tabs.indexOf(activeTab).coerceAtLeast(0)
    val haptics = LocalHapticFeedback.current
    val capsuleOrigin = remember { LayerOriginHolder() }
    val canHardwareBlur = blurEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropLayer != null && backdropOrigin != null
    val blurPx = with(LocalDensity.current) { 6.dp.toPx() }
    val glassBlurEffect = remember(blurPx, canHardwareBlur) {
        if (canHardwareBlur) BlurEffect(blurPx, blurPx, TileMode.Clamp) else null
    }
    val animatedTabIndex = animateFloatAsState(
        targetValue = activeIdx.toFloat(),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "navPillIdx"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 14.dp, start = 16.dp, end = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        val glassFillBrush = remember(c.isDark, c.isAmoled, canHardwareBlur) {
            when {
                c.isAmoled -> Brush.verticalGradient(
                    colors = if (canHardwareBlur) {
                        listOf(Color(0xA6030406), Color(0xC2000000))
                    } else {
                        listOf(Color(0xEB050608), Color(0xF5000000))
                    }
                )
                c.isDark -> Brush.verticalGradient(
                    colors = if (canHardwareBlur) {
                        listOf(Color(0x9E191B20), Color(0xBA121418))
                    } else {
                        listOf(Color(0xEA181A1F), Color(0xF0131519))
                    }
                )
                else -> Brush.verticalGradient(
                    colors = if (canHardwareBlur) {
                        listOf(Color(0xA8FFFFFF), Color(0x8EE6F0FC))
                    } else {
                        listOf(Color(0xF4FFFFFF), Color(0xE8E7F1FD))
                    }
                )
            }
        }
        val glassSheenBrush = remember(c.isDark, c.isAmoled) {
            Brush.linearGradient(
                colors = when {
                    c.isAmoled -> listOf(Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.01f), Color.Transparent)
                    c.isDark -> listOf(Color.White.copy(alpha = 0.09f), Color.White.copy(alpha = 0.02f), Color.Transparent)
                    else -> listOf(Color.White.copy(alpha = 0.65f), Color(0x18BAE6FD), Color.Transparent)
                }
            )
        }
        val glassRimBrush = remember(c.isDark, c.isAmoled, c.accentBlue) {
            Brush.verticalGradient(
                colors = if (c.isDark) {
                    listOf(
                        Color.White.copy(alpha = if (c.isAmoled) 0.20f else 0.24f),
                        Color.White.copy(alpha = 0.06f),
                        Color.White.copy(alpha = 0.14f)
                    )
                } else {
                    listOf(
                        Color.White,
                        c.accentBlue.copy(alpha = 0.15f),
                        c.accentBlue.copy(alpha = 0.24f)
                    )
                }
            )
        }
        val activePillBrush = remember(c.isDark, c.isAmoled) {
            when {
                c.isAmoled -> Brush.verticalGradient(colors = listOf(Color(0x363B82F6), Color(0x1C3B82F6)))
                c.isDark -> Brush.verticalGradient(colors = listOf(Color(0x3A3B82F6), Color(0x203B82F6)))
                else -> Brush.verticalGradient(colors = listOf(Color.White.copy(alpha = 0.96f), Color(0xFFE1EFFE)))
            }
        }
        val activePillBorder = remember(c.isDark, c.accentTeal) {
            if (c.isDark) c.accentBlue.copy(alpha = 0.36f) else c.accentTeal.copy(alpha = 0.24f)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 368.dp)
                .height(66.dp)
                .onGloballyPositioned { capsuleOrigin.offset = it.positionInRoot() }
                .then(
                    if (!c.isDark) {
                        Modifier.shadow(
                            elevation = 10.dp,
                            shape = CircleShape,
                            ambientColor = c.accentTeal.copy(alpha = 0.12f),
                            spotColor = c.accentTeal.copy(alpha = 0.14f)
                        )
                    } else Modifier
                )
                .clip(CircleShape)
                .border(1.dp, glassRimBrush, CircleShape)
        ) {
            // Isolated real-time frosted backdrop blur layer bounded tightly to capsule rect for zero scroll stutter
            if (canHardwareBlur && glassBlurEffect != null && backdropLayer != null && backdropOrigin != null) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clipToBounds()
                        .graphicsLayer { renderEffect = glassBlurEffect }
                        .drawBehind {
                            val dx = backdropOrigin.offset.x - capsuleOrigin.offset.x
                            val dy = backdropOrigin.offset.y - capsuleOrigin.offset.y
                            translate(left = dx, top = dy) {
                                drawLayer(backdropLayer)
                            }
                        }
                )
            }

            // Frosted glass tint & top highlight sheen
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(glassFillBrush)
                    .background(glassSheenBrush)
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(5.dp)
                    .drawBehind {
                        val slotW = size.width / tabs.size.toFloat()
                        val glideX = slotW * animatedTabIndex.value
                        val radius = size.height * 0.5f
                        val corner = androidx.compose.ui.geometry.CornerRadius(radius, radius)
                        val tl = Offset(glideX, 0f)
                        val sz = androidx.compose.ui.geometry.Size(slotW, size.height)
                        drawRoundRect(
                            brush = activePillBrush,
                            topLeft = tl,
                            size = sz,
                            cornerRadius = corner
                        )
                        drawRoundRect(
                            color = activePillBorder,
                            topLeft = tl,
                            size = sz,
                            cornerRadius = corner,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.75.dp.toPx())
                        )
                    }
            ) {
                tabs.forEach { tab ->
                    val selected = tab == activeTab
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val itemScaleState = animateFloatAsState(
                        targetValue = when {
                            pressed -> 0.89f
                            selected -> 1.07f
                            else -> 0.96f
                        },
                        animationSpec = spring(dampingRatio = 0.56f, stiffness = 480f),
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
                                interactionSource = interaction,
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
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .graphicsLayer {
                                    val s = itemScaleState.value
                                    scaleX = s
                                    scaleY = s
                                }
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = tab.label,
                                tint = itemTint,
                                modifier = Modifier.size(22.dp)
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
        val imageBitmap = remember(iconBitmap) { iconBitmap.asImageBitmap() }
        Image(
            bitmap = imageBitmap,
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

/** Clean contextual Roast Banner showing only target app name and roast quote. */
@Composable
fun RoastBannerCard(
    roast: RoastAlert,
    modifier: Modifier = Modifier
) {
    val c = RewindTheme.colors
    val shape = RoundedCornerShape(22.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.wastedBg)
            .border(0.85.dp, c.wasted.copy(alpha = 0.24f), shape)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(c.wasted.copy(alpha = 0.12f))
                .border(0.75.dp, c.wasted.copy(alpha = 0.22f), CircleShape)
                .padding(horizontal = 9.dp, vertical = 3.dp)
        ) {
            Text(
                text = roast.appName.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.9.sp
                ),
                color = c.wasted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(8.dp))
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
                    lineHeight = 20.sp
                ),
                color = c.textPrimary
            )
        }
    }
}

/** One UI Pill Filter Chip with >= 48.dp touch target and spring selection pop. */
@Composable
fun OneUiFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val c = RewindTheme.colors
    val textColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else c.textSecondary,
        animationSpec = tween(180),
        label = "chipTextColor"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) c.accentTeal else c.surfaceMuted,
        animationSpec = tween(180),
        label = "chipBgColor"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) c.accentBlue.copy(alpha = 0.45f) else c.border,
        animationSpec = tween(180),
        label = "chipBorderColor"
    )
    val selectScale = animateFloatAsState(
        targetValue = if (selected) 1.03f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 460f),
        label = "chipSelectScale"
    )
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                val s = selectScale.value
                scaleX = s
                scaleY = s
            }
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
            .clip(CircleShape)
            .background(bgColor)
            .then(
                if (selected) Modifier.background(Brush.linearGradient(listOf(c.accentTeal, c.accentBlue)))
                else Modifier
            )
            .border(1.dp, borderColor, CircleShape)
            .bouncyClickable(pressedScale = 0.92f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
            color = textColor,
            maxLines = 1
        )
    }
}
