/**
 * Sakayori Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.sakayori.music.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.cos
import kotlin.math.sin

val LocalLiquidHazeState = staticCompositionLocalOf<HazeState?> { null }

object LiquidGlassTokens {
    val ObsidianVoid = Color(0xFF020204)
    val ObsidianSurface = Color(0xFF0A0C12)
    val ObsidianElevated = Color(0xFF11141E)
    val ObsidianDialog = Color(0xFF0D0F17)

    val CrimsonAccent = Color(0xFFFA2D48)
    val VioletAccent = Color(0xFF7C3AED)
    val CyanAccent = Color(0xFF06B6D4)

    val SpecularTop = Color.White.copy(alpha = 0.24f)
    val SpecularMid = Color.White.copy(alpha = 0.06f)
    val BorderTopLeft = Color.White.copy(alpha = 0.42f)
    val BorderBottomRight = Color.White.copy(alpha = 0.08f)
}

/**
 * High-performance Dynamic Black + subtle Liquid Glass ambient canvas.
 * Smoothly shifts orb colors when the active track changes without running a
 * continuous background ticker that would re-trigger full-screen Haze blurs at 120Hz.
 */
@Composable
fun DynamicBlackLiquidBackdrop(
    accentColor: Color,
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
) {
    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 700),
        label = "liquidBackdropAccent",
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(LiquidGlassTokens.ObsidianVoid),
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Deep base vertical vignette
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF07080E),
                    LiquidGlassTokens.ObsidianVoid,
                    Color(0xFF04050A),
                ),
            ),
        )

        // Primary dynamic color orb (upper-left)
        val orb1Center = Offset(x = w * 0.28f, y = h * 0.17f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    animatedAccent.copy(alpha = 0.22f * intensity),
                    animatedAccent.copy(alpha = 0.06f * intensity),
                    Color.Transparent,
                ),
                center = orb1Center,
                radius = w * 0.85f,
            ),
            center = orb1Center,
            radius = w * 0.85f,
        )

        // Secondary cool liquid-glass harmonic orb (mid-right)
        val orb2Center = Offset(x = w * 0.84f, y = h * 0.48f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    LiquidGlassTokens.VioletAccent.copy(alpha = 0.13f * intensity),
                    LiquidGlassTokens.CyanAccent.copy(alpha = 0.05f * intensity),
                    Color.Transparent,
                ),
                center = orb2Center,
                radius = w * 0.78f,
            ),
            center = orb2Center,
            radius = w * 0.78f,
        )

        // Lower dock ambient reflection orb (makes floating mini-player & nav bar refract)
        val orb3Center = Offset(x = w * 0.46f, y = h * 0.90f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    animatedAccent.copy(alpha = 0.13f * intensity),
                    Color(0xFF0E172A).copy(alpha = 0.11f * intensity),
                    Color.Transparent,
                ),
                center = orb3Center,
                radius = w * 0.72f,
            ),
            center = orb3Center,
            radius = w * 0.72f,
        )
    }
}

/**
 * Dynamic Black Liquid Glass surface modifier with multi-layered specular sheen,
 * directional glass edge refraction, and optional live Haze backdrop blur for
 * content passing behind the panel.
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    tintColor: Color = LiquidGlassTokens.ObsidianSurface,
    tintAlpha: Float = 0.68f,
    accentColor: Color = Color.White,
    accentGlowAlpha: Float = 0.08f,
    borderWidth: Dp = 0.85.dp,
    highlightAlpha: Float = 0.24f,
    blurBackdrop: Boolean = false,
    blurRadius: Dp = 24.dp,
): Modifier {
    val hazeState = if (blurBackdrop) LocalLiquidHazeState.current else null
    val effectiveTintAlpha = if (hazeState != null) tintAlpha.coerceAtMost(0.56f) else tintAlpha

    val base = this.clip(shape)
    val blurred = if (hazeState != null) {
        base.hazeEffect(
            state = hazeState,
            style = HazeStyle(
                backgroundColor = tintColor.copy(alpha = 0.88f),
                tint = HazeTint(color = tintColor.copy(alpha = effectiveTintAlpha)),
                blurRadius = blurRadius.coerceAtMost(16.dp),
                noiseFactor = 0f,
                fallbackTint = HazeTint(color = tintColor.copy(alpha = 0.84f)),
            ),
        )
    } else {
        base.background(tintColor.copy(alpha = tintAlpha), shape)
    }

    return blurred
        // Diagonal liquid caustic sheen + subtle dynamic tint
        .background(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = highlightAlpha * 0.72f),
                    accentColor.copy(alpha = accentGlowAlpha),
                    Color.Transparent,
                    Color.White.copy(alpha = highlightAlpha * 0.16f),
                ),
            ),
            shape = shape,
        )
        // Specular glass edge refraction border
        .border(
            width = borderWidth,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = (highlightAlpha * 1.75f).coerceAtMost(0.58f)),
                    accentColor.copy(alpha = (accentGlowAlpha * 2.2f).coerceAtMost(0.34f)),
                    LiquidGlassTokens.BorderBottomRight,
                ),
            ),
            shape = shape,
        )
}

@Composable
fun Modifier.liquidGlassPill(
    shape: Shape,
    accentColor: Color = LiquidGlassTokens.CrimsonAccent,
    isSelected: Boolean = false,
    blurBackdrop: Boolean = false,
): Modifier = liquidGlass(
    shape = shape,
    tintColor = if (isSelected) accentColor else Color(0xFF0C0E15),
    tintAlpha = if (isSelected) 0.26f else 0.74f,
    accentColor = if (isSelected) accentColor else Color.White,
    accentGlowAlpha = if (isSelected) 0.18f else 0.06f,
    borderWidth = if (isSelected) 1.dp else 0.85.dp,
    highlightAlpha = if (isSelected) 0.30f else 0.20f,
    blurBackdrop = blurBackdrop,
)

/**
 * Floating Dynamic Black Liquid Glass Top App Bar matching the Home header and
 * MiniPlayer horizontal width (`12.dp` side margin, `500.dp` in tablet landscape,
 * `16.dp` corner radius).
 */
@Composable
fun LiquidGlassTopAppBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    transparentOnly: Boolean = false,
    pureBlack: Boolean = false,
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val containerSize = LocalWindowInfo.current.containerSize
    val screenWidthDp = with(density) { containerSize.width.toDp() }
    val isTabletLandscape =
        configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE &&
            screenWidthDp >= 600.dp

    val topScrimBrush =
        Brush.verticalGradient(
            colors = listOf(
                Color.Black.copy(alpha = if (transparentOnly) 0.44f else 0.64f),
                Color.Transparent,
            ),
        )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .background(topScrimBrush)
            .windowInsetsPadding(
                WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        val barWidthModifier =
            if (isTabletLandscape) Modifier.width(500.dp) else Modifier.fillMaxWidth()

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = barWidthModifier
                .height(54.dp)
                .then(
                    if (transparentOnly) {
                        Modifier
                    } else {
                        Modifier.liquidGlass(
                            shape = RoundedCornerShape(16.dp),
                            tintColor = if (pureBlack) Color(0xFF040407) else Color(0xFF0A0C13),
                            tintAlpha = 0.60f,
                            accentColor = MaterialTheme.colorScheme.primary,
                            accentGlowAlpha = 0.14f,
                            borderWidth = 1.dp,
                            highlightAlpha = 0.34f,
                            blurBackdrop = false,
                        )
                    },
                )
                .padding(horizontal = 6.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                navigationIcon()
                Spacer(modifier = Modifier.width(4.dp))
                Box(modifier = Modifier.weight(1f)) {
                    ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(color = Color.White)) {
                        title()
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                    content = actions,
                )
            }
        }
    }
}

/**
 * Circular Liquid Glass action button for playlist/album/artist headers.
 */
@Composable
fun LiquidGlassCircleActionButton(
    icon: Int,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 50.dp,
    iconSize: Dp = 22.dp,
    iconTint: Color = Color.White,
    tintColor: Color = Color(0xFF10131C),
    tintAlpha: Float = 0.44f,
    accentColor: Color = Color.White,
    accentGlowAlpha: Float = 0.12f,
    borderWidth: Dp = 0.95.dp,
    highlightAlpha: Float = 0.34f,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .liquidGlass(
                shape = CircleShape,
                tintColor = tintColor,
                tintAlpha = tintAlpha,
                accentColor = accentColor,
                accentGlowAlpha = accentGlowAlpha,
                borderWidth = borderWidth,
                highlightAlpha = highlightAlpha,
            )
            .clickable(onClick = onClick),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Tracks active modal dialogs / overlays that render outside MainActivity's explicit sheet state
 * so the underlying app interface softens with a real backdrop blur whenever any panel is open.
 */
object ModalBackdropBlurRegistry {
    var activeDialogCount by mutableIntStateOf(0)
}

@Composable
fun RegisterModalBackdropBlur() {
    DisposableEffect(Unit) {
        ModalBackdropBlurRegistry.activeDialogCount++
        onDispose {
            ModalBackdropBlurRegistry.activeDialogCount =
                (ModalBackdropBlurRegistry.activeDialogCount - 1).coerceAtLeast(0)
        }
    }
}
