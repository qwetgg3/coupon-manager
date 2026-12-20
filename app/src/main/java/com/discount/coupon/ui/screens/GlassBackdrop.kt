package com.discount.coupon.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Shared liquid-glass environment. One canvas animation per screen keeps the
 * atmosphere rich while avoiding an animation instance for every lazy-list card.
 */
internal fun Modifier.liquidGlassBackdrop(): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "liquid-glass-environment")
    val sweep by transition.animateFloat(
        initialValue = -0.24f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(19000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "prism-sweep",
    )
    val counterSweep by transition.animateFloat(
        initialValue = 1.12f,
        targetValue = -0.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(26000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "counter-prism-sweep",
    )
    val shimmer by transition.animateFloat(
        initialValue = 0.12f,
        targetValue = 0.34f,
        animationSpec = infiniteRepeatable(
            animation = tween(5200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glass-shimmer",
    )

    drawBehind {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@drawBehind

        drawRect(
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFFE5F3FF),
                    Color(0xFFF0EDFF),
                    Color(0xFFE7F8F4),
                    Color(0xFFF9F7FF),
                    Color(0xFFE7F2FF),
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            )
        )

        // Large overlapping light volumes create depth behind the glass panels.
        val blueCenter = Offset(w * sweep, h * 0.10f)
        val blueRadius = w * 0.92f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF62BFFF).copy(alpha = 0.52f),
                    Color(0xFF75C9F5).copy(alpha = 0.22f),
                    Color.Transparent,
                ),
                center = blueCenter,
                radius = blueRadius,
            ),
            radius = blueRadius,
            center = blueCenter,
        )

        val violetCenter = Offset(w * counterSweep, h * 0.48f)
        val violetRadius = w * 0.86f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF9B7BEE).copy(alpha = 0.36f),
                    Color(0xFFB5A1F4).copy(alpha = 0.15f),
                    Color.Transparent,
                ),
                center = violetCenter,
                radius = violetRadius,
            ),
            radius = violetRadius,
            center = violetCenter,
        )

        val mintCenter = Offset(w * (0.12f + sweep * 0.54f), h * 0.94f)
        val mintRadius = w * 0.78f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF65D9C2).copy(alpha = 0.30f),
                    Color(0xFF8BE5D2).copy(alpha = 0.11f),
                    Color.Transparent,
                ),
                center = mintCenter,
                radius = mintRadius,
            ),
            radius = mintRadius,
            center = mintCenter,
        )

        // Crossing refracted light ribbons; each ribbon travels at a different speed.
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = shimmer),
                    Color(0xFF83C9FF).copy(alpha = 0.20f),
                    Color.Transparent,
                ),
                start = Offset(w * sweep - w * 0.30f, 0f),
                end = Offset(w * sweep + w * 0.24f, h),
            )
        )
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color(0xFFB39AFF).copy(alpha = 0.20f),
                    Color.White.copy(alpha = 0.26f),
                    Color.Transparent,
                ),
                start = Offset(w * counterSweep + w * 0.18f, 0f),
                end = Offset(w * counterSweep - w * 0.22f, h),
            )
        )

        // Fine horizontal reflections hint at a wet, reflective glass plane.
        for (i in 1..5) {
            val y = h * (0.18f + i * 0.145f)
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.16f - i * 0.012f),
                        Color(0xFF8BBBEA).copy(alpha = 0.07f),
                        Color.Transparent,
                    )
                ),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = (0.7f + i * 0.12f).dp.toPx(),
            )
        }

        drawRainDroplets(sweep, shimmer)
    }
}

/**
 * Draws the animated droplets after card content so the glass refraction remains
 * visible across labels and amounts instead of disappearing underneath them.
 */
@Composable
internal fun rememberRainGlassOverlay(): Modifier {
    val transition = rememberInfiniteTransition(label = "glass-rain-overlay")
    val phase by transition.animateFloat(
        initialValue = -0.12f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(9200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glass-rain-phase",
    )
    val shimmer by transition.animateFloat(
        initialValue = 0.12f,
        targetValue = 0.34f,
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glass-rain-shimmer",
    )
    return Modifier.drawWithContent {
        drawContent()
        drawRainDroplets(phase, shimmer)
    }
}

/**
 * A layered crystal-glass treatment shared by headers, cards and summary panels.
 * The bright upper rim, tinted side refraction and lower inner reflection make
 * the surface read as thick glass rather than a flat translucent white fill.
 */
@Composable
internal fun rememberGlassLight(accent: Color): Modifier {
    val transition = rememberInfiniteTransition(label = "glass-surface-reflection")
    val reflection by transition.animateFloat(
        initialValue = -0.38f,
        targetValue = 1.38f,
        animationSpec = infiniteRepeatable(
            animation = tween(7200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glass-reflection-position",
    )
    val glow by transition.animateFloat(
        initialValue = 0.10f,
        targetValue = 0.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glass-reflection-glow",
    )
    return Modifier.drawBehind {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@drawBehind
        val radius = CornerRadius(22.dp.toPx())

        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.42f),
                    Color(0xFFEAF5FF).copy(alpha = 0.19f),
                    Color.White.copy(alpha = 0.10f),
                    accent.copy(alpha = 0.075f),
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
            cornerRadius = radius,
        )

        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.38f),
                    accent.copy(alpha = 0.14f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.12f, h * 0.02f),
                radius = size.maxDimension * 0.92f,
            ),
            cornerRadius = radius,
        )

        // Side caustics and a soft diagonal reflection.
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFF77C7FF).copy(alpha = 0.12f),
                    Color.Transparent,
                    Color(0xFFB99BFF).copy(alpha = 0.12f),
                ),
                start = Offset(0f, h * 0.15f),
                end = Offset(w, h * 0.88f),
            ),
            cornerRadius = radius,
        )
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.19f),
                    Color.Transparent,
                ),
                start = Offset(w * 0.08f, 0f),
                end = Offset(w * 0.78f, h),
            ),
            cornerRadius = radius,
        )

        // A moving, narrow caustic travels across the glass surface. The
        // low-opacity edges keep text readable while making the material
        // visibly alive even when the screen itself is otherwise still.
        val reflectionX = w * reflection
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = glow * 0.28f),
                    Color.White.copy(alpha = glow),
                    accent.copy(alpha = glow * 0.42f),
                    Color.Transparent,
                ),
                start = Offset(reflectionX - w * 0.22f, 0f),
                end = Offset(reflectionX + w * 0.16f, h),
            ),
            cornerRadius = radius,
        )
        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = glow * 0.72f),
                    Color.Transparent,
                ),
                center = Offset(w * (0.18f + reflection * 0.62f), h * 0.08f),
                radius = size.maxDimension * 0.58f,
            ),
            cornerRadius = radius,
        )

        // Double rim: crisp outer edge plus a restrained inner refraction.
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.98f),
                    Color(0xFF9BCFFF).copy(alpha = 0.64f),
                    Color.White.copy(alpha = 0.86f),
                    accent.copy(alpha = 0.34f),
                    Color.White.copy(alpha = 0.92f),
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
            cornerRadius = radius,
            style = Stroke(width = 1.35.dp.toPx()),
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.28f),
            topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
            size = androidx.compose.ui.geometry.Size(
                (w - 4.dp.toPx()).coerceAtLeast(0f),
                (h - 4.dp.toPx()).coerceAtLeast(0f),
            ),
            cornerRadius = CornerRadius(20.dp.toPx()),
            style = Stroke(width = 0.7.dp.toPx()),
        )

        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.98f),
                    Color(0xFFB7DFFF).copy(alpha = 0.58f),
                    accent.copy(alpha = 0.26f),
                    Color.Transparent,
                )
            ),
            start = Offset(w * 0.08f, 1.5.dp.toPx()),
            end = Offset(w * 0.92f, 1.5.dp.toPx()),
            strokeWidth = 1.7.dp.toPx(),
        )
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.42f),
                    Color.Transparent,
                )
            ),
            start = Offset(w * 0.16f, h - 1.8.dp.toPx()),
            end = Offset(w * 0.84f, h - 1.8.dp.toPx()),
            strokeWidth = 1.dp.toPx(),
        )
    }
}

/** A stronger, crossed light field for the savings ledger. */
internal fun Modifier.savingsGlassBackdrop(): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "savings-liquid-glass")
    val phase by transition.animateFloat(
        initialValue = -0.12f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(14500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "savings-prism-phase",
    )
    drawBehind {
        val w = size.width
        val h = size.height
        drawRect(
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFFE4F3FF),
                    Color(0xFFF0EBFF),
                    Color(0xFFE3F8F1),
                    Color(0xFFFFF1EC),
                ),
                start = Offset.Zero,
                end = Offset(w, h),
            )
        )
        val radius = w * 0.88f
        val blueCenter = Offset(w * phase, h * 0.10f)
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFF61BFFF).copy(alpha = 0.55f), Color(0xFF61BFFF).copy(alpha = 0.13f), Color.Transparent),
                center = blueCenter,
                radius = radius,
            ),
            radius = radius,
            center = blueCenter,
        )
        val violetCenter = Offset(w * (1.05f - phase * 0.82f), h * 0.54f)
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFF9A78F4).copy(alpha = 0.40f), Color(0xFF9A78F4).copy(alpha = 0.10f), Color.Transparent),
                center = violetCenter,
                radius = w * 0.78f,
            ),
            radius = w * 0.78f,
            center = violetCenter,
        )
        val mintCenter = Offset(w * (0.12f + phase * 0.56f), h * 0.92f)
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFF50D5B0).copy(alpha = 0.34f), Color.Transparent),
                center = mintCenter,
                radius = w * 0.70f,
            ),
            radius = w * 0.70f,
            center = mintCenter,
        )
        drawRect(
            Brush.linearGradient(
                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.48f), Color(0xFF8ABEFF).copy(alpha = 0.16f), Color.Transparent),
                start = Offset(w * phase - w * 0.34f, 0f),
                end = Offset(w * phase + w * 0.18f, h),
            )
        )
        drawRect(
            Brush.linearGradient(
                colors = listOf(Color.Transparent, Color(0xFFB69AFF).copy(alpha = 0.18f), Color.White.copy(alpha = 0.28f), Color.Transparent),
                start = Offset(w * (0.94f - phase * 0.34f), 0f),
                end = Offset(w * (0.52f - phase * 0.34f), h),
            )
        )
        drawRainDroplets(phase, 0.34f)
    }
}

/** Crystal droplets: layered refraction, energy core, liquid motion and impact ripples. */
private fun DrawScope.drawRainDroplets(phase: Float, shimmer: Float) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    // Six hero droplets provide a clear, dimensional water-glass signature.
    val heroDrops = listOf(
        Triple(0.13f, 0.20f, 1.00f), Triple(0.78f, 0.16f, 0.78f),
        Triple(0.91f, 0.47f, 0.92f), Triple(0.24f, 0.67f, 0.72f),
        Triple(0.67f, 0.83f, 0.86f), Triple(0.43f, 0.39f, 0.62f),
    )
    heroDrops.forEachIndexed { index, drop ->
        val (xRatio, yRatio, scale) = drop
        val drift = phase * (0.035f + index * 0.004f)
        val x = w * (xRatio + kotlin.math.sin(phase * 6.283f + index) * 0.012f)
        val y = h * ((yRatio + drift) % 1f)
        val radius = (10f + (index % 3) * 3.2f).dp.toPx() * scale
        val pulse = 0.82f + shimmer * 0.55f
        val alpha = (0.38f + shimmer * 0.22f) * scale

        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFF70CFFF).copy(alpha = alpha * 0.48f), Color(0xFF9B8BFF).copy(alpha = alpha * 0.20f), Color.Transparent),
                center = Offset(x, y), radius = radius * 3.4f,
            ),
            radius = radius * 3.4f, center = Offset(x, y),
        )
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.42f * pulse), Color(0xFFB9E8FF).copy(alpha = 0.34f), Color(0xFF63B6F2).copy(alpha = 0.18f), Color(0xFF8B78E8).copy(alpha = 0.08f), Color.Transparent),
                center = Offset(x - radius * 0.30f, y - radius * 0.38f), radius = radius * 2.25f,
            ),
            topLeft = Offset(x - radius * 0.82f, y - radius * 1.12f),
            size = androidx.compose.ui.geometry.Size(radius * 1.64f, radius * 2.24f),
        )
        drawOval(
            color = Color.White.copy(alpha = 0.72f * scale),
            topLeft = Offset(x - radius * 0.82f, y - radius * 1.12f),
            size = androidx.compose.ui.geometry.Size(radius * 1.64f, radius * 2.24f),
            style = Stroke(width = (0.9f * scale).dp.toPx()),
        )
        drawOval(
            brush = Brush.linearGradient(
                listOf(Color(0xFF70CFFF).copy(alpha = 0.42f), Color.Transparent, Color(0xFFB69AFF).copy(alpha = 0.34f)),
                start = Offset(x - radius, y - radius), end = Offset(x + radius, y + radius),
            ),
            topLeft = Offset(x - radius * 0.65f, y - radius * 0.92f),
            size = androidx.compose.ui.geometry.Size(radius * 1.30f, radius * 1.84f),
            style = Stroke(width = (1.15f * scale).dp.toPx()),
        )
        drawOval(
            brush = Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.98f), Color(0xFFE6F8FF).copy(alpha = 0.42f), Color.Transparent),
                start = Offset(x - radius * 0.52f, y - radius * 0.86f), end = Offset(x + radius * 0.08f, y - radius * 0.22f),
            ),
            topLeft = Offset(x - radius * 0.48f, y - radius * 0.88f),
            size = androidx.compose.ui.geometry.Size(radius * 0.48f, radius * 0.92f),
        )
        drawCircle(color = Color.White.copy(alpha = 0.86f * scale), radius = (1.2f * scale).dp.toPx(), center = Offset(x + radius * 0.30f, y - radius * 0.54f))
        val ripple = 0.76f + ((phase + index * 0.13f) % 0.24f) * 1.25f
        drawOval(
            color = Color(0xFF8BD9FF).copy(alpha = 0.20f * scale),
            topLeft = Offset(x - radius * 1.10f * ripple, y + radius * 0.70f),
            size = androidx.compose.ui.geometry.Size(radius * 2.20f * ripple, radius * 0.52f * ripple),
            style = Stroke(width = 0.85f.dp.toPx()),
        )
    }

    // Keep the original fine rain beads and trails as a secondary texture layer.
    for (i in 0 until 64) {
        val seed = i.toFloat()
        val baseX = ((seed * 0.6180339f + 0.11f) % 1f) * w
        val baseY = ((seed * 0.371f + 0.07f) % 1f) * h
        val drift = phase * (0.10f + (i % 5) * 0.016f) * h
        val y = (baseY + drift + h) % h
        val radius = (1.35f + (i % 5) * 0.72f).dp.toPx()
        val alpha = (0.16f + (i % 5) * 0.025f) * (0.82f + shimmer * 0.35f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = alpha * 0.95f), Color(0xFF7CBDEB).copy(alpha = alpha * 0.62f), Color(0xFF6BA8D8).copy(alpha = alpha * 0.12f)),
                center = Offset(baseX - radius * 0.22f, y - radius * 0.26f), radius = radius * 2.4f,
            ),
            radius = radius, center = Offset(baseX, y),
        )
        drawCircle(color = Color.White.copy(alpha = alpha + 0.20f), radius = radius * 0.38f, center = Offset(baseX - radius * 0.30f, y - radius * 0.34f))
        if (i % 2 == 0) {
            val trail = (8f + (i % 4) * 3f).dp.toPx()
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = alpha * 0.50f), Color(0xFF83BCE8).copy(alpha = alpha * 0.08f), Color.Transparent),
                    startY = y + radius, endY = y + radius + trail,
                ),
                start = Offset(baseX + radius * 0.55f, y + radius),
                end = Offset(baseX + radius * 0.55f, y + radius + trail),
                strokeWidth = 0.8.dp.toPx(),
            )
        }
    }
}

/** A subtle spring response shared by tappable glass cards. */
internal fun Modifier.glassPressFeedback(onClick: () -> Unit): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.982f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 560f),
        label = "glass-card-press",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        )
}
