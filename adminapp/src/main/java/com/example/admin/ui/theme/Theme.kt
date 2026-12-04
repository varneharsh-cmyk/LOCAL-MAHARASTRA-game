package com.example.admin.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val AdminColorScheme =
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
fun LocalMaharashtraAdminTheme(content: @Composable () -> Unit) {
  MaterialTheme(colorScheme = AdminColorScheme, typography = AdminTypography, content = content)
}
