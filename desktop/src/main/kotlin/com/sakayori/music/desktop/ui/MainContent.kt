package com.sakayori.music.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import com.sakayori.innertube.models.ArtistItem
import com.sakayori.innertube.models.SongItem
import com.sakayori.innertube.models.YTItem
import com.sakayori.music.desktop.model.DetailDestination
import com.sakayori.music.desktop.model.NavigationTab
import com.sakayori.music.desktop.model.SearchFilterTab
import com.sakayori.music.desktop.model.Song
import com.sakayori.music.desktop.model.subtitleText
import com.sakayori.music.desktop.model.toDesktopSong
import com.sakayori.music.desktop.network.AuraArtwork
import com.sakayori.music.desktop.viewmodel.DesktopMusicController

@Composable
fun MainContent(
    controller: DesktopMusicController,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    if (controller.activeDetail != null) {
        DetailViewContent(controller = controller, accentColor = accentColor, modifier = modifier)
        return
    }

    when (controller.currentTab) {
        NavigationTab.HOME -> HomeTabContent(controller, accentColor, modifier)
        NavigationTab.SEARCH -> SearchTabContent(controller, accentColor, modifier)
        NavigationTab.EXPLORE -> ExploreTabContent(controller, accentColor, modifier)
        NavigationTab.LIBRARY -> LibraryTabContent(controller, accentColor, modifier)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeTabContent(
    controller: DesktopMusicController,
    accentColor: Color,
    modifier: Modifier,
) {
    val player = controller.player
    val library = controller.libraryStore
    val homePage = controller.homePage

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        // Recently Played / Speed Dial Strip when history exists
        if (library.history.isNotEmpty() && controller.selectedChip == null) {
            item(key = "home_recent_header") {
                Column {
                    Text(
                        text = "Listen Again",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        library.history.take(6).forEach { song ->
                            QuickPickGlassCard(
                                song = song,
                                isPlaying = player.currentSong?.id == song.id && player.isPlaying,
                                accentColor = accentColor,
                                onPlay = { player.playSingleSong(song) },
                            )
                        }
                    }
                }
            }
        }

        if (controller.isHomeLoading && homePage == null) {
            item(key = "home_loading") {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth().height(340.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = accentColor)
                        Spacer(modifier = Modifier.height(14.dp))
                        Text("Loading YouTube Music feed...", color = LiquidGlassTokens.TextSecondary, fontSize = 13.sp)
                    }
                }
            }
        } else if (controller.homeError != null && homePage == null) {
            val dlSongs = library.downloadedSongs.map { it.song }
            item(key = "home_offline_banner") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(shape = RoundedCornerShape(18.dp), accentColor = accentColor)
                        .padding(22.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                            Text(
                                text = if (dlSongs.isNotEmpty()) "You're Offline — Downloaded Music Ready" else "You're Offline",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (dlSongs.isNotEmpty()) {
                                    "${dlSongs.size} downloaded tracks available to play anytime without internet."
                                } else {
                                    "Connect to internet to browse YouTube Music, or download songs for offline playback."
                                },
                                color = LiquidGlassTokens.TextSecondary,
                                fontSize = 13.sp,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (dlSongs.isNotEmpty()) {
                                Button(
                                    onClick = { player.setQueue(dlSongs, 0) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Play All", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                            Button(
                                onClick = { controller.loadHome() },
                                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                            ) {
                                Text("Reconnect", color = Color.White, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            if (dlSongs.isNotEmpty()) {
                item(key = "home_offline_title") {
                    Text(
                        text = "Downloaded Songs (${dlSongs.size})",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
                itemsIndexed(dlSongs, key = { idx, s -> "home_off_dl_${idx}_${s.id}" }) { idx, song ->
                    DesktopSongRow(
                        index = idx + 1,
                        song = song,
                        isCurrent = player.currentSong?.id == song.id,
                        isLiked = library.isLiked(song.id),
                        isDownloaded = true,
                        downloadProgress = library.downloadingIds[song.id],
                        accentColor = accentColor,
                        onPlay = { player.setQueue(dlSongs, idx) },
                        onToggleLike = { library.toggleLike(song) },
                        onToggleDownload = { library.toggleDownload(song) },
                        onAddToPlaylist = { controller.addToPlaylistSong = song },
                    )
                }
            }
        }

        // Live InnerTube Home Sections
        val sections = homePage?.sections.orEmpty()
        sections.forEachIndexed { secIdx, section ->
            val uniqueItems = section.items.distinctBy { it.id }
            val songItems = uniqueItems.filterIsInstance<SongItem>()
            val isSongsOnly = songItems.isNotEmpty() && songItems.size == uniqueItems.size

            item(key = "yt_sec_${secIdx}_${section.title}") {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = section.title,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        if (isSongsOnly) {
                            Box(
                                modifier = Modifier
                                    .liquidGlassPill(accentColor = accentColor)
                                    .clickable {
                                        player.setQueue(songItems.map { it.toDesktopSong() }, 0)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                            ) {
                                Text("Play all", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (isSongsOnly) {
                        val songs = songItems.map { it.toDesktopSong() }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            songs.take(12).forEachIndexed { idx, song ->
                                QuickPickGlassCard(
                                    song = song,
                                    isPlaying = player.currentSong?.id == song.id && player.isPlaying,
                                    accentColor = accentColor,
                                    onPlay = { player.setQueue(songs, idx) },
                                )
                            }
                        }
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            items(uniqueItems, key = { "home_card_${secIdx}_${it.id}" }) { ytItem ->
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

        if (homePage?.continuation != null) {
            item(key = "home_load_more") {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Button(
                        onClick = { controller.loadMoreHome(homePage.continuation) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.12f)),
                    ) {
                        Text(if (controller.isHomeLoading) "Loading..." else "Load More", color = Color.White)
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun SearchTabContent(
    controller: DesktopMusicController,
    accentColor: Color,
    modifier: Modifier,
) {
    val player = controller.player
    val library = controller.libraryStore

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item(key = "search_filters") {
            Column {
                Text(
                    text = if (controller.submittedSearchQuery.isBlank()) "Search YouTube Music" else "Results for \"${controller.submittedSearchQuery}\"",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SearchFilterTab.entries.forEach { tab ->
                        val selected = tab == controller.searchFilter
                        Box(
                            modifier = Modifier
                                .liquidGlass(
                                    shape = RoundedCornerShape(12.dp),
                                    tintColor = if (selected) accentColor else Color(0xFF101522),
                                    tintAlpha = if (selected) 0.30f else 0.56f,
                                    accentColor = accentColor,
                                )
                                .clickable { controller.selectSearchFilter(tab) }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = tab.label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else LiquidGlassTokens.TextSecondary,
                            )
                        }
                    }
                }
            }
        }

        if (controller.isSearchLoading) {
            item(key = "search_loading") {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(260.dp)) {
                    CircularProgressIndicator(color = accentColor)
                }
            }
        } else if (controller.submittedSearchQuery.isBlank()) {
            item(key = "search_empty") {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(shape = RoundedCornerShape(18.dp), accentColor = accentColor)
                        .padding(36.dp),
                ) {
                    Text(
                        text = "Type a song, artist, album, or playlist in the search bar above and press Enter.",
                        color = LiquidGlassTokens.TextSecondary,
                        fontSize = 14.sp,
                    )
                }
            }
        } else if (controller.isOffline) {
            val q = controller.submittedSearchQuery.lowercase()
            val offlineMatches = (library.downloadedSongs.map { it.song } + library.likedSongs)
                .distinctBy { it.id }
                .filter {
                    it.title.contains(q, ignoreCase = true) ||
                        it.artist.contains(q, ignoreCase = true) ||
                        it.album.contains(q, ignoreCase = true)
                }
            if (offlineMatches.isEmpty()) {
                item(key = "search_offline_empty") {
                    EmptyLibraryNote("Offline — no downloaded songs match \"${controller.submittedSearchQuery}\".")
                }
            } else {
                item(key = "search_offline_hdr") {
                    Text("Offline Downloaded Matches", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = accentColor)
                }
                itemsIndexed(offlineMatches, key = { idx, s -> "off_sr_${idx}_${s.id}" }) { idx, song ->
                    DesktopSongRow(
                        index = idx + 1,
                        song = song,
                        isCurrent = player.currentSong?.id == song.id,
                        isLiked = library.isLiked(song.id),
                        isDownloaded = library.isDownloaded(song.id),
                        downloadProgress = library.downloadingIds[song.id],
                        accentColor = accentColor,
                        onPlay = { player.setQueue(offlineMatches, idx) },
                        onToggleLike = { library.toggleLike(song) },
                        onToggleDownload = { library.toggleDownload(song) },
                        onAddToPlaylist = { controller.addToPlaylistSong = song },
                    )
                }
            }
        } else if (controller.searchFilter == SearchFilterTab.ALL) {
            val summaries = controller.searchSummary?.summaries.orEmpty()
            summaries.forEach { summary ->
                item(key = "sum_title_${summary.title}") {
                    Text(summary.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                summary.items.forEach { ytItem ->
                    item(key = "sum_item_${summary.title}_${ytItem.id}") {
                        if (ytItem is SongItem) {
                            val song = ytItem.toDesktopSong()
                            DesktopSongRow(
                                index = 1,
                                song = song,
                                isCurrent = player.currentSong?.id == song.id,
                                isLiked = library.isLiked(song.id),
                                isDownloaded = library.isDownloaded(song.id),
                                downloadProgress = library.downloadingIds[song.id],
                                accentColor = accentColor,
                                onPlay = { player.playSingleSong(song) },
                                onToggleLike = { library.toggleLike(song) },
                                onToggleDownload = { library.toggleDownload(song) },
                                onAddToPlaylist = { controller.addToPlaylistSong = song },
                            )
                        } else {
                            SearchEntityRow(item = ytItem, accentColor = accentColor) {
                                controller.openItem(ytItem)
                            }
                        }
                    }
                }
            }
        } else {
            val itemsList = controller.searchFilteredResult?.items.orEmpty()
            itemsIndexed(itemsList, key = { idx, it -> "sr_${idx}_${it.id}" }) { idx, ytItem ->
                if (ytItem is SongItem) {
                    val song = ytItem.toDesktopSong()
                    DesktopSongRow(
                        index = idx + 1,
                        song = song,
                        isCurrent = player.currentSong?.id == song.id,
                        isLiked = library.isLiked(song.id),
                        isDownloaded = library.isDownloaded(song.id),
                        downloadProgress = library.downloadingIds[song.id],
                        accentColor = accentColor,
                        onPlay = { player.playSingleSong(song) },
                        onToggleLike = { library.toggleLike(song) },
                        onToggleDownload = { library.toggleDownload(song) },
                        onAddToPlaylist = { controller.addToPlaylistSong = song },
                    )
                } else {
                    SearchEntityRow(item = ytItem, accentColor = accentColor) {
                        controller.openItem(ytItem)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExploreTabContent(
    controller: DesktopMusicController,
    accentColor: Color,
    modifier: Modifier,
) {
    val explore = controller.explorePage
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        if (controller.isExploreLoading && explore == null) {
            item {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(300.dp)) {
                    CircularProgressIndicator(color = accentColor)
                }
            }
        } else if (explore != null) {
            if (explore.newReleaseAlbums.isNotEmpty()) {
                item(key = "exp_new_rel") {
                    Column {
                        Text("New Releases", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Spacer(modifier = Modifier.height(14.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            items(explore.newReleaseAlbums.distinctBy { it.id }, key = { "exp_alb_${it.id}" }) { album ->
                                DesktopMediaCard(
                                    item = album,
                                    accentColor = accentColor,
                                    onClick = { controller.openItem(album) },
                                )
                            }
                        }
                    }
                }
            }
            if (explore.moodAndGenres.isNotEmpty()) {
                item(key = "exp_moods") {
                    Column {
                        Text("Moods & Genres", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Spacer(modifier = Modifier.height(14.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            explore.moodAndGenres.forEach { mg ->
                                Box(
                                    modifier = Modifier
                                        .width(190.dp)
                                        .liquidGlass(
                                            shape = RoundedCornerShape(14.dp),
                                            tintColor = Color(mg.stripeColor).copy(alpha = 0.28f),
                                            tintAlpha = 0.45f,
                                            accentColor = Color(mg.stripeColor),
                                            accentGlowAlpha = 0.16f,
                                        )
                                        .clickable {
                                            controller.openDetail(
                                                DetailDestination.BrowseSection(mg.endpoint.browseId, mg.endpoint.params, mg.title)
                                            )
                                        }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                ) {
                                    Text(
                                        text = mg.title,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryTabContent(
    controller: DesktopMusicController,
    accentColor: Color,
    modifier: Modifier,
) {
    val library = controller.libraryStore
    val player = controller.player
    val subTab = controller.librarySubTab // 0=Liked, 1=Downloaded, 2=Playlists, 3=Albums, 4=Artists, 5=History

    val tabLabels = listOf(
        "Liked (${library.likedSongs.size})",
        "Downloaded (${library.downloadedSongs.size})",
        "Playlists (${library.playlists.size})",
        "Albums (${library.savedAlbums.size})",
        "Artists (${library.savedArtists.size})",
        "History (${library.history.size})",
    )

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item(key = "lib_header") {
            Column {
                Text("Your Library", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    tabLabels.forEachIndexed { idx, label ->
                        val selected = idx == subTab
                        Box(
                            modifier = Modifier
                                .liquidGlass(
                                    shape = RoundedCornerShape(12.dp),
                                    tintColor = if (selected) accentColor else Color(0xFF101522),
                                    tintAlpha = if (selected) 0.30f else 0.56f,
                                    accentColor = accentColor,
                                )
                                .clickable { controller.librarySubTab = idx }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else LiquidGlassTokens.TextSecondary,
                            )
                        }
                    }
                }
            }
        }

        when (subTab) {
            0 -> {
                if (library.likedSongs.isEmpty()) {
                    item { EmptyLibraryNote("Songs you heart will appear here.") }
                } else {
                    itemsIndexed(library.likedSongs, key = { idx, s -> "liked_${idx}_${s.id}" }) { idx, song ->
                        DesktopSongRow(
                            index = idx + 1,
                            song = song,
                            isCurrent = player.currentSong?.id == song.id,
                            isLiked = true,
                            isDownloaded = library.isDownloaded(song.id),
                            downloadProgress = library.downloadingIds[song.id],
                            accentColor = accentColor,
                            onPlay = { player.setQueue(library.likedSongs.toList(), idx) },
                            onToggleLike = { library.toggleLike(song) },
                            onToggleDownload = { library.toggleDownload(song) },
                            onAddToPlaylist = { controller.addToPlaylistSong = song },
                        )
                    }
                }
            }
            1 -> {
                val dlSongs = library.downloadedSongs.map { it.song }
                if (dlSongs.isNotEmpty()) {
                    item(key = "dl_actions") {
                        val totalMb = String.format("%.1f MB", library.downloadedTotalBytes() / (1024.0 * 1024.0))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Button(
                                onClick = { player.setQueue(dlSongs, 0) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Play Offline", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            Button(
                                onClick = { player.setQueue(dlSongs.shuffled(), 0) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.14f)),
                            ) {
                                Text("Shuffle", color = Color.White, fontSize = 12.sp)
                            }
                            Text(
                                text = "${dlSongs.size} songs • $totalMb saved offline",
                                fontSize = 12.sp,
                                color = LiquidGlassTokens.TextSecondary,
                            )
                        }
                    }
                }
                if (dlSongs.isEmpty()) {
                    item { EmptyLibraryNote("Downloaded songs appear here for instant offline playback.") }
                } else {
                    itemsIndexed(dlSongs, key = { idx, s -> "dl_${idx}_${s.id}" }) { idx, song ->
                        DesktopSongRow(
                            index = idx + 1,
                            song = song,
                            isCurrent = player.currentSong?.id == song.id,
                            isLiked = library.isLiked(song.id),
                            isDownloaded = true,
                            downloadProgress = library.downloadingIds[song.id],
                            accentColor = accentColor,
                            onPlay = { player.setQueue(dlSongs, idx) },
                            onToggleLike = { library.toggleLike(song) },
                            onToggleDownload = { library.toggleDownload(song) },
                            onAddToPlaylist = { controller.addToPlaylistSong = song },
                        )
                    }
                }
            }
            2 -> {
                item {
                    Button(
                        onClick = { controller.createPlaylistForSong = null },
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    ) {
                        Text("+ Create Playlist", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (library.playlists.isEmpty()) {
                    item { EmptyLibraryNote("No playlists yet. Create one to organize your tracks!") }
                } else {
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            library.playlists.forEach { pl ->
                                Column(
                                    modifier = Modifier
                                        .width(172.dp)
                                        .liquidGlass(shape = RoundedCornerShape(16.dp), tintAlpha = 0.62f, accentColor = accentColor)
                                        .clickable { controller.openDetail(DetailDestination.LocalPlaylistDetail(pl.id)) }
                                        .padding(12.dp),
                                ) {
                                    AuraArtwork(
                                        url = pl.thumbnailUrl.ifBlank { pl.songs.firstOrNull()?.thumbnailUrl },
                                        shape = RoundedCornerShape(12.dp),
                                        accentColor = accentColor,
                                        modifier = Modifier.size(148.dp),
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(pl.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${pl.songs.size} tracks", fontSize = 12.sp, color = LiquidGlassTokens.TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
            3 -> {
                if (library.savedAlbums.isEmpty()) {
                    item { EmptyLibraryNote("Saved albums appear here.") }
                } else {
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            library.savedAlbums.forEach { alb ->
                                Column(
                                    modifier = Modifier
                                        .width(172.dp)
                                        .liquidGlass(shape = RoundedCornerShape(16.dp), tintAlpha = 0.62f, accentColor = accentColor)
                                        .clickable { controller.openDetail(DetailDestination.AlbumDetail(alb.id, alb.title, alb.thumbnailUrl)) }
                                        .padding(12.dp),
                                ) {
                                    AuraArtwork(url = alb.thumbnailUrl, shape = RoundedCornerShape(12.dp), accentColor = accentColor, modifier = Modifier.size(148.dp))
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(alb.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(alb.artist, fontSize = 12.sp, color = LiquidGlassTokens.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
            4 -> {
                if (library.savedArtists.isEmpty()) {
                    item { EmptyLibraryNote("Followed artists appear here.") }
                } else {
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            library.savedArtists.forEach { art ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .width(164.dp)
                                        .liquidGlass(shape = RoundedCornerShape(16.dp), tintAlpha = 0.62f, accentColor = accentColor)
                                        .clickable { controller.openDetail(DetailDestination.ArtistDetail(art.id, art.name, art.thumbnailUrl)) }
                                        .padding(14.dp),
                                ) {
                                    AuraArtwork(url = art.thumbnailUrl, shape = CircleShape, accentColor = accentColor, modifier = Modifier.size(120.dp))
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(art.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                if (library.history.isEmpty()) {
                    item { EmptyLibraryNote("Recently played songs will appear here.") }
                } else {
                    itemsIndexed(library.history, key = { idx, s -> "hist_${idx}_${s.id}" }) { idx, song ->
                        DesktopSongRow(
                            index = idx + 1,
                            song = song,
                            isCurrent = player.currentSong?.id == song.id,
                            isLiked = library.isLiked(song.id),
                            isDownloaded = library.isDownloaded(song.id),
                            downloadProgress = library.downloadingIds[song.id],
                            accentColor = accentColor,
                            onPlay = { player.playSingleSong(song) },
                            onToggleLike = { library.toggleLike(song) },
                            onToggleDownload = { library.toggleDownload(song) },
                            onAddToPlaylist = { controller.addToPlaylistSong = song },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPickGlassCard(
    song: Song,
    isPlaying: Boolean,
    accentColor: Color,
    onPlay: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .width(300.dp)
            .height(66.dp)
            .liquidGlass(
                shape = RoundedCornerShape(14.dp),
                tintColor = if (isPlaying) accentColor else Color(0xFF0C101B),
                tintAlpha = if (isPlaying) 0.24f else 0.62f,
                accentColor = accentColor,
                accentGlowAlpha = if (isPlaying) 0.22f else 0.08f,
                highlightAlpha = 0.24f,
            )
            .clickable(onClick = onPlay)
            .padding(horizontal = 10.dp),
    ) {
        AuraArtwork(
            url = song.thumbnailUrl,
            shape = RoundedCornerShape(10.dp),
            accentColor = accentColor,
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(song.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, fontSize = 11.sp, color = LiquidGlassTokens.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(if (isPlaying) accentColor else Color.White.copy(alpha = 0.14f)),
        ) {
            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun DesktopMediaCard(
    item: YTItem,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val isArtist = item is ArtistItem
    Column(
        horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
        modifier = Modifier
            .width(168.dp)
            .liquidGlass(
                shape = RoundedCornerShape(18.dp),
                tintColor = Color(0xFF0B0F19),
                tintAlpha = 0.62f,
                accentColor = accentColor,
                accentGlowAlpha = 0.08f,
                highlightAlpha = 0.24f,
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        AuraArtwork(
            url = item.thumbnail,
            contentDescription = item.title,
            shape = if (isArtist) CircleShape else RoundedCornerShape(12.dp),
            accentColor = accentColor,
            modifier = Modifier.size(144.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = item.title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = item.subtitleText(),
            fontSize = 11.sp,
            color = LiquidGlassTokens.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SearchEntityRow(
    item: YTItem,
    accentColor: Color,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                shape = RoundedCornerShape(14.dp),
                tintColor = Color(0xFF0A0E17),
                tintAlpha = 0.56f,
                accentColor = accentColor,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        AuraArtwork(
            url = item.thumbnail,
            shape = if (item is ArtistItem) CircleShape else RoundedCornerShape(10.dp),
            accentColor = accentColor,
            modifier = Modifier.size(46.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(item.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.subtitleText(), fontSize = 12.sp, color = LiquidGlassTokens.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EmptyLibraryNote(text: String) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(shape = RoundedCornerShape(16.dp), tintAlpha = 0.45f)
            .padding(32.dp),
    ) {
        Text(text, color = LiquidGlassTokens.TextMuted, fontSize = 14.sp)
    }
}
