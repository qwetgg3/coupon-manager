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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures

/**
 * Shared liquid-glass environment. One canvas animation per screen keeps the
 * atmosphere rich while avoiding an animation instance for every lazy-list card.
 */
internal fun Modifier.liquidGlassBackdrop(): Modifier = composed {
    val rainSpeedLevel = RainSpeedState.level.intValue
    val rainDuration = (9200f / RainSpeedState.multiplier(rainSpeedLevel)).toInt().coerceAtLeast(900)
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
    // Rain has its own one-way clock; prism light may sweep in both directions.
    val rainPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(rainDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "backdrop-rain-fall",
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

        drawRainDroplets(rainPhase, shimmer)
    }
}

/**
 * Draws the animated droplets after card content so the glass refraction remains
 * visible across labels and amounts instead of disappearing underneath them.
 */
@Composable
internal fun rememberRainGlassOverlay(): Modifier {
    val rainSpeedLevel = RainSpeedState.level.intValue
    val rainDuration = (9200f / RainSpeedState.multiplier(rainSpeedLevel)).toInt().coerceAtLeast(900)
    val transition = rememberInfiniteTransition(label = "glass-rain-overlay")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(rainDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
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
    val rainSpeedLevel = RainSpeedState.level.intValue
    val rainDuration = (9200f / RainSpeedState.multiplier(rainSpeedLevel)).toInt().coerceAtLeast(900)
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
    val rainPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(rainDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "savings-rain-fall",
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
        drawRainDroplets(rainPhase, 0.34f)
    }
}

/**
 * Crystal raindrops: each bead uses the same teardrop silhouette, refractive
 * color volume, bright rim and studio highlight as the hero droplet, scaled
 * into a varied rainfall field. Different fall speeds create natural depth.
 */
private object RainSpeedState {
    val level = mutableIntStateOf(0)
    fun multiplier(level: Int): Float = when (level) {
        1 -> 1.8f
        2 -> 3.0f
        else -> 1f
    }
    fun advance() { level.intValue = (level.intValue + 1) % 3 }
}

private val rainPrismPalette = listOf(
    Color(0xFF38DFFF), Color(0xFF8B78FF), Color(0xFFFF75C8),
    Color(0xFFFFB45E), Color(0xFF54E3B7), Color(0xFF6F9BFF),
)

private fun DrawScope.drawRainDroplets(phase: Float, shimmer: Float) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    for (i in 0 until 30) {
        val seed = i.toFloat()
        val x = ((seed * 0.6180339f + 0.11f) % 1f) * w
        // Integer fall-speed multiples make the loop seamless at reset:
        // every drop always travels downward and never reverses with the light.
        val fall = (phase * (1f + (i % 3)) + (seed * 0.173f) % 1f) % 1f
        val radius = (3.0f + (i % 5) * 1.05f).dp.toPx()
        val dropWidth = radius * (0.78f + (i % 3) * 0.08f)
        val dropHeight = radius * (2.65f + (i % 4) * 0.22f)
        val y = fall * (h + dropHeight * 2f) - dropHeight
        val alpha = (0.58f + (i % 4) * 0.075f) * (0.88f + shimmer * 0.28f)
        val prism = rainPrismPalette[i % rainPrismPalette.size]
        val secondaryPrism = rainPrismPalette[(i + 2) % rainPrismPalette.size]
        val centerY = y + dropHeight * 0.12f

        // A short refracted wake makes the falling direction legible.
        drawLine(
            brush = Brush.verticalGradient(
                colors = listOf(
                    prism.copy(alpha = alpha * 0.58f),
                    secondaryPrism.copy(alpha = alpha * 0.30f),
                    Color.Transparent,
                ),
                startY = y + dropHeight * 0.72f,
                endY = y + dropHeight * 2.05f,
            ),
            start = Offset(x, y + dropHeight * 0.72f),
            end = Offset(x, y + dropHeight * 2.05f),
            strokeWidth = (0.75f + (i % 3) * 0.25f).dp.toPx(),
        )

        val silhouette = Path().apply {
            moveTo(x, y - dropHeight * 0.5f)
            cubicTo(
                x + dropWidth * 0.42f, y - dropHeight * 0.08f,
                x + dropWidth * 0.72f, centerY + dropHeight * 0.22f,
                x + dropWidth * 0.52f, centerY + dropHeight * 0.39f,
            )
            cubicTo(
                x + dropWidth * 0.25f, y + dropHeight * 0.67f,
                x - dropWidth * 0.25f, y + dropHeight * 0.67f,
                x - dropWidth * 0.52f, centerY + dropHeight * 0.39f,
            )
            cubicTo(
                x - dropWidth * 0.72f, centerY + dropHeight * 0.22f,
                x - dropWidth * 0.42f, y - dropHeight * 0.08f,
                x, y - dropHeight * 0.5f,
            )
            close()
        }

        drawPath(
            path = silhouette,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = alpha * 0.88f),
                    prism.copy(alpha = alpha * 0.78f),
                    secondaryPrism.copy(alpha = alpha * 0.72f),
                    Color(0xFFFFD2EC).copy(alpha = alpha * 0.48f),
                    Color.White.copy(alpha = alpha * 0.72f),
                ),
                start = Offset(x - dropWidth, y - dropHeight * 0.5f),
                end = Offset(x + dropWidth, y + dropHeight * 0.72f),
            ),
        )
        drawPath(
            path = silhouette,
            color = Color.White.copy(alpha = alpha * 0.88f),
            style = Stroke(width = (0.55f + (i % 2) * 0.22f).dp.toPx()),
        )

        clipPath(silhouette) {
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = alpha * 0.66f),
                        prism.copy(alpha = alpha * 0.42f),
                        Color.Transparent,
                    ),
                    center = Offset(x - dropWidth * 0.20f, y + dropHeight * 0.02f),
                    radius = dropHeight * 0.72f,
                ),
                topLeft = Offset(x - dropWidth * 0.58f, y - dropHeight * 0.18f),
                size = androidx.compose.ui.geometry.Size(dropWidth * 1.16f, dropHeight * 1.05f),
            )
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = alpha * 0.96f),
                        Color(0xFFDDF8FF).copy(alpha = alpha * 0.16f),
                        Color.Transparent,
                    ),
                    startY = y - dropHeight * 0.16f,
                    endY = y + dropHeight * 0.34f,
                ),
                start = Offset(x - dropWidth * 0.30f, y - dropHeight * 0.13f),
                end = Offset(x - dropWidth * 0.39f, y + dropHeight * 0.31f),
                strokeWidth = (0.7f + (i % 3) * 0.2f).dp.toPx(),
            )
            drawCircle(
                color = Color.White.copy(alpha = alpha * 0.95f),
                radius = (0.55f + (i % 3) * 0.22f).dp.toPx(),
                center = Offset(x - dropWidth * 0.24f, y - dropHeight * 0.10f),
            )
        }
    }
}


/**
 * A hero crystal droplet overlay for the savings summary.
 * Combines a refractive glass body, inner energy ribbon, caustic highlights
 * and a slow breathing motion without changing the card's layout or content.
 * Tapping the hero bead cycles the shared rain through three speed levels.
 */
@Composable
internal fun rememberCrystalDropletOverlay(): Modifier {
    val transition = rememberInfiniteTransition(label = "crystal-droplet-hero")
    val pulse by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(3400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "crystal-droplet-breath",
    )
    val flow by transition.animateFloat(
        initialValue = -0.25f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(5200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "crystal-droplet-flow",
    )
    val deformation by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(4600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "crystal-droplet-deformation",
    )
    val sheen by transition.animateFloat(
        initialValue = -0.18f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "crystal-droplet-sheen",
    )
    val glint by transition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(
            animation = tween(2100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "crystal-droplet-glint",
    )
    val bubblePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(5400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "crystal-droplet-bubbles",
    )
    val ripple by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "crystal-droplet-ripple",
    )
    val caustic by transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(4300, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "crystal-droplet-caustic",
    )
    return Modifier.drawWithContent {
        drawContent()
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@drawWithContent

        // A tiny lateral drift and asymmetric squeeze keep the liquid organic,
        // while the restrained range protects the summary text and card bounds.
        val cx = w * (0.865f + deformation * 0.0035f)
        val cy = h * 0.43f
        val rx = w * 0.105f * pulse * (1f + deformation * 0.012f)
        val ry = h * 0.245f * pulse * (1f - deformation * 0.008f)

        // A soft refracted aura gives the droplet visual separation from the card.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF42E7FF).copy(alpha = 0.42f),
                    Color(0xFFB56BFF).copy(alpha = 0.30f),
                    Color(0xFFFF7CCB).copy(alpha = 0.16f),
                    Color.Transparent,
                ),
                center = Offset(cx, cy),
                radius = ry * 2.2f,
            ),
            radius = ry * 2.2f,
            center = Offset(cx, cy),
        )

        // A restrained contact shadow anchors the glass in the card instead of
        // letting the droplet look like a floating sticker.
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF557DB8).copy(alpha = 0.20f),
                    Color(0xFF8B9FCB).copy(alpha = 0.09f),
                    Color.Transparent,
                ),
                center = Offset(cx, cy + ry * 0.94f),
                radius = rx * 1.85f,
            ),
            topLeft = Offset(cx - rx * 1.72f, cy + ry * 0.78f),
            size = androidx.compose.ui.geometry.Size(rx * 3.44f, ry * 0.42f),
        )

        val body = Path().apply {
            moveTo(cx, cy - ry)
            cubicTo(
                cx + rx * (0.48f + deformation * 0.025f), cy - ry * 0.42f,
                cx + rx * (1.18f + deformation * 0.035f), cy + ry * 0.12f,
                cx + rx * (0.72f + deformation * 0.018f), cy + ry * 0.68f,
            )
            cubicTo(
                cx + rx * (0.34f - deformation * 0.018f), cy + ry * (1.18f + deformation * 0.012f),
                cx - rx * (0.34f + deformation * 0.018f), cy + ry * (1.18f - deformation * 0.012f),
                cx - rx * (0.72f - deformation * 0.018f), cy + ry * 0.68f,
            )
            cubicTo(
                cx - rx * (1.18f - deformation * 0.035f), cy + ry * 0.12f,
                cx - rx * (0.48f - deformation * 0.025f), cy - ry * 0.42f,
                cx, cy - ry,
            )
            close()
        }
        drawPath(
            path = body,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.76f),
                    Color(0xFF54E8FF).copy(alpha = 0.58f),
                    Color(0xFF658BFF).copy(alpha = 0.52f),
                    Color(0xFFB66DFF).copy(alpha = 0.48f),
                    Color(0xFFFF79C8).copy(alpha = 0.42f),
                    Color(0xFFFFC46D).copy(alpha = 0.34f),
                    Color(0xFFD9F8FF).copy(alpha = 0.68f),
                    Color.White.copy(alpha = 0.72f),
                ),
                start = Offset(cx - rx, cy - ry),
                end = Offset(cx + rx, cy + ry),
            ),
        )
        drawPath(
            path = body,
            color = Color.White.copy(alpha = 0.88f),
            style = Stroke(width = 1.45.dp.toPx()),
        )

        // Refractive inner volume: keep all energy inside the glass silhouette.
        clipPath(body) {
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.58f),
                        Color(0xFF8CEBFF).copy(alpha = 0.22f),
                        Color(0xFF8C7BFF).copy(alpha = 0.08f),
                        Color.Transparent,
                    ),
                    center = Offset(cx - rx * 0.18f, cy - ry * 0.22f),
                    radius = ry * 0.92f,
                ),
                topLeft = Offset(cx - rx * 0.72f, cy - ry * 0.70f),
                size = androidx.compose.ui.geometry.Size(rx * 1.44f, ry * 1.62f),
            )
            // Layered energy stream with a softer halo beneath its bright core.
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFF48E8FF).copy(alpha = 0.26f),
                        Color(0xFF8D72FF).copy(alpha = 0.34f),
                        Color(0xFFFF76C8).copy(alpha = 0.22f),
                        Color.Transparent,
                    ),
                    start = Offset(cx - rx, cy + ry * (flow - 0.58f)),
                    end = Offset(cx + rx, cy + ry * (flow + 0.28f)),
                ),
                start = Offset(cx - rx * 0.60f, cy + ry * (flow - 0.42f)),
                end = Offset(cx + rx * 0.60f, cy + ry * (flow + 0.22f)),
                strokeWidth = 7.dp.toPx(),
            )
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = glint),
                        Color(0xFF43E5FF).copy(alpha = 0.94f),
                        Color(0xFF9B70FF).copy(alpha = 0.84f),
                        Color(0xFFFF82C9).copy(alpha = 0.70f),
                        Color.Transparent,
                    ),
                    start = Offset(cx - rx * 0.70f, cy + ry * (flow - 0.62f)),
                    end = Offset(cx + rx * 0.70f, cy + ry * (flow + 0.22f)),
                ),
                start = Offset(cx - rx * 0.54f, cy + ry * (flow - 0.44f)),
                end = Offset(cx + rx * 0.54f, cy + ry * (flow + 0.20f)),
                strokeWidth = 2.3.dp.toPx(),
            )
            // A moving caustic band adds a second, slower refraction layer.
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.08f),
                        Color.White.copy(alpha = 0.48f),
                        Color(0xFFFFB96B).copy(alpha = 0.28f),
                        Color(0xFFB7A5FF).copy(alpha = 0.24f),
                        Color.Transparent,
                    ),
                    start = Offset(cx - rx, cy + ry * (caustic - 0.45f)),
                    end = Offset(cx + rx, cy + ry * (caustic + 0.20f)),
                ),
                start = Offset(cx - rx * 0.56f, cy + ry * (caustic - 0.34f)),
                end = Offset(cx + rx * 0.56f, cy + ry * (caustic + 0.16f)),
                strokeWidth = 3.2.dp.toPx(),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.92f),
                radius = 2.8.dp.toPx(),
                center = Offset(cx - rx * 0.34f, cy - ry * 0.48f),
            )
            // Three tiny suspended air beads add depth inside the liquid.
            // Their staggered paths are deliberately subtle to avoid visual noise.
            val beadSpecs = listOf(
                Triple(0.34f, 0.16f, 1.45f),
                Triple(-0.22f, 0.42f, 1.05f),
                Triple(0.48f, 0.58f, 0.82f),
            )
            beadSpecs.forEachIndexed { index, bead ->
                val phase = (bubblePhase + index * 0.29f) % 1f
                val beadY = cy + ry * (bead.second - phase * 0.12f)
                val beadX = cx + rx * (bead.first + kotlin.math.sin(phase * 6.28318f) * 0.035f)
                val beadAlpha = (0.20f + 0.34f * kotlin.math.sin(phase * 3.14159f)).coerceIn(0.12f, 0.54f)
                drawCircle(
                    color = Color.White.copy(alpha = beadAlpha),
                    radius = bead.third.dp.toPx(),
                    center = Offset(beadX, beadY),
                )
                drawCircle(
                    color = Color(0xFF8FE7FF).copy(alpha = beadAlpha * 0.48f),
                    radius = (bead.third * 1.9f).dp.toPx(),
                    center = Offset(beadX, beadY),
                    style = Stroke(width = 0.55.dp.toPx()),
                )
            }
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.78f), Color.White.copy(alpha = 0.02f)),
                    startY = cy - ry * 0.32f,
                    endY = cy + ry * 0.25f,
                ),
                start = Offset(cx - rx * 0.43f, cy - ry * 0.28f),
                end = Offset(cx - rx * 0.55f, cy + ry * 0.18f),
                strokeWidth = 1.7.dp.toPx(),
            )

            // A narrow moving softbox streak gives the curved surface a
            // second, independent reflection layer instead of a static shine.
            val sheenX = cx + rx * (sheen - 0.5f) * 0.72f
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.08f),
                        Color.White.copy(alpha = 0.54f),
                        Color(0xFFB8ECFF).copy(alpha = 0.18f),
                        Color.Transparent,
                    ),
                    start = Offset(sheenX - rx * 0.16f, cy - ry * 0.44f),
                    end = Offset(sheenX + rx * 0.12f, cy + ry * 0.42f),
                ),
                start = Offset(sheenX - rx * 0.10f, cy - ry * 0.38f),
                end = Offset(sheenX + rx * 0.08f, cy + ry * 0.34f),
                strokeWidth = 1.35.dp.toPx(),
            )

            // A broad, low-contrast studio softbox reflection gives the surface
            // a readable curved volume; a short pin highlight adds a crisp focal point.
            drawOval(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.34f),
                        Color(0xFFDDF8FF).copy(alpha = 0.12f),
                        Color.Transparent,
                    ),
                    start = Offset(cx - rx * 0.70f, cy - ry * 0.55f),
                    end = Offset(cx + rx * 0.10f, cy + ry * 0.08f),
                ),
                topLeft = Offset(cx - rx * 0.66f, cy - ry * 0.58f),
                size = androidx.compose.ui.geometry.Size(rx * 0.62f, ry * 0.76f),
            )
            drawLine(
                color = Color.White.copy(alpha = 0.76f),
                start = Offset(cx + rx * 0.32f, cy - ry * 0.30f),
                end = Offset(cx + rx * 0.49f, cy - ry * 0.12f),
                strokeWidth = 1.1.dp.toPx(),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.72f),
                radius = 1.15.dp.toPx(),
                center = Offset(cx + rx * 0.52f, cy - ry * 0.20f),
            )
        }

        // Outer contour reflections make the droplet feel thicker and more lens-like.
        drawOval(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.82f),
                    Color(0xFF8DDFFF).copy(alpha = 0.22f),
                    Color(0xFFA58EFF).copy(alpha = 0.34f),
                    Color.White.copy(alpha = 0.66f),
                ),
                start = Offset(cx - rx, cy - ry),
                end = Offset(cx + rx, cy + ry),
            ),
            topLeft = Offset(cx - rx * 0.84f, cy - ry * 0.78f),
            size = androidx.compose.ui.geometry.Size(rx * 1.68f, ry * 1.62f),
            style = Stroke(width = 0.85.dp.toPx()),
        )

        // A fine secondary contour separates the refractive inner edge from
        // the bright outer rim, a common cue for thick optical glass.
        drawOval(
            color = Color(0xFFBCEEFF).copy(alpha = 0.34f),
            topLeft = Offset(cx - rx * 0.76f, cy - ry * 0.69f),
            size = androidx.compose.ui.geometry.Size(rx * 1.52f, ry * 1.46f),
            style = Stroke(width = 0.55.dp.toPx()),
        )

        // Orbiting micro droplets and two expanding, fading ripple rings.
        for (i in 0..2) {
            val angle = (flow * 1.4f + i * 2.094f)
            val px = cx + kotlin.math.cos(angle) * rx * (1.28f + i * 0.12f)
            val py = cy + kotlin.math.sin(angle) * ry * 0.74f
            val pr = (1.5f + i * 0.65f).dp.toPx()
            drawCircle(Color.White.copy(alpha = 0.68f), pr, Offset(px, py))
        }
        drawOval(
            color = Color.White.copy(alpha = (0.42f * (1f - (ripple - 0.72f) / 0.70f)).coerceIn(0.06f, 0.42f)),
            topLeft = Offset(cx - rx * 1.22f * ripple, cy + ry * 0.80f),
            size = androidx.compose.ui.geometry.Size(rx * 2.44f * ripple, ry * 0.24f * ripple),
            style = Stroke(width = 1.15.dp.toPx()),
        )
        drawOval(
            color = Color(0xFFB6EFFF).copy(alpha = (0.26f * (1f - (ripple - 0.72f) / 0.70f)).coerceIn(0.03f, 0.26f)),
            topLeft = Offset(cx - rx * 1.52f * ripple, cy + ry * 0.88f),
            size = androidx.compose.ui.geometry.Size(rx * 3.04f * ripple, ry * 0.30f * ripple),
            style = Stroke(width = 0.75.dp.toPx()),
        )
    }.pointerInput(Unit) {
        detectTapGestures { tap ->
            val w = size.width.toFloat()
            val h = size.height.toFloat()
            if (w > 0f && h > 0f) {
                val cx = w * 0.865f
                val cy = h * 0.43f
                val rx = w * 0.105f * 1.32f
                val ry = h * 0.245f * 1.20f
                val dx = (tap.x - cx) / rx
                val dy = (tap.y - cy) / ry
                if (dx * dx + dy * dy <= 1f) RainSpeedState.advance()
            }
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
