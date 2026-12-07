package com.clotheme.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColors = lightColorScheme(
    primary = ObsidianInk,
    onPrimary = IvoryBackground,
    primaryContainer = ChampagneGoldLight,
    onPrimaryContainer = ObsidianInk,
    secondary = ChampagneGold,
    onSecondary = ObsidianInk,
    secondaryContainer = WarmStoneSurface,
    onSecondaryContainer = ObsidianInk,
    tertiary = TerracottaAccent,
    onTertiary = IvoryBackground,
    background = IvoryBackground,
    onBackground = ObsidianInk,
    surface = SoftAlabasterCard,
    onSurface = ObsidianInk,
    surfaceVariant = WarmStoneSurface,
    onSurfaceVariant = CharcoalMuted,
    outline = HairlineOutline,
    error = CrimsonError,
    onError = IvoryBackground,
)

private val DarkColors = darkColorScheme(
    primary = ChampagneGoldBright,
    onPrimary = NoirBackground,
    primaryContainer = NoirCard,
    onPrimaryContainer = CreamInk,
    secondary = ChampagneGold,
    onSecondary = NoirBackground,
    secondaryContainer = NoirSurface,
    onSecondaryContainer = CreamInk,
    tertiary = TerracottaAccent,
    onTertiary = CreamInk,
    background = NoirBackground,
    onBackground = CreamInk,
    surface = NoirSurface,
    onSurface = CreamInk,
    surfaceVariant = NoirCard,
    onSurfaceVariant = WarmTaupe,
    outline = NoirOutline,
    error = CrimsonError,
    onError = CreamInk,
)

@Composable
fun ClotheMeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = EditorialTypography,
        content = content,
    )
}
