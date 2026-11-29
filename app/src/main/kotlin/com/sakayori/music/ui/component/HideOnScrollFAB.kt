/**
 * Sakayori Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.sakayori.music.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sakayori.music.LocalPlayerAwareWindowInsets
import com.sakayori.music.R
import com.sakayori.music.ui.theme.liquidGlass
import com.sakayori.music.ui.utils.isScrollingUp

@Composable
private fun BoxScope.LiquidGlassFabColumn(
    visible: Boolean,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    onRecognitionClick: (() -> Unit)?,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { it },
        exit = slideOutVertically { it },
        modifier =
            Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current
                        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                ),
    ) {
        val accent = MaterialTheme.colorScheme.primary
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(16.dp),
        ) {
            if (onRecognitionClick != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .size(44.dp)
                            .liquidGlass(
                                shape = RoundedCornerShape(15.dp),
                                tintColor = Color(0xFF0D1019),
                                tintAlpha = 0.56f,
                                accentColor = accent,
                                accentGlowAlpha = 0.16f,
                                borderWidth = 0.95.dp,
                                highlightAlpha = 0.32f,
                                blurBackdrop = true,
                                blurRadius = 24.dp,
                            )
                            .clickable(onClick = onRecognitionClick),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.mic),
                        contentDescription = stringResource(R.string.recognize_music),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(58.dp)
                        .liquidGlass(
                            shape = RoundedCornerShape(19.dp),
                            tintColor = accent,
                            tintAlpha = 0.34f,
                            accentColor = accent,
                            accentGlowAlpha = 0.24f,
                            borderWidth = 1.05.dp,
                            highlightAlpha = 0.36f,
                            blurBackdrop = true,
                            blurRadius = 24.dp,
                        )
                        .clickable(onClick = onClick),
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
    }
}

@Composable
fun BoxScope.HideOnScrollFAB(
    visible: Boolean = true,
    lazyListState: LazyListState,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    onRecognitionClick: (() -> Unit)? = null,
) = LiquidGlassFabColumn(
    visible = visible && lazyListState.isScrollingUp(),
    icon = icon,
    onClick = onClick,
    onRecognitionClick = onRecognitionClick,
)

@Composable
fun BoxScope.HideOnScrollFAB(
    visible: Boolean = true,
    lazyListState: LazyGridState,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    onRecognitionClick: (() -> Unit)? = null,
) = LiquidGlassFabColumn(
    visible = visible && lazyListState.isScrollingUp(),
    icon = icon,
    onClick = onClick,
    onRecognitionClick = onRecognitionClick,
)

@Composable
fun BoxScope.HideOnScrollFAB(
    visible: Boolean = true,
    scrollState: ScrollState,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    onRecognitionClick: (() -> Unit)? = null,
) = LiquidGlassFabColumn(
    visible = visible && scrollState.isScrollingUp(),
    icon = icon,
    onClick = onClick,
    onRecognitionClick = onRecognitionClick,
)
