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
    primary = Color(0xFF246FE0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE8FF),
    onPrimaryContainer = Color(0xFF102E68),
    secondary = Color(0xFF7456D8),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECE4FF),
    onSecondaryContainer = Color(0xFF38216D),
    tertiary = StatusPalette.unused,
    onTertiary = Color(0xFF062E22),
    background = Color(0xFFF0F6FF),
    onBackground = Color(0xFF17233B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF17233B),
    surfaceVariant = Color(0xFFE7ECF8),
    onSurfaceVariant = Color(0xFF405873),
    outline = Color(0xFFB9C6E0),
    outlineVariant = Color(0xFFC8D4E8),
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
    headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 39.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.7).sp),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 35.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.45).sp),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodySmall = TextStyle(fontSize = 15.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.05.sp),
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
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
