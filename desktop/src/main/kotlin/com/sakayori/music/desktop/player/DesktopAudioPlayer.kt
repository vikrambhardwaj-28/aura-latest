package com.sakayori.music.desktop.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sakayori.innertube.YouTube
import com.sakayori.innertube.models.WatchEndpoint
import com.sakayori.kugou.KuGou
import com.sakayori.lrclib.LrcLib
import com.sakayori.music.desktop.data.DesktopLibraryStore
import com.sakayori.music.desktop.model.LyricLine
import com.sakayori.music.desktop.model.RepeatMode
import com.sakayori.music.desktop.model.Song
import com.sakayori.music.desktop.model.toDesktopSong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.Collections

/**
 * Full-featured macOS audio player powered by bundled native Swift AVPlayer + MPRemoteCommandCenter
 * with live InnerTube stream resolution, Auto-Radio queue extension, and LRCLIB + KuGou synced lyrics.
 */
class DesktopAudioPlayer(
    private val scope: CoroutineScope,
    private val libraryStore: DesktopLibraryStore,
) {
    var currentSong by mutableStateOf<Song?>(null)
        private set

    var isPlaying by mutableStateOf(false)
        private set

    var isBuffering by mutableStateOf(false)
        private set

    var playbackError by mutableStateOf<String?>(null)
        private set

    var currentPositionSeconds by mutableIntStateOf(0)
        private set

    var currentDurationSeconds by mutableIntStateOf(0)
        private set

    var volume by mutableFloatStateOf(0.85f)
        private set

    var isMuted by mutableStateOf(false)
        private set

    var isShuffle by mutableStateOf(false)
        private set

    var repeatMode by mutableStateOf(RepeatMode.OFF)
        private set

    val queue = mutableStateListOf<Song>()
    var queueIndex by mutableIntStateOf(0)
        private set

    var lyricsLines by mutableStateOf<List<LyricLine>>(emptyList())
        private set

    var isLyricsLoading by mutableStateOf(false)
        private set

    var lyricsSourceName by mutableStateOf<String?>(null)
        private set

    var sleepTimerRemainingSeconds by mutableIntStateOf(-1)
        private set

    var sleepTimerEndOfTrack by mutableStateOf(false)
        private set

    val sleepTimerActive: Boolean
        get() = sleepTimerRemainingSeconds > 0 || sleepTimerEndOfTrack

    private val lyricsCache = Collections.synchronizedMap(
        object : LinkedHashMap<String, Pair<String, List<LyricLine>>>(32, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, Pair<String, List<LyricLine>>>?,
            ): Boolean = size > 40
        }
    )

    private var playJob: Job? = null
    private var lyricsJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var daemonProcess: Process? = null
    private var daemonWriter: BufferedWriter? = null
    private var daemonReaderJob: Job? = null
    private var daemonStderrJob: Job? = null
    private var daemonStartError: String? = null
    private var lastStderrLine: String? = null
    private var authoritativeDurationSeconds: Int = 0
    private var endTriggeredForTrack: Boolean = false
    private var currentTrackGen: Int = 0
    private var retryCountForCurrentTrack: Int = 0
    private var desiredPlaying: Boolean = false
    private var ignorePosUntilMs: Long = 0L
    private var ignorePlayStateUntilMs: Long = 0L
    private val commandExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "aura-audio-cmd").apply { isDaemon = true }
    }

    init {
        ensureDaemonStarted()
    }

    fun setQueue(songs: List<Song>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        queue.clear()
        queue.addAll(songs)
        queueIndex = startIndex.coerceIn(0, songs.size - 1)
        playSongAtCurrentIndex()
    }

    fun playSingleSong(song: Song) {
        queue.clear()
        queue.add(song)
        queueIndex = 0
        playSongAtCurrentIndex()

        if (libraryStore.preferences.autoRadioQueue) {
            scope.launch(Dispatchers.IO) {
                YouTube.next(WatchEndpoint(videoId = song.id)).onSuccess { nextResult ->
                    val additions = nextResult.items
                        .map { it.toDesktopSong() }
                        .filter { it.id != song.id }
                        .distinctBy { it.id }
                    withContext(Dispatchers.Main) {
                        if (currentSong?.id == song.id && queue.size <= 1) {
                            queue.addAll(additions)
                        }
                    }
                }
            }
        }
    }

    fun addToQueue(song: Song) {
        if (queue.none { it.id == song.id }) {
            queue.add(song)
        }
        if (currentSong == null) {
            queueIndex = 0
            playSongAtCurrentIndex()
        }
    }

    fun playNextInQueue(song: Song) {
        if (queue.isEmpty()) {
            playSingleSong(song)
            return
        }
        val insertAt = (queueIndex + 1).coerceAtMost(queue.size)
        queue.add(insertAt, song)
    }

    fun removeFromQueue(index: Int) {
        if (index !in queue.indices) return
        if (index == queueIndex) {
            queue.removeAt(index)
            if (queue.isEmpty()) {
                stop()
            } else {
                queueIndex = index.coerceAtMost(queue.lastIndex)
                playSongAtCurrentIndex()
            }
        } else {
            queue.removeAt(index)
            if (index < queueIndex) queueIndex--
        }
    }

    fun jumpToQueueIndex(index: Int) {
        if (index !in queue.indices) return
        queueIndex = index
        playSongAtCurrentIndex()
    }

    fun togglePlayPause() {
        if (currentSong == null) {
            if (queue.isNotEmpty()) playSongAtCurrentIndex()
            return
        }
        if (isPlaying) pause() else resume()
    }

    fun pause() {
        desiredPlaying = false
        isPlaying = false
        isBuffering = false
        ignorePlayStateUntilMs = System.currentTimeMillis() + 650L
        sendDaemonCommand("PAUSE")
    }

    fun resume() {
        if (currentSong == null) {
            if (queue.isNotEmpty()) playSongAtCurrentIndex()
            return
        }
        desiredPlaying = true
        isPlaying = true
        ignorePlayStateUntilMs = System.currentTimeMillis() + 650L
        sendDaemonCommand("RESUME")
    }

    fun stop() {
        playJob?.cancel()
        currentTrackGen++
        desiredPlaying = false
        isPlaying = false
        isBuffering = false
        currentSong = null
        currentPositionSeconds = 0
        currentDurationSeconds = 0
        lyricsLines = emptyList()
        sendDaemonCommand("STOP")
    }

    fun next(fromAutoEnd: Boolean = false) {
        if (queue.isEmpty()) return
        if (fromAutoEnd && sleepTimerEndOfTrack) {
            sleepTimerEndOfTrack = false
            pause()
            currentPositionSeconds = currentDurationSeconds
            return
        }
        if (fromAutoEnd && repeatMode == RepeatMode.ONE) {
            seekTo(0)
            resume()
            return
        }
        if (queueIndex + 1 < queue.size) {
            queueIndex = if (isShuffle && queue.size > 1) {
                generateSequence { queue.indices.random() }.first { it != queueIndex }
            } else {
                queueIndex + 1
            }
            playSongAtCurrentIndex()
        } else if (repeatMode == RepeatMode.ALL) {
            queueIndex = 0
            playSongAtCurrentIndex()
        } else if (!fromAutoEnd) {
            queueIndex = 0
            playSongAtCurrentIndex()
        } else {
            pause()
            currentPositionSeconds = currentDurationSeconds
        }
    }

    fun previous() {
        if (queue.isEmpty()) return
        if (currentPositionSeconds > 3) {
            seekTo(0)
            return
        }
        queueIndex = if (queueIndex - 1 < 0) queue.lastIndex else queueIndex - 1
        playSongAtCurrentIndex()
    }

    fun seekTo(seconds: Int) {
        val maxDur = currentDurationSeconds.coerceAtLeast(authoritativeDurationSeconds).coerceAtLeast(1)
        val clamped = seconds.coerceIn(0, maxDur)
        currentPositionSeconds = clamped
        ignorePosUntilMs = System.currentTimeMillis() + 750L
        sendDaemonCommand("SEEK|$clamped")
    }

    fun updateVolume(newVolume: Float) {
        volume = newVolume.coerceIn(0f, 1f)
        if (volume > 0f) isMuted = false
        sendDaemonCommand("VOL|${if (isMuted) 0f else volume}")
    }

    fun toggleMute() {
        isMuted = !isMuted
        sendDaemonCommand("VOL|${if (isMuted) 0f else volume}")
    }

    fun toggleShuffle() {
        isShuffle = !isShuffle
    }

    fun cycleRepeatMode() {
        repeatMode = when (repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
    }

    fun reloadLyricsIfNeeded() {
        val song = currentSong ?: return
        if (lyricsLines.isEmpty() && !isLyricsLoading) {
            loadLyrics(song)
        }
    }

    fun applyEqualizer(enabled: Boolean, bandsDb: List<Float>, presetName: String = "Custom") {
        val clamped = (0 until 5).map { idx -> (bandsDb.getOrNull(idx) ?: 0f).coerceIn(-12f, 12f) }
        libraryStore.updatePreferences {
            it.copy(eqEnabled = enabled, eqBandsDb = clamped, eqPreset = presetName)
        }
        pushEqualizerToDaemon(enabled, clamped)
    }

    private fun pushEqualizerToDaemon(enabled: Boolean, bandsDb: List<Float>) {
        val flag = if (enabled) 1 else 0
        val padded = (0 until 5).map { (bandsDb.getOrNull(it) ?: 0f).coerceIn(-12f, 12f) }
        sendDaemonCommand("EQ|$flag|${padded.joinToString("|")}")
    }

    fun applyPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        libraryStore.updatePreferences { it.copy(playbackSpeed = clamped) }
        sendDaemonCommand("RATE|$clamped")
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        sleepTimerEndOfTrack = false
        if (minutes <= 0) {
            sleepTimerRemainingSeconds = -1
            return
        }
        sleepTimerRemainingSeconds = minutes * 60
        sleepTimerJob = scope.launch {
            while (sleepTimerRemainingSeconds > 0) {
                delay(1_000L)
                sleepTimerRemainingSeconds--
                if (sleepTimerRemainingSeconds in 1..2 && isPlaying && !isMuted) {
                    val factor = if (sleepTimerRemainingSeconds == 2) 0.55f else 0.2f
                    sendDaemonCommand("VOL|${(volume * factor).coerceIn(0f, 1f)}")
                }
            }
            sleepTimerRemainingSeconds = -1
            pause()
            sendDaemonCommand("VOL|${if (isMuted) 0f else volume}")
        }
    }

    fun startSleepTimerEndOfTrack() {
        sleepTimerJob?.cancel()
        sleepTimerRemainingSeconds = -1
        sleepTimerEndOfTrack = true
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerRemainingSeconds = -1
        sleepTimerEndOfTrack = false
        sendDaemonCommand("VOL|${if (isMuted) 0f else volume}")
    }

    fun shutdown() {
        playJob?.cancel()
        lyricsJob?.cancel()
        sleepTimerJob?.cancel()
        runCatching {
            daemonWriter?.apply {
                write("QUIT")
                newLine()
                flush()
            }
        }
        commandExecutor.shutdownNow()
        daemonProcess?.destroyForcibly()
        daemonProcess = null
        daemonReaderJob?.cancel()
        daemonStderrJob?.cancel()
        LocalStreamProxy.shutdown()
    }

    private fun playSongAtCurrentIndex(isRetry: Boolean = false) {
        val song = queue.getOrNull(queueIndex) ?: return
        currentTrackGen++
        val gen = currentTrackGen
        retryCountForCurrentTrack = if (isRetry) retryCountForCurrentTrack + 1 else 0
        currentSong = song
        currentPositionSeconds = 0
        authoritativeDurationSeconds = song.durationSeconds
        currentDurationSeconds = song.durationSeconds
        endTriggeredForTrack = false
        desiredPlaying = true
        ignorePosUntilMs = 0L
        ignorePlayStateUntilMs = System.currentTimeMillis() + 500L
        playbackError = null
        isBuffering = true
        isPlaying = true
        sendDaemonCommand("STOP")
        libraryStore.recordHistory(song)
        if (libraryStore.preferences.autoLoadLyrics) {
            loadLyrics(song)
        } else {
            lyricsLines = emptyList()
            lyricsSourceName = null
        }

        playJob?.cancel()
        playJob = scope.launch {
            val offlineFile = libraryStore.getDownloadedFile(song.id)
            if (offlineFile != null) {
                if (!ensureDaemonStarted()) {
                    failTrackPlayback(gen, song.id, daemonStartError ?: "Audio engine unavailable")
                    return@launch
                }
                if (gen != currentTrackGen) return@launch
                sendDaemonCommand("VOL|${if (isMuted) 0f else volume}")
                val safeTitle = song.title.replace("|", " ").replace("\n", " ")
                val safeArtist = song.artist.replace("|", " ").replace("\n", " ")
                val safeAlbum = song.album.replace("|", " ").replace("\n", " ")
                val isWin = System.getProperty("os.name").orEmpty().lowercase().contains("win")
                val localUriOrPath = if (isWin) offlineFile.absolutePath else offlineFile.toURI().toString()
                sendDaemonCommand("PLAY|$gen|$localUriOrPath||$safeTitle|$safeArtist|$safeAlbum")
                return@launch
            }

            val streamResult = StreamResolver.resolve(
                videoId = song.id,
                highQuality = libraryStore.preferences.highQualityAudio,
            )
            streamResult.onSuccess { stream ->
                if (currentSong?.id != song.id || gen != currentTrackGen) return@onSuccess
                if (stream.durationSeconds > 0) {
                    authoritativeDurationSeconds = stream.durationSeconds
                    currentDurationSeconds = stream.durationSeconds
                }
                if (!ensureDaemonStarted()) {
                    failTrackPlayback(gen, song.id, daemonStartError ?: "Audio engine unavailable")
                    return@onSuccess
                }
                sendDaemonCommand("VOL|${if (isMuted) 0f else volume}")
                val safeTitle = song.title.replace("|", " ").replace("\n", " ")
                val safeArtist = song.artist.replace("|", " ").replace("\n", " ")
                val safeAlbum = song.album.replace("|", " ").replace("\n", " ")
                val isWin = System.getProperty("os.name").orEmpty().lowercase().contains("win")
                val targetUrl = LocalStreamProxy.register(
                    gen = gen,
                    url = stream.url,
                    userAgent = stream.userAgent,
                    mimeType = stream.mimeType,
                    contentLength = stream.contentLength,
                ) ?: stream.url
                sendDaemonCommand("PLAY|$gen|$targetUrl|${stream.userAgent}|$safeTitle|$safeArtist|$safeAlbum")
            }.onFailure { err ->
                failTrackPlayback(gen, song.id, err.message ?: "Unable to stream track")
            }
        }
    }

    private fun failTrackPlayback(gen: Int, songId: String, message: String) {
        if (currentSong?.id == songId && gen == currentTrackGen) {
            desiredPlaying = false
            isBuffering = false
            isPlaying = false
            playbackError = message
        }
    }

    private fun loadLyrics(song: Song) {
        lyricsCache[song.id]?.let { (src, lines) ->
            lyricsSourceName = src
            lyricsLines = lines
            isLyricsLoading = false
            return
        }
        lyricsLines = emptyList()
        lyricsSourceName = null
        isLyricsLoading = true

        lyricsJob?.cancel()
        lyricsJob = scope.launch(Dispatchers.IO) {
            val dur = song.durationSeconds.takeIf { it > 0 } ?: -1
            val primaryArtist = song.artist
                .split(",", "&", " ft.", " feat.", " x ", " X ", limit = 2)
                .firstOrNull()
                ?.trim()
                ?.ifBlank { song.artist }
                ?: song.artist
            var foundSource: String? = null
            var parsed: List<LyricLine> = emptyList()

            LrcLib.getLyrics(
                title = song.title,
                artist = primaryArtist,
                duration = dur,
                album = song.album.ifBlank { null },
            ).onSuccess { raw ->
                val lines = parseLrcLyrics(raw)
                if (lines.isNotEmpty()) {
                    foundSource = "LRCLIB"
                    parsed = lines
                }
            }

            if (parsed.isEmpty()) {
                KuGou.getLyrics(
                    title = song.title,
                    artist = primaryArtist,
                    duration = dur,
                    album = song.album.ifBlank { null },
                ).onSuccess { raw ->
                    val lines = parseLrcLyrics(raw)
                    if (lines.isNotEmpty()) {
                        foundSource = "KuGou"
                        parsed = lines
                    }
                }
            }

            if (parsed.isEmpty()) {
                val ytEndpoint = YouTube.next(WatchEndpoint(videoId = song.id)).getOrNull()?.lyricsEndpoint
                val ytRaw = ytEndpoint?.let { YouTube.lyrics(it).getOrNull() }
                if (!ytRaw.isNullOrBlank()) {
                    val lines = parseLrcLyrics(ytRaw)
                    if (lines.isNotEmpty()) {
                        foundSource = "YouTube Music"
                        parsed = lines
                    }
                }
            }

            withContext(Dispatchers.Main) {
                if (currentSong?.id == song.id) {
                    isLyricsLoading = false
                    lyricsSourceName = foundSource
                    lyricsLines = parsed
                }
            }
            if (foundSource != null && parsed.isNotEmpty()) {
                lyricsCache[song.id] = foundSource to parsed
            }
        }
    }

    private fun parseLrcLyrics(raw: String): List<LyricLine> {
        val lrcRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
        val synced = mutableListOf<LyricLine>()
        val plain = mutableListOf<LyricLine>()

        raw.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@forEach
            val matches = lrcRegex.findAll(trimmed).toList()
            if (matches.isEmpty()) {
                if (!trimmed.startsWith("[")) {
                    plain.add(LyricLine(timestampSeconds = 0, timestampMs = 0L, text = trimmed))
                }
                return@forEach
            }
            val lyricText = trimmed.replace(lrcRegex, "").trim()
            if (lyricText.isEmpty()) return@forEach
            for (m in matches) {
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues.getOrNull(3).orEmpty()
                val fracMs = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val totalMs = min * 60_000L + sec * 1_000L + fracMs
                synced.add(
                    LyricLine(
                        timestampSeconds = (totalMs / 1000L).toInt(),
                        timestampMs = totalMs,
                        text = lyricText,
                    )
                )
            }
        }
        return if (synced.isNotEmpty()) synced.sortedBy { it.timestampMs } else plain
    }

    private fun ensureDaemonStarted(): Boolean {
        if (daemonProcess?.isAlive == true && daemonWriter != null) return true
        val cmd = resolveAudioDaemonCommand()
        if (cmd == null) {
            daemonStartError = "Audio engine binary not found"
            return false
        }
        return runCatching {
            val proc = ProcessBuilder(cmd)
                .redirectErrorStream(false)
                .start()
            daemonProcess = proc
            daemonWriter = BufferedWriter(OutputStreamWriter(proc.outputStream, Charsets.UTF_8))
            daemonStartError = null
            lastStderrLine = null
            val prefs = libraryStore.preferences
            pushEqualizerToDaemon(prefs.eqEnabled, prefs.eqBandsDb)
            if (kotlin.math.abs(prefs.playbackSpeed - 1.0f) > 0.01f) {
                sendDaemonCommand("RATE|${prefs.playbackSpeed}")
            }
            daemonStderrJob?.cancel()
            daemonStderrJob = scope.launch(Dispatchers.IO) {
                runCatching {
                    val errReader = BufferedReader(InputStreamReader(proc.errorStream, Charsets.UTF_8))
                    while (true) {
                        val errLine = errReader.readLine() ?: break
                        if (errLine.isNotBlank()) lastStderrLine = errLine
                    }
                }
            }
            daemonReaderJob?.cancel()
            daemonReaderJob = scope.launch(Dispatchers.IO) {
                val reader = BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8))
                while (true) {
                    val line = reader.readLine() ?: break
                    handleDaemonEvent(line)
                }
                val exitCode = runCatching { proc.waitFor() }.getOrNull()
                withContext(Dispatchers.Main) {
                    if (daemonProcess === proc) {
                        daemonWriter = null
                        daemonProcess = null
                        if (desiredPlaying && playbackError == null) {
                            playbackError = lastStderrLine?.let { "Audio engine exited: $it" }
                                ?: "Audio engine exited (code ${exitCode ?: -1})"
                            isPlaying = false
                            isBuffering = false
                            desiredPlaying = false
                        }
                    }
                }
            }
            true
        }.getOrElse { err ->
            daemonStartError = err.message ?: "Failed to launch audio engine"
            false
        }
    }

    private fun handleDaemonEvent(line: String) {
        scope.launch(Dispatchers.Main) {
            val now = System.currentTimeMillis()
            when {
                line == "STARTED" || line.startsWith("STARTED|") -> {
                    val gen = line.substringAfter('|', "-1").toIntOrNull()
                    if (gen != null && gen != -1 && gen != currentTrackGen) return@launch
                    isBuffering = false
                    isPlaying = desiredPlaying
                }
                line == "ENDED" || line.startsWith("ENDED|") -> {
                    val gen = line.substringAfter('|', "-1").toIntOrNull()
                    if (gen != null && gen != -1 && gen != currentTrackGen) return@launch
                    if (!endTriggeredForTrack) {
                        endTriggeredForTrack = true
                        next(fromAutoEnd = true)
                    }
                }
                line.startsWith("ERR|") -> {
                    val parts = line.split("|", limit = 3)
                    val maybeGen = parts.getOrNull(1)?.toIntOrNull()
                    val errMsg = parts.getOrNull(2) ?: line.removePrefix("ERR|")
                    if (maybeGen != null) {
                        if (maybeGen != currentTrackGen) return@launch
                        val active = currentSong
                        if (active != null && retryCountForCurrentTrack < 1 && libraryStore.getDownloadedFile(active.id) == null) {
                            StreamResolver.invalidate(active.id)
                            playSongAtCurrentIndex(isRetry = true)
                            return@launch
                        }
                        isBuffering = false
                        isPlaying = false
                        desiredPlaying = false
                        playbackError = errMsg
                    } else {
                        isBuffering = false
                        playbackError = errMsg
                    }
                }
                line == "CMD|PLAY" -> resume()
                line == "CMD|PAUSE" -> pause()
                line == "CMD|TOGGLE" -> togglePlayPause()
                line == "CMD|NEXT" -> next()
                line == "CMD|PREV" -> previous()
                line.startsWith("POS|") -> {
                    val parts = line.split("|")
                    val (gen, offset) = if (parts.size >= 6) {
                        (parts[1].toIntOrNull() ?: 0) to 1
                    } else if (parts.size >= 5) {
                        currentTrackGen to 0
                    } else {
                        return@launch
                    }
                    if (gen != currentTrackGen) return@launch

                    val rawPos = parts[1 + offset].toDoubleOrNull() ?: 0.0
                    val pos = rawPos.toInt()
                    val dur = parts[2 + offset].toDoubleOrNull()?.toInt() ?: 0
                    val playing = parts[3 + offset] == "1"
                    val buffering = parts[4 + offset] == "1"

                    // Ignore AVPlayer's doubled fragmented-MP4 header duration when YouTube duration is known
                    val effectiveDur = if (authoritativeDurationSeconds > 0) {
                        authoritativeDurationSeconds
                    } else {
                        dur
                    }
                    if (effectiveDur > 0 && currentDurationSeconds != effectiveDur) {
                        currentDurationSeconds = effectiveDur
                    }

                    if (effectiveDur > 0 && ((pos >= effectiveDur && !playing) || pos >= effectiveDur + 1)) {
                        currentPositionSeconds = effectiveDur
                        if (!endTriggeredForTrack) {
                            endTriggeredForTrack = true
                            next(fromAutoEnd = true)
                        }
                        return@launch
                    }

                    if (now >= ignorePosUntilMs) {
                        currentPositionSeconds = if (effectiveDur > 0) pos.coerceIn(0, effectiveDur) else pos.coerceAtLeast(0)
                    }
                    if (now >= ignorePlayStateUntilMs) {
                        isPlaying = playing
                    }
                    isBuffering = buffering && desiredPlaying
                }
            }
        }
    }

    private fun sendDaemonCommand(cmd: String) {
        val writer = daemonWriter ?: return
        commandExecutor.execute {
            runCatching {
                writer.write(cmd)
                writer.newLine()
                writer.flush()
            }
        }
    }

    private fun resolveAudioDaemonCommand(): List<String>? {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        val targetDir = File(System.getProperty("user.home"), ".aura-music/bin").apply { mkdirs() }

        if (os.contains("win")) {
            // 1. Prefer bundled native C# + libmpv engine in Compose app resources directory
            val appResDir = System.getProperty("compose.application.resources.dir")?.let(::File)
            val jarParentDir = runCatching {
                File(DesktopAudioPlayer::class.java.protectionDomain.codeSource.location.toURI()).parentFile
            }.getOrNull()
            val bundledExeCandidates = listOfNotNull(
                appResDir?.let { File(it, "aura-win-audio.exe") },
                jarParentDir?.let { File(it, "resources/aura-win-audio.exe") },
                jarParentDir?.parentFile?.let { File(it, "app/resources/aura-win-audio.exe") },
                File("desktop/resources-bundle/windows/aura-win-audio.exe"),
                File("desktop/windows/aura-win-audio.exe"),
            )
            bundledExeCandidates.firstOrNull { it.isFile }?.let { exe ->
                return listOf(exe.absolutePath)
            }

            // 2. Check classpath resources for aura-win-audio.exe + libmpv-2.dll
            val exeStream = javaClass.getResourceAsStream("/windows/aura-win-audio.exe")
            val dllStream = javaClass.getResourceAsStream("/windows/libmpv-2.dll")
            if (exeStream != null) {
                val exeTarget = File(targetDir, "aura-win-audio.exe")
                val exeBytes = exeStream.use { it.readBytes() }
                val existingExe = if (exeTarget.exists()) runCatching { exeTarget.readBytes() }.getOrNull() else null
                if (existingExe == null || !existingExe.contentEquals(exeBytes)) {
                    exeTarget.writeBytes(exeBytes)
                }
                if (dllStream != null) {
                    val dllTarget = File(targetDir, "libmpv-2.dll")
                    val dllBytes = dllStream.use { it.readBytes() }
                    val existingDll = if (dllTarget.exists()) runCatching { dllTarget.readBytes() }.getOrNull() else null
                    if (existingDll == null || !existingDll.contentEquals(dllBytes)) {
                        dllTarget.writeBytes(dllBytes)
                    }
                }
                return listOf(exeTarget.absolutePath)
            }

            // 3. Fallback PowerShell WPF engine (development / source run without compiled exe)
            val scriptFile = File(targetDir, "aura_win_audio.ps1")
            val stream = javaClass.getResourceAsStream("/windows/aura_win_audio.ps1")
            if (stream != null) {
                val bytes = stream.use { it.readBytes() }
                val existing = if (scriptFile.exists()) runCatching { scriptFile.readBytes() }.getOrNull() else null
                if (existing == null || !existing.contentEquals(bytes)) {
                    scriptFile.writeBytes(bytes)
                }
            } else {
                val devScript = File("desktop/src/main/resources/windows/aura_win_audio.ps1")
                if (devScript.exists()) devScript.copyTo(scriptFile, overwrite = true)
            }
            if (!scriptFile.exists()) return null
            return listOf(
                "powershell.exe",
                "-NoProfile",
                "-NonInteractive",
                "-STA",
                "-WindowStyle",
                "Hidden",
                "-ExecutionPolicy",
                "Bypass",
                "-File",
                scriptFile.absolutePath,
            )
        }

        val targetFile = File(targetDir, "aura-audio")
        val stream = javaClass.getResourceAsStream("/macos/aura-audio")
        if (stream != null) {
            val bytes = stream.use { it.readBytes() }
            val existing = if (targetFile.exists()) runCatching { targetFile.readBytes() }.getOrNull() else null
            if (existing == null || !existing.contentEquals(bytes)) {
                targetFile.writeBytes(bytes)
                targetFile.setExecutable(true)
            }
            return listOf(targetFile.absolutePath)
        }
        val devBinary = File("desktop/src/main/resources/macos/aura-audio")
        if (devBinary.canExecute()) return listOf(devBinary.absolutePath)
        return targetFile.takeIf { it.canExecute() }?.let { listOf(it.absolutePath) }
    }
}
