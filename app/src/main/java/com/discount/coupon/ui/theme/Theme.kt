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
val Cream = Color(0xFFF4F8F5)

object StatusPalette {
    val unused = Color(0xFF42A982)
    val used = Color(0xFF91A39A)
    val expired = Color(0xFFE58A65)

    fun of(status: CouponStatus): Color = when (status) {
        CouponStatus.UNUSED -> unused
        CouponStatus.USED -> used
        CouponStatus.EXPIRED -> expired
    }
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF23845F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5F0E2),
    onPrimaryContainer = Color(0xFF073D2A),
    secondary = Color(0xFF477D68),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEDE4),
    onSecondaryContainer = Color(0xFF173D2E),
    tertiary = Color(0xFFD18A42),
    onTertiary = Color.White,
    background = Color(0xFFF3F7F4),
    onBackground = Color(0xFF172B22),
    surface = Color(0xFFFFFEFC),
    onSurface = Color(0xFF172B22),
    surfaceVariant = Color(0xFFE7EFE9),
    onSurfaceVariant = Color(0xFF52665B),
    outline = Color(0xFF9BAFA2),
    outlineVariant = Color(0xFFD0DDD4),
    error = Color(0xFFBA394B),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF83D6B0),
    onPrimary = Color(0xFF073D2A),
    primaryContainer = Color(0xFF15583F),
    onPrimaryContainer = Color(0xFFC5F2D9),
    secondary = Color(0xFFA6D3BD),
    onSecondary = Color(0xFF173D2E),
    secondaryContainer = Color(0xFF315B48),
    onSecondaryContainer = Color(0xFFD7F0E2),
    tertiary = Color(0xFFF0B66F),
    onTertiary = Color(0xFF482900),
    background = Color(0xFF101B16),
    onBackground = Color(0xFFE6F1E9),
    surface = Color(0xFF192720),
    onSurface = Color(0xFFE6F1E9),
    surfaceVariant = Color(0xFF293A30),
    onSurfaceVariant = Color(0xFFB8CBBE),
    outline = Color(0xFF657D6E),
    outlineVariant = Color(0xFF3A5143),
    error = Color(0xFFFF8290),
)

private val AppTypography = Typography(
    headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.55).sp),
    headlineMedium = TextStyle(fontSize = 27.sp, lineHeight = 35.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.35).sp),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.15).sp),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 23.sp),
    bodySmall = TextStyle(fontSize = 14.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 13.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.05.sp),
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
