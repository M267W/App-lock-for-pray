package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.AppThemeOption

private val SimpleBackground = Color(0xFFF7F8F7)
private val SimpleSurface = Color(0xFFFFFFFF)
private val SimpleSurfaceMuted = Color(0xFFF0F2F1)
private val SimpleInk = Color(0xFF1A1E1C)
private val SimpleInkSecondary = Color(0xFF555D58)
private val SimpleBorder = Color(0xFFDCE1DE)

private val SalahShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun SalahLockTheme(
    themeOption: AppThemeOption = AppThemeOption.GREEN,
    isArabicScript: Boolean = false,
    content: @Composable () -> Unit,
) {
    val primary = Color(themeOption.primaryHex)
    val container = Color(themeOption.containerHex)
    val deep = Color(themeOption.deepHex)

    val colorScheme = lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = container,
        onPrimaryContainer = deep,
        secondary = primary,
        onSecondary = Color.White,
        secondaryContainer = container,
        onSecondaryContainer = deep,
        tertiary = primary,
        onTertiary = Color.White,
        background = SimpleBackground,
        onBackground = SimpleInk,
        surface = SimpleSurface,
        onSurface = SimpleInk,
        surfaceVariant = SimpleSurfaceMuted,
        onSurfaceVariant = SimpleInkSecondary,
        outline = SimpleBorder,
        outlineVariant = SimpleBorder,
        error = Color(0xFF9E3A33),
        onError = Color.White,
        errorContainer = Color(0xFFF9E5E3),
        onErrorContainer = Color(0xFF9E3A33),
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = buildAppTypography(isArabicScript),
        shapes = SalahShapes,
        content = content,
    )
}
