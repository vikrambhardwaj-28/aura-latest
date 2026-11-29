package com.sakayori.music.desktop.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AuraBackground = LiquidGlassTokens.ObsidianVoid
val AuraSurface = LiquidGlassTokens.ObsidianSurface
val AuraCard = Color(0xFF121624)
val AuraAccent = LiquidGlassTokens.DefaultAccent
val AuraTextPrimary = LiquidGlassTokens.TextPrimary
val AuraTextSecondary = LiquidGlassTokens.TextSecondary
val AuraTextMuted = LiquidGlassTokens.TextMuted
val AuraBorder = Color.White.copy(alpha = 0.12f)

@Composable
fun AuraTheme(
    accentColor: Color = LiquidGlassTokens.DefaultAccent,
    content: @Composable () -> Unit,
) {
    val scheme = darkColorScheme(
        primary = accentColor,
        secondary = LiquidGlassTokens.CyanAccent,
        background = LiquidGlassTokens.ObsidianVoid,
        surface = LiquidGlassTokens.ObsidianSurface,
        surfaceVariant = LiquidGlassTokens.ObsidianElevated,
        onPrimary = Color.White,
        onBackground = LiquidGlassTokens.TextPrimary,
        onSurface = LiquidGlassTokens.TextPrimary,
        onSurfaceVariant = LiquidGlassTokens.TextSecondary,
        outlineVariant = AuraBorder,
    )
    MaterialTheme(
        colorScheme = scheme,
        content = content,
    )
}
