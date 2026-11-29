package com.sakayori.music.desktop.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sakayori.music.desktop.model.DesktopPreferences
import com.sakayori.music.desktop.model.DownloadedSongEntry
import com.sakayori.music.desktop.model.LibrarySnapshot
import com.sakayori.music.desktop.model.LocalPlaylist
import com.sakayori.music.desktop.model.SavedAlbum
import com.sakayori.music.desktop.model.SavedArtist
import com.sakayori.music.desktop.model.Song
import com.sakayori.music.desktop.network.AuraImageCache
import com.sakayori.music.desktop.player.StreamResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Persistent JSON library store in ~/.aura-music/library.json backed by O(1) HashSet/HashMap indexes
 * and local offline song download manager in ~/.aura-music/downloads/.
 */
class DesktopLibraryStore(private val scope: CoroutineScope) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val downloadHttp = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val baseDir: File by lazy {
        File(System.getProperty("user.home"), ".aura-music").apply { mkdirs() }
    }

    private val storeFile: File by lazy {
        File(baseDir, "library.json")
    }

    private val downloadsDir: File by lazy {
        File(baseDir, "downloads").apply { mkdirs() }
    }

    val likedSongs = mutableStateListOf<Song>()
    val playlists = mutableStateListOf<LocalPlaylist>()
    val savedAlbums = mutableStateListOf<SavedAlbum>()
    val savedArtists = mutableStateListOf<SavedArtist>()
    val history = mutableStateListOf<Song>()
    val downloadedSongs = mutableStateListOf<DownloadedSongEntry>()
    val downloadingIds = mutableStateMapOf<String, Float>()
    var preferences by mutableStateOf(DesktopPreferences())
        private set

    // O(1) lookup structures
    private val likedIds = HashSet<String>()
    private val savedAlbumIds = HashSet<String>()
    private val savedArtistIds = HashSet<String>()
    private val downloadedById = HashMap<String, DownloadedSongEntry>()
    private val downloadJobs = HashMap<String, Job>()
    private var saveJob: Job? = null

    init {
        loadFromDisk()
    }

    fun isLiked(songId: String?): Boolean = songId != null && songId in likedIds

    fun isAlbumSaved(albumId: String?): Boolean = albumId != null && albumId in savedAlbumIds

    fun isArtistSaved(artistId: String?): Boolean = artistId != null && artistId in savedArtistIds

    fun isDownloaded(songId: String?): Boolean = songId != null && songId in downloadedById

    fun isDownloading(songId: String?): Boolean = songId != null && songId in downloadingIds

    fun getDownloadedFile(songId: String?): File? {
        val entry = songId?.let(downloadedById::get) ?: return null
        val file = File(entry.filePath)
        return if (file.exists() && file.length() > 1024L) file else null
    }

    fun downloadedTotalBytes(): Long =
        downloadedSongs.sumOf { it.fileSizeBytes }

    fun openDownloadsFolder() {
        runCatching {
            downloadsDir.mkdirs()
            val os = System.getProperty("os.name").orEmpty().lowercase()
            when {
                os.contains("win") -> ProcessBuilder("explorer.exe", downloadsDir.absolutePath).start()
                os.contains("mac") -> ProcessBuilder("open", downloadsDir.absolutePath).start()
                java.awt.Desktop.isDesktopSupported() -> java.awt.Desktop.getDesktop().open(downloadsDir)
                else -> ProcessBuilder("xdg-open", downloadsDir.absolutePath).start()
            }
        }
    }

    fun toggleDownload(song: Song) {
        when {
            isDownloaded(song.id) -> removeDownload(song.id)
            isDownloading(song.id) -> cancelDownload(song.id)
            else -> startDownload(song)
        }
    }

    fun startDownload(song: Song) {
        if (isDownloaded(song.id) || isDownloading(song.id)) return
        downloadingIds[song.id] = 0f

        val job = scope.launch(Dispatchers.IO) {
            try {
                // Pre-cache artwork for smooth offline viewing
                launch { AuraImageCache.loadBitmap(song.thumbnailUrl, highRes = true) }

                val stream = StreamResolver.resolve(
                    videoId = song.id,
                    highQuality = preferences.highQualityAudio,
                ).getOrThrow()

                val safeId = song.id.replace(Regex("""[^A-Za-z0-9_-]"""), "_")
                val ext = if (stream.mimeType.contains("webm", ignoreCase = true)) "webm" else "m4a"
                val partFile = File(downloadsDir, "$safeId.$ext.part")
                val finalFile = File(downloadsDir, "$safeId.$ext")

                downloadSegmentedFast(
                    url = stream.url,
                    userAgent = stream.userAgent,
                    partFile = partFile,
                    onProgress = { progress ->
                        withContext(Dispatchers.Main) {
                            if (song.id in downloadingIds) downloadingIds[song.id] = progress
                        }
                    },
                )

                if (finalFile.exists()) finalFile.delete()
                val remuxed = remuxCleanMp4ContainerIfAvailable(partFile, finalFile)
                if (!remuxed) {
                    if (!partFile.renameTo(finalFile)) {
                        partFile.copyTo(finalFile, overwrite = true)
                        partFile.delete()
                    }
                } else {
                    partFile.delete()
                }

                val resolvedSong = if (stream.durationSeconds > 0 && song.durationSeconds <= 0) {
                    song.copy(durationSeconds = stream.durationSeconds)
                } else {
                    song
                }
                val entry = DownloadedSongEntry(
                    song = resolvedSong,
                    filePath = finalFile.absolutePath,
                    fileSizeBytes = finalFile.length(),
                )
                withContext(Dispatchers.Main) {
                    downloadingIds.remove(song.id)
                    downloadJobs.remove(song.id)
                    downloadedById[song.id] = entry
                    downloadedSongs.removeAll { it.song.id == song.id }
                    downloadedSongs.add(0, entry)
                    scheduleSave()
                }
            } catch (_: Throwable) {
                withContext(Dispatchers.Main) {
                    downloadingIds.remove(song.id)
                    downloadJobs.remove(song.id)
                }
            }
        }
        downloadJobs[song.id] = job
    }

    /**
     * Downloads googlevideo audio using 1 MB Range chunks (up to 3 concurrent connections) to bypass
     * YouTube's single-stream 32 KB/s throttle (~4+ MB/s instead of ~32 KB/s).
     */
    private suspend fun downloadSegmentedFast(
        url: String,
        userAgent: String,
        partFile: File,
        onProgress: suspend (Float) -> Unit,
    ) {
        val totalBytes = probeTotalLength(url, userAgent)
        if (totalBytes <= 0L) {
            var offset = 0L
            val chunkSize = 1024L * 1024L
            RandomAccessFile(partFile, "rw").use { raf ->
                raf.setLength(0L)
                while (true) {
                    val bytes = fetchRangeChunk(url, userAgent, offset, offset + chunkSize - 1L) ?: break
                    if (bytes.isEmpty()) break
                    raf.seek(offset)
                    raf.write(bytes)
                    offset += bytes.size
                    if (bytes.size < chunkSize) break
                }
            }
            return
        }

        val chunkSize = 1024L * 1024L
        val ranges = ArrayList<Pair<Long, Long>>()
        var start = 0L
        while (start < totalBytes) {
            val end = minOf(totalBytes - 1L, start + chunkSize - 1L)
            ranges.add(start to end)
            start = end + 1L
        }

        val downloadedAtomic = AtomicLong(0L)
        val semaphore = Semaphore(3)

        RandomAccessFile(partFile, "rw").use { raf ->
            raf.setLength(totalBytes)
            val rafLock = Any()
            coroutineScope {
                ranges.map { (rangeStart, rangeEnd) ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            val chunkBytes = fetchRangeChunk(url, userAgent, rangeStart, rangeEnd)
                                ?: throw IllegalStateException("Failed range $rangeStart-$rangeEnd")
                            synchronized(rafLock) {
                                raf.seek(rangeStart)
                                raf.write(chunkBytes)
                            }
                            val done = downloadedAtomic.addAndGet(chunkBytes.size.toLong())
                            onProgress((done.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }.awaitAll()
            }
        }
    }

    private fun remuxCleanMp4ContainerIfAvailable(inputPart: File, outputFinal: File): Boolean {
        if (!outputFinal.name.endsWith(".m4a")) return false
        val isWin = System.getProperty("os.name").orEmpty().lowercase().contains("win")
        val binName = if (isWin) "ffmpeg.exe" else "ffmpeg"
        val userFfmpeg = File(System.getProperty("user.home"), ".aura-music/bin/$binName")
        val pathFfmpeg = System.getenv("PATH").orEmpty()
            .split(File.pathSeparator)
            .map { File(it, binName) }
            .firstOrNull { it.exists() && it.canExecute() }
        val ffmpeg = listOfNotNull(
            userFfmpeg.takeIf { it.canExecute() }?.absolutePath,
            pathFfmpeg?.absolutePath,
            "/opt/homebrew/bin/ffmpeg",
            "/usr/local/bin/ffmpeg",
            "/usr/bin/ffmpeg",
        ).firstOrNull { File(it).canExecute() } ?: return false
        return runCatching {
            val proc = ProcessBuilder(
                ffmpeg,
                "-y",
                "-i",
                inputPart.absolutePath,
                "-c",
                "copy",
                "-movflags",
                "+faststart",
                outputFinal.absolutePath,
            ).redirectErrorStream(true).start()
            val exit = proc.waitFor()
            exit == 0 && outputFinal.exists() && outputFinal.length() > 1024L
        }.getOrDefault(false)
    }

    private fun probeTotalLength(url: String, userAgent: String): Long {
        val clenMatch = Regex("""[?&]clen=(\d+)""").find(url)?.groupValues?.getOrNull(1)?.toLongOrNull()
        if (clenMatch != null && clenMatch > 0L) return clenMatch

        val req = Request.Builder()
            .url(url)
            .header("Range", "bytes=0-0")
            .apply { if (userAgent.isNotBlank()) header("User-Agent", userAgent) }
            .get()
            .build()
        return runCatching {
            downloadHttp.newCall(req).execute().use { resp ->
                val cr = resp.header("Content-Range") ?: return@use -1L
                cr.substringAfterLast('/', "").toLongOrNull() ?: -1L
            }
        }.getOrDefault(-1L)
    }

    private fun fetchRangeChunk(url: String, userAgent: String, start: Long, end: Long): ByteArray? {
        repeat(2) {
            val req = Request.Builder()
                .url(url)
                .header("Range", "bytes=$start-$end")
                .apply { if (userAgent.isNotBlank()) header("User-Agent", userAgent) }
                .get()
                .build()
            val result = runCatching {
                downloadHttp.newCall(req).execute().use { resp ->
                    when {
                        resp.code == 416 -> ByteArray(0)
                        resp.isSuccessful -> resp.body.bytes()
                        else -> null
                    }
                }
            }.getOrNull()
            if (result != null) return result
        }
        return null
    }

    fun downloadAll(songs: List<Song>) {
        songs.forEach { song ->
            if (!isDownloaded(song.id) && !isDownloading(song.id)) {
                startDownload(song)
            }
        }
    }

    fun cancelDownload(songId: String) {
        downloadJobs.remove(songId)?.cancel()
        downloadingIds.remove(songId)
        val safeId = songId.replace(Regex("""[^A-Za-z0-9_-]"""), "_")
        File(downloadsDir, "$safeId.m4a.part").delete()
        File(downloadsDir, "$safeId.webm.part").delete()
    }

    fun removeDownload(songId: String) {
        val removed = downloadedById.remove(songId)
        downloadedSongs.removeAll { it.song.id == songId }
        if (removed != null) {
            scope.launch(Dispatchers.IO) {
                runCatching { File(removed.filePath).delete() }
            }
        }
        scheduleSave()
    }

    fun clearAllDownloads() {
        downloadJobs.values.forEach { it.cancel() }
        downloadJobs.clear()
        downloadingIds.clear()
        downloadedById.clear()
        val oldEntries = downloadedSongs.toList()
        downloadedSongs.clear()
        scope.launch(Dispatchers.IO) {
            oldEntries.forEach { runCatching { File(it.filePath).delete() } }
            downloadsDir.listFiles()?.forEach { it.delete() }
        }
        scheduleSave()
    }

    fun toggleLike(song: Song) {
        if (song.id in likedIds) {
            likedIds.remove(song.id)
            likedSongs.removeAll { it.id == song.id }
        } else {
            likedIds.add(song.id)
            likedSongs.add(0, song)
        }
        scheduleSave()
    }

    fun recordHistory(song: Song) {
        history.removeAll { it.id == song.id }
        history.add(0, song)
        if (history.size > 100) {
            history.removeRange(100, history.size)
        }
        scheduleSave()
    }

    fun createPlaylist(name: String, initialSong: Song? = null): LocalPlaylist {
        val trimmed = name.trim().ifBlank { "My Aura Mix" }
        val created = LocalPlaylist(
            id = "local_${UUID.randomUUID().toString().take(8)}",
            name = trimmed,
            thumbnailUrl = initialSong?.thumbnailUrl.orEmpty(),
            songs = if (initialSong != null) listOf(initialSong) else emptyList(),
        )
        playlists.add(0, created)
        scheduleSave()
        return created
    }

    fun addSongToPlaylist(playlistId: String, song: Song) {
        val idx = playlists.indexOfFirst { it.id == playlistId }
        if (idx < 0) return
        val existing = playlists[idx]
        if (existing.songs.any { it.id == song.id }) return
        val updated = existing.copy(
            songs = existing.songs + song,
            thumbnailUrl = existing.thumbnailUrl.ifBlank { song.thumbnailUrl },
        )
        playlists[idx] = updated
        scheduleSave()
    }

    fun removeSongFromPlaylist(playlistId: String, songId: String) {
        val idx = playlists.indexOfFirst { it.id == playlistId }
        if (idx < 0) return
        val existing = playlists[idx]
        playlists[idx] = existing.copy(songs = existing.songs.filterNot { it.id == songId })
        scheduleSave()
    }

    fun deletePlaylist(playlistId: String) {
        playlists.removeAll { it.id == playlistId }
        scheduleSave()
    }

    fun toggleSaveAlbum(album: SavedAlbum) {
        if (album.id in savedAlbumIds) {
            savedAlbumIds.remove(album.id)
            savedAlbums.removeAll { it.id == album.id }
        } else {
            savedAlbumIds.add(album.id)
            savedAlbums.add(0, album)
        }
        scheduleSave()
    }

    fun toggleSaveArtist(artist: SavedArtist) {
        if (artist.id in savedArtistIds) {
            savedArtistIds.remove(artist.id)
            savedArtists.removeAll { it.id == artist.id }
        } else {
            savedArtistIds.add(artist.id)
            savedArtists.add(0, artist)
        }
        scheduleSave()
    }

    fun updatePreferences(transform: (DesktopPreferences) -> DesktopPreferences) {
        preferences = transform(preferences)
        scheduleSave()
    }

    fun clearHistory() {
        history.clear()
        scheduleSave()
    }

    private fun loadFromDisk() {
        if (!storeFile.exists()) return
        runCatching {
            val snapshot = json.decodeFromString<LibrarySnapshot>(storeFile.readText())
            likedSongs.clear()
            likedSongs.addAll(snapshot.likedSongs)
            likedIds.clear()
            snapshot.likedSongs.forEach { likedIds.add(it.id) }

            playlists.clear()
            playlists.addAll(snapshot.playlists)

            savedAlbums.clear()
            savedAlbums.addAll(snapshot.savedAlbums)
            savedAlbumIds.clear()
            snapshot.savedAlbums.forEach { savedAlbumIds.add(it.id) }

            savedArtists.clear()
            savedArtists.addAll(snapshot.savedArtists)
            savedArtistIds.clear()
            snapshot.savedArtists.forEach { savedArtistIds.add(it.id) }

            history.clear()
            history.addAll(snapshot.history)

            downloadedSongs.clear()
            downloadedById.clear()
            snapshot.downloadedSongs.forEach { entry ->
                val f = File(entry.filePath)
                if (f.exists() && f.length() > 1024L) {
                    downloadedSongs.add(entry)
                    downloadedById[entry.song.id] = entry
                }
            }

            preferences = snapshot.preferences
        }
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        val snapshot = LibrarySnapshot(
            likedSongs = likedSongs.toList(),
            playlists = playlists.toList(),
            savedAlbums = savedAlbums.toList(),
            savedArtists = savedArtists.toList(),
            history = history.toList(),
            downloadedSongs = downloadedSongs.toList(),
            preferences = preferences,
        )
        saveJob = scope.launch(Dispatchers.IO) {
            delay(250)
            runCatching {
                storeFile.writeText(json.encodeToString(snapshot))
            }
        }
    }
}
