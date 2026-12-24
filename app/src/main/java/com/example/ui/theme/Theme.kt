package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

data class AuraThemeColors(
    val background: Color,
    val cardSurface: Color,
    val cardSurfaceElevated: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val borderSubtle: Color,
    val activePill: Color,
    val primaryPurple: Color,
    val primaryPurpleGlow: Color,
    val neonCyan: Color,
    val neonPink: Color,
    val losslessGold: Color
)

val DarkAuraThemeColors = AuraThemeColors(
    background = DarkAmoledBackground,
    cardSurface = DarkCardSurface,
    cardSurfaceElevated = DarkCardSurfaceElevated,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    textMuted = DarkTextMuted,
    borderSubtle = DarkBorderSubtle,
    activePill = DarkActivePillColor,
    primaryPurple = StaticPrimaryPurple,
    primaryPurpleGlow = StaticPrimaryPurpleGlow,
    neonCyan = StaticNeonCyan,
    neonPink = StaticNeonPink,
    losslessGold = StaticLosslessGold
)

val CuteLightPurpleThemeColors = AuraThemeColors(
    background = Color(0xFFEBF2EC), // Soft soothing eye-friendly sage-tea pastel tint (no stark white)
    cardSurface = Color(0xFFF4FAF5), // Gentle soothing mint-ivory card surface
    cardSurfaceElevated = Color(0xFFDCEEE1), // Soft pastel sage container
    textPrimary = Color(0xFF1E2B22), // Soft dark forest charcoal for optimal eye-friendly readability
    textSecondary = Color(0xFF4A6051), // Gentle sage slate
    textMuted = Color(0xFF7E9484), // Muted soft teal grey
    borderSubtle = Color(0xFFCFE3D4), // Soft pastel green-border
    activePill = Color(0xFFCDE8D5), // Soothing active pill
    primaryPurple = Color(0xFF059669), // Gentle soothing emerald accent
    primaryPurpleGlow = Color(0xFF047857), // Deep emerald glow
    neonCyan = Color(0xFF0284C7), // Gentle sky blue
    neonPink = Color(0xFFDB2777), // Gentle rose
    losslessGold = Color(0xFFD97706) // Soft warm gold
)

val LocalAuraThemeColors = staticCompositionLocalOf { DarkAuraThemeColors }

val AmoledBackground: Color @Composable @ReadOnlyComposable get() = LocalAuraThemeColors.current.background
val CardSurface: Color @Composable @ReadOnlyComposable get() = LocalAuraThemeColors.current.cardSurface
val CardSurfaceElevated: Color @Composable @ReadOnlyComposable get() = LocalAuraThemeColors.current.cardSurfaceElevated
val TextPrimary: Color @Composable @ReadOnlyComposable get() = LocalAuraThemeColors.current.textPrimary
val TextSecondary: Color @Composable @ReadOnlyComposable get() = LocalAuraThemeColors.current.textSecondary
val TextMuted: Color @Composable @ReadOnlyComposable get() = LocalAuraThemeColors.current.textMuted
val BorderSubtle: Color @Composable @ReadOnlyComposable get() = LocalAuraThemeColors.current.borderSubtle
val ActivePillColor: Color @Composable @ReadOnlyComposable get() = LocalAuraThemeColors.current.activePill

val PrimaryPurple: Color @Composable @ReadOnlyComposable get() = LocalAuraThemeColors.current.primaryPurple
val PrimaryPurpleGlow: Color @Composable @ReadOnlyComposable get() = LocalAuraThemeColors.current.primaryPurpleGlow
val NeonCyan: Color @Composable @ReadOnlyComposable get() = LocalAuraThemeColors.current.neonCyan
val NeonPink: Color @Composable @ReadOnlyComposable get() = LocalAuraThemeColors.current.neonPink
val LosslessGold: Color @Composable @ReadOnlyComposable get() = LocalAuraThemeColors.current.losslessGold

@Composable
fun AuraAudioTheme(
    isLightTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val auraColors = if (isLightTheme) CuteLightPurpleThemeColors else DarkAuraThemeColors

    val colorScheme = if (isLightTheme) {
        lightColorScheme(
            primary = auraColors.primaryPurple,
            onPrimary = Color.White,
            primaryContainer = auraColors.cardSurfaceElevated,
            onPrimaryContainer = auraColors.textPrimary,
            secondary = auraColors.neonCyan,
            onSecondary = Color.White,
            tertiary = auraColors.losslessGold,
            background = auraColors.background,
            onBackground = auraColors.textPrimary,
            surface = auraColors.cardSurface,
            onSurface = auraColors.textPrimary,
            surfaceVariant = auraColors.cardSurfaceElevated,
            onSurfaceVariant = auraColors.textSecondary,
            outline = auraColors.borderSubtle
        )
    } else {
        darkColorScheme(
            primary = auraColors.primaryPurple,
            onPrimary = auraColors.textPrimary,
            primaryContainer = auraColors.activePill,
            onPrimaryContainer = auraColors.primaryPurpleGlow,
            secondary = auraColors.neonCyan,
            onSecondary = auraColors.textPrimary,
            tertiary = auraColors.losslessGold,
            background = auraColors.background,
            onBackground = auraColors.textPrimary,
            surface = auraColors.cardSurface,
            onSurface = auraColors.textPrimary,
            surfaceVariant = auraColors.cardSurfaceElevated,
            onSurfaceVariant = auraColors.textSecondary,
            outline = auraColors.borderSubtle
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = auraColors.background.toArgb()
            window.navigationBarColor = auraColors.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = isLightTheme
        }
    }

    CompositionLocalProvider(LocalAuraThemeColors provides auraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
