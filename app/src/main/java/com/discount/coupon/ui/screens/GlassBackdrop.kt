package com.discount.coupon.ui.screens

import androidx.compose.animation.core.LinearEasing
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
                listOf(Color(0xFFE8F5FF), Color(0xFFF2EDFF), Color(0xFFE7F8F2), Color(0xFFF8FBFF)),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
        )
        val x = size.width * progress.value
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.82f), Color(0xFF8FCFFF).copy(alpha = 0.28f), Color.Transparent),
                center = Offset(x, size.height * 0.18f),
                radius = size.width * 0.72f,
            ),
            radius = size.width * 0.72f,
            center = Offset(x, size.height * 0.18f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFFB7A8FF).copy(alpha = 0.26f), Color.Transparent),
                center = Offset(size.width * (1.15f - progress.value * 0.35f), size.height * 0.82f),
                radius = size.width * 0.58f,
            ),
            radius = size.width * 0.58f,
            center = Offset(size.width * (1.15f - progress.value * 0.35f), size.height * 0.82f),
        )
        drawRect(
            Brush.linearGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = 0.18f), Color.Transparent),
                start = Offset(x - size.width * 0.32f, 0f),
                end = Offset(x + size.width * 0.32f, size.height),
            ),
        )
        drawLine(
            color = Color.White.copy(alpha = 0.20f),
            start = Offset(x - size.width * 0.22f, 0f),
            end = Offset(x + size.width * 0.12f, size.height),
            strokeWidth = 1.2f,
        )
    }
}
