package com.sakayori.music.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakayori.music.desktop.network.AuraArtwork
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object LiquidGlassTokens {
    val ObsidianVoid = Color(0xFF020307)
    val ObsidianSurface = Color(0xFF090C14)
    val ObsidianElevated = Color(0xFF101522)
    val DefaultAccent = Color(0xFF8C6EFF)
    val CyanAccent = Color(0xFF60E0FF)
    val RoseAccent = Color(0xFFFF66B2)
    val TextPrimary = Color(0xFFF6F7FB)
    val TextSecondary = Color(0xFFA7B0C4)
    val TextMuted = Color(0xFF6D768B)
}

/**
 * Dynamic Black Liquid Backdrop with full-bleed blurred album artwork wash and
 * multi-zone animated color palette luminescence matching Android Aura Music.
 */
@Composable
fun DynamicBlackLiquidBackdrop(
    accentColor: Color,
    secondaryColor: Color = accentColor,
    tertiaryColor: Color = LiquidGlassTokens.CyanAccent,
    artworkUrl: String? = null,
    dynamicThemeEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 700),
    )
    val animatedSecondary by animateColorAsState(
        targetValue = secondaryColor,
        animationSpec = tween(durationMillis = 850),
    )
    val animatedTertiary by animateColorAsState(
        targetValue = tertiaryColor,
        animationSpec = tween(durationMillis = 900),
    )

    Box(modifier = modifier.fillMaxSize().background(LiquidGlassTokens.ObsidianVoid)) {
        if (dynamicThemeEnabled && !artworkUrl.isNullOrBlank()) {
            AuraArtwork(
                url = artworkUrl,
                highRes = false,
                shape = RectangleShape,
                accentColor = animatedAccent,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(110.dp)
                    .alpha(0.42f),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val veil = Brush.verticalGradient(
                        colors = listOf(
                            Color(0x9E04050B),
                            Color(0xAD030409),
                            Color(0xC2020307),
                        ),
                    )
                    val topGlow = Brush.radialGradient(
                        colors = listOf(
                            animatedAccent.copy(alpha = 0.36f),
                            animatedAccent.copy(alpha = 0.13f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.18f, size.height * 0.14f),
                        radius = size.maxDimension * 0.72f,
                    )
                    val bottomGlow = Brush.radialGradient(
                        colors = listOf(
                            animatedSecondary.copy(alpha = 0.28f),
                            animatedSecondary.copy(alpha = 0.08f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.84f, size.height * 0.86f),
                        radius = size.maxDimension * 0.68f,
                    )
                    val centerGlow = Brush.radialGradient(
                        colors = listOf(
                            animatedTertiary.copy(alpha = 0.18f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.56f, size.height * 0.44f),
                        radius = size.maxDimension * 0.56f,
                    )
                    onDrawBehind {
                        drawRect(veil)
                        drawRect(topGlow)
                        drawRect(bottomGlow)
                        drawRect(centerGlow)
                    }
                },
        )
    }
}

/**
 * Dynamic Black Liquid Glass surface modifier with adaptive album-tinted obsidian translucency,
 * internal accent sheen, top specular edge highlight, and crisp hairline border.
 */
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(18.dp),
    tintColor: Color = LiquidGlassTokens.ObsidianSurface,
    tintAlpha: Float = 0.52f,
    accentColor: Color = LiquidGlassTokens.DefaultAccent,
    accentGlowAlpha: Float = 0.18f,
    borderWidth: Dp = 1.0.dp,
    highlightAlpha: Float = 0.36f,
): Modifier = this
    .clip(shape)
    .drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val strokePx = borderWidth.toPx()
        val adaptiveTint = lerp(tintColor, accentColor, 0.12f)

        // Inner top caustic sheen + subtle bottom bounce highlight (Apple Liquid Glass refraction)
        val causticSheen = Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = highlightAlpha * 0.46f),
            0.16f to Color.White.copy(alpha = highlightAlpha * 0.12f),
            0.55f to Color.Transparent,
            1.0f to Color.White.copy(alpha = highlightAlpha * 0.14f),
        )
        val accentSheen = Brush.linearGradient(
            colors = listOf(
                accentColor.copy(alpha = accentGlowAlpha),
                Color.Transparent,
                accentColor.copy(alpha = accentGlowAlpha * 0.45f),
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
        // Specular 45-degree crystal rim (bright top-left catchlight fading softly across edges)
        val borderBrush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = (highlightAlpha + 0.20f).coerceAtMost(0.65f)),
                Color.White.copy(alpha = 0.11f),
                accentColor.copy(alpha = (accentGlowAlpha + 0.22f).coerceAtMost(0.48f)),
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )

        onDrawBehind {
            drawOutline(outline = outline, color = adaptiveTint.copy(alpha = tintAlpha))
            drawOutline(outline = outline, brush = causticSheen)
            if (accentGlowAlpha > 0f) {
                drawOutline(outline = outline, brush = accentSheen)
            }
            drawOutline(
                outline = outline,
                brush = borderBrush,
                style = Stroke(width = strokePx),
            )
        }
    }

fun Modifier.liquidGlassPill(
    tintColor: Color = Color(0xFF0E121E),
    tintAlpha: Float = 0.72f,
    accentColor: Color = LiquidGlassTokens.DefaultAccent,
    accentGlowAlpha: Float = 0.14f,
    highlightAlpha: Float = 0.30f,
): Modifier = liquidGlass(
    shape = CircleShape,
    tintColor = tintColor,
    tintAlpha = tintAlpha,
    accentColor = accentColor,
    accentGlowAlpha = accentGlowAlpha,
    borderWidth = 0.9.dp,
    highlightAlpha = highlightAlpha,
)

@Composable
fun LiquidGlassCircleButton(
    onClick: () -> Unit,
    accentColor: Color = LiquidGlassTokens.DefaultAccent,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .liquidGlassPill(accentColor = accentColor)
            .clickable(onClick = onClick),
    ) {
        content()
    }
}

/**
 * Exact Desktop counterpart of Android's cut-crystal Liquid Glass Aura Music Splash Screen.
 */
@Composable
fun AuraDesktopSplashScreen(
    onFinished: () -> Unit,
) {
    val reveal = remember { Animatable(0f) }
    val pulse = remember { Animatable(0f) }
    val shimmer = remember { Animatable(0f) }
    val exitAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        launch {
            reveal.animateTo(1f, tween(durationMillis = 900, easing = FastOutSlowInEasing))
        }
        launch {
            pulse.animateTo(1f, tween(durationMillis = 2850, easing = LinearEasing))
        }
        launch {
            delay(480)
            shimmer.animateTo(1f, tween(durationMillis = 1500, easing = FastOutSlowInEasing))
        }
        delay(2900)
        exitAlpha.animateTo(0f, tween(durationMillis = 450, easing = FastOutSlowInEasing))
        onFinished()
    }

    val infiniteTransition = rememberInfiniteTransition()
    val haloAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
    )

    val easedReveal = reveal.value
    val logoScale = 0.84f + 0.16f * easedReveal

    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(exitAlpha.value)
            .background(LiquidGlassTokens.ObsidianVoid)
            .drawBehind {
                val center = Offset(size.width * 0.5f, size.height * 0.45f)
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF7B5CFF).copy(alpha = 0.26f * easedReveal),
                            Color(0xFF42C2FF).copy(alpha = 0.10f * easedReveal),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = size.maxDimension * 0.52f,
                    ),
                )
            },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-24).dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(168.dp)
                    .scale(logoScale),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val baseRadius = size.minDimension * 0.36f

                    // Expanding acoustic ripples
                    for (i in 0..1) {
                        val phase = ((pulse.value + i * 0.5f) % 1f)
                        val r = baseRadius + phase * (size.minDimension * 0.20f)
                        val alpha = (1f - phase) * 0.28f * easedReveal
                        drawCircle(
                            color = Color(0xFF8C6EFF).copy(alpha = alpha),
                            radius = r,
                            center = center,
                            style = Stroke(width = 1.6f),
                        )
                    }

                    // Counter-rotating sweep halos
                    rotate(haloAngle, pivot = center) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                listOf(
                                    Color.Transparent,
                                    Color(0xFF60E0FF).copy(alpha = 0.55f * easedReveal),
                                    Color(0xFF8C6EFF).copy(alpha = 0.72f * easedReveal),
                                    Color.Transparent,
                                ),
                                center = center,
                            ),
                            radius = baseRadius * 1.18f,
                            center = center,
                            style = Stroke(width = 2.2f),
                        )
                    }
                    rotate(-haloAngle * 0.7f, pivot = center) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.16f * easedReveal),
                            radius = baseRadius * 1.07f,
                            center = center,
                            style = Stroke(
                                width = 1.1f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f),
                            ),
                        )
                    }
                }

                // Cut-Crystal Liquid Glass Squircle Tile
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(104.dp)
                        .liquidGlass(
                            shape = RoundedCornerShape(30.dp),
                            tintColor = Color(0xFF0A0D18),
                            tintAlpha = 0.80f,
                            accentColor = Color(0xFF8C6EFF),
                            accentGlowAlpha = 0.24f,
                            borderWidth = 1.3.dp,
                            highlightAlpha = 0.45f,
                        ),
                ) {
                    Canvas(modifier = Modifier.size(62.dp)) {
                        val w = size.width
                        val h = size.height
                        val notePath = Path().apply {
                            moveTo(w * 0.44f, h * 0.16f)
                            lineTo(w * 0.44f, h * 0.72f)
                            moveTo(w * 0.44f, h * 0.16f)
                            cubicTo(w * 0.72f, h * 0.20f, w * 0.76f, h * 0.42f, w * 0.62f, h * 0.48f)
                        }
                        drawPath(
                            path = notePath,
                            brush = Brush.linearGradient(
                                listOf(Color.White, Color(0xFFC3D8FF), Color(0xFFB39DFF)),
                            ),
                            style = Stroke(width = 6.2f, cap = StrokeCap.Round),
                        )
                        drawOval(
                            brush = Brush.linearGradient(
                                listOf(Color.White, Color(0xFFA7BFFF)),
                            ),
                            topLeft = Offset(w * 0.17f, h * 0.57f),
                            size = androidx.compose.ui.geometry.Size(w * 0.30f, h * 0.24f),
                        )
                        // Aura emission arcs
                        for (arc in 0..1) {
                            val r = w * (0.19f + arc * 0.13f)
                            drawArc(
                                color = Color(0xFF9C84FF).copy(alpha = 0.75f - arc * 0.25f),
                                startAngle = -42f,
                                sweepAngle = 84f,
                                useCenter = false,
                                topLeft = Offset(w * 0.50f - r, h * 0.48f - r),
                                size = androidx.compose.ui.geometry.Size(r * 2f, r * 2f),
                                style = Stroke(width = 3.0f, cap = StrokeCap.Round),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "Aura",
                style = TextStyle(
                    fontSize = 44.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.5.sp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White,
                            Color(0xFFD8D0FF),
                            Color(0xFF9DE6FF),
                        ),
                    ),
                ),
                modifier = Modifier.alpha(easedReveal),
            )
        }

        // Bottom signature pill matching Android SplashScreen
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp)
                .alpha(shimmer.value)
                .liquidGlassPill(
                    tintAlpha = 0.72f,
                    accentColor = Color(0xFF8C6EFF),
                    accentGlowAlpha = 0.16f,
                )
                .padding(horizontal = 20.dp, vertical = 9.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(Color(0xFF60E0FF), Color(0xFF8C6EFF)),
                            ),
                        ),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "AURA MUSIC  •  CRAFTED BY VIKRAM BHARDWAJ",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.0.sp,
                    color = Color.White.copy(alpha = 0.88f),
                )
            }
        }
    }
}

/**
 * Shared frosted modal dialog host that sits above the blurred main app layer.
 */
@Composable
fun LiquidGlassModalHost(
    visible: Boolean,
    onDismiss: () -> Unit,
    accentColor: Color,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(160)),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.34f))
                .clickable(onClick = onDismiss),
        ) {
            Box(
                modifier = Modifier
                    .clickable(enabled = false, onClick = {})
                    .liquidGlass(
                        shape = RoundedCornerShape(26.dp),
                        tintColor = Color(0xFF0A0D16),
                        tintAlpha = 0.82f,
                        accentColor = accentColor,
                        accentGlowAlpha = 0.14f,
                        borderWidth = 1.dp,
                        highlightAlpha = 0.36f,
                    ),
            ) {
                content()
            }
        }
    }
}
