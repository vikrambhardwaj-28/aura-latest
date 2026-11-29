package com.sakayori.music.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.sakayori.music.desktop.model.RepeatMode
import com.sakayori.music.desktop.model.formatDuration
import com.sakayori.music.desktop.network.ArtworkPalette
import com.sakayori.music.desktop.network.AuraArtwork
import com.sakayori.music.desktop.network.AuraImageCache
import com.sakayori.music.desktop.player.DesktopAudioPlayer
import kotlin.math.abs

/**
 * Slim hairline Apple Music style slider with crisp white dot thumb & smooth scrub/tap.
 */
@Composable
fun AppleSlimSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: ((Float) -> Unit)? = null,
    activeColor: Color = Color.White.copy(alpha = 0.92f),
    inactiveColor: Color = Color.White.copy(alpha = 0.24f),
    showThumb: Boolean = true,
) {
    val clamped = value.coerceIn(0f, 1f)
    var widthPx by remember { mutableStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)
    val thumbRadiusDp by animateFloatAsState(if (isDragging) 7.5f else 5.5f, tween(140))

    Canvas(
        modifier = modifier
            .height(24.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    isDragging = true
                    var latestFrac = (down.position.x / widthPx).coerceIn(0f, 1f)
                    latestOnValueChange(latestFrac)
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (change.pressed) {
                            change.consume()
                            latestFrac = (change.position.x / widthPx).coerceIn(0f, 1f)
                            latestOnValueChange(latestFrac)
                        }
                    } while (event.changes.any { it.pressed })
                    isDragging = false
                    latestOnValueChangeFinished?.invoke(latestFrac)
                }
            },
    ) {
        val trackHeight = 4.dp.toPx()
        val cy = size.height / 2f
        val top = cy - trackHeight / 2f
        val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)

        drawRoundRect(
            color = inactiveColor,
            topLeft = Offset(0f, top),
            size = Size(size.width, trackHeight),
            cornerRadius = radius,
        )
        val fillW = (size.width * clamped).coerceIn(0f, size.width)
        if (fillW > 0f) {
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(0f, top),
                size = Size(fillW, trackHeight),
                cornerRadius = radius,
            )
        }
        if (showThumb) {
            val thumbR = thumbRadiusDp.dp.toPx()
            val cx = fillW.coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR))
            drawCircle(
                color = Color.White,
                radius = thumbR,
                center = Offset(cx, cy),
            )
        }
    }
}

/**
 * Apple Music / Apple Sing Full-Screen Player:
 * - Split layout when lyrics are shown & available
 * - Clean centered single-column artwork + controls (matching Apple Music's centered full-screen view)
 *   whenever the user toggles lyrics off OR when no lyrics exist for the track.
 */
@Composable
fun LyricsView(
    player: DesktopAudioPlayer,
    isLiked: Boolean,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    showLyrics: Boolean,
    accentColor: Color,
    onToggleShowLyrics: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleDownload: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val song = player.currentSong
    val lyrics = player.lyricsLines
    val listState = rememberLazyListState()

    var palette by remember {
        mutableStateOf(ArtworkPalette(accentColor, accentColor.copy(alpha = 0.8f), Color(0xFF1F1612)))
    }
    LaunchedEffect(song?.thumbnailUrl, accentColor) {
        palette = AuraImageCache.extractPalette(song?.thumbnailUrl, accentColor)
    }

    val topGlow by animateColorAsState(palette.secondary, tween(700))
    val midGlow by animateColorAsState(palette.primary, tween(700))
    val bottomGlow by animateColorAsState(palette.tertiary, tween(700))

    val hasLyricsOrLoading = player.isLyricsLoading || lyrics.isNotEmpty()
    val showLyricsSplit = showLyrics && hasLyricsOrLoading

    val isSyncedLyrics = lyrics.any { it.timestampMs > 0L || it.timestampSeconds > 0 }
    val currentIdx = if (isSyncedLyrics) {
        lyrics.indexOfLast { line -> player.currentPositionSeconds >= line.timestampSeconds }
    } else {
        -1
    }

    LaunchedEffect(currentIdx, showLyricsSplit) {
        if (showLyricsSplit && currentIdx >= 0 && lyrics.size > 3) {
            listState.animateScrollToItem((currentIdx - 2).coerceAtLeast(0))
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B0D))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        val artSize = min(410.dp, (maxHeight - 290.dp).coerceAtLeast(290.dp))

        if (!song?.thumbnailUrl.isNullOrBlank()) {
            AuraArtwork(
                url = song.thumbnailUrl,
                highRes = true,
                shape = RoundedCornerShape(0.dp),
                accentColor = accentColor,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(115.dp)
                    .alpha(0.74f),
            )
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(Color(0x4A050608))
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(topGlow.copy(alpha = 0.56f), topGlow.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(size.width * 0.48f, size.height * 0.22f),
                    radius = size.maxDimension * 0.68f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(midGlow.copy(alpha = 0.36f), Color.Transparent),
                    center = Offset(size.width * 0.80f, size.height * 0.55f),
                    radius = size.maxDimension * 0.64f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(bottomGlow.copy(alpha = 0.40f), Color.Transparent),
                    center = Offset(size.width * 0.20f, size.height * 0.86f),
                    radius = size.maxDimension * 0.62f,
                ),
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x24000000), Color.Transparent, Color(0x52000000)),
                ),
            )
        }

        // Top-left Apple frosted capsule pill: [ × | Lyrics Toggle ] below traffic lights
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopStart)
                .zIndex(2f)
                .padding(start = 24.dp, top = 36.dp)
                .liquidGlassPill(
                    tintColor = Color(0xFF0E121B),
                    tintAlpha = 0.54f,
                    accentColor = accentColor,
                    accentGlowAlpha = 0.08f,
                    highlightAlpha = 0.34f,
                )
                .padding(horizontal = 6.dp, vertical = 4.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
            if (hasLyricsOrLoading) {
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (showLyrics) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                        .clickable(onClick = onToggleShowLyrics),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = if (showLyrics) "Hide Lyrics" else "Show Lyrics",
                        tint = if (showLyrics) Color.White else Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        // Centered single-column when Lyrics are hidden/unavailable; two-column split when active
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (showLyricsSplit) Arrangement.Start else Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = if (showLyricsSplit) 64.dp else 40.dp,
                    end = if (showLyricsSplit) 56.dp else 40.dp,
                    top = 84.dp,
                    bottom = 28.dp,
                ),
        ) {
            // Player Column (centers seamlessly when Lyrics column is hidden/unavailable)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .width(artSize)
                    .fillMaxHeight(),
            ) {
                AuraArtwork(
                    url = song?.thumbnailUrl,
                    highRes = true,
                    contentDescription = song?.title,
                    shape = RoundedCornerShape(16.dp),
                    accentColor = accentColor,
                    modifier = Modifier
                        .size(artSize)
                        .shadow(32.dp, RoundedCornerShape(16.dp), clip = false),
                )

                Spacer(modifier = Modifier.height(22.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song?.title ?: "Select a song",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val sub = if (!song?.album.isNullOrBlank()) "${song.artist} — ${song.album}" else (song?.artist ?: "Aura Music")
                        Text(
                            text = sub,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (song != null) {
                        Spacer(modifier = Modifier.width(12.dp))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .clickable(onClick = onToggleDownload),
                        ) {
                            when {
                                downloadProgress != null -> {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                }
                                isDownloaded -> {
                                    Icon(Icons.Rounded.DownloadDone, "Downloaded", tint = Color(0xFF5CE0A8), modifier = Modifier.size(18.dp))
                                }
                                else -> {
                                    Icon(Icons.Rounded.Download, "Download", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .clickable(onClick = onToggleLike),
                        ) {
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Like",
                                tint = if (isLiked) Color(0xFFFF4D6D) else Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .clickable(onClick = onAddToPlaylist),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreHoriz,
                                contentDescription = "Add to playlist",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val duration = player.currentDurationSeconds
                val pos = player.currentPositionSeconds
                var dragFraction by remember(song?.id) { mutableStateOf<Float?>(null) }
                val effectivePos = if (dragFraction != null && duration > 0) {
                    (dragFraction!! * duration).toInt().coerceIn(0, duration)
                } else {
                    pos
                }
                val remaining = (duration - effectivePos).coerceAtLeast(0)
                Column(modifier = Modifier.fillMaxWidth()) {
                    AppleSlimSlider(
                        value = dragFraction ?: if (duration > 0) (pos.toFloat() / duration).coerceIn(0f, 1f) else 0f,
                        onValueChange = { frac -> dragFraction = frac },
                        onValueChangeFinished = { finalFrac ->
                            dragFraction = null
                            val d = player.currentDurationSeconds
                            if (d > 0) player.seekTo((finalFrac * d).toInt())
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(formatDuration(effectivePos), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.65f))
                        Text(
                            text = if (duration > 0) "-${formatDuration(remaining)}" else "0:00",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.65f),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    IconButton(onClick = { player.toggleShuffle() }, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (player.isShuffle) Color.White else Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    IconButton(onClick = { player.previous() }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.FastRewind,
                            contentDescription = "Previous",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable { player.togglePlayPause() },
                    ) {
                        if (player.isBuffering) {
                            CircularProgressIndicator(color = Color.Black, strokeWidth = 2.4.dp, modifier = Modifier.size(24.dp))
                        } else {
                            Icon(
                                imageVector = if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (player.isPlaying) "Pause" else "Play",
                                tint = Color.Black,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                    IconButton(onClick = { player.next() }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.FastForward,
                            contentDescription = "Next",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    IconButton(onClick = { player.cycleRepeatMode() }, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = if (player.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Repeat",
                            tint = if (player.repeatMode != RepeatMode.OFF) Color.White else Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    IconButton(onClick = { player.toggleMute() }, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = if (player.isMuted || player.volume == 0f) {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeDown
                            },
                            contentDescription = "Mute",
                            tint = Color.White.copy(alpha = 0.68f),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    AppleSlimSlider(
                        value = if (player.isMuted) 0f else player.volume,
                        onValueChange = { player.updateVolume(it) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Right Column: Smooth animated Lyrics panel (only shown when available AND user enabled)
            AnimatedVisibility(
                visible = showLyricsSplit,
                enter = fadeIn(tween(220)) + expandHorizontally(tween(260)),
                exit = fadeOut(tween(180)) + shrinkHorizontally(tween(220)),
                modifier = Modifier.weight(1f, fill = showLyricsSplit),
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Spacer(modifier = Modifier.width(64.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        if (player.isLyricsLoading) {
                            Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.fillMaxSize()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.6.dp, modifier = Modifier.size(26.dp))
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Text("Loading lyrics...", color = Color.White.copy(alpha = 0.78f), fontSize = 19.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(vertical = 120.dp),
                                verticalArrangement = Arrangement.spacedBy(28.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                itemsIndexed(lyrics) { idx, line ->
                                    val distance = if (currentIdx >= 0) abs(idx - currentIdx) else 1
                                    val isCurrent = currentIdx >= 0 && idx == currentIdx

                                    val targetAlpha = when {
                                        !isSyncedLyrics -> 0.90f
                                        isCurrent -> 1.0f
                                        distance == 1 -> 0.58f
                                        distance == 2 -> 0.34f
                                        else -> 0.18f
                                    }
                                    val lineAlpha by animateFloatAsState(targetAlpha, tween(220))
                                    val lineScale by animateFloatAsState(if (isCurrent) 1.03f else 1.0f, tween(220))
                                    val lineBlur = when {
                                        !isSyncedLyrics || isCurrent || distance == 1 -> 0.dp
                                        distance == 2 -> 0.8.dp
                                        else -> 1.8.dp
                                    }

                                    Text(
                                        text = line.text,
                                        fontSize = 35.sp,
                                        lineHeight = 43.sp,
                                        fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Bold,
                                        color = Color.White.copy(alpha = lineAlpha),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(if (lineBlur > 0.dp) Modifier.blur(lineBlur) else Modifier)
                                            .graphicsLayer {
                                                scaleX = lineScale
                                                scaleY = lineScale
                                                transformOrigin = TransformOrigin(0f, 0.5f)
                                            }
                                            .clickable(enabled = isSyncedLyrics) {
                                                if (line.timestampSeconds > 0 || line.timestampMs > 0L) {
                                                    player.seekTo(line.timestampSeconds)
                                                }
                                            },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
