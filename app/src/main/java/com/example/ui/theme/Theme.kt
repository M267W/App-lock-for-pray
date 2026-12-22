package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.AppThemeOption

data class SalahThemeExtras(
    val primaryMid: Color,
    val primaryDeep: Color,
    val headerGradient: Brush,
    val softHeaderGradient: Brush,
)

val LocalSalahThemeExtras = staticCompositionLocalOf {
    SalahThemeExtras(
        primaryMid = Color(AppThemeOption.GREEN.primaryMidHex),
        primaryDeep = Color(AppThemeOption.GREEN.deepHex),
        headerGradient = Brush.linearGradient(
            listOf(Color(AppThemeOption.GREEN.deepHex), Color(AppThemeOption.GREEN.primaryHex), Color(AppThemeOption.GREEN.primaryMidHex))
        ),
        softHeaderGradient = Brush.linearGradient(
            listOf(Color(AppThemeOption.GREEN.containerHex), Color(AppThemeOption.GREEN.surfaceVariantHex))
        ),
    )
}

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
    val primaryMid = Color(themeOption.primaryMidHex)
    val deep = Color(themeOption.deepHex)
    val background = Color(themeOption.backgroundHex)
    val surface = Color(themeOption.surfaceHex)
    val surfaceVariant = Color(themeOption.surfaceVariantHex)
    val container = Color(themeOption.containerHex)
    val outline = Color(themeOption.outlineHex)
    val ink = Color(themeOption.inkHex)
    val inkSecondary = Color(themeOption.inkSecondaryHex)

    val colorScheme = lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = container,
        onPrimaryContainer = deep,
        secondary = primaryMid,
        onSecondary = Color.White,
        secondaryContainer = surfaceVariant,
        onSecondaryContainer = deep,
        tertiary = primaryMid,
        onTertiary = Color.White,
        tertiaryContainer = container,
        onTertiaryContainer = deep,
        background = background,
        onBackground = ink,
        surface = surface,
        onSurface = ink,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = inkSecondary,
        surfaceContainerLowest = surface,
        surfaceContainerLow = background,
        surfaceContainer = surfaceVariant,
        surfaceContainerHigh = container,
        surfaceContainerHighest = container,
        outline = outline,
        outlineVariant = outline.copy(alpha = 0.7f),
        error = Color(0xFF9E3A33),
        onError = Color.White,
        errorContainer = Color(0xFFF9E5E3),
        onErrorContainer = Color(0xFF6B1E18),
    )

    val extras = SalahThemeExtras(
        primaryMid = primaryMid,
        primaryDeep = deep,
        headerGradient = Brush.linearGradient(listOf(deep, primary, primaryMid)),
        softHeaderGradient = Brush.linearGradient(listOf(container, surfaceVariant, surface)),
    )

    CompositionLocalProvider(LocalSalahThemeExtras provides extras) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildAppTypography(isArabicScript),
            shapes = SalahShapes,
            content = content,
        )
    }
}
