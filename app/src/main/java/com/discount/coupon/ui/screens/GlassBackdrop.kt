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
 * Shared light-mode ambient canvas. It creates a quiet, layered background;
 * foreground glass surfaces add their own rim and moving specular highlight.
 */
internal fun Modifier.liquidGlassBackdrop(): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "liquid-glass-backdrop")
    val progress by transition.animateFloat(
        initialValue = -0.22f,
        targetValue = 1.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 19000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ambient-light-position",
    )

    drawBehind {
        drawRect(
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFFEAF5FF),
                    Color(0xFFF0EDFF),
                    Color(0xFFE8F7F2),
                    Color(0xFFF8FBFF),
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            )
        )

        val x = size.width * progress
        val topCenter = Offset(x, size.height * 0.12f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.96f),
                    Color(0xFF73C4F4).copy(alpha = 0.34f),
                    Color.Transparent,
                ),
                center = topCenter,
                radius = size.width * 0.78f,
            ),
            radius = size.width * 0.78f,
            center = topCenter,
        )

        val lowerCenter = Offset(
            size.width * (1.08f - progress * 0.28f),
            size.height * 0.84f,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFB7A5FF).copy(alpha = 0.30f),
                    Color(0xFF9ADBCB).copy(alpha = 0.12f),
                    Color.Transparent,
                ),
                center = lowerCenter,
                radius = size.width * 0.66f,
            ),
            radius = size.width * 0.66f,
            center = lowerCenter,
        )

        drawRect(
            Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.20f),
                    Color.Transparent,
                ),
                start = Offset(x - size.width * 0.30f, 0f),
                end = Offset(x + size.width * 0.30f, size.height),
            )
        )
    }
}

/**
 * Lightweight liquid-glass treatment for cards and panels.
 * The translucent base, soft accent bloom and thin specular rim are drawn
 * inside the component, rather than pretending a surface blur is a backdrop blur.
 */
@Composable
internal fun rememberGlassLight(accent: Color): Modifier {
    val transition = rememberInfiniteTransition(label = "shared-glass-light")
    val phase by transition.animateFloat(
        initialValue = -0.42f,
        targetValue = 1.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shared-glass-phase",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.76f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "shared-glass-pulse",
    )

    return Modifier.drawBehind {
        val radius = CornerRadius(22.dp.toPx())
        val x = size.width * phase

        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.13f),
                    Color.White.copy(alpha = 0.045f),
                    accent.copy(alpha = 0.035f),
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
            cornerRadius = radius,
        )

        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = 0.22f * pulse),
                    accent.copy(alpha = 0.075f * pulse),
                    Color.Transparent,
                ),
                center = Offset(x, size.height * 0.16f),
                radius = size.maxDimension * 0.92f,
            ),
            cornerRadius = radius,
        )

        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.22f * pulse),
                    accent.copy(alpha = 0.10f * pulse),
                    Color.Transparent,
                ),
                start = Offset(x - size.width * 0.34f, 0f),
                end = Offset(x + size.width * 0.34f, size.height),
            ),
            cornerRadius = radius,
        )

        drawRoundRect(
            color = Color.White.copy(alpha = 0.48f),
            cornerRadius = radius,
            style = Stroke(width = 1.dp.toPx()),
        )

        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.64f * pulse),
                    accent.copy(alpha = 0.22f * pulse),
                    Color.Transparent,
                )
            ),
            start = Offset(0f, 1.5.dp.toPx()),
            end = Offset(size.width, 1.5.dp.toPx()),
            strokeWidth = 1.5.dp.toPx(),
        )
    }
}
