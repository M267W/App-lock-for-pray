package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SalahDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = MintContainer,
    secondary = LeafLight,
    onSecondary = DarkOnPrimary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkInk,
    tertiary = MintSoft,
    onTertiary = ForestDeep,
    background = DarkBg,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceHigh,
    onSurfaceVariant = DarkInkSecondary,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = Color(0xFFE58A82),
    onError = Color(0xFF3E0A07),
    errorContainer = Color(0xFF561D19),
    onErrorContainer = Color(0xFFF9DADA),
)

private val SalahLightColorScheme = lightColorScheme(
    primary = ForestPrimary,
    onPrimary = Color.White,
    primaryContainer = MintContainer,
    onPrimaryContainer = ForestDeep,
    secondary = ForestSage,
    onSecondary = Color.White,
    secondaryContainer = SageTint,
    onSecondaryContainer = ForestPrimary,
    tertiary = MossAccent,
    onTertiary = Color.White,
    background = AlabasterBg,
    onBackground = InkForest,
    surface = SurfaceWhite,
    onSurface = InkForest,
    surfaceVariant = SurfaceMuted,
    onSurfaceVariant = InkSecondary,
    outline = BorderCalm,
    outlineVariant = BorderCalm,
    error = AlertMuted,
    onError = Color.White,
    errorContainer = AlertContainer,
    onErrorContainer = AlertMuted,
)

private val SalahShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun SalahLockTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    isArabicScript: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) SalahDarkColorScheme else SalahLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = buildAppTypography(isArabicScript),
        shapes = SalahShapes,
        content = content
    )
}
