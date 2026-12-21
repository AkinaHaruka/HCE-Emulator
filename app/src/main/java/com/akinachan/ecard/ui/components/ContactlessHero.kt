package com.akinachan.ecard.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.akinachan.ecard.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos

@Composable
fun ContactlessStatusHero(success: Boolean, tapEventKey: Long) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AnimatedContent(
            targetState = success,
            transitionSpec = {
                (fadeIn(tween(220)) + scaleIn(
                    spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
                    initialScale = 0.85f
                )).togetherWith(fadeOut(tween(150)) + scaleOut(targetScale = 0.9f))
            },
            label = "contactlessHero"
        ) { isSuccess ->
            if (isSuccess) {
                TapSuccessBadge(triggerKey = tapEventKey)
            } else {
                WaitingTapBadge()
            }
        }

        AnimatedContent(
            targetState = success,
            transitionSpec = { fadeIn(tween(220)).togetherWith(fadeOut(tween(150))) },
            label = "contactlessCaption"
        ) { isSuccess ->
            Text(
                text = stringResource(if (isSuccess) R.string.home_status_success else R.string.home_status_waiting),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isSuccess) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isSuccess) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WaitingTapBadge() {
    val primaryColor = MaterialTheme.colorScheme.primary
    val discColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
    val infinite = rememberInfiniteTransition(label = "tapPulse")
    val haloScale by infinite.animateFloat(
        initialValue = 0.69f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1500
                0.69f at 0 using CubicBezierEasing(0.18f, 0f, 0.37f, 0.81f)
                0.94f at 550 using CubicBezierEasing(0.17f, 0.55f, 0.93f, 1f)
                1.0f at 1500
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "haloScale"
    )
    val haloAlpha by infinite.animateFloat(
        initialValue = 0.22f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1500
                0.22f at 0
                0.20f at 533 using CubicBezierEasing(0.17f, 0.17f, 0.83f, 0.83f)
                0f at 1383
                0f at 1500
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "haloAlpha"
    )
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    Box(modifier = Modifier.size(128.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = primaryColor.copy(alpha = haloAlpha),
                radius = (size.minDimension / 2f) * haloScale,
                center = Offset(size.width / 2f, size.height / 2f)
            )
        }

        Box(
            modifier = Modifier
                .size(88.dp)
                .background(discColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = Stroke(width = 3.8.dp.toPx(), cap = StrokeCap.Round)
                val originX = size.width / 2f - 24.5.dp.toPx()
                val centerY = size.height / 2f
                val radii = listOf(15.dp, 22.dp, 29.dp, 36.dp)
                radii.forEachIndexed { index, radiusDp ->
                    val r = radiusDp.toPx()
                    val phase = ((wavePhase - index * 0.16f) + 1f) % 1f
                    val pulse = 0.5f + 0.5f * cos(2.0 * PI * phase).toFloat()
                    val alpha = 0.38f + 0.62f * pulse
                    drawArc(
                        color = primaryColor.copy(alpha = alpha),
                        startAngle = -30f,
                        sweepAngle = 60f,
                        useCenter = false,
                        topLeft = Offset(originX - r, centerY - r),
                        size = Size(r * 2f, r * 2f),
                        style = stroke
                    )
                }
            }
        }
    }
}

@Composable
private fun TapSuccessBadge(triggerKey: Long) {
    val circleBlue = Color(0xFF4285F4)
    val badgeScale = remember(triggerKey) { Animatable(0.26f) }
    val badgeAlpha = remember(triggerKey) { Animatable(0f) }
    val haloProgress = remember(triggerKey) { Animatable(0f) }
    val trimStart = remember(triggerKey) { Animatable(0.36f) }
    val trimEnd = remember(triggerKey) { Animatable(0.36f) }
    val checkRotation = remember(triggerKey) { Animatable(35f) }
    val checkAlpha = remember(triggerKey) { Animatable(0f) }

    val fullPath = remember { Path() }
    val segmentPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }

    LaunchedEffect(triggerKey) {
        launch {
            badgeAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 60, easing = LinearEasing)
            )
        }
        launch {
            badgeScale.animateTo(
                targetValue = 1f,
                animationSpec = keyframes {
                    durationMillis = 280
                    0.26f at 0 using FastOutSlowInEasing
                    1.04f at 140 using FastOutSlowInEasing
                    1.00f at 280
                }
            )
        }
        launch {
            haloProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 620, easing = CubicBezierEasing(0.18f, 0f, 0.37f, 0.81f))
            )
        }
        launch {
            checkAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 60, easing = LinearEasing)
            )
        }
        launch {
            checkRotation.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
            )
        }
        launch {
            trimStart.animateTo(
                targetValue = 0.859f,
                animationSpec = tween(
                    durationMillis = 420,
                    easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
                )
            )
        }
        launch {
            delay(20L)
            trimEnd.animateTo(
                targetValue = 1.0f,
                animationSpec = tween(
                    durationMillis = 460,
                    easing = CubicBezierEasing(0.05f, 0f, 0.1f, 1f)
                )
            )
        }
    }

    Box(modifier = Modifier.size(128.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = (44.dp + 20.dp * haloProgress.value).toPx()
            drawCircle(
                color = circleBlue.copy(alpha = (1f - haloProgress.value) * 0.25f),
                radius = radius,
                center = Offset(size.width / 2f, size.height / 2f)
            )
        }

        Box(
            modifier = Modifier
                .size(88.dp)
                .graphicsLayer {
                    scaleX = badgeScale.value
                    scaleY = badgeScale.value
                    alpha = badgeAlpha.value
                }
                .background(circleBlue, CircleShape)
        )

        Canvas(
            modifier = Modifier
                .size(88.dp)
                .graphicsLayer {
                    scaleX = badgeScale.value
                    scaleY = badgeScale.value
                    rotationZ = checkRotation.value
                    alpha = checkAlpha.value
                }
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val s = (size.minDimension / 2f) / 140f

            // Continuous spiral-circle-into-checkmark path normalized from Google Wallet tap_success_P2P.
            val vx = floatArrayOf(116.731f, 0.333f, -116.304f, -7.924f, 91.601f, -0.275f, -50.145f, -17.751f, 61.661f)
            val vy = floatArrayOf(3.018f, -114.453f, 2.305f, 110.589f, 11.064f, -81.494f, 9.106f, 42.156f, -37.238f)
            val ix = floatArrayOf(0f, 64.212f, 0f, -59.104f, 0f, 51.119f, -34.871f, 0f, 0f)
            val iy = floatArrayOf(0f, -0.391f, -63.552f, 0f, 54.966f, 0f, -36.665f, 0f, 0f)
            val ox = floatArrayOf(-0.14f, -64.424f, 0f, 54.966f, 0f, -47.54f, 10.145f, 0f, 0f)
            val oy = floatArrayOf(-64.908f, -0.164f, 59.104f, 0f, -51.119f, 0f, 10.667f, 0f, 0f)

            fullPath.reset()
            fullPath.moveTo(cx + vx[0] * s, cy + vy[0] * s)
            for (k in 0 until vx.lastIndex) {
                fullPath.cubicTo(
                    cx + (vx[k] + ox[k]) * s,
                    cy + (vy[k] + oy[k]) * s,
                    cx + (vx[k + 1] + ix[k + 1]) * s,
                    cy + (vy[k + 1] + iy[k + 1]) * s,
                    cx + vx[k + 1] * s,
                    cy + vy[k + 1] * s
                )
            }

            pathMeasure.setPath(fullPath, false)
            val len = pathMeasure.length
            val startD = (trimStart.value.coerceIn(0f, 1f)) * len
            val stopD = (trimEnd.value.coerceIn(0f, 1f)) * len
            if (stopD > startD) {
                segmentPath.reset()
                pathMeasure.getSegment(startD, stopD, segmentPath, true)
                drawPath(
                    path = segmentPath,
                    color = Color.White,
                    style = Stroke(
                        width = 5.4.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }
    }
}
