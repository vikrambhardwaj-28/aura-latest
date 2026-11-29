package com.sakayori.music.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakayori.innertube.pages.HomePage

@Composable
fun TopBar(
    searchQuery: String,
    suggestions: List<String>,
    chips: List<HomePage.Chip>,
    selectedChip: HomePage.Chip?,
    canGoBack: Boolean,
    canGoForward: Boolean,
    accentColor: Color,
    searchFocusRequester: FocusRequester,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onChipClick: (HomePage.Chip) -> Unit,
    onRefreshClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .height(58.dp)
                .liquidGlass(
                    shape = RoundedCornerShape(16.dp),
                    tintColor = Color(0xFF0A0D16),
                    tintAlpha = 0.64f,
                    accentColor = accentColor,
                    accentGlowAlpha = 0.12f,
                    borderWidth = 0.9.dp,
                    highlightAlpha = 0.30f,
                )
                .padding(horizontal = 14.dp),
        ) {
            LiquidGlassCircleButton(
                onClick = { if (canGoBack) onBack() },
                accentColor = accentColor,
                size = 34.dp,
                modifier = Modifier.alpha(if (canGoBack) 1f else 0.38f),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            LiquidGlassCircleButton(
                onClick = { if (canGoForward) onForward() },
                accentColor = accentColor,
                size = 34.dp,
                modifier = Modifier.alpha(if (canGoForward) 1f else 0.38f),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Forward",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            // Liquid Glass Search Pill (decorationBox prevents cursor overlapping placeholder 'S')
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .width(300.dp)
                    .height(38.dp)
                    .liquidGlass(
                        shape = RoundedCornerShape(19.dp),
                        tintColor = Color(0xFF0E1320),
                        tintAlpha = 0.68f,
                        accentColor = accentColor,
                        accentGlowAlpha = 0.12f,
                        highlightAlpha = 0.34f,
                    )
                    .padding(horizontal = 14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = LiquidGlassTokens.TextSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                        cursorBrush = SolidColor(accentColor),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSubmitSearch(searchQuery) }),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(searchFocusRequester),
                        decorationBox = { innerTextField ->
                            Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.fillMaxWidth()) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search songs, artists...  ⌘K",
                                        color = LiquidGlassTokens.TextMuted,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(start = 2.dp),
                                    )
                                }
                                innerTextField()
                            }
                        },
                    )
                    if (searchQuery.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear",
                            tint = LiquidGlassTokens.TextSecondary,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { onSearchQueryChange("") },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            // Mood / Home filter chips with soft horizontal fade mask (never hard-clips text like 'Fe...')
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0.0f to Color.Black,
                                0.90f to Color.Black,
                                1.0f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                    .horizontalScroll(rememberScrollState())
                    .padding(end = 18.dp),
            ) {
                chips.forEach { chip ->
                    val selected = chip == selectedChip
                    Box(
                        modifier = Modifier
                            .liquidGlass(
                                shape = RoundedCornerShape(12.dp),
                                tintColor = if (selected) accentColor else Color(0xFF121726),
                                tintAlpha = if (selected) 0.30f else 0.56f,
                                accentColor = accentColor,
                                accentGlowAlpha = if (selected) 0.25f else 0.06f,
                                highlightAlpha = if (selected) 0.36f else 0.18f,
                            )
                            .clickable { onChipClick(chip) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = chip.title,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) Color.White else LiquidGlassTokens.TextSecondary,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            LiquidGlassCircleButton(
                onClick = onRefreshClick,
                accentColor = accentColor,
                size = 34.dp,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh",
                    tint = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(18.dp),
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            LiquidGlassCircleButton(
                onClick = onSettingsClick,
                accentColor = accentColor,
                size = 34.dp,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // Live search suggestions dropdown pill
        if (suggestions.isNotEmpty() && searchQuery.isNotBlank()) {
            Column(
                modifier = Modifier
                    .padding(start = 114.dp)
                    .width(340.dp)
                    .liquidGlass(
                        shape = RoundedCornerShape(16.dp),
                        tintColor = Color(0xFF0A0D16),
                        tintAlpha = 0.88f,
                        accentColor = accentColor,
                        accentGlowAlpha = 0.12f,
                    )
                    .padding(vertical = 6.dp),
            ) {
                suggestions.forEach { suggestion ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSubmitSearch(suggestion) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = LiquidGlassTokens.TextMuted,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = suggestion,
                            fontSize = 13.sp,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}
