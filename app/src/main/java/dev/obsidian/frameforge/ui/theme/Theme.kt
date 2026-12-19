package dev.obsidian.frameforge.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val GameZColorScheme = darkColorScheme(
    primary = BurgundyGlow,
    onPrimary = PearlWhite,
    primaryContainer = BurgundyCore,
    onPrimaryContainer = PearlWhite,
    secondary = PearlSecondary,
    onSecondary = ObsidianVoid,
    secondaryContainer = GlassRaised,
    onSecondaryContainer = PearlWhite,
    tertiary = BurgundySpecular,
    onTertiary = PearlWhite,
    background = ObsidianVoid,
    onBackground = PearlWhite,
    surface = GlassSurfaceSolid,
    onSurface = PearlWhite,
    surfaceVariant = GlassRaised,
    onSurfaceVariant = PearlSecondary,
    outline = HairlineColor,
    outlineVariant = HairlineColor,
    error = StatusPeak,
    onError = PearlWhite,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = GlassSurfaceSolid,
    surfaceContainer = GlassSurfaceSolid,
    surfaceContainerHigh = GlassRaised,
    surfaceContainerHighest = GlassRaised
)

@Composable
fun GameZTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GameZColorScheme,
        typography = GameZTypography,
        content = content
    )
}
