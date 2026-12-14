package com.arythma.mobile.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Fixed palette instead of dynamic color: users are stroke survivors, so contrast must not depend on the wallpaper.
private val Light = lightColorScheme(
    primary = Color(0xFF1B4F72),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD4E6F4),
    onPrimaryContainer = Color(0xFF0B2C44),
    secondary = Color(0xFF00695C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDEBE5),
    onSecondaryContainer = Color(0xFF00352E),
    tertiary = Color(0xFF8A5A00),
    tertiaryContainer = Color(0xFFFFE3B3),
    onTertiaryContainer = Color(0xFF2C1A00),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFF7F9FB),
    surface = Color(0xFFF7F9FB),
    surfaceContainer = Color(0xFFECF0F4),
    surfaceContainerHigh = Color(0xFFE4E9EE),
    onSurface = Color(0xFF15191D),
    onSurfaceVariant = Color(0xFF3E4750)
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9CCAF0),
    onPrimary = Color(0xFF00324F),
    primaryContainer = Color(0xFF1B4F72),
    onPrimaryContainer = Color(0xFFD4E6F4),
    secondary = Color(0xFF7FD6C6),
    secondaryContainer = Color(0xFF00504A),
    onSecondaryContainer = Color(0xFFCDEBE5),
    tertiary = Color(0xFFFFC56B),
    tertiaryContainer = Color(0xFF684400),
    onTertiaryContainer = Color(0xFFFFE3B3),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    background = Color(0xFF101418),
    surface = Color(0xFF101418),
    surfaceContainer = Color(0xFF1C2126),
    surfaceContainerHigh = Color(0xFF262C31),
    onSurface = Color(0xFFE1E6EB),
    onSurfaceVariant = Color(0xFFC0C8D0)
)

private val Base = Typography()

private val LargeTypography = Typography(
    headlineMedium = Base.headlineMedium.copy(fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold),
    headlineSmall = Base.headlineSmall.copy(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = Base.titleLarge.copy(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = Base.titleMedium.copy(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = Base.titleSmall.copy(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = Base.bodyLarge.copy(fontSize = 18.sp, lineHeight = 27.sp),
    bodyMedium = Base.bodyMedium.copy(fontSize = 16.sp, lineHeight = 24.sp),
    bodySmall = Base.bodySmall.copy(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = Base.labelLarge.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = Base.labelMedium.copy(fontSize = 15.sp, lineHeight = 20.sp)
)

private val AppShapes = Shapes(
    small = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
)

/** Colors for screening states; always shown together with a text label, never color alone. */
@Immutable
data class StatusColors(
    val suspected: Color,
    val onSuspected: Color,
    val afPattern: Color,
    val onAfPattern: Color,
    val noAf: Color,
    val onNoAf: Color,
    val neutral: Color,
    val onNeutral: Color,
    val ecgGridMinor: Color,
    val ecgGridMajor: Color,
    val ecgTrace: Color,
    val ecgPaper: Color
)

private val LightStatus = StatusColors(
    suspected = Color(0xFFFFE3B3),
    onSuspected = Color(0xFF2C1A00),
    afPattern = Color(0xFFF9DEDC),
    onAfPattern = Color(0xFF410E0B),
    noAf = Color(0xFFCDEBE5),
    onNoAf = Color(0xFF00352E),
    neutral = Color(0xFFE4E9EE),
    onNeutral = Color(0xFF3E4750),
    ecgGridMinor = Color(0xFFF6C9C9),
    ecgGridMajor = Color(0xFFE48A8A),
    ecgTrace = Color(0xFF111111),
    ecgPaper = Color(0xFFFFF8F6)
)

private val DarkStatus = StatusColors(
    suspected = Color(0xFF684400),
    onSuspected = Color(0xFFFFE3B3),
    afPattern = Color(0xFF8C1D18),
    onAfPattern = Color(0xFFF9DEDC),
    noAf = Color(0xFF00504A),
    onNoAf = Color(0xFFCDEBE5),
    neutral = Color(0xFF262C31),
    onNeutral = Color(0xFFC0C8D0),
    ecgGridMinor = Color(0xFF3A2526),
    ecgGridMajor = Color(0xFF6E3A3B),
    ecgTrace = Color(0xFFF2F2F2),
    ecgPaper = Color(0xFF17191B)
)

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

@Composable
fun ArythmaTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        LocalStatusColors provides if (darkTheme) DarkStatus else LightStatus
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) Dark else Light,
            typography = LargeTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
