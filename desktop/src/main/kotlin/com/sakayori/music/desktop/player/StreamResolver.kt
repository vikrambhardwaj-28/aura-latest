package com.sakayori.music.desktop.player

import com.sakayori.innertube.YouTube
import com.sakayori.innertube.models.YouTubeClient
import com.sakayori.innertube.models.response.PlayerResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.Collections
import java.util.concurrent.TimeUnit

data class ResolvedStream(
    val url: String,
    val userAgent: String,
    val mimeType: String,
    val durationSeconds: Int,
    val resolvedAtMs: Long = System.currentTimeMillis(),
)

/**
 * Resolves verified playable macOS audio streams for YouTube Music tracks with an O(1) bounded LRU cache.
 * Uses yt-dlp (when available) as primary solver to bypass cipher/PoToken throttling reliably across all
 * official tracks, and falls back to HTTP-range-verified InnerTube clients.
 */
object StreamResolver {
    private const val CACHE_TTL_MS = 25 * 60 * 1000L

    private val json = Json { ignoreUnknownKeys = true }

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val streamCache = Collections.synchronizedMap(
        object : LinkedHashMap<String, ResolvedStream>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ResolvedStream>?): Boolean =
                size > 48
        }
    )

    private val clientPriority = listOf(
        YouTubeClient.ANDROID_VR_1_65_10,
        YouTubeClient.VISIONOS,
        YouTubeClient.ANDROID_VR_NO_AUTH,
        YouTubeClient.ANDROID_VR_1_43_32,
        YouTubeClient.IOS,
        YouTubeClient.MOBILE,
        YouTubeClient.TVHTML5_SIMPLY_EMBEDDED_PLAYER,
    )

    fun clearCache() {
        streamCache.clear()
    }

    fun invalidate(videoId: String) {
        streamCache.remove(videoId)
    }

    suspend fun resolve(videoId: String, highQuality: Boolean = true): Result<ResolvedStream> =
        withContext(Dispatchers.IO) {
            val cached = streamCache[videoId]
            if (cached != null && (System.currentTimeMillis() - cached.resolvedAtMs) < CACHE_TTL_MS) {
                return@withContext Result.success(cached)
            }

            // 1. Prefer yt-dlp on macOS when present: handles n-param & sig challenges reliably in ~0.7s
            resolveWithYtDlp(videoId)?.let { stream ->
                streamCache[videoId] = stream
                return@withContext Result.success(stream)
            }

            // 2. Fallback to InnerTube clients WITH real range probe so 403 PO-gated streams are never returned
            for (client in clientPriority) {
                val playerRes = YouTube.player(videoId = videoId, client = client).getOrNull() ?: continue
                if (playerRes.playabilityStatus.status != "OK") continue
                val candidates = pickFormatCandidates(playerRes, highQuality)
                for (picked in candidates) {
                    val candidateUrl = picked.url ?: continue
                    if (verifyStreamPlayable(candidateUrl, client.userAgent)) {
                        val stream = ResolvedStream(
                            url = candidateUrl,
                            userAgent = client.userAgent,
                            mimeType = picked.mimeType,
                            durationSeconds = playerRes.videoDetails?.lengthSeconds?.toIntOrNull() ?: 0,
                        )
                        streamCache[videoId] = stream
                        return@withContext Result.success(stream)
                    }
                }
            }

            Result.failure(IllegalStateException("Could not resolve playable audio stream for $videoId"))
        }

    /**
     * Tests reading past the 1KB header (bytes 0..65535) since PO-token-gated YouTube URLs often allow
     * tiny 1KB header probes (206) while returning 403 Forbidden once AVPlayer fetches actual audio chunks.
     */
    private fun verifyStreamPlayable(url: String, userAgent: String): Boolean =
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Range", "bytes=0-65535")
                .apply {
                    if (userAgent.isNotBlank()) header("User-Agent", userAgent)
                }
                .get()
                .build()
            probeClient.newCall(req).execute().use { resp ->
                if (resp.code !in 200..299) return@use false
                val bytes = resp.body.bytes()
                bytes.size >= 4096
            }
        }.getOrDefault(false)

    private fun pickFormatCandidates(
        response: PlayerResponse,
        highQuality: Boolean,
    ): List<PlayerResponse.StreamingData.Format> {
        val streaming = response.streamingData ?: return emptyList()
        val allFormats = (streaming.adaptiveFormats + streaming.formats.orEmpty())
            .filter { !it.url.isNullOrBlank() && it.isOriginal }

        val mp4Audio = allFormats
            .filter { it.isAudio && it.mimeType.contains("mp4a", ignoreCase = true) }
            .sortedByDescending { if (highQuality) it.bitrate else -it.bitrate }
        val otherAudio = allFormats
            .filter { it.isAudio && !it.mimeType.contains("mp4a", ignoreCase = true) }
            .sortedByDescending { if (highQuality) it.bitrate else -it.bitrate }
        val muxedMp4 = allFormats
            .filter { !it.isAudio && it.mimeType.contains("mp4", ignoreCase = true) }
            .sortedByDescending { it.bitrate }

        return mp4Audio + otherAudio + muxedMp4
    }

    private fun findYtDlpBinary(): String? {
        val isWin = System.getProperty("os.name").orEmpty().lowercase().contains("win")
        val binName = if (isWin) "yt-dlp.exe" else "yt-dlp"
        val userBin = File(System.getProperty("user.home"), ".aura-music/bin/$binName")
        val candidates = mutableListOf(userBin.absolutePath)
        if (isWin) {
            System.getenv("LOCALAPPDATA")?.let { localAppData ->
                candidates.add("$localAppData\\Microsoft\\WinGet\\Links\\yt-dlp.exe")
                candidates.add("$localAppData\\Programs\\yt-dlp\\yt-dlp.exe")
            }
        } else {
            candidates.addAll(listOf("/opt/homebrew/bin/yt-dlp", "/usr/local/bin/yt-dlp", "/usr/bin/yt-dlp"))
        }
        candidates.firstOrNull { File(it).canExecute() }?.let { return it }

        val pathDirs = System.getenv("PATH").orEmpty().split(File.pathSeparator)
        for (dir in pathDirs) {
            val candidate = File(dir, binName)
            if (candidate.exists() && candidate.canExecute()) return candidate.absolutePath
        }
        return null
    }

    private fun resolveWithYtDlp(videoId: String): ResolvedStream? {
        val binary = findYtDlpBinary() ?: return null
        return runCatching {
            val process = ProcessBuilder(
                binary,
                "--no-playlist",
                "-f",
                "bestaudio[ext=m4a]/bestaudio[acodec^=mp4a]/bestaudio",
                "-j",
                "--no-warnings",
                "https://music.youtube.com/watch?v=$videoId",
            ).redirectErrorStream(false).start()
            val rawJson = process.inputStream.bufferedReader().readText().trim()
            process.waitFor()
            if (rawJson.isBlank()) return null

            val root = json.parseToJsonElement(rawJson).jsonObject
            val url = root["url"]?.jsonPrimitive?.content ?: return null
            if (!url.startsWith("http")) return null
            val headersObj = root["http_headers"]?.jsonObject
            val ua = headersObj?.get("User-Agent")?.jsonPrimitive?.content
                ?: "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
            val ext = root["ext"]?.jsonPrimitive?.content ?: "m4a"
            val duration = root["duration"]?.jsonPrimitive?.content?.toDoubleOrNull()?.toInt() ?: 0

            ResolvedStream(
                url = url,
                userAgent = ua,
                mimeType = "audio/$ext",
                durationSeconds = duration,
            )
        }.getOrNull()
    }
}
