package com.discount.coupon.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * One animated ambient canvas per screen. Individual cards remain lightweight;
 * the page-level light field supplies motion while surfaces provide static glass optics.
 */
internal fun Modifier.liquidGlassBackdrop(): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "liquid-glass-backdrop")
    val progress by transition.animateFloat(
        initialValue = -0.18f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 24000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ambient-light-position",
    )

    drawBehind {
        drawRect(
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFFEAF5FF),
                    Color(0xFFF1EEFF),
                    Color(0xFFE9F7F2),
                    Color(0xFFF7FAFF),
                ),
                start = Offset.Zero,
                end = Offset(size.width * 0.82f, size.height),
            )
        )

        val orbRadius = size.width * 0.76f
        val firstCenter = Offset(size.width * progress, size.height * 0.10f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.98f),
                    Color(0xFF75C8F4).copy(alpha = 0.30f),
                    Color.Transparent,
                ),
                center = firstCenter,
                radius = orbRadius,
            ),
            radius = orbRadius,
            center = firstCenter,
        )

        val secondCenter = Offset(size.width * (1.08f - progress * 0.58f), size.height * 0.56f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFB5A5FF).copy(alpha = 0.25f),
                    Color(0xFFB5A5FF).copy(alpha = 0.08f),
                    Color.Transparent,
                ),
                center = secondCenter,
                radius = size.width * 0.70f,
            ),
            radius = size.width * 0.70f,
            center = secondCenter,
        )

        val thirdCenter = Offset(size.width * (0.16f + progress * 0.42f), size.height * 0.92f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF8EDCCB).copy(alpha = 0.22f),
                    Color.Transparent,
                ),
                center = thirdCenter,
                radius = size.width * 0.60f,
            ),
            radius = size.width * 0.60f,
            center = thirdCenter,
        )

        // A very restrained surface grid gives the background depth without visual noise.
        val gridStep = 30.dp.toPx()
        var y = gridStep
        while (y < size.height) {
            drawLine(
                color = Color(0xFF7197C2).copy(alpha = 0.035f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 0.6.dp.toPx(),
            )
            y += gridStep
        }

        val beamX = size.width * progress
        drawRect(
            Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.17f),
                    Color.Transparent,
                ),
                start = Offset(beamX - size.width * 0.24f, 0f),
                end = Offset(beamX + size.width * 0.24f, size.height),
            )
        )
    }
}

/**
 * Lightweight glass optics for a card. Motion is owned by the page backdrop,
 * avoiding a separate infinite animation for every item in a scrolling list.
 */
@Composable
internal fun rememberGlassLight(accent: Color): Modifier {
    return Modifier.drawBehind {
        val radius = CornerRadius(22.dp.toPx())

        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.20f),
                    Color.White.copy(alpha = 0.075f),
                    accent.copy(alpha = 0.045f),
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
            cornerRadius = radius,
        )

        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = 0.16f),
                    accent.copy(alpha = 0.045f),
                    Color.Transparent,
                ),
                center = Offset(size.width * 0.82f, size.height * 0.12f),
                radius = size.maxDimension * 0.88f,
            ),
            cornerRadius = radius,
        )

        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.20f),
                    accent.copy(alpha = 0.075f),
                    Color.Transparent,
                ),
                start = Offset(size.width * 0.12f, 0f),
                end = Offset(size.width * 0.88f, size.height),
            ),
            cornerRadius = radius,
        )

        drawRoundRect(
            color = Color.White.copy(alpha = 0.62f),
            cornerRadius = radius,
            style = Stroke(width = 1.dp.toPx()),
        )

        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.76f),
                    accent.copy(alpha = 0.20f),
                    Color.Transparent,
                )
            ),
            start = Offset(0f, 1.5.dp.toPx()),
            end = Offset(size.width, 1.5.dp.toPx()),
            strokeWidth = 1.4.dp.toPx(),
        )
        drawLine(
            color = accent.copy(alpha = 0.075f),
            start = Offset(18.dp.toPx(), size.height - 1.dp.toPx()),
            end = Offset(size.width - 18.dp.toPx(), size.height - 1.dp.toPx()),
            strokeWidth = 1.dp.toPx(),
        )
    }
}
