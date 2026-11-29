/**
 * Sakayori Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.sakayori.music.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Luxury GPU-driven 120fps Liquid Glass Splash Screen.
 * All animation values are evaluated solely inside graphicsLayer and Canvas draw passes
 * so Compose composes once cleanly with zero frame drops.
 */
@Composable
fun SplashScreen(onSplashFinished: () -> Unit) {
    val enterProgress = remember { Animatable(0f) }
    val orbScaleProgress = remember { Animatable(0f) }
    val sweepProgress = remember { Animatable(0f) }
    val footerProgress = remember { Animatable(0f) }
    val ambientPhase = remember { Animatable(0f) }
    val barProgress = remember { Animatable(0f) }
    val exitProgress = remember { Animatable(0f) }

    var isFinishing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val appleEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val density = LocalDensity.current.density

    fun finishNow() {
        if (isFinishing) return
        isFinishing = true
        scope.launch {
            exitProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            )
            onSplashFinished()
        }
    }

    LaunchedEffect(Unit) {
        coroutineScope {
            launch {
                enterProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 560, easing = appleEase),
                )
            }
            launch {
                orbScaleProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 740, easing = appleEase),
                )
            }
            launch {
                delay(160L)
                footerProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 640, easing = appleEase),
                )
            }
            launch {
                delay(220L)
                sweepProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
                )
            }
            launch {
                ambientPhase.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 2050, easing = LinearEasing),
                )
            }
            launch {
                barProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 1850, easing = FastOutSlowInEasing),
                )
            }
        }
        finishNow()
    }

    val lensShape = RoundedCornerShape(36.dp)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF010103))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { finishNow() },
            )
            .graphicsLayer {
                val e = exitProgress.value
                alpha = 1f - e
                val s = 1f + 0.055f * e
                scaleX = s
                scaleY = s
            },
    ) {
        // 1. Deep Obsidian Liquid Stage + Acoustic Ripples + Dual Orbital Specular Halos
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.44f

            val enter = enterProgress.value
            val orbScale = orbScaleProgress.value
            val t = ambientPhase.value
            val phase = t * 2f * PI.toFloat()

            // Pitch-black obsidian gradient background
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF020409),
                        Color(0xFF010103),
                        Color(0xFF03040A),
                    ),
                ),
            )

            // Dual bi-tone ambient aurora glow behind the glass crystal
            val driftX = sin(phase) * w * 0.045f
            val driftY = cos(phase * 0.8f) * h * 0.02f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF3B82F6).copy(alpha = 0.20f * enter),
                        Color(0xFF6366F1).copy(alpha = 0.11f * enter),
                        Color.Transparent,
                    ),
                    center = Offset(cx + driftX, cy + driftY),
                    radius = w * 0.58f,
                ),
                center = Offset(cx + driftX, cy + driftY),
                radius = w * 0.58f,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFA243C).copy(alpha = 0.12f * enter),
                        Color(0xFF9F1239).copy(alpha = 0.05f * enter),
                        Color.Transparent,
                    ),
                    center = Offset(cx - driftX * 0.9f, cy + h * 0.04f),
                    radius = w * 0.44f,
                ),
                center = Offset(cx - driftX * 0.9f, cy + h * 0.04f),
                radius = w * 0.44f,
            )

            // Expanding soft acoustic glass ripples from center crystal
            for (rIndex in 0..1) {
                val rippleFrac = (t * 1.45f + rIndex * 0.5f) % 1f
                val rippleAlpha = sin(rippleFrac * PI.toFloat()) * 0.16f * enter
                val rippleRadius = w * (0.20f + rippleFrac * 0.32f)
                drawCircle(
                    color = Color.White.copy(alpha = rippleAlpha),
                    radius = rippleRadius,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }

            // Counter-rotating concentric specular catchlight rings
            val ringRadiusInner = w * (0.27f + 0.03f * orbScale)
            val ringRadiusOuter = w * (0.37f + 0.04f * orbScale)
            rotate(degrees = t * 90f, pivot = Offset(cx, cy)) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.30f * enter),
                            Color(0xFF93C5FD).copy(alpha = 0.14f * enter),
                            Color.Transparent,
                            Color.White.copy(alpha = 0.08f * enter),
                            Color.Transparent,
                        ),
                        center = Offset(cx, cy),
                    ),
                    radius = ringRadiusInner,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.1.dp.toPx()),
                )
            }
            rotate(degrees = -t * 54f, pivot = Offset(cx, cy)) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xFFFA243C).copy(alpha = 0.18f * enter),
                            Color.White.copy(alpha = 0.14f * enter),
                            Color.Transparent,
                        ),
                        center = Offset(cx, cy),
                    ),
                    radius = ringRadiusOuter,
                    center = Offset(cx, cy),
                    style = Stroke(width = 0.75.dp.toPx()),
                )
            }
        }

        // 2. Centerpiece: Thick Cut-Crystal Liquid Glass Lens + Clean "Aura" Wordmark ONLY
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(bottom = 36.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(116.dp)
                    .graphicsLayer {
                        val s = 0.84f + 0.16f * orbScaleProgress.value
                        val floatY = sin(ambientPhase.value * 2f * PI.toFloat()) * 3.5f * density
                        scaleX = s
                        scaleY = s
                        translationY = floatY
                        alpha = enterProgress.value
                    }
                    .clip(lensShape)
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF1F2940).copy(alpha = 0.64f),
                                Color(0xFF0A0D16).copy(alpha = 0.80f),
                                Color(0xFF171324).copy(alpha = 0.70f),
                            ),
                        ),
                        shape = lensShape,
                    )
                    .border(
                        width = 1.25.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.74f),
                                Color(0xFF93C5FD).copy(alpha = 0.30f),
                                Color(0xFFFA243C).copy(alpha = 0.18f),
                                Color.White.copy(alpha = 0.24f),
                            ),
                        ),
                        shape = lensShape,
                    ),
            ) {
                // Inner beveled depth catchlight rim
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.5.dp)
                        .clip(RoundedCornerShape(31.5.dp))
                        .border(
                            width = 0.65.dp,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.28f),
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.08f),
                                ),
                            ),
                            shape = RoundedCornerShape(31.5.dp),
                        ),
                )

                // Diagonal Specular Light Sweep gliding across crystal surface
                Box(
                    modifier = Modifier
                        .size(width = 76.dp, height = 170.dp)
                        .graphicsLayer {
                            val sw = sweepProgress.value
                            translationX = (-120f + sw * 240f) * density
                            rotationZ = 24f
                            alpha = if (sw in 0.02f..0.98f) 0.48f * sin(sw * PI.toFloat()) else 0f
                        }
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.70f),
                                    Color.Transparent,
                                ),
                            ),
                        ),
                )

                // Pure white 5-bar harmonic soundwave inside crystal orb
                Canvas(modifier = Modifier.size(46.dp)) {
                    val barCount = 5
                    val barW = size.width / (barCount * 2.15f)
                    val totalW = barCount * barW + (barCount - 1) * (barW * 1.15f)
                    val startX = (size.width - totalW) / 2f + barW * 0.5f
                    val midY = size.height / 2f
                    val phase = ambientPhase.value * 4.4f * PI.toFloat()
                    val enter = enterProgress.value

                    for (i in 0 until barCount) {
                        val contour = when (i) {
                            0, 4 -> 0.42f
                            1, 3 -> 0.74f
                            else -> 1.0f
                        }
                        val wave = contour * (0.68f + 0.32f * abs(sin(phase + i * 0.78f)))
                        val halfH = (size.height * 0.42f) * wave * enter
                        val x = startX + i * (barW * 2.15f)
                        drawLine(
                            color = Color.White,
                            start = Offset(x, midY - halfH),
                            end = Offset(x, midY + halfH),
                            strokeWidth = barW,
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(26.dp))

            // Clean standalone "Aura" wordmark (nothing directly beneath it)
            Text(
                text = "Aura",
                color = Color.White,
                fontSize = 38.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.8).sp,
                modifier = Modifier.graphicsLayer {
                    val e = enterProgress.value
                    translationY = (14f * density) * (1f - e)
                    val s = 0.94f + 0.06f * e
                    scaleX = s
                    scaleY = s
                    alpha = e
                },
            )
        }

        // 3. Bottom Professional Signature Reveal + Liquid Shimmer Bar
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(horizontal = 24.dp, vertical = 28.dp),
        ) {
            // Smooth center-to-edge hairline progress bar
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(2.5.dp)
                    .graphicsLayer { alpha = enterProgress.value * 0.85f }
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            scaleX = barProgress.value.coerceIn(0.02f, 1f)
                        }
                        .background(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.65f),
                                    Color.White,
                                ),
                            ),
                            shape = CircleShape,
                        ),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Animated professional editorial footer pill + metallic sheen
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .graphicsLayer {
                        val f = footerProgress.value
                        translationY = (16f * density) * (1f - f)
                        alpha = f
                    }
                    .clip(CircleShape)
                    .background(Color(0xFF0A0D16).copy(alpha = 0.54f), CircleShape)
                    .border(
                        width = 0.8.dp,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.10f),
                                Color.White.copy(alpha = 0.34f),
                                Color.White.copy(alpha = 0.10f),
                            ),
                        ),
                        shape = CircleShape,
                    )
                    .padding(horizontal = 16.dp, vertical = 7.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFA243C)),
                    )
                    Text(
                        text = "AURA MUSIC  •  CRAFTED BY VIKRAM BHARDWAJ",
                        color = Color.White.copy(alpha = 0.86f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.6.sp,
                    )
                }
            }
        }
    }
}
