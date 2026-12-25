package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.WrappedState
import com.example.ui.theme.WrappedSpotifyGreen

@Composable
fun WrappedStoryPlayer(
    wrappedState: WrappedState,
    onClose: () -> Unit,
    onShare: () -> Unit
) {
    BackHandler { onClose() }

    val slides = wrappedState.slides
    if (slides.isEmpty()) return

    var currentIndex by remember(wrappedState.isAnnual, wrappedState.periodTitle) { mutableIntStateOf(0) }
    var isPaused by remember { mutableStateOf(false) }
    var isHolding by remember { mutableStateOf(false) }
    val slide = slides[currentIndex.coerceIn(0, slides.lastIndex)]
    val progress = remember { Animatable(0f) }

    val contentScale by animateFloatAsState(
        targetValue = if (isHolding) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.72f),
        label = "storyHoldScale"
    )

    LaunchedEffect(currentIndex, isPaused, isHolding) {
        if (isPaused || isHolding) return@LaunchedEffect
        val startVal = progress.value.coerceIn(0f, 0.99f)
        val remainingMs = ((1f - startVal) * 6000f).toInt().coerceAtLeast(100)
        progress.animateTo(1f, tween(remainingMs, easing = LinearEasing))
        if (currentIndex < slides.lastIndex) {
            progress.snapTo(0f)
            currentIndex++
        } else {
            isPaused = true
        }
    }

    var dragAccum by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(slide.gradientStartHex),
                        Color(slide.gradientMidHex),
                        Color(slide.gradientEndHex)
                    )
                )
            )
            .pointerInput(currentIndex, slides.size) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAccum = 0f },
                    onDragEnd = {
                        if (dragAccum < -90f && currentIndex < slides.lastIndex) {
                            currentIndex++
                        } else if (dragAccum > 90f && currentIndex > 0) {
                            currentIndex--
                        }
                        dragAccum = 0f
                    },
                    onHorizontalDrag = { _, delta -> dragAccum += delta }
                )
            }
            .pointerInput(currentIndex, slides.size) {
                detectTapGestures(
                    onPress = {
                        isHolding = true
                        tryAwaitRelease()
                        isHolding = false
                    },
                    onTap = { offset ->
                        if (offset.x < size.width * 0.32f) {
                            if (currentIndex > 0) currentIndex--
                        } else {
                            if (currentIndex < slides.lastIndex) currentIndex++
                            else onClose()
                        }
                    }
                )
            }
    ) {
        LaunchedEffect(currentIndex) {
            progress.snapTo(0f)
        }

        // Bold Spotify-style geometric background art
        Canvas(modifier = Modifier.fillMaxSize()) {
            val accent = Color(slide.accentHex)
            drawCircle(
                color = accent.copy(alpha = 0.22f),
                radius = size.width * 0.44f,
                center = Offset(size.width * 0.85f, size.height * 0.20f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.14f),
                radius = size.width * 0.40f,
                center = Offset(size.width * 0.15f, size.height * 0.82f),
                style = Stroke(width = 24.dp.toPx())
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top segmented progress + header
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    slides.forEachIndexed { idx, _ ->
                        val frac = when {
                            idx < currentIndex -> 1f
                            idx == currentIndex -> progress.value
                            else -> 0f
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.28f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(WrappedSpotifyGreen),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("R", color = Color(0xFF09140D), fontWeight = FontWeight.Black, fontSize = 15.sp)
                        }
                        Column {
                            val headerLabel = wrappedState.periodTitle.takeIf { it.isNotBlank() }
                                ?: if (wrappedState.isAnnual) "Annual" else "Monthly"
                            Text(
                                text = "REWIND · $headerLabel Wrapped",
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                                color = Color.White
                            )
                            Text(
                                text = "${currentIndex + 1} of ${slides.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = { isPaused = !isPaused },
                            modifier = Modifier.testTag("wrapped_pause_button")
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = stringResource(if (isPaused) R.string.cd_resume else R.string.cd_pause),
                                tint = Color.White
                            )
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("wrapped_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_close),
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            // Center Slide Content
            AnimatedContent(
                targetState = currentIndex to slide,
                transitionSpec = {
                    (fadeIn(tween(260)) + slideInHorizontally { it / 6 }) togetherWith fadeOut(tween(160))
                },
                modifier = Modifier.graphicsLayer {
                    scaleX = contentScale
                    scaleY = contentScale
                },
                label = "storySlide"
            ) { (_, sl) ->
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.28f))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = sl.kicker.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.sp
                            ),
                            color = Color(sl.accentHex)
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = sl.headline,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 42.sp,
                            lineHeight = 44.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-1.4).sp
                        ),
                        color = Color.White
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = sl.copy,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 16.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = Color.White.copy(alpha = 0.92f)
                    )
                }
            }

            // Footer Share Card button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        isPaused = true
                        onShare()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                    modifier = Modifier.testTag("wrapped_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        tint = Color(0xFF121212),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text("Share Card", color = Color(0xFF121212), style = MaterialTheme.typography.labelLarge)
                }

                Text(
                    text = if (currentIndex < slides.lastIndex) "Tap right →" else "Tap to close",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White.copy(alpha = 0.80f)
                )
            }
        }
    }
}
