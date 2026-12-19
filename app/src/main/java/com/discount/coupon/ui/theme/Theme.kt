package com.discount.coupon.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.discount.coupon.data.CouponStatus

val CouponRed = Color(0xFFFF6685)
val CouponRedDark = Color(0xFFD94367)
val CouponOrange = Color(0xFFFFA66B)
val Amber = Color(0xFFFFD080)
val Cream = Color(0xFFF3F6FF)

object StatusPalette {
    val unused = Color(0xFF62E6B5)
    val used = Color(0xFF9AA9C5)
    val expired = Color(0xFFFF9B78)

    fun of(status: CouponStatus): Color = when (status) {
        CouponStatus.UNUSED -> unused
        CouponStatus.USED -> used
        CouponStatus.EXPIRED -> expired
    }
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF2867D8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE8FF),
    onPrimaryContainer = Color(0xFF102E68),
    secondary = Color(0xFF7655C9),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECE4FF),
    onSecondaryContainer = Color(0xFF38216D),
    tertiary = StatusPalette.unused,
    onTertiary = Color(0xFF062E22),
    background = Color(0xFFF1F4FC),
    onBackground = Color(0xFF17233B),
    surface = Color(0xFFF9FAFF),
    onSurface = Color(0xFF17233B),
    surfaceVariant = Color(0xFFE7ECF8),
    onSurfaceVariant = Color(0xFF66738F),
    outline = Color(0xFFB9C6E0),
    outlineVariant = Color(0xFFD7DFF0),
    error = Color(0xFFCF365A),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF78D8FF),
    onPrimary = Color(0xFF06283D),
    primaryContainer = Color(0xFF174B70),
    onPrimaryContainer = Color(0xFFD0F2FF),
    secondary = Color(0xFFB9A2FF),
    onSecondary = Color(0xFF28145C),
    secondaryContainer = Color(0xFF453477),
    onSecondaryContainer = Color(0xFFE9DEFF),
    tertiary = StatusPalette.unused,
    onTertiary = Color(0xFF062E22),
    background = Color(0xFF080E1D),
    onBackground = Color(0xFFEAF0FF),
    surface = Color(0xFF121D33),
    onSurface = Color(0xFFEAF0FF),
    surfaceVariant = Color(0xFF1B2944),
    onSurfaceVariant = Color(0xFFA4B2D0),
    outline = Color(0xFF405477),
    outlineVariant = Color(0xFF2B3C5C),
    error = Color(0xFFFF8299),
)

private val AppTypography = Typography(
    headlineLarge = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(15.dp),
    medium = RoundedCornerShape(21.dp),
    large = RoundedCornerShape(27.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun DiscountTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
