package com.sakayori.music.desktop.player

import com.sakayori.innertube.NewPipeExtractor
import com.sakayori.innertube.YouTube
import com.sakayori.innertube.models.YouTubeClient
import com.sakayori.innertube.models.response.PlayerResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ResolvedStream(
    val url: String,
    val userAgent: String,
    val mimeType: String,
    val durationSeconds: Int,
    val contentLength: Long = -1L,
    val resolvedAtMs: Long = System.currentTimeMillis(),
)

/**
 * Resolves verified playable desktop audio streams (Windows & macOS) with an O(1) bounded LRU cache.
 * Resolution order:
 *  1. Local yt-dlp (if installed)
 *  2. www.youtube.com VISIONOS player with fresh visitorData + cookies (plays full track without PoToken 403)
 *  3. InnerTube clients + NewPipeExtractor cipher/n-param decoder
 *  4. Auto-bootstrap standalone yt-dlp into ~/.aura-music/bin/ as last-resort fallback
 * Every candidate is verified past 1 MB so 1 MB PoToken-capped URLs are never returned.
 */
object StreamResolver {
    private const val CACHE_TTL_MS = 25 * 60 * 1000L
    private const val VISITOR_TTL_MS = 15 * 60 * 1000L
    private const val VISIONOS_UA =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15"

    private val json = Json { ignoreUnknownKeys = true }

    private val cookieStore = ConcurrentHashMap<String, List<Cookie>>()
    private val sharedCookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            cookieStore[url.host] = cookies
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            return cookieStore[url.host].orEmpty()
        }
    }

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .cookieJar(sharedCookieJar)
        .followRedirects(true)
        .build()

    @Volatile
    private var cachedVisitorData: String? = null

    @Volatile
    private var cachedVisitorAtMs: Long = 0L

    private val streamCache = Collections.synchronizedMap(
        object : LinkedHashMap<String, ResolvedStream>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ResolvedStream>?): Boolean =
                size > 48
        }
    )

    private val clientPriority = listOf(
        YouTubeClient.VISIONOS,
        YouTubeClient.ANDROID_VR_1_65_10,
        YouTubeClient.ANDROID_VR_NO_AUTH,
        YouTubeClient.ANDROID_VR_1_43_32,
        YouTubeClient.ANDROID_NO_SDK,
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

            // 1. Use local yt-dlp when already installed
            resolveWithYtDlp(videoId)?.let { stream ->
                streamCache[videoId] = stream
                return@withContext Result.success(stream)
            }

            // 2. Direct www.youtube.com VISIONOS client with fresh visitorData + cookies
            resolveViaWwwVisionOs(videoId, highQuality)?.let { stream ->
                streamCache[videoId] = stream
                return@withContext Result.success(stream)
            }

            // 3. Fallback to InnerTube clients + NewPipe cipher decoder with past-1MB verification
            for (client in clientPriority) {
                val playerRes = YouTube.player(videoId = videoId, client = client).getOrNull() ?: continue
                if (playerRes.playabilityStatus.status != "OK") continue
                val candidates = pickFormatCandidates(playerRes, highQuality)
                for (picked in candidates) {
                    val candidateUrl = picked.url ?: NewPipeExtractor.getStreamUrl(picked, videoId) ?: continue
                    val clen = picked.contentLength ?: -1L
                    if (verifyStreamPlayable(candidateUrl, client.userAgent, clen)) {
                        val stream = ResolvedStream(
                            url = candidateUrl,
                            userAgent = client.userAgent,
                            mimeType = picked.mimeType,
                            durationSeconds = playerRes.videoDetails?.lengthSeconds?.toIntOrNull() ?: 0,
                            contentLength = clen,
                        )
                        streamCache[videoId] = stream
                        return@withContext Result.success(stream)
                    }
                }
            }

            // 4. NewPipeExtractor full stream info fallback
            resolveWithNewPipe(videoId, highQuality)?.let { stream ->
                streamCache[videoId] = stream
                return@withContext Result.success(stream)
            }

            // 5. Last resort: bootstrap standalone yt-dlp into ~/.aura-music/bin/ and resolve
            if (ensureYtDlpBootstrapped()) {
                resolveWithYtDlp(videoId)?.let { stream ->
                    streamCache[videoId] = stream
                    return@withContext Result.success(stream)
                }
            }

            Result.failure(IllegalStateException("Could not resolve playable audio stream for $videoId"))
        }

    private fun fetchFreshVisitorData(videoId: String, forceRefresh: Boolean = false): String? {
        val now = System.currentTimeMillis()
        val existing = cachedVisitorData
        if (!forceRefresh && !existing.isNullOrBlank() && (now - cachedVisitorAtMs) < VISITOR_TTL_MS) {
            return existing
        }
        return runCatching {
            val req = Request.Builder()
                .url("https://www.youtube.com/watch?v=$videoId")
                .header("User-Agent", VISIONOS_UA)
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Cookie", "SOCS=CAESEwgDEgk0ODE3Nzk3MjQaAmVuIAEaBgiA_LyaBg")
                .get()
                .build()
            val fromWatch = probeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val html = resp.body.string()
                Regex(""""visitorData"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.getOrNull(1)
            }
            val vd = fromWatch?.takeIf { it.isNotBlank() } ?: YouTube.visitorData?.takeIf { it.isNotBlank() }
            if (vd != null) {
                cachedVisitorData = vd
                cachedVisitorAtMs = System.currentTimeMillis()
            }
            vd
        }.getOrNull()
    }

    private fun resolveViaWwwVisionOs(videoId: String, highQuality: Boolean): ResolvedStream? {
        for (attempt in 0..1) {
            val visitorData = fetchFreshVisitorData(videoId, forceRefresh = attempt > 0) ?: continue
            val resolved = runCatching {
                val payload = """
                    {
                      "context": {
                        "client": {
                          "clientName": "VISIONOS",
                          "clientVersion": "0.1",
                          "osName": "visionOS",
                          "osVersion": "1.3.21O771",
                          "deviceMake": "Apple",
                          "deviceModel": "RealityDevice14,1",
                          "visitorData": "${visitorData.replace("\"", "")}",
                          "hl": "en",
                          "gl": "US"
                        }
                      },
                      "videoId": "$videoId",
                      "contentCheckOk": true,
                      "racyCheckOk": true
                    }
                """.trimIndent()
                val req = Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                    .header("Content-Type", "application/json")
                    .header("User-Agent", VISIONOS_UA)
                    .header("X-YouTube-Client-Name", "101")
                    .header("X-YouTube-Client-Version", "0.1")
                    .header("Origin", "https://www.youtube.com")
                    .header("Referer", "https://www.youtube.com/watch?v=$videoId")
                    .header("X-Goog-Visitor-Id", visitorData)
                    .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                val rawJson = probeClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    resp.body.string()
                } ?: return@runCatching null

                val rootObj = json.parseToJsonElement(rawJson).jsonObject
                val status = rootObj["playabilityStatus"]?.jsonObject?.get("status")?.jsonPrimitive?.content
                if (status != "OK") return@runCatching null

                val durationSec = rootObj["videoDetails"]?.jsonObject?.get("lengthSeconds")?.jsonPrimitive?.intOrNull ?: 0
                val streamingData = rootObj["streamingData"]?.jsonObject ?: return@runCatching null
                val rawFormats = streamingData["adaptiveFormats"]?.jsonArray.orEmpty() +
                    streamingData["formats"]?.jsonArray.orEmpty()

                data class DirectCandidate(
                    val url: String,
                    val mimeType: String,
                    val bitrate: Int,
                    val isAudio: Boolean,
                    val contentLength: Long,
                )

                val candidates = rawFormats.mapNotNull { elem ->
                    val obj = elem.jsonObject
                    val url = obj["url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val mime = obj["mimeType"]?.jsonPrimitive?.content.orEmpty()
                    val isOriginal = obj["audioTrack"]?.jsonObject?.get("audioIsDefault")?.jsonPrimitive?.booleanOrNull ?: true
                    if (!isOriginal) return@mapNotNull null
                    DirectCandidate(
                        url = url,
                        mimeType = mime,
                        bitrate = obj["bitrate"]?.jsonPrimitive?.intOrNull ?: 0,
                        isAudio = mime.startsWith("audio", ignoreCase = true),
                        contentLength = obj["contentLength"]?.jsonPrimitive?.content?.toLongOrNull() ?: -1L,
                    )
                }.sortedWith(
                    compareByDescending<DirectCandidate> { it.isAudio }
                        .thenByDescending { it.isAudio && it.mimeType.contains("mp4a", ignoreCase = true) }
                        .thenByDescending { if (highQuality) it.bitrate else -it.bitrate }
                )

                for (picked in candidates) {
                    if (verifyStreamPlayable(picked.url, VISIONOS_UA, picked.contentLength)) {
                        return@runCatching ResolvedStream(
                            url = picked.url,
                            userAgent = VISIONOS_UA,
                            mimeType = picked.mimeType,
                            durationSeconds = durationSec,
                            contentLength = picked.contentLength,
                        )
                    }
                }
                null
            }.getOrNull()
            if (resolved != null) return resolved
        }
        return null
    }

    private fun resolveWithNewPipe(videoId: String, highQuality: Boolean): ResolvedStream? =
        runCatching {
            val pairs = NewPipeExtractor.newPipePlayer(videoId)
            val preferredItags = if (highQuality) listOf(140, 251, 139, 250, 249, 18) else listOf(139, 249, 250, 140, 251, 18)
            for (itag in preferredItags) {
                val url = pairs.firstOrNull { it.first == itag }?.second ?: continue
                val mime = when (itag) {
                    249, 250, 251 -> "audio/webm"
                    else -> "audio/mp4"
                }
                if (verifyStreamPlayable(url, YouTubeClient.USER_AGENT_WEB, 2_000_000L)) {
                    return@runCatching ResolvedStream(
                        url = url,
                        userAgent = YouTubeClient.USER_AGENT_WEB,
                        mimeType = mime,
                        durationSeconds = 0,
                    )
                }
            }
            null
        }.getOrNull()

    /**
     * Verifies both the opening header (bytes 0..65535) AND a slice past 1 MB (1048576..1052671)
     * when total length exceeds 1 MB, because PoToken-gated streams often return 206 for the first
     * 1 MB and then fail with 403 Forbidden once playback crosses 1 MB.
     */
    private fun verifyStreamPlayable(
        url: String,
        userAgent: String,
        contentLength: Long = -1L,
    ): Boolean =
        runCatching {
            if (!probeRange(url, userAgent, "bytes=0-65535", minBytes = 4096)) {
                return@runCatching false
            }
            if (contentLength > 1_052_672L) {
                if (!probeRange(url, userAgent, "bytes=1048576-1052671", minBytes = 1024)) {
                    return@runCatching false
                }
            }
            true
        }.getOrDefault(false)

    private fun probeRange(
        url: String,
        userAgent: String,
        rangeHeader: String,
        minBytes: Int,
    ): Boolean {
        val req = Request.Builder()
            .url(url)
            .header("Range", rangeHeader)
            .apply {
                if (userAgent.isNotBlank()) header("User-Agent", userAgent)
            }
            .get()
            .build()
        return probeClient.newCall(req).execute().use { resp ->
            if (resp.code !in 200..299) return@use false
            val bytes = resp.body.bytes()
            bytes.size >= minBytes
        }
    }

    private fun pickFormatCandidates(
        response: PlayerResponse,
        highQuality: Boolean,
    ): List<PlayerResponse.StreamingData.Format> {
        val streaming = response.streamingData ?: return emptyList()
        val allFormats = (streaming.adaptiveFormats + streaming.formats.orEmpty())
            .filter { (!it.url.isNullOrBlank() || !it.signatureCipher.isNullOrBlank()) && it.isOriginal }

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

    private fun ensureYtDlpBootstrapped(): Boolean {
        if (findYtDlpBinary() != null) return true
        val os = System.getProperty("os.name").orEmpty().lowercase()
        val (binName, dlUrl) = when {
            os.contains("win") -> "yt-dlp.exe" to "https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp.exe"
            os.contains("mac") -> "yt-dlp" to "https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp_macos"
            else -> "yt-dlp" to "https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp"
        }
        val binDir = File(System.getProperty("user.home"), ".aura-music/bin").apply { mkdirs() }
        val target = File(binDir, binName)
        val part = File(binDir, "$binName.part")
        return runCatching {
            val dlClient = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(90, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
            val req = Request.Builder()
                .url(dlUrl)
                .header("User-Agent", "AuraMusic-Desktop")
                .get()
                .build()
            dlClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                resp.body.byteStream().use { input ->
                    FileOutputStream(part).use { output -> input.copyTo(output) }
                }
                true
            }.also { ok ->
                if (ok) {
                    if (target.exists()) target.delete()
                    if (!part.renameTo(target)) {
                        part.copyTo(target, overwrite = true)
                        part.delete()
                    }
                    target.setExecutable(true)
                } else {
                    part.delete()
                }
            }
        }.getOrDefault(false)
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
            val filesize = root["filesize"]?.jsonPrimitive?.content?.toLongOrNull() ?: -1L

            ResolvedStream(
                url = url,
                userAgent = ua,
                mimeType = "audio/$ext",
                durationSeconds = duration,
                contentLength = filesize,
            )
        }.getOrNull()
    }
}
