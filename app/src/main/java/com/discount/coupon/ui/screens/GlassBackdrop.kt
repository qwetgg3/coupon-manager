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
import androidx.compose.ui.graphics.drawscope.DrawScope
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
                color = Color(0xFF7197C2).copy(alpha = 0.055f),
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
                    Color.White.copy(alpha = 0.25f),
                    Color.Transparent,
                ),
                start = Offset(beamX - size.width * 0.24f, 0f),
                end = Offset(beamX + size.width * 0.24f, size.height),
            )
        )
        drawRainDroplets(progress)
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


/** Stronger crossed light field reserved for the savings ledger. */
internal fun Modifier.savingsGlassBackdrop(): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "savings-cross-light")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "savings-light-phase",
    )
    drawBehind {
        drawRect(
            Brush.linearGradient(
                colors = listOf(Color(0xFFEAF5FF), Color(0xFFF0ECFF), Color(0xFFE6F7F1), Color(0xFFFFF4EA)),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            )
        )
        val radius = size.width * 0.82f
        val blueCenter = Offset(size.width * (0.08f + phase * 0.76f), size.height * 0.12f)
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFF65BFFF).copy(alpha = 0.48f), Color(0xFF65BFFF).copy(alpha = 0.13f), Color.Transparent),
                center = blueCenter,
                radius = radius,
            ),
            radius = radius,
            center = blueCenter,
        )
        val violetCenter = Offset(size.width * (0.94f - phase * 0.70f), size.height * 0.48f)
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFF9A78F4).copy(alpha = 0.35f), Color(0xFF9A78F4).copy(alpha = 0.10f), Color.Transparent),
                center = violetCenter,
                radius = size.width * 0.72f,
            ),
            radius = size.width * 0.72f,
            center = violetCenter,
        )
        val mintCenter = Offset(size.width * (0.16f + phase * 0.55f), size.height * 0.91f)
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFF50D5B0).copy(alpha = 0.30f), Color.Transparent),
                center = mintCenter,
                radius = size.width * 0.66f,
            ),
            radius = size.width * 0.66f,
            center = mintCenter,
        )
        val beam = size.width * (0.12f + phase * 0.78f)
        drawRect(
            Brush.linearGradient(
                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.42f), Color(0xFF8ABEFF).copy(alpha = 0.12f), Color.Transparent),
                start = Offset(beam - size.width * 0.30f, 0f),
                end = Offset(beam + size.width * 0.16f, size.height),
            )
        )
        drawRect(
            Brush.linearGradient(
                colors = listOf(Color.Transparent, Color(0xFFB69AFF).copy(alpha = 0.13f), Color.White.copy(alpha = 0.24f), Color.Transparent),
                start = Offset(size.width * (0.92f - phase * 0.35f), 0f),
                end = Offset(size.width * (0.52f - phase * 0.35f), size.height),
            )
        )
        drawRainDroplets(phase)
    }
}


/**
 * Subtle animated water beads and rain trails on the glass plane.
 * Positions drift slowly with the ambient light phase; highlights remain
 * small enough to keep text and controls readable.
 */
private fun DrawScope.drawRainDroplets(phase: Float) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    for (i in 0 until 56) {
        val seed = i.toFloat()
        val baseX = ((seed * 0.6180339f + 0.11f) % 1f) * w
        val baseY = ((seed * 0.371f + 0.07f) % 1f) * h
        val drift = (phase * (0.075f + (i % 4) * 0.012f) * h)
        val y = (baseY + drift + h) % h
        val radius = (1.65f + (i % 5) * 0.78f).dp.toPx()
        val alpha = 0.14f + (i % 5) * 0.028f
        val center = Offset(baseX, y)

        drawCircle(
            color = Color(0xFF79B9E8).copy(alpha = alpha),
            radius = radius,
            center = center,
        )
        drawCircle(
            color = Color.White.copy(alpha = alpha + 0.22f),
            radius = radius * 0.58f,
            center = Offset(baseX - radius * 0.28f, y - radius * 0.30f),
        )
        drawLine(
            color = Color.White.copy(alpha = alpha * 0.72f),
            start = Offset(baseX - radius * 0.35f, y - radius * 0.72f),
            end = Offset(baseX + radius * 0.24f, y - radius * 0.24f),
            strokeWidth = (0.55f).dp.toPx(),
        )

        if (i % 2 == 0) {
            val trail = (7f + (i % 4) * 2.5f).dp.toPx()
            drawLine(
                color = Color(0xFF8BC7EE).copy(alpha = alpha * 0.48f),
                start = Offset(baseX + radius * 1.5f, y + radius),
                end = Offset(baseX + radius * 1.5f + trail * 0.34f, y + radius + trail),
                strokeWidth = 0.8.dp.toPx(),
            )
        }
    }
}
