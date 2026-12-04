package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val RoyalCasinoColorScheme =
  darkColorScheme(
    primary = RoyalGold,
    onPrimary = RoyalVelvetBlack,
    primaryContainer = EmeraldFelt,
    onPrimaryContainer = GoldBright,
    secondary = EmeraldBright,
    onSecondary = RoyalVelvetBlack,
    secondaryContainer = VelvetElevated,
    onSecondaryContainer = CreamText,
    tertiary = CrimsonBright,
    onTertiary = CreamText,
    background = RoyalVelvetBlack,
    onBackground = CreamText,
    surface = VelvetSurface,
    onSurface = CreamText,
    surfaceVariant = VelvetCard,
    onSurfaceVariant = MutedGoldText,
    outline = GoldDeep,
    outlineVariant = SlateBorder,
  )

@Composable
fun LocalMaharashtraTheme(content: @Composable () -> Unit) {
  MaterialTheme(colorScheme = RoyalCasinoColorScheme, typography = AppTypography, content = content)
}
