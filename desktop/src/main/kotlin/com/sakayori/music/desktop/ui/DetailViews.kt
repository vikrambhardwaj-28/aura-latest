package com.sakayori.music.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakayori.innertube.models.SongItem
import com.sakayori.music.desktop.data.DesktopLibraryStore
import com.sakayori.music.desktop.model.SavedAlbum
import com.sakayori.music.desktop.model.SavedArtist
import com.sakayori.music.desktop.model.Song
import com.sakayori.music.desktop.model.toDesktopSong
import com.sakayori.music.desktop.network.AuraArtwork
import com.sakayori.music.desktop.viewmodel.DesktopMusicController
import com.sakayori.music.desktop.viewmodel.LoadedDetail

@Composable
fun DetailViewContent(
    controller: DesktopMusicController,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val player = controller.player
    val library = controller.libraryStore
    val detail = controller.loadedDetail

    when {
        controller.isDetailLoading -> {
            Box(contentAlignment = Alignment.Center, modifier = modifier.fillMaxSize()) {
                CircularProgressIndicator(color = accentColor)
            }
        }
        controller.detailError != null -> {
            Box(contentAlignment = Alignment.Center, modifier = modifier.fillMaxSize()) {
                Text(controller.detailError ?: "Failed to load", color = LiquidGlassTokens.TextSecondary, fontSize = 15.sp)
            }
        }
        detail is LoadedDetail.AlbumLoaded -> {
            val album = detail.page.album
            val songs = detail.page.songs.map { it.toDesktopSong() }
            val isSaved = library.isAlbumSaved(album.browseId)

            LazyColumn(
                contentPadding = PaddingValues(28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = modifier.fillMaxSize(),
            ) {
                item {
                    DetailHeroHeader(
                        thumbnailUrl = album.thumbnail,
                        badge = "ALBUM ${album.year?.let { "• $it" }.orEmpty()}",
                        title = album.title,
                        subtitle = "${album.artists?.joinToString(", ") { it.name }.orEmpty()}  •  ${songs.size} tracks",
                        isSaved = isSaved,
                        accentColor = accentColor,
                        onPlayAll = { if (songs.isNotEmpty()) player.setQueue(songs, 0) },
                        onShuffleAll = { if (songs.isNotEmpty()) player.setQueue(songs.shuffled(), 0) },
                        onToggleSave = {
                            library.toggleSaveAlbum(
                                SavedAlbum(
                                    id = album.browseId,
                                    title = album.title,
                                    artist = album.artists?.joinToString(", ") { it.name }.orEmpty(),
                                    year = album.year,
                                    thumbnailUrl = album.thumbnail,
                                )
                            )
                        },
                        extraAction = {
                            if (songs.isNotEmpty()) {
                                val allDownloaded = songs.all { library.isDownloaded(it.id) }
                                Button(
                                    onClick = { library.downloadAll(songs) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.14f)),
                                ) {
                                    Icon(
                                        if (allDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                                        null,
                                        tint = if (allDownloaded) Color(0xFF5CE0A8) else Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (allDownloaded) "Downloaded" else "Download", color = Color.White, fontSize = 13.sp)
                                }
                            }
                        },
                    )
                }
                itemsIndexed(songs, key = { idx, s -> "alb_${idx}_${s.id}" }) { idx, song ->
                    DesktopSongRow(
                        index = idx + 1,
                        song = song,
                        isCurrent = player.currentSong?.id == song.id,
                        isLiked = library.isLiked(song.id),
                        isDownloaded = library.isDownloaded(song.id),
                        downloadProgress = library.downloadingIds[song.id],
                        accentColor = accentColor,
                        onPlay = { player.setQueue(songs, idx) },
                        onToggleLike = { library.toggleLike(song) },
                        onToggleDownload = { library.toggleDownload(song) },
                        onAddToPlaylist = { controller.addToPlaylistSong = song },
                    )
                }
                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
        detail is LoadedDetail.PlaylistLoaded -> {
            val pl = detail.page.playlist
            val songs = detail.page.songs.map { it.toDesktopSong() }
            LazyColumn(
                contentPadding = PaddingValues(28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = modifier.fillMaxSize(),
            ) {
                item {
                    DetailHeroHeader(
                        thumbnailUrl = pl.thumbnail.orEmpty(),
                        badge = "PLAYLIST",
                        title = pl.title,
                        subtitle = "${pl.author?.name ?: "YouTube Music"}  •  ${songs.size} tracks",
                        isSaved = null,
                        accentColor = accentColor,
                        onPlayAll = { if (songs.isNotEmpty()) player.setQueue(songs, 0) },
                        onShuffleAll = { if (songs.isNotEmpty()) player.setQueue(songs.shuffled(), 0) },
                        onToggleSave = null,
                        extraAction = {
                            if (songs.isNotEmpty()) {
                                val allDownloaded = songs.all { library.isDownloaded(it.id) }
                                Button(
                                    onClick = { library.downloadAll(songs) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.14f)),
                                ) {
                                    Icon(
                                        if (allDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                                        null,
                                        tint = if (allDownloaded) Color(0xFF5CE0A8) else Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (allDownloaded) "Downloaded" else "Download", color = Color.White, fontSize = 13.sp)
                                }
                            }
                        },
                    )
                }
                itemsIndexed(songs, key = { idx, s -> "pl_${idx}_${s.id}" }) { idx, song ->
                    DesktopSongRow(
                        index = idx + 1,
                        song = song,
                        isCurrent = player.currentSong?.id == song.id,
                        isLiked = library.isLiked(song.id),
                        isDownloaded = library.isDownloaded(song.id),
                        downloadProgress = library.downloadingIds[song.id],
                        accentColor = accentColor,
                        onPlay = { player.setQueue(songs, idx) },
                        onToggleLike = { library.toggleLike(song) },
                        onToggleDownload = { library.toggleDownload(song) },
                        onAddToPlaylist = { controller.addToPlaylistSong = song },
                    )
                }
                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
        detail is LoadedDetail.LocalPlaylistLoaded -> {
            val latest = library.playlists.firstOrNull { it.id == detail.playlist.id } ?: detail.playlist
            val songs = latest.songs
            LazyColumn(
                contentPadding = PaddingValues(28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = modifier.fillMaxSize(),
            ) {
                item {
                    DetailHeroHeader(
                        thumbnailUrl = latest.thumbnailUrl.ifBlank { songs.firstOrNull()?.thumbnailUrl.orEmpty() },
                        badge = "YOUR PLAYLIST",
                        title = latest.name,
                        subtitle = "${songs.size} tracks saved locally",
                        isSaved = null,
                        accentColor = accentColor,
                        onPlayAll = { if (songs.isNotEmpty()) player.setQueue(songs, 0) },
                        onShuffleAll = { if (songs.isNotEmpty()) player.setQueue(songs.shuffled(), 0) },
                        onToggleSave = null,
                        extraAction = {
                            Button(
                                onClick = {
                                    library.deletePlaylist(latest.id)
                                    controller.goBack()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0x33FF4D6D)),
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, null, tint = Color(0xFFFF7A8A), modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Delete", color = Color(0xFFFF7A8A), fontSize = 13.sp)
                            }
                        },
                    )
                }
                itemsIndexed(songs, key = { idx, s -> "loc_${idx}_${s.id}" }) { idx, song ->
                    DesktopSongRow(
                        index = idx + 1,
                        song = song,
                        isCurrent = player.currentSong?.id == song.id,
                        isLiked = library.isLiked(song.id),
                        isDownloaded = library.isDownloaded(song.id),
                        downloadProgress = library.downloadingIds[song.id],
                        accentColor = accentColor,
                        onPlay = { player.setQueue(songs, idx) },
                        onToggleLike = { library.toggleLike(song) },
                        onToggleDownload = { library.toggleDownload(song) },
                        onAddToPlaylist = { controller.addToPlaylistSong = song },
                    )
                }
            }
        }
        detail is LoadedDetail.ArtistLoaded -> {
            val page = detail.page
            val isSaved = library.isArtistSaved(page.artist.id)
            LazyColumn(
                contentPadding = PaddingValues(28.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = modifier.fillMaxSize(),
            ) {
                item {
                    val topSongs = page.sections.firstOrNull()?.items?.filterIsInstance<SongItem>()?.map { it.toDesktopSong() }.orEmpty()
                    DetailHeroHeader(
                        thumbnailUrl = page.artist.thumbnail.orEmpty(),
                        badge = "ARTIST",
                        title = page.artist.title,
                        subtitle = page.subscriberCountText ?: page.monthlyListenerCount ?: "YouTube Music Artist",
                        isSaved = isSaved,
                        isCircleArtwork = true,
                        accentColor = accentColor,
                        onPlayAll = { if (topSongs.isNotEmpty()) player.setQueue(topSongs, 0) },
                        onShuffleAll = { if (topSongs.isNotEmpty()) player.setQueue(topSongs.shuffled(), 0) },
                        onToggleSave = {
                            library.toggleSaveArtist(
                                SavedArtist(
                                    id = page.artist.id,
                                    name = page.artist.title,
                                    thumbnailUrl = page.artist.thumbnail.orEmpty(),
                                )
                            )
                        },
                    )
                }
                page.sections.forEach { section ->
                    item(key = "art_sec_${section.title}") {
                        Text(section.title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    val songItems = section.items.filterIsInstance<SongItem>()
                    if (songItems.isNotEmpty() && songItems.size == section.items.size) {
                        val songs = songItems.map { it.toDesktopSong() }
                        itemsIndexed(songs.take(8), key = { idx, s -> "art_song_${section.title}_${idx}_${s.id}" }) { idx, song ->
                            DesktopSongRow(
                                index = idx + 1,
                                song = song,
                                isCurrent = player.currentSong?.id == song.id,
                                isLiked = library.isLiked(song.id),
                                isDownloaded = library.isDownloaded(song.id),
                                downloadProgress = library.downloadingIds[song.id],
                                accentColor = accentColor,
                                onPlay = { player.setQueue(songs, idx) },
                                onToggleLike = { library.toggleLike(song) },
                                onToggleDownload = { library.toggleDownload(song) },
                                onAddToPlaylist = { controller.addToPlaylistSong = song },
                            )
                        }
                    } else {
                        item(key = "art_row_${section.title}") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                items(section.items, key = { "art_it_${section.title}_${it.id}" }) { ytItem ->
                                    DesktopMediaCard(
                                        item = ytItem,
                                        accentColor = accentColor,
                                        onClick = { controller.openItem(ytItem) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        detail is LoadedDetail.BrowseLoaded -> {
            LazyColumn(
                contentPadding = PaddingValues(28.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = modifier.fillMaxSize(),
            ) {
                item {
                    Text(detail.title, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                detail.result.items.forEachIndexed { secIdx, sec ->
                    if (!sec.title.isNullOrBlank()) {
                        item(key = "br_t_$secIdx") {
                            Text(sec.title!!, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                    item(key = "br_l_$secIdx") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            items(sec.items, key = { "br_${secIdx}_${it.id}" }) { ytItem ->
                                DesktopMediaCard(
                                    item = ytItem,
                                    accentColor = accentColor,
                                    onClick = { controller.openItem(ytItem) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailHeroHeader(
    thumbnailUrl: String,
    badge: String,
    title: String,
    subtitle: String,
    isSaved: Boolean?,
    accentColor: Color,
    isCircleArtwork: Boolean = false,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onToggleSave: (() -> Unit)?,
    extraAction: (@Composable () -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                shape = RoundedCornerShape(24.dp),
                tintColor = Color(0xFF0A0E18),
                tintAlpha = 0.72f,
                accentColor = accentColor,
                accentGlowAlpha = 0.18f,
                highlightAlpha = 0.34f,
            )
            .padding(24.dp),
    ) {
        AuraArtwork(
            url = thumbnailUrl,
            shape = if (isCircleArtwork) CircleShape else RoundedCornerShape(18.dp),
            accentColor = accentColor,
            modifier = Modifier.size(164.dp),
        )
        Spacer(modifier = Modifier.width(24.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = badge,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
                color = accentColor,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = LiquidGlassTokens.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onPlayAll,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Play", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Button(
                    onClick = onShuffleAll,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.14f)),
                ) {
                    Icon(Icons.Rounded.Shuffle, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Shuffle", color = Color.White, fontSize = 13.sp)
                }
                if (onToggleSave != null && isSaved != null) {
                    LiquidGlassCircleButton(onClick = onToggleSave, accentColor = accentColor, size = 40.dp) {
                        Icon(
                            imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = "Save",
                            tint = if (isSaved) accentColor else Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                extraAction?.invoke()
            }
        }
    }
}

@Composable
fun DesktopSongRow(
    index: Int,
    song: Song,
    isCurrent: Boolean,
    isLiked: Boolean,
    isDownloaded: Boolean = false,
    downloadProgress: Float? = null,
    accentColor: Color,
    onPlay: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleDownload: (() -> Unit)? = null,
    onAddToPlaylist: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isCurrent) {
                    Modifier.liquidGlass(
                        shape = RoundedCornerShape(14.dp),
                        tintColor = accentColor,
                        tintAlpha = 0.22f,
                        accentColor = accentColor,
                        accentGlowAlpha = 0.18f,
                        highlightAlpha = 0.32f,
                    )
                } else {
                    Modifier.liquidGlass(
                        shape = RoundedCornerShape(14.dp),
                        tintColor = Color(0xFF0A0E17),
                        tintAlpha = 0.42f,
                        accentColor = accentColor,
                        accentGlowAlpha = 0.04f,
                        highlightAlpha = 0.14f,
                    )
                }
            )
            .clickable(onClick = onPlay)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.width(28.dp)) {
            if (isCurrent) {
                Icon(Icons.Rounded.GraphicEq, null, tint = accentColor, modifier = Modifier.size(18.dp))
            } else {
                Text("$index", fontSize = 12.sp, color = LiquidGlassTokens.TextMuted)
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        AuraArtwork(
            url = song.thumbnailUrl,
            shape = RoundedCornerShape(9.dp),
            accentColor = accentColor,
            modifier = Modifier.size(44.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                fontSize = 14.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (song.album.isNotBlank()) "${song.artist}  •  ${song.album}" else song.artist,
                fontSize = 12.sp,
                color = LiquidGlassTokens.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (song.durationSeconds > 0) {
            Text(
                text = song.durationFormatted,
                fontSize = 12.sp,
                color = LiquidGlassTokens.TextMuted,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
        if (onToggleDownload != null) {
            IconButton(onClick = onToggleDownload, modifier = Modifier.size(32.dp)) {
                when {
                    downloadProgress != null -> {
                        CircularProgressIndicator(
                            color = accentColor,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    isDownloaded -> {
                        Icon(
                            imageVector = Icons.Rounded.DownloadDone,
                            contentDescription = "Downloaded",
                            tint = Color(0xFF5CE0A8),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Download",
                            tint = LiquidGlassTokens.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        IconButton(onClick = onToggleLike, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Like",
                tint = if (isLiked) Color(0xFFFF4D6D) else LiquidGlassTokens.TextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(onClick = onAddToPlaylist, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                contentDescription = "Playlist",
                tint = LiquidGlassTokens.TextSecondary,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}
