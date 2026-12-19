package com.discount.coupon.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * Shared bright Liquid Glass backdrop. The moving ambient highlights make
 * translucent surfaces read as glass rather than flat white cards.
 */
internal fun Modifier.liquidGlassBackdrop(): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "liquid-glass-backdrop")
    val progress = transition.animateFloat(
        initialValue = -0.25f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 15000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ambient-light-position",
    )
    drawBehind {
        drawRect(
            Brush.linearGradient(
                listOf(Color(0xFFDDF0FF), Color(0xFFE9E1FF), Color(0xFFDDF5EA), Color(0xFFF7FBFF)),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
        )
        val x = size.width * progress.value
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.92f), Color(0xFF65B9F2).copy(alpha = 0.42f), Color.Transparent),
                center = Offset(x, size.height * 0.18f),
                radius = size.width * 0.72f,
            ),
            radius = size.width * 0.72f,
            center = Offset(x, size.height * 0.18f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFF9B83F5).copy(alpha = 0.38f), Color.Transparent),
                center = Offset(size.width * (1.15f - progress.value * 0.35f), size.height * 0.82f),
                radius = size.width * 0.58f,
            ),
            radius = size.width * 0.58f,
            center = Offset(size.width * (1.15f - progress.value * 0.35f), size.height * 0.82f),
        )
        drawRect(
            Brush.linearGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = 0.28f), Color.Transparent),
                start = Offset(x - size.width * 0.32f, 0f),
                end = Offset(x + size.width * 0.32f, size.height),
            ),
        )
        drawLine(
            color = Color(0xFF8BCBFF).copy(alpha = 0.34f),
            start = Offset(x - size.width * 0.22f, 0f),
            end = Offset(x + size.width * 0.12f, size.height),
            strokeWidth = 1.2f,
        )
    }
}


@Composable
internal fun rememberGlassLight(accent: Color): Modifier {
    val transition = rememberInfiniteTransition(label = "shared-glass-light")
    val phase by transition.animateFloat(
        initialValue = -0.45f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shared-glass-phase",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.70f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "shared-glass-pulse",
    )
    return Modifier.drawBehind {
        val x = size.width * phase
        val center = Offset(x, size.height * 0.18f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.30f * pulse), accent.copy(alpha = 0.10f * pulse), Color.Transparent),
                center = center,
                radius = size.maxDimension * 0.90f,
            ),
            radius = size.maxDimension * 0.90f,
            center = center,
        )
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(Color.Transparent, accent.copy(alpha = 0.20f * pulse), Color.White.copy(alpha = 0.34f * pulse), accent.copy(alpha = 0.16f * pulse), Color.Transparent),
                start = Offset(x - size.width * 0.34f, 0f),
                end = Offset(x + size.width * 0.34f, size.height),
            ),
            start = Offset(x - size.width * 0.30f, 0f),
            end = Offset(x + size.width * 0.30f, size.height),
            strokeWidth = size.width * 0.30f,
        )
        drawLine(
            color = Color.White.copy(alpha = 0.34f * pulse),
            start = Offset(0f, 1.5.dp.toPx()),
            end = Offset(size.width, 1.5.dp.toPx()),
            strokeWidth = 2.dp.toPx(),
        )
    }
}
