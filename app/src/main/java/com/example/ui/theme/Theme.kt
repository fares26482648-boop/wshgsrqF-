package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = FbBlue,
    onPrimary = Color.White,
    primaryContainer = FbBlueSoft,
    onPrimaryContainer = FbBlueDark,
    secondary = AiCyan,
    onSecondary = Color.White,
    secondaryContainer = AiCyanSoft,
    onSecondaryContainer = Color(0xFF0E7490),
    tertiary = EmeraldSuccess,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceMuted,
    outline = LightOutline,
    error = RoseDanger,
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4593FF),
    onPrimary = Color(0xFF051933),
    primaryContainer = Color(0xFF143566),
    onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = Color(0xFF22D3EE),
    onSecondary = Color(0xFF042F3A),
    secondaryContainer = Color(0xFF0D3D4A),
    onSecondaryContainer = Color(0xFFBAF3FC),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF042B1E),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceMuted,
    outline = DarkOutline,
    error = Color(0xFFF87171),
    onError = Color(0xFF3A0A0A)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun FacebookAiManagerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    rtl: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val layoutDirection = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
