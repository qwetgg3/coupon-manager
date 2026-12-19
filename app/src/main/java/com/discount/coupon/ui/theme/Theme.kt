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

// The launcher icon remains unchanged; the in-app UI uses a calmer teal palette.
val CouponRed = Color(0xFFE8402A)
val CouponRedDark = Color(0xFFB72F1D)
val CouponOrange = Color(0xFFFF8A3D)
val Amber = Color(0xFFFFB454)
val Cream = Color(0xFFF4F8F7)
private val Teal = Color(0xFF07977E)
private val TealDark = Color(0xFF075F52)

object StatusPalette {
    val unused = Color(0xFF138F5B)
    val used = Color(0xFF6E6A66)
    val expired = Color(0xFFC2410C)

    fun of(status: CouponStatus): Color = when (status) {
        CouponStatus.UNUSED -> unused
        CouponStatus.USED -> used
        CouponStatus.EXPIRED -> expired
    }
}

private val LightColors = lightColorScheme(
    primary = Teal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8F2EC),
    onPrimaryContainer = Color(0xFF064B40),
    secondary = Color(0xFF477CBA),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE1EDFA),
    onSecondaryContainer = Color(0xFF173B62),
    tertiary = StatusPalette.unused,
    onTertiary = Color.White,
    background = Color(0xFFF4F8F6),
    onBackground = Color(0xFF182A2A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF182A2A),
    surfaceVariant = Color(0xFFEAF0EF),
    onSurfaceVariant = Color(0xFF687977),
    outline = Color(0xFFD9E7E2),
    outlineVariant = Color(0xFFE7EFEC),
    error = Color(0xFFBA1A1A),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF55D6B5),
    onPrimary = Color(0xFF00382E),
    primaryContainer = Color(0xFF075B4D),
    onPrimaryContainer = Color(0xFFB5F2E1),
    secondary = Color(0xFF8BCFC0),
    onSecondary = Color(0xFF123B34),
    secondaryContainer = Color(0xFF254E45),
    onSecondaryContainer = Color(0xFFC7F1E7),
    tertiary = Color(0xFF8BD8A9),
    onTertiary = Color(0xFF063A22),
    background = Color(0xFF0C1714),
    onBackground = Color(0xFFE8F3F0),
    surface = Color(0xFF14221E),
    onSurface = Color(0xFFE8F3F0),
    surfaceVariant = Color(0xFF20312D),
    onSurfaceVariant = Color(0xFFA7BCB6),
    outline = Color(0xFF526A63),
    outlineVariant = Color(0xFF2B403A),
    error = Color(0xFFFFB4AB),
)

private val AppTypography = Typography(
    headlineLarge = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold),
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold),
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
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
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
