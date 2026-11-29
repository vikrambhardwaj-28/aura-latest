package com.sakayori.music.desktop.model

import com.sakayori.innertube.models.AlbumItem
import com.sakayori.innertube.models.ArtistItem
import com.sakayori.innertube.models.EpisodeItem
import com.sakayori.innertube.models.PlaylistItem
import com.sakayori.innertube.models.PodcastItem
import com.sakayori.innertube.models.SongItem
import com.sakayori.innertube.models.YTItem
import kotlinx.serialization.Serializable

@Serializable
data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String? = null,
    val album: String = "",
    val albumId: String? = null,
    val thumbnailUrl: String = "",
    val durationSeconds: Int = 0,
    val explicit: Boolean = false,
) {
    val durationFormatted: String
        get() = formatDuration(durationSeconds)
}

@Serializable
data class LyricLine(
    val timestampSeconds: Int,
    val timestampMs: Long = timestampSeconds * 1000L,
    val text: String,
)

@Serializable
data class LocalPlaylist(
    val id: String,
    val name: String,
    val thumbnailUrl: String = "",
    val songs: List<Song> = emptyList(),
)

@Serializable
data class SavedAlbum(
    val id: String,
    val title: String,
    val artist: String,
    val year: Int? = null,
    val thumbnailUrl: String = "",
)

@Serializable
data class SavedArtist(
    val id: String,
    val name: String,
    val thumbnailUrl: String = "",
)

@Serializable
data class DesktopPreferences(
    val dynamicAccent: Boolean = true,
    val enableSplash: Boolean = true,
    val autoRadioQueue: Boolean = true,
    val highQualityAudio: Boolean = true,
    val autoLoadLyrics: Boolean = true,
    val eqEnabled: Boolean = false,
    val eqBandsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val eqPreset: String = "Flat",
    val playbackSpeed: Float = 1.0f,
)

@Serializable
data class DownloadedSongEntry(
    val song: Song,
    val filePath: String,
    val fileSizeBytes: Long = 0L,
    val downloadedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class LibrarySnapshot(
    val likedSongs: List<Song> = emptyList(),
    val playlists: List<LocalPlaylist> = emptyList(),
    val savedAlbums: List<SavedAlbum> = emptyList(),
    val savedArtists: List<SavedArtist> = emptyList(),
    val history: List<Song> = emptyList(),
    val downloadedSongs: List<DownloadedSongEntry> = emptyList(),
    val preferences: DesktopPreferences = DesktopPreferences(),
)

enum class NavigationTab(val label: String) {
    HOME("Home"),
    SEARCH("Search"),
    EXPLORE("Explore"),
    LIBRARY("Library"),
}

sealed class DetailDestination {
    data class AlbumDetail(val browseId: String, val titleHint: String = "", val thumbnailHint: String = "") : DetailDestination()
    data class PlaylistDetail(val browseId: String, val titleHint: String = "", val thumbnailHint: String = "") : DetailDestination()
    data class ArtistDetail(val browseId: String, val titleHint: String = "", val thumbnailHint: String = "") : DetailDestination()
    data class LocalPlaylistDetail(val playlistId: String) : DetailDestination()
    data class BrowseSection(val browseId: String, val params: String? = null, val titleHint: String = "") : DetailDestination()
}

enum class SearchFilterTab(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    PLAYLISTS("Playlists"),
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

fun formatDuration(totalSeconds: Int): String {
    if (totalSeconds <= 0) return "0:00"
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

private fun cleanArtistsString(artists: List<com.sakayori.innertube.models.Artist>?): String =
    artists.orEmpty()
        .map { it.name.trim() }
        .filter { it.isNotEmpty() && it != "," && it != "&" && it != "•" && it != "and" }
        .distinct()
        .joinToString(", ")

fun SongItem.toDesktopSong(): Song = Song(
    id = id,
    title = title,
    artist = cleanArtistsString(artists).ifBlank { "Aura Music" },
    artistId = artists.firstOrNull { !it.id.isNullOrBlank() }?.id,
    album = album?.name.orEmpty(),
    albumId = album?.id,
    thumbnailUrl = thumbnail,
    durationSeconds = duration ?: 0,
    explicit = explicit,
)

fun EpisodeItem.toDesktopSong(): Song = Song(
    id = id,
    title = title,
    artist = author?.name ?: podcast?.name ?: "Podcast",
    artistId = author?.id ?: podcast?.id,
    album = podcast?.name.orEmpty(),
    albumId = podcast?.id,
    thumbnailUrl = thumbnail,
    durationSeconds = duration ?: 0,
    explicit = explicit,
)

fun YTItem.thumbnailOrEmpty(): String = thumbnail.orEmpty()

fun YTItem.subtitleText(): String = when (this) {
    is SongItem -> cleanArtistsString(artists)
    is AlbumItem -> cleanArtistsString(artists).let { art ->
        if (year != null && art.isNotBlank()) "$art • $year" else art.ifBlank { year?.toString().orEmpty() }
    }
    is ArtistItem -> "Artist"
    is PlaylistItem -> author?.name ?: songCountText ?: "Playlist"
    is PodcastItem -> author?.name ?: episodeCountText ?: "Podcast"
    is EpisodeItem -> author?.name ?: podcast?.name ?: "Episode"
}
