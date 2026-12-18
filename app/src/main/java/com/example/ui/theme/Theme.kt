package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val KhataLightColorScheme = lightColorScheme(
    primary = RoyalNavy,
    onPrimary = AmberGold,
    primaryContainer = BlueSurface,
    onPrimaryContainer = RoyalNavy,
    secondary = EmeraldPrimary,
    onSecondary = Color.White,
    secondaryContainer = EmeraldSurface,
    onSecondaryContainer = EmeraldDark,
    tertiary = RosePrimary,
    onTertiary = Color.White,
    tertiaryContainer = RoseSurface,
    onTertiaryContainer = RoseDark,
    background = SlateBackground,
    onBackground = SlateTextPrimary,
    surface = PureWhite,
    onSurface = SlateTextPrimary,
    surfaceVariant = SlateSurfaceAlt,
    onSurfaceVariant = SlateTextSecondary,
    outline = SlateInputBorder,
    outlineVariant = SlateBorder,
    error = RosePrimary,
    onError = Color.White,
)

@Composable
fun NepalBaburKhataTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = KhataLightColorScheme,
        typography = AppTypography,
        content = content,
    )
}
