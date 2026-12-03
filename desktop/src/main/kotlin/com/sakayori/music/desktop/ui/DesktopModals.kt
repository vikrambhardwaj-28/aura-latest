package com.sakayori.music.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakayori.music.desktop.data.DesktopLibraryStore
import com.sakayori.music.desktop.model.Song
import com.sakayori.music.desktop.model.formatDuration
import com.sakayori.music.desktop.network.AuraArtwork
import com.sakayori.music.desktop.network.AuraImageCache
import com.sakayori.music.desktop.network.DesktopUpdater
import com.sakayori.music.desktop.network.UpdateState
import com.sakayori.music.desktop.player.DesktopAudioPlayer
import com.sakayori.music.desktop.player.StreamResolver
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun QueueModal(
    player: DesktopAudioPlayer,
    accentColor: Color,
    onDismiss: () -> Unit,
) {
    LiquidGlassModalHost(visible = true, onDismiss = onDismiss, accentColor = accentColor) {
        Column(
            modifier = Modifier
                .width(520.dp)
                .heightIn(max = 580.dp)
                .padding(24.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Text("Playing Queue", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("${player.queue.size} tracks in queue", fontSize = 12.sp, color = LiquidGlassTokens.TextSecondary)
                }
                LiquidGlassCircleButton(onClick = onDismiss, accentColor = accentColor, size = 34.dp) {
                    Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(modifier = Modifier.height(16.dp))

            if (player.queue.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                ) {
                    Text("Queue is empty", color = LiquidGlassTokens.TextMuted, fontSize = 14.sp)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(player.queue, key = { idx, s -> "${idx}_${s.id}" }) { idx, song ->
                        val isCurrent = idx == player.queueIndex
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (isCurrent) {
                                        Modifier.liquidGlass(
                                            shape = RoundedCornerShape(12.dp),
                                            tintColor = accentColor,
                                            tintAlpha = 0.22f,
                                            accentColor = accentColor,
                                            accentGlowAlpha = 0.16f,
                                        )
                                    } else {
                                        Modifier.clip(RoundedCornerShape(12.dp))
                                    }
                                )
                                .clickable { player.jumpToQueueIndex(idx) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            AuraArtwork(
                                url = song.thumbnailUrl,
                                modifier = Modifier.size(42.dp),
                                shape = RoundedCornerShape(8.dp),
                                accentColor = accentColor,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    fontSize = 13.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = song.artist,
                                    fontSize = 11.sp,
                                    color = LiquidGlassTokens.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (isCurrent) {
                                Icon(Icons.Rounded.GraphicEq, null, tint = accentColor, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { player.removeFromQueue(idx) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, "Remove", tint = LiquidGlassTokens.TextMuted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class EqPreset(
    val name: String,
    val bandsDb: List<Float>,
)

private val eqPresets = listOf(
    EqPreset("Flat", listOf(0f, 0f, 0f, 0f, 0f)),
    EqPreset("Bass Boost", listOf(8.5f, 5.5f, 0.5f, 1.5f, 2.5f)),
    EqPreset("Pop", listOf(-1.5f, 3.5f, 5.5f, 3.0f, -1.0f)),
    EqPreset("Rock", listOf(5.0f, 3.0f, -1.5f, 3.5f, 5.5f)),
    EqPreset("Hip Hop", listOf(7.0f, 4.5f, 0.0f, 2.0f, 4.0f)),
    EqPreset("Electronic", listOf(6.0f, 3.0f, -1.0f, 4.0f, 6.5f)),
    EqPreset("Vocal", listOf(-2.5f, -0.5f, 5.5f, 4.5f, 1.5f)),
    EqPreset("Jazz", listOf(3.5f, 1.5f, -1.5f, 2.5f, 4.0f)),
)

private val eqBandLabels = listOf("60Hz", "230Hz", "910Hz", "4kHz", "14kHz")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsModal(
    libraryStore: DesktopLibraryStore,
    player: DesktopAudioPlayer,
    accentColor: Color,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onStartUpdate: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val prefs = libraryStore.preferences
    var cacheBytes by remember { mutableStateOf(AuraImageCache.diskSizeBytes()) }
    val scrollState = rememberScrollState()

    LiquidGlassModalHost(visible = true, onDismiss = onDismiss, accentColor = accentColor) {
        Column(
            modifier = Modifier
                .width(540.dp)
                .heightIn(max = 680.dp)
                .verticalScroll(scrollState)
                .padding(24.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Text("Settings", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("Audio, Appearance & Offline Storage", fontSize = 12.sp, color = LiquidGlassTokens.TextSecondary)
                }
                LiquidGlassCircleButton(onClick = onDismiss, accentColor = accentColor, size = 34.dp) {
                    Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            SettingsSectionTitle("AUDIO & EFFECTS", accentColor)
            Spacer(modifier = Modifier.height(8.dp))

            SettingsActionCard(
                icon = Icons.Rounded.GraphicEq,
                title = "5-Band Equalizer",
                subtitle = if (prefs.eqEnabled) "Active • ${prefs.eqPreset} preset" else "Flat response (Tap to customize)",
                badgeText = if (prefs.eqEnabled) prefs.eqPreset else "Off",
                badgeActive = prefs.eqEnabled,
                accentColor = accentColor,
                onClick = onOpenEqualizer,
            )

            Spacer(modifier = Modifier.height(8.dp))

            val sleepBadge = when {
                player.sleepTimerEndOfTrack -> "End of Track"
                player.sleepTimerRemainingSeconds > 0 -> formatDuration(player.sleepTimerRemainingSeconds)
                else -> "Off"
            }
            SettingsActionCard(
                icon = Icons.Rounded.Bedtime,
                title = "Sleep Timer",
                subtitle = if (player.sleepTimerActive) "Stops playback automatically ($sleepBadge)" else "Auto-pause playback after a timer or track",
                badgeText = sleepBadge,
                badgeActive = player.sleepTimerActive,
                accentColor = accentColor,
                onClick = onOpenSleepTimer,
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Playback Speed Selector
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(
                        shape = RoundedCornerShape(14.dp),
                        tintAlpha = 0.44f,
                        accentColor = accentColor,
                        accentGlowAlpha = 0.12f,
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Speed, null, tint = accentColor, modifier = Modifier.size(18.dp))
                        Column {
                            Text("Playback Speed", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            Text("Pitch-preserving tempo", fontSize = 11.sp, color = LiquidGlassTokens.TextSecondary)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.75f, 1.0f, 1.25f, 1.5f).forEach { speed ->
                            val selected = abs(prefs.playbackSpeed - speed) < 0.02f
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) accentColor else Color.White.copy(alpha = 0.08f))
                                    .clickable { player.applyPlaybackSpeed(speed) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = if (speed == 1.0f) "1x" else "${speed}x",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            SettingToggleRow(
                title = "High Quality Audio",
                subtitle = "Prefer highest bitrate AAC/MP4 audio stream",
                checked = prefs.highQualityAudio,
                accentColor = accentColor,
                onCheckedChange = { v -> libraryStore.updatePreferences { it.copy(highQualityAudio = v) } },
            )

            Spacer(modifier = Modifier.height(14.dp))
            SettingsSectionTitle("THEME & PLAYBACK", accentColor)
            Spacer(modifier = Modifier.height(6.dp))

            SettingToggleRow(
                title = "Dynamic Artwork Theme",
                subtitle = "Adapt app colors, blur & glass accents from current song thumbnail",
                checked = prefs.dynamicAccent,
                accentColor = accentColor,
                onCheckedChange = { v -> libraryStore.updatePreferences { it.copy(dynamicAccent = v) } },
            )
            SettingToggleRow(
                title = "Auto-Radio Queue",
                subtitle = "Automatically queue related tracks after single songs",
                checked = prefs.autoRadioQueue,
                accentColor = accentColor,
                onCheckedChange = { v -> libraryStore.updatePreferences { it.copy(autoRadioQueue = v) } },
            )
            SettingToggleRow(
                title = "Auto-Fetch Synced Lyrics",
                subtitle = "Load LRCLIB & KuGou synced lyrics for active track",
                checked = prefs.autoLoadLyrics,
                accentColor = accentColor,
                onCheckedChange = { v -> libraryStore.updatePreferences { it.copy(autoLoadLyrics = v) } },
            )

            Spacer(modifier = Modifier.height(14.dp))
            SettingsSectionTitle("OFFLINE & STORAGE", accentColor)
            Spacer(modifier = Modifier.height(8.dp))

            val mb = String.format("%.1f MB", cacheBytes / (1024.0 * 1024.0))
            val dlMb = String.format("%.1f MB", libraryStore.downloadedTotalBytes() / (1024.0 * 1024.0))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SettingsStorageChip(
                    label = "Clear Cache ($mb)",
                    accentColor = accentColor,
                    onClick = {
                        AuraImageCache.clearCaches()
                        StreamResolver.clearCache()
                        cacheBytes = AuraImageCache.diskSizeBytes()
                    },
                )
                SettingsStorageChip(
                    label = "Clear Downloads ($dlMb)",
                    accentColor = accentColor,
                    onClick = { libraryStore.clearAllDownloads() },
                )
                SettingsStorageChip(
                    label = "Open Downloads Folder",
                    icon = Icons.Rounded.FolderOpen,
                    accentColor = accentColor,
                    onClick = { libraryStore.openDownloadsFolder() },
                )
                SettingsStorageChip(
                    label = "Clear History (${libraryStore.history.size})",
                    accentColor = accentColor,
                    onClick = { libraryStore.clearHistory() },
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(
                        shape = RoundedCornerShape(14.dp),
                        tintAlpha = 0.44f,
                        accentColor = accentColor,
                        accentGlowAlpha = 0.14f,
                    )
                    .padding(14.dp),
            ) {
                val updState = DesktopUpdater.state
                val updRelease = DesktopUpdater.availableUpdate
                val platformLabel = if (System.getProperty("os.name").orEmpty().lowercase().contains("win")) {
                    "Windows x64"
                } else {
                    "Apple Silicon macOS"
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Aura Music v${DesktopUpdater.currentVersion} for $platformLabel",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val sub = when {
                                updState == UpdateState.CHECKING -> "Checking markiv.site for updates..."
                                updState == UpdateState.DOWNLOADING -> {
                                    val pct = (DesktopUpdater.downloadProgress * 100f).toInt()
                                    val dlMb = String.format("%.1f", DesktopUpdater.downloadedBytes / (1024.0 * 1024.0))
                                    val totMb = String.format("%.1f", DesktopUpdater.totalBytes.coerceAtLeast(1L) / (1024.0 * 1024.0))
                                    "Downloading update... $pct% ($dlMb / $totMb MB)"
                                }
                                updState == UpdateState.INSTALLING -> "Installing update & restarting..."
                                updState == UpdateState.READY_TO_INSTALL -> "Installer opened — follow prompt to finish"
                                updState == UpdateState.UP_TO_DATE -> "You're on the latest version"
                                updState == UpdateState.ERROR -> DesktopUpdater.errorMessage ?: "Update check failed"
                                updRelease != null -> "Update ready from ${updRelease.sourceName}: v${updRelease.version} (${updRelease.assetName})"
                                else -> "Crafted by Vikram Bhardwaj • Updates via markiv.site"
                            }
                            Text(
                                text = sub,
                                fontSize = 11.sp,
                                color = if (updState == UpdateState.ERROR) Color(0xFFFF6E7A) else LiquidGlassTokens.TextSecondary,
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        if (updRelease != null && updState != UpdateState.DOWNLOADING && updState != UpdateState.INSTALLING) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(accentColor)
                                    .clickable {
                                        onStartUpdate()
                                        onDismiss()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            ) {
                                Text("Update v${updRelease.version}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        } else if (updState == UpdateState.CHECKING || updState == UpdateState.DOWNLOADING || updState == UpdateState.INSTALLING) {
                            CircularProgressIndicator(color = accentColor, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .clickable { DesktopUpdater.checkForUpdates(scope, manual = true) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            ) {
                                Icon(Icons.Rounded.Refresh, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Text("Check Updates", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            }
                        }
                    }

                    if (updState == UpdateState.DOWNLOADING) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { DesktopUpdater.downloadProgress },
                            color = accentColor,
                            trackColor = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionTitle(title: String, accentColor: Color) {
    Text(
        text = title,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.0.sp,
        color = accentColor.copy(alpha = 0.92f),
    )
}

@Composable
private fun SettingsActionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    badgeText: String,
    badgeActive: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                shape = RoundedCornerShape(14.dp),
                tintAlpha = 0.48f,
                accentColor = accentColor,
                accentGlowAlpha = if (badgeActive) 0.24f else 0.12f,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accentColor.copy(alpha = if (badgeActive) 0.28f else 0.16f)),
        ) {
            Icon(icon, null, tint = if (badgeActive) accentColor else Color.White, modifier = Modifier.size(19.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(subtitle, fontSize = 11.sp, color = LiquidGlassTokens.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (badgeActive) accentColor else Color.White.copy(alpha = 0.10f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(badgeText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
        Spacer(modifier = Modifier.width(6.dp))
        Icon(Icons.Rounded.ChevronRight, null, tint = LiquidGlassTokens.TextMuted, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SettingsStorageChip(
    label: String,
    accentColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .liquidGlassPill(tintAlpha = 0.56f, accentColor = accentColor, accentGlowAlpha = 0.14f)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        if (icon != null) {
            Icon(icon, null, tint = accentColor, modifier = Modifier.size(15.dp))
        }
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White)
    }
}

@Composable
fun EqualizerModal(
    libraryStore: DesktopLibraryStore,
    player: DesktopAudioPlayer,
    accentColor: Color,
    onDismiss: () -> Unit,
) {
    val prefs = libraryStore.preferences
    val bands = remember(prefs.eqBandsDb) {
        (0 until 5).map { (prefs.eqBandsDb.getOrNull(it) ?: 0f).coerceIn(-12f, 12f) }
    }

    LiquidGlassModalHost(visible = true, onDismiss = onDismiss, accentColor = accentColor) {
        Column(
            modifier = Modifier
                .width(560.dp)
                .padding(24.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.GraphicEq, null, tint = accentColor, modifier = Modifier.size(22.dp))
                    Column {
                        Text("Equalizer", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(
                            if (prefs.eqEnabled) "Real-time CoreAudio EQ • ${prefs.eqPreset}" else "Bypassed (Tap switch to enable)",
                            fontSize = 12.sp,
                            color = LiquidGlassTokens.TextSecondary,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Switch(
                        checked = prefs.eqEnabled,
                        onCheckedChange = { enabled ->
                            player.applyEqualizer(enabled, bands, prefs.eqPreset)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = accentColor,
                        ),
                    )
                    LiquidGlassCircleButton(onClick = onDismiss, accentColor = accentColor, size = 34.dp) {
                        Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Smooth Frequency Curve Visualization
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .liquidGlass(
                        shape = RoundedCornerShape(16.dp),
                        tintAlpha = 0.46f,
                        accentColor = accentColor,
                        accentGlowAlpha = if (prefs.eqEnabled) 0.20f else 0.08f,
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                    val midY = size.height / 2f
                    val stepX = size.width / 4f

                    drawLine(
                        color = Color.White.copy(alpha = 0.14f),
                        start = Offset(0f, midY),
                        end = Offset(size.width, midY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                    )

                    val pts = bands.mapIndexed { i, db ->
                        val norm = (db / 12f).coerceIn(-1f, 1f)
                        Offset(
                            x = i * stepX,
                            y = midY - norm * (size.height * 0.42f),
                        )
                    }
                    val curvePath = Path().apply {
                        moveTo(pts[0].x, pts[0].y)
                        for (i in 0 until pts.lastIndex) {
                            val p0 = pts[i]
                            val p1 = pts[i + 1]
                            val cx = (p0.x + p1.x) / 2f
                            cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                        }
                    }
                    val fillPath = Path().apply {
                        addPath(curvePath)
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                    val lineAlpha = if (prefs.eqEnabled) 0.95f else 0.38f
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                accentColor.copy(alpha = if (prefs.eqEnabled) 0.34f else 0.10f),
                                Color.Transparent,
                            ),
                        ),
                    )
                    drawPath(
                        path = curvePath,
                        color = accentColor.copy(alpha = lineAlpha),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                    )
                    pts.forEach { pt ->
                        drawCircle(
                            color = if (prefs.eqEnabled) Color.White else Color.White.copy(alpha = 0.45f),
                            radius = 4.5.dp.toPx(),
                            center = pt,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Presets Row
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                eqPresets.forEach { preset ->
                    val selected = prefs.eqPreset == preset.name
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) accentColor else Color.White.copy(alpha = 0.08f))
                            .clickable {
                                player.applyEqualizer(true, preset.bandsDb, preset.name)
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = preset.name,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 5 Vertical Band Faders
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth(),
            ) {
                bands.forEachIndexed { idx, gainDb ->
                    EqBandFader(
                        label = eqBandLabels[idx],
                        gainDb = gainDb,
                        enabled = prefs.eqEnabled,
                        accentColor = accentColor,
                        onGainChange = { newGain ->
                            val updated = bands.toMutableList()
                            updated[idx] = (newGain * 2f).roundToInt() / 2f
                            player.applyEqualizer(true, updated, "Custom")
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Speed", fontSize = 12.sp, color = LiquidGlassTokens.TextSecondary, fontWeight = FontWeight.Medium)
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                        val active = abs(prefs.playbackSpeed - spd) < 0.02f
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) accentColor else Color.White.copy(alpha = 0.08f))
                                .clickable { player.applyPlaybackSpeed(spd) }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        ) {
                            Text(if (spd == 1.0f) "1x" else "${spd}x", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable { player.applyEqualizer(prefs.eqEnabled, listOf(0f, 0f, 0f, 0f, 0f), "Flat") }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Rounded.RestartAlt, null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Text("Reset", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun EqBandFader(
    label: String,
    gainDb: Float,
    enabled: Boolean,
    accentColor: Color,
    onGainChange: (Float) -> Unit,
) {
    val dbText = when {
        gainDb > 0.05f -> "+${gainDb.roundToInt()}dB"
        gainDb < -0.05f -> "${gainDb.roundToInt()}dB"
        else -> "0dB"
    }
    var trackHeightPx by remember { mutableStateOf(150f) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(72.dp),
    ) {
        Text(
            text = dbText,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled && abs(gainDb) > 0.1f) accentColor else LiquidGlassTokens.TextSecondary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(42.dp)
                .height(150.dp)
                .onSizeChanged { trackHeightPx = it.height.toFloat().coerceAtLeast(40f) }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val frac = (1f - (offset.y / trackHeightPx)).coerceIn(0f, 1f)
                        onGainChange((frac * 24f) - 12f)
                    }
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        val frac = (1f - (change.position.y / trackHeightPx)).coerceIn(0f, 1f)
                        onGainChange((frac * 24f) - 12f)
                    }
                },
        ) {
            Canvas(modifier = Modifier.width(24.dp).fillMaxHeight()) {
                val cx = size.width / 2f
                val pad = 10.dp.toPx()
                val usableH = (size.height - pad * 2f).coerceAtLeast(10f)
                val midY = pad + usableH * 0.5f
                val norm = ((gainDb + 12f) / 24f).coerceIn(0f, 1f)
                val thumbY = pad + (1f - norm) * usableH

                drawLine(
                    color = Color.White.copy(alpha = 0.16f),
                    start = Offset(cx, pad),
                    end = Offset(cx, pad + usableH),
                    strokeWidth = 5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = if (enabled) accentColor else Color.White.copy(alpha = 0.40f),
                    start = Offset(cx, midY),
                    end = Offset(cx, thumbY),
                    strokeWidth = 5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = Color.White,
                    radius = 8.dp.toPx(),
                    center = Offset(cx, thumbY),
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(label, fontSize = 11.sp, color = LiquidGlassTokens.TextSecondary, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepTimerModal(
    player: DesktopAudioPlayer,
    accentColor: Color,
    onDismiss: () -> Unit,
) {
    val activeLabel = when {
        player.sleepTimerEndOfTrack -> "Stops at end of current song"
        player.sleepTimerRemainingSeconds > 0 -> "Pausing in ${formatDuration(player.sleepTimerRemainingSeconds)}"
        else -> "No sleep timer active"
    }

    LiquidGlassModalHost(visible = true, onDismiss = onDismiss, accentColor = accentColor) {
        Column(
            modifier = Modifier
                .width(440.dp)
                .padding(24.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.Bedtime, null, tint = accentColor, modifier = Modifier.size(22.dp))
                    Column {
                        Text("Sleep Timer", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(activeLabel, fontSize = 12.sp, color = if (player.sleepTimerActive) accentColor else LiquidGlassTokens.TextSecondary)
                    }
                }
                LiquidGlassCircleButton(onClick = onDismiss, accentColor = accentColor, size = 34.dp) {
                    Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            val presets = listOf(10, 15, 30, 45, 60, 90)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                presets.forEach { mins ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(122.dp)
                            .liquidGlass(
                                shape = RoundedCornerShape(14.dp),
                                tintAlpha = 0.52f,
                                accentColor = accentColor,
                                accentGlowAlpha = 0.16f,
                            )
                            .clickable {
                                player.startSleepTimer(mins)
                                onDismiss()
                            }
                            .padding(vertical = 14.dp),
                    ) {
                        Text("$mins min", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(
                            shape = RoundedCornerShape(14.dp),
                            tintAlpha = if (player.sleepTimerEndOfTrack) 0.68f else 0.52f,
                            accentColor = accentColor,
                            accentGlowAlpha = if (player.sleepTimerEndOfTrack) 0.30f else 0.16f,
                        )
                        .clickable {
                            player.startSleepTimerEndOfTrack()
                            onDismiss()
                        }
                        .padding(vertical = 14.dp),
                ) {
                    Text(
                        "End of Current Track",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (player.sleepTimerEndOfTrack) accentColor else Color.White,
                    )
                }
            }

            if (player.sleepTimerActive) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = {
                        player.cancelSleepTimer()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Turn Off Timer", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                "Volume gently fades out over the last 2 seconds before pausing playback.",
                fontSize = 11.sp,
                color = LiquidGlassTokens.TextMuted,
            )
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White)
            Text(subtitle, fontSize = 11.sp, color = LiquidGlassTokens.TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accentColor,
            ),
        )
    }
}

@Composable
fun CreatePlaylistModal(
    initialSong: Song?,
    libraryStore: DesktopLibraryStore,
    accentColor: Color,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }

    LiquidGlassModalHost(visible = true, onDismiss = onDismiss, accentColor = accentColor) {
        Column(modifier = Modifier.width(380.dp).padding(24.dp)) {
            Text("Create Playlist", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(shape = RoundedCornerShape(12.dp), tintAlpha = 0.65f, accentColor = accentColor)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (name.isEmpty()) {
                    Text("Playlist name...", color = LiquidGlassTokens.TextMuted, fontSize = 14.sp)
                }
                BasicTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                    cursorBrush = SolidColor(accentColor),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.10f)),
                ) {
                    Text("Cancel", color = Color.White)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Button(
                    onClick = {
                        libraryStore.createPlaylist(name, initialSong)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                ) {
                    Text("Create", color = Color.White)
                }
            }
        }
    }
}

@Composable
fun AddToPlaylistModal(
    song: Song,
    libraryStore: DesktopLibraryStore,
    accentColor: Color,
    onCreateNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    LiquidGlassModalHost(visible = true, onDismiss = onDismiss, accentColor = accentColor) {
        Column(modifier = Modifier.width(400.dp).padding(24.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Add to Playlist", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                LiquidGlassCircleButton(onClick = onCreateNew, accentColor = accentColor, size = 32.dp) {
                    Icon(Icons.Rounded.Add, "New", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(song.title, fontSize = 12.sp, color = LiquidGlassTokens.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(14.dp))
            if (libraryStore.playlists.isEmpty()) {
                Text("No playlists yet. Tap + to create one.", color = LiquidGlassTokens.TextMuted, fontSize = 13.sp)
            } else {
                libraryStore.playlists.forEach { playlist ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                libraryStore.addSongToPlaylist(playlist.id, song)
                                onDismiss()
                            }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                    ) {
                        AuraArtwork(
                            url = playlist.thumbnailUrl,
                            modifier = Modifier.size(38.dp),
                            shape = RoundedCornerShape(8.dp),
                            accentColor = accentColor,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(playlist.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White)
                            Text("${playlist.songs.size} tracks", fontSize = 11.sp, color = LiquidGlassTokens.TextMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BoxScope.UpdateBannerOverlay(
    accentColor: Color,
    onUpdateNow: () -> Unit,
) {
    val updState = DesktopUpdater.state
    val update = DesktopUpdater.availableUpdate
    val visible = update != null && (
        !DesktopUpdater.bannerDismissed ||
            updState == UpdateState.DOWNLOADING ||
            updState == UpdateState.INSTALLING ||
            updState == UpdateState.READY_TO_INSTALL
        )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut() + slideOutVertically { -it / 2 },
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(top = 68.dp, end = 20.dp),
    ) {
        if (update != null) {
            Box(
                modifier = Modifier
                    .width(356.dp)
                    .liquidGlass(
                        shape = RoundedCornerShape(18.dp),
                        tintAlpha = 0.84f,
                        accentColor = accentColor,
                        accentGlowAlpha = 0.30f,
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.22f)),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdateAlt,
                                contentDescription = "Update",
                                tint = accentColor,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (updState) {
                                    UpdateState.DOWNLOADING -> "Downloading Update..."
                                    UpdateState.INSTALLING -> "Installing Update..."
                                    UpdateState.READY_TO_INSTALL -> "Update Ready!"
                                    UpdateState.ERROR -> "Update Failed"
                                    else -> "Update Available • v${update.version}"
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = when (updState) {
                                    UpdateState.DOWNLOADING -> {
                                        val pct = (DesktopUpdater.downloadProgress * 100f).toInt()
                                        val dlMb = String.format("%.1f", DesktopUpdater.downloadedBytes / (1024.0 * 1024.0))
                                        val totMb = String.format("%.1f", DesktopUpdater.totalBytes.coerceAtLeast(1L) / (1024.0 * 1024.0))
                                        "$pct% • $dlMb / $totMb MB"
                                    }
                                    UpdateState.INSTALLING -> "Launching installer & restarting..."
                                    UpdateState.READY_TO_INSTALL -> "Installer launched — complete setup"
                                    UpdateState.ERROR -> DesktopUpdater.errorMessage ?: "Tap Update to retry"
                                    else -> "New update ready on ${update.sourceName}"
                                },
                                fontSize = 11.sp,
                                color = if (updState == UpdateState.ERROR) Color(0xFFFF6E7A) else LiquidGlassTokens.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (updState != UpdateState.DOWNLOADING && updState != UpdateState.INSTALLING) {
                            IconButton(
                                onClick = { DesktopUpdater.dismissBanner() },
                                modifier = Modifier.size(26.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss",
                                    tint = LiquidGlassTokens.TextMuted,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }

                    if (updState == UpdateState.DOWNLOADING) {
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { DesktopUpdater.downloadProgress },
                            color = accentColor,
                            trackColor = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                        )
                    } else if (updState != UpdateState.INSTALLING) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.End,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .clickable { DesktopUpdater.dismissBanner() }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text("Later", fontSize = 11.sp, color = LiquidGlassTokens.TextSecondary, fontWeight = FontWeight.Medium)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(accentColor)
                                    .clickable(onClick = onUpdateNow)
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = if (updState == UpdateState.ERROR) "Retry Update" else "Update Now",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
