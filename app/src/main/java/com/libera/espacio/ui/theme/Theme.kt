package com.libera.espacio.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFF0F766E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDF3EC),
    onPrimaryContainer = Color(0xFF00302B),
    secondary = Color(0xFF4B5D73),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE1E8F1),
    onSecondaryContainer = Color(0xFF14202E),
    tertiary = Color(0xFFB45309),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFEBCC),
    onTertiaryContainer = Color(0xFF3D1F00),
    error = Color(0xFFC62836),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD9),
    onErrorContainer = Color(0xFF410006),
    background = Color(0xFFF3F5F4),
    onBackground = Color(0xFF151918),
    surface = Color(0xFFF3F5F4),
    onSurface = Color(0xFF151918),
    surfaceVariant = Color(0xFFE4E9E7),
    onSurfaceVariant = Color(0xFF47504D),
    outline = Color(0xFF7E8885),
    outlineVariant = Color(0xFFD3DAD7),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEDF1EF),
    surfaceContainerHigh = Color(0xFFE7ECEA),
    surfaceContainerHighest = Color(0xFFDFE5E3),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5DD9C8),
    onPrimary = Color(0xFF00332E),
    primaryContainer = Color(0xFF0B4F49),
    onPrimaryContainer = Color(0xFFBDF4EB),
    secondary = Color(0xFFADBFD3),
    onSecondary = Color(0xFF1B2A3A),
    secondaryContainer = Color(0xFF2B3A4B),
    onSecondaryContainer = Color(0xFFDCE6F2),
    tertiary = Color(0xFFFFC46B),
    onTertiary = Color(0xFF442A00),
    tertiaryContainer = Color(0xFF5A3C00),
    onTertiaryContainer = Color(0xFFFFE6BF),
    error = Color(0xFFFF8A91),
    onError = Color(0xFF5C0010),
    errorContainer = Color(0xFF7A1522),
    onErrorContainer = Color(0xFFFFDAD9),
    background = Color(0xFF0D1110),
    onBackground = Color(0xFFE3E9E6),
    surface = Color(0xFF0D1110),
    onSurface = Color(0xFFE3E9E6),
    surfaceVariant = Color(0xFF232B29),
    onSurfaceVariant = Color(0xFFA7B1AD),
    outline = Color(0xFF6D7773),
    outlineVariant = Color(0xFF2B3431),
    surfaceContainerLowest = Color(0xFF080B0A),
    surfaceContainerLow = Color(0xFF151A19),
    surfaceContainer = Color(0xFF191F1D),
    surfaceContainerHigh = Color(0xFF202725),
    surfaceContainerHighest = Color(0xFF29322F),
)

private val AppTypography = Typography().let { t ->
    t.copy(
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = t.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun LiberaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
