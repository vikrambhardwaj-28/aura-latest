package com.sakayori.music.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakayori.music.desktop.model.RepeatMode
import com.sakayori.music.desktop.model.formatDuration
import com.sakayori.music.desktop.network.AuraArtwork
import com.sakayori.music.desktop.player.DesktopAudioPlayer

@Composable
fun PlayerBar(
    player: DesktopAudioPlayer,
    isLiked: Boolean,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    isLyricsOpen: Boolean,
    isQueueOpen: Boolean,
    isEqualizerEnabled: Boolean,
    accentColor: Color,
    onToggleLike: () -> Unit,
    onToggleDownload: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleLyrics: () -> Unit,
    onToggleQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onExpandPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val song = player.currentSong

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            .height(92.dp)
            .liquidGlass(
                shape = RoundedCornerShape(22.dp),
                tintColor = Color(0xFF090C15),
                tintAlpha = 0.78f,
                accentColor = accentColor,
                accentGlowAlpha = 0.16f,
                borderWidth = 1.dp,
                highlightAlpha = 0.34f,
            )
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            // Left: Artwork + Song Details + Heart + Add Playlist
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .width(300.dp)
                    .clickable(enabled = song != null, onClick = onExpandPlayer),
            ) {
                AuraArtwork(
                    url = song?.thumbnailUrl,
                    contentDescription = song?.title,
                    shape = RoundedCornerShape(12.dp),
                    accentColor = accentColor,
                    modifier = Modifier.size(56.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song?.title ?: "Select a track to play",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = player.playbackError ?: (song?.artist ?: "Aura Music"),
                        fontSize = 12.sp,
                        color = if (player.playbackError != null) Color(0xFFFF6E7A) else LiquidGlassTokens.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (song != null) {
                    IconButton(onClick = onToggleDownload, modifier = Modifier.size(34.dp)) {
                        when {
                            downloadProgress != null -> {
                                CircularProgressIndicator(color = accentColor, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            }
                            isDownloaded -> {
                                Icon(Icons.Rounded.DownloadDone, "Downloaded", tint = Color(0xFF5CE0A8), modifier = Modifier.size(19.dp))
                            }
                            else -> {
                                Icon(Icons.Rounded.Download, "Download", tint = LiquidGlassTokens.TextSecondary, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                    IconButton(onClick = onToggleLike, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Like",
                            tint = if (isLiked) Color(0xFFFF4D6D) else LiquidGlassTokens.TextSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(onClick = onAddToPlaylist, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = "Add to playlist",
                            tint = LiquidGlassTokens.TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Center: Controls + Progress Bar
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    IconButton(onClick = { player.toggleShuffle() }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (player.isShuffle) accentColor else LiquidGlassTokens.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(onClick = { player.previous() }, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable { player.togglePlayPause() },
                    ) {
                        if (player.isBuffering) {
                            CircularProgressIndicator(
                                color = Color.Black,
                                strokeWidth = 2.2.dp,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            Icon(
                                imageVector = if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (player.isPlaying) "Pause" else "Play",
                                tint = Color.Black,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(onClick = { player.next() }, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    IconButton(onClick = { player.cycleRepeatMode() }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (player.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Repeat",
                            tint = if (player.repeatMode != RepeatMode.OFF) accentColor else LiquidGlassTokens.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                val duration = player.currentDurationSeconds
                val pos = player.currentPositionSeconds
                var dragFraction by remember(song?.id) { mutableStateOf<Float?>(null) }
                val effectivePos = if (dragFraction != null && duration > 0) {
                    (dragFraction!! * duration).toInt().coerceIn(0, duration)
                } else {
                    pos
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.width(460.dp).height(22.dp),
                ) {
                    Text(
                        text = formatDuration(effectivePos),
                        fontSize = 11.sp,
                        color = LiquidGlassTokens.TextMuted,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    AppleSlimSlider(
                        value = dragFraction ?: if (duration > 0) (pos.toFloat() / duration).coerceIn(0f, 1f) else 0f,
                        onValueChange = { frac -> dragFraction = frac },
                        onValueChangeFinished = { finalFrac ->
                            dragFraction = null
                            val d = player.currentDurationSeconds
                            if (d > 0) player.seekTo((finalFrac * d).toInt())
                        },
                        activeColor = accentColor,
                        inactiveColor = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatDuration(duration),
                        fontSize = 11.sp,
                        color = LiquidGlassTokens.TextMuted,
                    )
                }
            }

            // Right: Sleep Timer, Equalizer, Lyrics, Queue, Volume, Fullscreen Now Playing
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.width(325.dp),
            ) {
                if (player.sleepTimerActive) {
                    val label = if (player.sleepTimerEndOfTrack) {
                        "Track"
                    } else {
                        formatDuration(player.sleepTimerRemainingSeconds.coerceAtLeast(0))
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.22f))
                            .clickable(onClick = onOpenSleepTimer)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = "Sleep Timer",
                            tint = accentColor,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = accentColor)
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                } else {
                    IconButton(onClick = onOpenSleepTimer, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = "Sleep Timer",
                            tint = LiquidGlassTokens.TextSecondary,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                IconButton(onClick = onOpenEqualizer, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Equalizer",
                        tint = if (isEqualizerEnabled) accentColor else LiquidGlassTokens.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onToggleLyrics, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = "Lyrics",
                        tint = if (isLyricsOpen) accentColor else LiquidGlassTokens.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onToggleQueue, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = "Queue",
                        tint = if (isQueueOpen) accentColor else LiquidGlassTokens.TextSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(onClick = { player.toggleMute() }, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = if (player.isMuted || player.volume == 0f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Volume",
                        tint = LiquidGlassTokens.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                AppleSlimSlider(
                    value = if (player.isMuted) 0f else player.volume,
                    onValueChange = { player.updateVolume(it) },
                    activeColor = Color.White.copy(alpha = 0.90f),
                    inactiveColor = Color.White.copy(alpha = 0.16f),
                    modifier = Modifier.width(74.dp),
                )
                IconButton(
                    onClick = { if (song != null) onExpandPlayer() },
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = "Expand Player",
                        tint = LiquidGlassTokens.TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
