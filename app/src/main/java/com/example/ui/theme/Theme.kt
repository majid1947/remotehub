package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val TvRemoteDarkColorScheme = darkColorScheme(
    primary = AmberPrimary,
    onPrimary = ObsidianBg,
    primaryContainer = WarmBannerBg,
    onPrimaryContainer = TextPrimary,
    secondary = SurfaceCardHover,
    onSecondary = TextPrimary,
    secondaryContainer = SurfaceCard,
    onSecondaryContainer = TextPrimary,
    tertiary = ConnectedGreen,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SurfaceCard,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianBgElevated,
    onSurfaceVariant = TextSecondary,
    outline = SurfaceBorder,
    outlineVariant = WarmBannerBorder,
    error = PowerCrimson,
    onError = TextPrimary,
    errorContainer = PowerCrimsonBg,
    onErrorContainer = PowerCrimson
)

val TvRemoteShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun TvRemoteTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TvRemoteDarkColorScheme,
        typography = TvRemoteTypography,
        shapes = TvRemoteShapes,
        content = content
    )
}
