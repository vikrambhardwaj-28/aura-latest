package com.sakayori.music.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakayori.music.desktop.model.LocalPlaylist
import com.sakayori.music.desktop.model.NavigationTab

@Composable
fun Sidebar(
    currentTab: NavigationTab,
    isDetailActive: Boolean,
    likedCount: Int,
    downloadedCount: Int,
    playlists: List<LocalPlaylist>,
    accentColor: Color,
    onTabSelected: (NavigationTab) -> Unit,
    onLikedClick: () -> Unit,
    onDownloadedClick: () -> Unit,
    onCreatePlaylist: () -> Unit,
    onPlaylistSelected: (LocalPlaylist) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(244.dp)
            .fillMaxHeight()
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
            .liquidGlass(
                shape = RoundedCornerShape(22.dp),
                tintColor = Color(0xFF070A12),
                tintAlpha = 0.72f,
                accentColor = accentColor,
                accentGlowAlpha = 0.11f,
                borderWidth = 0.9.dp,
                highlightAlpha = 0.28f,
            )
            .padding(horizontal = 14.dp)
            .padding(
                top = if (System.getProperty("os.name").orEmpty().lowercase().contains("mac")) 34.dp else 16.dp,
                bottom = 14.dp,
            )
            .verticalScroll(rememberScrollState()),
    ) {
        // Brand Header (clean standalone Aura Music branding)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .liquidGlass(
                        shape = RoundedCornerShape(12.dp),
                        tintColor = Color(0xFF0E1322),
                        tintAlpha = 0.88f,
                        accentColor = accentColor,
                        accentGlowAlpha = 0.28f,
                        highlightAlpha = 0.46f,
                    ),
            ) {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val w = size.width
                    val h = size.height
                    val stem = Path().apply {
                        moveTo(w * 0.48f, h * 0.16f)
                        lineTo(w * 0.48f, h * 0.72f)
                        moveTo(w * 0.48f, h * 0.16f)
                        cubicTo(w * 0.78f, h * 0.20f, w * 0.80f, h * 0.42f, w * 0.64f, h * 0.48f)
                    }
                    drawPath(
                        stem,
                        brush = Brush.linearGradient(listOf(Color.White, accentColor)),
                        style = Stroke(width = 2.6f, cap = StrokeCap.Round),
                    )
                    drawOval(
                        color = Color.White,
                        topLeft = Offset(w * 0.18f, h * 0.56f),
                        size = androidx.compose.ui.geometry.Size(w * 0.32f, h * 0.26f),
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Aura Music",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        SectionLabel("DISCOVER")
        SidebarNavButton(
            icon = Icons.Rounded.Home,
            label = "Home",
            selected = !isDetailActive && currentTab == NavigationTab.HOME,
            accentColor = accentColor,
            onClick = { onTabSelected(NavigationTab.HOME) },
        )
        SidebarNavButton(
            icon = Icons.Rounded.Search,
            label = "Search",
            selected = !isDetailActive && currentTab == NavigationTab.SEARCH,
            accentColor = accentColor,
            onClick = { onTabSelected(NavigationTab.SEARCH) },
        )
        SidebarNavButton(
            icon = Icons.Rounded.Explore,
            label = "Explore",
            selected = !isDetailActive && currentTab == NavigationTab.EXPLORE,
            accentColor = accentColor,
            onClick = { onTabSelected(NavigationTab.EXPLORE) },
        )

        Spacer(modifier = Modifier.height(18.dp))

        SectionLabel("LIBRARY")
        SidebarNavButton(
            icon = Icons.Rounded.LibraryMusic,
            label = "Your Library",
            selected = !isDetailActive && currentTab == NavigationTab.LIBRARY,
            accentColor = accentColor,
            onClick = { onTabSelected(NavigationTab.LIBRARY) },
        )
        SidebarNavButton(
            icon = Icons.Rounded.Favorite,
            label = if (likedCount > 0) "Liked Songs ($likedCount)" else "Liked Songs",
            selected = false,
            accentColor = accentColor,
            onClick = onLikedClick,
        )
        SidebarNavButton(
            icon = Icons.Rounded.DownloadDone,
            label = if (downloadedCount > 0) "Downloaded ($downloadedCount)" else "Downloaded",
            selected = false,
            accentColor = accentColor,
            onClick = onDownloadedClick,
        )

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text(
                text = "PLAYLISTS",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                color = LiquidGlassTokens.TextMuted,
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable(onClick = onCreatePlaylist),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "New Playlist",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (playlists.isEmpty()) {
            Text(
                text = "Tap + to create a playlist",
                fontSize = 12.sp,
                color = LiquidGlassTokens.TextMuted,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        } else {
            playlists.forEach { playlist ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onPlaylistSelected(playlist) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        contentDescription = null,
                        tint = accentColor.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = playlist.name,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.90f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${playlist.songs.size} tracks",
                            fontSize = 10.sp,
                            color = LiquidGlassTokens.TextMuted,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .liquidGlass(
                    shape = RoundedCornerShape(14.dp),
                    tintAlpha = 0.45f,
                    accentColor = accentColor,
                    accentGlowAlpha = 0.08f,
                    highlightAlpha = 0.16f,
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Column {
                Text(
                    text = "Aura Music",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
                Text(
                    text = "Crafted by Vikram Bhardwaj",
                    fontSize = 10.sp,
                    color = LiquidGlassTokens.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp,
        color = LiquidGlassTokens.TextMuted,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun SidebarNavButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val bgModifier = if (selected) {
        Modifier.liquidGlass(
            shape = RoundedCornerShape(12.dp),
            tintColor = accentColor,
            tintAlpha = 0.18f,
            accentColor = accentColor,
            accentGlowAlpha = 0.22f,
            highlightAlpha = 0.34f,
        )
    } else {
        Modifier.clip(RoundedCornerShape(12.dp))
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .then(bgModifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) Color.White else LiquidGlassTokens.TextSecondary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color.White else LiquidGlassTokens.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
